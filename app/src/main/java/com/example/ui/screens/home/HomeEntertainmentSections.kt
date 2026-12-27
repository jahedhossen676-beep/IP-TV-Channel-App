package com.example.ui.screens.home

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import com.example.data.model.Channel
import com.example.data.model.EntertainmentDomainHelpers
import com.example.data.model.EntertainmentMediaItem
import com.example.data.model.MediaPlaybackProgress
import com.example.data.model.MediaWatchlistItem
import com.example.data.model.WatchHistoryEntry
import com.example.data.model.toChannel
import com.example.ui.components.CompactChannelTile
import com.example.ui.components.SectionHeader
import com.example.ui.screens.entertainment.MediaPosterCard
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricBlueBright
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.NavySurface

@Composable
fun HomeMediaRowSection(
    title: String,
    subtitle: String? = null,
    items: List<EntertainmentMediaItem>,
    onOpenDetail: (String) -> Unit,
    actionLabel: String? = "See All",
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    if (items.isEmpty()) return

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        SectionHeader(
            title = title,
            actionLabel = actionLabel,
            onAction = onAction
        )
        if (subtitle != null) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = Color.LightGray,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
        }
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(horizontal = 2.dp, vertical = 2.dp)
        ) {
            items(items, key = { "row_${title}_${it.id}" }) { item ->
                MediaPosterCard(
                    item = item,
                    onClick = { onOpenDetail(item.id) }
                )
            }
        }
    }
}

@Composable
fun UnifiedContinueWatchingSection(
    liveHistory: List<WatchHistoryEntry>,
    vodProgress: List<MediaPlaybackProgress>,
    onPlayChannel: (Channel) -> Unit,
    onResumeVod: (mediaId: String, episodeId: String, pos: Long) -> Unit,
    onOpenMediaDetail: (String) -> Unit
) {
    val hasItems = liveHistory.isNotEmpty() || vodProgress.isNotEmpty()
    if (!hasItems) return

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionHeader(title = "Continue Watching (দেখা চালিয়ে যান)")
        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            // VOD in-progress cards first
            items(vodProgress.take(8), key = { "vod_prog_${it.progressId}" }) { prog ->
                VodContinueWatchingCard(
                    progress = prog,
                    onResume = { onResumeVod(prog.mediaId, prog.episodeId, prog.positionMs) },
                    onOpenDetail = { onOpenMediaDetail(prog.mediaId) }
                )
            }

            // Live TV history cards
            items(liveHistory.take(8), key = { "live_hist_${it.channelId}" }) { entry ->
                CompactChannelTile(
                    channel = entry.toChannel(),
                    onPlay = onPlayChannel
                )
            }
        }
    }
}

@Composable
fun VodContinueWatchingCard(
    progress: MediaPlaybackProgress,
    onResume: () -> Unit,
    onOpenDetail: () -> Unit
) {
    Card(
        modifier = Modifier
            .width(170.dp)
            .clickable(onClick = onResume)
            .testTag("vod_progress_card_${progress.progressId}"),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = NavySurface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(98.dp)
                    .background(Color(0xFF1E283D)),
                contentAlignment = Alignment.Center
            ) {
                if (progress.posterUrl.isNotBlank()) {
                    AsyncImage(
                        model = progress.posterUrl,
                        contentDescription = progress.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.35f))
                )
                Surface(
                    shape = RoundedCornerShape(50),
                    color = ElectricBlue.copy(alpha = 0.85f),
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        Icons.Filled.PlayArrow,
                        contentDescription = "Resume",
                        tint = Color.White,
                        modifier = Modifier.padding(6.dp)
                    )
                }
            }

            // Progress bar
            LinearProgressIndicator(
                progress = { progress.progressFraction },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp),
                color = ElectricBlueBright,
                trackColor = Color(0xFF2B374E)
            )

            Column(modifier = Modifier.padding(8.dp)) {
                Text(
                    text = progress.title,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (progress.episodeTitle.isNotBlank()) {
                    Text(
                        text = progress.episodeTitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = ElectricBlueBright,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = "${EntertainmentDomainHelpers.formatDuration(progress.positionMs)} / ${EntertainmentDomainHelpers.formatDuration(progress.durationMs)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.LightGray
                )
            }
        }
    }
}

@Composable
fun HomeOfflineDownloadsRow(
    downloads: List<OfflineDownloadItem>,
    onOpenDownloads: () -> Unit,
    onPlayOfflineItem: (OfflineDownloadItem) -> Unit
) {
    Column(
        modifier = Modifier.testTag("home_offline_downloads_section"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        SectionHeader(
            title = "Offline Downloads (${downloads.size})",
            actionLabel = "Open Library",
            onAction = onOpenDownloads
        )
        if (downloads.isEmpty()) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenDownloads() },
                shape = RoundedCornerShape(12.dp),
                color = NavySurface,
                border = BorderStroke(1.dp, Color(0xFF2C394E))
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Filled.Download,
                        contentDescription = null,
                        tint = ElectricBlueBright,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Download Movies & Episodes",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Text(
                            text = "Enjoy your favorite cinema and series offline on the go",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.LightGray
                        )
                    }
                }
            }
        } else {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(downloads.take(6), key = { "home_dl_${it.id}" }) { item ->
                    Card(
                        modifier = Modifier
                            .width(140.dp)
                            .clickable {
                                if (item.status == DownloadStatus.COMPLETED) onPlayOfflineItem(item)
                                else onOpenDownloads()
                            },
                        shape = RoundedCornerShape(10.dp),
                        colors = CardDefaults.cardColors(containerColor = NavySurface)
                    ) {
                        Column {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(84.dp)
                                    .background(Color(0xFF1B2433)),
                                contentAlignment = Alignment.Center
                            ) {
                                if (item.posterUrl.isNotBlank()) {
                                    AsyncImage(
                                        model = item.posterUrl,
                                        contentDescription = item.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                                Icon(
                                    imageVector = if (item.status == DownloadStatus.COMPLETED) Icons.Filled.DownloadDone else Icons.Filled.Download,
                                    contentDescription = null,
                                    tint = if (item.status == DownloadStatus.COMPLETED) EmeraldOnline else ElectricBlueBright
                                )
                            }
                            Column(modifier = Modifier.padding(8.dp)) {
                                Text(
                                    text = item.title,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = item.formattedTotalSize,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = EmeraldOnline
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun HomeWatchlistRow(
    watchlist: List<MediaWatchlistItem>,
    onOpenWatchlist: () -> Unit,
    onOpenDetail: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionHeader(
            title = "My Watchlist (${watchlist.size})",
            actionLabel = "View All",
            onAction = onOpenWatchlist
        )
        if (watchlist.isEmpty()) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenWatchlist() },
                shape = RoundedCornerShape(12.dp),
                color = NavySurface,
                border = BorderStroke(1.dp, Color(0xFF2C394E))
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Filled.Bookmark,
                        contentDescription = null,
                        tint = ElectricBlueBright,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Save Movies and Shows",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Text(
                            text = "Tap the bookmark icon on any title to save it for later",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.LightGray
                        )
                    }
                }
            }
        } else {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(watchlist.take(6), key = { "home_wl_${it.id}" }) { item ->
                    Card(
                        modifier = Modifier
                            .width(120.dp)
                            .clickable { onOpenDetail(item.mediaId) },
                        shape = RoundedCornerShape(10.dp),
                        colors = CardDefaults.cardColors(containerColor = NavySurface)
                    ) {
                        Column {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(150.dp)
                                    .background(Color(0xFF1B2433)),
                                contentAlignment = Alignment.Center
                            ) {
                                if (item.posterUrl.isNotBlank()) {
                                    AsyncImage(
                                        model = item.posterUrl,
                                        contentDescription = item.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            }
                            Text(
                                text = item.title,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(6.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
