package com.example.ui.screens.entertainment

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.CartoonCategories
import com.example.data.model.EntertainmentContentType
import com.example.data.model.MediaFilter
import com.example.data.model.MediaSortOption
import com.example.data.model.MovieCategories
import com.example.data.model.SupportedEntertainmentLanguages
import com.example.data.model.TvGenres
import com.example.ui.theme.LivePulseRed

private data class FilterCountryOption(val code: String, val label: String)

private val ADVANCED_FILTER_COUNTRIES = listOf(
    FilterCountryOption("ALL", "All Countries"),
    FilterCountryOption("BD", "Bangladesh"),
    FilterCountryOption("IN", "India"),
    FilterCountryOption("US", "United States"),
    FilterCountryOption("GB", "United Kingdom"),
    FilterCountryOption("KR", "South Korea"),
    FilterCountryOption("TR", "Turkey"),
    FilterCountryOption("JP", "Japan"),
    FilterCountryOption("PK", "Pakistan"),
    FilterCountryOption("CN", "China"),
    FilterCountryOption("FR", "France"),
    FilterCountryOption("CA", "Canada"),
    FilterCountryOption("AU", "Australia"),
    FilterCountryOption("DE", "Germany"),
    FilterCountryOption("ES", "Spain"),
    FilterCountryOption("IT", "Italy"),
    FilterCountryOption("TH", "Thailand"),
    FilterCountryOption("ID", "Indonesia"),
    FilterCountryOption("EG", "Egypt"),
    FilterCountryOption("BR", "Brazil"),
    FilterCountryOption("MX", "Mexico"),
    FilterCountryOption("SA", "Saudi Arabia"),
    FilterCountryOption("AE", "UAE")
)

private val QUICK_YEARS = listOf(2026, 2025, 2024, 2023, 2022, 2021, 2020, 2019, 2018)
private val RATING_THRESHOLDS = listOf(0.0 to "Any Rating", 6.0 to "6.0+", 7.0 to "7.0+", 8.0 to "8.0+", 9.0 to "9.0+")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdvancedMediaFilterSheet(
    contentType: EntertainmentContentType,
    currentFilter: MediaFilter,
    onDismiss: () -> Unit,
    onReset: () -> Unit,
    onApply: (MediaFilter) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var country by remember(currentFilter) { mutableStateOf(currentFilter.country) }
    var customCountry by remember(currentFilter) {
        mutableStateOf(
            if (currentFilter.country != "ALL" && ADVANCED_FILTER_COUNTRIES.none { it.code.equals(currentFilter.country, true) }) {
                currentFilter.country
            } else ""
        )
    }
    var genre by remember(currentFilter) { mutableStateOf(currentFilter.genre) }
    var language by remember(currentFilter) { mutableStateOf(currentFilter.language) }
    var yearText by remember(currentFilter) {
        mutableStateOf(if (currentFilter.releaseYear > 0) "${currentFilter.releaseYear}" else "")
    }
    var minRating by remember(currentFilter) { mutableDoubleStateOf(currentFilter.minRating) }
    var sortOption by remember(currentFilter) { mutableStateOf(currentFilter.sortOption) }

    val sectionGenres = remember(contentType) {
        when (contentType) {
            EntertainmentContentType.MOVIE -> listOf("ALL") + MovieCategories.all
            EntertainmentContentType.CARTOON, EntertainmentContentType.ANIME ->
                listOf("ALL", "Animation", "Kids", "Action", "Adventure", "Comedy", "Fantasy", "Sci-Fi", "Family")
            EntertainmentContentType.WEB_SERIES, EntertainmentContentType.SERIES ->
                listOf("ALL") + TvGenres.all
            else -> listOf("ALL") + MovieCategories.all
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        modifier = Modifier.testTag("advanced_media_filter_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Filled.Tune, contentDescription = null, tint = LivePulseRed)
                    Text(
                        text = "Filter & Sort ${contentType.label}",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = "Close filters")
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .testTag("filter_sheet_list"),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // 1. Country
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Country", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(ADVANCED_FILTER_COUNTRIES, key = { "fc_${it.code}" }) { c ->
                                FilterChip(
                                    selected = customCountry.isBlank() && country.equals(c.code, ignoreCase = true),
                                    onClick = {
                                        customCountry = ""
                                        country = c.code
                                    },
                                    label = { Text(c.label) },
                                    modifier = Modifier.testTag("filter_country_${c.code.lowercase()}")
                                )
                            }
                        }
                        OutlinedTextField(
                            value = customCountry,
                            onValueChange = { customCountry = it },
                            label = { Text("Or type country name / ISO code (e.g., Bangladesh, US, KR)") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                // 2. Genre
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Genre", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(sectionGenres, key = { "fg_$it" }) { g ->
                                FilterChip(
                                    selected = genre.equals(g, ignoreCase = true),
                                    onClick = { genre = g },
                                    label = { Text(if (g == "ALL") "All Genres" else g) },
                                    modifier = Modifier.testTag("filter_genre_${g.lowercase().replace(' ', '_')}")
                                )
                            }
                        }
                    }
                }

                // 3. Language
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Language", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            item {
                                FilterChip(
                                    selected = language == "ALL",
                                    onClick = { language = "ALL" },
                                    label = { Text("All Languages") },
                                    modifier = Modifier.testTag("filter_language_all")
                                )
                            }
                            items(SupportedEntertainmentLanguages.all, key = { "fl_$it" }) { lang ->
                                FilterChip(
                                    selected = language.equals(lang, ignoreCase = true),
                                    onClick = { language = if (language.equals(lang, ignoreCase = true)) "ALL" else lang },
                                    label = { Text(lang) },
                                    modifier = Modifier.testTag("filter_language_${lang.lowercase()}")
                                )
                            }
                        }
                    }
                }

                // 4. Release Year
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Release Year", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            item {
                                FilterChip(
                                    selected = yearText.isBlank(),
                                    onClick = { yearText = "" },
                                    label = { Text("All Years") }
                                )
                            }
                            items(QUICK_YEARS, key = { "fy_$it" }) { yr ->
                                FilterChip(
                                    selected = yearText == "$yr",
                                    onClick = { yearText = if (yearText == "$yr") "" else "$yr" },
                                    label = { Text("$yr") }
                                )
                            }
                        }
                        OutlinedTextField(
                            value = yearText,
                            onValueChange = { yearText = it.filter { ch -> ch.isDigit() }.take(4) },
                            label = { Text("Specific Release Year (optional)") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                // 5. Minimum TMDB Rating
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Minimum TMDB Rating", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(RATING_THRESHOLDS, key = { "fr_${it.first}" }) { (threshold, label) ->
                                FilterChip(
                                    selected = minRating == threshold,
                                    onClick = { minRating = threshold },
                                    label = { Text(label) },
                                    modifier = Modifier.testTag("filter_rating_${threshold.toInt()}")
                                )
                            }
                        }
                    }
                }

                // 6. Sort Order (Popularity, Latest Releases, Rating, Title)
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Sort By", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                        val sortChoices = listOf(
                            MediaSortOption.POPULAR to "Popularity",
                            MediaSortOption.YEAR_DESC to "Latest Releases",
                            MediaSortOption.TOP_RATED to "Top Rated",
                            MediaSortOption.NEWEST to "Recently Added",
                            MediaSortOption.TITLE_ASC to "Title A–Z"
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(sortChoices, key = { "fs_${it.first.value}" }) { (opt, label) ->
                                FilterChip(
                                    selected = sortOption == opt,
                                    onClick = { sortOption = opt },
                                    label = { Text(label) },
                                    modifier = Modifier.testTag("filter_sort_${opt.value}")
                                )
                            }
                        }
                    }
                }
            }

            HorizontalDivider()

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = onReset,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("filter_reset_button")
                ) {
                    Icon(Icons.Filled.RestartAlt, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Reset Filter")
                }
                Button(
                    onClick = {
                        val effectiveCountry = customCountry.trim().ifBlank { country.trim().ifBlank { "ALL" } }
                        onApply(
                            currentFilter.copy(
                                country = effectiveCountry,
                                genre = genre,
                                language = language,
                                releaseYear = yearText.toIntOrNull() ?: 0,
                                minRating = minRating,
                                sortOption = sortOption
                            )
                        )
                    },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = LivePulseRed),
                    modifier = Modifier
                        .weight(1.3f)
                        .height(48.dp)
                        .testTag("filter_apply_button")
                ) {
                    Text("Apply Filter", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
