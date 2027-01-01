package com.example.update

import android.annotation.SuppressLint
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import com.example.BuildConfig
import com.example.data.preferences.AppPreferences
import com.example.data.preferences.AppUpdateHistoryEntry
import com.example.data.preferences.CachedReadyUpdateRecord
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

enum class AutoUpdateStage {
    IDLE,
    CHECKING,
    DOWNLOADING,
    VERIFYING,
    READY_TO_INSTALL,
    PERMISSION_REQUIRED,
    ERROR,
    UP_TO_DATE
}

data class AutoUpdateUiState(
    val stage: AutoUpdateStage = AutoUpdateStage.IDLE,
    val availableUpdate: AppUpdateInfo? = null,
    val progress: Float = 0f,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val statusText: String = "",
    val errorMessage: String? = null,
    val readyApkPath: String? = null,
    val readyVersionCode: Int = 0,
    val readyVersionName: String = "",
    val shouldShowDialog: Boolean = false,
    val updateHistory: List<AppUpdateHistoryEntry> = emptyList()
)

/**
 * Admin-only background verification & release diagnostics.
 * Never rendered in regular user UI, Settings, or Notifications.
 */
data class AdminUpdateVerificationDetails(
    val sourceOrigin: UpdateSourceOrigin = UpdateSourceOrigin.NONE,
    val githubRepo: String = "${GitHubReleaseUpdateChecker.GITHUB_OWNER}/${GitHubReleaseUpdateChecker.GITHUB_REPO}",
    val latestReleaseVersionCode: Int = 0,
    val latestReleaseVersionName: String = "",
    val downloadUrl: String = "",
    val sha256Expected: String = "",
    val sha256Actual: String = "",
    val sha256Verified: Boolean = false,
    val packageNameVerified: Boolean = false,
    val versionCodeVerified: Boolean = false,
    val signingCertVerified: Boolean = false,
    val technicalStatus: String = "Idle",
    val lastTechnicalError: String? = null,
    val lastCheckedAtMs: Long = 0L
)

class AppUpdateBackgroundCoordinator(
    context: Context,
    private val preferences: AppPreferences = AppPreferences(context.applicationContext),
    private val currentVersionCodeProvider: () -> Int = { BuildConfig.VERSION_CODE },
    private val currentVersionNameProvider: () -> String = { BuildConfig.VERSION_NAME },
    private val githubReleaseFetcher: suspend () -> Result<AppUpdateInfo?> = {
        GitHubReleaseUpdateChecker.fetchLatestRelease()
    },
    private val apkVerifier: (File, AppUpdateInfo) -> AppUpdateInstaller.ApkVerificationResult = { file, info ->
        AppUpdateInstaller.verifyApkFileIntegrity(
            context = context.applicationContext,
            apkFile = file,
            expectedInfo = info,
            requireExpectedSha256 = true
        )
    },
    private val apkDownloader: suspend (
        info: AppUpdateInfo,
        targetFile: File,
        onProgress: (Float, Long, Long) -> Unit,
        onStatus: (String) -> Unit,
        onCancelHandle: ((() -> Unit)?) -> Unit
    ) -> AppUpdateInstaller.ApkVerificationResult = { info, targetFile, onProgress, onStatus, onCancel ->
        AppUpdateInstaller.downloadAndVerifyApk(
            context = context.applicationContext,
            info = info,
            targetFile = targetFile,
            requireExpectedSha256 = true,
            onProgress = onProgress,
            onStatus = onStatus,
            onCancelHandle = onCancel
        )
    },
    private val canInstallPackagesProvider: () -> Boolean = {
        AppUpdateInstaller.canInstallPackages(context.applicationContext)
    },
    private val installerLauncher: (AppUpdateInstaller.ApkVerificationResult.Verified) -> Boolean = { verified ->
        AppUpdateInstaller.openPackageInstallerForVerifiedApk(context.applicationContext, verified)
    },
    private val isOnlineProvider: () -> Boolean = { isNetworkOnline(context.applicationContext) },
    private val postProgressNotification: (String, Float, Long, Long, String) -> Unit = { ver, p, dl, tot, st ->
        AppUpdateNotifier.showDownloadProgress(context.applicationContext, ver, p, dl, tot, st)
    },
    private val postReadyNotification: (String, Long) -> Unit = { ver, size ->
        AppUpdateNotifier.showUpdateReady(context.applicationContext, ver, size)
    },
    private val postErrorNotification: (String, String) -> Unit = { ver, msg ->
        AppUpdateNotifier.showDownloadError(context.applicationContext, ver, msg)
    },
    private val clearNotifications: () -> Unit = {
        AppUpdateNotifier.clearAll(context.applicationContext)
    },
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val mainDispatcher: CoroutineDispatcher = Dispatchers.Main,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
) {
    private val appContext = context.applicationContext
    private val _uiState = MutableStateFlow(AutoUpdateUiState())
    val uiState: StateFlow<AutoUpdateUiState> = _uiState.asStateFlow()

    private val _adminDiagnostics = MutableStateFlow(AdminUpdateVerificationDetails())
    val adminDiagnostics: StateFlow<AdminUpdateVerificationDetails> = _adminDiagnostics.asStateFlow()

    private val pipelineMutex = Mutex()
    @Volatile
    private var firestoreRepository: AppUpdateRepository? = null
    @Volatile
    private var startupStarted = false
    @Volatile
    private var networkCallbackRegistered = false
    @Volatile
    private var cancelDownloadHook: (() -> Unit)? = null
    @Volatile
    private var activePipelineJob: Job? = null
    @Volatile
    private var lastDownloadedKey: String? = null
    @Volatile
    private var lastErrorWasSecurityFailure: Boolean = false

    init {
        scope.launch {
            preferences.updateHistoryFlow.collect { history ->
                _uiState.update { it.copy(updateHistory = history) }
            }
        }
    }

    fun attachFirestoreRepository(repo: AppUpdateRepository?) {
        firestoreRepository = repo
    }

    fun startAutomaticMonitoring(repo: AppUpdateRepository?) {
        attachFirestoreRepository(repo)
        registerNetworkCallbackIfNeeded()
        if (startupStarted) return
        startupStarted = true
        scope.launch {
            preferences.markVersionInstalledInHistory(currentVersionCodeProvider())
            restoreCachedReadyStateIfValid()
            delay(1_000L)
            checkAndSync(manual = false)
        }
    }

    fun onExternalFirestoreUpdateSignal(info: AppUpdateInfo?) {
        if (info == null) return
        val currentCode = currentVersionCodeProvider()
        if (!AppUpdatePolicy.isUpdateAvailable(currentCode, info)) return
        val currentState = _uiState.value
        val alreadyHandlingSame = currentState.availableUpdate?.latestVersionCode == info.latestVersionCode &&
            (currentState.stage == AutoUpdateStage.DOWNLOADING ||
                currentState.stage == AutoUpdateStage.VERIFYING ||
                currentState.stage == AutoUpdateStage.READY_TO_INSTALL)
        if (!alreadyHandlingSame) {
            scope.launch {
                checkAndSync(manual = false)
            }
        }
    }

    fun checkAndSync(manual: Boolean): Job {
        val current = _uiState.value
        if (current.stage == AutoUpdateStage.DOWNLOADING || current.stage == AutoUpdateStage.VERIFYING) {
            if (manual) {
                _uiState.update { it.copy(shouldShowDialog = true) }
            }
            return activePipelineJob ?: scope.launch {}
        }
        val job = scope.launch {
            pipelineMutex.withLock {
                runCheckAndSyncInternal(manual = manual)
            }
        }
        activePipelineJob = job
        return job
    }

    fun retryDownload(): Job {
        lastDownloadedKey = null
        return checkAndSync(manual = true)
    }

    fun cancelActiveDownload() {
        val hook = cancelDownloadHook
        cancelDownloadHook = null
        activePipelineJob?.cancel()
        activePipelineJob = null
        if (hook != null) {
            scope.launch { runCatching { hook() } }
        }
        clearNotifications()
        _uiState.update {
            it.copy(
                stage = AutoUpdateStage.ERROR,
                progress = 0f,
                statusText = "Cancelled",
                errorMessage = "Download cancelled."
            )
        }
    }

    fun dismissDialog() {
        val current = _uiState.value
        val info = current.availableUpdate
        val isForced = info != null &&
            AppUpdatePolicy.isForceUpdateRequired(currentVersionCodeProvider(), info)
        if (!isForced && current.stage != AutoUpdateStage.DOWNLOADING && current.stage != AutoUpdateStage.VERIFYING) {
            _uiState.update { it.copy(shouldShowDialog = false) }
        }
    }

    fun openDialog() {
        if (_uiState.value.availableUpdate != null) {
            _uiState.update { it.copy(shouldShowDialog = true) }
        }
    }

    fun refreshInstallPermissionOnResume() {
        val current = _uiState.value
        if (current.stage == AutoUpdateStage.PERMISSION_REQUIRED &&
            !current.readyApkPath.isNullOrBlank() &&
            canInstallPackagesProvider()
        ) {
            val label = AppUpdatePolicy.formatVersionLabel(current.readyVersionName, current.readyVersionCode)
            _uiState.update {
                it.copy(
                    stage = AutoUpdateStage.READY_TO_INSTALL,
                    statusText = "Update Ready • $label",
                    errorMessage = null
                )
            }
        }
    }

    /**
     * Triggered ONLY when user explicitly taps the existing Settings Update button,
     * the Update Ready notification, or the Update Now button in the dialog.
     * Re-verifies SHA-256, packageName, versionCode, and signing certificate before installing,
     * and never launches installation if Android install permission is missing.
     */
    fun onUserInstallOrUpdateAction(hostContext: Context, onToast: (String) -> Unit = {}): Job? {
        val state = _uiState.value
        return when (state.stage) {
            AutoUpdateStage.READY_TO_INSTALL, AutoUpdateStage.PERMISSION_REQUIRED -> {
                val apkPath = state.readyApkPath
                val info = state.availableUpdate
                if (apkPath.isNullOrBlank() || info == null) {
                    checkAndSync(manual = true)
                } else {
                    scope.launch {
                        val file = File(apkPath)
                        val verified = withContext(ioDispatcher) {
                            apkVerifier(file, info)
                        }
                        if (verified !is AppUpdateInstaller.ApkVerificationResult.Verified) {
                            val reason = (verified as AppUpdateInstaller.ApkVerificationResult.Failed).reason
                            val safeReason = AppUpdatePolicy.sanitizeUserFacingError(reason)
                            lastErrorWasSecurityFailure = AppUpdatePolicy.isSecurityVerificationError(reason)
                            recordAdminVerificationFailure(info = info, reason = reason)
                            file.delete()
                            preferences.clearCachedReadyUpdate()
                            lastDownloadedKey = null
                            _uiState.update {
                                it.copy(
                                    stage = AutoUpdateStage.ERROR,
                                    readyApkPath = null,
                                    readyVersionCode = 0,
                                    readyVersionName = "",
                                    errorMessage = safeReason,
                                    shouldShowDialog = true
                                )
                            }
                            withContext(mainDispatcher) { onToast(safeReason) }
                            return@launch
                        }

                        if (!canInstallPackagesProvider()) {
                            _uiState.update {
                                it.copy(
                                    stage = AutoUpdateStage.PERMISSION_REQUIRED,
                                    errorMessage = "Permission needed: Enable 'Install unknown apps' for IP TV Channel in Settings, then tap Retry.",
                                    shouldShowDialog = true
                                )
                            }
                            return@launch
                        }

                        val launched = withContext(mainDispatcher) {
                            installerLauncher(verified)
                        }
                        if (!launched) {
                            _uiState.update {
                                it.copy(
                                    stage = AutoUpdateStage.ERROR,
                                    errorMessage = "Failed to launch Android Package Installer.",
                                    shouldShowDialog = true
                                )
                            }
                        } else {
                            val currentLabel = AppUpdatePolicy.formatVersionLabel(
                                currentVersionNameProvider(),
                                currentVersionCodeProvider()
                            )
                            val targetLabel = AppUpdatePolicy.formatVersionLabel(
                                info.latestVersionName,
                                info.latestVersionCode
                            )
                            preferences.recordUpdateHistoryEvent(
                                AppUpdateHistoryEntry(
                                    previousVersionLabel = currentLabel,
                                    newVersionLabel = targetLabel,
                                    newVersionCode = info.latestVersionCode,
                                    updatedAtMs = System.currentTimeMillis(),
                                    status = "Install Started"
                                )
                            )
                            _uiState.update { it.copy(shouldShowDialog = false) }
                        }
                    }
                }
            }
            AutoUpdateStage.DOWNLOADING, AutoUpdateStage.VERIFYING -> {
                _uiState.update { it.copy(shouldShowDialog = true) }
                null
            }
            AutoUpdateStage.ERROR -> retryDownload()
            else -> checkAndSync(manual = true)
        }
    }

    fun onNotificationAction(action: String, hostContext: Context, onToast: (String) -> Unit = {}): Job? {
        return when (action) {
            AppUpdateNotifier.ACTION_INSTALL_READY_UPDATE -> {
                val state = _uiState.value
                if (state.stage == AutoUpdateStage.READY_TO_INSTALL || state.stage == AutoUpdateStage.PERMISSION_REQUIRED) {
                    onUserInstallOrUpdateAction(hostContext, onToast)
                } else {
                    scope.launch {
                        restoreCachedReadyStateIfValid()
                        val updated = _uiState.value
                        if (updated.stage == AutoUpdateStage.READY_TO_INSTALL ||
                            updated.stage == AutoUpdateStage.PERMISSION_REQUIRED
                        ) {
                            onUserInstallOrUpdateAction(hostContext, onToast)?.join()
                        } else {
                            checkAndSync(manual = true).join()
                        }
                    }
                }
            }
            AppUpdateNotifier.ACTION_RETRY_UPDATE_DOWNLOAD -> retryDownload()
            else -> null
        }
    }

    internal suspend fun restoreCachedReadyStateIfValid() {
        val currentCode = currentVersionCodeProvider()
        val cached = runCatching { preferences.cachedReadyUpdateFlow.first() }.getOrNull()
        if (cached == null || cached.versionCode <= currentCode) {
            if (cached != null) {
                preferences.clearCachedReadyUpdate()
            }
            AppUpdateInstaller.cleanupStaleApks(appContext, keepVersionCode = null)
            return
        }
        val file = File(cached.filePath)
        val syntheticInfo = AppUpdateInfo(
            latestVersionCode = cached.versionCode,
            latestVersionName = cached.versionName,
            updateTitle = "Update Available",
            updateUrl = cached.updateUrl,
            sha256 = cached.sha256
        )
        if (!file.isFile || !AppUpdatePolicy.isSafeUpdateUrl(cached.updateUrl)) {
            preferences.clearCachedReadyUpdate()
            return
        }
        val check = apkVerifier(file, syntheticInfo)
        if (check is AppUpdateInstaller.ApkVerificationResult.Verified) {
            val label = AppUpdatePolicy.formatVersionLabel(cached.versionName, cached.versionCode)
            lastErrorWasSecurityFailure = false
            _adminDiagnostics.update {
                it.copy(
                    latestReleaseVersionCode = cached.versionCode,
                    latestReleaseVersionName = cached.versionName,
                    downloadUrl = cached.updateUrl,
                    sha256Expected = cached.sha256,
                    sha256Actual = check.sha256Hex,
                    sha256Verified = true,
                    packageNameVerified = true,
                    versionCodeVerified = true,
                    signingCertVerified = true,
                    technicalStatus = "Cached APK 4-gate check passed",
                    lastTechnicalError = null
                )
            }
            _uiState.update {
                it.copy(
                    stage = AutoUpdateStage.READY_TO_INSTALL,
                    availableUpdate = it.availableUpdate ?: syntheticInfo,
                    progress = 1f,
                    downloadedBytes = file.length(),
                    totalBytes = file.length(),
                    statusText = "Update Ready • $label",
                    errorMessage = null,
                    readyApkPath = file.absolutePath,
                    readyVersionCode = cached.versionCode,
                    readyVersionName = cached.versionName
                )
            }
            postReadyNotification(label, file.length())
        } else {
            file.delete()
            preferences.clearCachedReadyUpdate()
        }
    }

    private suspend fun runCheckAndSyncInternal(manual: Boolean) {
        val currentCode = currentVersionCodeProvider()

        if (!isOnlineProvider()) {
            restoreCachedReadyStateIfValid()
            val afterRestore = _uiState.value
            if (afterRestore.stage == AutoUpdateStage.READY_TO_INSTALL) {
                return
            }
            _uiState.update {
                it.copy(
                    stage = AutoUpdateStage.ERROR,
                    statusText = "Offline • Waiting for internet",
                    errorMessage = "ইন্টারনেট সংযোগ নেই। সংযোগ পেলে অটো-রিট্রাই হবে বা Retry চাপুন।",
                    shouldShowDialog = manual && it.availableUpdate != null
                )
            }
            return
        }

        _adminDiagnostics.update {
            it.copy(
                technicalStatus = "Checking GitHub Releases & Cloud Config...",
                lastCheckedAtMs = System.currentTimeMillis()
            )
        }
        _uiState.update {
            it.copy(
                stage = AutoUpdateStage.CHECKING,
                statusText = "Checking for updates...",
                errorMessage = null
            )
        }

        val (ghResult, fsResult) = coroutineScope {
            val ghDeferred = async { githubReleaseFetcher() }
            val fsDeferred = async {
                firestoreRepository?.fetchLatestUpdate() ?: Result.success(null)
            }
            ghDeferred.await() to fsDeferred.await()
        }

        val ghInfo = ghResult.getOrNull()
        val fsInfo = fsResult.getOrNull()

        if (ghResult.isFailure && fsResult.isFailure && ghInfo == null && fsInfo == null) {
            val err = ghResult.exceptionOrNull()?.localizedMessage
                ?: fsResult.exceptionOrNull()?.localizedMessage
                ?: "Network error"
            lastErrorWasSecurityFailure = false
            _adminDiagnostics.update {
                it.copy(
                    technicalStatus = "Check failed",
                    lastTechnicalError = err,
                    lastCheckedAtMs = System.currentTimeMillis()
                )
            }
            _uiState.update {
                it.copy(
                    stage = AutoUpdateStage.ERROR,
                    statusText = "Update check failed • Tap to retry",
                    errorMessage = "আপডেট চেক করা যায়নি। ইন্টারনেট সংযোগ পরীক্ষা করে আবার চেষ্টা করুন।"
                )
            }
            return
        }

        val (targetInfo, origin) = GitHubReleaseUpdateChecker.mergeUpdateSources(
            currentVersionCode = currentCode,
            githubInfo = ghInfo,
            firestoreInfo = fsInfo
        )

        if (targetInfo == null) {
            AppUpdateInstaller.cleanupStaleApks(appContext, keepVersionCode = null)
            preferences.clearCachedReadyUpdate()
            preferences.markVersionInstalledInHistory(currentCode)
            clearNotifications()
            lastErrorWasSecurityFailure = false
            val label = AppUpdatePolicy.formatVersionLabel(
                currentVersionNameProvider(),
                currentCode
            )
            _adminDiagnostics.update {
                it.copy(
                    sourceOrigin = UpdateSourceOrigin.NONE,
                    latestReleaseVersionCode = currentCode,
                    latestReleaseVersionName = currentVersionNameProvider(),
                    downloadUrl = "",
                    sha256Expected = "",
                    sha256Actual = "",
                    sha256Verified = false,
                    packageNameVerified = false,
                    versionCodeVerified = false,
                    signingCertVerified = false,
                    technicalStatus = "Up to date ($label)",
                    lastTechnicalError = null,
                    lastCheckedAtMs = System.currentTimeMillis()
                )
            }
            _uiState.update {
                it.copy(
                    stage = AutoUpdateStage.UP_TO_DATE,
                    availableUpdate = null,
                    progress = 0f,
                    downloadedBytes = 0L,
                    totalBytes = 0L,
                    statusText = "Up to date ($label)",
                    errorMessage = null,
                    readyApkPath = null,
                    readyVersionCode = 0,
                    readyVersionName = "",
                    shouldShowDialog = false
                )
            }
            return
        }

        val versionLabel = AppUpdatePolicy.formatVersionLabel(
            targetInfo.latestVersionName,
            targetInfo.latestVersionCode
        )
        val isForced = AppUpdatePolicy.isForceUpdateRequired(currentCode, targetInfo)
        _adminDiagnostics.update {
            it.copy(
                sourceOrigin = origin,
                latestReleaseVersionCode = targetInfo.latestVersionCode,
                latestReleaseVersionName = targetInfo.latestVersionName,
                downloadUrl = targetInfo.updateUrl,
                sha256Expected = targetInfo.sha256,
                technicalStatus = "Found ${origin.label} update v${targetInfo.latestVersionName} (${targetInfo.latestVersionCode})",
                lastCheckedAtMs = System.currentTimeMillis()
            )
        }

        // Check if this exact version is already downloaded & passes all 4 security checks (never re-download!)
        val targetFile = AppUpdateInstaller.readyApkFileForVersion(appContext, targetInfo.latestVersionCode)
        val cachedRecord = runCatching { preferences.cachedReadyUpdateFlow.first() }.getOrNull()
        val sameCachedVersion = cachedRecord != null &&
            cachedRecord.versionCode == targetInfo.latestVersionCode &&
            (targetInfo.sha256.isBlank() || cachedRecord.sha256.equals(targetInfo.sha256.trim(), ignoreCase = true))

        if (targetFile.isFile && sameCachedVersion) {
            val cachedVerify = apkVerifier(targetFile, targetInfo)
            if (cachedVerify is AppUpdateInstaller.ApkVerificationResult.Verified) {
                AppUpdateInstaller.cleanupStaleApks(appContext, keepVersionCode = targetInfo.latestVersionCode)
                lastErrorWasSecurityFailure = false
                _adminDiagnostics.update {
                    it.copy(
                        sourceOrigin = origin,
                        sha256Actual = cachedVerify.sha256Hex,
                        sha256Verified = true,
                        packageNameVerified = true,
                        versionCodeVerified = true,
                        signingCertVerified = true,
                        technicalStatus = "Verified ready APK in cache (4/4 checks passed)",
                        lastTechnicalError = null
                    )
                }
                _uiState.update {
                    it.copy(
                        stage = AutoUpdateStage.READY_TO_INSTALL,
                        availableUpdate = targetInfo,
                        progress = 1f,
                        downloadedBytes = targetFile.length(),
                        totalBytes = targetFile.length(),
                        statusText = "Update Ready • $versionLabel",
                        errorMessage = null,
                        readyApkPath = targetFile.absolutePath,
                        readyVersionCode = targetInfo.latestVersionCode,
                        readyVersionName = targetInfo.latestVersionName,
                        shouldShowDialog = manual || isForced
                    )
                }
                postReadyNotification(versionLabel, targetFile.length())
                return
            } else {
                targetFile.delete()
                preferences.clearCachedReadyUpdate()
            }
        }

        // Prevent duplicate download loop in the same session if same version already failed for security
        val dedupeKey = "${targetInfo.latestVersionCode}|${targetInfo.updateUrl}|${targetInfo.sha256}"
        if (!manual && lastDownloadedKey == dedupeKey && _uiState.value.stage == AutoUpdateStage.ERROR &&
            lastErrorWasSecurityFailure
        ) {
            return
        }
        lastDownloadedKey = dedupeKey

        _uiState.update {
            it.copy(
                stage = AutoUpdateStage.DOWNLOADING,
                availableUpdate = targetInfo,
                progress = 0f,
                downloadedBytes = 0L,
                totalBytes = targetInfo.fileSize.coerceAtLeast(0L),
                statusText = "Downloading $versionLabel...",
                errorMessage = null,
                shouldShowDialog = manual || isForced
            )
        }
        postProgressNotification(versionLabel, 0f, 0L, targetInfo.fileSize, "Downloading update...")

        try {
            val result = apkDownloader(
                targetInfo,
                targetFile,
                { prog, dlBytes, totBytes ->
                    val isVerifying = totBytes > 0L && dlBytes >= totBytes
                    val status = if (isVerifying) {
                        "Preparing update..."
                    } else {
                        "Downloading $versionLabel..."
                    }
                    _uiState.update {
                        it.copy(
                            stage = if (isVerifying) AutoUpdateStage.VERIFYING else AutoUpdateStage.DOWNLOADING,
                            progress = prog,
                            downloadedBytes = dlBytes,
                            totalBytes = totBytes,
                            statusText = status
                        )
                    }
                    postProgressNotification(versionLabel, prog, dlBytes, totBytes, status)
                },
                { rawStatus ->
                    val isVerifying = rawStatus.contains("Verify", ignoreCase = true)
                    val safeStatus = AppUpdatePolicy.sanitizeUserFacingStatus(rawStatus)
                    _adminDiagnostics.update {
                        it.copy(technicalStatus = rawStatus)
                    }
                    _uiState.update {
                        it.copy(
                            stage = if (isVerifying) AutoUpdateStage.VERIFYING else AutoUpdateStage.DOWNLOADING,
                            statusText = safeStatus
                        )
                    }
                },
                { hook ->
                    cancelDownloadHook = hook
                }
            )

            when (result) {
                is AppUpdateInstaller.ApkVerificationResult.Verified -> {
                    AppUpdateInstaller.cleanupStaleApks(appContext, keepVersionCode = targetInfo.latestVersionCode)
                    preferences.saveCachedReadyUpdate(
                        CachedReadyUpdateRecord(
                            versionCode = targetInfo.latestVersionCode,
                            versionName = targetInfo.latestVersionName,
                            updateUrl = targetInfo.updateUrl,
                            sha256 = result.sha256Hex,
                            filePath = result.apkFile.absolutePath
                        )
                    )
                    val previousLabel = AppUpdatePolicy.formatVersionLabel(
                        currentVersionNameProvider(),
                        currentCode
                    )
                    preferences.recordUpdateHistoryEvent(
                        AppUpdateHistoryEntry(
                            previousVersionLabel = previousLabel,
                            newVersionLabel = versionLabel,
                            newVersionCode = targetInfo.latestVersionCode,
                            updatedAtMs = System.currentTimeMillis(),
                            status = "Update Ready"
                        )
                    )
                    lastErrorWasSecurityFailure = false
                    _adminDiagnostics.update {
                        it.copy(
                            sourceOrigin = origin,
                            sha256Actual = result.sha256Hex,
                            sha256Verified = true,
                            packageNameVerified = true,
                            versionCodeVerified = true,
                            signingCertVerified = true,
                            technicalStatus = "Verified 4/4 gates (SHA-256, Package, Version, Signing Cert)",
                            lastTechnicalError = null
                        )
                    }
                    _uiState.update {
                        it.copy(
                            stage = AutoUpdateStage.READY_TO_INSTALL,
                            availableUpdate = targetInfo,
                            progress = 1f,
                            downloadedBytes = result.apkFile.length(),
                            totalBytes = result.apkFile.length(),
                            statusText = "Update Ready • $versionLabel",
                            errorMessage = null,
                            readyApkPath = result.apkFile.absolutePath,
                            readyVersionCode = targetInfo.latestVersionCode,
                            readyVersionName = targetInfo.latestVersionName
                        )
                    }
                    postReadyNotification(versionLabel, result.apkFile.length())
                }
                is AppUpdateInstaller.ApkVerificationResult.Failed -> {
                    val isSecErr = AppUpdatePolicy.isSecurityVerificationError(result.reason)
                    val safeErr = AppUpdatePolicy.sanitizeUserFacingError(result.reason)
                    lastErrorWasSecurityFailure = isSecErr
                    recordAdminVerificationFailure(info = targetInfo, reason = result.reason, origin = origin)
                    _uiState.update {
                        it.copy(
                            stage = AutoUpdateStage.ERROR,
                            progress = 0f,
                            statusText = "Update paused • Tap to retry",
                            errorMessage = safeErr,
                            readyApkPath = null,
                            readyVersionCode = 0,
                            readyVersionName = ""
                        )
                    }
                    if (!isSecErr) {
                        val previousLabel = AppUpdatePolicy.formatVersionLabel(
                            currentVersionNameProvider(),
                            currentCode
                        )
                        preferences.recordUpdateHistoryEvent(
                            AppUpdateHistoryEntry(
                                previousVersionLabel = previousLabel,
                                newVersionLabel = versionLabel,
                                newVersionCode = targetInfo.latestVersionCode,
                                updatedAtMs = System.currentTimeMillis(),
                                status = "Paused"
                            )
                        )
                        postErrorNotification(versionLabel, safeErr)
                    } else {
                        clearNotifications()
                    }
                }
            }
        } catch (ce: CancellationException) {
            clearNotifications()
            throw ce
        }
    }

    private fun recordAdminVerificationFailure(
        info: AppUpdateInfo,
        reason: String,
        origin: UpdateSourceOrigin = _adminDiagnostics.value.sourceOrigin
    ) {
        val lower = reason.lowercase()
        val shaFailed = lower.contains("sha-256") || lower.contains("checksum")
        val pkgFailed = lower.contains("package name")
        val verFailed = lower.contains("version code") || lower.contains("lower than")
        val certFailed = lower.contains("signing certificate") || lower.contains("different key")
        val isApkInvalid = lower.contains("not a valid android apk")
        _adminDiagnostics.update {
            it.copy(
                sourceOrigin = origin,
                latestReleaseVersionCode = info.latestVersionCode,
                latestReleaseVersionName = info.latestVersionName,
                downloadUrl = info.updateUrl,
                sha256Expected = info.sha256,
                sha256Verified = !shaFailed && !isApkInvalid && info.sha256.isNotBlank(),
                packageNameVerified = !shaFailed && !pkgFailed && !isApkInvalid,
                versionCodeVerified = !shaFailed && !pkgFailed && !verFailed && !isApkInvalid,
                signingCertVerified = !shaFailed && !pkgFailed && !verFailed && !certFailed && !isApkInvalid,
                technicalStatus = "Verification / Download blocked",
                lastTechnicalError = reason
            )
        }
    }

    private fun registerNetworkCallbackIfNeeded() {
        if (networkCallbackRegistered) return
        val cm = appContext.getSystemService(ConnectivityManager::class.java) ?: return
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                val state = _uiState.value
                if (!lastErrorWasSecurityFailure && (state.stage == AutoUpdateStage.ERROR || state.stage == AutoUpdateStage.IDLE)) {
                    scope.launch {
                        delay(800L)
                        checkAndSync(manual = false)
                    }
                }
            }
        }
        runCatching {
            cm.registerDefaultNetworkCallback(callback)
            networkCallbackRegistered = true
        }
    }

    companion object {
        @SuppressLint("StaticFieldLeak")
        @Volatile
        private var sharedInstance: AppUpdateBackgroundCoordinator? = null

        fun getInstance(context: Context): AppUpdateBackgroundCoordinator {
            return sharedInstance ?: synchronized(this) {
                sharedInstance ?: AppUpdateBackgroundCoordinator(context.applicationContext).also {
                    sharedInstance = it
                }
            }
        }

        fun isNetworkOnline(context: Context): Boolean {
            val cm = context.applicationContext.getSystemService(ConnectivityManager::class.java) ?: return true
            return runCatching {
                val network = cm.activeNetwork ?: return@runCatching false
                val caps = cm.getNetworkCapabilities(network) ?: return@runCatching false
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            }.getOrDefault(false)
        }
    }
}
