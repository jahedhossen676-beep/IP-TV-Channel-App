package com.example.ui.screens.download

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.download.DownloadStatus
import com.example.data.download.OfflineDownloadItem
import com.example.data.download.OfflineDownloadManager
import com.example.data.download.StorageInfo
import com.example.ui.theme.DeepNavy
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricBlueBright
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.NavySurface
import com.example.ui.theme.SoftPurple

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OfflineLibraryScreen(
    downloadManager: OfflineDownloadManager,
    onBack: () -> Unit,
    onPlayOfflineItem: (OfflineDownloadItem) -> Unit
) {
    val downloads by downloadManager.downloads.collectAsState()
    val storageInfo by downloadManager.storageInfo.collectAsState()
    val settings by downloadManager.settings.collectAsState()

    var selectedFilter by remember { mutableStateOf("ALL") }

    val filteredDownloads = remember(downloads, selectedFilter) {
        when (selectedFilter) {
            "COMPLETED" -> downloads.filter { it.status == DownloadStatus.COMPLETED }
            "DOWNLOADING" -> downloads.filter { it.status == DownloadStatus.DOWNLOADING || it.status == DownloadStatus.PENDING || it.status == DownloadStatus.PAUSED }
            "MOVIE" -> downloads.filter { it.contentType.equals("movie", ignoreCase = true) }
            "SERIES" -> downloads.filter { it.contentType.equals("series", ignoreCase = true) }
            "CARTOON" -> downloads.filter { it.contentType.equals("cartoon", ignoreCase = true) }
            "ANIME" -> downloads.filter { it.contentType.equals("anime", ignoreCase = true) }
            else -> downloads
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Offline Downloads",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Text(
                            text = "Watch anytime without internet",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.LightGray
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("download_back_btn")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = Color.White
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = DeepNavy
                )
            )
        },
        containerColor = DeepNavy
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Storage Information Card
            item {
                StorageStatusCard(
                    storageInfo = storageInfo,
                    wifiOnly = settings.wifiOnly,
                    onToggleWifiOnly = { downloadManager.setWifiOnly(it) }
                )
            }

            // Filter Chips
            item {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(vertical = 4.dp)
                ) {
                    val filters = listOf(
                        "ALL" to "All (${downloads.size})",
                        "COMPLETED" to "Completed (${downloads.count { it.status == DownloadStatus.COMPLETED }})",
                        "DOWNLOADING" to "Active (${downloads.count { it.status.isActive || it.status == DownloadStatus.PAUSED }})",
                        "MOVIE" to "Movies",
                        "SERIES" to "Series",
                        "CARTOON" to "Cartoons",
                        "ANIME" to "Anime"
                    )
                    items(filters) { (key, label) ->
                        FilterChip(
                            selected = selectedFilter == key,
                            onClick = { selectedFilter = key },
                            label = { Text(label) },
                            modifier = Modifier.testTag("filter_chip_$key")
                        )
                    }
                }
            }

            // Downloads List or Empty State
            if (filteredDownloads.isEmpty()) {
                item {
                    EmptyDownloadsView()
                }
            } else {
                items(filteredDownloads, key = { it.id }) { item ->
                    DownloadItemCard(
                        item = item,
                        onPlay = { onPlayOfflineItem(item) },
                        onPause = { downloadManager.pauseDownload(item.id) },
                        onResume = { downloadManager.resumeDownload(item.id) },
                        onDelete = { downloadManager.deleteDownload(item.id) }
                    )
                }
            }
        }
    }
}

@Composable
private fun StorageStatusCard(
    storageInfo: StorageInfo,
    wifiOnly: Boolean,
    onToggleWifiOnly: (Boolean) -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = NavySurface),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth().testTag("storage_status_card")
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Filled.Storage,
                        contentDescription = null,
                        tint = ElectricBlueBright,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Device Storage",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
                Text(
                    text = "${storageInfo.freeSpaceFormatted} free",
                    style = MaterialTheme.typography.labelMedium,
                    color = EmeraldOnline,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            LinearProgressIndicator(
                progress = { storageInfo.usedFraction },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp)),
                color = ElectricBlue,
                trackColor = Color(0xFF232D3F)
            )

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "App Downloads: ${storageInfo.appUsedFormatted}",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.LightGray
                )
                Text(
                    text = "Total Space: ${storageInfo.totalSpaceFormatted}",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.Gray
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF1E2638), RoundedCornerShape(8.dp))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Filled.Wifi,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Download over Wi-Fi only",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White
                    )
                }
                Switch(
                    checked = wifiOnly,
                    onCheckedChange = onToggleWifiOnly,
                    modifier = Modifier.testTag("wifi_only_switch")
                )
            }
        }
    }
}

@Composable
private fun DownloadItemCard(
    item: OfflineDownloadItem,
    onPlay: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = NavySurface),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("download_card_${item.id}")
            .clickable(enabled = item.status == DownloadStatus.COMPLETED) { onPlay() }
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Poster thumbnail
                Box(
                    modifier = Modifier
                        .size(width = 72.dp, height = 96.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFF1F293D)),
                    contentAlignment = Alignment.Center
                ) {
                    if (item.posterUrl.isNotBlank()) {
                        AsyncImage(
                            model = item.posterUrl,
                            contentDescription = item.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Icon(
                            Icons.Filled.Download,
                            contentDescription = null,
                            tint = Color.Gray,
                            modifier = Modifier.size(32.dp)
                        )
                    }

                    if (item.status == DownloadStatus.COMPLETED) {
                        Surface(
                            shape = RoundedCornerShape(topStart = 8.dp, bottomEnd = 8.dp),
                            color = EmeraldOnline.copy(alpha = 0.9f),
                            modifier = Modifier.align(Alignment.TopStart)
                        ) {
                            Icon(
                                Icons.Filled.CheckCircle,
                                contentDescription = "Completed",
                                tint = Color.White,
                                modifier = Modifier.size(16.dp).padding(2.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                // Info & status
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    if (item.displaySubtitle.isNotBlank()) {
                        Text(
                            text = item.displaySubtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.LightGray,
                            maxLines = 1
                        )
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = ElectricBlue.copy(alpha = 0.2f),
                            contentColor = ElectricBlueBright
                        ) {
                            Text(
                                text = item.qualityLabel,
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }

                        Spacer(modifier = Modifier.width(8.dp))

                        Text(
                            text = when (item.status) {
                                DownloadStatus.COMPLETED -> item.formattedTotalSize
                                DownloadStatus.DOWNLOADING -> "${item.progressPercent}% • ${item.formattedSpeed}"
                                DownloadStatus.PAUSED -> "Paused • ${item.progressPercent}%"
                                DownloadStatus.FAILED -> "Failed"
                                DownloadStatus.PENDING -> "Queued..."
                                DownloadStatus.CANCELLED -> "Cancelled"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = when (item.status) {
                                DownloadStatus.COMPLETED -> EmeraldOnline
                                DownloadStatus.DOWNLOADING -> ElectricBlueBright
                                DownloadStatus.FAILED -> Color.Red
                                else -> Color.LightGray
                            }
                        )
                    }

                    if (item.status == DownloadStatus.DOWNLOADING || item.status == DownloadStatus.PAUSED) {
                        Spacer(modifier = Modifier.height(6.dp))
                        LinearProgressIndicator(
                            progress = { item.progressFraction },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(RoundedCornerShape(2.dp)),
                            color = if (item.status == DownloadStatus.PAUSED) Color.Gray else ElectricBlue,
                            trackColor = Color(0xFF232D3F)
                        )
                    }
                }

                // Action buttons
                Row(verticalAlignment = Alignment.CenterVertically) {
                    when (item.status) {
                        DownloadStatus.COMPLETED -> {
                            IconButton(
                                onClick = onPlay,
                                modifier = Modifier.testTag("play_offline_${item.id}")
                            ) {
                                Icon(
                                    Icons.Filled.PlayArrow,
                                    contentDescription = "Play",
                                    tint = EmeraldOnline
                                )
                            }
                        }
                        DownloadStatus.DOWNLOADING -> {
                            IconButton(
                                onClick = onPause,
                                modifier = Modifier.testTag("pause_download_${item.id}")
                            ) {
                                Icon(
                                    Icons.Filled.Pause,
                                    contentDescription = "Pause",
                                    tint = Color.White
                                )
                            }
                        }
                        DownloadStatus.PAUSED, DownloadStatus.FAILED -> {
                            IconButton(
                                onClick = onResume,
                                modifier = Modifier.testTag("resume_download_${item.id}")
                            ) {
                                Icon(
                                    Icons.Filled.Refresh,
                                    contentDescription = "Resume",
                                    tint = ElectricBlueBright
                                )
                            }
                        }
                        DownloadStatus.PENDING -> {
                            CircularProgressIndicator(
                                modifier = Modifier.size(24.dp).padding(4.dp),
                                color = ElectricBlueBright,
                                strokeWidth = 2.dp
                            )
                        }
                        DownloadStatus.CANCELLED -> {}
                    }

                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.testTag("delete_download_${item.id}")
                    ) {
                        Icon(
                            Icons.Filled.Delete,
                            contentDescription = "Delete",
                            tint = Color.LightGray
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyDownloadsView() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            Icons.Filled.DownloadDone,
            contentDescription = null,
            tint = Color(0xFF455A75),
            modifier = Modifier.size(64.dp)
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = "No Downloads Found",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = Color.White
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "Download movies, cartoons, anime and TV series episodes to watch anywhere without internet connection.",
            style = MaterialTheme.typography.bodySmall,
            color = Color.LightGray,
            modifier = Modifier.padding(horizontal = 32.dp),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
    }
}
