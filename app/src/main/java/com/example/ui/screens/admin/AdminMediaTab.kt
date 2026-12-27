package com.example.ui.screens.admin

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.AnimeSubCategories
import com.example.data.model.CartoonSubCategories
import com.example.data.model.ContentAvailabilityStatus
import com.example.data.model.EntertainmentContentType
import com.example.data.model.EntertainmentDomainHelpers
import com.example.data.model.EntertainmentMediaItem
import com.example.data.model.MediaDeleteDependencyReport
import com.example.data.model.MediaEpisode
import com.example.data.model.MediaReviewStatus
import com.example.data.model.MediaSeason
import com.example.data.model.MovieSubCategories
import com.example.data.model.PlaybackSourceVerificationResult
import com.example.data.model.SeriesSubCategories
import com.example.data.model.isEpisodic
import com.example.ui.screens.entertainment.AvailabilityBadge
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.ElectricBlueBright
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.LivePulseRed
import com.example.ui.viewmodel.EntertainmentViewModel

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdminMediaTab(
    entertainmentViewModel: EntertainmentViewModel
) {
    val items by entertainmentViewModel.adminItems.collectAsStateWithLifecycle()
    val quality by entertainmentViewModel.adminQuality.collectAsStateWithLifecycle()
    val duplicates by entertainmentViewModel.adminDuplicates.collectAsStateWithLifecycle()
    val isBusy by entertainmentViewModel.adminBusy.collectAsStateWithLifecycle()
    val verifyingUrl by entertainmentViewModel.verifyingUrl.collectAsStateWithLifecycle()
    val urlVerificationResult by entertainmentViewModel.urlVerificationResult.collectAsStateWithLifecycle()
    val adminSeriesEpisodes by entertainmentViewModel.adminSeriesEpisodes.collectAsStateWithLifecycle()

    val moviesState by entertainmentViewModel.moviesState.collectAsStateWithLifecycle()
    val seriesState by entertainmentViewModel.seriesState.collectAsStateWithLifecycle()
    val webSeriesState by entertainmentViewModel.webSeriesState.collectAsStateWithLifecycle()
    val cartoonsState by entertainmentViewModel.cartoonsState.collectAsStateWithLifecycle()
    val animeState by entertainmentViewModel.animeState.collectAsStateWithLifecycle()
    val homeFeeds by entertainmentViewModel.homeFeedsState.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        entertainmentViewModel.loadAdminCatalog()
        entertainmentViewModel.ensureHomeFeedsLoaded()
    }

    var typeFilter by remember { mutableStateOf("ALL") }
    var editingItem by remember { mutableStateOf<EntertainmentMediaItem?>(null) }
    var showEditDialog by remember { mutableStateOf(false) }
    var showTmdbPickerDialog by remember { mutableStateOf(false) }
    var addSeasonFor by remember { mutableStateOf<EntertainmentMediaItem?>(null) }
    var manageEpisodesFor by remember { mutableStateOf<EntertainmentMediaItem?>(null) }
    var editingEpisodeTarget by remember { mutableStateOf<Pair<EntertainmentMediaItem, MediaEpisode?>?>(null) }
    var deleteCandidate by remember { mutableStateOf<MediaDeleteDependencyReport?>(null) }

    val tmdbPool = remember(moviesState.items, seriesState.items, webSeriesState.items, cartoonsState.items, animeState.items, homeFeeds) {
        (moviesState.items + seriesState.items + webSeriesState.items + cartoonsState.items + animeState.items +
            homeFeeds.trendingMovies + homeFeeds.popularMovies + homeFeeds.topRatedMovies +
            homeFeeds.popularTvSeries + homeFeeds.trendingTvSeries + homeFeeds.popularWebSeries +
            homeFeeds.trendingCartoons + homeFeeds.cartoonMovies + homeFeeds.cartoonSeries +
            homeFeeds.animeMovies + homeFeeds.animeSeries)
            .filter { it.id.startsWith("tmdb_") }
            .distinctBy { it.id }
    }

    val countByType = remember(items) {
        mapOf(
            "ALL" to items.size,
            EntertainmentContentType.MOVIE.value to items.count { it.contentType.equals(EntertainmentContentType.MOVIE.value, true) },
            EntertainmentContentType.SERIES.value to items.count { it.contentType.equals(EntertainmentContentType.SERIES.value, true) },
            EntertainmentContentType.WEB_SERIES.value to items.count { it.contentType.equals(EntertainmentContentType.WEB_SERIES.value, true) },
            EntertainmentContentType.CARTOON.value to items.count { it.contentType.equals(EntertainmentContentType.CARTOON.value, true) },
            EntertainmentContentType.ANIME.value to items.count { it.contentType.equals(EntertainmentContentType.ANIME.value, true) }
        )
    }
    val fullPlayableCount = remember(items) {
        items.count { EntertainmentDomainHelpers.resolveMediaFullSources(it).isNotEmpty() }
    }
    val multiSourceCount = remember(items) {
        items.count { EntertainmentDomainHelpers.resolveMediaFullSources(it).size > 1 }
    }
    val metadataOnlyCount = (items.size - fullPlayableCount).coerceAtLeast(0)

    val filtered = remember(items, typeFilter) {
        if (typeFilter == "ALL") items
        else items.filter { it.contentType.equals(typeFilter, ignoreCase = true) }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("admin_media_tab"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header + actions
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Movies, Series, Cartoons & Anime",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${quality.totalItems} saved • $fullPlayableCount playback ready • $multiSourceCount multi-source",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = { entertainmentViewModel.loadAdminCatalog() }) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Refresh media")
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            entertainmentViewModel.clearUrlVerification()
                            editingItem = EntertainmentMediaItem(
                                contentType = EntertainmentContentType.MOVIE.value,
                                mediaForm = "standalone"
                            )
                            showEditDialog = true
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("admin_add_media_button")
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Add Media")
                    }
                    OutlinedButton(
                        onClick = {
                            entertainmentViewModel.clearUrlVerification()
                            showTmdbPickerDialog = true
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("admin_bind_tmdb_btn")
                    ) {
                        Icon(Icons.Filled.Link, contentDescription = null, modifier = Modifier.size(18.dp), tint = ElectricBlueBright)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Bind TMDB Title")
                    }
                }
            }
        }

        if (isBusy) {
            item { LinearProgressIndicator(modifier = Modifier.fillMaxWidth()) }
        }

        // Real DB-driven Content Quality Indicator card
        item {
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.4f))
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Filled.Warning, contentDescription = null, tint = AmberWarning, modifier = Modifier.size(18.dp))
                        Text("Full Video & Metadata Audit (Live DB)", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
                    }
                    Text(
                        text = "Missing Poster: ${quality.missingPoster} • Missing Desc: ${quality.missingDescription} • Missing Year: ${quality.missingReleaseYear}",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        text = "Missing Source: ${quality.missingSource} • Needs Review: ${quality.needsReview} • Duplicates: ${quality.duplicateGroups}",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (quality.missingSource > 0 || quality.duplicateGroups > 0) AmberWarning else EmeraldOnline
                    )
                    Text(
                        text = "Full Playback Ready: $fullPlayableCount • Multi-Source Backups: $multiSourceCount • Metadata/Episodic Only: $metadataOnlyCount",
                        style = MaterialTheme.typography.bodySmall,
                        color = ElectricBlueBright
                    )
                    Text(
                        text = "Use 'Bind TMDB Title' to attach authorized HLS (.m3u8), DASH (.mpd), or MP4 playback URLs + backup servers to any TMDB Movie, Series, Cartoon, or Anime without replacing TMDB posters/metadata.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Duplicate groups warning
        if (duplicates.isNotEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = LivePulseRed.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, LivePulseRed.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            "Duplicate Groups Detected (${duplicates.size})",
                            fontWeight = FontWeight.Bold,
                            color = LivePulseRed,
                            style = MaterialTheme.typography.labelLarge
                        )
                        duplicates.entries.take(5).forEach { (key, list) ->
                            Text("• $key (${list.size} records)", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }

        // Filter chips
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    "ALL" to "All (${countByType["ALL"] ?: 0})",
                    EntertainmentContentType.MOVIE.value to "Movies (${countByType[EntertainmentContentType.MOVIE.value] ?: 0})",
                    EntertainmentContentType.SERIES.value to "TV Series (${countByType[EntertainmentContentType.SERIES.value] ?: 0})",
                    EntertainmentContentType.WEB_SERIES.value to "Web Series (${countByType[EntertainmentContentType.WEB_SERIES.value] ?: 0})",
                    EntertainmentContentType.CARTOON.value to "Cartoons (${countByType[EntertainmentContentType.CARTOON.value] ?: 0})",
                    EntertainmentContentType.ANIME.value to "Anime (${countByType[EntertainmentContentType.ANIME.value] ?: 0})"
                ).forEach { (key, label) ->
                    item(key = key) {
                        FilterChip(
                            selected = typeFilter == key,
                            onClick = { typeFilter = key },
                            label = { Text(label) },
                            modifier = Modifier.testTag("admin_media_filter_$key")
                        )
                    }
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("No media items in this collection yet", fontWeight = FontWeight.Bold)
                        Text(
                            "Tap Add Media or Bind TMDB Title to attach authorized Movie, TV Series, Web Series, Cartoon, or Anime full video URLs.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(filtered, key = { it.id }) { item ->
                val issues = remember(item) { EntertainmentDomainHelpers.computeQualityIssues(item) }
                val availability = remember(item) { EntertainmentDomainHelpers.computeAvailability(item) }
                val sources = remember(item) { EntertainmentDomainHelpers.resolveMediaFullSources(item) }
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.displayTitle.ifBlank { item.originalTitle },
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${item.contentType.uppercase()} • ${if (item.releaseYear > 0) item.releaseYear else "No Year"} • ${item.reviewStatus.uppercase()}" +
                                        (if (item.tmdbId > 0L) " • TMDB#${item.tmdbId}" else "") +
                                        (if (item.archived) " (ARCHIVED)" else ""),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ElectricBlueBright
                                )
                                if (!item.isEpisodic() && sources.isNotEmpty()) {
                                    Text(
                                        text = "${sources.size} playback source(s) • ${sources.joinToString(" / ") { it.format }}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = EmeraldOnline
                                    )
                                }
                            }
                            AvailabilityBadge(status = availability)
                        }
                        if (issues.isNotEmpty()) {
                            Text(
                                text = "Quality: ${issues.joinToString(", ") { it.label }}",
                                style = MaterialTheme.typography.labelSmall,
                                color = AmberWarning
                            )
                        }
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            itemVerticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(onClick = {
                                entertainmentViewModel.clearUrlVerification()
                                editingItem = item
                                showEditDialog = true
                            }) {
                                Icon(Icons.Filled.Edit, contentDescription = "Edit")
                            }
                            IconButton(onClick = {
                                entertainmentViewModel.updateAdminReviewStatus(
                                    item.id,
                                    MediaReviewStatus.APPROVED,
                                    archived = false
                                )
                            }) {
                                Icon(Icons.Filled.CheckCircle, contentDescription = "Approve", tint = EmeraldOnline)
                            }
                            IconButton(onClick = {
                                entertainmentViewModel.updateAdminReviewStatus(
                                    item.id,
                                    MediaReviewStatus.ARCHIVED,
                                    archived = true
                                )
                            }) {
                                Icon(Icons.Filled.Archive, contentDescription = "Archive", tint = AmberWarning)
                            }
                            IconButton(onClick = {
                                entertainmentViewModel.checkDeleteDependencies(item.id) { report ->
                                    if (report != null) deleteCandidate = report
                                }
                            }) {
                                Icon(Icons.Filled.Delete, contentDescription = "Delete", tint = LivePulseRed)
                            }
                            if (item.isEpisodic()) {
                                OutlinedButton(onClick = {
                                    entertainmentViewModel.loadAdminSeriesEpisodes(item.id)
                                    manageEpisodesFor = item
                                }) { Text("Episodes") }
                                OutlinedButton(onClick = { addSeasonFor = item }) { Text("+Season") }
                                OutlinedButton(onClick = {
                                    entertainmentViewModel.clearUrlVerification()
                                    editingEpisodeTarget = item to null
                                }) { Text("+Ep") }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showEditDialog && editingItem != null) {
        AdminMediaEditDialog(
            initial = editingItem!!,
            verifyingUrl = verifyingUrl,
            verificationResult = urlVerificationResult,
            onVerifyUrl = { url -> entertainmentViewModel.verifyAdminPlaybackUrl(url) },
            onRemoveInvalidSource = { target ->
                if (target.id.isNotBlank()) {
                    entertainmentViewModel.removeInvalidMediaSource(target) { ok ->
                        if (ok) {
                            showEditDialog = false
                            editingItem = null
                        }
                    }
                }
            },
            onDismiss = {
                entertainmentViewModel.clearUrlVerification()
                showEditDialog = false
                editingItem = null
            },
            onSave = { updated ->
                val saveBlock: (Boolean) -> Unit = { ok ->
                    if (ok) {
                        entertainmentViewModel.clearUrlVerification()
                        showEditDialog = false
                        editingItem = null
                    }
                }
                if (updated.id.startsWith("tmdb_")) {
                    entertainmentViewModel.bindPlaybackSourceToMedia(
                        item = updated,
                        primaryUrl = updated.authorizedPlaybackSource,
                        backupUrls = updated.backupPlaybackSources,
                        downloadAllowed = updated.downloadAllowed,
                        onDone = saveBlock
                    )
                } else {
                    entertainmentViewModel.saveAdminMedia(updated, onDone = saveBlock)
                }
            }
        )
    }

    if (showTmdbPickerDialog) {
        AdminTmdbPickerDialog(
            tmdbItems = tmdbPool,
            onDismiss = { showTmdbPickerDialog = false },
            onSelectItem = { chosen ->
                showTmdbPickerDialog = false
                entertainmentViewModel.clearUrlVerification()
                if (chosen.isEpisodic()) {
                    entertainmentViewModel.loadAdminSeriesEpisodes(chosen.id)
                    manageEpisodesFor = chosen
                } else {
                    editingItem = chosen
                    showEditDialog = true
                }
            }
        )
    }

    manageEpisodesFor?.let { series ->
        AdminEpisodesManagerDialog(
            series = series,
            episodes = adminSeriesEpisodes,
            onDismiss = { manageEpisodesFor = null },
            onAddEpisode = {
                entertainmentViewModel.clearUrlVerification()
                editingEpisodeTarget = series to null
            },
            onEditEpisode = { ep ->
                entertainmentViewModel.clearUrlVerification()
                editingEpisodeTarget = series to ep
            },
            onRemoveEpisodeSource = { ep ->
                entertainmentViewModel.removeInvalidEpisodeSource(series.id, ep.id)
            }
        )
    }

    addSeasonFor?.let { series ->
        AdminSeasonDialog(
            series = series,
            onDismiss = { addSeasonFor = null },
            onSave = { season ->
                entertainmentViewModel.saveAdminSeason(season) { ok ->
                    if (ok) addSeasonFor = null
                }
            }
        )
    }

    editingEpisodeTarget?.let { (series, existingEp) ->
        AdminEpisodeDialog(
            series = series,
            initialEpisode = existingEp,
            verifyingUrl = verifyingUrl,
            verificationResult = urlVerificationResult,
            onVerifyUrl = { url -> entertainmentViewModel.verifyAdminPlaybackUrl(url) },
            onRemoveInvalidSource = if (existingEp != null) {
                {
                    entertainmentViewModel.removeInvalidEpisodeSource(series.id, existingEp.id) { ok ->
                        if (ok) editingEpisodeTarget = null
                    }
                }
            } else null,
            onDismiss = {
                entertainmentViewModel.clearUrlVerification()
                editingEpisodeTarget = null
            },
            onSave = { ep ->
                entertainmentViewModel.saveAdminEpisodeWithParent(ep, parentSeries = series) { ok ->
                    if (ok) {
                        entertainmentViewModel.clearUrlVerification()
                        editingEpisodeTarget = null
                    }
                }
            }
        )
    }

    deleteCandidate?.let { report ->
        AlertDialog(
            onDismissRequest = { deleteCandidate = null },
            title = { Text("Confirm Delete: ${report.title}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Dependency check before deletion:")
                    Text("• Seasons linked: ${report.seasonsCount}")
                    Text("• Episodes linked: ${report.episodesCount}")
                    Text("• In your Watchlist: ${if (report.inCurrentWatchlist) "Yes" else "No"}")
                    Text("• Has Playback Progress: ${if (report.hasPlaybackProgress) "Yes" else "No"}")
                    if (report.hasDependencies) {
                        Text(
                            "Warning: Deleting will remove linked seasons and episodes permanently.",
                            color = LivePulseRed,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    entertainmentViewModel.deleteAdminMedia(report.mediaId)
                    deleteCandidate = null
                }) { Text("Delete Permanently", color = LivePulseRed) }
            },
            dismissButton = {
                TextButton(onClick = {
                    entertainmentViewModel.updateAdminReviewStatus(report.mediaId, MediaReviewStatus.ARCHIVED, archived = true)
                    deleteCandidate = null
                }) { Text("Archive Instead") }
            }
        )
    }
}

@Composable
private fun AdminTmdbPickerDialog(
    tmdbItems: List<EntertainmentMediaItem>,
    onDismiss: () -> Unit,
    onSelectItem: (EntertainmentMediaItem) -> Unit
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(tmdbItems, query) {
        val q = query.trim().lowercase()
        val base = if (q.isBlank()) tmdbItems else tmdbItems.filter {
            it.displayTitle.lowercase().contains(q) ||
                it.contentType.lowercase().contains(q) ||
                it.tmdbId.toString().contains(q)
        }
        base.take(30)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Attach Stream to TMDB Title") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text("Search loaded TMDB movies / series") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (filtered.isEmpty()) {
                    Text(
                        text = "No matching TMDB items loaded yet. Open Movies, TV Series, Web Series, Cartoons, or Anime tabs briefly to populate TMDB listings, or check your TMDB key.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(filtered, key = { it.id }) { item ->
                            val hasSrc = EntertainmentDomainHelpers.resolveMediaFullSources(item).isNotEmpty()
                            Surface(
                                onClick = { onSelectItem(item) },
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Filled.Movie, contentDescription = null, tint = if (hasSrc) EmeraldOnline else ElectricBlueBright)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(item.displayTitle, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(
                                            text = "${item.contentType.uppercase()} • ${item.mediaForm} • TMDB#${item.tmdbId}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Text(
                                        text = if (item.isEpisodic()) "Episodes" else if (hasSrc) "Ready" else "Attach",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (hasSrc) EmeraldOnline else ElectricBlueBright,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}

@Composable
private fun AdminEpisodesManagerDialog(
    series: EntertainmentMediaItem,
    episodes: List<MediaEpisode>,
    onDismiss: () -> Unit,
    onAddEpisode: () -> Unit,
    onEditEpisode: (MediaEpisode) -> Unit,
    onRemoveEpisodeSource: (MediaEpisode) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Episodes — ${series.displayTitle}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val readyCount = episodes.count { EntertainmentDomainHelpers.isPlayableEpisode(it) }
                    Text(
                        text = "$readyCount / ${episodes.size} episodes playable",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (readyCount > 0) EmeraldOnline else AmberWarning
                    )
                    OutlinedButton(onClick = onAddEpisode) { Text("+ Add Ep") }
                }
                if (episodes.isEmpty()) {
                    Text(
                        text = "No episodes loaded yet. Tap '+ Add Ep' to bind Season 1 Episode 1.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 340.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(episodes, key = { it.id }) { ep ->
                            val epSources = EntertainmentDomainHelpers.resolveEpisodeFullSources(ep)
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = "S${ep.seasonNumber} E${ep.episodeNumber} • ${ep.episodeTitle.ifBlank { "Episode ${ep.episodeNumber}" }}",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = if (epSources.isNotEmpty()) {
                                            "${epSources.size} source(s): ${epSources.first().format}"
                                        } else {
                                            "No authorized episode video URL linked"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (epSources.isNotEmpty()) EmeraldOnline else AmberWarning
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        TextButton(onClick = { onEditEpisode(ep) }) {
                                            Text(if (epSources.isNotEmpty()) "Edit Source" else "Attach Source")
                                        }
                                        if (epSources.isNotEmpty()) {
                                            TextButton(onClick = { onRemoveEpisodeSource(ep) }) {
                                                Text("Remove Invalid", color = LivePulseRed)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } }
    )
}

@Composable
private fun VerificationResultBanner(
    verifying: Boolean,
    result: PlaybackSourceVerificationResult?
) {
    if (verifying) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(vertical = 4.dp)
        ) {
            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
            Text("Checking stream availability & manifest headers…", style = MaterialTheme.typography.labelSmall)
        }
    } else if (result != null) {
        val color = if (result.isValidVideoSource) EmeraldOnline else LivePulseRed
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = color.copy(alpha = 0.14f),
            border = BorderStroke(1.dp, color.copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "${if (result.isValidVideoSource) "Verified" else "Invalid"} • ${result.detectedFormat.label}" +
                        (result.httpCode?.let { " • HTTP $it" } ?: ""),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = color
                )
                Text(
                    text = result.message,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@Composable
private fun AdminMediaEditDialog(
    initial: EntertainmentMediaItem,
    verifyingUrl: Boolean,
    verificationResult: PlaybackSourceVerificationResult?,
    onVerifyUrl: (String) -> Unit,
    onRemoveInvalidSource: (EntertainmentMediaItem) -> Unit,
    onDismiss: () -> Unit,
    onSave: (EntertainmentMediaItem) -> Unit
) {
    var title by remember { mutableStateOf(initial.displayTitle) }
    var contentType by remember { mutableStateOf(initial.contentType) }
    var mediaForm by remember { mutableStateOf(initial.mediaForm) }
    var subCategory by remember { mutableStateOf(initial.subCategory) }
    var country by remember { mutableStateOf(initial.country) }
    var language by remember { mutableStateOf(initial.language) }
    var genre by remember { mutableStateOf(initial.genre) }
    var yearText by remember { mutableStateOf(if (initial.releaseYear > 0) "${initial.releaseYear}" else "") }
    var durationText by remember { mutableStateOf(if (initial.durationMinutes > 0) "${initial.durationMinutes}" else "") }
    var posterUrl by remember { mutableStateOf(initial.posterUrl) }
    var backdropUrl by remember { mutableStateOf(initial.backdropUrl) }
    var description by remember { mutableStateOf(initial.description) }
    var director by remember { mutableStateOf(initial.director) }
    var castText by remember { mutableStateOf(initial.cast.joinToString(", ")) }
    var sourceUrl by remember { mutableStateOf(initial.authorizedPlaybackSource) }
    var backupUrlsText by remember { mutableStateOf(initial.backupPlaybackSources.joinToString("\n")) }
    var trailerUrl by remember { mutableStateOf(initial.trailerUrl) }
    var ratingText by remember { mutableStateOf(if (initial.rating > 0.0) "${initial.rating}" else "") }
    var audioTracksText by remember { mutableStateOf(initial.availableAudioTracks.joinToString(", ")) }
    var subtitlesText by remember { mutableStateOf(initial.availableSubtitles.joinToString(", ")) }
    var resolutionsText by remember { mutableStateOf(initial.availableResolutions.joinToString(", ")) }
    var providerId by remember { mutableStateOf(initial.providerId) }
    var downloadAllowed by remember { mutableStateOf(initial.downloadAllowed) }
    var availability by remember { mutableStateOf(initial.availabilityStatus) }
    var featured by remember { mutableStateOf(initial.featured) }
    var popular by remember { mutableStateOf(initial.popular) }
    var trending by remember { mutableStateOf(initial.trending) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                when {
                    initial.id.startsWith("tmdb_") -> "Attach Playback Source (TMDB)"
                    initial.id.isBlank() -> "Add Media Item"
                    else -> "Edit Media Item"
                }
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Display Title*") }, singleLine = true)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        EntertainmentContentType.MOVIE.value to "Movie",
                        EntertainmentContentType.SERIES.value to "TV Series",
                        EntertainmentContentType.WEB_SERIES.value to "Web Series",
                        EntertainmentContentType.CARTOON.value to "Cartoon",
                        EntertainmentContentType.ANIME.value to "Anime"
                    ).forEach { (key, label) ->
                        item {
                            FilterChip(
                                selected = contentType == key,
                                onClick = {
                                    contentType = key
                                    if (key == EntertainmentContentType.SERIES.value || key == EntertainmentContentType.WEB_SERIES.value) {
                                        mediaForm = "episodic"
                                    }
                                    if (key == EntertainmentContentType.MOVIE.value) mediaForm = "standalone"
                                },
                                label = { Text(label) },
                                modifier = Modifier.testTag("admin_media_edit_type_$key")
                            )
                        }
                    }
                }
                if (contentType == EntertainmentContentType.MOVIE.value) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(MovieSubCategories.all) { sub ->
                            FilterChip(selected = subCategory == sub, onClick = { subCategory = sub }, label = { Text(sub) })
                        }
                    }
                } else if (contentType == EntertainmentContentType.SERIES.value || contentType == EntertainmentContentType.WEB_SERIES.value) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(SeriesSubCategories.all) { sub ->
                            FilterChip(selected = subCategory == sub, onClick = { subCategory = sub }, label = { Text(sub) })
                        }
                    }
                } else if (contentType == EntertainmentContentType.CARTOON.value) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        item { FilterChip(selected = mediaForm == "standalone", onClick = { mediaForm = "standalone" }, label = { Text("Animated Movie") }) }
                        item { FilterChip(selected = mediaForm == "episodic", onClick = { mediaForm = "episodic" }, label = { Text("Cartoon Series") }) }
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(CartoonSubCategories.all) { sub ->
                            FilterChip(selected = subCategory == sub, onClick = { subCategory = sub }, label = { Text(sub) })
                        }
                    }
                } else if (contentType == EntertainmentContentType.ANIME.value) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        item { FilterChip(selected = mediaForm == "standalone", onClick = { mediaForm = "standalone" }, label = { Text("Anime Movie") }) }
                        item { FilterChip(selected = mediaForm == "episodic", onClick = { mediaForm = "episodic" }, label = { Text("Anime Series") }) }
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(AnimeSubCategories.all) { sub ->
                            FilterChip(selected = subCategory == sub, onClick = { subCategory = sub }, label = { Text(sub) })
                        }
                    }
                }
                if (mediaForm != "episodic") {
                    OutlinedTextField(
                        value = sourceUrl,
                        onValueChange = { sourceUrl = it },
                        label = { Text("Primary Authorized Playback URL (.m3u8 / .mpd / .mp4)") },
                        singleLine = true,
                        modifier = Modifier.testTag("admin_primary_source_input")
                    )
                    OutlinedTextField(
                        value = backupUrlsText,
                        onValueChange = { backupUrlsText = it },
                        label = { Text("Backup Playback URLs (one per line or comma separated)") },
                        maxLines = 3,
                        modifier = Modifier.testTag("admin_backup_sources_input")
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { onVerifyUrl(sourceUrl) },
                            enabled = sourceUrl.isNotBlank() && !verifyingUrl,
                            modifier = Modifier.testTag("admin_verify_source_btn")
                        ) {
                            Text("Verify URL")
                        }
                        if (sourceUrl.isNotBlank() || backupUrlsText.isNotBlank()) {
                            TextButton(
                                onClick = {
                                    sourceUrl = ""
                                    backupUrlsText = ""
                                    availability = ContentAvailabilityStatus.SOURCE_MISSING.value
                                    if (initial.id.isNotBlank() &&
                                        (initial.authorizedPlaybackSource.isNotBlank() || initial.backupPlaybackSources.isNotEmpty())
                                    ) {
                                        onRemoveInvalidSource(initial)
                                    }
                                },
                                modifier = Modifier.testTag("admin_remove_invalid_source_btn")
                            ) {
                                Text("Remove Invalid Source", color = LivePulseRed)
                            }
                        }
                    }
                    VerificationResultBanner(verifying = verifyingUrl, result = verificationResult)
                }
                OutlinedTextField(value = trailerUrl, onValueChange = { trailerUrl = it }, label = { Text("Official Trailer URL (separate from Full Movie)") }, singleLine = true)
                OutlinedTextField(value = country, onValueChange = { country = it }, label = { Text("Country") }, singleLine = true)
                OutlinedTextField(value = language, onValueChange = { language = it }, label = { Text("Language") }, singleLine = true)
                OutlinedTextField(value = genre, onValueChange = { genre = it }, label = { Text("Genre") }, singleLine = true)
                OutlinedTextField(value = yearText, onValueChange = { yearText = it.filter(Char::isDigit).take(4) }, label = { Text("Release Year") }, singleLine = true)
                OutlinedTextField(value = durationText, onValueChange = { durationText = it.filter(Char::isDigit).take(4) }, label = { Text("Duration (mins)") }, singleLine = true)
                OutlinedTextField(value = ratingText, onValueChange = { ratingText = it.take(4) }, label = { Text("Rating (e.g. 8.2)") }, singleLine = true)
                OutlinedTextField(value = posterUrl, onValueChange = { posterUrl = it }, label = { Text("Poster URL") }, singleLine = true)
                OutlinedTextField(value = backdropUrl, onValueChange = { backdropUrl = it }, label = { Text("Backdrop URL") }, singleLine = true)
                OutlinedTextField(value = description, onValueChange = { description = it }, label = { Text("Description") }, maxLines = 3)
                OutlinedTextField(value = director, onValueChange = { director = it }, label = { Text("Director") }, singleLine = true)
                OutlinedTextField(value = castText, onValueChange = { castText = it }, label = { Text("Cast (comma separated)") }, singleLine = true)
                OutlinedTextField(value = audioTracksText, onValueChange = { audioTracksText = it }, label = { Text("Audio Tracks (comma separated)") }, singleLine = true)
                OutlinedTextField(value = subtitlesText, onValueChange = { subtitlesText = it }, label = { Text("Subtitles (comma separated)") }, singleLine = true)
                OutlinedTextField(value = resolutionsText, onValueChange = { resolutionsText = it }, label = { Text("Resolutions (comma separated)") }, singleLine = true)
                OutlinedTextField(value = providerId, onValueChange = { providerId = it }, label = { Text("Provider ID (optional)") }, singleLine = true)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(ContentAvailabilityStatus.entries) { st ->
                        FilterChip(selected = availability == st.value, onClick = { availability = st.value }, label = { Text(st.label) })
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = featured, onCheckedChange = { featured = it }); Text("Featured")
                    Checkbox(checked = popular, onCheckedChange = { popular = it }); Text("Popular")
                    Checkbox(checked = trending, onCheckedChange = { trending = it }); Text("Trending")
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = downloadAllowed, onCheckedChange = { downloadAllowed = it })
                    Text("Allow Offline Download")
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val parsedBackups = backupUrlsText.split('\n', ',')
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .distinct()
                val cleanPrimary = sourceUrl.trim()
                val computedStatus = if (mediaForm != "episodic" && (cleanPrimary.isNotBlank() || parsedBackups.isNotEmpty())) {
                    ContentAvailabilityStatus.AVAILABLE.value
                } else {
                    availability
                }
                onSave(
                    initial.copy(
                        displayTitle = title.trim(),
                        originalTitle = initial.originalTitle.ifBlank { title.trim() },
                        contentType = contentType,
                        mediaForm = mediaForm,
                        subCategory = subCategory,
                        country = country.trim(),
                        language = language.trim(),
                        genre = genre.trim(),
                        releaseYear = yearText.toIntOrNull() ?: 0,
                        durationMinutes = durationText.toIntOrNull() ?: 0,
                        rating = ratingText.toDoubleOrNull()?.coerceIn(0.0, 10.0) ?: 0.0,
                        posterUrl = posterUrl.trim(),
                        backdropUrl = backdropUrl.trim(),
                        trailerUrl = trailerUrl.trim(),
                        description = description.trim(),
                        director = director.trim(),
                        cast = castText.split(',').map { it.trim() }.filter { it.isNotEmpty() },
                        availableAudioTracks = audioTracksText.split(',').map { it.trim() }.filter { it.isNotEmpty() },
                        availableSubtitles = subtitlesText.split(',').map { it.trim() }.filter { it.isNotEmpty() },
                        availableResolutions = resolutionsText.split(',').map { it.trim() }.filter { it.isNotEmpty() },
                        providerId = providerId.trim(),
                        downloadAllowed = downloadAllowed,
                        authorizedPlaybackSource = cleanPrimary,
                        backupPlaybackSources = parsedBackups,
                        availabilityStatus = computedStatus,
                        featured = featured,
                        popular = popular,
                        trending = trending
                    )
                )
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun AdminSeasonDialog(
    series: EntertainmentMediaItem,
    onDismiss: () -> Unit,
    onSave: (MediaSeason) -> Unit
) {
    var seasonNumber by remember { mutableStateOf("1") }
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Season — ${series.displayTitle}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = seasonNumber, onValueChange = { seasonNumber = it.filter(Char::isDigit).take(3) }, label = { Text("Season Number") }, singleLine = true)
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title (optional)") }, singleLine = true)
                OutlinedTextField(value = description, onValueChange = { description = it }, label = { Text("Description") }, maxLines = 2)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val num = (seasonNumber.toIntOrNull() ?: 1).coerceAtLeast(1)
                onSave(
                    MediaSeason(
                        seriesContentId = series.id,
                        seasonNumber = num,
                        title = title.ifBlank { "Season $num" },
                        description = description
                    )
                )
            }) { Text("Save Season") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun AdminEpisodeDialog(
    series: EntertainmentMediaItem,
    initialEpisode: MediaEpisode? = null,
    verifyingUrl: Boolean,
    verificationResult: PlaybackSourceVerificationResult?,
    onVerifyUrl: (String) -> Unit,
    onRemoveInvalidSource: (() -> Unit)? = null,
    onDismiss: () -> Unit,
    onSave: (MediaEpisode) -> Unit
) {
    var seasonNumber by remember { mutableStateOf((initialEpisode?.seasonNumber ?: 1).toString()) }
    var episodeNumber by remember { mutableStateOf((initialEpisode?.episodeNumber ?: 1).toString()) }
    var title by remember { mutableStateOf(initialEpisode?.episodeTitle.orEmpty()) }
    var duration by remember { mutableStateOf(initialEpisode?.durationMinutes?.takeIf { it > 0 }?.toString().orEmpty()) }
    var description by remember { mutableStateOf(initialEpisode?.description.orEmpty()) }
    var thumbnailUrl by remember { mutableStateOf(initialEpisode?.thumbnailUrl.orEmpty()) }
    var playbackUrl by remember { mutableStateOf(initialEpisode?.playbackUrl.orEmpty()) }
    var backupUrlsText by remember { mutableStateOf(initialEpisode?.backupPlaybackSources?.joinToString("\n").orEmpty()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (initialEpisode == null) "Add Episode — ${series.displayTitle}"
                else "Episode Source — S${initialEpisode.seasonNumber} E${initialEpisode.episodeNumber}"
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(value = seasonNumber, onValueChange = { seasonNumber = it.filter(Char::isDigit).take(3) }, label = { Text("Season #") }, singleLine = true)
                OutlinedTextField(value = episodeNumber, onValueChange = { episodeNumber = it.filter(Char::isDigit).take(4) }, label = { Text("Episode #") }, singleLine = true)
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Episode Title") }, singleLine = true)
                OutlinedTextField(value = playbackUrl, onValueChange = { playbackUrl = it }, label = { Text("Primary Playback URL (.m3u8 / .mpd / .mp4)") }, singleLine = true)
                OutlinedTextField(value = backupUrlsText, onValueChange = { backupUrlsText = it }, label = { Text("Backup Episode URLs (optional)") }, maxLines = 2)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { onVerifyUrl(playbackUrl) },
                        enabled = playbackUrl.isNotBlank() && !verifyingUrl
                    ) { Text("Verify URL") }
                    if (onRemoveInvalidSource != null && (playbackUrl.isNotBlank() || backupUrlsText.isNotBlank())) {
                        TextButton(onClick = onRemoveInvalidSource) {
                            Text("Remove Invalid Source", color = LivePulseRed)
                        }
                    }
                }
                VerificationResultBanner(verifying = verifyingUrl, result = verificationResult)
                OutlinedTextField(value = duration, onValueChange = { duration = it.filter(Char::isDigit).take(3) }, label = { Text("Duration (mins)") }, singleLine = true)
                OutlinedTextField(value = description, onValueChange = { description = it }, label = { Text("Description") }, maxLines = 2)
                OutlinedTextField(value = thumbnailUrl, onValueChange = { thumbnailUrl = it }, label = { Text("Thumbnail URL (optional)") }, singleLine = true)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val sNum = (seasonNumber.toIntOrNull() ?: 1).coerceAtLeast(1)
                val eNum = (episodeNumber.toIntOrNull() ?: 1).coerceAtLeast(1)
                val cleanUrl = playbackUrl.trim()
                val backups = backupUrlsText.split('\n', ',').map { it.trim() }.filter { it.isNotEmpty() }.distinct()
                val hasValid = EntertainmentDomainHelpers.isSafePlaybackUrl(cleanUrl) ||
                    backups.any { EntertainmentDomainHelpers.isSafePlaybackUrl(it) }
                onSave(
                    (initialEpisode ?: MediaEpisode()).copy(
                        seriesContentId = series.id,
                        seasonId = initialEpisode?.seasonId?.ifBlank { "s$sNum" } ?: "s$sNum",
                        seasonNumber = sNum,
                        episodeNumber = eNum,
                        episodeTitle = title.ifBlank { "Episode $eNum" },
                        durationMinutes = duration.toIntOrNull() ?: 0,
                        description = description.trim(),
                        thumbnailUrl = thumbnailUrl.trim(),
                        playbackUrl = cleanUrl,
                        backupPlaybackSources = backups,
                        availabilityStatus = if (hasValid) {
                            ContentAvailabilityStatus.AVAILABLE.value
                        } else {
                            ContentAvailabilityStatus.SOURCE_MISSING.value
                        }
                    )
                )
            }) { Text("Save Episode") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

