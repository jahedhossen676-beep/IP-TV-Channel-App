package com.example.ui.screens.countries

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.LaunchedEffect
import com.example.data.local.LocalCatalogStats
import com.example.data.model.Channel
import com.example.data.model.Country
import com.example.data.repository.CountryChannelStats
import com.example.ui.components.CountryCard
import com.example.ui.components.EmptyStateView
import com.example.ui.components.SectionHeader
import com.example.ui.strings.LocalizedText
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.SoftPurple
import androidx.compose.material3.OutlinedButton

@Composable
fun CountriesScreen(
    strings: LocalizedText,
    countries: List<Country>,
    channels: List<Channel>,
    onSelectCountry: (String) -> Unit,
    countryStatsMap: Map<String, CountryChannelStats> = emptyMap(),
    globalServerTotal: Long = 0L,
    onCountryVisible: (String) -> Unit = {},
    onOpenExplorer: (() -> Unit)? = null,
    localCatalogStats: LocalCatalogStats? = null
) {
    var query by rememberSaveable { mutableStateOf("") }
    var selectedRegion by rememberSaveable { mutableStateOf("All") }
    var onlyWithChannels by rememberSaveable { mutableStateOf(false) }

    val regions = remember(countries) {
        listOf("All") + countries.map { it.region }.filter { it.isNotBlank() }.distinct()
    }
    val statsMaps = remember(channels) {
        val live = HashMap<String, Int>(64)
        val pending = HashMap<String, Int>(64)
        val verified = HashMap<String, Long>(64)
        val pendingVerify = HashMap<String, Long>(64)
        val metaOnly = HashMap<String, Long>(64)
        var totalLive = 0
        for (ch in channels) {
            val code = ch.countryCode.uppercase()
            if (ch.isLivePlayable) {
                totalLive++
                live[code] = (live[code] ?: 0) + 1
            } else {
                pending[code] = (pending[code] ?: 0) + 1
            }
            when (ch.advancedStatusLabel()) {
                "VERIFIED WORKING" -> verified[code] = (verified[code] ?: 0L) + 1L
                "PENDING VERIFICATION" -> pendingVerify[code] = (pendingVerify[code] ?: 0L) + 1L
                "METADATA ONLY" -> metaOnly[code] = (metaOnly[code] ?: 0L) + 1L
            }
        }
        arrayOf(live, pending, totalLive, verified, pendingVerify, metaOnly)
    }
    @Suppress("UNCHECKED_CAST")
    val liveCounts = statsMaps[0] as Map<String, Int>
    @Suppress("UNCHECKED_CAST")
    val pendingCounts = statsMaps[1] as Map<String, Int>
    val totalLiveCount = statsMaps[2] as Int
    @Suppress("UNCHECKED_CAST")
    val verifiedCounts = statsMaps[3] as Map<String, Long>
    @Suppress("UNCHECKED_CAST")
    val pendingVerifyCounts = statsMaps[4] as Map<String, Long>
    @Suppress("UNCHECKED_CAST")
    val metaOnlyCounts = statsMaps[5] as Map<String, Long>
    val dbSeededStats = localCatalogStats?.takeIf { it.isSeeded }
    val filteredCountries = remember(countries, query, selectedRegion, onlyWithChannels, liveCounts, pendingCounts, dbSeededStats) {
        countries.filter { c ->
            val code = c.code.uppercase()
            val dbRow = dbSeededStats?.countryStats?.get(code)
            val hasAny = ((dbRow?.totalCount ?: 0L) > 0L) || ((liveCounts[code] ?: 0) + (pendingCounts[code] ?: 0) > 0)
            val matchesChannelFilter = !onlyWithChannels || hasAny
            val matchesRegion = selectedRegion == "All" || c.region.equals(selectedRegion, ignoreCase = true)
            val matchesQuery = query.isBlank() ||
                c.name.contains(query, ignoreCase = true) ||
                c.effectiveBengaliName().contains(query, ignoreCase = true) ||
                c.nativeName.contains(query, ignoreCase = true) ||
                c.code.contains(query, ignoreCase = true) ||
                c.region.contains(query, ignoreCase = true)
            matchesChannelFilter && matchesRegion && matchesQuery
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("countries_screen"),
        contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            val effectiveTotal = maxOf(globalServerTotal, dbSeededStats?.totalChannels ?: 0L, channels.size.toLong())
            val totalDisplay = if (effectiveTotal > channels.size) "$effectiveTotal Database" else "${channels.size} Loaded"
            val totalLive = maxOf(totalLiveCount.toLong(), dbSeededStats?.availablePlayableChannels ?: 0L)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "${strings.navCountries} (${countries.size})",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "$totalDisplay • $totalLive Playable",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (onOpenExplorer != null) {
                    OutlinedButton(
                        onClick = onOpenExplorer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("countries_open_global_explorer")
                    ) {
                        Text("Explore All Channels (Server Pagination)")
                    }
                }
            }
        }

        item {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("countries_search_input"),
                placeholder = { Text("Search all ${countries.size} countries (EN / বাংলা / ISO)...") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Filled.Close, contentDescription = "Clear search")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp)
            )
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(
                    onClick = { onlyWithChannels = false },
                    shape = RoundedCornerShape(50),
                    color = if (!onlyWithChannels) SoftPurple else MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(
                        1.dp,
                        if (!onlyWithChannels) SoftPurple else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                    ),
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Text(
                        text = "All Nations (${countries.size})",
                        style = MaterialTheme.typography.labelLarge,
                        color = if (!onlyWithChannels) MaterialTheme.colorScheme.onSecondary else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                    )
                }
                Surface(
                    onClick = { onlyWithChannels = true },
                    shape = RoundedCornerShape(50),
                    color = if (onlyWithChannels) SoftPurple else MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(
                        1.dp,
                        if (onlyWithChannels) SoftPurple else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                    ),
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Text(
                        text = "With Channels",
                        style = MaterialTheme.typography.labelLarge,
                        color = if (onlyWithChannels) MaterialTheme.colorScheme.onSecondary else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                    )
                }
            }
        }

        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(regions) { region ->
                    val selected = region == selectedRegion
                    Surface(
                        onClick = { selectedRegion = region },
                        shape = RoundedCornerShape(50),
                        color = if (selected) ElectricBlue else MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(
                            1.dp,
                            if (selected) ElectricBlue else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                        ),
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Text(
                            text = region,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                        )
                    }
                }
            }
        }

        // Special hubs for Bangladesh & India
        val specials = filteredCountries.filter { it.specialSection }
        if (specials.isNotEmpty() && query.isBlank()) {
            item {
                SectionHeader(title = "Featured Country Hubs")
            }
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    specials.forEach { country ->
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clickable { onSelectCountry(country.code) },
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(1.5.dp, ElectricBlue.copy(alpha = 0.65f))
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(text = country.flagEmoji, style = MaterialTheme.typography.headlineMedium)
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = ElectricBlue.copy(alpha = 0.16f)
                                    ) {
                                        Text(
                                            text = country.code.uppercase(),
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = ElectricBlue,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = country.bilingualDisplayName(),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (country.code == "IN") "Multi-Language Hub" else "বিশেষ বিভাগ",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ElectricBlue,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        item {
            SectionHeader(title = "Countries (${filteredCountries.size})")
        }

        if (filteredCountries.isEmpty()) {
            item {
                EmptyStateView(
                    title = "No Countries Match \"$query\"",
                    subtitle = "Try another country name or reset your filters."
                )
            }
        } else {
            items(filteredCountries, key = { it.code }, contentType = { "country_card" }) { country ->
                val code = country.code.uppercase()
                val srvStats = countryStatsMap[code]?.takeIf { it.fromServerAggregation }
                val dbRow = dbSeededStats?.countryStats?.get(code)
                LaunchedEffect(code) {
                    if (srvStats == null && dbRow == null && (country.specialSection || country.popular)) {
                        onCountryVisible(code)
                    }
                }
                val cardLiveCount = maxOf(liveCounts[code] ?: 0, dbRow?.livePlayableCount?.toInt() ?: 0)
                val dbPendingOrNonLive = if (dbRow != null) (dbRow.totalCount - dbRow.livePlayableCount).coerceAtLeast(0L).toInt() else 0
                val cardPendingCount = maxOf(pendingCounts[code] ?: 0, dbPendingOrNonLive)
                val bestTotal = maxOf(
                    srvStats?.totalCount ?: 0L,
                    dbRow?.totalCount ?: 0L,
                    (cardLiveCount + cardPendingCount).toLong()
                ).takeIf { it > 0L }
                CountryCard(
                    country = country,
                    channelCount = cardLiveCount,
                    pendingCount = cardPendingCount,
                    verifiedWorkingCount = srvStats?.verifiedWorkingCount ?: dbRow?.verifiedWorkingCount ?: (verifiedCounts[code] ?: 0L),
                    pendingVerificationCount = srvStats?.pendingVerificationCount ?: dbRow?.pendingVerificationCount ?: (pendingVerifyCounts[code] ?: 0L),
                    metadataOnlyCount = srvStats?.metadataOnlyCount ?: dbRow?.metadataOnlyCount ?: (metaOnlyCounts[code] ?: 0L),
                    serverTotalCount = bestTotal,
                    channelsLabel = strings.channelsCountLabel,
                    onClick = { onSelectCountry(country.code) }
                )
            }
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }
    }
}
