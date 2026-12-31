package com.example.ui.screens.profile

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import com.example.data.local.LocalCatalogStats
import com.example.playback.DeveloperDiagnosticsState
import com.example.playback.VideoQualityPreference
import com.example.settings.AppCacheCleaner
import com.example.settings.AppThemeMode
import com.example.settings.AppUserSettings
import com.example.settings.SettingsAccountSummary
import com.example.settings.SettingsExperienceMode
import com.example.ui.strings.AppLanguage
import com.example.ui.strings.LocalizedText
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricBlueBright
import com.example.ui.theme.ElectricBlueGlow
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.NavySurfaceElevated
import com.example.update.AppUpdatePolicy
import com.example.update.AutoUpdateStage
import com.example.update.AutoUpdateUiState
import com.example.update.UpdateHistoryListCard
import kotlinx.coroutines.launch

enum class SettingsDialogType(val title: String, val body: String) {
    APP_INFO(
        "App Information",
        "App Name: IP TV Channel\nVersion: 1.0.0\nStreaming Engine: Jetpack Media3 ExoPlayer (HLS / DASH / MP4, up to 8K UHD)\nBackground Play: MediaSessionService & Picture-in-Picture (PiP)\nCloud Backend: Firebase Firestore Enterprise & Google Sign-In"
    ),
    PRIVACY(
        "Privacy Policy",
        "IP TV Channel respects your privacy. Your Google Sign-In profile, favorite channels, and watch history are strictly isolated to your authenticated user account in Firebase Firestore. We never sell personal data or share viewing logs with third parties."
    ),
    TERMS(
        "Terms and Conditions",
        "IP TV Channel provides access strictly to authorized, free-to-air, and administrator-approved live television streams. Broadcasters retain full copyright over their content. Users agree to use the platform lawfully and respect regional broadcasting rights."
    ),
    HELP(
        "Help and Support",
        "• Stream buffering or offline? Tap 'Reconnect Stream' in the player or switch video quality from the HD icon.\n• Multi-language channels: Visit India Multi-Language or use Smart Search.\n• Managing channels: Authorized administrators can add, edit, or update stream URLs in the Admin Dashboard."
    ),
    ABOUT(
        "About IP TV Channel",
        "IP TV Channel is a global live TV streaming platform built for fast discovery across 195+ countries, crystal-clear HLS playback, dedicated Bangladesh & India hubs, 21 curated TV categories, and seamless cloud synchronization."
    )
}

private enum class SettingsSectionId(val keywords: List<String>) {
    APPEARANCE(listOf("theme", "dark", "light", "amoled", "dynamic", "custom", "color", "appearance", "থিম")),
    HOME(listOf("home", "layout", "grid", "list", "card", "logo", "corner", "favorite", "recent", "হোম")),
    PLAYER(listOf("player", "video", "quality", "8k", "pip", "background", "decoder", "buffer", "aspect", "subtitle", "audio", "orientation", "প্লেয়ার")),
    LANGUAGE(listOf("language", "region", "bengali", "bangla", "english", "date", "time", "timezone", "ভাষা")),
    NOTIFICATIONS(listOf("notification", "alert", "sound", "security", "update alert", "নোটিফিকেশন")),
    PRIVACY(listOf("privacy", "security", "lock", "pin", "pattern", "biometric", "fingerprint", "account", "logout", "প্রাইভেসি")),
    STORAGE(listOf("data", "storage", "cache", "clear", "catalog", "database", "স্টোরেজ")),
    NETWORK(listOf("network", "wifi", "mobile", "timeout", "retry", "buffer", "নেটওয়ার্ক")),
    ACCESSIBILITY(listOf("accessibility", "font", "text size", "contrast", "animation", "haptic", "touch")),
    BACKUP(listOf("backup", "export", "import", "json", "restore", "reset", "ব্যাকআপ")),
    UPDATE(listOf("update", "version", "install", "download", "history", "আপডেট")),
    QA(listOf("qa", "diagnostic", "device", "playback test")),
    ABOUT(listOf("about", "privacy policy", "terms", "help", "support", "info"))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    strings: LocalizedText,
    darkMode: Boolean,
    language: AppLanguage,
    backgroundPlayEnabled: Boolean,
    preferredQuality: VideoQualityPreference,
    onToggleDarkMode: (Boolean) -> Unit,
    onSelectLanguage: (AppLanguage) -> Unit,
    onToggleBackgroundPlay: (Boolean) -> Unit,
    onSelectPreferredQuality: (VideoQualityPreference) -> Unit,
    onBack: () -> Unit,
    onOpenDeviceQa: (() -> Unit)? = null,
    onOpenDeveloperDiagnostics: (() -> Unit)? = null,
    onCheckForUpdates: (() -> Unit)? = null,
    updateUiState: AutoUpdateUiState = AutoUpdateUiState(),
    currentVersionLabel: String = AppUpdatePolicy.formatVersionLabel(
        BuildConfig.VERSION_NAME,
        BuildConfig.VERSION_CODE
    ),
    userSettings: AppUserSettings = AppUserSettings(
        themeMode = if (darkMode) AppThemeMode.DARK else AppThemeMode.LIGHT
    ),
    onUpdateUserSettings: ((AppUserSettings) -> Unit)? = null,
    onResetAppearance: (() -> Unit)? = null,
    onResetAllPreferences: (() -> Unit)? = null,
    accountSummary: SettingsAccountSummary = SettingsAccountSummary(),
    onLogoutOrSignIn: (() -> Unit)? = null,
    localCatalogStats: LocalCatalogStats = LocalCatalogStats()
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val listState = rememberLazyListState()

    // Fallback mutable state ensures SettingsScreen remains interactive even in isolated previews/tests
    var localFallbackSettings by remember(userSettings) { mutableStateOf(userSettings) }
    val activeSettings = if (onUpdateUserSettings != null) userSettings else localFallbackSettings

    fun applySettings(updated: AppUserSettings) {
        if (onUpdateUserSettings != null) {
            onUpdateUserSettings(updated)
        } else {
            localFallbackSettings = updated
        }
    }

    fun showFeedback(message: String) {
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(message)
        }
    }

    var searchQuery by remember { mutableStateOf("") }
    var activeDialog by remember { mutableStateOf<SettingsDialogType?>(null) }
    var devUnlockTaps by remember { mutableIntStateOf(0) }

    val isAdvancedMode = activeSettings.settingsMode == SettingsExperienceMode.ADVANCED
    val normalizedQuery = remember(searchQuery) { searchQuery.trim().lowercase() }

    fun matchesSection(section: SettingsSectionId): Boolean {
        if (normalizedQuery.isEmpty()) return true
        return section.keywords.any { it.contains(normalizedQuery) || normalizedQuery.contains(it) }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(strings.settingsTitle, style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("settings_back_button")) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back)
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { innerPadding ->
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(innerPadding)
                .testTag("settings_screen"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Profile & App Version Hero Header Card
            item(key = "header") {
                SettingsHeroHeaderCard(
                    settings = activeSettings,
                    accountSummary = accountSummary,
                    currentVersionLabel = currentVersionLabel
                )
            }

            // 2. Simple vs Advanced Customization Switcher
            item(key = "mode_switcher") {
                SingleChoiceSegmentedButtonRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_mode_switcher")
                ) {
                    SettingsExperienceMode.entries.forEachIndexed { index, mode ->
                        val selected = activeSettings.settingsMode == mode
                        SegmentedButton(
                            selected = selected,
                            onClick = {
                                if (activeSettings.hapticFeedbackEnabled) {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                applySettings(activeSettings.copy(settingsMode = mode))
                            },
                            shape = SegmentedButtonDefaults.itemShape(
                                index = index,
                                count = SettingsExperienceMode.entries.size
                            ),
                            modifier = Modifier.testTag("settings_mode_${mode.key}")
                        ) {
                            Text(
                                text = if (language == AppLanguage.BN) mode.labelBn else mode.labelEn,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            // 3. Settings Search Bar
            item(key = "search_bar") {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = {
                        Text(
                            if (language == AppLanguage.BN) {
                                "সেটিংস খুঁজুন (থিম, প্লেয়ার, প্রাইভেসি, ব্যাকআপ...)"
                            } else {
                                "Search settings (theme, player, storage, backup...)"
                            }
                        )
                    },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Filled.Close, contentDescription = "Clear search")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_search_input")
                )
            }

            // 4. Quick Settings Shortcuts Bar
            if (normalizedQuery.isEmpty()) {
                item(key = "quick_shortcuts") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AssistChip(
                            onClick = { onToggleDarkMode(!darkMode) },
                            leadingIcon = {
                                Icon(
                                    imageVector = if (darkMode) Icons.Filled.LightMode else Icons.Filled.DarkMode,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = { Text(if (darkMode) "Switch Light" else "Switch Dark") },
                            modifier = Modifier.testTag("settings_quick_dark_chip")
                        )
                        AssistChip(
                            onClick = {
                                val next = if (preferredQuality == VideoQualityPreference.AUTO) {
                                    VideoQualityPreference.MAX_8K
                                } else {
                                    VideoQualityPreference.AUTO
                                }
                                onSelectPreferredQuality(next)
                            },
                            leadingIcon = {
                                Icon(Icons.Filled.HighQuality, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                            label = { Text("Quality: ${preferredQuality.shortLabel}") }
                        )
                        AssistChip(
                            onClick = {
                                val freed = AppCacheCleaner.clearTemporaryCachesOnly(context)
                                showFeedback("Cleared ${AppCacheCleaner.formatByteSize(freed)} temp cache.")
                            },
                            leadingIcon = {
                                Icon(Icons.Filled.CleaningServices, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                            label = { Text("Clean Cache") }
                        )
                        AssistChip(
                            onClick = {
                                val nextMode = if (isAdvancedMode) SettingsExperienceMode.SIMPLE else SettingsExperienceMode.ADVANCED
                                applySettings(activeSettings.copy(settingsMode = nextMode))
                            },
                            leadingIcon = {
                                Icon(Icons.Filled.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                            label = { Text(if (isAdvancedMode) "Compact View" else "Customize All") }
                        )
                    }
                }
            }

            // 5. Appearance & Theme Customization (Simple + Advanced)
            if (matchesSection(SettingsSectionId.APPEARANCE)) {
                item(key = "appearance_section") {
                    SettingsAppearanceSection(
                        settings = activeSettings,
                        language = language,
                        onUpdateSettings = { updated ->
                            applySettings(updated)
                            when (updated.themeMode) {
                                AppThemeMode.LIGHT -> onToggleDarkMode(false)
                                AppThemeMode.DARK, AppThemeMode.AMOLED -> onToggleDarkMode(true)
                                AppThemeMode.CUSTOM -> {
                                    onToggleDarkMode(com.example.settings.isArgbDark(updated.customBackgroundArgb))
                                }
                                else -> Unit
                            }
                        },
                        onResetAppearance = {
                            if (onResetAppearance != null) {
                                onResetAppearance()
                            } else {
                                applySettings(activeSettings.withPreset(com.example.settings.ThemePresets.ElectricCobalt).copy(themeMode = AppThemeMode.DARK))
                            }
                        },
                        onShowMessage = ::showFeedback
                    )
                }
            }

            // 6. Home Screen Customization (Advanced or Search match)
            if ((isAdvancedMode || normalizedQuery.isNotEmpty()) && matchesSection(SettingsSectionId.HOME)) {
                item(key = "home_section") {
                    HomeCustomizationCard(
                        settings = activeSettings,
                        language = language,
                        onUpdateSettings = ::applySettings
                    )
                }
            }

            // 7. Video Player Settings (Simple essential controls + Advanced pro controls)
            if (matchesSection(SettingsSectionId.PLAYER)) {
                item(key = "player_section") {
                    PlayerCustomizationCard(
                        settings = activeSettings,
                        language = language,
                        backgroundPlayEnabled = backgroundPlayEnabled,
                        preferredQuality = preferredQuality,
                        advancedMode = isAdvancedMode || normalizedQuery.isNotEmpty(),
                        onToggleBackgroundPlay = onToggleBackgroundPlay,
                        onSelectPreferredQuality = onSelectPreferredQuality,
                        onUpdateSettings = ::applySettings
                    )
                }
            }

            // 8. Language & Region Settings (always visible for "বাংলা" accessibility + Region options in Advanced)
            if (matchesSection(SettingsSectionId.LANGUAGE)) {
                item(key = "language_section") {
                    LanguageRegionCard(
                        settings = activeSettings,
                        language = language,
                        advancedMode = isAdvancedMode || normalizedQuery.isNotEmpty(),
                        onSelectLanguage = onSelectLanguage,
                        onUpdateSettings = ::applySettings
                    )
                }
            }

            // 9. Notification Controls (Advanced or Search match)
            if ((isAdvancedMode || normalizedQuery.isNotEmpty()) && matchesSection(SettingsSectionId.NOTIFICATIONS)) {
                item(key = "notifications_section") {
                    NotificationsSettingsCard(
                        settings = activeSettings,
                        language = language,
                        onUpdateSettings = ::applySettings
                    )
                }
            }

            // 10. Privacy & Security (App Lock, Biometrics, Session, Data Protection)
            if (matchesSection(SettingsSectionId.PRIVACY)) {
                item(key = "privacy_section") {
                    PrivacySecuritySettingsCard(
                        settings = activeSettings,
                        language = language,
                        accountSummary = accountSummary,
                        onOpenPrivacyPolicy = { activeDialog = SettingsDialogType.PRIVACY },
                        onLogoutOrSignIn = onLogoutOrSignIn,
                        onClearCache = {
                            val freed = AppCacheCleaner.clearTemporaryCachesOnly(context)
                            showFeedback("Cleared ${AppCacheCleaner.formatByteSize(freed)} temp cache safely.")
                        }
                    )
                }
            }

            // 11. Data & Storage Management (Advanced or Search match)
            if ((isAdvancedMode || normalizedQuery.isNotEmpty()) && matchesSection(SettingsSectionId.STORAGE)) {
                item(key = "storage_section") {
                    DataStorageCard(
                        settings = activeSettings,
                        language = language,
                        localCatalogStats = localCatalogStats,
                        onShowMessage = ::showFeedback
                    )
                }
            }

            // 12. Playback & Network Health (Advanced or Search match)
            if ((isAdvancedMode || normalizedQuery.isNotEmpty()) && matchesSection(SettingsSectionId.NETWORK)) {
                item(key = "network_section") {
                    NetworkPreferencesCard(
                        settings = activeSettings,
                        language = language,
                        preferredQuality = preferredQuality,
                        onUpdateSettings = ::applySettings
                    )
                }
            }

            // 13. Accessibility & Experience (Advanced or Search match)
            if ((isAdvancedMode || normalizedQuery.isNotEmpty()) && matchesSection(SettingsSectionId.ACCESSIBILITY)) {
                item(key = "accessibility_section") {
                    AccessibilityExperienceCard(
                        settings = activeSettings,
                        language = language,
                        onUpdateSettings = ::applySettings
                    )
                }
            }

            // 14. Backup & Restore (Advanced or Search match)
            if ((isAdvancedMode || normalizedQuery.isNotEmpty()) && matchesSection(SettingsSectionId.BACKUP)) {
                item(key = "backup_section") {
                    BackupRestoreCard(
                        settings = activeSettings,
                        language = language,
                        onImportSettings = ::applySettings,
                        onResetAppearance = {
                            if (onResetAppearance != null) {
                                onResetAppearance()
                            } else {
                                applySettings(activeSettings.withPreset(com.example.settings.ThemePresets.ElectricCobalt).copy(themeMode = AppThemeMode.DARK))
                            }
                        },
                        onResetAllPreferences = {
                            if (onResetAllPreferences != null) {
                                onResetAllPreferences()
                            } else {
                                applySettings(AppUserSettings())
                            }
                        },
                        onShowMessage = ::showFeedback
                    )
                }
            }

            // 15. App Update Card & History (Preserves the exact existing Update Button + User/Admin privacy isolation)
            if (onCheckForUpdates != null && matchesSection(SettingsSectionId.UPDATE)) {
                item(key = "update_button") {
                    SettingsUpdateStatusCard(
                        updateUiState = updateUiState,
                        currentVersionLabel = currentVersionLabel,
                        onClick = onCheckForUpdates
                    )
                }
                item(key = "update_history") {
                    UpdateHistoryListCard(
                        history = updateUiState.updateHistory,
                        modifier = Modifier.testTag("settings_update_history_card")
                    )
                }
            }

            // 16. Admin Device QA Row (if Admin callback provided)
            if (onOpenDeviceQa != null && matchesSection(SettingsSectionId.QA)) {
                item(key = "device_qa") {
                    SettingsRowCard(
                        icon = Icons.Filled.PhoneAndroid,
                        title = "Real Device Playback QA",
                        subtitle = "6-point Android playback verification & report export",
                        testTag = "settings_device_qa_row",
                        onClick = onOpenDeviceQa
                    )
                }
            }

            // 17. About & Verified Policies (Privacy Policy clickable uniquely here)
            if (matchesSection(SettingsSectionId.ABOUT)) {
                item(key = "about_support") {
                    AboutSupportCard(
                        settings = activeSettings,
                        currentVersionLabel = currentVersionLabel,
                        onOpenDialog = { activeDialog = it }
                    )
                }
            }

            // 18. Footer Version + 7-Tap Admin Developer Diagnostics Trigger
            item(key = "version_footer") {
                val footerModifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp)
                    .testTag("settings_version_footer")
                    .let { base ->
                        if (onOpenDeveloperDiagnostics != null) {
                            base.clickable {
                                val (next, unlocked) = DeveloperDiagnosticsState.advanceDevUnlockTaps(devUnlockTaps)
                                devUnlockTaps = next
                                if (unlocked) {
                                    onOpenDeveloperDiagnostics.invoke()
                                }
                            }
                        } else {
                            base
                        }
                    }
                Column(
                    modifier = footerModifier,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "IP TV Channel • $currentVersionLabel",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
                    )
                }
            }

            item(key = "bottom_spacer") { Spacer(modifier = Modifier.height(14.dp)) }
        }
    }

    activeDialog?.let { dialog ->
        AlertDialog(
            onDismissRequest = { activeDialog = null },
            title = { Text(dialog.title) },
            text = {
                val resolvedBody = if (dialog == SettingsDialogType.APP_INFO) {
                    dialog.body.replace("Version: 1.0.0", "Version: $currentVersionLabel")
                } else {
                    dialog.body
                }
                Text(resolvedBody, style = MaterialTheme.typography.bodyMedium)
            },
            confirmButton = {
                TextButton(onClick = { activeDialog = null }) {
                    Text("Close")
                }
            }
        )
    }
}

@Composable
private fun SettingsHeroHeaderCard(
    settings: AppUserSettings,
    accountSummary: SettingsAccountSummary,
    currentVersionLabel: String
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val headerBrush = Brush.linearGradient(
        colors = if (isDark) {
            listOf(
                MaterialTheme.colorScheme.primary.copy(alpha = 0.22f),
                MaterialTheme.colorScheme.surfaceContainer
            )
        } else {
            listOf(
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                MaterialTheme.colorScheme.surfaceContainer
            )
        }
    )

    Card(
        shape = RoundedCornerShape(settings.cardCornerRadiusDp.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("settings_hero_header")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(headerBrush)
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.AccountCircle,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(30.dp)
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = accountSummary.displayName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = buildString {
                        append(accountSummary.roleLabel)
                        if (accountSummary.email.isNotBlank()) {
                            append(" • ")
                            append(accountSummary.email)
                        }
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Surface(
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f))
            ) {
                Text(
                    text = currentVersionLabel,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }
        }
    }
}

@Composable
private fun SettingsUpdateStatusCard(
    updateUiState: AutoUpdateUiState,
    currentVersionLabel: String,
    onClick: () -> Unit
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val accentBlue = if (isDark) ElectricBlueBright else ElectricBlue
    val emeraldSuccess = if (isDark) EmeraldOnline else Color(0xFF0E8A5F)
    val errorColor = MaterialTheme.colorScheme.error

    val (rowTitle, rowSubtitle, rowProgress) = when (updateUiState.stage) {
        AutoUpdateStage.CHECKING -> Triple(
            "Checking for Updates…",
            "Looking for available updates",
            -1f
        )
        AutoUpdateStage.DOWNLOADING, AutoUpdateStage.VERIFYING -> {
            val pct = if (updateUiState.progress >= 0f) {
                " (${(updateUiState.progress * 100f).toInt().coerceIn(0, 100)}%)"
            } else {
                ""
            }
            val title = if (updateUiState.stage == AutoUpdateStage.VERIFYING) {
                "Preparing Update…"
            } else {
                "Downloading Update$pct"
            }
            val sub = when {
                updateUiState.stage == AutoUpdateStage.VERIFYING ->
                    "Almost ready to install • Tap for details"
                updateUiState.totalBytes > 0L ->
                    "${updateUiState.downloadedBytes / 1024} KB / ${updateUiState.totalBytes / 1024} KB • Tap for details"
                updateUiState.downloadedBytes > 0L ->
                    "${updateUiState.downloadedBytes / 1024} KB downloaded • Tap for details"
                else -> "Downloading update…"
            }
            Triple(title, sub, updateUiState.progress)
        }
        AutoUpdateStage.READY_TO_INSTALL -> {
            val readyLabel = AppUpdatePolicy.formatVersionLabel(
                updateUiState.readyVersionName.ifBlank {
                    updateUiState.availableUpdate?.latestVersionName.orEmpty()
                },
                updateUiState.readyVersionCode.takeIf { it > 0 }
                    ?: (updateUiState.availableUpdate?.latestVersionCode ?: 0)
            )
            Triple(
                "Update Ready • Install $readyLabel",
                "Tap to install update",
                null
            )
        }
        AutoUpdateStage.PERMISSION_REQUIRED -> Triple(
            "Update Ready • Allow App Installs",
            "Enable 'Install unknown apps' in Settings • Tap to continue",
            null
        )
        AutoUpdateStage.ERROR -> Triple(
            "Update Paused • Tap to Retry",
            updateUiState.errorMessage
                ?.let { AppUpdatePolicy.sanitizeUserFacingError(it) }
                ?: "Connection interrupted • Tap to retry download",
            null
        )
        AutoUpdateStage.UP_TO_DATE -> Triple(
            "Check for Updates",
            "Up to date ($currentVersionLabel) • Updates in-place without uninstalling",
            null
        )
        AutoUpdateStage.IDLE -> Triple(
            "Check for Updates",
            "Installed: $currentVersionLabel • Updates in-place without uninstalling",
            null
        )
    }

    val badgeLabel = when (updateUiState.stage) {
        AutoUpdateStage.CHECKING -> "Checking"
        AutoUpdateStage.DOWNLOADING, AutoUpdateStage.VERIFYING ->
            if (updateUiState.progress >= 0f) "${(updateUiState.progress * 100f).toInt().coerceIn(0, 100)}%" else "Active"
        AutoUpdateStage.READY_TO_INSTALL -> "Ready"
        AutoUpdateStage.PERMISSION_REQUIRED -> "Allow"
        AutoUpdateStage.ERROR -> "Retry"
        AutoUpdateStage.UP_TO_DATE -> "Latest"
        AutoUpdateStage.IDLE -> "Check"
    }
    val highlightColor = when (updateUiState.stage) {
        AutoUpdateStage.READY_TO_INSTALL -> emeraldSuccess
        AutoUpdateStage.ERROR -> errorColor
        else -> accentBlue
    }
    val isActiveProgress = updateUiState.stage == AutoUpdateStage.CHECKING ||
        updateUiState.stage == AutoUpdateStage.DOWNLOADING ||
        updateUiState.stage == AutoUpdateStage.VERIFYING
    val pulseTransition = rememberInfiniteTransition(label = "settings_update_pulse")
    val pulseScale by pulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 850),
            repeatMode = RepeatMode.Reverse
        ),
        label = "settings_update_icon_scale"
    )

    val cardBrush = Brush.linearGradient(
        colors = if (isDark) {
            listOf(
                ElectricBlueGlow.copy(alpha = 0.28f),
                NavySurfaceElevated
            )
        } else {
            listOf(
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.52f),
                MaterialTheme.colorScheme.surfaceContainer
            )
        }
    )

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize()
            .testTag("settings_check_updates_row")
            .clickable(onClick = onClick),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(
            1.dp,
            if (updateUiState.stage == AutoUpdateStage.READY_TO_INSTALL || updateUiState.stage == AutoUpdateStage.ERROR) {
                highlightColor.copy(alpha = 0.6f)
            } else {
                accentBlue.copy(alpha = 0.35f)
            }
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(cardBrush)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .graphicsLayer {
                            val scale = if (isActiveProgress) pulseScale else 1f
                            scaleX = scale
                            scaleY = scale
                        }
                        .clip(RoundedCornerShape(12.dp))
                        .background(highlightColor.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = when (updateUiState.stage) {
                            AutoUpdateStage.READY_TO_INSTALL -> Icons.Filled.CheckCircle
                            AutoUpdateStage.ERROR -> Icons.Filled.ErrorOutline
                            else -> Icons.Filled.SystemUpdate
                        },
                        contentDescription = null,
                        tint = highlightColor,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "IP TV Channel • $currentVersionLabel",
                        style = MaterialTheme.typography.labelSmall,
                        color = accentBlue,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = rowTitle,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = rowSubtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Surface(
                    shape = RoundedCornerShape(50),
                    color = highlightColor.copy(alpha = 0.15f),
                    border = BorderStroke(1.dp, highlightColor.copy(alpha = 0.4f))
                ) {
                    Text(
                        text = badgeLabel,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = highlightColor,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }
            }
            if (rowProgress != null) {
                if (rowProgress >= 0f) {
                    val animatedProgress by animateFloatAsState(
                        targetValue = rowProgress.coerceIn(0f, 1f),
                        animationSpec = tween(durationMillis = 220),
                        label = "settings_update_progress"
                    )
                    LinearProgressIndicator(
                        progress = { animatedProgress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 16.dp, bottom = 14.dp)
                            .height(6.dp)
                            .clip(RoundedCornerShape(50)),
                        color = emeraldSuccess,
                        trackColor = accentBlue.copy(alpha = 0.18f),
                        strokeCap = StrokeCap.Round
                    )
                } else {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 16.dp, bottom = 14.dp)
                            .height(6.dp)
                            .clip(RoundedCornerShape(50)),
                        color = accentBlue,
                        trackColor = accentBlue.copy(alpha = 0.18f),
                        strokeCap = StrokeCap.Round
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsRowCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    testTag: String? = null,
    accentColor: Color = ElectricBlueBright,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .clickable(onClick = onClick),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(
            1.dp,
            if (accentColor != ElectricBlueBright) {
                accentColor.copy(alpha = 0.55f)
            } else {
                MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
            }
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Icon(icon, contentDescription = null, tint = accentColor)
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
