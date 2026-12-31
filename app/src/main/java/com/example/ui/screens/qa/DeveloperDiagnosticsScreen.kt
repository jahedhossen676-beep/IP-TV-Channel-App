package com.example.ui.screens.qa

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.model.Channel
import com.example.data.network.IptvOrgLiveApi
import com.example.playback.DeveloperDiagnosticsState
import com.example.update.AppUpdateBackgroundCoordinator
import com.example.ui.theme.CrispWhite
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricBlueBright
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.LivePulseRed
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeveloperDiagnosticsScreen(
    allChannels: List<Channel>,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val snapshot by DeveloperDiagnosticsState.snapshot.collectAsStateWithLifecycle()
    val adminUpdateDiag by remember(context) {
        AppUpdateBackgroundCoordinator.getInstance(context)
    }.adminDiagnostics.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    fun refreshLiveTelemetry() {
        DeveloperDiagnosticsState.updateNetworkStatus(DeveloperDiagnosticsState.detectNetworkStatus(context))
        val uniqueCount = allChannels.asSequence().map { it.id }.distinct().count()
        val playableCount = allChannels.count { it.isLivePlayable }
        DeveloperDiagnosticsState.updateCatalogCounts(
            uniqueCount = uniqueCount,
            playableCount = playableCount
        )
        if (IptvOrgLiveApi.isLoaded) {
            DeveloperDiagnosticsState.updateIptvApiStatus(
                lastRefreshMs = IptvOrgLiveApi.lastLoadedAtMs,
                cachedStreamCount = IptvOrgLiveApi.loadedStreamCount,
                fromCache = IptvOrgLiveApi.lastLoadedFromCache
            )
        }
    }

    LaunchedEffect(allChannels.size) {
        refreshLiveTelemetry()
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.BugReport,
                            contentDescription = null,
                            tint = ElectricBlueBright
                        )
                        Text("Developer Diagnostics", style = MaterialTheme.typography.titleLarge)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("dev_diag_back_button")) {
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
                .testTag("dev_diagnostics_screen"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = ElectricBlue.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, ElectricBlueBright.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Lock,
                            contentDescription = null,
                            tint = ElectricBlueBright,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Hidden QA diagnostics view. API keys, passwords, tokens, and query strings are strictly redacted and never displayed.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            item {
                DiagnosticsSectionCard(title = "Live TV Catalog") {
                    DiagnosticsRow(
                        label = "Bundled channel count",
                        value = if (snapshot.bundledChannelCount > 0) "${snapshot.bundledChannelCount}" else "Loading / N/A",
                        accent = ElectricBlueBright
                    )
                    DiagnosticsRow(
                        label = "Unique channel count",
                        value = "${snapshot.uniqueChannelCount}",
                        accent = EmeraldOnline
                    )
                    DiagnosticsRow(
                        label = "Playable-marked entries",
                        value = "${snapshot.playableChannelCount}",
                        accent = ElectricBlueBright
                    )
                    DiagnosticsRow(
                        label = "IPTV API last refresh",
                        value = snapshot.formatLastRefreshLabel()
                    )
                    DiagnosticsRow(
                        label = "Cached stream count",
                        value = "${snapshot.cachedStreamCount}",
                        accent = if (snapshot.cachedStreamCount > 0) EmeraldOnline else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            item {
                DiagnosticsSectionCard(title = "Network Status") {
                    DiagnosticsRow(
                        label = "Current network status",
                        value = snapshot.networkStatus,
                        accent = if (snapshot.networkStatus.startsWith("Offline")) LivePulseRed else EmeraldOnline
                    )
                }
            }

            item {
                DiagnosticsSectionCard(title = "Active Player Telemetry") {
                    DiagnosticsRow(
                        label = "Player state",
                        value = snapshot.playerState,
                        accent = when (snapshot.playerState) {
                            "PLAYING" -> EmeraldOnline
                            "ERROR" -> LivePulseRed
                            else -> ElectricBlueBright
                        }
                    )
                    DiagnosticsRow(label = "Active channel", value = snapshot.activeChannelName)
                    DiagnosticsRow(label = "Active stream source", value = snapshot.activeStreamSource, monospace = true)
                    DiagnosticsRow(label = "Active mirror number", value = snapshot.formatMirrorLabel())
                    DiagnosticsRow(
                        label = "Playback error",
                        value = snapshot.playbackError,
                        accent = if (snapshot.playbackError != "None") LivePulseRed else EmeraldOnline
                    )
                }
            }

            item {
                DiagnosticsSectionCard(title = "Last Failed Request") {
                    DiagnosticsRow(
                        label = "HTTP status code",
                        value = snapshot.lastHttpStatusCode?.toString() ?: "None",
                        accent = if (snapshot.lastHttpStatusCode != null) LivePulseRed else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    DiagnosticsRow(
                        label = "Redacted request",
                        value = snapshot.lastFailedRequest,
                        monospace = true
                    )
                }
            }

            item {
                DiagnosticsSectionCard(title = "App Update Verification (Admin Only)") {
                    DiagnosticsRow(label = "Update source", value = adminUpdateDiag.sourceOrigin.label)
                    DiagnosticsRow(label = "Repository", value = adminUpdateDiag.githubRepo, monospace = true)
                    DiagnosticsRow(
                        label = "Target release",
                        value = if (adminUpdateDiag.latestReleaseVersionCode > 0) {
                            "v${adminUpdateDiag.latestReleaseVersionName} (${adminUpdateDiag.latestReleaseVersionCode})"
                        } else {
                            "None"
                        }
                    )
                    DiagnosticsRow(
                        label = "APK download URL",
                        value = adminUpdateDiag.downloadUrl.ifBlank { "None" },
                        monospace = true
                    )
                    DiagnosticsRow(
                        label = "4-Gate Security Verification",
                        value = "SHA-256: ${adminUpdateDiag.sha256Verified} • Pkg: ${adminUpdateDiag.packageNameVerified} • VerCode: ${adminUpdateDiag.versionCodeVerified} • SigningCert: ${adminUpdateDiag.signingCertVerified}",
                        accent = if (adminUpdateDiag.sha256Verified && adminUpdateDiag.signingCertVerified) EmeraldOnline else ElectricBlueBright
                    )
                    DiagnosticsRow(
                        label = "Expected SHA-256",
                        value = adminUpdateDiag.sha256Expected.ifBlank { "N/A" },
                        monospace = true
                    )
                    DiagnosticsRow(
                        label = "Verified SHA-256",
                        value = adminUpdateDiag.sha256Actual.ifBlank { "N/A" },
                        monospace = true
                    )
                    DiagnosticsRow(
                        label = "Verification status",
                        value = adminUpdateDiag.technicalStatus,
                        accent = if (adminUpdateDiag.lastTechnicalError != null) LivePulseRed else EmeraldOnline
                    )
                    if (!adminUpdateDiag.lastTechnicalError.isNullOrBlank()) {
                        DiagnosticsRow(
                            label = "Last technical error",
                            value = adminUpdateDiag.lastTechnicalError.orEmpty(),
                            accent = LivePulseRed
                        )
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = {
                            refreshLiveTelemetry()
                            coroutineScope.launch {
                                snackbarHostState.showSnackbar("Diagnostics refreshed")
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("dev_diag_refresh_button")
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Refresh")
                    }
                    OutlinedButton(
                        onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            cm?.setPrimaryClip(
                                ClipData.newPlainText("IP TV Channel Diagnostics", snapshot.toRedactedReport())
                            )
                            coroutineScope.launch {
                                snackbarHostState.showSnackbar("Redacted report copied")
                            }
                        },
                        border = BorderStroke(1.dp, ElectricBlueBright.copy(alpha = 0.6f)),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("dev_diag_copy_button")
                    ) {
                        Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp), tint = ElectricBlueBright)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Copy Report", color = CrispWhite)
                    }
                }
            }

            item {
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }
}

@Composable
private fun DiagnosticsSectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = ElectricBlueBright
            )
            content()
        }
    }
}

@Composable
private fun DiagnosticsRow(
    label: String,
    value: String,
    accent: Color = MaterialTheme.colorScheme.onSurface,
    monospace: Boolean = false
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = if (monospace) {
                MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)
            } else {
                MaterialTheme.typography.bodyMedium
            },
            fontWeight = FontWeight.Medium,
            color = accent
        )
    }
}
