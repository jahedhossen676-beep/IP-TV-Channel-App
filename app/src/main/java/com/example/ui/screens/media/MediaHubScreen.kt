package com.example.ui.screens.media

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.filled.Animation
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.Channel
import com.example.data.model.Country
import com.example.data.model.EntertainmentContentType
import com.example.ui.components.ChannelCard
import com.example.ui.components.EmptyStateView
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricBlueBright
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.SoftPurple

object MediaHubFilter {
    fun matchesMovieChannel(ch: Channel): Boolean {
        val cat = ch.category.lowercase()
        val name = ch.name.lowercase()
        return cat.contains("movie") || cat.contains("cinema") || cat.contains("film") ||
            name.contains("movie") || name.contains("cinema") || name.contains("film") ||
            name.contains("bollywood") || name.contains("hollywood") || name.contains("flix")
    }

    fun matchesSeriesChannel(ch: Channel, includeEntertainment: Boolean = false): Boolean {
        val cat = ch.category.lowercase()
        val name = ch.name.lowercase()
        val isDramaOrSeries = cat.contains("drama") || cat.contains("series") || cat.contains("soap") ||
            cat.contains("telenovela") || name.contains("drama") || name.contains("series") ||
            name.contains("novel") || name.contains("theater") || name.contains("theatre") ||
            name.contains("tv show")
        return isDramaOrSeries || (includeEntertainment && cat.contains("entertainment"))
    }

    fun matchesCartoonChannel(ch: Channel): Boolean {
        val cat = ch.category.lowercase()
        val name = ch.name.lowercase()
        return cat.contains("cartoon") || cat.contains("kids") || cat.contains("animation") ||
            cat.contains("anime") || name.contains("cartoon") || name.contains("kids") ||
            name.contains("anime") || name.contains("toons") || name.contains("toon") ||
            name.contains("junior") || name.contains("disney") || name.contains("nick") ||
            name.contains("pogo") || name.contains("duronto")
    }

    fun matchesAnimeChannel(ch: Channel): Boolean {
        val cat = ch.category.lowercase()
        val name = ch.name.lowercase()
        return cat.contains("anime") || name.contains("anime") ||
            (ch.countryCode.equals("JP", ignoreCase = true) && (cat.contains("cartoon") || cat.contains("animation") || cat.contains("kids")))
    }

    fun filterChannelsForType(
        allChannels: List<Channel>,
        type: String,
        includeEntertainmentInSeries: Boolean = false
    ): List<Channel> {
        val predicate: (Channel) -> Boolean = when (type.lowercase()) {
            EntertainmentContentType.MOVIE.value -> ::matchesMovieChannel
            EntertainmentContentType.SERIES.value -> { ch -> matchesSeriesChannel(ch, includeEntertainmentInSeries) }
            EntertainmentContentType.CARTOON.value -> ::matchesCartoonChannel
            EntertainmentContentType.ANIME.value -> ::matchesAnimeChannel
            else -> { _ -> true }
        }
        return allChannels
            .filter(predicate)
            .sortedWith(
                compareByDescending<Channel> { it.isLivePlayable }
                    .thenByDescending { it.healthStatus == "healthy" }
                    .thenBy { it.name.lowercase() }
            )
    }
}

private data class HubTabSpec(
    val type: String,
    val label: String,
    val icon: ImageVector,
    val accent: Color
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MediaHubScreen(
    initialType: String,
    allChannels: List<Channel>,
    countries: List<Country>,
    favoriteIds: Set<String>,
    globalServerTotal: Long = 0L,
    isSyncingCatalog: Boolean = false,
    onSyncCatalog: (() -> Unit)? = null,
    onBack: () -> Unit,
    onPlayChannel: (Channel) -> Unit,
    onToggleFavorite: (Channel) -> Unit,
    onOpenGlobalExplorer: (() -> Unit)? = null
) {
    var activeType by rememberSaveable(initialType) {
        mutableStateOf(
            when (initialType.lowercase()) {
                EntertainmentContentType.MOVIE.value,
                EntertainmentContentType.SERIES.value,
                EntertainmentContentType.CARTOON.value,
                EntertainmentContentType.ANIME.value,
                EntertainmentContentType.LIVE_TV.value -> initialType.lowercase()
                else -> EntertainmentContentType.MOVIE.value
            }
        )
    }
    var searchQuery by rememberSaveable(activeType) { mutableStateOf("") }
    var selectedCountry by rememberSaveable(activeType) { mutableStateOf("ALL") }
    var selectedLiveCategory by rememberSaveable(activeType) { mutableStateOf("ALL") }
    var liveOnly by rememberSaveable(activeType) { mutableStateOf(false) }
    var includeEntertainment by rememberSaveable(activeType) { mutableStateOf(false) }
    var visibleCount by rememberSaveable(activeType, selectedCountry, selectedLiveCategory, liveOnly, includeEntertainment, searchQuery) {
        mutableIntStateOf(40)
    }

    val liveCategoryChips = remember {
        listOf(
            "ALL", "News TV", "Sports TV", "Movie TV", "Drama TV",
            "Cartoon TV", "Kids TV", "Entertainment TV", "Music TV",
            "Religious TV", "Islamic TV", "Documentary TV", "Educational TV"
        )
    }

    val hubTabs = remember {
        listOf(
            HubTabSpec(EntertainmentContentType.LIVE_TV.value, "LIVE TV", Icons.Filled.LiveTv, EmeraldOnline),
            HubTabSpec(EntertainmentContentType.MOVIE.value, "MOVIES", Icons.Filled.Movie, ElectricBlueBright),
            HubTabSpec(EntertainmentContentType.SERIES.value, "SERIES", Icons.Filled.VideoLibrary, SoftPurple),
            HubTabSpec(EntertainmentContentType.CARTOON.value, "CARTOONS", Icons.Filled.Animation, AmberWarning),
            HubTabSpec(EntertainmentContentType.ANIME.value, "ANIME", Icons.Filled.Animation, SoftPurple)
        )
    }

    val activeSpec = hubTabs.firstOrNull { it.type == activeType } ?: hubTabs[1]

    val categoryChannels = remember(allChannels, activeType, includeEntertainment) {
        MediaHubFilter.filterChannelsForType(allChannels, activeType, includeEntertainment)
    }

    val availableCountries = remember(categoryChannels, countries) {
        val codes = categoryChannels.map { it.countryCode.uppercase() }.filter { it.isNotBlank() }.toSet()
        val counts = categoryChannels.groupingBy { it.countryCode.uppercase() }.eachCount()
        countries
            .filter { it.code.uppercase() in codes }
            .sortedByDescending { counts[it.code.uppercase()] ?: 0 }
            .take(20)
    }

    val filteredChannels = remember(categoryChannels, searchQuery, selectedCountry, selectedLiveCategory, liveOnly, activeType) {
        val q = searchQuery.trim().lowercase()
        categoryChannels.filter { ch ->
            (!liveOnly || ch.isLivePlayable) &&
                (activeType != EntertainmentContentType.LIVE_TV.value ||
                    selectedLiveCategory == "ALL" ||
                    ch.category.equals(selectedLiveCategory, ignoreCase = true)) &&
                (selectedCountry == "ALL" || ch.countryCode.equals(selectedCountry, ignoreCase = true)) &&
                (q.isEmpty() ||
                    ch.name.lowercase().contains(q) ||
                    ch.countryName.lowercase().contains(q) ||
                    ch.language.lowercase().contains(q) ||
                    ch.category.lowercase().contains(q))
        }
    }
    val visibleChannels = remember(filteredChannels, visibleCount) {
        filteredChannels.take(visibleCount)
    }

    val liveMatchCount = remember(categoryChannels) { categoryChannels.count { it.isLivePlayable } }
    val strictDramaCount = remember(allChannels) {
        allChannels.count { MediaHubFilter.matchesSeriesChannel(it, includeEntertainment = false) }
    }
    val seriesWithEntCount = remember(allChannels) {
        allChannels.count { MediaHubFilter.matchesSeriesChannel(it, includeEntertainment = true) }
    }
    val entAddedCount = (seriesWithEntCount - strictDramaCount).coerceAtLeast(0)

    val hubTitle = when (activeType) {
        EntertainmentContentType.LIVE_TV.value -> "Live TV"
        EntertainmentContentType.MOVIE.value -> "Movies"
        EntertainmentContentType.SERIES.value -> "Series & Dramas"
        EntertainmentContentType.CARTOON.value -> "Cartoons & Animation"
        EntertainmentContentType.ANIME.value -> "Anime"
        else -> "Entertainment Hub"
    }

    val hubSubtitle = when (activeType) {
        EntertainmentContentType.LIVE_TV.value ->
            if (globalServerTotal > allChannels.size) "$globalServerTotal total in cloud • ${allChannels.size} loaded ($liveMatchCount playable)"
            else "${allChannels.size} loaded channels ($liveMatchCount playable)"
        EntertainmentContentType.MOVIE.value -> "$liveMatchCount live movie channels • ${categoryChannels.size} total matched"
        EntertainmentContentType.SERIES.value ->
            if (includeEntertainment) "$liveMatchCount live • $strictDramaCount Drama/Series + $entAddedCount Ent. TV"
            else "$liveMatchCount live drama/series channels • ${categoryChannels.size} matched"
        EntertainmentContentType.CARTOON.value -> "$liveMatchCount live cartoon/kids channels • ${categoryChannels.size} total matched"
        EntertainmentContentType.ANIME.value -> "$liveMatchCount live anime channels • ${categoryChannels.size} total matched"
        else -> "${categoryChannels.size} channels"
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(hubTitle, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text(
                            text = hubSubtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = activeSpec.accent
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("media_hub_back")) {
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
                .testTag("media_hub_screen"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Exact 4-pillar order switcher
            item {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.testTag("media_hub_pillar_tabs")
                ) {
                    items(hubTabs, key = { it.type }) { tab ->
                        val selected = tab.type == activeType
                        FilterChip(
                            selected = selected,
                            onClick = {
                                activeType = tab.type
                                selectedCountry = "ALL"
                            },
                            label = { Text(tab.label, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium) },
                            leadingIcon = {
                                Icon(
                                    imageVector = tab.icon,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            modifier = Modifier.testTag("media_hub_tab_${tab.type}")
                        )
                    }
                }
            }

            // Honest status notice for VOD items (Movies, Series, Cartoons)
            if (activeType != EntertainmentContentType.LIVE_TV.value) {
                item {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = activeSpec.accent.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, activeSpec.accent.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "Live $hubTitle Channels (Real Catalog)",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = activeSpec.accent
                            )
                            Text(
                                text = "Showing real, free-to-air $hubTitle broadcasts from the loaded catalog. No fake VOD movies, series episodes, or unauthorized URLs are included.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (onSyncCatalog != null) {
                                Spacer(modifier = Modifier.height(4.dp))
                                OutlinedButton(
                                    onClick = onSyncCatalog,
                                    enabled = !isSyncingCatalog,
                                    modifier = Modifier.testTag("media_hub_sync_more_btn")
                                ) {
                                    Text(if (isSyncingCatalog) "Syncing live directory..." else "Sync More Channels from iptv-org")
                                }
                            }
                        }
                    }
                }
            } else if (onOpenGlobalExplorer != null || onSyncCatalog != null) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (onSyncCatalog != null) {
                            OutlinedButton(
                                onClick = onSyncCatalog,
                                enabled = !isSyncingCatalog,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("media_hub_sync_more_btn")
                            ) {
                                Text(if (isSyncingCatalog) "Syncing live channels from iptv-org..." else "Sync More Live Channels from iptv-org")
                            }
                        }
                        if (onOpenGlobalExplorer != null) {
                            OutlinedButton(
                                onClick = onOpenGlobalExplorer,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("media_hub_open_global_explorer")
                            ) {
                                Icon(Icons.Filled.Public, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    if (globalServerTotal > 0L) "Browse All $globalServerTotal Channels (Cloud Explorer)"
                                    else "Sign in for Full Cloud Explorer"
                                )
                            }
                        }
                    }
                }
            }

            // Search bar
            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search $hubTitle by name, country, or language...") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = ElectricBlueBright) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Filled.Close, contentDescription = "Clear search")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("media_hub_search_input")
                )
            }

            // Live-only + Entertainment toggle + Country chips
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (activeType == EntertainmentContentType.SERIES.value) {
                        item {
                            FilterChip(
                                selected = includeEntertainment,
                                onClick = { includeEntertainment = !includeEntertainment },
                                label = { Text("Include Entertainment TV (+$entAddedCount)") }
                            )
                        }
                    }
                    item {
                        FilterChip(
                            selected = liveOnly,
                            onClick = { liveOnly = !liveOnly },
                            label = { Text("Playable Live Only") }
                        )
                    }
                    item {
                        FilterChip(
                            selected = selectedCountry == "ALL",
                            onClick = { selectedCountry = "ALL" },
                            label = { Text("All Countries") }
                        )
                    }
                    items(availableCountries, key = { it.code }) { country ->
                        FilterChip(
                            selected = selectedCountry.equals(country.code, ignoreCase = true),
                            onClick = { selectedCountry = country.code.uppercase() },
                            label = { Text("${country.flagEmoji} ${country.code.uppercase()}") }
                        )
                    }
                }
            }

            // Live TV category chips
            if (activeType == EntertainmentContentType.LIVE_TV.value) {
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(liveCategoryChips, key = { "live_cat_$it" }) { cat ->
                            FilterChip(
                                selected = selectedLiveCategory == cat,
                                onClick = { selectedLiveCategory = cat },
                                label = { Text(if (cat == "ALL") "All Categories" else cat) }
                            )
                        }
                    }
                }
            }

            // Results list
            if (filteredChannels.isEmpty()) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        EmptyStateView(
                            title = "No matching $hubTitle channels",
                            subtitle = "Try clearing filters or syncing more global channels from the catalog.",
                            actionLabel = if (searchQuery.isNotEmpty() || selectedCountry != "ALL" || selectedLiveCategory != "ALL" || liveOnly) "Reset Filters" else null,
                            onAction = {
                                searchQuery = ""
                                selectedCountry = "ALL"
                                selectedLiveCategory = "ALL"
                                liveOnly = false
                            }
                        )
                    }
                }
            } else {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Showing ${visibleChannels.size} of ${filteredChannels.size} channel(s)",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                items(visibleChannels, key = { "${activeType}_${it.id}" }, contentType = { "channel_card" }) { channel ->
                    ChannelCard(
                        channel = channel,
                        isFavorite = channel.id in favoriteIds,
                        onPlay = onPlayChannel,
                        onToggleFavorite = onToggleFavorite
                    )
                }
                if (visibleCount < filteredChannels.size) {
                    item {
                        val remaining = filteredChannels.size - visibleCount
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = { visibleCount = (visibleCount + 40).coerceAtMost(filteredChannels.size) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("media_hub_load_more")
                            ) {
                                Text("Load More (+${minOf(40, remaining)})")
                            }
                            if (remaining <= 200) {
                                OutlinedButton(
                                    onClick = { visibleCount = filteredChannels.size },
                                    modifier = Modifier.testTag("media_hub_show_all")
                                ) {
                                    Text("Show All")
                                }
                            }
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}
