package com.example.ui.screens.entertainment

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.download.DownloadStatus
import com.example.data.download.OfflineDownloadManager
import com.example.data.model.ContentAvailabilityStatus
import com.example.data.model.EntertainmentDomainHelpers
import com.example.data.model.EntertainmentMediaItem
import com.example.data.model.MediaEpisode
import com.example.data.model.MediaPlaybackProgress
import com.example.data.model.VodPlaybackMode
import com.example.data.model.isEpisodic
import com.example.ui.components.EmptyStateView
import com.example.ui.components.SectionHeader
import com.example.ui.theme.ElectricBlueBright
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.LivePulseRed
import com.example.ui.theme.SoftPurple
import com.example.ui.viewmodel.MediaDetailUiState

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MediaDetailsScreen(
    mediaId: String,
    state: MediaDetailUiState,
    isInWatchlist: Boolean,
    progressList: List<MediaPlaybackProgress>,
    onBack: () -> Unit,
    onLoadDetail: (String) -> Unit,
    onToggleWatchlist: (EntertainmentMediaItem) -> Unit,
    onPlayMovie: (EntertainmentMediaItem, Long, VodPlaybackMode, String) -> Unit,
    onPlayEpisode: (EntertainmentMediaItem, MediaEpisode, Long, String) -> Unit,
    onOpenRelated: (String) -> Unit,
    onSelectSeason: (mediaId: String, seasonNumber: Int) -> Unit = { _, _ -> },
    onFindFreeVideos: ((EntertainmentMediaItem) -> Unit)? = null
) {
    LaunchedEffect(mediaId) {
        if (state.mediaId != mediaId || (state.item == null && !state.isLoading)) {
            onLoadDetail(mediaId)
        }
    }

    val item = state.item?.takeIf { state.mediaId == mediaId }
    var selectedSeasonId by rememberSaveable(mediaId) { mutableStateOf("") }
    LaunchedEffect(state.seasons) {
        if (selectedSeasonId.isBlank() && state.seasons.isNotEmpty()) {
            selectedSeasonId = state.seasons.first().id
        }
    }

    val seasonEpisodes = remember(state.episodes, selectedSeasonId, state.seasons) {
        if (selectedSeasonId.isNotBlank() && state.seasons.isNotEmpty()) {
            state.episodes.filter { it.seasonId == selectedSeasonId }.sortedBy { it.episodeNumber }
        } else {
            state.episodes.sortedWith(compareBy<MediaEpisode> { it.seasonNumber }.thenBy { it.episodeNumber })
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = item?.displayTitle ?: "Details",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("media_detail_back")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.cd_back))
                    }
                },
                actions = {
                    if (item != null) {
                        IconButton(
                            onClick = { onToggleWatchlist(item) },
                            modifier = Modifier.testTag("media_detail_watchlist_toggle")
                        ) {
                            Icon(
                                imageVector = if (isInWatchlist) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,
                                contentDescription = if (isInWatchlist) "Remove from Watchlist" else "Add to Watchlist",
                                tint = LivePulseRed
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        }
    ) { innerPadding ->
        when {
            state.isLoading -> {
                Box(
                    modifier = Modifier.fillMaxSize().padding(innerPadding),
                    contentAlignment = Alignment.Center
                ) { CircularProgressIndicator(color = LivePulseRed) }
            }
            item == null -> {
                Box(
                    modifier = Modifier.fillMaxSize().padding(innerPadding),
                    contentAlignment = Alignment.Center
                ) {
                    EmptyStateView(
                        title = "Content Unavailable",
                        subtitle = state.errorMessage ?: "This item could not be found.",
                        actionLabel = "Retry",
                        onAction = { onLoadDetail(mediaId) }
                    )
                }
            }
            else -> {
                val availability = EntertainmentDomainHelpers.computeAvailability(item)
                val fullSources = remember(item) { EntertainmentDomainHelpers.resolveMediaFullSources(item) }
                val hasDistinctTrailer = remember(item) { EntertainmentDomainHelpers.hasDistinctTrailer(item) }
                var selectedSourceUrl by remember(item.id, fullSources) {
                    mutableStateOf(fullSources.firstOrNull()?.url.orEmpty())
                }
                val playableEpisodes = remember(state.episodes) {
                    state.episodes
                        .filter { EntertainmentDomainHelpers.isPlayableEpisode(it) }
                        .sortedWith(compareBy<MediaEpisode> { it.seasonNumber }.thenBy { it.episodeNumber })
                }
                val isTmdbInfoOnly = item.id.startsWith("tmdb_") &&
                    fullSources.isEmpty() &&
                    playableEpisodes.isEmpty()
                val isFreeArchive = EntertainmentDomainHelpers.isResolvablePublicArchiveItem(item)
                val movieProgress = remember(progressList, item.id) {
                    progressList.firstOrNull { it.mediaId == item.id && it.episodeId.isBlank() }
                }
                val resumeEpisode = remember(playableEpisodes, progressList) {
                    val activeEpProgress = progressList
                        .filter { it.mediaId == item.id && it.episodeId.isNotBlank() && !it.completed && it.positionMs > 0L }
                        .maxByOrNull { it.updatedAt?.seconds ?: 0L }
                    playableEpisodes.firstOrNull { it.id == activeEpProgress?.episodeId }
                        ?: playableEpisodes.firstOrNull()
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                        .padding(innerPadding)
                        .testTag("media_detail_screen"),
                    contentPadding = PaddingValues(bottom = 32.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Backdrop + Large Poster Hero
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(260.dp)
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        ) {
                            val heroUrl = item.backdropUrl.ifBlank { item.posterUrl }
                            if (heroUrl.isNotBlank()) {
                                AsyncImage(
                                    model = heroUrl,
                                    contentDescription = item.displayTitle,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.verticalGradient(
                                            listOf(
                                                Color.Black.copy(alpha = 0.15f),
                                                MaterialTheme.colorScheme.background.copy(alpha = 0.72f),
                                                MaterialTheme.colorScheme.background
                                            )
                                        )
                                    )
                            )
                            Row(
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.Bottom,
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                if (item.posterUrl.isNotBlank()) {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                                        modifier = Modifier
                                            .width(102.dp)
                                            .height(150.dp)
                                    ) {
                                        AsyncImage(
                                            model = item.posterUrl,
                                            contentDescription = item.displayTitle,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = item.displayTitle.ifBlank { item.originalTitle },
                                        style = MaterialTheme.typography.headlineSmall,
                                        fontWeight = FontWeight.ExtraBold,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (item.originalTitle.isNotBlank() &&
                                        !item.originalTitle.equals(item.displayTitle, ignoreCase = true)
                                    ) {
                                        Text(
                                            text = item.originalTitle,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    val effectiveDate = state.releaseDate.ifBlank {
                                        item.releaseYear.takeIf { it > 0 }?.toString().orEmpty()
                                    }
                                    val meta = listOfNotNull(
                                        effectiveDate.takeIf { it.isNotBlank() },
                                        item.country.takeIf { it.isNotBlank() },
                                        item.language.takeIf { it.isNotBlank() },
                                        item.durationMinutes.takeIf { it > 0 }?.let { "${it} min" }
                                    ).joinToString(" • ")
                                    if (meta.isNotBlank()) {
                                        Text(
                                            text = meta,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (item.rating > 0.0) {
                                            Surface(
                                                shape = RoundedCornerShape(8.dp),
                                                color = LivePulseRed.copy(alpha = 0.2f),
                                                border = BorderStroke(1.dp, LivePulseRed.copy(alpha = 0.5f))
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Filled.Star,
                                                        contentDescription = null,
                                                        tint = LivePulseRed,
                                                        modifier = Modifier.size(14.dp)
                                                    )
                                                    Text(
                                                        text = "TMDB %.1f".format(item.rating),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.ExtraBold,
                                                        color = Color.White
                                                    )
                                                }
                                            }
                                        }
                                        if (item.isEpisodic()) {
                                            val badgeColor = if (playableEpisodes.isNotEmpty()) EmeraldOnline else ElectricBlueBright
                                            Surface(
                                                shape = RoundedCornerShape(8.dp),
                                                color = badgeColor.copy(alpha = 0.16f)
                                            ) {
                                                Text(
                                                    text = if (playableEpisodes.isNotEmpty()) {
                                                        "${playableEpisodes.size}/${state.episodes.size} EPISODES READY"
                                                    } else {
                                                        "TMDB SERIES INFO"
                                                    },
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = badgeColor,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                                )
                                            }
                                        } else if (fullSources.isNotEmpty()) {
                                            AvailabilityBadge(status = availability, isFreeArchive = isFreeArchive)
                                            if (fullSources.size > 1) {
                                                Surface(
                                                    shape = RoundedCornerShape(8.dp),
                                                    color = ElectricBlueBright.copy(alpha = 0.16f)
                                                ) {
                                                    Text(
                                                        text = "${fullSources.size} SOURCES",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.Bold,
                                                        color = ElectricBlueBright,
                                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                                    )
                                                }
                                            }
                                        } else {
                                            Surface(
                                                shape = RoundedCornerShape(8.dp),
                                                color = ElectricBlueBright.copy(alpha = 0.16f)
                                            ) {
                                                Text(
                                                    text = if (hasDistinctTrailer) "TRAILER ONLY" else "TMDB METADATA",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = ElectricBlueBright,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Primary Actions (Full Movie / Episode Play vs Watch Trailer vs Watchlist & Offline Download)
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (!item.isEpisodic()) {
                                    if (fullSources.isNotEmpty()) {
                                        Button(
                                            onClick = {
                                                onPlayMovie(
                                                    item,
                                                    movieProgress?.takeIf { !it.completed }?.positionMs ?: 0L,
                                                    VodPlaybackMode.FULL,
                                                    selectedSourceUrl
                                                )
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = LivePulseRed),
                                            modifier = Modifier
                                                .height(48.dp)
                                                .testTag("media_detail_play_button")
                                        ) {
                                            Icon(Icons.Filled.PlayArrow, contentDescription = null)
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = if (movieProgress != null && movieProgress.positionMs > 0L && !movieProgress.completed) {
                                                    "Continue (${EntertainmentDomainHelpers.formatDuration(movieProgress.positionMs)})"
                                                } else {
                                                    "Play Full Movie"
                                                },
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                } else if (resumeEpisode != null) {
                                    val epProg = progressList.firstOrNull { it.episodeId == resumeEpisode.id }
                                    val epFirstSrc = EntertainmentDomainHelpers.resolveEpisodeFullSources(resumeEpisode).firstOrNull()?.url.orEmpty()
                                    Button(
                                        onClick = {
                                            onPlayEpisode(
                                                item,
                                                resumeEpisode,
                                                epProg?.takeIf { !it.completed }?.positionMs ?: 0L,
                                                epFirstSrc
                                            )
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = LivePulseRed),
                                        modifier = Modifier
                                            .height(48.dp)
                                            .testTag("media_detail_play_button")
                                    ) {
                                        Icon(Icons.Filled.PlayArrow, contentDescription = null)
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = if (epProg != null && epProg.positionMs > 0L && !epProg.completed) {
                                                "Resume S${resumeEpisode.seasonNumber} E${resumeEpisode.episodeNumber}"
                                            } else {
                                                "Play S${resumeEpisode.seasonNumber} E${resumeEpisode.episodeNumber}"
                                            },
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }

                                if (hasDistinctTrailer) {
                                    OutlinedButton(
                                        onClick = { onPlayMovie(item, 0L, VodPlaybackMode.TRAILER, "") },
                                        modifier = Modifier
                                            .height(48.dp)
                                            .testTag("media_detail_trailer_button")
                                    ) {
                                        Icon(Icons.Filled.Movie, contentDescription = null, tint = ElectricBlueBright, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Watch Trailer")
                                    }
                                }

                                OutlinedButton(
                                    onClick = { onToggleWatchlist(item) },
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("media_detail_watchlist_btn")
                                ) {
                                    Icon(
                                        if (isInWatchlist) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                        tint = LivePulseRed
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(if (isInWatchlist) "Saved" else "Watchlist")
                                }

                                val ctx = LocalContext.current
                                val dlMgr = remember(ctx) { OfflineDownloadManager.getInstance(ctx) }
                                val allDls by dlMgr.downloads.collectAsState()
                                val dlItem = allDls.firstOrNull { it.mediaId == item.id && it.episodeId.isBlank() }
                                val dlUrl = fullSources.firstOrNull()?.url.orEmpty()
                                val canDownload = !item.isEpisodic() &&
                                    item.downloadAllowed &&
                                    !item.drmProtected &&
                                    EntertainmentDomainHelpers.isSafePlaybackUrl(dlUrl)
                                if (canDownload || dlItem != null) {
                                    OutlinedButton(
                                        enabled = canDownload,
                                        onClick = {
                                            dlMgr.enqueueDownload(
                                                mediaId = item.id,
                                                title = item.displayTitle,
                                                displaySubtitle = item.genre,
                                                posterUrl = item.posterUrl,
                                                contentType = item.contentType,
                                                downloadUrl = dlUrl,
                                                downloadAllowed = item.downloadAllowed,
                                                drmProtected = item.drmProtected
                                            )
                                        },
                                        modifier = Modifier
                                            .height(48.dp)
                                            .testTag("media_detail_download_btn")
                                    ) {
                                        Icon(
                                            imageVector = when {
                                                !canDownload -> Icons.Filled.Lock
                                                dlItem?.status == DownloadStatus.COMPLETED -> Icons.Filled.DownloadDone
                                                else -> Icons.Filled.Download
                                            },
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                            tint = if (dlItem?.status == DownloadStatus.COMPLETED) EmeraldOnline else ElectricBlueBright
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            when {
                                                dlItem?.status == DownloadStatus.COMPLETED -> "Offline"
                                                dlItem?.status == DownloadStatus.DOWNLOADING -> "${dlItem.progressPercent}%"
                                                dlItem?.status == DownloadStatus.PENDING -> "Queued"
                                                dlItem?.status == DownloadStatus.PAUSED -> "Paused"
                                                else -> "Save"
                                            }
                                        )
                                    }
                                }
                            }

                            // Source Selector Chips (when multiple authorized Primary/Backup full sources exist)
                            if (!item.isEpisodic() && fullSources.size > 1) {
                                Text(
                                    text = "Select Playback Server (${fullSources.size} Verified)",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = EmeraldOnline,
                                    fontWeight = FontWeight.SemiBold
                                )
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(fullSources.size) { index ->
                                        val src = fullSources[index]
                                        FilterChip(
                                            selected = selectedSourceUrl.equals(src.url, ignoreCase = true),
                                            onClick = { selectedSourceUrl = src.url },
                                            label = { Text(src.label) },
                                            modifier = Modifier.testTag("media_detail_source_chip_$index")
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Honest Source Status Banner (never fakes full playback when only trailer/metadata exists)
                    if (isFreeArchive && fullSources.isEmpty() && playableEpisodes.isEmpty() && state.errorMessage.isNullOrBlank()) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = EmeraldOnline.copy(alpha = 0.1f),
                                border = BorderStroke(1.dp, EmeraldOnline.copy(alpha = 0.35f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = EmeraldOnline
                                    )
                                    Text(
                                        text = "Resolving direct HTTPS MP4 stream from Public Archive...",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    } else if (!item.isEpisodic() && fullSources.isEmpty()) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = ElectricBlueBright.copy(alpha = 0.1f),
                                border = BorderStroke(1.dp, ElectricBlueBright.copy(alpha = 0.35f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp)
                                    .testTag("media_detail_no_full_source_notice")
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Info,
                                            contentDescription = null,
                                            tint = ElectricBlueBright,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Text(
                                                text = if (isTmdbInfoOnly) "TMDB Metadata & Trailer Only" else "Full Movie Playback Source Not Available",
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.Bold,
                                                color = ElectricBlueBright
                                            )
                                            Text(
                                                text = if (hasDistinctTrailer) {
                                                    "TMDB never provides full movie video files. Watch the official trailer above, attach an authorized stream in Admin Console, or browse free full videos."
                                                } else {
                                                    "TMDB metadata is loaded (no video stream returned by TMDB). Attach an authorized source in Admin Console or browse free full videos."
                                                },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    if (onFindFreeVideos != null) {
                                        OutlinedButton(
                                            onClick = { onFindFreeVideos(item) },
                                            modifier = Modifier
                                                .height(48.dp)
                                                .testTag("media_detail_find_free_videos_btn")
                                        ) {
                                            Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = EmeraldOnline, modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Browse Free Full Videos", color = EmeraldOnline)
                                        }
                                    }
                                }
                            }
                        }
                    } else if (item.isEpisodic() && playableEpisodes.isEmpty() && !state.isLoadingSeasonEpisodes) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = ElectricBlueBright.copy(alpha = 0.1f),
                                border = BorderStroke(1.dp, ElectricBlueBright.copy(alpha = 0.35f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp)
                                    .testTag("media_detail_no_full_source_notice")
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Info,
                                            contentDescription = null,
                                            tint = ElectricBlueBright,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Text(
                                                text = "Episode Playback Sources Not Available Yet",
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.Bold,
                                                color = ElectricBlueBright
                                            )
                                            Text(
                                                text = "TMDB provides seasons & episodes info only (not video streams). Episodes play in-app once Admin attaches authorized URLs, or you can watch free classic series.",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    if (onFindFreeVideos != null) {
                                        OutlinedButton(
                                            onClick = { onFindFreeVideos(item) },
                                            modifier = Modifier
                                                .height(48.dp)
                                                .testTag("media_detail_find_free_videos_btn")
                                        ) {
                                            Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = EmeraldOnline, modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Browse Free Full Series", color = EmeraldOnline)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Overview, Facts, Genres, Cast & Crew
                    item {
                        Column(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            val genres = remember(item.genre) {
                                item.genre.split(Regex("[,/|]")).map { it.trim() }.filter { it.isNotBlank() }
                            }
                            if (genres.isNotEmpty()) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    genres.forEach { g ->
                                        MetadataTagChip(label = g, accent = LivePulseRed)
                                    }
                                }
                            }

                            if (item.description.isNotBlank()) {
                                Text(
                                    text = "Overview",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = item.description,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }

                            // Structured facts card
                            Card(
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    val releaseDisplay = state.releaseDate.ifBlank {
                                        item.releaseYear.takeIf { it > 0 }?.toString().orEmpty()
                                    }
                                    if (releaseDisplay.isNotBlank()) {
                                        DetailFactRow("Release Date", releaseDisplay)
                                    }
                                    if (item.country.isNotBlank()) {
                                        DetailFactRow("Country", item.country)
                                    }
                                    if (item.language.isNotBlank()) {
                                        DetailFactRow("Language", item.language)
                                    }
                                    if (item.durationMinutes > 0) {
                                        DetailFactRow("Runtime", "${item.durationMinutes} min")
                                    }
                                    if (item.rating > 0.0) {
                                        DetailFactRow("TMDB Rating", "%.1f / 10".format(item.rating))
                                    }
                                }
                            }

                            if (item.cast.isNotEmpty()) {
                                Text(
                                    text = "Cast",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    item.cast.forEach { actor ->
                                        MetadataTagChip(label = actor, accent = ElectricBlueBright)
                                    }
                                }
                            }

                            val crewList = remember(item.director, state.crewMembers) {
                                (listOfNotNull(item.director.takeIf { it.isNotBlank() }?.let { "$it • Director" }) + state.crewMembers)
                                    .distinct()
                            }
                            if (crewList.isNotEmpty()) {
                                Text(
                                    text = "Crew",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    crewList.forEach { member ->
                                        MetadataTagChip(label = member, accent = SoftPurple)
                                    }
                                }
                            }

                            if (item.availableAudioTracks.isNotEmpty()) {
                                Text(
                                    text = "Audio Languages",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    item.availableAudioTracks.forEach { audio ->
                                        MetadataTagChip(label = audio, accent = ElectricBlueBright)
                                    }
                                }
                            }
                            if (item.availableSubtitles.isNotEmpty()) {
                                Text(
                                    text = "Subtitles",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    item.availableSubtitles.forEach { sub ->
                                        MetadataTagChip(label = sub, accent = EmeraldOnline)
                                    }
                                }
                            }
                        }
                    }

                    // Seasons & Episodes (for TV Series, Web Series, and episodic Cartoons)
                    if (item.isEpisodic() || state.seasons.isNotEmpty()) {
                        item {
                            Column(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                SectionHeader(
                                    title = "Seasons & Episodes (${seasonEpisodes.size})"
                                )
                                if (state.seasons.isNotEmpty()) {
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        items(state.seasons, key = { it.id }) { season ->
                                            FilterChip(
                                                selected = selectedSeasonId == season.id,
                                                onClick = {
                                                    selectedSeasonId = season.id
                                                    onSelectSeason(item.id, season.seasonNumber)
                                                },
                                                label = {
                                                    val epSuffix = if (season.episodeCount > 0) " (${season.episodeCount})" else ""
                                                    Text((season.title.ifBlank { "Season ${season.seasonNumber}" }) + epSuffix)
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (state.isLoadingSeasonEpisodes) {
                            item {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 16.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator(color = LivePulseRed, modifier = Modifier.size(28.dp))
                                }
                            }
                        } else if (seasonEpisodes.isEmpty()) {
                            item {
                                Text(
                                    text = "No episode guide details available for this season yet.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 16.dp)
                                )
                            }
                        } else {
                            items(seasonEpisodes, key = { it.id }) { ep ->
                                val epAvail = EntertainmentDomainHelpers.computeEpisodeAvailability(ep)
                                val epSources = remember(ep) { EntertainmentDomainHelpers.resolveEpisodeFullSources(ep) }
                                val epPlayable = EntertainmentDomainHelpers.isPlayableEpisode(ep)
                                val epProg = progressList.firstOrNull { it.episodeId == ep.id }
                                val epCtx = LocalContext.current
                                val epDlMgr = remember(epCtx) { OfflineDownloadManager.getInstance(epCtx) }
                                val epDownloads by epDlMgr.downloads.collectAsState()
                                val epDl = epDownloads.firstOrNull { it.mediaId == item.id && it.episodeId == ep.id }
                                val epPrimaryUrl = epSources.firstOrNull()?.url.orEmpty()
                                val canEpDownload = item.downloadAllowed && !item.drmProtected && epPlayable && epPrimaryUrl.isNotBlank()
                                Card(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp)
                                        .clickable(enabled = epPlayable) {
                                            onPlayEpisode(item, ep, epProg?.positionMs ?: 0L, epPrimaryUrl)
                                        }
                                        .testTag("episode_card_${ep.id}"),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        if (ep.thumbnailUrl.isNotBlank()) {
                                            Box(
                                                modifier = Modifier
                                                    .width(84.dp)
                                                    .height(54.dp)
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                            ) {
                                                AsyncImage(
                                                    model = ep.thumbnailUrl,
                                                    contentDescription = ep.episodeTitle.ifBlank { "Episode ${ep.episodeNumber}" },
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                                Surface(
                                                    shape = RoundedCornerShape(bottomEnd = 6.dp),
                                                    color = Color.Black.copy(alpha = 0.78f),
                                                    modifier = Modifier.align(Alignment.TopStart)
                                                ) {
                                                    Text(
                                                        text = "E${ep.episodeNumber}",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.Bold,
                                                        color = if (epPlayable) LivePulseRed else Color.LightGray,
                                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                                    )
                                                }
                                            }
                                        } else {
                                            Surface(
                                                shape = RoundedCornerShape(8.dp),
                                                color = if (epPlayable) LivePulseRed.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceContainerHigh,
                                                modifier = Modifier.size(46.dp)
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Text(
                                                        text = "E${ep.episodeNumber}",
                                                        fontWeight = FontWeight.Bold,
                                                        color = if (epPlayable) LivePulseRed else MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            }
                                        }
                                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                            Text(
                                                text = ep.episodeTitle.ifBlank { "Episode ${ep.episodeNumber}" },
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            val meta = listOfNotNull(
                                                "S${ep.seasonNumber} E${ep.episodeNumber}",
                                                ep.durationMinutes.takeIf { it > 0 }?.let { "${it}m" },
                                                epProg?.takeIf { it.positionMs > 0L && !it.completed }?.let { "Resume ${EntertainmentDomainHelpers.formatDuration(it.positionMs)}" }
                                            ).joinToString(" • ")
                                            Text(meta, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            if (ep.description.isNotBlank()) {
                                                Text(
                                                    ep.description,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                AvailabilityBadge(status = epAvail)
                                                if (epSources.size > 1) {
                                                    Text(
                                                        text = "${epSources.size} sources",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = ElectricBlueBright,
                                                        fontWeight = FontWeight.SemiBold
                                                    )
                                                } else if (!epPlayable) {
                                                    Text(
                                                        text = "Episode Source Not Available",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            }
                                        }
                                        if (epPlayable) {
                                            IconButton(
                                                enabled = canEpDownload,
                                                onClick = {
                                                    epDlMgr.enqueueDownload(
                                                        mediaId = item.id,
                                                        episodeId = ep.id,
                                                        title = "${item.displayTitle} • S${ep.seasonNumber}E${ep.episodeNumber}",
                                                        displaySubtitle = ep.episodeTitle.ifBlank { "Episode ${ep.episodeNumber}" },
                                                        posterUrl = item.posterUrl,
                                                        contentType = item.contentType,
                                                        downloadUrl = epPrimaryUrl,
                                                        downloadAllowed = item.downloadAllowed,
                                                        drmProtected = item.drmProtected
                                                    )
                                                },
                                                modifier = Modifier.testTag("episode_download_${ep.id}")
                                            ) {
                                                Icon(
                                                    imageVector = when {
                                                        !canEpDownload -> Icons.Filled.Lock
                                                        epDl?.status == DownloadStatus.COMPLETED -> Icons.Filled.DownloadDone
                                                        else -> Icons.Filled.Download
                                                    },
                                                    contentDescription = "Download Episode S${ep.seasonNumber} E${ep.episodeNumber}",
                                                    tint = if (epDl?.status == DownloadStatus.COMPLETED) EmeraldOnline else ElectricBlueBright
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Similar Movies / Similar Series
                    if (state.relatedItems.isNotEmpty()) {
                        item {
                            Column(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                SectionHeader(
                                    title = if (item.isEpisodic()) "Similar Series" else "Similar Movies"
                                )
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    items(state.relatedItems, key = { "rel_${it.id}" }) { rel ->
                                        MediaPosterCard(item = rel, onClick = { onOpenRelated(rel.id) })
                                    }
                                }
                            }
                        }
                    }

                    // TMDB Recommendations
                    if (state.recommendedItems.isNotEmpty()) {
                        item {
                            Column(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                SectionHeader(title = "Recommendations")
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    items(state.recommendedItems, key = { "rec_${it.id}" }) { rec ->
                                        MediaPosterCard(item = rec, onClick = { onOpenRelated(rec.id) })
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailFactRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun MetadataTagChip(label: String, accent: Color) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = accent.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f))
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = accent,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}
