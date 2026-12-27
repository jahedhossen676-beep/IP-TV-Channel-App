package com.example.ui.screens.player

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.HourglassEmpty
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.Channel
import com.example.playback.PlaybackVerificationChecklist
import com.example.playback.YouTubeVerificationStatus
import com.example.playback.classifyYouTubeVerificationStatus
import com.example.playback.currentAndroidVersionLabel
import com.example.playback.currentDeviceModelLabel
import com.example.playback.formatQaTestDate
import com.example.playback.formatYouTubeStateLabel
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricBlueBright
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.LivePulseRed

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlaybackChecklistDialog(
    channel: Channel,
    existing: PlaybackVerificationChecklist?,
    observedFirstFrame: Boolean,
    observedBufferingCount: Int,
    observedLastError: String?,
    onDismiss: () -> Unit,
    onSave: (PlaybackVerificationChecklist) -> Unit,
    observedYtOnReady: Boolean = false,
    observedYtStateCode: Int? = null,
    observedYtErrorCode: Int? = null
) {
    val defaultDeviceModel = remember { currentDeviceModelLabel() }
    val defaultAndroidVersion = remember { currentAndroidVersionLabel() }
    val defaultDate = remember { formatQaTestDate() }

    var videoOk by remember(channel.id, existing) { mutableStateOf(existing?.videoOk) }
    var audioOk by remember(channel.id, existing) { mutableStateOf(existing?.audioOk) }
    var bufferingOk by remember(channel.id, existing) { mutableStateOf(existing?.bufferingOk) }
    var fullscreenOk by remember(channel.id, existing) { mutableStateOf(existing?.fullscreenOk) }
    var rotationOk by remember(channel.id, existing) { mutableStateOf(existing?.rotationOk) }
    var switchingOk by remember(channel.id, existing) { mutableStateOf(existing?.switchingOk) }

    var deviceModel by remember(channel.id, existing) {
        mutableStateOf(existing?.deviceModel?.ifBlank { defaultDeviceModel } ?: defaultDeviceModel)
    }
    var androidVersion by remember(channel.id, existing) {
        mutableStateOf(existing?.androidVersion?.ifBlank { defaultAndroidVersion } ?: defaultAndroidVersion)
    }
    var testDate by remember(channel.id, existing) {
        mutableStateOf(existing?.testDate?.ifBlank { defaultDate } ?: defaultDate)
    }
    var errorDetails by remember(channel.id, existing, observedLastError) {
        mutableStateOf(
            existing?.errorDetails?.ifBlank {
                observedLastError.orEmpty().ifBlank { existing.autoLastError }
            } ?: observedLastError.orEmpty()
        )
    }
    var notes by remember(channel.id, existing) { mutableStateOf(existing?.notes.orEmpty()) }

    val effectiveYtReady = observedYtOnReady || (existing?.ytOnReadyFired == true)
    val effectiveYtState = observedYtStateCode ?: existing?.ytLastStateCode
    val effectiveYtError = if (observedFirstFrame || observedYtStateCode == 1) {
        null
    } else {
        observedYtErrorCode ?: existing?.ytErrorCode
    }
    val effectiveFirstFrame = observedFirstFrame || (existing?.autoFirstFrameObserved == true) || effectiveYtState == 1
    var selectedYtStatus by remember(channel.id, existing, effectiveYtReady, effectiveYtState, effectiveYtError, effectiveFirstFrame) {
        val derived = classifyYouTubeVerificationStatus(
            onReadyFired = effectiveYtReady,
            lastStateCode = effectiveYtState,
            errorCode = effectiveYtError,
            firstFrameObserved = effectiveFirstFrame
        )
        val initial = when {
            existing == null -> derived
            existing.resolvedYouTubeStatus() == YouTubeVerificationStatus.EXTERNAL_YOUTUBE_ONLY ->
                YouTubeVerificationStatus.EXTERNAL_YOUTUBE_ONLY
            derived != YouTubeVerificationStatus.DEVICE_TEST_PENDING -> derived
            else -> existing.resolvedYouTubeStatus()
        }
        mutableStateOf(initial)
    }

    val checks = listOf(
        Triple("1. Video Rendering", "ভিডিও ছবি পরিষ্কার ও সঠিকভাবে চলছে কি না", videoOk to { v: Boolean? -> videoOk = v }),
        Triple("2. Audio Output", "শব্দ পরিষ্কার ও অডিও-ভিডিও সিঙ্ক ঠিক আছে কি না", audioOk to { v: Boolean? -> audioOk = v }),
        Triple("3. Buffering & Reconnect", "বাফারিং ছাড়া স্মুথ এবং রিকানেক্ট কাজ করছে কি না", bufferingOk to { v: Boolean? -> bufferingOk = v }),
        Triple("4. Fullscreen & Rotation", "ফুলস্ক্রিন ও পোর্ট্রেট/ল্যান্ডস্কেপ ঘোরানো ঠিক আছে কি না", fullscreenOk to { v: Boolean? -> fullscreenOk = v }),
        Triple("5. Live Playback", "বাস্তব লাইভ ফিড চালু আছে (VOD/Dead নয়)", rotationOk to { v: Boolean? -> rotationOk = v }),
        Triple("6. Channel Switching", "Next / Previous চ্যানেলে সুইচ করলে ঠিক চলছে কি না", switchingOk to { v: Boolean? -> switchingOk = v })
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Device Playback QA", style = MaterialTheme.typography.titleLarge)
                Text(
                    text = "${channel.name} • ${channel.effectivePlaybackMethod().displayLabel}",
                    style = MaterialTheme.typography.bodySmall,
                    color = ElectricBlueBright
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 480.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = AmberWarning.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.45f))
                ) {
                    Text(
                        text = "HTTP 200 প্রোব বাস্তব ডিভাইস প্লেব্যাকের প্রমাণ নয়। বাস্তব Android ফোনে প্রতিটি ধাপ যাচাই করে সংরক্ষণ করুন।",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(10.dp)
                    )
                }

                // Live Player Session Telemetry & Device Metadata
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.PhoneAndroid,
                                contentDescription = null,
                                tint = ElectricBlueBright,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Device Telemetry & Metadata",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = ElectricBlueBright
                            )
                        }
                        val firstFrameText = if (effectiveFirstFrame) "Yes" else "Not observed yet"
                        val bufCount = maxOf(observedBufferingCount, existing?.autoBufferingEvents ?: 0)
                        val errText = observedLastError ?: existing?.autoLastError.orEmpty().ifBlank { "None" }
                        Text(
                            text = "First frame: $firstFrameText • Buffering events: $bufCount",
                            style = MaterialTheme.typography.bodySmall
                        )
                        if (channel.isYouTubeEmbed) {
                            Text(
                                text = "onReady: ${if (effectiveYtReady) "Fired" else "Not fired"} • Playback State: ${formatYouTubeStateLabel(effectiveYtState)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (effectiveYtState == 1) EmeraldOnline else MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Error Code: ${effectiveYtError?.toString() ?: "None"}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = if (effectiveYtError == null) EmeraldOnline else LivePulseRed,
                                modifier = Modifier.testTag("qa_yt_error_code_text")
                            )
                        }
                        Text(
                            text = "Observed error: $errText",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (errText == "None") EmeraldOnline else LivePulseRed
                        )
                    }
                }

                if (channel.isYouTubeEmbed) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, ElectricBlue.copy(alpha = 0.45f))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "YouTube Live Verification Status",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = ElectricBlueBright
                            )
                            Text(
                                text = "WebView load বা onReady() একা Working হিসেবে গণ্য হবে না। প্রকৃত ভিডিও চালু না হলে DEVICE TEST PENDING থাকবে।",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                YouTubeVerificationStatus.entries.forEach { st ->
                                    FilterChip(
                                        selected = selectedYtStatus == st,
                                        onClick = { selectedYtStatus = st },
                                        label = {
                                            Text(
                                                text = st.displayLabel,
                                                style = MaterialTheme.typography.labelSmall
                                            )
                                        },
                                        modifier = Modifier.testTag("qa_yt_status_${st.key}")
                                    )
                                }
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = deviceModel,
                    onValueChange = { deviceModel = it.take(80) },
                    label = { Text("Device Model") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("qa_device_model_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = androidVersion,
                        onValueChange = { androidVersion = it.take(40) },
                        label = { Text("Android Version") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("qa_android_version_input")
                    )
                    OutlinedTextField(
                        value = testDate,
                        onValueChange = { testDate = it.take(32) },
                        label = { Text("Test Date") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("qa_test_date_input")
                    )
                }

                checks.forEachIndexed { idx, (title, subtitle, statePair) ->
                    val (currentVal, updater) = statePair
                    val statusTint = when (currentVal) {
                        true -> EmeraldOnline
                        false -> LivePulseRed
                        null -> AmberWarning
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, statusTint.copy(alpha = 0.45f))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = when (currentVal) {
                                        true -> Icons.Filled.CheckCircle
                                        false -> Icons.Filled.ErrorOutline
                                        null -> Icons.Filled.HourglassEmpty
                                    },
                                    contentDescription = null,
                                    tint = statusTint,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            }
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(
                                    selected = currentVal == true,
                                    onClick = { updater(true) },
                                    label = { Text("Pass") },
                                    modifier = Modifier.testTag("qa_check_${idx + 1}_pass")
                                )
                                FilterChip(
                                    selected = currentVal == false,
                                    onClick = { updater(false) },
                                    label = { Text("Fail") },
                                    modifier = Modifier.testTag("qa_check_${idx + 1}_fail")
                                )
                                FilterChip(
                                    selected = currentVal == null,
                                    onClick = { updater(null) },
                                    label = { Text("Pending") },
                                    modifier = Modifier.testTag("qa_check_${idx + 1}_pending")
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            videoOk = true
                            audioOk = true
                            bufferingOk = true
                            fullscreenOk = true
                            rotationOk = true
                            switchingOk = true
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("mark_all_checks_passed_button")
                    ) {
                        Text("Mark All 6 Passed")
                    }
                    OutlinedButton(
                        onClick = {
                            videoOk = null
                            audioOk = null
                            bufferingOk = null
                            fullscreenOk = null
                            rotationOk = null
                            switchingOk = null
                        },
                        modifier = Modifier.testTag("reset_checks_pending_button")
                    ) {
                        Text("Pending")
                    }
                }

                OutlinedTextField(
                    value = errorDetails,
                    onValueChange = { errorDetails = it.take(300) },
                    label = { Text("Error Details (if any issue observed)") },
                    minLines = 2,
                    maxLines = 3,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("qa_error_details_input")
                )

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it.take(300) },
                    label = { Text("Device QA Notes (optional)") },
                    minLines = 2,
                    maxLines = 3,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("qa_notes_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val now = System.currentTimeMillis()
                    val guardedYtStatus = if (
                        channel.isYouTubeEmbed &&
                        selectedYtStatus == YouTubeVerificationStatus.IN_APP_PLAYBACK_WORKING &&
                        !effectiveFirstFrame &&
                        effectiveYtState != 1
                    ) {
                        YouTubeVerificationStatus.DEVICE_TEST_PENDING
                    } else {
                        selectedYtStatus
                    }
                    val updated = PlaybackVerificationChecklist(
                        channelId = channel.id,
                        channelName = channel.name,
                        playbackMethod = channel.effectivePlaybackMethod().value,
                        videoOk = videoOk,
                        audioOk = audioOk,
                        bufferingOk = bufferingOk,
                        fullscreenOk = fullscreenOk,
                        rotationOk = rotationOk,
                        switchingOk = switchingOk,
                        autoFirstFrameObserved = effectiveFirstFrame,
                        autoBufferingEvents = maxOf(observedBufferingCount, existing?.autoBufferingEvents ?: 0),
                        autoLastError = observedLastError ?: existing?.autoLastError.orEmpty(),
                        notes = notes.trim(),
                        updatedAtMs = now,
                        deviceModel = deviceModel.trim().ifBlank { defaultDeviceModel },
                        androidVersion = androidVersion.trim().ifBlank { defaultAndroidVersion },
                        testDate = testDate.trim().ifBlank { formatQaTestDate(now) },
                        errorDetails = errorDetails.trim(),
                        ytOnReadyFired = effectiveYtReady,
                        ytLastStateCode = effectiveYtState,
                        ytErrorCode = effectiveYtError,
                        ytVerificationStatus = guardedYtStatus.key
                    )
                    onSave(updated)
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue),
                modifier = Modifier.testTag("save_device_checklist_button")
            ) {
                Text("Save Device QA")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
