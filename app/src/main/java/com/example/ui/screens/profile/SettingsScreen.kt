package com.example.ui.screens.profile

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import com.example.playback.VideoQualityPreference
import com.example.ui.strings.AppLanguage
import com.example.ui.strings.LocalizedText
import com.example.ui.theme.CrispWhite
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricBlueBright
import com.example.update.AppUpdatePolicy

private enum class SettingsDialogType(val title: String, val body: String) {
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
    currentVersionLabel: String = AppUpdatePolicy.formatVersionLabel(
        BuildConfig.VERSION_NAME,
        BuildConfig.VERSION_CODE
    )
) {
    var activeDialog by remember { mutableStateOf<SettingsDialogType?>(null) }
    var devUnlockTaps by remember { mutableIntStateOf(0) }

    Scaffold(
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
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(innerPadding)
                .testTag("settings_screen"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Card(
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(Icons.Filled.DarkMode, contentDescription = null, tint = ElectricBlueBright)
                                Column {
                                    Text(strings.darkModeLabel, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        if (darkMode) "Dark Mode Active" else "Light Mode Active",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Switch(checked = darkMode, onCheckedChange = onToggleDarkMode)
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(Icons.Filled.Language, contentDescription = null, tint = ElectricBlueBright)
                                Text(strings.languageLabel, style = MaterialTheme.typography.titleSmall)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                AppLanguage.entries.forEach { lang ->
                                    val selected = lang == language
                                    Surface(
                                        onClick = { onSelectLanguage(lang) },
                                        shape = RoundedCornerShape(50),
                                        color = if (selected) ElectricBlue else MaterialTheme.colorScheme.surfaceContainerHigh,
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Text(
                                            text = lang.displayName,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = if (selected) CrispWhite else MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item {
                Card(
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Filled.PictureInPictureAlt, contentDescription = null, tint = ElectricBlueBright)
                                Column {
                                    Text("Background Play & PiP", style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        "Keep video & audio playing when you exit the app",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Switch(
                                checked = backgroundPlayEnabled,
                                onCheckedChange = onToggleBackgroundPlay,
                                modifier = Modifier.testTag("settings_background_play_switch")
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Filled.HighQuality, contentDescription = null, tint = ElectricBlueBright)
                                Column {
                                    Text("Default Video Quality", style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        "Up to 8K UHD (7680×4320) if stream supports it",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                VideoQualityPreference.entries.forEach { q ->
                                    val selected = q == preferredQuality
                                    Surface(
                                        onClick = { onSelectPreferredQuality(q) },
                                        shape = RoundedCornerShape(50),
                                        color = if (selected) ElectricBlue else MaterialTheme.colorScheme.surfaceContainerHigh,
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("settings_quality_${q.key}")
                                    ) {
                                        Text(
                                            text = q.shortLabel,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (selected) CrispWhite else MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (onCheckForUpdates != null) {
                item {
                    SettingsRowCard(
                        icon = Icons.Filled.SystemUpdate,
                        title = "Check for Updates",
                        subtitle = "Installed: $currentVersionLabel • Updates in-place without uninstalling",
                        testTag = "settings_check_updates_row",
                        onClick = onCheckForUpdates
                    )
                }
            }

            if (onOpenDeviceQa != null) {
                item {
                    SettingsRowCard(
                        icon = Icons.Filled.PhoneAndroid,
                        title = "Real Device Playback QA",
                        subtitle = "6-point Android playback verification & report export",
                        testTag = "settings_device_qa_row",
                        onClick = onOpenDeviceQa
                    )
                }
            }

            item {
                SettingsRowCard(
                    icon = Icons.Filled.Info,
                    title = "App Information",
                    subtitle = "IP TV Channel $currentVersionLabel • Media3 HLS Engine",
                    onClick = { activeDialog = SettingsDialogType.APP_INFO }
                )
            }
            item {
                SettingsRowCard(
                    icon = Icons.Filled.PrivacyTip,
                    title = "Privacy Policy",
                    subtitle = "How we protect your account, favorites & history",
                    onClick = { activeDialog = SettingsDialogType.PRIVACY }
                )
            }
            item {
                SettingsRowCard(
                    icon = Icons.Filled.Gavel,
                    title = "Terms and Conditions",
                    subtitle = "Authorized streaming & platform guidelines",
                    onClick = { activeDialog = SettingsDialogType.TERMS }
                )
            }
            item {
                SettingsRowCard(
                    icon = Icons.AutoMirrored.Filled.HelpOutline,
                    title = "Help and Support",
                    subtitle = "Stream troubleshooting & FAQs",
                    onClick = { activeDialog = SettingsDialogType.HELP }
                )
            }
            item {
                SettingsRowCard(
                    icon = Icons.Filled.Info,
                    title = "About IP TV Channel",
                    subtitle = "International live TV streaming platform",
                    onClick = { activeDialog = SettingsDialogType.ABOUT }
                )
            }

            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp)
                        .testTag("settings_version_footer")
                        .clickable(enabled = onOpenDeveloperDiagnostics != null) {
                            val (next, unlocked) = com.example.playback.DeveloperDiagnosticsState.advanceDevUnlockTaps(devUnlockTaps)
                            devUnlockTaps = next
                            if (unlocked) {
                                onOpenDeveloperDiagnostics?.invoke()
                            }
                        },
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "IP TV Channel • $currentVersionLabel",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
                    )
                }
            }
            item { Spacer(modifier = Modifier.height(12.dp)) }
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
private fun SettingsRowCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    testTag: String? = null,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .clickable(onClick = onClick),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Icon(icon, contentDescription = null, tint = ElectricBlueBright)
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
