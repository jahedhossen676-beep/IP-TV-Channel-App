package com.example.ui.screens.profile

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DashboardCustomize
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PlayCircleOutline
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.playback.VideoQualityPreference
import com.example.settings.AppUserSettings
import com.example.settings.AspectRatioMode
import com.example.settings.BufferProfile
import com.example.settings.ChannelCardStyle
import com.example.settings.ChannelRegionPref
import com.example.settings.ChannelTextSizeOption
import com.example.settings.ChannelViewMode
import com.example.settings.DateFormatOption
import com.example.settings.HomeContentOrder
import com.example.settings.HomeLayoutMode
import com.example.settings.LogoSizeOption
import com.example.settings.PlaybackEngineMode
import com.example.settings.PlayerDecoderPreference
import com.example.settings.ScreenOrientationPref
import com.example.settings.TimeFormatOption
import com.example.settings.TimeZoneOption
import com.example.settings.formatTimestampWithSettings
import com.example.ui.strings.AppLanguage
import com.example.ui.theme.CrispWhite
import com.example.ui.theme.ElectricBlue
import kotlin.math.roundToInt

@Composable
internal fun SettingsSectionCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    cornerRadiusDp: Int,
    testTag: String,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        shape = RoundedCornerShape(cornerRadiusDp.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Column {
                    Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            content()
        }
    }
}

@Composable
internal fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    hapticEnabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    switchTestTag: String? = null
) {
    val haptics = LocalHapticFeedback.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp)
        ) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = {
                if (hapticEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onCheckedChange(it)
            },
            modifier = if (switchTestTag != null) Modifier.testTag(switchTestTag) else Modifier
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun <T> SettingsChoiceChipGroup(
    label: String,
    options: List<T>,
    selected: T,
    labelOf: (T) -> String,
    hapticEnabled: Boolean,
    tagPrefix: String? = null,
    keyOf: ((T) -> String)? = null,
    onSelect: (T) -> Unit
) {
    val haptics = LocalHapticFeedback.current
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            options.forEach { option ->
                val isSelected = option == selected
                FilterChip(
                    selected = isSelected,
                    onClick = {
                        if (hapticEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelect(option)
                    },
                    label = { Text(labelOf(option), style = MaterialTheme.typography.labelMedium) },
                    modifier = if (tagPrefix != null && keyOf != null) {
                        Modifier.testTag("${tagPrefix}_${keyOf(option)}")
                    } else {
                        Modifier
                    }
                )
            }
        }
    }
}

@Composable
fun HomeCustomizationCard(
    settings: AppUserSettings,
    language: AppLanguage,
    onUpdateSettings: (AppUserSettings) -> Unit
) {
    val countryOptions = listOf("BD" to "Bangladesh", "IN" to "India", "US" to "USA", "GB" to "UK", "PK" to "Pakistan")
    SettingsSectionCard(
        icon = Icons.Filled.DashboardCustomize,
        title = if (language == AppLanguage.BN) "হোম স্ক্রিন কাস্টমাইজেশন" else "Home Screen Layout & Cards",
        subtitle = "Control home density, channel view, card geometry & visible sections",
        cornerRadiusDp = settings.cardCornerRadiusDp,
        testTag = "settings_home_customization_card"
    ) {
        SettingsChoiceChipGroup(
            label = "Home Layout Density",
            options = HomeLayoutMode.entries,
            selected = settings.homeLayoutMode,
            labelOf = { it.label },
            hapticEnabled = settings.hapticFeedbackEnabled,
            onSelect = { onUpdateSettings(settings.copy(homeLayoutMode = it)) }
        )
        SettingsChoiceChipGroup(
            label = "Featured Channels View",
            options = ChannelViewMode.entries,
            selected = settings.channelViewMode,
            labelOf = { it.label },
            hapticEnabled = settings.hapticFeedbackEnabled,
            tagPrefix = "settings_channel_view",
            keyOf = { it.key },
            onSelect = { onUpdateSettings(settings.copy(channelViewMode = it)) }
        )
        SettingsChoiceChipGroup(
            label = "Channel Card Style",
            options = ChannelCardStyle.entries,
            selected = settings.channelCardStyle,
            labelOf = { it.label },
            hapticEnabled = settings.hapticFeedbackEnabled,
            onSelect = { onUpdateSettings(settings.copy(channelCardStyle = it)) }
        )
        Column {
            Text(
                "Card Corner Radius: ${settings.cardCornerRadiusDp} dp",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )
            Slider(
                value = settings.cardCornerRadiusDp.toFloat(),
                onValueChange = { onUpdateSettings(settings.copy(cardCornerRadiusDp = it.roundToInt().coerceIn(6, 28))) },
                valueRange = 6f..28f
            )
        }
        SettingsChoiceChipGroup(
            label = "Channel Logo Size",
            options = LogoSizeOption.entries,
            selected = settings.channelLogoSize,
            labelOf = { "${it.label} (${it.sizeDp}dp)" },
            hapticEnabled = settings.hapticFeedbackEnabled,
            onSelect = { onUpdateSettings(settings.copy(channelLogoSize = it)) }
        )
        SettingsChoiceChipGroup(
            label = "Channel Name Text Size",
            options = ChannelTextSizeOption.entries,
            selected = settings.channelNameTextSize,
            labelOf = { it.label },
            hapticEnabled = settings.hapticFeedbackEnabled,
            onSelect = { onUpdateSettings(settings.copy(channelNameTextSize = it)) }
        )
        SettingsChoiceChipGroup(
            label = "Home Section Order",
            options = HomeContentOrder.entries,
            selected = settings.homeContentOrder,
            labelOf = { it.label },
            hapticEnabled = settings.hapticFeedbackEnabled,
            onSelect = { onUpdateSettings(settings.copy(homeContentOrder = it)) }
        )
        SettingsChoiceChipGroup(
            label = "Default Highlight Country",
            options = countryOptions,
            selected = countryOptions.firstOrNull { it.first == settings.defaultCountryCode } ?: countryOptions.first(),
            labelOf = { it.second },
            hapticEnabled = settings.hapticFeedbackEnabled,
            onSelect = { onUpdateSettings(settings.copy(defaultCountryCode = it.first)) }
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        SettingsToggleRow(
            title = "Show Categories Preview",
            subtitle = "Display quick TV category tiles on Home",
            checked = settings.showCategorySection,
            hapticEnabled = settings.hapticFeedbackEnabled,
            onCheckedChange = { onUpdateSettings(settings.copy(showCategorySection = it)) }
        )
        SettingsToggleRow(
            title = "Show Favorites on Home",
            subtitle = "Pin your saved favorite channels near the top",
            checked = settings.showFavoritesSection,
            hapticEnabled = settings.hapticFeedbackEnabled,
            onCheckedChange = { onUpdateSettings(settings.copy(showFavoritesSection = it)) }
        )
        SettingsToggleRow(
            title = "Show Recently Watched",
            subtitle = "Quick resume rail for your latest channels",
            checked = settings.showRecentlyWatched,
            hapticEnabled = settings.hapticFeedbackEnabled,
            onCheckedChange = { onUpdateSettings(settings.copy(showRecentlyWatched = it)) }
        )
    }
}

@Composable
fun PlayerCustomizationCard(
    settings: AppUserSettings,
    language: AppLanguage,
    backgroundPlayEnabled: Boolean,
    preferredQuality: VideoQualityPreference,
    advancedMode: Boolean,
    onToggleBackgroundPlay: (Boolean) -> Unit,
    onSelectPreferredQuality: (VideoQualityPreference) -> Unit,
    onUpdateSettings: (AppUserSettings) -> Unit
) {
    val audioChoices = listOf("" to "Auto (Default)", "bn" to "Bengali", "en" to "English", "hi" to "Hindi")
    SettingsSectionCard(
        icon = Icons.Filled.PlayCircleOutline,
        title = if (language == AppLanguage.BN) "ভিডিও প্লেয়ার সেটিংস" else "Video Player & Streaming",
        subtitle = "Real Media3 ExoPlayer engine, decoder, buffer, aspect & orientation",
        cornerRadiusDp = settings.cardCornerRadiusDp,
        testTag = "settings_player_card"
    ) {
        SettingsToggleRow(
            title = "Background Play & PiP",
            subtitle = "Keep audio & video playing when you exit the app",
            checked = backgroundPlayEnabled,
            hapticEnabled = settings.hapticFeedbackEnabled,
            onCheckedChange = onToggleBackgroundPlay,
            switchTestTag = "settings_background_play_switch"
        )
        SettingsChoiceChipGroup(
            label = "Default Video Quality",
            options = VideoQualityPreference.entries,
            selected = preferredQuality,
            labelOf = { it.shortLabel },
            hapticEnabled = settings.hapticFeedbackEnabled,
            tagPrefix = "settings_quality",
            keyOf = { it.key },
            onSelect = onSelectPreferredQuality
        )
        SettingsToggleRow(
            title = "Auto Play Channels",
            subtitle = "Start playback immediately when opening a channel",
            checked = settings.autoPlayEnabled,
            hapticEnabled = settings.hapticFeedbackEnabled,
            onCheckedChange = { onUpdateSettings(settings.copy(autoPlayEnabled = it)) }
        )
        SettingsToggleRow(
            title = "Keep Screen On During Playback",
            subtitle = "Prevent device display timeout while watching live TV",
            checked = settings.keepScreenOn,
            hapticEnabled = settings.hapticFeedbackEnabled,
            onCheckedChange = { onUpdateSettings(settings.copy(keepScreenOn = it)) }
        )

        if (advancedMode) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            SettingsChoiceChipGroup(
                label = "Playback Engine",
                options = PlaybackEngineMode.entries,
                selected = settings.playbackEngineMode,
                labelOf = { it.label },
                hapticEnabled = settings.hapticFeedbackEnabled,
                onSelect = { onUpdateSettings(settings.copy(playbackEngineMode = it)) }
            )
            SettingsToggleRow(
                title = "Auto Fullscreen on Launch",
                subtitle = "Open player directly in immersive landscape mode",
                checked = settings.autoFullscreen,
                hapticEnabled = settings.hapticFeedbackEnabled,
                onCheckedChange = { onUpdateSettings(settings.copy(autoFullscreen = it)) }
            )
            SettingsChoiceChipGroup(
                label = "Screen Orientation",
                options = ScreenOrientationPref.entries,
                selected = settings.screenOrientationPref,
                labelOf = { it.label },
                hapticEnabled = settings.hapticFeedbackEnabled,
                onSelect = { onUpdateSettings(settings.copy(screenOrientationPref = it)) }
            )
            SettingsChoiceChipGroup(
                label = "Video Decoder (Applies on New Session)",
                options = PlayerDecoderPreference.entries,
                selected = settings.decoderPreference,
                labelOf = { it.label },
                hapticEnabled = settings.hapticFeedbackEnabled,
                onSelect = { onUpdateSettings(settings.copy(decoderPreference = it)) }
            )
            SettingsChoiceChipGroup(
                label = "Buffering Profile",
                options = BufferProfile.entries,
                selected = settings.bufferProfile,
                labelOf = { it.label },
                hapticEnabled = settings.hapticFeedbackEnabled,
                onSelect = { onUpdateSettings(settings.copy(bufferProfile = it)) }
            )
            SettingsChoiceChipGroup(
                label = "Default Aspect Ratio",
                options = AspectRatioMode.entries,
                selected = settings.defaultAspectRatio,
                labelOf = { it.label },
                hapticEnabled = settings.hapticFeedbackEnabled,
                onSelect = { onUpdateSettings(settings.copy(defaultAspectRatio = it)) }
            )
            SettingsChoiceChipGroup(
                label = "Preferred Audio Language",
                options = audioChoices,
                selected = audioChoices.firstOrNull { it.first == settings.preferredAudioLanguage } ?: audioChoices.first(),
                labelOf = { it.second },
                hapticEnabled = settings.hapticFeedbackEnabled,
                onSelect = { onUpdateSettings(settings.copy(preferredAudioLanguage = it.first)) }
            )
            SettingsToggleRow(
                title = "Subtitles / Captions",
                subtitle = "Enable subtitle & closed-caption tracks when available",
                checked = settings.subtitlesEnabled,
                hapticEnabled = settings.hapticFeedbackEnabled,
                onCheckedChange = { onUpdateSettings(settings.copy(subtitlesEnabled = it)) }
            )
            SettingsToggleRow(
                title = "Touch & Control Gestures",
                subtitle = "Double-tap fullscreen & tap-to-toggle player overlay",
                checked = settings.playerGesturesEnabled,
                hapticEnabled = settings.hapticFeedbackEnabled,
                onCheckedChange = { onUpdateSettings(settings.copy(playerGesturesEnabled = it)) }
            )
        }
    }
}

@Composable
fun LanguageRegionCard(
    settings: AppUserSettings,
    language: AppLanguage,
    advancedMode: Boolean,
    onSelectLanguage: (AppLanguage) -> Unit,
    onUpdateSettings: (AppUserSettings) -> Unit
) {
    SettingsSectionCard(
        icon = Icons.Filled.Language,
        title = if (language == AppLanguage.BN) "ভাষা ও অঞ্চল সেটিংস" else "Language & Region",
        subtitle = "Instant bilingual UI, date/time formatting & regional priority",
        cornerRadiusDp = settings.cardCornerRadiusDp,
        testTag = "settings_language_region_card"
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("App Language", style = MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AppLanguage.entries.forEach { lang ->
                    val selected = lang == language
                    Surface(
                        onClick = { onSelectLanguage(lang) },
                        shape = RoundedCornerShape(50),
                        color = if (selected) ElectricBlue else MaterialTheme.colorScheme.surfaceContainerHigh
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
        if (advancedMode) {
            SettingsChoiceChipGroup(
                label = "Date Format",
                options = DateFormatOption.entries,
                selected = settings.dateFormat,
                labelOf = { it.label },
                hapticEnabled = settings.hapticFeedbackEnabled,
                onSelect = { onUpdateSettings(settings.copy(dateFormat = it)) }
            )
            SettingsChoiceChipGroup(
                label = "Time Format",
                options = TimeFormatOption.entries,
                selected = settings.timeFormat,
                labelOf = { it.label },
                hapticEnabled = settings.hapticFeedbackEnabled,
                onSelect = { onUpdateSettings(settings.copy(timeFormat = it)) }
            )
            SettingsChoiceChipGroup(
                label = "Time Zone",
                options = TimeZoneOption.entries,
                selected = settings.timeZoneOption,
                labelOf = { it.label },
                hapticEnabled = settings.hapticFeedbackEnabled,
                onSelect = { onUpdateSettings(settings.copy(timeZoneOption = it)) }
            )
            SettingsChoiceChipGroup(
                label = "Home Channel Region Priority",
                options = ChannelRegionPref.entries,
                selected = settings.channelRegionPref,
                labelOf = { it.label },
                hapticEnabled = settings.hapticFeedbackEnabled,
                onSelect = { onUpdateSettings(settings.copy(channelRegionPref = it)) }
            )
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh
            ) {
                Text(
                    text = "Live Format Preview: ${formatTimestampWithSettings(System.currentTimeMillis(), settings, includeTime = true)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(10.dp)
                )
            }
        }
    }
}

@Composable
fun NotificationsSettingsCard(
    settings: AppUserSettings,
    language: AppLanguage,
    onUpdateSettings: (AppUserSettings) -> Unit
) {
    SettingsSectionCard(
        icon = Icons.Filled.NotificationsActive,
        title = if (language == AppLanguage.BN) "নোটিফিকেশন সেটিংস" else "Notification Controls",
        subtitle = "Customize update alerts while keeping critical security alerts active",
        cornerRadiusDp = settings.cardCornerRadiusDp,
        testTag = "settings_notifications_card"
    ) {
        SettingsToggleRow(
            title = "App Update Available Alerts",
            subtitle = "Notify when a new verified release is ready",
            checked = settings.updateCheckNotificationEnabled,
            hapticEnabled = settings.hapticFeedbackEnabled,
            onCheckedChange = { onUpdateSettings(settings.copy(updateCheckNotificationEnabled = it)) }
        )
        SettingsToggleRow(
            title = "Download Progress Notifications",
            subtitle = "Show live APK download percentage in notification shade",
            checked = settings.downloadProgressNotificationEnabled,
            hapticEnabled = settings.hapticFeedbackEnabled,
            onCheckedChange = { onUpdateSettings(settings.copy(downloadProgressNotificationEnabled = it)) }
        )
        SettingsToggleRow(
            title = "Update Ready to Install Alerts",
            subtitle = "Alert when background update verification finishes",
            checked = settings.updateReadyNotificationEnabled,
            hapticEnabled = settings.hapticFeedbackEnabled,
            onCheckedChange = { onUpdateSettings(settings.copy(updateReadyNotificationEnabled = it)) }
        )
        SettingsToggleRow(
            title = "General App Notifications",
            subtitle = "Playback & informational service notices",
            checked = settings.generalNotificationEnabled,
            hapticEnabled = settings.hapticFeedbackEnabled,
            onCheckedChange = { onUpdateSettings(settings.copy(generalNotificationEnabled = it)) }
        )
        SettingsToggleRow(
            title = "Notification Sound",
            subtitle = "Play alert tone on non-silent update events",
            checked = settings.notificationSoundEnabled,
            hapticEnabled = settings.hapticFeedbackEnabled,
            onCheckedChange = { onUpdateSettings(settings.copy(notificationSoundEnabled = it)) }
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        // Mandatory security / forced update row — cannot be disabled
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("settings_mandatory_security_row"),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Lock,
                    contentDescription = "Mandatory security notifications locked on",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Column {
                    Text("Critical Security & Forced Update Alerts", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "Always enabled for app integrity and cannot be turned off",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Switch(
                checked = true,
                onCheckedChange = {},
                enabled = false,
                modifier = Modifier.testTag("settings_mandatory_security_notif_switch")
            )
        }
    }
}
