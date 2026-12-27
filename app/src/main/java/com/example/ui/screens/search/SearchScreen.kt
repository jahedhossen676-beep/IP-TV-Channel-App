package com.example.ui.screens.search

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import com.example.data.model.Channel
import com.example.data.model.Country
import com.example.data.repository.ChannelExplorerFilter
import com.example.data.repository.ChannelExplorerUiState
import com.example.data.repository.ChannelStatusFilter
import com.example.data.repository.ExplorerCatalogSpecs
import com.example.ui.components.ChannelCard
import com.example.ui.components.EmptyStateView
import com.example.ui.components.SectionHeader
import com.example.ui.strings.LocalizedText
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.LivePulseRed
import com.example.ui.theme.SoftPurple
import com.example.data.model.EntertainmentDomainHelpers
import com.example.data.seed.BundledEntertainmentCatalog
import com.example.ui.screens.entertainment.MediaPosterCard

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchScreen(
    strings: LocalizedText,
    allChannels: List<Channel>,
    favoriteIds: Set<String>,
    isLoading: Boolean = false,
    onBack: () -> Unit,
    onPlayChannel: (Channel) -> Unit,
    onToggleFavorite: (Channel) -> Unit,
    countriesList: List<Country> = emptyList(),
    explorerState: ChannelExplorerUiState? = null,
    onUpdateFilter: ((ChannelExplorerFilter) -> Unit)? = null,
    onLoadNextPage: (() -> Unit)? = null,
    onRefresh: (() -> Unit)? = null,
    onOpenMediaDetail: ((String) -> Unit)? = null
) {
    var query by rememberSaveable { mutableStateOf("") }
    var debouncedQuery by rememberSaveable { mutableStateOf("") }
    var selectedScope by rememberSaveable { mutableStateOf("All") }
    var selectedCategory by rememberSaveable { mutableStateOf("All") }
    var selectedLanguage by rememberSaveable { mutableStateOf("All") }
    var selectedCountry by rememberSaveable { mutableStateOf("All") }
    var selectedPlaybackType by rememberSaveable { mutableStateOf("All") }
    var selectedAccessType by rememberSaveable { mutableStateOf("All") }
    var selectedStrictStatusKey by rememberSaveable { mutableStateOf(ChannelStatusFilter.ALL.key) }
    var liveOnly by rememberSaveable { mutableStateOf(false) }

    val activeStrictStatus = remember(selectedStrictStatusKey) {
        ChannelStatusFilter.entries.firstOrNull { it.key == selectedStrictStatusKey } ?: ChannelStatusFilter.ALL
    }
    val useServerSearch = explorerState != null && onUpdateFilter != null

    LaunchedEffect(query) {
        if (query.isBlank()) {
            debouncedQuery = ""
        } else {
            delay(220L)
            debouncedQuery = query
        }
    }

    LaunchedEffect(
        debouncedQuery, selectedCategory, selectedLanguage, selectedCountry,
        selectedPlaybackType, selectedAccessType, activeStrictStatus, liveOnly
    ) {
        if (onUpdateFilter != null) {
            val cc = if (selectedCountry == "All") "" else {
                countriesList.firstOrNull {
                    it.name.equals(selectedCountry, true) || it.code.equals(selectedCountry, true)
                }?.code ?: allChannels.firstOrNull {
                    it.countryName.equals(selectedCountry, true) || it.countryCode.equals(selectedCountry, true)
                }?.countryCode.orEmpty()
            }
            val effectiveStatus = if (liveOnly && activeStrictStatus == ChannelStatusFilter.ALL) {
                ChannelStatusFilter.VERIFIED_WORKING
            } else {
                activeStrictStatus
            }
            onUpdateFilter(
                ChannelExplorerFilter(
                    nameQuery = debouncedQuery,
                    countryCode = cc,
                    category = selectedCategory,
                    language = selectedLanguage,
                    playbackType = selectedPlaybackType,
                    accessType = selectedAccessType,
                    statusFilter = effectiveStatus
                )
            )
        }
    }

    val categories = remember(allChannels) {
        val req = ExplorerCatalogSpecs.requested20Categories.map { it.displayName }
        (listOf("All") + req + allChannels.map { it.category }.filter { it.isNotBlank() }).distinct()
    }
    val languages = remember(allChannels) {
        listOf("All") + allChannels.map { it.language }.filter { it.isNotBlank() }.distinct().sorted()
    }
    val countries = remember(allChannels, countriesList) {
        if (countriesList.isNotEmpty()) {
            val popular = listOf("Bangladesh", "India", "Pakistan", "United Kingdom", "United States", "Canada", "Australia", "Germany", "France", "Japan", "Saudi Arabia", "UAE")
            (listOf("All") + popular + countriesList.map { it.name }.sorted()).distinct()
        } else {
            listOf("All") + allChannels.map { it.countryName.ifBlank { it.countryCode } }.filter { it.isNotBlank() }.distinct().sorted()
        }
    }
    val playbackTypes = listOf("All", "Direct Stream (HLS)", "YouTube Live", "Directory Only")
    val accessTypes = listOf("All", "Verified Live", "Free Channels", "Paid / Subscription")
    val searchScopes = listOf(
        "All", "Live TV", "Movies", "Cartoons & Anime", "Anime", "Web Series",
        "Hindi Dubbed", "Bengali Dubbed", "Bengali", "Tamil", "Telugu", "Malayalam", "Korean", "Turkish"
    )

    val vodResults = remember(selectedScope, debouncedQuery, selectedLanguage, selectedCountry, liveOnly) {
        if (selectedScope == "Live TV" || liveOnly) {
            emptyList()
        } else {
            val q = debouncedQuery.trim()
            BundledEntertainmentCatalog.allMedia.filter { item ->
                val matchScope = when (selectedScope) {
                    "All" -> true
                    "Movies" -> item.contentType.equals("movie", ignoreCase = true)
                    "Cartoons & Anime" -> item.contentType.equals("cartoon", ignoreCase = true) ||
                        item.contentType.equals("anime", ignoreCase = true)
                    "Anime" -> item.contentType.equals("anime", ignoreCase = true) ||
                        item.subCategory.contains("Anime", ignoreCase = true) ||
                        item.genre.contains("Anime", ignoreCase = true)
                    "Web Series" -> item.contentType.equals("series", ignoreCase = true)
                    "Hindi Dubbed", "Bengali Dubbed", "Bengali", "Tamil", "Telugu", "Malayalam", "Korean", "Turkish" ->
                        EntertainmentDomainHelpers.matchesSubCategory(item, selectedScope) ||
                            item.language.equals(selectedScope, ignoreCase = true) ||
                            item.availableAudioTracks.any { it.contains(selectedScope, ignoreCase = true) }
                    else -> true
                }
                val matchLang = selectedLanguage == "All" ||
                    item.language.equals(selectedLanguage, ignoreCase = true) ||
                    item.availableAudioTracks.any { it.equals(selectedLanguage, ignoreCase = true) }
                val matchCountry = selectedCountry == "All" ||
                    EntertainmentDomainHelpers.countryMatches(item.country, selectedCountry)
                val matchQuery = q.isEmpty() ||
                    item.displayTitle.contains(q, ignoreCase = true) ||
                    item.originalTitle.contains(q, ignoreCase = true) ||
                    item.genre.contains(q, ignoreCase = true) ||
                    item.subCategory.contains(q, ignoreCase = true) ||
                    item.language.contains(q, ignoreCase = true) ||
                    item.releaseYear.toString() == q ||
                    item.availableAudioTracks.any { it.contains(q, ignoreCase = true) } ||
                    item.director.contains(q, ignoreCase = true) ||
                    item.cast.any { it.contains(q, ignoreCase = true) }
                matchScope && matchLang && matchCountry && matchQuery
            }
        }
    }

    val remoteState = explorerState
    val results = remember(
        allChannels, remoteState, useServerSearch, debouncedQuery, selectedCategory, selectedLanguage,
        selectedCountry, selectedPlaybackType, selectedAccessType, activeStrictStatus, liveOnly, selectedScope
    ) {
        if (selectedScope in listOf("Movies", "Cartoons & Anime", "Anime", "Web Series", "Bengali Dubbed", "Tamil", "Telugu", "Malayalam", "Korean", "Turkish")) {
            emptyList()
        } else if (useServerSearch && remoteState.items.isNotEmpty()) {
            remoteState.items
        } else {
            val q = debouncedQuery.trim()
            allChannels.filter { ch ->
                val matchLive = !liveOnly || ch.isLivePlayable
                val spec = if (selectedCategory == "All") null else ExplorerCatalogSpecs.findCategorySpec(selectedCategory)
                val matchCat = when {
                    selectedCategory == "All" -> true
                    spec != null && spec.usesKeywordRefinement -> {
                        val p = ch.category.equals(spec.firestoreCategory, true) || ch.category.equals(spec.displayName, true)
                        val hay = "${ch.name} ${ch.description} ${ch.category}".lowercase()
                        p && spec.keywordRefinements.any { hay.contains(it) }
                    }
                    spec != null -> ch.category.equals(spec.firestoreCategory, true) || ch.category.equals(selectedCategory, true)
                    else -> ch.category.equals(selectedCategory, ignoreCase = true)
                }
                val matchScopeExtra = when (selectedScope) {
                    "Hindi Dubbed" -> ch.language.equals("Hindi", ignoreCase = true)
                    "Bengali" -> ch.language.equals("Bengali", ignoreCase = true) || ch.countryCode.equals("BD", ignoreCase = true)
                    else -> true
                }
                val matchLang = selectedLanguage == "All" || ch.language.equals(selectedLanguage, ignoreCase = true)
                val matchCountry = selectedCountry == "All" ||
                    ch.countryName.equals(selectedCountry, ignoreCase = true) ||
                    ch.countryCode.equals(selectedCountry, ignoreCase = true)
                val matchPlayback = when (selectedPlaybackType) {
                    "Direct Stream (HLS)" -> !ch.isYouTubeEmbed && ch.streamUrl.isNotBlank()
                    "YouTube Live" -> ch.isYouTubeEmbed
                    "Directory Only" -> ch.isDirectoryOnly
                    else -> true
                }
                val matchAccess = when (selectedAccessType) {
                    "Verified Live" -> ch.advancedStatusLabel() == "VERIFIED WORKING"
                    "Free Channels" -> ch.isLivePlayable && !ch.isPaid
                    "Paid / Subscription" -> ch.isPaid || ch.isAuthRequired || ch.isHttp403
                    else -> true
                }
                val matchStatus = activeStrictStatus.matches(ch)
                val matchQuery = q.isEmpty() ||
                    ch.name.contains(q, ignoreCase = true) ||
                    ch.countryName.contains(q, ignoreCase = true) ||
                    ch.countryCode.contains(q, ignoreCase = true) ||
                    ch.category.contains(q, ignoreCase = true) ||
                    ch.language.contains(q, ignoreCase = true) ||
                    ch.networkType.contains(q, ignoreCase = true)
                matchLive && matchCat && matchScopeExtra && matchLang && matchCountry && matchPlayback && matchAccess && matchStatus && matchQuery
            }.sortedWith(compareBy<Channel> { !it.isLivePlayable }.thenBy { it.name.lowercase() })
        }
    }
    var visibleCount by rememberSaveable(
        debouncedQuery, selectedCategory, selectedLanguage, selectedCountry,
        selectedPlaybackType, selectedAccessType, selectedStrictStatusKey, liveOnly, selectedScope
    ) {
        mutableIntStateOf(30)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Global Smart Search", style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("search_back_button")) {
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
                .testTag("search_screen"),
            contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("global_search_input"),
                    placeholder = { Text(strings.searchPlaceholder) },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { query = "" }) {
                                Icon(Icons.Filled.Close, contentDescription = "Clear")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp)
                )
            }

            // Unified Entertainment Scope Chips (All, Live TV, Movies, Cartoons & Anime, Web Series, Hindi Dubbed, Bengali)
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(searchScopes) { scope ->
                        val selected = scope == selectedScope
                        Surface(
                            onClick = { selectedScope = scope },
                            shape = RoundedCornerShape(50),
                            color = if (selected) ElectricBlue else MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(
                                1.dp,
                                if (selected) ElectricBlue else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                            ),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("search_scope_${scope.lowercase().replace(" ", "_")}")
                        ) {
                            Text(
                                text = scope,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                            )
                        }
                    }
                }
            }

            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        Surface(
                            onClick = { liveOnly = !liveOnly },
                            shape = RoundedCornerShape(50),
                            color = if (liveOnly) ElectricBlue else MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(
                                1.dp,
                                if (liveOnly) ElectricBlue else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                            ),
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Text(
                                text = if (liveOnly) "Live Streams Only ✓" else "Live Streams Only",
                                style = MaterialTheme.typography.labelLarge,
                                color = if (liveOnly) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                            )
                        }
                    }
                    items(playbackTypes.filter { it != "All" }) { pt ->
                        val selected = pt == selectedPlaybackType
                        Surface(
                            onClick = { selectedPlaybackType = if (selected) "All" else pt },
                            shape = RoundedCornerShape(50),
                            color = if (selected) ElectricBlue else MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(
                                1.dp,
                                if (selected) ElectricBlue else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                            ),
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Text(
                                text = pt,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                            )
                        }
                    }
                    items(accessTypes.filter { it != "All" }) { at ->
                        val selected = at == selectedAccessType
                        Surface(
                            onClick = { selectedAccessType = if (selected) "All" else at },
                            shape = RoundedCornerShape(50),
                            color = if (selected) com.example.ui.theme.EmeraldOnline else MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(
                                1.dp,
                                if (selected) com.example.ui.theme.EmeraldOnline else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                            ),
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Text(
                                text = at,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                            )
                        }
                    }
                }
            }

            // Strict 8-Tier Verification Status Filter Row
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(ChannelStatusFilter.entries, key = { "srch_st_${it.key}" }) { st ->
                        val selected = activeStrictStatus == st
                        Surface(
                            onClick = { selectedStrictStatusKey = st.key },
                            shape = RoundedCornerShape(50),
                            color = if (selected) EmeraldOnline else MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(
                                1.dp,
                                if (selected) EmeraldOnline else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                            ),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("search_status_${st.key}")
                        ) {
                            Text(
                                text = st.shortLabel,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                            )
                        }
                    }
                }
            }

            // Country Filter Row
            if (countries.size > 1) {
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(countries.take(30)) { country ->
                            val selected = country == selectedCountry
                            Surface(
                                onClick = { selectedCountry = country },
                                shape = RoundedCornerShape(50),
                                color = if (selected) SoftPurple else MaterialTheme.colorScheme.surfaceContainer,
                                border = BorderStroke(
                                    1.dp,
                                    if (selected) SoftPurple else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                                ),
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Text(
                                    text = country,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (selected) MaterialTheme.colorScheme.onSecondary else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                )
                            }
                        }
                    }
                }
            }

            if (categories.size > 1) {
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(categories) { cat ->
                            val selected = cat == selectedCategory
                            Surface(
                                onClick = { selectedCategory = cat },
                                shape = RoundedCornerShape(50),
                                color = if (selected) ElectricBlue else MaterialTheme.colorScheme.surfaceContainer,
                                border = BorderStroke(
                                    1.dp,
                                    if (selected) ElectricBlue else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                                ),
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Text(
                                    text = cat,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                )
                            }
                        }
                    }
                }
            }

            if (languages.size > 2) {
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(languages) { lang ->
                            val selected = lang == selectedLanguage
                            Surface(
                                onClick = { selectedLanguage = lang },
                                shape = RoundedCornerShape(50),
                                color = if (selected) SoftPurple else MaterialTheme.colorScheme.surfaceContainer,
                                border = BorderStroke(
                                    1.dp,
                                    if (selected) SoftPurple else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                                ),
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Text(
                                    text = lang,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (selected) MaterialTheme.colorScheme.onSecondary else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                )
                            }
                        }
                    }
                }
            }

            if (useServerSearch) {
                remoteState.clientRefinementNote?.let { note ->
                    item {
                        Text(
                            text = "Search Mode: $note",
                            style = MaterialTheme.typography.labelSmall,
                            color = AmberWarning
                        )
                    }
                }
                remoteState.errorMessage?.let { err ->
                    item {
                        Card(
                            shape = MaterialTheme.shapes.medium,
                            colors = CardDefaults.cardColors(containerColor = LivePulseRed.copy(alpha = 0.14f))
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(err, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                                Button(
                                    onClick = { onRefresh?.invoke() },
                                    colors = ButtonDefaults.buttonColors(containerColor = LivePulseRed)
                                ) { Text("Retry") }
                            }
                        }
                    }
                }
            }

            if (vodResults.isNotEmpty()) {
                item {
                    SectionHeader(title = "Movies, Anime, Cartoons & Series (${vodResults.size})")
                }
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(vodResults, key = { "vod_srch_${it.id}" }) { media ->
                            MediaPosterCard(
                                item = media,
                                onClick = { onOpenMediaDetail?.invoke(media.id) }
                            )
                        }
                    }
                }
            }

            if (results.isNotEmpty() || selectedScope == "All" || selectedScope == "Live TV" || selectedScope == "Hindi Dubbed" || selectedScope == "Bengali") {
                item {
                    SectionHeader(
                        title = if (useServerSearch && remoteState.fromServer) {
                            "Results (${results.size} loaded • Server)"
                        } else {
                            "Results (${results.size})"
                        }
                    )
                }
            }

            if (isLoading && allChannels.isEmpty() && vodResults.isEmpty()) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 40.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = ElectricBlue)
                    }
                }
            } else if (results.isEmpty() && vodResults.isEmpty()) {
                item {
                    EmptyStateView(
                        title = strings.searchEmptyTitle,
                        subtitle = strings.searchEmptySubtitle
                    )
                }
            } else if (results.isNotEmpty()) {
                items(results.take(visibleCount), key = { it.id }, contentType = { "channel_card" }) { channel ->
                    ChannelCard(
                        channel = channel,
                        isFavorite = channel.id in favoriteIds,
                        onPlay = onPlayChannel,
                        onToggleFavorite = onToggleFavorite
                    )
                }
                if (visibleCount < results.size) {
                    item {
                        val remaining = results.size - visibleCount
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = { visibleCount = (visibleCount + 60).coerceAtMost(results.size) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("search_load_more")
                            ) {
                                Text("Load More (+${minOf(60, remaining)})")
                            }
                            OutlinedButton(
                                onClick = { visibleCount = results.size },
                                modifier = Modifier.testTag("search_show_all")
                            ) {
                                Text("Show All")
                            }
                        }
                    }
                }
            }

            if (useServerSearch && remoteState.hasMore) {
                item {
                    OutlinedButton(
                        enabled = !remoteState.isLoadingMore,
                        onClick = { onLoadNextPage?.invoke() },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("search_load_more_cloud")
                    ) {
                        Text(
                            if (remoteState.isLoadingMore) "Loading next cloud page..."
                            else "Load More from Cloud (+${remoteState.pageSize})"
                        )
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(12.dp)) }
        }
    }
}
