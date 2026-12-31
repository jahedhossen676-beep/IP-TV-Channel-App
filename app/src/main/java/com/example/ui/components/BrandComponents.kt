package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.core.graphics.toColorInt
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.CellTower
import androidx.compose.material.icons.filled.ChildCare
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.HomeWork
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Mosque
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Newspaper
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.SportsSoccer
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Style
import androidx.compose.material.icons.filled.TheaterComedy
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.example.R
import com.example.data.model.Category
import com.example.data.model.Channel
import com.example.data.model.Country
import com.example.data.seed.WorldCountriesCatalog
import com.example.playback.BangladeshStreamDiagnostics
import com.example.playback.BdDiagnosticStatus
import com.example.playback.LivePlaybackStatus
import com.example.playback.MultiSourcePlaybackManager
import com.example.playback.PlaybackRuntimeState
import com.example.ui.theme.CrispWhite
import com.example.ui.theme.DeepNavy
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricBlueBright
import com.example.ui.theme.ElectricBlueGlow
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.LivePulseRed
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.SoftPurple
import com.example.ui.theme.SoftPurpleContainer
import com.example.ui.theme.SoftPurpleLight

private val BrandLogoGradient = Brush.linearGradient(colors = listOf(ElectricBlue, SoftPurple))
private val AvatarPlaceholderGradient = Brush.linearGradient(listOf(ElectricBlueGlow, SoftPurpleContainer))
private val HeroOverlayGradient = Brush.horizontalGradient(
    colors = listOf(
        ObsidianBlack.copy(alpha = 0.92f),
        DeepNavy.copy(alpha = 0.72f),
        DeepNavy.copy(alpha = 0.35f)
    )
)

@Composable
fun IpTvBrandLogo(
    modifier: Modifier = Modifier,
    badgeSize: Dp = 36.dp,
    showWordmark: Boolean = true
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(badgeSize)
                .clip(RoundedCornerShape(10.dp))
                .background(BrandLogoGradient),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize().padding(6.dp)) {
                val w = size.width
                val h = size.height
                drawRoundRect(
                    color = Color.White,
                    topLeft = Offset(0f, h * 0.14f),
                    size = Size(w, h * 0.72f),
                    cornerRadius = CornerRadius(w * 0.16f, w * 0.16f),
                    style = Stroke(width = w * 0.11f)
                )
                val playPath = Path().apply {
                    moveTo(w * 0.36f, h * 0.34f)
                    lineTo(w * 0.64f, h * 0.50f)
                    lineTo(w * 0.36f, h * 0.66f)
                    close()
                }
                drawPath(path = playPath, color = Color.White)
                drawArc(
                    color = Color.White.copy(alpha = 0.85f),
                    startAngle = -55f,
                    sweepAngle = 55f,
                    useCenter = false,
                    topLeft = Offset(w * 0.56f, h * 0.18f),
                    size = Size(w * 0.32f, h * 0.32f),
                    style = Stroke(width = w * 0.08f, cap = StrokeCap.Round)
                )
            }
        }
        if (showWordmark) {
            Column {
                Text(
                    text = "IP TV Channel",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "GLOBAL LIVE STREAMING",
                    style = MaterialTheme.typography.labelSmall,
                    color = ElectricBlueBright,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
fun LivePulseBadge(
    modifier: Modifier = Modifier,
    label: String = "LIVE"
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = ObsidianBlack.copy(alpha = 0.88f),
        border = BorderStroke(1.dp, LivePulseRed)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(LivePulseRed)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = CrispWhite
            )
        }
    }
}

@Composable
fun ChannelLogoAvatar(
    logoUrl: String,
    channelName: String,
    modifier: Modifier = Modifier,
    size: Dp = 54.dp
) {
    val context = LocalContext.current
    val initials = remember(channelName) {
        channelName
            .split(" ")
            .filter { it.isNotBlank() }
            .take(2)
            .joinToString("") { it.first().uppercase() }
            .ifBlank { "TV" }
    }
    val imageRequest = remember(context, logoUrl) {
        if (logoUrl.isBlank()) {
            null
        } else {
            ImageRequest.Builder(context)
                .data(logoUrl)
                .size(120)
                .crossfade(false)
                .diskCachePolicy(CachePolicy.ENABLED)
                .memoryCachePolicy(CachePolicy.ENABLED)
                .build()
        }
    }

    var imageLoaded by remember(logoUrl) { mutableStateOf(false) }

    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(14.dp))
            .background(AvatarPlaceholderGradient),
        contentAlignment = Alignment.Center
    ) {
        if (!imageLoaded) {
            Text(
                text = initials,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = CrispWhite
            )
        }
        if (imageRequest != null) {
            AsyncImage(
                model = imageRequest,
                contentDescription = "$channelName logo",
                onSuccess = { imageLoaded = true },
                onError = { imageLoaded = false },
                modifier = Modifier
                    .fillMaxSize()
                    .let {
                        if (imageLoaded) it.background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        else it
                    }
                    .padding(4.dp),
                contentScale = ContentScale.Fit
            )
        }
    }
}

@Composable
fun ChannelCard(
    channel: Channel,
    isFavorite: Boolean,
    onPlay: (Channel) -> Unit,
    onToggleFavorite: (Channel) -> Unit,
    modifier: Modifier = Modifier
) {
    val playable = channel.isLivePlayable
    val runtimeStatuses by PlaybackRuntimeState.channelRuntimeStatuses.collectAsStateWithLifecycle()
    val diagnosticResults by BangladeshStreamDiagnostics.results.collectAsStateWithLifecycle()
    val observedStatus = runtimeStatuses[channel.id]
    val diagnosticResult = diagnosticResults[channel.id]
    val displayStatus = MultiSourcePlaybackManager.resolveDisplayStatus(channel, observedStatus)
    val flag = channel.countryFlag.ifBlank { WorldCountriesCatalog.isoToFlagEmoji(channel.countryCode) }
    val userSettings = com.example.ui.theme.LocalAppUserSettings.current
    val cardShape = RoundedCornerShape(userSettings.cardCornerRadiusDp.dp)
    val contentPad = when {
        userSettings.largeTouchTarget -> 14.dp
        userSettings.channelCardStyle == com.example.settings.ChannelCardStyle.COMPACT -> 9.dp
        else -> 12.dp
    }
    val logoDp = if (userSettings.channelCardStyle == com.example.settings.ChannelCardStyle.COMPACT &&
        userSettings.channelLogoSize == com.example.settings.LogoSizeOption.MEDIUM
    ) 44.dp else userSettings.channelLogoSize.sizeDp.dp

    Card(
        modifier = modifier
            .fillMaxWidth()
            .let { if (userSettings.largeTouchTarget) it.heightIn(min = 76.dp) else it }
            .testTag("channel_card_${channel.id}")
            .clickable { onPlay(channel) },
        shape = cardShape,
        elevation = CardDefaults.cardElevation(
            defaultElevation = if (userSettings.channelCardStyle == com.example.settings.ChannelCardStyle.ELEVATED) 3.dp else 0.dp
        ),
        colors = CardDefaults.cardColors(
            containerColor = if (playable) {
                MaterialTheme.colorScheme.surfaceContainer
            } else {
                MaterialTheme.colorScheme.surfaceContainerLow
            }
        ),
        border = BorderStroke(
            width = when (userSettings.channelCardStyle) {
                com.example.settings.ChannelCardStyle.OUTLINED -> 1.5.dp
                com.example.settings.ChannelCardStyle.COMPACT -> 0.75.dp
                else -> 1.dp
            },
            color = when {
                userSettings.channelCardStyle == com.example.settings.ChannelCardStyle.OUTLINED ->
                    MaterialTheme.colorScheme.outline.copy(alpha = 0.85f)
                playable -> MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)
                else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
            }
        )
    ) {
        Column(modifier = Modifier.padding(contentPad)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ChannelLogoAvatar(
                    logoUrl = channel.logoUrl,
                    channelName = channel.name,
                    size = logoDp
                )
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (observedStatus == LivePlaybackStatus.PLAYING) {
                            LivePulseBadge()
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = EmeraldOnline.copy(alpha = 0.16f)
                            ) {
                                Text(
                                    text = LivePlaybackStatus.PLAYING.labelEn,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = EmeraldOnline,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = (if (channel.isYouTubeEmbed) LivePulseRed else ElectricBlue).copy(alpha = 0.16f)
                            ) {
                                Text(
                                    text = if (channel.isYouTubeEmbed) "YT Embed" else channel.streamFormat,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (channel.isYouTubeEmbed) LivePulseRed else ElectricBlueBright,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        } else if (playable) {
                            val (statusLabel, statusTint) = when {
                                displayStatus == LivePlaybackStatus.CONNECTING -> LivePlaybackStatus.CONNECTING.labelEn to ElectricBlueBright
                                displayStatus == LivePlaybackStatus.BUFFERING -> LivePlaybackStatus.BUFFERING.labelEn to ElectricBlueBright
                                displayStatus == LivePlaybackStatus.OFFLINE -> LivePlaybackStatus.OFFLINE.labelEn to LivePulseRed
                                displayStatus == LivePlaybackStatus.STREAM_ERROR -> LivePlaybackStatus.STREAM_ERROR.labelEn to LivePulseRed
                                displayStatus == LivePlaybackStatus.YOUTUBE_AVAILABLE -> LivePlaybackStatus.YOUTUBE_AVAILABLE.labelEn to AmberWarning
                                diagnosticResult?.status == BdDiagnosticStatus.HTTP_403 -> BdDiagnosticStatus.HTTP_403.labelEn to AmberWarning
                                diagnosticResult?.status == BdDiagnosticStatus.AUTHORIZATION_REQUIRED -> BdDiagnosticStatus.AUTHORIZATION_REQUIRED.labelEn to AmberWarning
                                diagnosticResult?.status == BdDiagnosticStatus.HTTP_404 -> BdDiagnosticStatus.HTTP_404.labelEn to LivePulseRed
                                diagnosticResult?.status == BdDiagnosticStatus.TEMPORARILY_UNAVAILABLE -> BdDiagnosticStatus.TEMPORARILY_UNAVAILABLE.labelEn to LivePulseRed
                                diagnosticResult?.segmentOk == true -> "TS Verified" to ElectricBlueBright
                                else -> "HLS Ready" to ElectricBlueBright
                            }
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = statusTint.copy(alpha = 0.16f)
                            ) {
                                Text(
                                    text = statusLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = statusTint,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = (if (channel.isYouTubeEmbed) LivePulseRed else ElectricBlue).copy(alpha = 0.16f)
                            ) {
                                Text(
                                    text = if (channel.isYouTubeEmbed) "YT Embed" else channel.streamFormat,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (channel.isYouTubeEmbed) LivePulseRed else ElectricBlueBright,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        } else {
                            val labelText = when (observedStatus) {
                                LivePlaybackStatus.CONNECTING,
                                LivePlaybackStatus.BUFFERING,
                                LivePlaybackStatus.OFFLINE,
                                LivePlaybackStatus.STREAM_ERROR,
                                LivePlaybackStatus.YOUTUBE_AVAILABLE,
                                LivePlaybackStatus.PLAYING -> observedStatus.labelEn
                                null -> when {
                                    diagnosticResult != null -> diagnosticResult.status.labelEn
                                    channel.hasOfficialYouTubeChannel && (channel.isHttp404 || channel.isAuthRequired || channel.isHttp403) ->
                                        BdDiagnosticStatus.YOUTUBE_AVAILABLE.labelEn
                                    channel.officialWebsite.startsWith("https://www.btvlive.gov.bd/channel/", ignoreCase = true) ->
                                        BdDiagnosticStatus.OFFICIAL_WEBSITE_AVAILABLE.labelEn
                                    else -> channel.granularStatusLabel()
                                }
                            }
                            val (badgeIcon, badgeTint) = when {
                                observedStatus == LivePlaybackStatus.PLAYING -> Icons.Filled.PlayArrow to EmeraldOnline
                                observedStatus == LivePlaybackStatus.YOUTUBE_AVAILABLE -> Icons.Filled.LiveTv to AmberWarning
                                observedStatus == LivePlaybackStatus.OFFLINE || observedStatus == LivePlaybackStatus.STREAM_ERROR -> Icons.Filled.Warning to LivePulseRed
                                diagnosticResult?.status == BdDiagnosticStatus.OFFICIAL_WEBSITE_AVAILABLE -> Icons.Filled.Public to ElectricBlueBright
                                diagnosticResult?.status == BdDiagnosticStatus.AUTHORIZATION_REQUIRED || diagnosticResult?.status == BdDiagnosticStatus.HTTP_403 -> Icons.Filled.Lock to AmberWarning
                                diagnosticResult?.status == BdDiagnosticStatus.HTTP_404 || diagnosticResult?.status == BdDiagnosticStatus.TEMPORARILY_UNAVAILABLE -> Icons.Filled.Warning to LivePulseRed
                                channel.isAuthRequired || channel.isHttp403 -> Icons.Filled.Lock to AmberWarning
                                channel.isHttp404 || channel.isInvalidUrl || channel.isTempUnavailable -> Icons.Filled.Warning to LivePulseRed
                                else -> Icons.Filled.HourglassTop to SoftPurple
                            }
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = badgeTint.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, badgeTint.copy(alpha = 0.45f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = badgeIcon,
                                        contentDescription = null,
                                        tint = badgeTint,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Text(
                                        text = labelText,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = badgeTint
                                    )
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    val nameBaseStyle = MaterialTheme.typography.titleMedium
                    Text(
                        text = channel.name,
                        style = nameBaseStyle.copy(fontSize = nameBaseStyle.fontSize * userSettings.channelNameTextSize.scale),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = buildString {
                            append("$flag ")
                            if (channel.countryCode.isNotBlank()) append("${channel.countryCode.uppercase()} • ")
                            append(channel.bilingualCountryName())
                            if (channel.category.isNotBlank()) append(" • ${channel.category}")
                            if (channel.language.isNotBlank()) append(" • ${channel.language}")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!playable) {
                        val ytSuffix = if (channel.hasOfficialYouTubeChannel) " • Official YouTube VOD/Channel" else ""
                        val subText = when {
                            channel.isAuthRequired -> channel.healthError.ifBlank { "Authorization or broadcaster token required" } + ytSuffix
                            channel.isHttp403 -> channel.healthError.ifBlank { "HTTP 403 Forbidden by broadcaster server" } + ytSuffix
                            channel.isHttp404 -> channel.healthError.ifBlank { "HTTP 404 stream endpoint not found" } + ytSuffix
                            channel.isInvalidUrl -> channel.healthError.ifBlank { "Invalid or non-stream URL" }
                            channel.isTempUnavailable -> channel.healthError.ifBlank { "Stream temporarily unavailable" } + ytSuffix
                            else -> channel.healthError.ifBlank { "Directory metadata • Unverified (awaiting live stream)" }
                        }
                        Text(
                            text = subText,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (playable) {
                    IconButton(
                        onClick = { onToggleFavorite(channel) },
                        modifier = Modifier.testTag("fav_btn_${channel.id}")
                    ) {
                        Icon(
                            imageVector = if (isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                            contentDescription = stringResource(R.string.cd_favorite),
                            tint = if (isFavorite) LivePulseRed else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun CompactChannelTile(
    channel: Channel,
    onPlay: (Channel) -> Unit,
    modifier: Modifier = Modifier
) {
    val playable = channel.isLivePlayable
    val userSettings = com.example.ui.theme.LocalAppUserSettings.current
    Card(
        modifier = modifier
            .width(172.dp)
            .testTag("compact_channel_${channel.id}")
            .let { if (playable) it.clickable { onPlay(channel) } else it },
        shape = RoundedCornerShape(userSettings.cardCornerRadiusDp.dp),
        elevation = CardDefaults.cardElevation(
            defaultElevation = if (userSettings.channelCardStyle == com.example.settings.ChannelCardStyle.ELEVATED) 2.dp else 0.dp
        ),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer
        ),
        border = BorderStroke(
            if (userSettings.channelCardStyle == com.example.settings.ChannelCardStyle.OUTLINED) 1.4.dp else 1.dp,
            MaterialTheme.colorScheme.outline.copy(alpha = 0.48f)
        )
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                ChannelLogoAvatar(
                    logoUrl = channel.logoUrl,
                    channelName = channel.name,
                    size = (userSettings.channelLogoSize.sizeDp - 6).coerceAtLeast(38).dp
                )
                if (playable) {
                    LivePulseBadge()
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            val tileTitleStyle = MaterialTheme.typography.titleSmall
            Text(
                text = channel.name,
                style = tileTitleStyle.copy(fontSize = tileTitleStyle.fontSize * userSettings.channelNameTextSize.scale),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "${channel.countryCode} • ${channel.language}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun FeaturedHeroCard(
    channel: Channel?,
    watchLabel: String,
    onWatch: (Channel) -> Unit,
    modifier: Modifier = Modifier
) {
    val userSettings = com.example.ui.theme.LocalAppUserSettings.current
    Card(
        modifier = modifier
            .fillMaxWidth()
            .height(206.dp)
            .testTag("featured_hero_card")
            .clickable(enabled = channel != null && channel.isLivePlayable) {
                if (channel != null && channel.isLivePlayable) onWatch(channel)
            },
        shape = RoundedCornerShape((userSettings.cardCornerRadiusDp + 4).coerceIn(10, 28).dp),
        border = BorderStroke(1.dp, ElectricBlue.copy(alpha = 0.45f))
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Image(
                painter = painterResource(id = R.drawable.img_hero_broadcast),
                contentDescription = "Featured live broadcast banner",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(HeroOverlayGradient)
            )
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (channel != null && channel.isLivePlayable) {
                        LivePulseBadge(
                            label = if (channel.isYouTubeEmbed) "YT LIVE" else "LIVE"
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = SoftPurple.copy(alpha = 0.25f),
                        border = BorderStroke(1.dp, SoftPurpleLight.copy(alpha = 0.5f))
                    ) {
                        Text(
                            text = channel?.category ?: "GLOBAL LIVE",
                            style = MaterialTheme.typography.labelSmall,
                            color = CrispWhite,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                    if (channel != null && channel.streamFormat.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = ElectricBlue.copy(alpha = 0.28f),
                            border = BorderStroke(1.dp, ElectricBlueBright.copy(alpha = 0.6f))
                        ) {
                            Text(
                                text = channel.streamFormat,
                                style = MaterialTheme.typography.labelSmall,
                                color = CrispWhite,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = channel?.name ?: "IP TV Channel",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = CrispWhite,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (channel != null) {
                                buildString {
                                    if (channel.countryFlag.isNotBlank()) append("${channel.countryFlag} ")
                                    append(channel.bilingualCountryName().ifBlank { channel.countryCode })
                                    if (channel.language.isNotBlank()) append(" • ${channel.language}")
                                }
                            } else {
                                "Authorized International Live TV Platform"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = CrispWhite.copy(alpha = 0.92f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        if (channel != null && channel.isLivePlayable) {
                            Button(
                                onClick = { onWatch(channel) },
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ElectricBlue,
                                    contentColor = CrispWhite
                                ),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                                modifier = Modifier.testTag("hero_watch_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.PlayArrow,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(text = watchLabel, style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                    if (channel != null) {
                        ChannelLogoAvatar(
                            logoUrl = channel.logoUrl,
                            channelName = channel.name,
                            size = 64.dp
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun CountryCard(
    country: Country,
    channelCount: Int,
    channelsLabel: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    pendingCount: Int = 0,
    verifiedWorkingCount: Long? = null,
    pendingVerificationCount: Long? = null,
    metadataOnlyCount: Long? = null,
    serverTotalCount: Long? = null
) {
    val totalCount = serverTotalCount ?: (channelCount + pendingCount).toLong()
    val verifiedDisplay = verifiedWorkingCount ?: channelCount.toLong()
    val pendingDisplay = pendingVerificationCount ?: pendingCount.toLong()

    val userSettings = com.example.ui.theme.LocalAppUserSettings.current
    Card(
        modifier = modifier
            .testTag("country_card_${country.code}")
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(userSettings.cardCornerRadiusDp.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer
        ),
        border = BorderStroke(
            width = 1.dp,
            color = if (country.specialSection) ElectricBlue.copy(alpha = 0.65f)
            else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.size(46.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = country.flagEmoji,
                        style = MaterialTheme.typography.headlineSmall
                    )
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = country.bilingualDisplayName(),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = if (verifiedDisplay > 0L) EmeraldOnline.copy(alpha = 0.16f)
                        else MaterialTheme.colorScheme.surfaceContainerHigh
                    ) {
                        Text(
                            text = if (verifiedWorkingCount != null) "$verifiedDisplay Verified" else "$channelCount Live",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (verifiedDisplay > 0L) EmeraldOnline else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh
                    ) {
                        Text(
                            text = if (pendingVerificationCount != null) "$pendingDisplay Pending" else "$pendingCount Directory",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    if (metadataOnlyCount != null && metadataOnlyCount > 0L) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = ElectricBlue.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = "$metadataOnlyCount Meta",
                                style = MaterialTheme.typography.labelSmall,
                                color = ElectricBlueBright,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                Text(
                    text = buildString {
                        if (country.code.isNotBlank()) append("${country.code.uppercase()} • ")
                        val bn = country.effectiveBengaliName()
                        if (country.nativeName.isNotBlank() &&
                            !country.nativeName.equals(country.name, ignoreCase = true) &&
                            country.nativeName != bn
                        ) {
                            append("${country.nativeName} • ")
                        } else {
                            append("${country.region} • ")
                        }
                        append("Total $totalCount")
                        if (serverTotalCount != null) append(" (Server)")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = ElectricBlueBright,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun CategoryTile(
    category: Category,
    channelCount: Int,
    useBengali: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = parseHexColor(category.accentHex, ElectricBlue)
    val userSettings = com.example.ui.theme.LocalAppUserSettings.current
    Card(
        modifier = modifier
            .testTag("category_tile_${category.id}")
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(userSettings.cardCornerRadiusDp.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer
        ),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.4f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = accent.copy(alpha = 0.16f),
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = categoryIconFor(category.iconKey),
                            contentDescription = category.name,
                            tint = accent,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Text(
                        text = "$channelCount",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
            Column {
                Text(
                    text = if (useBengali && category.bengaliName.isNotBlank()) category.bengaliName else category.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (category.bengaliName.isNotBlank()) {
                    Text(
                        text = if (useBengali) category.name else category.bengaliName,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (actionLabel != null && onAction != null) {
            TextButton(onClick = onAction) {
                Text(
                    text = actionLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = ElectricBlueBright
                )
            }
        }
    }
}

@Composable
fun EmptyStateView(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_empty_channels),
                contentDescription = title,
                modifier = Modifier
                    .fillMaxWidth(0.75f)
                    .height(140.dp)
                    .clip(RoundedCornerShape(16.dp)),
                contentScale = ContentScale.Crop
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            if (actionLabel != null && onAction != null) {
                Button(
                    onClick = onAction,
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue)
                ) {
                    Text(actionLabel)
                }
            }
        }
    }
}

fun categoryIconFor(iconKey: String): ImageVector = when (iconKey.lowercase()) {
    "national" -> Icons.Filled.Flag
    "international" -> Icons.Filled.Public
    "local" -> Icons.Filled.HomeWork
    "regional" -> Icons.Filled.Explore
    "private" -> Icons.Filled.CellTower
    "government" -> Icons.Filled.AccountBalance
    "news" -> Icons.Filled.Newspaper
    "sports" -> Icons.Filled.SportsSoccer
    "movies" -> Icons.Filled.Movie
    "entertainment" -> Icons.Filled.LiveTv
    "music" -> Icons.Filled.MusicNote
    "islamic" -> Icons.Filled.Mosque
    "religious" -> Icons.Filled.AutoAwesome
    "kids", "cartoon" -> Icons.Filled.ChildCare
    "educational" -> Icons.Filled.School
    "documentary" -> Icons.Filled.AutoStories
    "business" -> Icons.AutoMirrored.Filled.ShowChart
    "lifestyle" -> Icons.Filled.Style
    "cultural", "drama" -> Icons.Filled.TheaterComedy
    "language" -> Icons.Filled.Translate
    else -> Icons.Filled.Tv
}

fun parseHexColor(hex: String, fallback: Color): Color = try {
    Color(hex.toColorInt())
} catch (_: Exception) {
    fallback
}
