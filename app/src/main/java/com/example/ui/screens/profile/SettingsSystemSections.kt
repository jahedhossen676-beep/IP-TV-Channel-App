package com.example.ui.screens.profile

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.LocalCatalogStats
import com.example.playback.LivePlayerSessionManager
import com.example.playback.NetworkSpeedTier
import com.example.playback.VideoQualityPreference
import com.example.security.AppLockManager
import com.example.settings.AppCacheCleaner
import com.example.settings.AppUserSettings
import com.example.settings.AppUserSettingsCodec
import com.example.settings.FontScaleOption
import com.example.settings.SettingsAccountSummary
import com.example.ui.screens.security.AppLockSettingsCard
import com.example.ui.strings.AppLanguage
import com.example.ui.theme.ElectricBlue

@Composable
fun PrivacySecuritySettingsCard(
    settings: AppUserSettings,
    language: AppLanguage,
    accountSummary: SettingsAccountSummary,
    onOpenPrivacyPolicy: () -> Unit,
    onLogoutOrSignIn: (() -> Unit)?,
    onClearCache: () -> Unit
) {
    val context = LocalContext.current
    val bioStatus = remember(context) {
        runCatching { AppLockManager.checkBiometricStatus(context) }.getOrNull()
    }

    SettingsSectionCard(
        icon = Icons.Filled.Security,
        title = if (language == AppLanguage.BN) "প্রাইভেসি ও নিরাপত্তা" else "Privacy & Security",
        subtitle = "App lock, biometric readiness, account session & data protection",
        cornerRadiusDp = settings.cardCornerRadiusDp,
        testTag = "settings_privacy_security_card"
    ) {
        // Account session strip (no secrets/passwords ever displayed)
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(accountSummary.displayName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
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
                if (onLogoutOrSignIn != null) {
                    OutlinedButton(onClick = onLogoutOrSignIn) {
                        Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.size(6.dp))
                        Text(if (accountSummary.isGuest) "Sign In" else "Logout")
                    }
                }
            }
        }

        // Biometric hardware check
        if (bioStatus != null) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Filled.Fingerprint, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                    Text(bioStatus.userMessage, style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        AppLockSettingsCard()

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = onOpenPrivacyPolicy,
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Filled.PrivacyTip, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.size(6.dp))
                Text("Data Protection")
            }
            OutlinedButton(
                onClick = onClearCache,
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Filled.CleaningServices, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.size(6.dp))
                Text("Clear Cache")
            }
        }
    }
}

@Composable
fun DataStorageCard(
    settings: AppUserSettings,
    language: AppLanguage,
    localCatalogStats: LocalCatalogStats,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    var cacheBytes by remember { mutableLongStateOf(0L) }
    LaunchedEffect(context) {
        cacheBytes = AppCacheCleaner.calculateCacheBytes(context)
    }

    SettingsSectionCard(
        icon = Icons.Filled.Storage,
        title = if (language == AppLanguage.BN) "ডেটা ও স্টোরেজ ম্যানেজমেন্ট" else "Data & Storage Manager",
        subtitle = "Real temporary cache calculation • Safe cleanup protects your channels & auth",
        cornerRadiusDp = settings.cardCornerRadiusDp,
        testTag = "settings_storage_card"
    ) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Temporary Cache (Images & HTTP)", style = MaterialTheme.typography.labelLarge)
                    Text(
                        text = AppCacheCleaner.formatByteSize(cacheBytes),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.testTag("settings_cache_size_text")
                    )
                }
                if (localCatalogStats.totalChannels > 0L) {
                    Text(
                        text = "Protected Local Catalog: ${localCatalogStats.totalChannels} total channels • ${localCatalogStats.availablePlayableChannels} playable • ${localCatalogStats.countriesWithChannelsCount} countries",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = "Safe mode: Clearing cache removes only temporary cache files. Your Room DB, Favorites, Watch History & Google session remain 100% intact.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Button(
            onClick = {
                val freed = AppCacheCleaner.clearTemporaryCachesOnly(context)
                cacheBytes = AppCacheCleaner.calculateCacheBytes(context)
                onShowMessage("Cleared ${AppCacheCleaner.formatByteSize(freed)} of temporary cache safely.")
            },
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("settings_clear_cache_btn")
        ) {
            Icon(Icons.Filled.CleaningServices, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.size(8.dp))
            Text("Clear Temporary Cache Safely")
        }
    }
}

@Composable
fun NetworkPreferencesCard(
    settings: AppUserSettings,
    language: AppLanguage,
    preferredQuality: VideoQualityPreference,
    onUpdateSettings: (AppUserSettings) -> Unit
) {
    val context = LocalContext.current
    val timeoutOptions = listOf(5, 10, 15, 20)
    val networkLabel = remember(context) { detectLiveNetworkLabel(context) }

    SettingsSectionCard(
        icon = Icons.Filled.NetworkCheck,
        title = if (language == AppLanguage.BN) "নেটওয়ার্ক ও স্ট্রিম বাফার" else "Playback & Network Health",
        subtitle = "Adaptive stream timeout, retry behavior & live connectivity diagnostics",
        cornerRadiusDp = settings.cardCornerRadiusDp,
        testTag = "settings_network_card"
    ) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text("Live Network Status: $networkLabel", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                Text(
                    "Active Quality: ${preferredQuality.shortLabel} • Buffer: ${settings.bufferProfile.label}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        SettingsToggleRow(
            title = "Auto Retry Interrupted Streams",
            subtitle = "Automatically recover from transient live stream drops",
            checked = settings.autoRetryPlayback,
            hapticEnabled = settings.hapticFeedbackEnabled,
            onCheckedChange = { onUpdateSettings(settings.copy(autoRetryPlayback = it)) }
        )
        SettingsChoiceChipGroup(
            label = "Connection Timeout Limit",
            options = timeoutOptions,
            selected = settings.connectionTimeoutSeconds,
            labelOf = { "${it}s" },
            hapticEnabled = settings.hapticFeedbackEnabled,
            onSelect = { onUpdateSettings(settings.copy(connectionTimeoutSeconds = it)) }
        )
    }
}

@Composable
fun AccessibilityExperienceCard(
    settings: AppUserSettings,
    language: AppLanguage,
    onUpdateSettings: (AppUserSettings) -> Unit
) {
    SettingsSectionCard(
        icon = Icons.Filled.AccessibilityNew,
        title = if (language == AppLanguage.BN) "অ্যাক্সেসিবিলিটি ও অভিজ্ঞতা" else "Accessibility & Experience",
        subtitle = "Font scale, high-contrast legibility, motion reduction & haptics",
        cornerRadiusDp = settings.cardCornerRadiusDp,
        testTag = "settings_accessibility_card"
    ) {
        SettingsChoiceChipGroup(
            label = "App Font Size Scale",
            options = FontScaleOption.entries,
            selected = settings.fontScaleOption,
            labelOf = { "${it.label} (${(it.scale * 100).toInt()}%)" },
            hapticEnabled = settings.hapticFeedbackEnabled,
            tagPrefix = "settings_font_scale",
            keyOf = { it.key },
            onSelect = { onUpdateSettings(settings.copy(fontScaleOption = it)) }
        )
        SettingsToggleRow(
            title = "High Contrast Mode",
            subtitle = "Sharpen outlines and increase text readability",
            checked = settings.highContrastMode,
            hapticEnabled = settings.hapticFeedbackEnabled,
            onCheckedChange = { onUpdateSettings(settings.copy(highContrastMode = it)) }
        )
        SettingsToggleRow(
            title = "Reduce Animations",
            subtitle = "Minimize motion transitions across cards and sheets",
            checked = settings.reduceAnimation,
            hapticEnabled = settings.hapticFeedbackEnabled,
            onCheckedChange = { onUpdateSettings(settings.copy(reduceAnimation = it)) }
        )
        SettingsToggleRow(
            title = "UI Animations",
            subtitle = "Enable smooth visual transitions when Reduce Animations is off",
            checked = settings.uiAnimationsEnabled,
            hapticEnabled = settings.hapticFeedbackEnabled,
            onCheckedChange = { onUpdateSettings(settings.copy(uiAnimationsEnabled = it)) }
        )
        SettingsToggleRow(
            title = "Large Touch Targets",
            subtitle = "Expand button & card tap zones for comfortable control",
            checked = settings.largeTouchTarget,
            hapticEnabled = settings.hapticFeedbackEnabled,
            onCheckedChange = { onUpdateSettings(settings.copy(largeTouchTarget = it)) }
        )
        SettingsToggleRow(
            title = "Haptic Feedback",
            subtitle = "Subtle tactile click feedback when adjusting controls",
            checked = settings.hapticFeedbackEnabled,
            hapticEnabled = settings.hapticFeedbackEnabled,
            onCheckedChange = { onUpdateSettings(settings.copy(hapticFeedbackEnabled = it)) }
        )
    }
}

@Composable
fun BackupRestoreCard(
    settings: AppUserSettings,
    language: AppLanguage,
    onImportSettings: (AppUserSettings) -> Unit,
    onResetAppearance: () -> Unit,
    onResetAllPreferences: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    var showImportDialog by remember { mutableStateOf(false) }
    var importInput by remember { mutableStateOf("") }
    var importError by remember { mutableStateOf<String?>(null) }
    var showResetConfirmDialog by remember { mutableStateOf(false) }

    SettingsSectionCard(
        icon = Icons.Filled.Backup,
        title = if (language == AppLanguage.BN) "ব্যাকআপ ও রিস্টোর" else "Settings Backup & Reset",
        subtitle = "Export or import customization JSON safely without touching channels or auth",
        cornerRadiusDp = settings.cardCornerRadiusDp,
        testTag = "settings_backup_card"
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = {
                    val json = AppUserSettingsCodec.encode(settings)
                    copyTextToClipboard(context, "IP TV Channel Settings", json)
                    onShowMessage("Settings JSON copied to clipboard.")
                },
                modifier = Modifier
                    .weight(1f)
                    .testTag("settings_export_copy_btn")
            ) {
                Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.size(6.dp))
                Text("Copy JSON")
            }
            OutlinedButton(
                onClick = {
                    val json = AppUserSettingsCodec.encode(settings)
                    runCatching {
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_SUBJECT, "IP TV Channel Settings Backup")
                            putExtra(Intent.EXTRA_TEXT, json)
                        }
                        context.startActivity(Intent.createChooser(intent, "Export Settings JSON"))
                    }.onFailure {
                        copyTextToClipboard(context, "IP TV Channel Settings", json)
                        onShowMessage("Copied settings JSON to clipboard.")
                    }
                },
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.size(6.dp))
                Text("Share Backup")
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = {
                    importInput = ""
                    importError = null
                    showImportDialog = true
                },
                colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue),
                modifier = Modifier
                    .weight(1f)
                    .testTag("settings_import_json_btn")
            ) {
                Icon(Icons.Filled.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.size(6.dp))
                Text("Import JSON")
            }
            OutlinedButton(
                onClick = {
                    onResetAppearance()
                    onShowMessage("Appearance reset to default.")
                },
                modifier = Modifier.weight(1f)
            ) {
                Text("Reset Theme")
            }
        }
        OutlinedButton(
            onClick = { showResetConfirmDialog = true },
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.6f)),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("settings_reset_all_btn")
        ) {
            Text(
                "Reset All Settings Preferences",
                color = MaterialTheme.colorScheme.error
            )
        }
    }

    if (showImportDialog) {
        AlertDialog(
            onDismissRequest = { showImportDialog = false },
            title = { Text("Import Settings Backup JSON") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Paste your previously exported IP TV Channel JSON settings below.", style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(
                        value = importInput,
                        onValueChange = {
                            importInput = it
                            importError = null
                        },
                        label = { Text("Settings JSON") },
                        minLines = 3,
                        maxLines = 6,
                        modifier = Modifier.fillMaxWidth()
                    )
                    importError?.let {
                        Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val res = AppUserSettingsCodec.tryDecodeValidatedBackup(importInput)
                        res.onSuccess { restored ->
                            onImportSettings(restored)
                            showImportDialog = false
                            onShowMessage("Settings restored successfully!")
                        }.onFailure { err ->
                            importError = err.message ?: "Invalid settings JSON."
                        }
                    }
                ) { Text("Restore") }
            },
            dismissButton = {
                TextButton(onClick = { showImportDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showResetConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showResetConfirmDialog = false },
            title = { Text("Reset All Settings Preferences?") },
            text = {
                Text(
                    "This restores Theme, Home Layout, Player, Notifications, and Accessibility settings to default.\n\nProtected & NEVER deleted:\n• Google Sign-In & Profile\n• Live IPTV Channels & Room DB\n• Favorites, Watch History & Update History",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showResetConfirmDialog = false
                        onResetAllPreferences()
                        onShowMessage("All settings preferences reset safely.")
                    }
                ) {
                    Text("Reset Settings", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirmDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
fun AboutSupportCard(
    settings: AppUserSettings,
    currentVersionLabel: String,
    onOpenDialog: (SettingsDialogType) -> Unit
) {
    SettingsSectionCard(
        icon = Icons.Filled.Info,
        title = "About & Policies",
        subtitle = "IP TV Channel $currentVersionLabel • Verified documentation & platform rules",
        cornerRadiusDp = settings.cardCornerRadiusDp,
        testTag = "settings_about_card"
    ) {
        AboutRow("App Information", "Engine, architecture & version $currentVersionLabel", Icons.Filled.Info) {
            onOpenDialog(SettingsDialogType.APP_INFO)
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        AboutRow("Privacy Policy", "How we protect your account, favorites & history", Icons.Filled.PrivacyTip) {
            onOpenDialog(SettingsDialogType.PRIVACY)
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        AboutRow("Terms and Conditions", "Authorized streaming & platform guidelines", Icons.Filled.Gavel) {
            onOpenDialog(SettingsDialogType.TERMS)
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        AboutRow("Help and Support", "Stream troubleshooting & FAQs", Icons.AutoMirrored.Filled.HelpOutline) {
            onOpenDialog(SettingsDialogType.HELP)
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        AboutRow("About IP TV Channel", "Global live TV streaming platform", Icons.Filled.Info) {
            onOpenDialog(SettingsDialogType.ABOUT)
        }
    }
}

@Composable
private fun AboutRow(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private fun detectLiveNetworkLabel(context: Context): String = runCatching {
    val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        ?: return@runCatching "Unknown"
    val network = cm.activeNetwork ?: return@runCatching "Offline"
    val caps = cm.getNetworkCapabilities(network) ?: return@runCatching "Offline"
    val transport = when {
        caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
        caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
        caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Mobile Data"
        else -> "Connected"
    }
    val tier = when (LivePlayerSessionManager.classifyNetworkSpeedTier(caps)) {
        NetworkSpeedTier.FAST -> "High Speed"
        NetworkSpeedTier.MODERATE -> "Moderate"
        NetworkSpeedTier.SLOW_CELLULAR -> "Low Bandwidth"
    }
    "$transport ($tier)"
}.getOrDefault("Connected")

private fun copyTextToClipboard(context: Context, label: String, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    cm.setPrimaryClip(ClipData.newPlainText(label, text))
}
