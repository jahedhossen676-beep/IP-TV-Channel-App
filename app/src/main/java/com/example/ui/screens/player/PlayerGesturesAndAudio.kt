package com.example.ui.screens.player

import android.content.Context
import android.media.AudioManager
import android.provider.Settings
import android.view.Window
import android.view.WindowManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.BrightnessHigh
import androidx.compose.material.icons.filled.BrightnessLow
import androidx.compose.material.icons.filled.BrightnessMedium
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.media3.session.MediaController
import com.example.playback.PlaybackRuntimeState
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CrispWhite
import com.example.ui.theme.DeepNavy
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricBlueBright
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.ObsidianBlack
import kotlin.math.roundToInt

enum class PlayerGestureKind {
    BRIGHTNESS,
    VOLUME
}

object PlayerDeviceControls {
    fun readDeviceVolumePercent(context: Context): Int {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return 80
        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val cur = am.getStreamVolume(AudioManager.STREAM_MUSIC).coerceIn(0, max)
        return ((cur * 100f) / max).roundToInt().coerceIn(0, 100)
    }

    fun readEffectiveVolumeBoostPercent(context: Context, player: MediaController?): Int {
        val devicePct = readDeviceVolumePercent(context)
        if (player != null && player.volume == 0f) return 0
        if (devicePct >= 98) {
            return PlaybackRuntimeState.audioBoostPercent.value.coerceIn(100, PlaybackRuntimeState.MAX_AUDIO_BOOST_PERCENT)
        }
        return devicePct
    }

    fun applyVolumeAndBoost(
        context: Context,
        percent: Int,
        player: MediaController?
    ): Int {
        val clamped = percent.coerceIn(0, PlaybackRuntimeState.MAX_AUDIO_BOOST_PERCENT)
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        if (am != null) {
            val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
            val targetStreamVol = if (clamped >= 100) {
                max
            } else {
                ((clamped / 100f) * max).roundToInt().coerceIn(0, max)
            }
            runCatching {
                am.setStreamVolume(AudioManager.STREAM_MUSIC, targetStreamVol, 0)
            }
        }
        if (clamped == 0) {
            player?.volume = 0f
            PlaybackRuntimeState.isMuted = true
            PlaybackRuntimeState.setAudioBoostPercent(100)
        } else if (clamped <= 100) {
            player?.volume = 1f
            PlaybackRuntimeState.isMuted = false
            PlaybackRuntimeState.setAudioBoostPercent(100)
        } else {
            player?.volume = 1f
            PlaybackRuntimeState.isMuted = false
            PlaybackRuntimeState.setAudioBoostPercent(clamped)
        }
        PlaybackRuntimeState.notifyPipParamsChanged()
        return clamped
    }

    fun readInitialBrightness(context: Context, window: Window?): Float {
        val winVal = window?.attributes?.screenBrightness ?: WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        if (winVal in 0.01f..1.0f) return winVal
        val sysInt = runCatching {
            Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 140)
        }.getOrDefault(140)
        return (sysInt / 255f).coerceIn(0.08f, 1.0f)
    }

    fun applyWindowBrightness(window: Window?, fraction: Float): Float {
        val clamped = fraction.coerceIn(0.02f, 1.0f)
        val win = window ?: return clamped
        val params = win.attributes
        params.screenBrightness = clamped
        win.attributes = params
        return clamped
    }

    fun restoreSystemBrightness(window: Window?) {
        val win = window ?: return
        val params = win.attributes
        params.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        win.attributes = params
    }
}

@Composable
fun PlayerGestureHud(
    kind: PlayerGestureKind,
    percent: Int,
    modifier: Modifier = Modifier
) {
    val isBoost = kind == PlayerGestureKind.VOLUME && percent > 100
    val accent = when {
        kind == PlayerGestureKind.BRIGHTNESS -> AmberWarning
        isBoost -> EmeraldOnline
        else -> ElectricBlueBright
    }
    val progressFraction = when (kind) {
        PlayerGestureKind.BRIGHTNESS -> (percent / 100f).coerceIn(0f, 1f)
        PlayerGestureKind.VOLUME -> (percent / 200f).coerceIn(0f, 1f)
    }
    val icon = when (kind) {
        PlayerGestureKind.BRIGHTNESS -> when {
            percent >= 70 -> Icons.Filled.BrightnessHigh
            percent >= 30 -> Icons.Filled.BrightnessMedium
            else -> Icons.Filled.BrightnessLow
        }
        PlayerGestureKind.VOLUME -> if (percent <= 0) {
            Icons.AutoMirrored.Filled.VolumeOff
        } else {
            Icons.AutoMirrored.Filled.VolumeUp
        }
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = ObsidianBlack.copy(alpha = 0.84f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.7f)),
        modifier = modifier
            .width(196.dp)
            .testTag(if (kind == PlayerGestureKind.BRIGHTNESS) "player_brightness_hud" else "player_volume_hud")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(22.dp)
                )
                Text(
                    text = if (kind == PlayerGestureKind.BRIGHTNESS) {
                        "Brightness $percent%"
                    } else {
                        "Volume $percent%"
                    },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = CrispWhite
                )
                if (isBoost) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = EmeraldOnline.copy(alpha = 0.22f)
                    ) {
                        Text(
                            text = "BOOST",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = EmeraldOnline,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(DeepNavy)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progressFraction)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(3.dp))
                        .background(if (isBoost) EmeraldOnline else ElectricBlue)
                )
            }
        }
    }
}
