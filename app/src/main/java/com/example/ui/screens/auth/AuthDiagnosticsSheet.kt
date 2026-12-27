package com.example.ui.screens.auth

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.repository.AuthDiagnostics
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CrispWhite
import com.example.ui.theme.DeepNavy
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricBlueBright
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.LivePulseRed
import com.example.ui.theme.MutedSlate

@Composable
fun AuthDiagnosticsDialog(
    onDismiss: () -> Unit,
    onOpenWebGoogleSignIn: () -> Unit
) {
    val context = LocalContext.current
    val report = remember(context) { AuthDiagnostics.inspect(context) }
    var copied by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = DeepNavy,
        titleContentColor = CrispWhite,
        textContentColor = MutedSlate,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.PhoneAndroid,
                    contentDescription = null,
                    tint = ElectricBlueBright
                )
                Text(
                    text = "Google Login Diagnostics",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                DiagnosticRow(
                    label = "Environment",
                    value = if (report.isLikelyEmulator) "Preview / Emulator" else "Real Android Device",
                    ok = !report.isLikelyEmulator
                )
                DiagnosticRow(
                    label = "Android OS",
                    value = "${report.androidVersion} (API ${report.apiLevel})",
                    ok = report.apiLevel >= 30
                )
                DiagnosticRow(
                    label = "Device",
                    value = report.deviceModel,
                    ok = true
                )
                DiagnosticRow(
                    label = "Play Services",
                    value = report.playServicesStatus,
                    ok = report.isPlayServicesAvailable
                )
                DiagnosticRow(
                    label = "Web Client ID",
                    value = if (report.webClientIdConfigured) "Configured" else "Missing",
                    ok = report.webClientIdConfigured
                )
                DiagnosticRow(
                    label = "Package",
                    value = report.packageName,
                    ok = true
                )
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = ElectricBlue.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, ElectricBlueBright.copy(alpha = 0.35f))
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "APK Signing SHA-1",
                            style = MaterialTheme.typography.labelSmall,
                            color = ElectricBlueBright
                        )
                        Text(
                            text = report.signingSha1,
                            style = MaterialTheme.typography.bodySmall,
                            color = CrispWhite
                        )
                        Spacer(modifier = Modifier.size(4.dp))
                        Text(
                            text = "APK Signing SHA-256",
                            style = MaterialTheme.typography.labelSmall,
                            color = ElectricBlueBright
                        )
                        Text(
                            text = report.signingSha256,
                            style = MaterialTheme.typography.bodySmall,
                            color = CrispWhite
                        )
                    }
                }
                Text(
                    text = "Last status: ${report.lastAuthEvent}",
                    style = MaterialTheme.typography.labelSmall,
                    color = AmberWarning
                )
                HorizontalDivider(color = CrispWhite.copy(alpha = 0.12f))
                Text(
                    text = if (report.isLikelyEmulator) {
                        "AI Studio Mobile Preview / Emulator typically has no saved personal Gmail accounts. This is expected — use Guest Mode or Email Login here, and install the Debug APK on a real Android phone to test Google Sign-In."
                    } else {
                        "If 'No accounts found' appears on a real phone: update Google Play Services, clear Play Services cache, verify this APK SHA-1 matches Firebase Console (Authentication > Google enabled), or tap 'Web Google Sign-In' below."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MutedSlate
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onDismiss()
                    onOpenWebGoogleSignIn()
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = ElectricBlue,
                    contentColor = CrispWhite
                ),
                modifier = Modifier.testTag("diagnostics_web_signin_button")
            ) {
                Text("Web Google Sign-In")
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(
                    onClick = {
                        val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        cb?.setPrimaryClip(ClipData.newPlainText("Auth Diagnostics", report.toPlainTextReport()))
                        copied = true
                    },
                    modifier = Modifier.testTag("diagnostics_copy_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.ContentCopy,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.size(4.dp))
                    Text(if (copied) "Copied" else "Copy")
                }
                TextButton(onClick = onDismiss) {
                    Text("Close")
                }
            }
        }
    )
}

@Composable
private fun DiagnosticRow(
    label: String,
    value: String,
    ok: Boolean
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MutedSlate
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = if (ok) Icons.Filled.CheckCircle else Icons.Filled.ErrorOutline,
                contentDescription = null,
                tint = if (ok) EmeraldOnline else LivePulseRed,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelMedium,
                color = CrispWhite,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}
