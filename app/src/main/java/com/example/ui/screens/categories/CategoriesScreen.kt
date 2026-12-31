package com.example.ui.screens.categories

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.local.LocalCatalogStats
import com.example.data.model.Category
import com.example.data.model.Channel
import com.example.data.repository.ExplorerCatalogSpecs
import com.example.ui.components.CategoryTile
import com.example.ui.strings.AppLanguage
import com.example.ui.strings.LocalizedText

@Composable
fun CategoriesScreen(
    strings: LocalizedText,
    language: AppLanguage,
    categories: List<Category>,
    channels: List<Channel>,
    onSelectCategory: (String) -> Unit,
    globalServerTotal: Long = 0L,
    onOpenExplorer: (() -> Unit)? = null,
    localCatalogStats: LocalCatalogStats? = null
) {
    val dbSeededStats = localCatalogStats?.takeIf { it.isSeeded }
    val categoryCounts = remember(channels, dbSeededStats) {
        val loadedCounts = channels.groupingBy { it.category.lowercase() }.eachCount()
        val dbCounts = dbSeededStats?.categoryCounts
        if (dbCounts.isNullOrEmpty()) loadedCounts
        else loadedCounts.toMutableMap().apply {
            dbCounts.forEach { (k, v) -> put(k, maxOf(get(k) ?: 0, v)) }
        }
    }
    val displayCategories = remember(categories) {
        val merged = LinkedHashMap<String, Category>()
        ExplorerCatalogSpecs.requested20Categories.forEachIndexed { idx, spec ->
            val key = spec.displayName.lowercase()
            merged[key] = Category(
                id = "req_${key.replace(' ', '_')}",
                name = spec.displayName,
                bengaliName = spec.bengaliName,
                iconKey = spec.iconKey,
                accentHex = spec.accentHex,
                status = "active",
                displayOrder = (idx + 1).toLong()
            )
        }
        categories.forEach { cat ->
            val key = cat.name.lowercase()
            if (!merged.containsKey(key)) {
                merged[key] = cat
            }
        }
        merged.values.toList()
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("categories_screen")
    ) {
        val columns = if (maxWidth >= 600.dp) 3 else 2

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("categories_list"),
            contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                val liveCount = maxOf(
                    remember(channels) { channels.count { it.isLivePlayable } }.toLong(),
                    dbSeededStats?.availablePlayableChannels ?: 0L
                )
                val effectiveTotal = maxOf(globalServerTotal, dbSeededStats?.totalChannels ?: 0L, channels.size.toLong())
                val totalLabel = if (effectiveTotal > channels.size) "$effectiveTotal Database" else "${channels.size} Loaded"
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = strings.allCategories,
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "${displayCategories.size} Categories • $liveCount Playable / $totalLabel",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (onOpenExplorer != null) {
                        OutlinedButton(
                            onClick = onOpenExplorer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("categories_open_global_explorer")
                        ) {
                            Text("Explore Worldwide Catalog (Pagination)")
                        }
                    }
                }
            }

            val rows = displayCategories.chunked(columns)
            items(rows.size) { rowIdx ->
                val rowItems = rows[rowIdx]
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    rowItems.forEach { cat ->
                        val spec = ExplorerCatalogSpecs.findCategorySpec(cat.name)
                        val count = if (spec != null && spec.usesKeywordRefinement) {
                            val localRefined = channels.count { ch ->
                                val directOk = spec.matchAllCategoriesWhenKeywordRefined && (
                                    ch.category.equals(spec.firestoreCategory, true) ||
                                        ch.category.equals(spec.displayName, true)
                                    )
                                val parentOk = ch.category.equals(spec.firestoreCategory, true) ||
                                    ch.category.equals(spec.displayName, true) ||
                                    spec.alternateCategories.any { ch.category.equals(it, true) }
                                val hay = "${ch.name} ${ch.description} ${ch.category}".lowercase()
                                directOk || (parentOk && spec.keywordRefinements.any { hay.contains(it) })
                            }
                            if (spec.matchAllCategoriesWhenKeywordRefined) {
                                maxOf(
                                    localRefined,
                                    categoryCounts[spec.firestoreCategory.lowercase()] ?: 0,
                                    categoryCounts[spec.displayName.lowercase()] ?: 0
                                )
                            } else {
                                maxOf(localRefined, categoryCounts[spec.displayName.lowercase()] ?: 0)
                            }
                        } else if (spec != null) {
                            val combinedDb = spec.allNormalizedCategories
                                .distinctBy { it.lowercase() }
                                .sumOf { categoryCounts[it.lowercase()] ?: 0 }
                            maxOf(combinedDb, categoryCounts[cat.name.lowercase()] ?: 0)
                        } else {
                            categoryCounts[cat.name.lowercase()] ?: 0
                        }
                        CategoryTile(
                            category = cat,
                            channelCount = count,
                            useBengali = language == AppLanguage.BN,
                            onClick = { onSelectCategory(cat.name) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    repeat(columns - rowItems.size) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(12.dp)) }
        }
    }
}
