package com.example.ui.screens.explorer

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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.Channel
import com.example.data.model.Country
import com.example.data.repository.ChannelExplorerFilter
import com.example.data.repository.ChannelExplorerUiState
import com.example.data.repository.ChannelStatusFilter
import com.example.data.repository.ExplorerCatalogSpecs
import com.example.ui.components.ChannelCard
import com.example.ui.components.CompactChannelTile
import com.example.ui.components.EmptyStateView
import com.example.ui.components.SectionHeader
import com.example.ui.theme.CrispWhite
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricBlueBright
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.LivePulseRed
import com.example.ui.theme.SoftPurple

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GlobalExplorerScreen(
    state: ChannelExplorerUiState,
    countries: List<Country>,
    favoriteIds: Set<String>,
    onBack: () -> Unit,
    onEnsureLoaded: () -> Unit,
    onUpdateFilter: (ChannelExplorerFilter, Long) -> Unit,
    onLoadNextPage: () -> Unit,
    onRefresh: () -> Unit,
    onPlayChannel: (Channel) -> Unit,
    onToggleFavorite: (Channel) -> Unit,
    favoriteChannels: List<Channel> = emptyList(),
    recentChannels: List<Channel> = emptyList(),
    customChannelsCount: Int = 0,
    savedXtreamInfo: Pair<String, String> = "" to "",
    isImportingPlaylist: Boolean = false,
    onImportM3u: (String) -> Unit = {},
    onConnectXtream: (serverUrl: String, username: String, password: String) -> Unit = { _, _, _ -> },
    onClearCustomPlaylists: () -> Unit = {}
) {
    LaunchedEffect(Unit) {
        onEnsureLoaded()
    }

    var searchText by remember(state.filter.nameQuery) { mutableStateOf(state.filter.nameQuery) }
    var showM3uDialog by remember { mutableStateOf(false) }
    var showXtreamDialog by remember { mutableStateOf(false) }

    val listState = rememberLazyListState()
    val shouldLoadMore by remember(state.items.size, state.hasMore, state.isLoadingMore, state.isLoadingInitial) {
        derivedStateOf {
            if (!state.hasMore || state.isLoadingMore || state.isLoadingInitial || state.items.isEmpty()) {
                false
            } else {
                val layoutInfo = listState.layoutInfo
                val lastVisible = layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
                val totalItems = layoutInfo.totalItemsCount
                totalItems > 0 && lastVisible >= (totalItems - 6).coerceAtLeast(0)
            }
        }
    }
    LaunchedEffect(shouldLoadMore) {
        if (shouldLoadMore) {
            onLoadNextPage()
        }
    }

    val quickCountries = remember(countries) {
        val codes = listOf("BD", "IN", "PK", "US", "GB", "DE", "FR", "JP", "SA", "AE", "BR")
        listOf("ALL" to "Worldwide") + codes.map { code ->
            val match = countries.firstOrNull { it.code.equals(code, ignoreCase = true) }
            val label = match?.let { "${it.flagEmoji} ${it.bilingualDisplayName()}" }
                ?: "${com.example.data.seed.WorldCountriesCatalog.isoToFlagEmoji(code)} ${com.example.data.seed.WorldCountriesCatalog.bilingualDisplayName(code, code)}"
            code to label
        }
    }
    val featuredQuickCategories = remember {
        val core = listOf(
            "All" to "",
            "Sports" to "Sports TV",
            "News" to "Live News",
            "Entertainment" to "Entertainment TV",
            "Music" to "Music TV",
            "Kids" to "Kids"
        )
        val extra = ExplorerCatalogSpecs.requested20Categories
            .map { it.displayName }
            .filter { name -> core.none { it.second.equals(name, ignoreCase = true) || it.first.equals(name, ignoreCase = true) } }
            .map { it to it }
        core + extra
    }

    val activeCountryLabel = remember(state.filter.cleanCountryCode, countries) {
        val cc = state.filter.cleanCountryCode
        if (cc.isEmpty()) "Worldwide"
        else countries.firstOrNull { it.code.equals(cc, ignoreCase = true) }?.let { "${it.flagEmoji} ${it.bilingualDisplayName()}" }
            ?: "${com.example.data.seed.WorldCountriesCatalog.isoToFlagEmoji(cc)} ${com.example.data.seed.WorldCountriesCatalog.bilingualDisplayName(cc, cc)}"
    }
    val activeCategoryLabel = state.filter.cleanCategory.ifEmpty { "All Categories" }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "IPTV Live TV",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (state.totalServerRecords > 0L) {
                                "Loaded ${state.loadedCount} / ${state.totalServerRecords} live channels"
                            } else {
                                "Loaded ${state.loadedCount} live channels"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = ElectricBlueBright
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("explorer_back_button")) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back)
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { showM3uDialog = true }, modifier = Modifier.testTag("iptv_m3u_top_button")) {
                        Icon(Icons.AutoMirrored.Filled.PlaylistAdd, contentDescription = "Import M3U Playlist", tint = ElectricBlueBright)
                    }
                    IconButton(onClick = { showXtreamDialog = true }, modifier = Modifier.testTag("iptv_xtream_top_button")) {
                        Icon(Icons.Filled.Key, contentDescription = "Xtream Codes Login", tint = LivePulseRed)
                    }
                    IconButton(onClick = onRefresh, modifier = Modifier.testTag("explorer_refresh_button")) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Refresh live channels")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        }
    ) { innerPadding ->
        PullToRefreshBox(
            isRefreshing = state.isRefreshing,
            onRefresh = onRefresh,
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(innerPadding)
                .testTag("global_explorer_screen")
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("explorer_list"),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Live TV Channel Search
                item {
                    OutlinedTextField(
                        value = searchText,
                        onValueChange = { next ->
                            searchText = next
                            onUpdateFilter(state.filter.copy(nameQuery = next), state.pageSize)
                        },
                        placeholder = { Text("Search Live TV channels, country, or category...") },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = ElectricBlueBright) },
                        trailingIcon = {
                            if (searchText.isNotEmpty()) {
                                IconButton(onClick = {
                                    searchText = ""
                                    onUpdateFilter(state.filter.copy(nameQuery = ""), state.pageSize)
                                }) {
                                    Icon(Icons.Filled.Close, contentDescription = "Clear live channel search")
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("iptv_live_search_input")
                    )
                }

                // M3U / M3U8 & Xtream Codes Provider Actions
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = { showM3uDialog = true },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, ElectricBlue.copy(alpha = 0.6f)),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("iptv_m3u_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.PlaylistAdd, contentDescription = null, tint = ElectricBlueBright, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("M3U / M3U8", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Button(
                            onClick = { showXtreamDialog = true },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = LivePulseRed),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("iptv_xtream_button")
                        ) {
                            Icon(Icons.Filled.Key, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Xtream Login", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    if (isImportingPlaylist || customChannelsCount > 0) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = if (isImportingPlaylist) "Connecting provider / parsing playlist..." else "$customChannelsCount custom M3U / Xtream channels active",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = EmeraldOnline,
                                    modifier = Modifier.weight(1f)
                                )
                                if (customChannelsCount > 0 && !isImportingPlaylist) {
                                    TextButton(onClick = onClearCustomPlaylists) {
                                        Icon(Icons.Filled.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp), tint = LivePulseRed)
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Clear", color = LivePulseRed)
                                    }
                                }
                            }
                        }
                    }
                }

                // Favorite Live Channels Strip (inside IPTV Live TV)
                if (favoriteChannels.isNotEmpty()) {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            SectionHeader(title = "Favorite Live Channels (${favoriteChannels.size})")
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                items(favoriteChannels.take(20), key = { "iptv_fav_${it.id}" }) { ch ->
                                    CompactChannelTile(channel = ch, onPlay = onPlayChannel)
                                }
                            }
                        }
                    }
                }

                // Recently Watched Live Channels Strip
                if (recentChannels.isNotEmpty()) {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            SectionHeader(title = "Recently Watched Live TV (${recentChannels.size})")
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                items(recentChannels.take(20), key = { "iptv_rec_${it.id}" }) { ch ->
                                    CompactChannelTile(channel = ch, onPlay = onPlayChannel)
                                }
                            }
                        }
                    }
                }

                // Summary Telemetry Banner
                item {
                    Card(
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        border = BorderStroke(
                            1.dp,
                            if (state.fromServer) EmeraldOnline.copy(alpha = 0.55f) else ElectricBlue.copy(alpha = 0.45f)
                        )
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = if (state.fromServer) Icons.Filled.CloudDone else Icons.Filled.Storage,
                                        contentDescription = null,
                                        tint = if (state.fromServer) EmeraldOnline else ElectricBlueBright,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = if (state.fromServer) "LIVE CLOUD PAGINATION" else "LOCAL & CUSTOM PLAYLIST",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = if (state.fromServer) EmeraldOnline else ElectricBlueBright
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    listOf(ExplorerCatalogSpecs.DEFAULT_PAGE_SIZE, ExplorerCatalogSpecs.LARGE_PAGE_SIZE).forEach { sz ->
                                        val selected = state.pageSize == sz
                                        Surface(
                                            onClick = {
                                                if (!selected) onUpdateFilter(state.filter, sz)
                                            },
                                            shape = RoundedCornerShape(50),
                                            color = if (selected) ElectricBlue else MaterialTheme.colorScheme.surfaceContainerHigh,
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .testTag("explorer_page_size_$sz")
                                        ) {
                                            Text(
                                                text = "$sz/pg",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (selected) CrispWhite else MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                            )
                                        }
                                    }
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                ExplorerMiniMetric("Directory", if (state.totalServerRecords > 0L) "${state.totalServerRecords}" else "${state.loadedCount}", ElectricBlueBright, Modifier.weight(1f))
                                ExplorerMiniMetric("Loaded", "${state.loadedCount}", EmeraldOnline, Modifier.weight(1f))
                                ExplorerMiniMetric("Country", activeCountryLabel, SoftPurple, Modifier.weight(1f))
                            }
                            Text(
                                text = "Category: $activeCategoryLabel • Status: ${state.filter.statusFilter.shortLabel}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            state.clientRefinementNote?.let { note ->
                                Text(
                                    text = "Query Note: $note",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ElectricBlueBright
                                )
                            }
                        }
                    }
                }

                // Country Quick Picker
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(quickCountries, key = { "exp_cc_${it.first}" }) { (code, label) ->
                            val target = if (code == "ALL") "" else code
                            val selected = state.filter.cleanCountryCode == target
                            Surface(
                                onClick = { onUpdateFilter(state.filter.copy(countryCode = target), state.pageSize) },
                                shape = RoundedCornerShape(50),
                                color = if (selected) SoftPurple else MaterialTheme.colorScheme.surfaceContainer,
                                border = BorderStroke(1.dp, if (selected) SoftPurple else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("explorer_country_$code")
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (selected) CrispWhite else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                )
                            }
                        }
                    }
                }

                // Categories (Sports, News, Entertainment, Music, Kids + all 20 Categories)
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(featuredQuickCategories, key = { "exp_cat_${it.first}" }) { (label, filterVal) ->
                            val selected = (filterVal.isEmpty() && state.filter.cleanCategory.isEmpty()) ||
                                (filterVal.isNotEmpty() && state.filter.cleanCategory.equals(filterVal, ignoreCase = true))
                            Surface(
                                onClick = { onUpdateFilter(state.filter.copy(category = filterVal), state.pageSize) },
                                shape = RoundedCornerShape(50),
                                color = if (selected) ElectricBlue else MaterialTheme.colorScheme.surfaceContainer,
                                border = BorderStroke(1.dp, if (selected) ElectricBlue else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("explorer_cat_${label.lowercase().replace(' ', '_')}")
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (selected) CrispWhite else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                )
                            }
                        }
                    }
                }

                // Stream Verification Status Filters
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(ChannelStatusFilter.entries, key = { "exp_st_${it.key}" }) { st ->
                            val selected = state.filter.statusFilter == st
                            val accent = statusAccent(st)
                            Surface(
                                onClick = { onUpdateFilter(state.filter.copy(statusFilter = st), state.pageSize) },
                                shape = RoundedCornerShape(50),
                                color = if (selected) accent else MaterialTheme.colorScheme.surfaceContainer,
                                border = BorderStroke(1.dp, if (selected) accent else accent.copy(alpha = 0.45f)),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("explorer_status_${st.key}")
                            ) {
                                Text(
                                    text = st.shortLabel,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (selected) CrispWhite else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                )
                            }
                        }
                    }
                }

                // Error Banner with Retry
                state.errorMessage?.let { err ->
                    item {
                        Card(
                            shape = MaterialTheme.shapes.medium,
                            colors = CardDefaults.cardColors(containerColor = LivePulseRed.copy(alpha = 0.14f)),
                            border = BorderStroke(1.dp, LivePulseRed.copy(alpha = 0.6f))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = err,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f)
                                )
                                Button(
                                    onClick = if (state.items.isEmpty()) onRefresh else onLoadNextPage,
                                    colors = ButtonDefaults.buttonColors(containerColor = LivePulseRed),
                                    modifier = Modifier.testTag("explorer_retry_button")
                                ) {
                                    Text("Retry")
                                }
                            }
                        }
                    }
                }

                // Channel Feed
                if (state.isLoadingInitial && state.items.isEmpty()) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 48.dp)
                                .testTag("explorer_loading"),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                CircularProgressIndicator(color = ElectricBlue)
                                Text(
                                    text = "Loading Live TV (${state.pageSize} channels)...",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else if (state.items.isEmpty() && state.errorMessage == null) {
                    item {
                        EmptyStateView(
                            title = "No Live Channels Match Filters",
                            subtitle = "Try resetting Country, Category, or Search — or import your M3U / Xtream playlist.",
                            actionLabel = "Reset Filters",
                            onAction = {
                                searchText = ""
                                onUpdateFilter(ChannelExplorerFilter(), state.pageSize)
                            }
                        )
                    }
                } else {
                    items(state.items, key = { "exp_${it.id}" }, contentType = { "channel_card" }) { channel ->
                        ChannelCard(
                            channel = channel,
                            isFavorite = channel.id in favoriteIds,
                            onPlay = onPlayChannel,
                            onToggleFavorite = onToggleFavorite
                        )
                    }

                    item {
                        when {
                            state.isLoadingMore -> {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 16.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        CircularProgressIndicator(
                                            color = ElectricBlue,
                                            modifier = Modifier.size(20.dp),
                                            strokeWidth = 2.dp
                                        )
                                        Text(
                                            text = "Loading next ${state.pageSize} channels...",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                            state.hasMore -> {
                                OutlinedButton(
                                    onClick = onLoadNextPage,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("explorer_load_more_button")
                                ) {
                                    Text("Load More (+${state.pageSize})")
                                }
                            }
                            else -> {
                                Text(
                                    text = "End of list • ${state.loadedCount} live channels shown",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 12.dp)
                                )
                            }
                        }
                    }
                }

                item { Spacer(modifier = Modifier.height(16.dp)) }
            }
        }
    }

    if (showM3uDialog) {
        var m3uInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showM3uDialog = false },
            title = { Text("Import M3U / M3U8 Playlist", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Paste an HTTPS .m3u / .m3u8 URL or raw #EXTM3U playlist content.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = m3uInput,
                        onValueChange = { m3uInput = it },
                        label = { Text("M3U URL or #EXTM3U text") },
                        minLines = 3,
                        maxLines = 6,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("m3u_input_field")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onImportM3u(m3uInput)
                        showM3uDialog = false
                    },
                    enabled = m3uInput.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue)
                ) {
                    Text("Import Playlist")
                }
            },
            dismissButton = {
                TextButton(onClick = { showM3uDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showXtreamDialog) {
        var serverUrl by remember(savedXtreamInfo) { mutableStateOf(savedXtreamInfo.first) }
        var username by remember(savedXtreamInfo) { mutableStateOf(savedXtreamInfo.second) }
        var password by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showXtreamDialog = false },
            title = { Text("Xtream Codes Provider Login", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Connect an authorized Xtream Codes server to stream its Live TV channels.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = serverUrl,
                        onValueChange = { serverUrl = it },
                        label = { Text("Server URL (e.g., https://portal.example.com:8080)") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("xtream_server_input")
                    )
                    OutlinedTextField(
                        value = username,
                        onValueChange = { username = it },
                        label = { Text("Username") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("xtream_username_input")
                    )
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text("Password") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("xtream_password_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onConnectXtream(serverUrl, username, password)
                        showXtreamDialog = false
                    },
                    enabled = serverUrl.isNotBlank() && username.isNotBlank() && password.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = LivePulseRed),
                    modifier = Modifier.testTag("xtream_connect_confirm_button")
                ) {
                    Text("Connect")
                }
            },
            dismissButton = {
                TextButton(onClick = { showXtreamDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun ExplorerMiniMetric(
    label: String,
    value: String,
    accent: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = accent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
    }
}

private fun statusAccent(filter: ChannelStatusFilter): androidx.compose.ui.graphics.Color = when (filter) {
    ChannelStatusFilter.ALL -> ElectricBlue
    ChannelStatusFilter.VERIFIED_WORKING -> EmeraldOnline
    ChannelStatusFilter.METADATA_ONLY -> ElectricBlueBright
    ChannelStatusFilter.PENDING_VERIFICATION -> SoftPurple
    ChannelStatusFilter.AUTHORIZATION_REQUIRED -> ElectricBlueBright
    ChannelStatusFilter.GEO_RESTRICTED -> SoftPurple
    ChannelStatusFilter.BROKEN_UNAVAILABLE -> LivePulseRed
    ChannelStatusFilter.OFFICIAL_YOUTUBE_LIVE -> ElectricBlueBright
    ChannelStatusFilter.VOD_OFFLINE -> SoftPurple
}
