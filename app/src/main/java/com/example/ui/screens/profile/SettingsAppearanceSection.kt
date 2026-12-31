package com.example.ui.screens.profile

import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ColorLens
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.settings.AppThemeMode
import com.example.settings.AppUserSettings
import com.example.settings.CustomThemePreset
import com.example.settings.ThemePresets
import com.example.settings.isArgbDark
import com.example.ui.strings.AppLanguage
import kotlin.math.roundToInt

private enum class CustomColorRole(val label: String) {
    PRIMARY("Primary"),
    SECONDARY("Secondary"),
    ACCENT("Accent"),
    BACKGROUND("Background"),
    CARD("Card"),
    TEXT("Text"),
    NAV_BAR("Nav Bar")
}

private val QuickColorSwatches: List<Long> = listOf(
    0xFF1E88FF, 0xFF0EA5E9, 0xFF10B981, 0xFF14B8A6,
    0xFF8B5CF6, 0xFFEC4899, 0xFFE50914, 0xFFF59E0B,
    0xFF0A0A0D, 0xFF000000, 0xFF1A1A22, 0xFF121218,
    0xFFF4F7FC, 0xFFFFFFFF, 0xFF091229, 0xFFE8EFF9
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsAppearanceSection(
    settings: AppUserSettings,
    language: AppLanguage,
    onUpdateSettings: (AppUserSettings) -> Unit,
    onResetAppearance: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val haptics = LocalHapticFeedback.current
    var selectedRole by remember { mutableStateOf(CustomColorRole.PRIMARY) }

    fun triggerHaptic() {
        if (settings.hapticFeedbackEnabled) {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    Card(
        shape = RoundedCornerShape(settings.cardCornerRadiusDp.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("settings_appearance_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Palette,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Column {
                    Text(
                        text = if (language == AppLanguage.BN) "অ্যাপিয়ারেন্স ও থিম কাস্টমাইজেশন" else "Appearance & Theme Studio",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (language == AppLanguage.BN) {
                            "রিস্টার্ট ছাড়াই সাথে সাথে লাইভ থিম পরিবর্তন করুন"
                        } else {
                            "Live theme engine updates immediately without restarting"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Theme Mode Selection
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                AppThemeMode.entries.forEach { mode ->
                    val selected = settings.themeMode == mode
                    FilterChip(
                        selected = selected,
                        onClick = {
                            triggerHaptic()
                            onUpdateSettings(settings.copy(themeMode = mode))
                        },
                        label = {
                            Text(if (language == AppLanguage.BN) mode.labelBn else mode.labelEn)
                        },
                        leadingIcon = if (selected) {
                            { Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        } else null,
                        modifier = Modifier.testTag("settings_theme_${mode.key}")
                    )
                }
            }

            if (settings.themeMode == AppThemeMode.DYNAMIC && Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f)
                ) {
                    Text(
                        text = "Android 12+ is required for wallpaper Dynamic Color. Using sleek adaptive palette on this Android version.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            // Live Theme Preview Card
            LiveThemePreviewCard(settings = settings)

            // Preset Palettes
            Text(
                text = if (language == AppLanguage.BN) "থিম প্রিসেট প্যাক" else "Curated Theme Presets",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ThemePresets.all.forEach { preset ->
                    PresetSwatchChip(
                        preset = preset,
                        selected = settings.themeMode == AppThemeMode.CUSTOM && settings.customPresetId == preset.id,
                        onClick = {
                            triggerHaptic()
                            onUpdateSettings(settings.withPreset(preset))
                        }
                    )
                }
            }

            // Custom Color Role Editor
            AnimatedVisibility(visible = settings.themeMode == AppThemeMode.CUSTOM) {
                val activeArgb = roleArgb(settings, selectedRole)
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ColorLens,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Custom Color Roles",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        CustomColorRole.entries.forEach { role ->
                            val roleColor = Color(roleArgb(settings, role).toInt())
                            FilterChip(
                                selected = selectedRole == role,
                                onClick = {
                                    triggerHaptic()
                                    selectedRole = role
                                },
                                label = { Text(role.label) },
                                leadingIcon = {
                                    Box(
                                        modifier = Modifier
                                            .size(12.dp)
                                            .clip(CircleShape)
                                            .background(roleColor)
                                            .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                                    )
                                },
                                modifier = Modifier.testTag("settings_color_role_${role.name.lowercase()}")
                            )
                        }
                    }

                    // Quick Color Swatches
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        QuickColorSwatches.forEach { hex ->
                            val isSelected = (hex and 0xFFFFFFFFL) == (activeArgb and 0xFFFFFFFFL)
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(Color(hex.toInt()))
                                    .border(
                                        width = if (isSelected) 2.5.dp else 1.dp,
                                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                        shape = CircleShape
                                    )
                                    .clickable {
                                        triggerHaptic()
                                        onUpdateSettings(updateRoleArgb(settings, selectedRole, hex))
                                    }
                            )
                        }
                    }

                    // Live RGB Sliders for fine-tuning any color
                    val r = ((activeArgb shr 16) and 0xFFL).toInt()
                    val g = ((activeArgb shr 8) and 0xFFL).toInt()
                    val b = (activeArgb and 0xFFL).toInt()

                    RgbSliderRow(
                        label = "R",
                        value = r,
                        tint = Color(0xFFEF4444),
                        onChange = { nextR ->
                            val updated = (0xFFL shl 24) or (nextR.toLong() shl 16) or (g.toLong() shl 8) or b.toLong()
                            onUpdateSettings(updateRoleArgb(settings, selectedRole, updated))
                        }
                    )
                    RgbSliderRow(
                        label = "G",
                        value = g,
                        tint = Color(0xFF10B981),
                        onChange = { nextG ->
                            val updated = (0xFFL shl 24) or (r.toLong() shl 16) or (nextG.toLong() shl 8) or b.toLong()
                            onUpdateSettings(updateRoleArgb(settings, selectedRole, updated))
                        }
                    )
                    RgbSliderRow(
                        label = "B",
                        value = b,
                        tint = Color(0xFF3B82F6),
                        onChange = { nextB ->
                            val updated = (0xFFL shl 24) or (r.toLong() shl 16) or (g.toLong() shl 8) or nextB.toLong()
                            onUpdateSettings(updateRoleArgb(settings, selectedRole, updated))
                        }
                    )
                }
            }

            // Save & Reset Appearance Controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        triggerHaptic()
                        onResetAppearance()
                        onShowMessage("Appearance reset to default IP TV Channel theme.")
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("settings_reset_appearance_btn")
                ) {
                    Icon(Icons.Filled.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.size(6.dp))
                    Text("Reset Theme")
                }
                Button(
                    onClick = {
                        triggerHaptic()
                        onUpdateSettings(settings)
                        onShowMessage("Appearance saved & active across the app.")
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("settings_save_theme_btn")
                ) {
                    Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.size(6.dp))
                    Text("Apply Theme")
                }
            }
        }
    }
}

@Composable
private fun LiveThemePreviewCard(settings: AppUserSettings) {
    val bgColor = when (settings.themeMode) {
        AppThemeMode.CUSTOM -> Color(settings.customBackgroundArgb.toInt())
        AppThemeMode.AMOLED -> Color.Black
        AppThemeMode.LIGHT -> Color(0xFFF4F7FC)
        else -> MaterialTheme.colorScheme.background
    }
    val cardColor = when (settings.themeMode) {
        AppThemeMode.CUSTOM -> Color(settings.customCardArgb.toInt())
        AppThemeMode.AMOLED -> Color(0xFF0F0F14)
        AppThemeMode.LIGHT -> Color.White
        else -> MaterialTheme.colorScheme.surfaceContainer
    }
    val primaryColor = when (settings.themeMode) {
        AppThemeMode.CUSTOM -> Color(settings.customPrimaryArgb.toInt())
        else -> MaterialTheme.colorScheme.primary
    }
    val accentColor = when (settings.themeMode) {
        AppThemeMode.CUSTOM -> Color(settings.customAccentArgb.toInt())
        else -> MaterialTheme.colorScheme.tertiary
    }
    val textColor = when (settings.themeMode) {
        AppThemeMode.CUSTOM -> Color(settings.customTextArgb.toInt())
        AppThemeMode.LIGHT -> Color(0xFF091229)
        AppThemeMode.AMOLED, AppThemeMode.DARK -> Color.White
        else -> MaterialTheme.colorScheme.onSurface
    }
    val navColor = when (settings.themeMode) {
        AppThemeMode.CUSTOM -> Color(settings.customNavBarArgb.toInt())
        AppThemeMode.AMOLED -> Color(0xFF050507)
        AppThemeMode.LIGHT -> Color(0xFFE8EFF9)
        else -> MaterialTheme.colorScheme.surface
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(bgColor)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
            .testTag("settings_live_theme_preview")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "LIVE THEME PREVIEW",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = accentColor
                )
                Surface(
                    shape = RoundedCornerShape(50),
                    color = primaryColor
                ) {
                    Text(
                        text = settings.themeMode.labelEn,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isArgbDark(settings.customPrimaryArgb)) Color.White else Color.Black,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
            }
            Surface(
                shape = RoundedCornerShape(settings.cardCornerRadiusDp.coerceIn(6, 22).dp),
                color = cardColor,
                border = BorderStroke(1.dp, primaryColor.copy(alpha = 0.35f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(primaryColor.copy(alpha = 0.2f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Filled.Tv, contentDescription = null, tint = primaryColor, modifier = Modifier.size(18.dp))
                        }
                        Column {
                            Text("Channel Sample HD", style = MaterialTheme.typography.labelLarge, color = textColor)
                            Text("Live • Instant Switch", style = MaterialTheme.typography.labelSmall, color = textColor.copy(alpha = 0.7f))
                        }
                    }
                    Surface(shape = RoundedCornerShape(8.dp), color = primaryColor) {
                        Text(
                            text = "Watch",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(navColor)
                .padding(horizontal = 14.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            Text("Live TV", style = MaterialTheme.typography.labelSmall, color = primaryColor, fontWeight = FontWeight.Bold)
            Text("Home", style = MaterialTheme.typography.labelSmall, color = textColor.copy(alpha = 0.65f))
        }
    }
}

@Composable
private fun PresetSwatchChip(
    preset: CustomThemePreset,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
        ),
        modifier = Modifier.testTag("settings_preset_${preset.id}")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy((-6).dp)) {
                Box(
                    modifier = Modifier
                        .size(16.dp)
                        .clip(CircleShape)
                        .background(Color(preset.primaryArgb.toInt()))
                )
                Box(
                    modifier = Modifier
                        .size(16.dp)
                        .clip(CircleShape)
                        .background(Color(preset.secondaryArgb.toInt()))
                )
                Box(
                    modifier = Modifier
                        .size(16.dp)
                        .clip(CircleShape)
                        .background(Color(preset.backgroundArgb.toInt()))
                        .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                )
            }
            Text(
                text = preset.name,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            )
        }
    }
}

@Composable
private fun RgbSliderRow(
    label: String,
    value: Int,
    tint: Color,
    onChange: (Int) -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "$label ${value.toString().padStart(3, '0')}",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = tint
        )
        Slider(
            value = value.toFloat(),
            onValueChange = { onChange(it.roundToInt().coerceIn(0, 255)) },
            valueRange = 0f..255f,
            colors = SliderDefaults.colors(thumbColor = tint, activeTrackColor = tint),
            modifier = Modifier.weight(1f)
        )
    }
}

private fun roleArgb(settings: AppUserSettings, role: CustomColorRole): Long = when (role) {
    CustomColorRole.PRIMARY -> settings.customPrimaryArgb
    CustomColorRole.SECONDARY -> settings.customSecondaryArgb
    CustomColorRole.ACCENT -> settings.customAccentArgb
    CustomColorRole.BACKGROUND -> settings.customBackgroundArgb
    CustomColorRole.CARD -> settings.customCardArgb
    CustomColorRole.TEXT -> settings.customTextArgb
    CustomColorRole.NAV_BAR -> settings.customNavBarArgb
}

private fun updateRoleArgb(settings: AppUserSettings, role: CustomColorRole, argb: Long): AppUserSettings =
    when (role) {
        CustomColorRole.PRIMARY -> settings.copy(customPrimaryArgb = argb, customPresetId = "custom")
        CustomColorRole.SECONDARY -> settings.copy(customSecondaryArgb = argb, customPresetId = "custom")
        CustomColorRole.ACCENT -> settings.copy(customAccentArgb = argb, customPresetId = "custom")
        CustomColorRole.BACKGROUND -> settings.copy(customBackgroundArgb = argb, customPresetId = "custom")
        CustomColorRole.CARD -> settings.copy(customCardArgb = argb, customPresetId = "custom")
        CustomColorRole.TEXT -> settings.copy(customTextArgb = argb, customPresetId = "custom")
        CustomColorRole.NAV_BAR -> settings.copy(customNavBarArgb = argb, customPresetId = "custom")
    }
