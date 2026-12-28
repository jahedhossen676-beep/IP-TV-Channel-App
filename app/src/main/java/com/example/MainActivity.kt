package com.example

import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Bundle
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.annotation.RequiresApi
import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.local.ChannelCatalogDatabase
import com.example.data.local.LocalChannelCatalogRepository
import com.example.data.preferences.AppPreferences
import com.example.data.repository.IptvRepository
import com.example.data.repository.authStateFlow
import com.example.data.seed.BundledCatalogAssetLoader
import com.example.playback.DeviceMemoryProfile
import com.example.playback.DeviceMemoryTier
import com.example.playback.PlaybackRuntimeState
import com.example.ui.navigation.GuestAppShell
import com.example.ui.navigation.IptvAppShell
import com.example.ui.screens.auth.AuthScreen
import com.example.ui.theme.IpTvChannelTheme
import android.widget.Toast
import androidx.compose.runtime.rememberCoroutineScope
import com.example.ui.viewmodel.GuestViewModel
import com.example.ui.viewmodel.IptvViewModel
import com.example.update.AppUpdateDialog
import com.example.update.AppUpdateInfo
import com.example.update.AppUpdateInstaller
import com.example.update.AppUpdatePolicy
import com.example.update.AppUpdateRepository
import android.util.Log
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.components.IpTvBrandLogo
import com.example.ui.theme.CrispWhite
import com.example.ui.theme.DeepNavy
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.MutedSlate
import com.example.ui.theme.ObsidianBlack
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.PersistentCacheSettings
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private var pipReceiverRegistered = false

    private val pipActionReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                ACTION_PIP_PLAY_PAUSE -> PlaybackRuntimeState.onTogglePlayPauseFromPip?.invoke()
                ACTION_PIP_MUTE -> PlaybackRuntimeState.onToggleMuteFromPip?.invoke()
            }
        }
    }

    private fun supportsPip(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)

    @RequiresApi(Build.VERSION_CODES.O)
    private fun buildPipParams(): PictureInPictureParams {
        val playPauseAction = RemoteAction(
            Icon.createWithResource(
                this,
                if (PlaybackRuntimeState.isPlayingLive) {
                    android.R.drawable.ic_media_pause
                } else {
                    android.R.drawable.ic_media_play
                }
            ),
            getString(R.string.pip_action_play_pause),
            getString(R.string.pip_action_play_pause),
            PendingIntent.getBroadcast(
                this,
                REQ_PIP_PLAY_PAUSE,
                Intent(ACTION_PIP_PLAY_PAUSE).setPackage(packageName),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
        )
        val muteAction = RemoteAction(
            Icon.createWithResource(
                this,
                if (PlaybackRuntimeState.isMuted) {
                    android.R.drawable.ic_lock_silent_mode
                } else {
                    android.R.drawable.ic_lock_silent_mode_off
                }
            ),
            getString(R.string.pip_action_mute),
            getString(R.string.pip_action_mute),
            PendingIntent.getBroadcast(
                this,
                REQ_PIP_MUTE,
                Intent(ACTION_PIP_MUTE).setPackage(packageName),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
        )

        val builder = PictureInPictureParams.Builder()
            .setAspectRatio(Rational(16, 9))
            .setActions(listOf(playPauseAction, muteAction))

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder
                .setAutoEnterEnabled(PlaybackRuntimeState.shouldAutoEnterPip())
                .setSeamlessResizeEnabled(true)
        }
        return builder.build()
    }

    fun enterLivePipMode(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
            !supportsPip() ||
            !PlaybackRuntimeState.isPlayerScreenActive
        ) {
            return false
        }
        return runCatching {
            enterPictureInPictureMode(buildPipParams())
        }.getOrDefault(false)
    }

    private fun refreshPipParams() {
        if (supportsPip() && !isFinishing && !isDestroyed) {
            runCatching { setPictureInPictureParams(buildPipParams()) }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val firebaseReady = ensureFirebaseInitialized(this)
        if (firebaseReady) {
            com.example.playback.configureAppCheck(this, intent)
        }
        runCatching {
            enableEdgeToEdge()
        }.onFailure { err ->
            Log.w("MainActivity", "enableEdgeToEdge skipped on this device", err)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !pipReceiverRegistered) {
            val filter = IntentFilter().apply {
                addAction(ACTION_PIP_PLAY_PAUSE)
                addAction(ACTION_PIP_MUTE)
            }
            runCatching {
                ContextCompat.registerReceiver(
                    this,
                    pipActionReceiver,
                    filter,
                    ContextCompat.RECEIVER_NOT_EXPORTED
                )
                pipReceiverRegistered = true
            }.onFailure { err ->
                Log.w("MainActivity", "Failed to register PiP receiver", err)
            }
        }

        PlaybackRuntimeState.onStateChangedForPip = {
            runOnUiThread { refreshPipParams() }
        }

        setContent {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val widthSizeClass = when {
                    maxWidth < 600.dp -> WindowWidthSizeClass.Compact
                    maxWidth < 840.dp -> WindowWidthSizeClass.Medium
                    else -> WindowWidthSizeClass.Expanded
                }
                IpTvRootApp(widthSizeClass = widthSizeClass)
            }
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (Build.VERSION.SDK_INT in Build.VERSION_CODES.O until Build.VERSION_CODES.S &&
            PlaybackRuntimeState.shouldAutoEnterPip()
        ) {
            enterLivePipMode()
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        PlaybackRuntimeState.setInPipMode(isInPictureInPictureMode)
        if (!isInPictureInPictureMode) {
            refreshPipParams()
        }
    }

    override fun onDestroy() {
        PlaybackRuntimeState.onStateChangedForPip = null
        if (pipReceiverRegistered) {
            runCatching { unregisterReceiver(pipActionReceiver) }
            pipReceiverRegistered = false
        }
        super.onDestroy()
    }

    companion object {
        private const val ACTION_PIP_PLAY_PAUSE = "com.example.action.PIP_PLAY_PAUSE"
        private const val ACTION_PIP_MUTE = "com.example.action.PIP_MUTE"
        private const val REQ_PIP_PLAY_PAUSE = 1001
        private const val REQ_PIP_MUTE = 1002
    }
}

internal fun ensureFirebaseInitialized(context: Context): Boolean {
    return runCatching {
        val appCtx = context.applicationContext ?: context
        if (FirebaseApp.getApps(appCtx).isNotEmpty()) {
            true
        } else {
            FirebaseApp.initializeApp(appCtx) != null || FirebaseApp.getApps(appCtx).isNotEmpty()
        }
    }.onFailure { err ->
        Log.e("MainActivity", "Firebase initialization failed", err)
    }.getOrDefault(false)
}

@Composable
private fun FirebaseUnavailableScreen(
    reason: String?,
    onRetry: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBlack)
            .safeDrawingPadding()
            .padding(24.dp)
            .testTag("firebase_unavailable_screen"),
        contentAlignment = Alignment.Center
    ) {
        Card(
            modifier = Modifier.widthIn(max = 460.dp).fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = DeepNavy),
            border = BorderStroke(1.dp, ElectricBlue.copy(alpha = 0.4f))
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                IpTvBrandLogo(badgeSize = 48.dp, showWordmark = true)
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Startup Configuration Missing",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = CrispWhite,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "Firebase could not initialize because this APK was built without app/google-services.json (or GitHub Secret GOOGLE_SERVICES_JSON_BASE64).",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MutedSlate,
                    textAlign = TextAlign.Center
                )
                if (!reason.isNullOrBlank()) {
                    Text(
                        text = reason,
                        style = MaterialTheme.typography.labelSmall,
                        color = MutedSlate.copy(alpha = 0.8f),
                        textAlign = TextAlign.Center
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Button(
                    onClick = onRetry,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ElectricBlue,
                        contentColor = CrispWhite
                    ),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("firebase_retry_button")
                ) {
                    Text(text = "Retry", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun StartupCrashReportScreen(
    report: String,
    onCopy: () -> Unit,
    onContinue: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBlack)
            .safeDrawingPadding()
            .padding(20.dp)
            .testTag("startup_crash_report_screen"),
        contentAlignment = Alignment.Center
    ) {
        Card(
            modifier = Modifier.widthIn(max = 520.dp).fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = DeepNavy),
            border = BorderStroke(1.dp, ElectricBlue.copy(alpha = 0.45f))
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                IpTvBrandLogo(badgeSize = 44.dp, showWordmark = true)
                Text(
                    text = "Previous Crash Report",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = CrispWhite,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "The app closed unexpectedly during the previous launch. Copy this error log to fix it quickly, or continue into the app.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MutedSlate,
                    textAlign = TextAlign.Center
                )
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 120.dp, max = 260.dp),
                    shape = RoundedCornerShape(14.dp),
                    color = ObsidianBlack,
                    border = BorderStroke(1.dp, CrispWhite.copy(alpha = 0.14f))
                ) {
                    Text(
                        text = report,
                        modifier = Modifier
                            .verticalScroll(rememberScrollState())
                            .padding(12.dp),
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            lineHeight = 15.sp
                        ),
                        color = CrispWhite
                    )
                }
                Button(
                    onClick = onCopy,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ElectricBlue,
                        contentColor = CrispWhite
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("copy_crash_report_button")
                ) {
                    Text(text = "Copy Crash Log", fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = onContinue,
                    border = BorderStroke(1.dp, CrispWhite.copy(alpha = 0.28f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = CrispWhite),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("dismiss_crash_report_button")
                ) {
                    Text(text = "Continue to App", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun IpTvRootApp(
    widthSizeClass: WindowWidthSizeClass
) {
    val context = LocalContext.current
    var pendingCrashReport by remember(context) {
        mutableStateOf(StartupCrashRecorder.readLastCrash(context))
    }
    val crashReport = pendingCrashReport
    if (crashReport != null) {
        IpTvChannelTheme(darkTheme = true) {
            StartupCrashReportScreen(
                report = crashReport,
                onCopy = {
                    val copied = runCatching {
                        val appCtx = context.applicationContext ?: context
                        val cm = appCtx.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        cm?.setPrimaryClip(ClipData.newPlainText("IP TV Crash Report", crashReport))
                        cm != null
                    }.getOrDefault(false)
                    Toast.makeText(
                        context,
                        if (copied) "Crash log copied" else "Could not copy crash log",
                        Toast.LENGTH_SHORT
                    ).show()
                },
                onContinue = {
                    StartupCrashRecorder.clearLastCrash(context)
                    pendingCrashReport = null
                }
            )
        }
        return
    }

    val preferences = remember(context) { AppPreferences(context.applicationContext) }
    val darkMode by preferences.darkModeFlow.collectAsStateWithLifecycle(initialValue = true)
    val backgroundPlayEnabled by preferences.backgroundPlayFlow.collectAsStateWithLifecycle(initialValue = true)

    LaunchedEffect(backgroundPlayEnabled) {
        PlaybackRuntimeState.backgroundPlayEnabled = backgroundPlayEnabled
        PlaybackRuntimeState.notifyPipParamsChanged()
    }

    var firebaseInitAttempt by remember { mutableIntStateOf(0) }
    val authResult = remember(context, firebaseInitAttempt) {
        runCatching {
            if (!ensureFirebaseInitialized(context)) {
                error("Default FirebaseApp is not initialized (missing app/google-services.json).")
            }
            Firebase.auth
        }.onFailure { err ->
            Log.e("MainActivity", "FirebaseAuth unavailable at startup", err)
        }
    }
    val auth = authResult.getOrNull()
    if (auth == null) {
        IpTvChannelTheme(darkTheme = darkMode) {
            FirebaseUnavailableScreen(
                reason = authResult.exceptionOrNull()?.let { "${it.javaClass.simpleName}: ${it.message.orEmpty()}" },
                onRetry = { firebaseInitAttempt++ }
            )
        }
        return
    }

    val currentUser by remember(auth) { auth.authStateFlow() }
        .collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val guestMode by preferences.guestModeFlow.collectAsStateWithLifecycle(initialValue = false)

    val coroutineScope = rememberCoroutineScope()
    val updateRepository = remember(context, firebaseInitAttempt) {
        runCatching {
            val appCtx = context.applicationContext ?: context
            val dbId = appCtx.getString(R.string.firestore_database_id)
            val db = FirebaseFirestore.getInstance(dbId)
            runCatching {
                val memoryBudget = DeviceMemoryProfile.budgetForContext(appCtx)
                val settings = FirebaseFirestoreSettings.Builder()
                    .setLocalCacheSettings(
                        PersistentCacheSettings.newBuilder()
                            .setSizeBytes(memoryBudget.firestoreCacheBytes)
                            .build()
                    )
                    .build()
                db.firestoreSettings = settings
            }
            AppUpdateRepository(db)
        }.onFailure { err ->
            Log.w("MainActivity", "Firestore update repository unavailable at startup", err)
        }.getOrNull()
    }
    var availableUpdate by remember { mutableStateOf<AppUpdateInfo?>(null) }
    var dismissedUpdateCode by rememberSaveable { mutableIntStateOf(-1) }
    var showUpdateDialog by remember { mutableStateOf(false) }
    var latestLiveSyncVersion by remember { mutableStateOf(0L) }
    var liveSyncInitialized by remember { mutableStateOf(false) }

    fun triggerUpdateCheck(manual: Boolean) {
        val repo = updateRepository ?: run {
            if (manual) {
                Toast.makeText(
                    context,
                    "Update service is temporarily unavailable.",
                    Toast.LENGTH_SHORT
                ).show()
            }
            return
        }
        coroutineScope.launch {
            val result = repo.fetchLatestUpdate()
            result.onSuccess { info ->
                if (info != null && AppUpdatePolicy.isUpdateAvailable(BuildConfig.VERSION_CODE, info)) {
                    availableUpdate = info
                    val isForced = AppUpdatePolicy.isForceUpdateRequired(BuildConfig.VERSION_CODE, info)
                    if (manual || isForced || dismissedUpdateCode != info.latestVersionCode) {
                        showUpdateDialog = true
                    }
                } else if (manual) {
                    val label = AppUpdatePolicy.formatVersionLabel(
                        BuildConfig.VERSION_NAME,
                        BuildConfig.VERSION_CODE
                    )
                    Toast.makeText(
                        context,
                        "App is up to date ($label)",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }.onFailure {
                if (manual) {
                    Toast.makeText(
                        context,
                        "Could not check for updates right now. Please try again.",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
    }

    LaunchedEffect(updateRepository) {
        val repo = updateRepository ?: return@LaunchedEffect
        delay(1_200L)
        repo.observeLatestUpdate().collect { info ->
            if (info != null && AppUpdatePolicy.isUpdateAvailable(BuildConfig.VERSION_CODE, info)) {
                availableUpdate = info
                val isForced = AppUpdatePolicy.isForceUpdateRequired(BuildConfig.VERSION_CODE, info)
                if (isForced || dismissedUpdateCode != info.latestVersionCode) {
                    showUpdateDialog = true
                }
            }
        }
    }

    LaunchedEffect(updateRepository) {
        val repo = updateRepository ?: return@LaunchedEffect
        repo.observeLiveSync().collect { signal ->
            if (signal != null && signal.syncVersion > 0L) {
                if (!liveSyncInitialized) {
                    liveSyncInitialized = true
                    latestLiveSyncVersion = signal.syncVersion
                } else if (signal.syncVersion > latestLiveSyncVersion) {
                    latestLiveSyncVersion = signal.syncVersion
                    if (signal.message.isNotBlank()) {
                        Toast.makeText(
                            context,
                            "Live Update Applied: ${signal.message}",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            } else if (!liveSyncInitialized) {
                liveSyncInitialized = true
            }
        }
    }

    LaunchedEffect(currentUser?.uid) {
        if (currentUser != null) {
            preferences.setGuestMode(false)
        }
    }

    LaunchedEffect(currentUser != null, guestMode) {
        if (currentUser != null || guestMode) {
            delay(1_500L)
            runCatching {
                com.example.playback.LivePlayerSessionManager.warmUp(context.applicationContext)
            }.onFailure { err ->
                Log.w("MainActivity", "Deferred MediaController warm-up failed", err)
            }
        }
    }

    IpTvChannelTheme(darkTheme = darkMode) {
        val user = currentUser
        if (user != null) {
            key(user.uid) {
                val iptvViewModel: IptvViewModel = viewModel(
                    key = user.uid,
                    factory = viewModelFactory {
                        initializer {
                            val app = checkNotNull(this[APPLICATION_KEY])
                            val memoryBudget = DeviceMemoryProfile.budgetForContext(app)
                            val dbId = app.getString(R.string.firestore_database_id)
                            val db = FirebaseFirestore.getInstance(dbId)
                            runCatching {
                                val settings = FirebaseFirestoreSettings.Builder()
                                    .setLocalCacheSettings(
                                        PersistentCacheSettings.newBuilder()
                                            .setSizeBytes(memoryBudget.firestoreCacheBytes)
                                            .build()
                                    )
                                    .build()
                                db.firestoreSettings = settings
                            }
                            val localRepo = LocalChannelCatalogRepository(
                                ChannelCatalogDatabase.getInstance(app).channelDao()
                            )
                            IptvViewModel(
                                repository = IptvRepository(db),
                                preferences = AppPreferences(app),
                                currentUser = user,
                                bundledCatalogLoader = {
                                    BundledCatalogAssetLoader.loadGlobalCatalog(app, maxTotal = Int.MAX_VALUE)
                                },
                                localCatalogRepository = localRepo,
                                localSeedRunner = {
                                    localRepo.ensureBundledCatalogSeeded(app)
                                },
                                fullCatalogLoader = {
                                    BundledCatalogAssetLoader.loadFullCombinedCatalog(app)
                                }
                            )
                        }
                    }
                )
                IptvAppShell(
                    firebaseUser = user,
                    viewModel = iptvViewModel,
                    widthSizeClass = widthSizeClass,
                    liveSyncVersion = latestLiveSyncVersion,
                    onCheckForUpdates = { triggerUpdateCheck(manual = true) }
                )
            }
        } else if (guestMode) {
            val guestViewModel: GuestViewModel = viewModel(
                key = "guest",
                factory = viewModelFactory {
                    initializer {
                        val app = checkNotNull(this[APPLICATION_KEY])
                        val memoryBudget = DeviceMemoryProfile.budgetForContext(app)
                        val localRepo = LocalChannelCatalogRepository(
                            ChannelCatalogDatabase.getInstance(app).channelDao()
                        )
                        GuestViewModel(
                            preferences = AppPreferences(app),
                            memoryBudget = memoryBudget,
                            bundledCatalogLoader = {
                                BundledCatalogAssetLoader.loadGlobalCatalog(app, maxTotal = Int.MAX_VALUE)
                            },
                            localCatalogRepository = localRepo,
                            localSeedRunner = {
                                localRepo.ensureBundledCatalogSeeded(app)
                            },
                            fullCatalogLoader = {
                                BundledCatalogAssetLoader.loadFullCombinedCatalog(app)
                            }
                        )
                    }
                }
            )
            GuestAppShell(
                viewModel = guestViewModel,
                widthSizeClass = widthSizeClass,
                onRequestSignIn = { coroutineScope.launch { preferences.setGuestMode(false) } },
                onCheckForUpdates = { triggerUpdateCheck(manual = true) }
            )
        } else {
            AuthScreen(
                onAuthSuccess = { coroutineScope.launch { preferences.setGuestMode(false) } },
                onContinueAsGuest = { coroutineScope.launch { preferences.setGuestMode(true) } }
            )
        }

        val pendingUpdate = availableUpdate
        var isDownloadingUpdate by remember(pendingUpdate?.latestVersionCode) { mutableStateOf(false) }
        var downloadProgressVal by remember(pendingUpdate?.latestVersionCode) { mutableFloatStateOf(0f) }
        var downloadBytesText by remember(pendingUpdate?.latestVersionCode) { mutableStateOf("") }
        var downloadStatusText by remember(pendingUpdate?.latestVersionCode) { mutableStateOf("Connecting securely...") }
        var downloadErrorText by remember(pendingUpdate?.latestVersionCode) { mutableStateOf<String?>(null) }
        var downloadJob by remember(pendingUpdate?.latestVersionCode) { mutableStateOf<Job?>(null) }

        if (showUpdateDialog && pendingUpdate != null) {
            AppUpdateDialog(
                info = pendingUpdate,
                currentVersionName = BuildConfig.VERSION_NAME,
                currentVersionCode = BuildConfig.VERSION_CODE,
                isDownloading = isDownloadingUpdate,
                downloadProgress = downloadProgressVal,
                downloadBytesText = downloadBytesText,
                downloadStatusText = downloadStatusText,
                downloadError = downloadErrorText,
                onCancelDownload = {
                    downloadJob?.cancel()
                    downloadJob = null
                    isDownloadingUpdate = false
                    downloadStatusText = "Cancelled"
                    downloadErrorText = "Download cancelled."
                },
                onOpenInstallSettings = {
                    AppUpdateInstaller.openUnknownSourcesSettings(context)
                },
                onUpdateNow = {
                    downloadErrorText = null
                    isDownloadingUpdate = true
                    downloadProgressVal = 0f
                    downloadStatusText = "Connecting securely..."
                    downloadBytesText = "Preparing HTTPS download..."
                    downloadJob = coroutineScope.launch {
                        AppUpdateInstaller.downloadAndInstallApk(
                            context = context,
                            info = pendingUpdate,
                            onStatus = { status ->
                                downloadStatusText = status
                            },
                            onProgress = { prog, downloaded, total ->
                                downloadProgressVal = prog
                                downloadBytesText = if (total > 0L) {
                                    "${downloaded / 1024} KB / ${total / 1024} KB"
                                } else {
                                    "${downloaded / 1024} KB downloaded"
                                }
                            },
                            onError = { err ->
                                isDownloadingUpdate = false
                                downloadErrorText = err
                                if (AppUpdatePolicy.isSecurityVerificationError(err)) {
                                    Toast.makeText(
                                        context,
                                        "Update blocked for security: $err",
                                        Toast.LENGTH_LONG
                                    ).show()
                                } else {
                                    Toast.makeText(
                                        context,
                                        err,
                                        Toast.LENGTH_LONG
                                    ).show()
                                }
                            },
                            onSuccess = {
                                isDownloadingUpdate = false
                                showUpdateDialog = false
                            }
                        )
                    }
                },
                onDismiss = {
                    val isForced = AppUpdatePolicy.isForceUpdateRequired(BuildConfig.VERSION_CODE, pendingUpdate)
                    if (!isForced && !isDownloadingUpdate) {
                        dismissedUpdateCode = pendingUpdate.latestVersionCode
                        showUpdateDialog = false
                    }
                }
            )
        }
    }
}
