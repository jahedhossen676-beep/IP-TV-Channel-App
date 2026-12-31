package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.preferences.AppPreferences
import com.example.update.AppUpdateBackgroundCoordinator
import com.example.update.AppUpdateInfo
import com.example.update.AppUpdateInstaller
import com.example.update.AppUpdateNotifier
import com.example.update.AutoUpdateStage
import com.example.update.GitHubReleaseUpdateChecker
import com.example.update.UpdateSourceOrigin
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.concurrent.atomic.AtomicInteger

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class GitHubAutoUpdateCoordinatorTest {

    private lateinit var context: Context
    private lateinit var preferences: AppPreferences

    private val sampleSha = "11b32d48d6f4f68a93edefc38169e1d83f012ca25a3899e65408c93837be895a"

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        preferences = AppPreferences(context)
        AppUpdateInstaller.cleanupStaleApks(context, keepVersionCode = null)
    }

    @Test
    fun `parses GitHub release tag, asset SHA-256 digest, and direct HTTPS APK URL`() {
        val json = """
            {
              "tag_name": "v1.3-b4",
              "name": "IP TV Channel v1.3 (build 4)",
              "draft": false,
              "prerelease": false,
              "published_at": "2026-12-30T08:00:00Z",
              "body": "**Debug APK Release**\n- **Version Name:** `1.3`\n- **Version Code:** `4`\n- **SHA-256 Checksum:** `$sampleSha`\nPlayback boost & fast channel search.",
              "assets": [
                {
                  "name": "app-debug.apk",
                  "state": "uploaded",
                  "size": 38120560,
                  "digest": "sha256:$sampleSha",
                  "browser_download_url": "https://github.com/jahedhossen676-beep/IP-TV-Channel-App/releases/download/v1.3-b4/app-debug.apk"
                },
                {
                  "name": "app-debug.apk.sha256",
                  "state": "uploaded",
                  "size": 80,
                  "browser_download_url": "https://github.com/jahedhossen676-beep/IP-TV-Channel-App/releases/download/v1.3-b4/app-debug.apk.sha256"
                }
              ]
            }
        """.trimIndent()

        val parsed = GitHubReleaseUpdateChecker.parseSingleReleaseJson(json)
        assertNotNull(parsed)
        val info = parsed!!.info!!
        assertEquals(4, info.latestVersionCode)
        assertEquals("1.3", info.latestVersionName)
        assertEquals(sampleSha, info.sha256)
        assertEquals(38120560L, info.fileSize)
        assertEquals(
            "https://github.com/jahedhossen676-beep/IP-TV-Channel-App/releases/download/v1.3-b4/app-debug.apk",
            info.updateUrl
        )
        assertTrue(info.releaseNotes.contains("Playback boost"))
    }

    @Test
    fun `parses safe CI revision release tag and ignores draft releases`() {
        val revisionArray = """
            [
              {
                "tag_name": "v1.4-b5",
                "draft": true,
                "prerelease": false,
                "assets": [{"name":"app-debug.apk","state":"uploaded","browser_download_url":"https://github.com/a/b/releases/download/v1.4-b5/app-debug.apk"}]
              },
              {
                "tag_name": "v1.3-b4-r18-$sampleSha",
                "name": "IP TV Channel v1.3 (build 4, rev 18)",
                "draft": false,
                "prerelease": false,
                "body": "- **SHA-256 Checksum:** `$sampleSha`",
                "assets": [
                  {
                    "name": "app-debug.apk",
                    "state": "uploaded",
                    "size": 37900000,
                    "browser_download_url": "https://github.com/jahedhossen676-beep/IP-TV-Channel-App/releases/download/v1.3-b4-r18-$sampleSha/app-debug.apk"
                  }
                ]
              }
            ]
        """.trimIndent()

        val parsed = GitHubReleaseUpdateChecker.parseReleasesArrayJson(revisionArray)
        assertNotNull(parsed)
        val info = parsed!!.info!!
        assertEquals(4, info.latestVersionCode)
        assertEquals("1.3", info.latestVersionName)
        assertEquals(sampleSha, info.sha256)
    }

    @Test
    fun `mergeUpdateSources keeps GitHub direct APK URL and merges Firestore forceUpdate policy`() {
        val gh = AppUpdateInfo(
            latestVersionCode = 5,
            latestVersionName = "1.4",
            updateTitle = "IP TV Channel v1.4",
            releaseNotes = "Auto background updater",
            updateUrl = "https://github.com/jahedhossen676-beep/IP-TV-Channel-App/releases/download/v1.4-b5/app-debug.apk",
            sha256 = sampleSha,
            fileSize = 38_000_000L
        )
        val fs = AppUpdateInfo(
            latestVersionCode = 5,
            latestVersionName = "1.4",
            updateTitle = "Critical Update",
            releaseNotes = "Mandatory stream security upgrade",
            updateUrl = "https://example.com/fallback.apk",
            forceUpdate = true,
            minSupportedVersion = 4
        )
        val (merged, origin) = GitHubReleaseUpdateChecker.mergeUpdateSources(
            currentVersionCode = 3,
            githubInfo = gh,
            firestoreInfo = fs
        )
        assertNotNull(merged)
        assertEquals(UpdateSourceOrigin.GITHUB_AND_FIRESTORE, origin)
        assertEquals(gh.updateUrl, merged!!.updateUrl)
        assertEquals(sampleSha, merged.sha256)
        assertTrue(merged.forceUpdate)
        assertEquals(4, merged.minSupportedVersion)
        assertEquals("Critical Update", merged.updateTitle)
    }

    @Test
    fun `auto check downloads once, shows Update Ready notification, never auto-installs, and deduplicates repeat checks`() = runTest {
        preferences.clearCachedReadyUpdate()
        val downloadCalls = AtomicInteger(0)
        val progressCalls = AtomicInteger(0)
        val readyNotifCalls = AtomicInteger(0)
        val installerLaunchCalls = AtomicInteger(0)

        val remoteUpdate = AppUpdateInfo(
            latestVersionCode = 4,
            latestVersionName = "1.3",
            updateTitle = "IP TV Channel v1.3",
            updateUrl = "https://github.com/jahedhossen676-beep/IP-TV-Channel-App/releases/download/v1.3-b4/app-debug.apk",
            sha256 = sampleSha,
            fileSize = 128L
        )

        val coordinator = AppUpdateBackgroundCoordinator(
            context = context,
            preferences = preferences,
            currentVersionCodeProvider = { 3 },
            currentVersionNameProvider = { "1.2" },
            githubReleaseFetcher = { Result.success(remoteUpdate) },
            apkVerifier = { file, info ->
                if (file.isFile) {
                    AppUpdateInstaller.ApkVerificationResult.Verified(
                        apkFile = file,
                        sha256Hex = sampleSha,
                        versionCode = info.latestVersionCode.toLong(),
                        packageName = context.packageName
                    )
                } else {
                    AppUpdateInstaller.ApkVerificationResult.Failed("Missing file")
                }
            },
            apkDownloader = { info, targetFile, onProgress, _, _ ->
                downloadCalls.incrementAndGet()
                targetFile.parentFile?.mkdirs()
                targetFile.writeText("fake-verified-apk-bytes")
                onProgress(0.5f, 64L, 128L)
                onProgress(1.0f, 128L, 128L)
                AppUpdateInstaller.ApkVerificationResult.Verified(
                    apkFile = targetFile,
                    sha256Hex = sampleSha,
                    versionCode = info.latestVersionCode.toLong(),
                    packageName = context.packageName
                )
            },
            canInstallPackagesProvider = { true },
            installerLauncher = { _ ->
                installerLaunchCalls.incrementAndGet()
                true
            },
            isOnlineProvider = { true },
            postProgressNotification = { _, _, _, _, _ -> progressCalls.incrementAndGet() },
            postReadyNotification = { _, _ -> readyNotifCalls.incrementAndGet() },
            postErrorNotification = { _, _ -> },
            clearNotifications = {},
            ioDispatcher = Dispatchers.Unconfined,
            mainDispatcher = Dispatchers.Unconfined,
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        )

        coordinator.checkAndSync(manual = false).join()

        assertEquals(1, downloadCalls.get())
        assertTrue(progressCalls.get() >= 1)
        assertEquals(1, readyNotifCalls.get())
        assertEquals(0, installerLaunchCalls.get())
        assertEquals(AutoUpdateStage.READY_TO_INSTALL, coordinator.uiState.value.stage)
        assertEquals(4, coordinator.uiState.value.readyVersionCode)

        // Second check for the exact same version must NOT re-download
        coordinator.checkAndSync(manual = false).join()
        assertEquals(1, downloadCalls.get())
        assertEquals(AutoUpdateStage.READY_TO_INSTALL, coordinator.uiState.value.stage)

        // Tapping Update Ready notification or existing Settings Update button opens Android installer
        coordinator.onNotificationAction(AppUpdateNotifier.ACTION_INSTALL_READY_UPDATE, context)?.join()
        assertEquals(1, installerLaunchCalls.get())
    }

    @Test
    fun `blocks install when security verification fails or install permission is missing`() = runTest {
        preferences.clearCachedReadyUpdate()
        val installerLaunchCalls = AtomicInteger(0)
        var installPermissionGranted = false
        var securityShouldPass = true

        val remoteUpdate = AppUpdateInfo(
            latestVersionCode = 5,
            latestVersionName = "1.4",
            updateTitle = "IP TV Channel v1.4",
            updateUrl = "https://github.com/jahedhossen676-beep/IP-TV-Channel-App/releases/download/v1.4-b5/app-debug.apk",
            sha256 = sampleSha,
            fileSize = 64L
        )

        val coordinator = AppUpdateBackgroundCoordinator(
            context = context,
            preferences = preferences,
            currentVersionCodeProvider = { 3 },
            currentVersionNameProvider = { "1.2" },
            githubReleaseFetcher = { Result.success(remoteUpdate) },
            apkVerifier = { file, info ->
                if (!securityShouldPass) {
                    AppUpdateInstaller.ApkVerificationResult.Failed(
                        "Signing certificate mismatch! The downloaded APK is signed with a different key."
                    )
                } else if (file.isFile) {
                    AppUpdateInstaller.ApkVerificationResult.Verified(
                        apkFile = file,
                        sha256Hex = sampleSha,
                        versionCode = info.latestVersionCode.toLong(),
                        packageName = context.packageName
                    )
                } else {
                    AppUpdateInstaller.ApkVerificationResult.Failed("Missing file")
                }
            },
            apkDownloader = { info, targetFile, _, _, _ ->
                targetFile.parentFile?.mkdirs()
                targetFile.writeText("verified-apk")
                AppUpdateInstaller.ApkVerificationResult.Verified(
                    apkFile = targetFile,
                    sha256Hex = sampleSha,
                    versionCode = info.latestVersionCode.toLong(),
                    packageName = context.packageName
                )
            },
            canInstallPackagesProvider = { installPermissionGranted },
            installerLauncher = { _ ->
                installerLaunchCalls.incrementAndGet()
                true
            },
            isOnlineProvider = { true },
            postProgressNotification = { _, _, _, _, _ -> },
            postReadyNotification = { _, _ -> },
            postErrorNotification = { _, _ -> },
            clearNotifications = {},
            ioDispatcher = Dispatchers.Unconfined,
            mainDispatcher = Dispatchers.Unconfined,
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        )

        coordinator.checkAndSync(manual = false).join()
        assertEquals(AutoUpdateStage.READY_TO_INSTALL, coordinator.uiState.value.stage)

        // Without Android install permission, tapping button requests permission and does NOT launch installer
        coordinator.onUserInstallOrUpdateAction(context)?.join()
        assertEquals(0, installerLaunchCalls.get())
        assertEquals(AutoUpdateStage.PERMISSION_REQUIRED, coordinator.uiState.value.stage)
        assertTrue(coordinator.uiState.value.shouldShowDialog)

        // If APK fails 4-gate check (SHA/package/version/signature) before install, block completely
        installPermissionGranted = true
        coordinator.refreshInstallPermissionOnResume()
        assertEquals(AutoUpdateStage.READY_TO_INSTALL, coordinator.uiState.value.stage)

        securityShouldPass = false
        coordinator.onUserInstallOrUpdateAction(context)?.join()
        assertEquals(0, installerLaunchCalls.get())
        assertEquals(AutoUpdateStage.ERROR, coordinator.uiState.value.stage)
        assertNull(coordinator.uiState.value.readyApkPath)
    }

    @Test
    fun `offline check sets retryable error and retry succeeds once online`() = runTest {
        preferences.clearCachedReadyUpdate()
        var online = false
        val remoteUpdate = AppUpdateInfo(
            latestVersionCode = 6,
            latestVersionName = "1.5",
            updateTitle = "IP TV Channel v1.5",
            updateUrl = "https://github.com/jahedhossen676-beep/IP-TV-Channel-App/releases/download/v1.5-b6/app-debug.apk",
            sha256 = sampleSha,
            fileSize = 32L
        )

        val coordinator = AppUpdateBackgroundCoordinator(
            context = context,
            preferences = preferences,
            currentVersionCodeProvider = { 3 },
            currentVersionNameProvider = { "1.2" },
            githubReleaseFetcher = { Result.success(remoteUpdate) },
            apkVerifier = { file, info ->
                if (file.isFile) {
                    AppUpdateInstaller.ApkVerificationResult.Verified(
                        file, sampleSha, info.latestVersionCode.toLong(), context.packageName
                    )
                } else {
                    AppUpdateInstaller.ApkVerificationResult.Failed("Missing file")
                }
            },
            apkDownloader = { info, targetFile, _, _, _ ->
                targetFile.parentFile?.mkdirs()
                targetFile.writeText("ok")
                AppUpdateInstaller.ApkVerificationResult.Verified(
                    targetFile, sampleSha, info.latestVersionCode.toLong(), context.packageName
                )
            },
            canInstallPackagesProvider = { true },
            installerLauncher = { true },
            isOnlineProvider = { online },
            postProgressNotification = { _, _, _, _, _ -> },
            postReadyNotification = { _, _ -> },
            postErrorNotification = { _, _ -> },
            clearNotifications = {},
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        )

        coordinator.checkAndSync(manual = true).join()
        assertEquals(AutoUpdateStage.ERROR, coordinator.uiState.value.stage)
        assertFalse(coordinator.uiState.value.errorMessage.isNullOrBlank())

        online = true
        coordinator.retryDownload().join()
        assertEquals(AutoUpdateStage.READY_TO_INSTALL, coordinator.uiState.value.stage)
        assertEquals(6, coordinator.uiState.value.readyVersionCode)
    }

    @Test
    fun `verifyApkFileIntegrity rejects missing SHA-256 and empty or non-APK files`() {
        val dummyFile = File(context.cacheDir, "corrupt_test.apk").apply {
            writeText("not-a-valid-android-apk")
        }
        val infoWithoutSha = AppUpdateInfo(
            latestVersionCode = 4,
            latestVersionName = "1.3",
            updateUrl = "https://github.com/jahedhossen676-beep/IP-TV-Channel-App/releases/download/v1.3-b4/app-debug.apk",
            sha256 = ""
        )
        val missingShaRes = AppUpdateInstaller.verifyApkFileIntegrity(
            context = context,
            apkFile = dummyFile,
            expectedInfo = infoWithoutSha,
            requireExpectedSha256 = true
        )
        assertTrue(missingShaRes is AppUpdateInstaller.ApkVerificationResult.Failed)
        assertTrue((missingShaRes as AppUpdateInstaller.ApkVerificationResult.Failed).reason.contains("SHA-256"))

        val computed = AppUpdateInstaller.computeFileSha256(dummyFile)!!
        val infoWithMatchingSha = infoWithoutSha.copy(sha256 = computed)
        val invalidApkRes = AppUpdateInstaller.verifyApkFileIntegrity(
            context = context,
            apkFile = dummyFile,
            expectedInfo = infoWithMatchingSha,
            requireExpectedSha256 = true
        )
        assertTrue(invalidApkRes is AppUpdateInstaller.ApkVerificationResult.Failed)
        assertTrue((invalidApkRes as AppUpdateInstaller.ApkVerificationResult.Failed).reason.contains("not a valid Android APK"))
        dummyFile.delete()
    }

    @Test
    fun `user-facing uiState and sanitized release notes never expose GitHub, SHA-256, APK URL, or signature details`() = runTest {
        preferences.clearCachedReadyUpdate()
        val releaseNotesWithCiSpam = """
            **Debug APK Release**
            - **Build Status:** Success
            - **Application ID:** `com.aistudio.iptvchannel.rxkwzp`
            - **Version Name:** `1.9`
            - **Version Code:** `10`
            - **SHA-256 Checksum:** `$sampleSha`
            - **Download URL:** https://github.com/jahedhossen676-beep/IP-TV-Channel-App/releases/download/v1.9-b10/app-debug.apk
            Smoother channel switching & bug fixes.
        """.trimIndent()
        val cleanedNotes = GitHubReleaseUpdateChecker.sanitizeReleaseNotesForUser(releaseNotesWithCiSpam)
        assertTrue(cleanedNotes.contains("Smoother channel switching"))
        assertFalse(cleanedNotes.contains("github", ignoreCase = true))
        assertFalse(cleanedNotes.contains("sha-256", ignoreCase = true))
        assertFalse(cleanedNotes.contains(sampleSha))
        assertFalse(cleanedNotes.contains("app-debug.apk", ignoreCase = true))
        assertFalse(cleanedNotes.contains("https://", ignoreCase = true))

        val remoteUpdate = AppUpdateInfo(
            latestVersionCode = 10,
            latestVersionName = "1.9",
            updateTitle = GitHubReleaseUpdateChecker.sanitizeUpdateTitleForUser("Debug APK v1.9", "1.9"),
            releaseNotes = cleanedNotes,
            updateUrl = "https://github.com/jahedhossen676-beep/IP-TV-Channel-App/releases/download/v1.9-b10/app-debug.apk",
            sha256 = sampleSha,
            fileSize = 256L
        )
        assertEquals("Update Available", remoteUpdate.updateTitle)

        var lastNotifStatus = ""
        val coordinator = AppUpdateBackgroundCoordinator(
            context = context,
            preferences = preferences,
            currentVersionCodeProvider = { 3 },
            currentVersionNameProvider = { "1.2" },
            githubReleaseFetcher = { Result.success(remoteUpdate) },
            apkVerifier = { file, info ->
                AppUpdateInstaller.ApkVerificationResult.Verified(
                    apkFile = file,
                    sha256Hex = sampleSha,
                    versionCode = info.latestVersionCode.toLong(),
                    packageName = context.packageName
                )
            },
            apkDownloader = { info, targetFile, onProgress, onStatus, _ ->
                targetFile.parentFile?.mkdirs()
                targetFile.writeText("verified-apk")
                onProgress(0.5f, 128L, 256L)
                onStatus("Verifying SHA-256 & APK signature...")
                onProgress(1.0f, 256L, 256L)
                AppUpdateInstaller.ApkVerificationResult.Verified(
                    apkFile = targetFile,
                    sha256Hex = sampleSha,
                    versionCode = info.latestVersionCode.toLong(),
                    packageName = context.packageName
                )
            },
            canInstallPackagesProvider = { true },
            installerLauncher = { true },
            isOnlineProvider = { true },
            postProgressNotification = { _, _, _, _, status -> lastNotifStatus = status },
            postReadyNotification = { _, _ -> },
            postErrorNotification = { _, _ -> },
            clearNotifications = {},
            ioDispatcher = Dispatchers.Unconfined,
            mainDispatcher = Dispatchers.Unconfined,
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        )

        coordinator.checkAndSync(manual = false).join()
        val ui = coordinator.uiState.value
        val admin = coordinator.adminDiagnostics.value

        assertEquals(AutoUpdateStage.READY_TO_INSTALL, ui.stage)
        assertFalse(ui.statusText.contains("SHA", ignoreCase = true))
        assertFalse(ui.statusText.contains("GitHub", ignoreCase = true))
        assertFalse(ui.statusText.contains("signature", ignoreCase = true))
        assertFalse(lastNotifStatus.contains("SHA", ignoreCase = true))
        assertFalse(lastNotifStatus.contains("signature", ignoreCase = true))

        // Admin diagnostics preserves full 4-gate verification telemetry
        assertTrue(admin.sha256Verified)
        assertTrue(admin.packageNameVerified)
        assertTrue(admin.versionCodeVerified)
        assertTrue(admin.signingCertVerified)
        assertEquals(sampleSha, admin.sha256Actual)
        assertEquals(UpdateSourceOrigin.GITHUB_RELEASES, admin.sourceOrigin)
        assertEquals(remoteUpdate.updateUrl, admin.downloadUrl)
    }

    @Test
    fun `security failure sanitizes regular user error while storing technical reason in adminDiagnostics`() = runTest {
        preferences.clearCachedReadyUpdate()
        val remoteUpdate = AppUpdateInfo(
            latestVersionCode = 11,
            latestVersionName = "2.0",
            updateTitle = "Update Available",
            updateUrl = "https://github.com/jahedhossen676-beep/IP-TV-Channel-App/releases/download/v2.0-b11/app-debug.apk",
            sha256 = sampleSha,
            fileSize = 64L
        )
        val rawFailure = "SHA-256 Checksum mismatch! Expected $sampleSha, got deadbeef. Installation blocked for security."

        val coordinator = AppUpdateBackgroundCoordinator(
            context = context,
            preferences = preferences,
            currentVersionCodeProvider = { 3 },
            currentVersionNameProvider = { "1.2" },
            githubReleaseFetcher = { Result.success(remoteUpdate) },
            apkDownloader = { _, _, _, _, _ ->
                AppUpdateInstaller.ApkVerificationResult.Failed(rawFailure)
            },
            isOnlineProvider = { true },
            postProgressNotification = { _, _, _, _, _ -> },
            postReadyNotification = { _, _ -> },
            postErrorNotification = { _, _ -> },
            clearNotifications = {},
            ioDispatcher = Dispatchers.Unconfined,
            mainDispatcher = Dispatchers.Unconfined,
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        )

        coordinator.checkAndSync(manual = true).join()
        val ui = coordinator.uiState.value
        val admin = coordinator.adminDiagnostics.value

        assertEquals(AutoUpdateStage.ERROR, ui.stage)
        val userMsg = ui.errorMessage.orEmpty()
        assertFalse(userMsg.contains("SHA-256", ignoreCase = true))
        assertFalse(userMsg.contains(sampleSha))
        assertFalse(userMsg.contains("checksum", ignoreCase = true))
        assertFalse(userMsg.contains("github", ignoreCase = true))

        assertEquals(rawFailure, admin.lastTechnicalError)
        assertFalse(admin.sha256Verified)
    }

    @Test
    fun `parseCategorizedReleaseNotes groups real sections and never fabricates fallback text when empty`() {
        val rawBody = """
            **Debug APK Release**
            - **SHA-256 Checksum:** `$sampleSha`
            - **Download URL:** https://github.com/jahedhossen676-beep/IP-TV-Channel-App/releases/download/v2.1-b12/app-debug.apk
            ### New Features:
            - Live Picture-in-Picture mini player controls
            ### Performance Improvements:
            - Faster cold start & channel switching
            ### Bug Fixes:
            - Fixed intermittent buffering on HLS streams
            ### Security Improvements:
            - Hardened update package verification
        """.trimIndent()

        val categories = GitHubReleaseUpdateChecker.parseCategorizedReleaseNotes(rawBody)
        assertEquals(4, categories.size)
        assertEquals("New Features", categories[0].category.title)
        assertEquals(listOf("Live Picture-in-Picture mini player controls"), categories[0].items)
        assertEquals("Performance Improvements", categories[1].category.title)
        assertEquals("Bug Fixes", categories[2].category.title)
        assertEquals("Security Improvements", categories[3].category.title)

        // When release body only contains technical metadata, return empty (never fabricate notes)
        val technicalOnly = """
            - **Version Name:** `2.1`
            - **Version Code:** `12`
            - **SHA-256 Checksum:** `$sampleSha`
        """.trimIndent()
        assertEquals("", GitHubReleaseUpdateChecker.sanitizeReleaseNotesForUser(technicalOnly))
        assertTrue(GitHubReleaseUpdateChecker.parseCategorizedReleaseNotes(technicalOnly).isEmpty())
    }

    @Test
    fun `update history records real Update Ready, Install Started, and Installed transitions`() = runTest {
        preferences.clearCachedReadyUpdate()
        val remoteUpdate = AppUpdateInfo(
            latestVersionCode = 15,
            latestVersionName = "2.5",
            updateTitle = "Update Available",
            updateUrl = "https://github.com/jahedhossen676-beep/IP-TV-Channel-App/releases/download/v2.5-b15/app-debug.apk",
            sha256 = sampleSha,
            fileSize = 128L
        )

        val coordinator = AppUpdateBackgroundCoordinator(
            context = context,
            preferences = preferences,
            currentVersionCodeProvider = { 10 },
            currentVersionNameProvider = { "2.0" },
            githubReleaseFetcher = { Result.success(remoteUpdate) },
            apkVerifier = { file, info ->
                AppUpdateInstaller.ApkVerificationResult.Verified(
                    apkFile = file,
                    sha256Hex = sampleSha,
                    versionCode = info.latestVersionCode.toLong(),
                    packageName = context.packageName
                )
            },
            apkDownloader = { info, targetFile, _, _, _ ->
                targetFile.parentFile?.mkdirs()
                targetFile.writeText("verified-apk")
                AppUpdateInstaller.ApkVerificationResult.Verified(
                    apkFile = targetFile,
                    sha256Hex = sampleSha,
                    versionCode = info.latestVersionCode.toLong(),
                    packageName = context.packageName
                )
            },
            canInstallPackagesProvider = { true },
            installerLauncher = { true },
            isOnlineProvider = { true },
            postProgressNotification = { _, _, _, _, _ -> },
            postReadyNotification = { _, _ -> },
            postErrorNotification = { _, _ -> },
            clearNotifications = {},
            ioDispatcher = Dispatchers.Unconfined,
            mainDispatcher = Dispatchers.Unconfined,
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        )

        coordinator.checkAndSync(manual = false).join()
        val readyEntry = coordinator.uiState.value.updateHistory.firstOrNull { it.newVersionCode == 15 }
        assertNotNull(readyEntry)
        assertEquals("v2.0 (10)", readyEntry!!.previousVersionLabel)
        assertEquals("v2.5 (15)", readyEntry.newVersionLabel)
        assertEquals("Update Ready", readyEntry.status)

        coordinator.onUserInstallOrUpdateAction(context)?.join()
        val installEntry = coordinator.uiState.value.updateHistory.firstOrNull { it.newVersionCode == 15 }
        assertNotNull(installEntry)
        assertEquals("Install Started", installEntry!!.status)

        preferences.markVersionInstalledInHistory(currentVersionCode = 15, nowMs = 9_999_999L)
        val installedEntry = coordinator.uiState.value.updateHistory.firstOrNull { it.newVersionCode == 15 }
        assertNotNull(installedEntry)
        assertEquals("Installed", installedEntry!!.status)
    }
}
