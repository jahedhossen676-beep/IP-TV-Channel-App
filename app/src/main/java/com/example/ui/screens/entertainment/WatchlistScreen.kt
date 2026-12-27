package com.example.ui.screens.entertainment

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.EntertainmentContentType
import com.example.data.model.EntertainmentDomainHelpers
import com.example.data.model.EntertainmentMediaItem
import com.example.data.model.MediaPlaybackProgress
import com.example.data.model.MediaWatchlistItem
import com.example.data.model.RecentlyViewedMedia
import com.example.data.seed.BundledEntertainmentCatalog
import com.example.ui.components.EmptyStateView
import com.example.ui.components.SectionHeader

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WatchlistScreen(
    watchlist: List<MediaWatchlistItem>,
    continueWatching: List<MediaPlaybackProgress>,
    recentlyViewed: List<RecentlyViewedMedia>,
    onBack: () -> Unit,
    onOpenMediaDetail: (String) -> Unit,
    onResumeVod: (MediaPlaybackProgress) -> Unit,
    onClearRecentlyViewed: () -> Unit
) {
    var selectedType by rememberSaveable { mutableStateOf("ALL") }

    val filteredWatchlist = remember(watchlist, selectedType) {
        if (selectedType == "ALL") watchlist
        else watchlist.filter { it.contentType.equals(selectedType, ignoreCase = true) }
    }
    val activeContinue = remember(continueWatching, selectedType) {
        continueWatching.filter {
            !it.completed && (selectedType == "ALL" || it.contentType.equals(selectedType, ignoreCase = true))
        }
    }
    val filteredRecent = remember(recentlyViewed, selectedType) {
        if (selectedType == "ALL") recentlyViewed
        else recentlyViewed.filter { it.contentType.equals(selectedType, ignoreCase = true) }
    }
    val recommendedItems = remember(watchlist, recentlyViewed, selectedType) {
        val savedIds = watchlist.map { it.mediaId }.toSet()
        val typePool = BundledEntertainmentCatalog.allMedia.filter {
            it.id !in savedIds &&
                (selectedType == "ALL" || it.contentType.equals(selectedType, ignoreCase = true))
        }
        val preferredGenres = (watchlist.map { it.genre } + recentlyViewed.map { it.genre })
            .map { it.trim().lowercase() }
            .filter { it.isNotEmpty() }
            .toSet()
        val preferredLanguages = (watchlist.map { it.language } + recentlyViewed.map { it.language })
            .map { it.trim().lowercase() }
            .filter { it.isNotEmpty() }
            .toSet()
        val ranked = if (preferredGenres.isNotEmpty() || preferredLanguages.isNotEmpty()) {
            typePool.sortedWith(
                compareByDescending<EntertainmentMediaItem> {
                    (if (it.genre.trim().lowercase() in preferredGenres) 2 else 0) +
                        (if (it.language.trim().lowercase() in preferredLanguages) 2 else 0)
                }.thenByDescending { it.rating }
                    .thenByDescending { it.popular }
            )
        } else {
            typePool.sortedWith(
                compareByDescending<EntertainmentMediaItem> { it.rating }
                    .thenByDescending { it.popular }
            )
        }
        ranked.take(10)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Watchlist & Progress", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("watchlist_back")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.cd_back))
                    }
                },
                actions = {
                    if (recentlyViewed.isNotEmpty()) {
                        IconButton(onClick = onClearRecentlyViewed) {
                            Icon(Icons.Filled.DeleteSweep, contentDescription = "Clear Recently Viewed")
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(innerPadding)
                .testTag("watchlist_screen"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        "ALL" to "All",
                        EntertainmentContentType.MOVIE.value to "Movies",
                        EntertainmentContentType.SERIES.value to "Series",
                        EntertainmentContentType.CARTOON.value to "Cartoons",
                        EntertainmentContentType.ANIME.value to "Anime"
                    ).forEach { (key, label) ->
                        item(key = key) {
                            FilterChip(
                                selected = selectedType == key,
                                onClick = { selectedType = key },
                                label = { Text(label) }
                            )
                        }
                    }
                }
            }

            if (activeContinue.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SectionHeader(title = "Continue Watching (${activeContinue.size})")
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            items(activeContinue, key = { it.progressId }) { prog ->
                                ContinueWatchingVodCard(progress = prog, onClick = { onResumeVod(prog) })
                            }
                        }
                    }
                }
            }

            item {
                SectionHeader(title = "My Personal Watchlist (${filteredWatchlist.size})")
            }

            if (filteredWatchlist.isEmpty()) {
                item {
                    EmptyStateView(
                        title = "Your watchlist is empty",
                        subtitle = "Save Movies, Series, Cartoons, or Anime from their details screen to see them here."
                    )
                }
            } else {
                items(filteredWatchlist.chunked(2), key = { row -> row.joinToString("_") { it.mediaId } }) { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        pair.forEach { w ->
                            MediaPosterCard(
                                item = EntertainmentMediaItem(
                                    id = w.mediaId,
                                    displayTitle = w.title,
                                    contentType = w.contentType,
                                    posterUrl = w.posterUrl,
                                    country = w.country,
                                    language = w.language,
                                    genre = w.genre,
                                    releaseYear = w.releaseYear,
                                    availabilityStatus = w.availabilityStatus
                                ),
                                onClick = { onOpenMediaDetail(w.mediaId) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }

            // Separate Recently Viewed section (distinct from Watch History)
            if (filteredRecent.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SectionHeader(title = "Recently Viewed (${filteredRecent.size})")
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            items(filteredRecent, key = { "rv_${it.mediaId}" }) { r ->
                                MediaPosterCard(
                                    item = EntertainmentMediaItem(
                                        id = r.mediaId,
                                        displayTitle = r.title,
                                        contentType = r.contentType,
                                        posterUrl = r.posterUrl,
                                        country = r.country,
                                        language = r.language,
                                        genre = r.genre,
                                        releaseYear = r.releaseYear
                                    ),
                                    onClick = { onOpenMediaDetail(r.mediaId) }
                                )
                            }
                        }
                    }
                }
            }

            // Personalized Recommended for You section
            if (recommendedItems.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SectionHeader(title = "Recommended for You")
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            items(recommendedItems, key = { "rec_${it.id}" }) { rec ->
                                MediaPosterCard(
                                    item = rec,
                                    onClick = { onOpenMediaDetail(rec.id) }
                                )
                            }
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}
