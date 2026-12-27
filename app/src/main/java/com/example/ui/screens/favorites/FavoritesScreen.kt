package com.example.ui.screens.favorites

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.model.Channel
import com.example.data.model.FavoriteChannel
import com.example.data.model.WatchHistoryEntry
import com.example.data.model.toChannel
import com.example.ui.components.ChannelCard
import com.example.ui.components.CompactChannelTile
import com.example.ui.components.EmptyStateView
import com.example.ui.components.SectionHeader
import com.example.ui.strings.LocalizedText

@Composable
fun FavoritesScreen(
    strings: LocalizedText,
    favorites: List<FavoriteChannel>,
    watchHistory: List<WatchHistoryEntry>,
    onPlayChannel: (Channel) -> Unit,
    onToggleFavorite: (Channel) -> Unit,
    onBrowseHome: () -> Unit,
    subtitle: String? = null
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("favorites_screen"),
        contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = strings.favoriteChannels,
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = subtitle ?: "${favorites.size} saved channels synced to your account",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (favorites.isEmpty()) {
            item {
                EmptyStateView(
                    title = strings.favoritesEmptyTitle,
                    subtitle = strings.favoritesEmptySubtitle,
                    actionLabel = "Explore Channels",
                    onAction = onBrowseHome
                )
            }
        } else {
            items(favorites, key = { it.channelId }) { fav ->
                val ch = fav.toChannel()
                ChannelCard(
                    channel = ch,
                    isFavorite = true,
                    onPlay = onPlayChannel,
                    onToggleFavorite = onToggleFavorite
                )
            }
        }

        if (watchHistory.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionHeader(title = strings.recentlyWatchedTitle)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(watchHistory.take(10), key = { "hist_${it.channelId}" }) { entry ->
                            CompactChannelTile(
                                channel = entry.toChannel(),
                                onPlay = onPlayChannel
                            )
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }
    }
}
