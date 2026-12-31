package com.example.ui.screens.countries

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.playback.BangladeshStreamDiagnostics
import com.example.playback.BdDiagnosticStatus
import com.example.playback.LivePlaybackStatus
import com.example.playback.PlaybackRuntimeState
import kotlinx.coroutines.launch
import com.example.data.model.Channel
import com.example.data.model.Country
import com.example.data.repository.ChannelExplorerFilter
import com.example.data.repository.ChannelExplorerUiState
import com.example.data.repository.ChannelStatusFilter
import com.example.data.repository.CountryChannelStats
import com.example.data.seed.CatalogSeeder
import com.example.data.seed.WorldCountriesCatalog
import com.example.ui.components.ChannelCard
import com.example.ui.components.CompactChannelTile
import com.example.ui.components.EmptyStateView
import com.example.ui.components.SectionHeader
import com.example.ui.strings.LocalizedText
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricBlueBright
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.LivePulseRed
import com.example.ui.theme.SoftPurple
import com.google.firebase.Timestamp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CountryDetailScreen(
    countryCode: String,
    strings: LocalizedText,
    countries: List<Country>,
    allChannels: List<Channel>,
    favoriteIds: Set<String>,
    isAdmin: Boolean,
    onBack: () -> Unit,
    onPlayChannel: (Channel) -> Unit,
    onToggleFavorite: (Channel) -> Unit,
    onOpenAdmin: () -> Unit,
    explorerState: ChannelExplorerUiState? = null,
    countryServerStats: CountryChannelStats? = null,
    onLoadCountry: ((String, ChannelExplorerFilter) -> Unit)? = null,
    onLoadNextPage: (() -> Unit)? = null,
    onRefresh: (() -> Unit)? = null,
    fullCategoriesChoice: List<String> = emptyList(),
    fullLanguagesChoice: List<String> = emptyList()
) {
    val country = remember(countries, countryCode) {
        countries.firstOrNull { it.code.equals(countryCode, ignoreCase = true) }
            ?: WorldCountriesCatalog.findByCode(countryCode)
            ?: Country(
                code = countryCode,
                name = countryCode,
                flagEmoji = WorldCountriesCatalog.isoToFlagEmoji(countryCode),
                region = "International"
            )
    }
    val remoteState = explorerState
    val useRemotePaging = remoteState != null && onLoadCountry != null
    val countryChannels = remember(allChannels, remoteState, countryCode) {
        val raw = if (remoteState != null && onLoadCountry != null && remoteState.filter.cleanCountryCode.equals(countryCode, ignoreCase = true) && remoteState.items.isNotEmpty()) {
            remoteState.items
        } else {
            allChannels.filter { it.countryCode.equals(countryCode, ignoreCase = true) }
        }
        // Eliminate legacy duplicate IDs (e.g. iptv_BTVChittagong_bd vs iptv_BTVChattogram_bd)
        val seenIds = HashSet<String>(raw.size)
        val seenNormKeys = HashSet<String>(raw.size)
        raw.filterNot { it.id == "iptv_BTVChittagong_bd" }.filter { ch ->
            if (!seenIds.add(ch.id)) return@filter false
            val normKey = CatalogSeeder.normalizedIdentityKey(ch)
            if (normKey.isNotEmpty() && !seenNormKeys.add(normKey)) return@filter false
            true
        }
    }
    val runtimeStatuses by PlaybackRuntimeState.channelRuntimeStatuses.collectAsStateWithLifecycle()
    val diagnosticResults by BangladeshStreamDiagnostics.results.collectAsStateWithLifecycle()
    val isDiagRunning by BangladeshStreamDiagnostics.isRunning.collectAsStateWithLifecycle()
    val diagProgress by BangladeshStreamDiagnostics.progress.collectAsStateWithLifecycle()
    val lastDiagSummary by BangladeshStreamDiagnostics.lastSummary.collectAsStateWithLifecycle()
    val diagScope = rememberCoroutineScope()

    var searchQuery by rememberSaveable(countryCode) { mutableStateOf("") }
    var selectedCategory by rememberSaveable(countryCode) { mutableStateOf("All") }
    var selectedLanguage by rememberSaveable(countryCode) { mutableStateOf("All") }
    var selectedStatus by rememberSaveable(countryCode) { mutableStateOf("All") }
    var selectedStrictStatus by rememberSaveable(countryCode) { mutableStateOf(ChannelStatusFilter.ALL.key) }
    var groupByLanguage by rememberSaveable(countryCode) { mutableStateOf(true) }

    val activeStrictStatus = remember(selectedStrictStatus) {
        ChannelStatusFilter.entries.firstOrNull { it.key == selectedStrictStatus } ?: ChannelStatusFilter.ALL
    }

    LaunchedEffect(countryCode, selectedCategory, selectedLanguage, activeStrictStatus, searchQuery) {
        if (onLoadCountry != null) {
            onLoadCountry(
                countryCode,
                ChannelExplorerFilter(
                    nameQuery = searchQuery,
                    countryCode = countryCode,
                    category = selectedCategory,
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
        if (shouldLoadMoreCloud) {
            onLoadNextPage?.invoke()
        }
    }

    val isIndia = country.code.equals("IN", ignoreCase = true)
    val isBangladesh = country.code.equals("BD", ignoreCase = true)

    val availableCategories = remember(countryChannels, isBangladesh, fullCategoriesChoice) {
        val dynamicCats = (fullCategoriesChoice + countryChannels.map { it.category })
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()
        val base = when {
            isBangladesh -> CatalogSeeder.bangladeshCategories
            dynamicCats.isNotEmpty() -> listOf("All") + dynamicCats
            else -> listOf("All") + CatalogSeeder.defaultCategories.take(10).map { it.name }
        }
        (base + dynamicCats).distinct()
    }

    val availableLanguages = remember(countryChannels, isIndia, fullLanguagesChoice) {
        val dynamicLangs = (fullLanguagesChoice + countryChannels.map { it.language })
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .sorted()
        if (isIndia) (CatalogSeeder.indiaLanguages + dynamicLangs).distinct()
        else (listOf("All") + dynamicLangs).distinct()
    }

    val workingTotal = remember(countryChannels) { countryChannels.count { it.isLivePlayable } }
    val confirmedPlayingTotal = remember(countryChannels, runtimeStatuses) {
        countryChannels.count { runtimeStatuses[it.id] == LivePlaybackStatus.PLAYING }
    }
    val authTotal = remember(countryChannels, runtimeStatuses, diagnosticResults) {
        countryChannels.count { ch ->
            val st = BangladeshStreamDiagnostics.resolveDirectoryStatus(ch, runtimeStatuses[ch.id], diagnosticResults[ch.id])
            st == BdDiagnosticStatus.AUTHORIZATION_REQUIRED || st == BdDiagnosticStatus.HTTP_403 || st == BdDiagnosticStatus.OFFICIAL_WEBSITE_AVAILABLE
        }
    }
    val unavailableTotal = remember(countryChannels, runtimeStatuses, diagnosticResults) {
        countryChannels.count { ch ->
            val st = BangladeshStreamDiagnostics.resolveDirectoryStatus(ch, runtimeStatuses[ch.id], diagnosticResults[ch.id])
            st == BdDiagnosticStatus.HTTP_404 || st == BdDiagnosticStatus.TEMPORARILY_UNAVAILABLE
        }
    }
    val unverifiedTotal = remember(countryChannels, runtimeStatuses, diagnosticResults) {
        countryChannels.count { ch ->
            !ch.isLivePlayable && BangladeshStreamDiagnostics.resolveDirectoryStatus(
                ch,
                runtimeStatuses[ch.id],
                diagnosticResults[ch.id]
            ) == BdDiagnosticStatus.UNVERIFIED
        }
    }

    val filteredChannels = remember(countryChannels, searchQuery, selectedCategory, selectedLanguage, selectedStatus, activeStrictStatus, runtimeStatuses, diagnosticResults) {
        countryChannels.filter { ch ->
            val matchCat = selectedCategory == "All" || ch.category.equals(selectedCategory, ignoreCase = true)
            val matchLang = selectedLanguage == "All" || ch.language.equals(selectedLanguage, ignoreCase = true)
            val resolved = BangladeshStreamDiagnostics.resolveDirectoryStatus(ch, runtimeStatuses[ch.id], diagnosticResults[ch.id])
            val matchStatus = when (selectedStatus) {
                "Working" -> ch.isLivePlayable || resolved == BdDiagnosticStatus.WORKING_LIVE
                "Auth" -> resolved == BdDiagnosticStatus.AUTHORIZATION_REQUIRED ||
                    resolved == BdDiagnosticStatus.HTTP_403 ||
                    resolved == BdDiagnosticStatus.OFFICIAL_WEBSITE_AVAILABLE ||
                    ch.isAuthRequired || ch.isHttp403
                "Offline" -> resolved == BdDiagnosticStatus.HTTP_404 ||
                    resolved == BdDiagnosticStatus.TEMPORARILY_UNAVAILABLE ||
                    ch.isHttp404 || ch.isTempUnavailable || ch.isInvalidUrl
                "Unverified" -> resolved == BdDiagnosticStatus.UNVERIFIED && !ch.isLivePlayable
                else -> true
            }
            val matchStrict = activeStrictStatus.matches(ch)
            val matchQuery = searchQuery.isBlank() ||
                ch.name.contains(searchQuery, ignoreCase = true) ||
                ch.category.contains(searchQuery, ignoreCase = true) ||
                ch.language.contains(searchQuery, ignoreCase = true) ||
                ch.networkType.contains(searchQuery, ignoreCase = true) ||
                ch.granularStatusLabel().contains(searchQuery, ignoreCase = true) ||
                ch.diagnosticStatusLabel(runtimeStatuses[ch.id]?.name).contains(searchQuery, ignoreCase = true) ||
                resolved.labelEn.contains(searchQuery, ignoreCase = true)
            matchCat && matchLang && matchStatus && matchStrict && matchQuery
        }.sortedWith(
            compareBy<Channel> { !(it.isLivePlayable || runtimeStatuses[it.id] == LivePlaybackStatus.PLAYING) }
                .thenBy { if (it.isAuthRequired || it.isHttp403) 0 else if (it.isHttp404 || it.isTempUnavailable) 1 else 2 }
                .thenBy { it.language.lowercase() }
                .thenBy { it.name.lowercase() }
        )
    }

    val liveFiltered = remember(filteredChannels, runtimeStatuses) {
        filteredChannels.filter { it.isLivePlayable || runtimeStatuses[it.id] == LivePlaybackStatus.PLAYING }
    }
    val pendingFiltered = remember(filteredChannels, runtimeStatuses) {
        filteredChannels.filter { !(it.isLivePlayable || runtimeStatuses[it.id] == LivePlaybackStatus.PLAYING) }
    }
    var visibleLiveCount by rememberSaveable(countryCode, searchQuery, selectedCategory, selectedLanguage, selectedStatus, selectedStrictStatus, groupByLanguage) {
        mutableIntStateOf(40)
    }
    var visiblePendingCount by rememberSaveable(countryCode, searchQuery, selectedCategory, selectedLanguage, selectedStatus, selectedStrictStatus) {
        mutableIntStateOf(40)
    }
    val shownLive = remember(liveFiltered, visibleLiveCount) { liveFiltered.take(visibleLiveCount) }
    val shownPending = remember(pendingFiltered, visiblePendingCount) { pendingFiltered.take(visiblePendingCount) }
    val liveByLanguage = remember(shownLive) {
        shownLive.groupBy { it.language.ifBlank { "Other" } }.toSortedMap()
    }

    val liveInCountry = remember(countryChannels) { countryChannels.filter { it.isLivePlayable } }
    val popularInCountry = remember(liveInCountry) {
        liveInCountry.filter { it.popular }.ifEmpty { liveInCountry.sortedByDescending { it.viewCount }.take(5) }
    }
    val recentInCountry = remember(liveInCountry) {
        liveInCountry.sortedByDescending { it.createdAt ?: Timestamp(0, 0) }.take(5)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(text = country.flagEmoji, style = MaterialTheme.typography.titleLarge)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = country.bilingualDisplayName(),
                                style = MaterialTheme.typography.titleLarge,
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                            )
                            Text(
                                text = buildString {
                                    if (country.code.isNotBlank()) append("${country.code.uppercase()} • ")
                                    val totalKnown = maxOf(
                                        countryServerStats?.totalCount ?: 0L,
                                        remoteState?.totalServerRecords ?: 0L,
                                        countryChannels.size.toLong()
                                    )
                                    if (totalKnown > countryChannels.size) {
                                        append("$totalKnown Total • ${countryChannels.size} Loaded")
                                    } else {
                                        append("${countryChannels.size} Channels")
                                    }
                                    append(" • $workingTotal Live")
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = ElectricBlueBright,
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("country_detail_back")) {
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
                    .testTag("country_detail_screen"),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
            // Country Header Card
            item {
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    border = BorderStroke(1.dp, ElectricBlue.copy(alpha = 0.45f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Text(text = country.flagEmoji, style = MaterialTheme.typography.displaySmall)
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = country.bilingualDisplayName(),
                                style = MaterialTheme.typography.titleLarge,
                                maxLines = 2,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                            )
                            Text(
                                text = buildString {
                                    if (country.code.isNotBlank()) append("${country.code.uppercase()} • ")
                                    when {
                                        isBangladesh -> append("বিশেষ বিভাগ • ")
                                        isIndia -> append("Multi-Language Hub • ")
                                        country.nativeName.isNotBlank() &&
                                            !country.nativeName.equals(country.name, ignoreCase = true) &&
                                            country.nativeName != country.effectiveBengaliName() ->
                                            append("${country.nativeName} • ")
                                    }
                                    append("${country.region} • $workingTotal Playable")
                                    if (confirmedPlayingTotal > 0) append(" ($confirmedPlayingTotal Live)")
                                    if (authTotal > 0) append(" • $authTotal Auth/Portal")
                                    if (unavailableTotal > 0) append(" • $unavailableTotal 404/Offline")
                                    if (unverifiedTotal > 0) append(" • $unverifiedTotal Unverified")
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = ElectricBlueBright,
                                maxLines = 2,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            if (isBangladesh) {
                item(key = "bd_auto_diagnostics_card") {
                    Card(
                        shape = MaterialTheme.shapes.medium,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        border = BorderStroke(1.dp, ElectricBlue.copy(alpha = 0.35f))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "বাংলাদেশ স্ট্রিম ডায়াগনস্টিকস",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "রেট-লিমিটেড ও ক্যাশড ডিপ (.ts) চেক • HTTP 200 দিয়ে মিথ্যা Working দেখায় না",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                OutlinedButton(
                                    enabled = !isDiagRunning && countryChannels.isNotEmpty(),
                                    onClick = {
                                        diagScope.launch {
                                            BangladeshStreamDiagnostics.runBatch(countryChannels)
                                        }
                                    },
                                    modifier = Modifier.testTag("bd_run_diagnostics_button")
                                ) {
                                    Text(if (isDiagRunning) "Checking..." else "Run Check")
                                }
                            }
                            if (isDiagRunning) {
                                val (done, total) = diagProgress
                                val frac = if (total > 0) done.toFloat() / total.toFloat() else 0f
                                LinearProgressIndicator(
                                    progress = { frac.coerceIn(0f, 1f) },
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Text(
                                    text = "যাচাই চলছে: $done / $total",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ElectricBlueBright
                                )
                            } else {
                                lastDiagSummary?.let { s ->
                                    Text(
                                        text = "শেষ যাচাই (${s.totalChecked}): TS=${s.deepSegmentVerified} • Live=${s.workingLiveCount} • Auth/403=${s.authRequiredCount + s.http403Count} • 404=${s.http404Count} • YT=${s.youtubeAvailableCount} • Portal=${s.officialWebsiteCount} • Temp=${s.tempUnavailableCount} • Unverified=${s.unverifiedCount} (Cache: ${s.fromCacheCount})",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (useRemotePaging) {
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(ChannelStatusFilter.entries, key = { "cd_st_${it.key}" }) { st ->
                            val selected = activeStrictStatus == st
                            Surface(
                                onClick = { selectedStrictStatus = st.key },
                                shape = RoundedCornerShape(50),
                                color = if (selected) ElectricBlue else MaterialTheme.colorScheme.surfaceContainer,
                                border = BorderStroke(1.dp, if (selected) ElectricBlue else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("country_strict_status_${st.key}")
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
                            colors = CardDefaults.cardColors(containerColor = LivePulseRed.copy(alpha = 0.14f)),
                            border = BorderStroke(1.dp, LivePulseRed.copy(alpha = 0.55f))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(err, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                                Button(
                                    onClick = { onRefresh?.invoke() },
                                    colors = ButtonDefaults.buttonColors(containerColor = LivePulseRed),
                                    modifier = Modifier.testTag("country_retry_cloud")
                                ) {
                                    Text("Retry")
                                }
                            }
                        }
                    }
                }
                if (remoteState.isLoadingInitial && countryChannels.isEmpty()) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 20.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(color = ElectricBlue, modifier = Modifier.size(22.dp))
                            Spacer(modifier = Modifier.size(10.dp))
                            Text("Loading ${country.name} from cloud...")
                        }
                    }
                }
            }

            if (countryChannels.size > workingTotal) {
                item {
                    val statusChoices = buildList {
                        add(Triple("All", "All (${countryChannels.size})", ElectricBlue))
                        add(Triple("Working", "Working ($workingTotal)", EmeraldOnline))
                        if (authTotal > 0) add(Triple("Auth", "Auth/403 ($authTotal)", AmberWarning))
                        if (unavailableTotal > 0) add(Triple("Offline", "404/Offline ($unavailableTotal)", LivePulseRed))
                        if (unverifiedTotal > 0) add(Triple("Unverified", "Unverified ($unverifiedTotal)", SoftPurple))
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(statusChoices, key = { it.first }) { (key, label, tint) ->
                            val selected = selectedStatus == key
                            Surface(
                                onClick = { selectedStatus = key },
                                shape = RoundedCornerShape(50),
                                color = if (selected) tint else MaterialTheme.colorScheme.surfaceContainer,
                                border = BorderStroke(1.dp, if (selected) tint else tint.copy(alpha = 0.45f)),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("country_status_chip_$key")
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Search inside country
            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("Search ${country.name} channels by name, language, or type...") },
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

            // Language Filter & Grouping Controls
            if (isIndia || availableLanguages.size > 1) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (isIndia) "Languages (ভাষা অনুযায়ী)" else "Channels by Language",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Surface(
                                onClick = { groupByLanguage = !groupByLanguage },
                                shape = RoundedCornerShape(50),
                                color = if (groupByLanguage) SoftPurple.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceContainer,
                                border = BorderStroke(
                                    1.dp,
                                    if (groupByLanguage) SoftPurple else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                                ),
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Translate,
                                        contentDescription = null,
                                        tint = SoftPurple,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = if (groupByLanguage) "Grouped" else "Flat List",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (groupByLanguage) SoftPurple else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(availableLanguages) { lang ->
                                val selected = lang.equals(selectedLanguage, ignoreCase = true)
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
            }

            // Category Filter Chips
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = if (isBangladesh) "Bangladesh Categories" else "Filter by Channel Type",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(availableCategories) { category ->
                            val selected = category.equals(selectedCategory, ignoreCase = true)
                            Surface(
                                onClick = { selectedCategory = category },
                                shape = RoundedCornerShape(50),
                                color = if (selected) ElectricBlue else MaterialTheme.colorScheme.surfaceContainer,
                                border = BorderStroke(
                                    1.dp,
                                    if (selected) ElectricBlue else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                                ),
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Text(
                                    text = category,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Popular & Newly Added Live Channels in Country
            if (liveInCountry.isNotEmpty() && searchQuery.isBlank() && selectedCategory == "All" && selectedLanguage == "All") {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        SectionHeader(title = "${strings.popularChannels} in ${country.name}")
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            items(popularInCountry, key = { "cpop_${it.id}" }) { ch ->
                                CompactChannelTile(channel = ch, onPlay = onPlayChannel)
                            }
                        }
                    }
                }
                if (recentInCountry.size > 1) {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            SectionHeader(title = strings.recentlyAdded)
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                items(recentInCountry, key = { "crec_${it.id}" }) { ch ->
                                    CompactChannelTile(channel = ch, onPlay = onPlayChannel)
                                }
                            }
                        }
                    }
                }
            }

            // Live Channels (Grouped by Language or Flat)
            if (liveFiltered.isNotEmpty()) {
                item {
                    SectionHeader(title = "Live Broadcasts (${liveFiltered.size})")
                }
                if (groupByLanguage && selectedLanguage == "All" && liveByLanguage.size > 1) {
                    liveByLanguage.forEach { (langName, langChannels) ->
                        item(key = "lang_hdr_$langName") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Translate,
                                    contentDescription = null,
                                    tint = EmeraldOnline,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "$langName (${langChannels.size})",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = EmeraldOnline
                                )
                            }
                        }
                        items(langChannels, key = { "live_${it.id}" }, contentType = { "channel_card" }) { channel ->
                            ChannelCard(
                                channel = channel,
                                isFavorite = channel.id in favoriteIds,
                                onPlay = onPlayChannel,
                                onToggleFavorite = onToggleFavorite
                            )
                        }
                    }
                } else {
                    items(shownLive, key = { "live_${it.id}" }, contentType = { "channel_card" }) { channel ->
                        ChannelCard(
                            channel = channel,
                            isFavorite = channel.id in favoriteIds,
                            onPlay = onPlayChannel,
                            onToggleFavorite = onToggleFavorite
                        )
                    }
                }
                if (visibleLiveCount < liveFiltered.size) {
                    item {
                        val remaining = liveFiltered.size - visibleLiveCount
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = { visibleLiveCount = (visibleLiveCount + 60).coerceAtMost(liveFiltered.size) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("country_load_more_live")
                            ) {
                                Text("Load More Live (+${minOf(60, remaining)})")
                            }
                            OutlinedButton(
                                onClick = { visibleLiveCount = liveFiltered.size },
                                modifier = Modifier.testTag("country_show_all_live")
                            ) {
                                Text("Show All (${liveFiltered.size})")
                            }
                        }
                    }
                }
            }

            // Verified Status & Directory Channels (No Fake Live Streams!)
            if (pendingFiltered.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        SectionHeader(title = "Channel Status & Directory (${pendingFiltered.size})")
                        Text(
                            text = "Honest live diagnostics per channel: Authorization Required, HTTP 404/403, Temporarily Unavailable, or Unverified (no fake stream URLs).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                items(shownPending, key = { "pend_${it.id}" }) { channel ->
                    ChannelCard(
                        channel = channel,
                        isFavorite = false,
                        onPlay = onPlayChannel,
                        onToggleFavorite = {}
                    )
                }
                if (visiblePendingCount < pendingFiltered.size) {
                    item {
                        val remaining = pendingFiltered.size - visiblePendingCount
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = { visiblePendingCount = (visiblePendingCount + 60).coerceAtMost(pendingFiltered.size) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("country_load_more_pending")
                            ) {
                                Text("Load More Directory (+${minOf(60, remaining)})")
                            }
                            OutlinedButton(
                                onClick = { visiblePendingCount = pendingFiltered.size },
                                modifier = Modifier.testTag("country_show_all_pending")
                            ) {
                                Text("Show All")
                            }
                        }
                    }
                }
            }

            if (filteredChannels.isEmpty()) {
                item {
                    EmptyStateView(
                        title = strings.emptyChannelsTitle,
                        subtitle = "No verified channels found for ${country.name} under this filter yet. Admins can auto-sync or add verified streams from the Admin Dashboard.",
                        actionLabel = if (isAdmin) "Sync / Add in Admin" else null,
                        onAction = if (isAdmin) onOpenAdmin else null
                    )
                }
            }

            if (useRemotePaging && remoteState.hasMore) {
                item {
                    OutlinedButton(
                        enabled = !remoteState.isLoadingMore,
                        onClick = { onLoadNextPage?.invoke() },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("country_load_more_cloud_page")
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
