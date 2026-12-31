package com.example.ui.screens.categories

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.Alignment
import com.example.data.model.Channel
import com.example.data.repository.ChannelExplorerFilter
import com.example.data.repository.ChannelExplorerUiState
import com.example.data.repository.ChannelStatusFilter
import com.example.data.repository.ExplorerCatalogSpecs
import com.example.data.seed.WorldCountriesCatalog
import com.example.ui.components.ChannelCard
import com.example.ui.components.EmptyStateView
import com.example.ui.components.SectionHeader
import com.example.ui.strings.LocalizedText
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.LivePulseRed
import com.example.ui.theme.SoftPurple

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategoryDetailScreen(
    categoryName: String,
    strings: LocalizedText,
    allChannels: List<Channel>,
    favoriteIds: Set<String>,
    isAdmin: Boolean,
    onBack: () -> Unit,
    onPlayChannel: (Channel) -> Unit,
    onToggleFavorite: (Channel) -> Unit,
    onOpenAdmin: () -> Unit,
    explorerState: ChannelExplorerUiState? = null,
    onLoadCategory: ((String, ChannelExplorerFilter) -> Unit)? = null,
    onLoadNextPage: (() -> Unit)? = null,
    onRefresh: (() -> Unit)? = null,
    fullCountriesChoice: List<String> = emptyList(),
    fullLanguagesChoice: List<String> = emptyList()
) {
    val remoteState = explorerState
    val useRemotePaging = remoteState != null && onLoadCategory != null
    val catSpec = remember(categoryName) { ExplorerCatalogSpecs.findCategorySpec(categoryName) }
    val categoryChannels = remember(allChannels, remoteState, categoryName, catSpec) {
        if (remoteState != null && onLoadCategory != null && remoteState.filter.cleanCategory.equals(categoryName, ignoreCase = true) && remoteState.items.isNotEmpty()) {
            remoteState.items
        } else if (catSpec != null && catSpec.usesKeywordRefinement) {
            allChannels.filter { ch ->
                val directOk = catSpec.matchAllCategoriesWhenKeywordRefined && (
                    ch.category.equals(catSpec.firestoreCategory, true) ||
                        ch.category.equals(catSpec.displayName, true)
                    )
                val parentOk = ch.category.equals(catSpec.firestoreCategory, true) ||
                    ch.category.equals(catSpec.displayName, true) ||
                    catSpec.alternateCategories.any { ch.category.equals(it, true) }
                val hay = "${ch.name} ${ch.description} ${ch.category}".lowercase()
                directOk || (parentOk && catSpec.keywordRefinements.any { hay.contains(it) })
            }
        } else if (catSpec != null) {
            allChannels.filter { ch ->
                catSpec.allNormalizedCategories.any { ch.category.equals(it, true) } ||
                    ch.category.equals(categoryName, true)
            }
        } else {
            allChannels.filter { it.category.equals(categoryName, ignoreCase = true) }
        }
    }
    var selectedCountry by rememberSaveable(categoryName) { mutableStateOf("All") }
    var selectedLanguage by rememberSaveable(categoryName) { mutableStateOf("All") }
    var searchQuery by rememberSaveable(categoryName) { mutableStateOf("") }
    var selectedStrictStatusKey by rememberSaveable(categoryName) { mutableStateOf(ChannelStatusFilter.ALL.key) }

    val activeStrictStatus = remember(selectedStrictStatusKey) {
        ChannelStatusFilter.entries.firstOrNull { it.key == selectedStrictStatusKey } ?: ChannelStatusFilter.ALL
    }

    LaunchedEffect(categoryName, selectedCountry, selectedLanguage, searchQuery, activeStrictStatus) {
        if (onLoadCategory != null) {
            val cc = if (selectedCountry == "All") "" else {
                WorldCountriesCatalog.allCountries.firstOrNull {
                    it.name.equals(selectedCountry, true) ||
                        it.effectiveBengaliName().equals(selectedCountry, true) ||
                        it.code.equals(selectedCountry, true)
                }?.code ?: categoryChannels.firstOrNull {
                    it.countryName.equals(selectedCountry, true) || it.countryCode.equals(selectedCountry, true)
                }?.countryCode.orEmpty()
            }
            onLoadCategory(
                categoryName,
                ChannelExplorerFilter(
                    nameQuery = searchQuery,
                    countryCode = cc,
                    category = categoryName,
                    language = selectedLanguage,
                    statusFilter = activeStrictStatus
                )
            )
        }
    }

    val listState = rememberLazyListState()
    val shouldLoadMoreCloud by remember(
        explorerState?.items?.size,
        explorerState?.hasMore,
        explorerState?.isLoadingMore,
        explorerState?.isLoadingInitial
    ) {
        derivedStateOf {
            val st = explorerState ?: return@derivedStateOf false
            if (!st.hasMore || st.isLoadingMore || st.isLoadingInitial || st.items.isEmpty()) false
            else {
                val layoutInfo = listState.layoutInfo
                val lastVisible = layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
                val totalItems = layoutInfo.totalItemsCount
                totalItems > 0 && lastVisible >= (totalItems - 4).coerceAtLeast(0)
            }
        }
    }
    LaunchedEffect(shouldLoadMoreCloud) {
        if (shouldLoadMoreCloud) onLoadNextPage?.invoke()
    }

    val availableCountries = remember(categoryChannels, fullCountriesChoice) {
        val allNames = (fullCountriesChoice + categoryChannels.map { it.countryName })
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .sorted()
        listOf("All") + allNames
    }
    val availableLanguages = remember(categoryChannels, fullLanguagesChoice) {
        val allLangs = (fullLanguagesChoice + categoryChannels.map { it.language })
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .sorted()
        listOf("All") + allLangs
    }

    val filtered = remember(categoryChannels, selectedCountry, selectedLanguage, searchQuery, activeStrictStatus) {
        val selectedCountryCodes = if (selectedCountry == "All") emptySet() else {
            WorldCountriesCatalog.findCountryCodesMatchingQuery(selectedCountry)
        }
        val queryCountryCodes = if (searchQuery.isBlank()) emptySet() else {
            WorldCountriesCatalog.findCountryCodesMatchingQuery(searchQuery)
        }
        categoryChannels.filter { ch ->
            val matchCountry = selectedCountry == "All" ||
                ch.countryName.equals(selectedCountry, ignoreCase = true) ||
                ch.countryCode.equals(selectedCountry, ignoreCase = true) ||
                (selectedCountryCodes.isNotEmpty() && ch.countryCode.uppercase() in selectedCountryCodes)
            val matchLang = selectedLanguage == "All" || ch.language.equals(selectedLanguage, ignoreCase = true)
            val matchQuery = searchQuery.isBlank() ||
                ch.name.contains(searchQuery, ignoreCase = true) ||
                ch.language.contains(searchQuery, ignoreCase = true) ||
                ch.countryName.contains(searchQuery, ignoreCase = true) ||
                ch.countryCode.contains(searchQuery, ignoreCase = true) ||
                (queryCountryCodes.isNotEmpty() && ch.countryCode.uppercase() in queryCountryCodes)
            val matchStatus = activeStrictStatus.matches(ch)
            matchCountry && matchLang && matchStatus && matchQuery
        }
    }

    val liveChannels = remember(filtered) { filtered.filter { it.isLivePlayable } }
    val pendingChannels = remember(filtered) { filtered.filter { !it.isLivePlayable } }
    var visibleLiveCount by rememberSaveable(categoryName, selectedCountry, selectedLanguage, searchQuery, selectedStrictStatusKey) {
        mutableIntStateOf(60)
    }
    var visiblePendingCount by rememberSaveable(categoryName, selectedCountry, selectedLanguage, searchQuery, selectedStrictStatusKey) {
        mutableIntStateOf(60)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    val totalKnown = maxOf(remoteState?.totalServerRecords ?: 0L, categoryChannels.size.toLong())
                    Column {
                        Text(text = categoryName, style = MaterialTheme.typography.titleLarge)
                        if (totalKnown > 0L) {
                            Text(
                                text = if (totalKnown > categoryChannels.size) "$totalKnown Total • ${categoryChannels.size} Loaded" else "${categoryChannels.size} Channels",
                                style = MaterialTheme.typography.labelSmall,
                                color = ElectricBlue
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("category_detail_back")) {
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
        PullToRefreshBox(
            isRefreshing = explorerState?.isRefreshing == true,
            onRefresh = { onRefresh?.invoke() },
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(innerPadding)
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("category_detail_screen"),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
            if (useRemotePaging) {
                remoteState.clientRefinementNote?.let { note ->
                    item {
                        Text(
                            text = "Query Note: $note",
                            style = MaterialTheme.typography.labelSmall,
                            color = AmberWarning
                        )
                    }
                }
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(ChannelStatusFilter.entries, key = { "cat_st_${it.key}" }) { st ->
                            val selected = activeStrictStatus == st
                            Surface(
                                onClick = { selectedStrictStatusKey = st.key },
                                shape = RoundedCornerShape(50),
                                color = if (selected) ElectricBlue else MaterialTheme.colorScheme.surfaceContainer,
                                border = BorderStroke(1.dp, if (selected) ElectricBlue else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("category_status_${st.key}")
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
                if (remoteState.isLoadingInitial && categoryChannels.isEmpty()) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 20.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(color = ElectricBlue)
                        }
                    }
                }
            }
            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("Search $categoryName channels...") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Filled.Close, contentDescription = "Clear")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp)
                )
            }

            if (availableCountries.size > 1) {
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(availableCountries) { country ->
                            val selected = country == selectedCountry
                            Surface(
                                onClick = { selectedCountry = country },
                                shape = RoundedCornerShape(50),
                                color = if (selected) ElectricBlue else MaterialTheme.colorScheme.surfaceContainer,
                                border = BorderStroke(
                                    1.dp,
                                    if (selected) ElectricBlue else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                                ),
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Text(
                                    text = country,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                )
                            }
                        }
                    }
                }
            }

            if (availableLanguages.size > 2) {
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(availableLanguages) { lang ->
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
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                )
                            }
                        }
                    }
                }
            }

            if (filtered.isEmpty()) {
                item {
                    EmptyStateView(
                        title = strings.emptyChannelsTitle,
                        subtitle = strings.emptyChannelsSubtitle,
                        actionLabel = if (isAdmin) "Sync / Add in Admin" else null,
                        onAction = if (isAdmin) onOpenAdmin else null
                    )
                }
            } else {
                if (liveChannels.isNotEmpty()) {
                    item { SectionHeader(title = "Live Channels (${liveChannels.size})") }
                    items(liveChannels.take(visibleLiveCount), key = { "cat_live_${it.id}" }) { channel ->
                        ChannelCard(
                            channel = channel,
                            isFavorite = channel.id in favoriteIds,
                            onPlay = onPlayChannel,
                            onToggleFavorite = onToggleFavorite
                        )
                    }
                    if (visibleLiveCount < liveChannels.size) {
                        item {
                            val remaining = liveChannels.size - visibleLiveCount
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { visibleLiveCount = (visibleLiveCount + 60).coerceAtMost(liveChannels.size) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("category_load_more_live")
                                ) {
                                    Text("Load More (+${minOf(60, remaining)})")
                                }
                                OutlinedButton(
                                    onClick = { visibleLiveCount = liveChannels.size },
                                    modifier = Modifier.testTag("category_show_all_live")
                                ) {
                                    Text("Show All")
                                }
                            }
                        }
                    }
                }
                if (pendingChannels.isNotEmpty()) {
                    item { SectionHeader(title = "Unverified Channels — Awaiting Stream (${pendingChannels.size})") }
                    items(pendingChannels.take(visiblePendingCount), key = { "cat_pend_${it.id}" }) { channel ->
                        ChannelCard(
                            channel = channel,
                            isFavorite = false,
                            onPlay = onPlayChannel,
                            onToggleFavorite = {}
                        )
                    }
                    if (visiblePendingCount < pendingChannels.size) {
                        item {
                            val remaining = pendingChannels.size - visiblePendingCount
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { visiblePendingCount = (visiblePendingCount + 60).coerceAtMost(pendingChannels.size) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("category_load_more_pending")
                                ) {
                                    Text("Load More (+${minOf(60, remaining)})")
                                }
                                OutlinedButton(
                                    onClick = { visiblePendingCount = pendingChannels.size },
                                    modifier = Modifier.testTag("category_show_all_pending")
                                ) {
                                    Text("Show All")
                                }
                            }
                        }
                    }
                }
            }

            if (useRemotePaging && remoteState.hasMore) {
                item {
                    OutlinedButton(
                        enabled = !remoteState.isLoadingMore,
                        onClick = { onLoadNextPage?.invoke() },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("category_load_more_cloud_page")
                    ) {
                        Text(
                            if (remoteState.isLoadingMore) "Loading next page..."
                            else "Load More Channels (+${remoteState.pageSize})"
                        )
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(12.dp)) }
        }
        }
    }
}
