package com.example.ui.screens.player

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import android.util.Log
import androidx.core.net.toUri
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.HourglassEmpty
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOutMap
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import kotlin.math.abs
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackGroup
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import androidx.media3.ui.compose.ContentFrame
import com.example.MainActivity
import com.example.R
import com.example.data.model.Channel
import com.example.data.network.BulkCatalogParser
import com.example.data.preferences.AppPreferences
import com.example.data.repository.findActivity
import com.example.playback.AuthorizedStreamConfig
import com.example.playback.DeviceMemoryProfile
import com.example.playback.LivePlaybackService
import com.example.playback.LivePlaybackStatus
import com.example.playback.LivePlayerSessionManager
import com.example.playback.MultiSourcePlaybackManager
import com.example.playback.NetworkSpeedTier
import com.example.playback.OfficialBroadcasterIntegration
import com.example.playback.PlaybackCheckStatus
import com.example.playback.PlaybackQuality
import com.example.playback.PlaybackRuntimeState
import com.example.playback.PlaybackSourceKind
import com.example.playback.VideoQualityPreference
import com.example.playback.findPlaybackHttpStatusCode
import com.example.ui.components.ChannelCard
import com.example.ui.components.ChannelLogoAvatar
import com.example.ui.components.LivePulseBadge
import com.example.ui.components.SectionHeader
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CrispWhite
import com.example.ui.theme.DeepNavy
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricBlueBright
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.LivePulseRed
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.SoftPurple
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private data class VideoQualityOption(
    val key: String,
    val label: String,
    val trackGroup: TrackGroup?,
    val trackIndex: Int,
    val height: Int,
    val preference: VideoQualityPreference? = null
)

private val PERMANENT_HTTP_ERRORS = setOf(400, 401, 403, 404, 410, 451)

private fun buildChannelMediaItem(
    channel: Channel,
    forceAutoSniffMime: Boolean = false
): MediaItem = LivePlayerSessionManager.buildChannelMediaItem(channel, forceAutoSniffMime)

internal fun isSameChannelIdentity(
    expectedChannelId: String,
    expectedStreamUrl: String,
    activeChannelId: String,
    activeStreamUrl: String
): Boolean {
    val cleanExpectedId = expectedChannelId.trim()
    val cleanActiveId = activeChannelId.trim()
    val cleanExpectedUrl = expectedStreamUrl.trim().lowercase()
    val cleanActiveUrl = activeStreamUrl.trim().lowercase()
    return cleanExpectedId.isNotEmpty() &&
        cleanExpectedId == cleanActiveId &&
        cleanExpectedUrl.isNotEmpty() &&
        cleanExpectedUrl == cleanActiveUrl
}

internal fun shouldRetryAfterHeaderLoad(
    hadApiLoaded: Boolean,
    hasFoundHeaders: Boolean,
    isSameChannel: Boolean
): Boolean = !hadApiLoaded && hasFoundHeaders && isSameChannel

private fun defaultQualityOptions(): List<VideoQualityOption> = listOf(
    VideoQualityOption(
        key = VideoQualityPreference.MAX_8K.key,
        label = VideoQualityPreference.MAX_8K.displayLabel,
        trackGroup = null,
        trackIndex = -1,
        height = Int.MAX_VALUE,
        preference = VideoQualityPreference.MAX_8K
    ),
    VideoQualityOption(
        key = VideoQualityPreference.AUTO.key,
        label = VideoQualityPreference.AUTO.displayLabel,
        trackGroup = null,
        trackIndex = -1,
        height = Int.MAX_VALUE - 1,
        preference = VideoQualityPreference.AUTO
    )
)

@OptIn(UnstableApi::class, ExperimentalLayoutApi::class)
@Composable
fun LivePlayerScreen(
    initialChannel: Channel,
    playlist: List<Channel>,
    favoriteIds: Set<String>,
    onBack: () -> Unit,
    onToggleFavorite: (Channel) -> Unit,
    onRecordWatch: (Channel) -> Unit
) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val view = LocalView.current
    val coroutineScope = rememberCoroutineScope()
    val activity = remember(context) { context.findActivity() }
    val preferences = remember(context) { AppPreferences(context.applicationContext) }
    val preferredQuality by preferences.preferredQualityFlow.collectAsStateWithLifecycle(
        initialValue = VideoQualityPreference.AUTO
    )
    val backgroundPlayEnabled by preferences.backgroundPlayFlow.collectAsStateWithLifecycle(
        initialValue = true
    )
    val userSettings by preferences.userSettingsFlow.collectAsStateWithLifecycle(
        initialValue = com.example.settings.AppUserSettings()
    )
    val isInPipMode by PlaybackRuntimeState.isInPipMode.collectAsStateWithLifecycle()

    val supportsPip = remember(context) {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            context.packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)
    }

    // Request notification permission once on Android 13+ so background media controls appear in shade
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { /* Playback continues regardless of permission outcome */ }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    val authorizedStreams by preferences.authorizedStreamsFlow.collectAsStateWithLifecycle(
        initialValue = emptyMap()
    )
    val deviceChecklists by preferences.playbackChecklistsFlow.collectAsStateWithLifecycle(
        initialValue = emptyMap()
    )

    val channelList = remember(playlist, initialChannel) {
        if (playlist.any { it.id == initialChannel.id }) playlist
        else listOf(initialChannel) + playlist
    }

    var currentChannelId by rememberSaveable(initialChannel.id) {
        mutableStateOf(initialChannel.id)
    }
    val currentIndex = remember(channelList, currentChannelId) {
        channelList.indexOfFirst { it.id == currentChannelId }.coerceAtLeast(0)
    }
    val rawCurrentChannel = channelList.getOrElse(currentIndex) { initialChannel }
    val activeOverride = authorizedStreams[rawCurrentChannel.id]
    val currentChannel = remember(rawCurrentChannel, activeOverride) {
        OfficialBroadcasterIntegration.applyOverrideToChannel(rawCurrentChannel, activeOverride)
    }
    val officialSpec = remember(rawCurrentChannel) {
        OfficialBroadcasterIntegration.findSpec(rawCurrentChannel)
    }
    val sourceChain = remember(currentChannel, activeOverride, officialSpec) {
        MultiSourcePlaybackManager.buildSourceChain(
            channel = currentChannel,
            overrideConfig = activeOverride,
            officialSpec = officialSpec
        )
    }
    val youtubeFallbackCandidate = remember(sourceChain) {
        MultiSourcePlaybackManager.findYouTubeCandidate(sourceChain)
    }
    val backupFallbackCandidate = remember(sourceChain) {
        MultiSourcePlaybackManager.findBackupCandidate(sourceChain)
    }
    var youtubeFallbackActive by remember(currentChannel.id, activeOverride?.streamUrl) {
        mutableStateOf(false)
    }
    var backupFallbackActive by remember(currentChannel.id, activeOverride?.streamUrl) {
        mutableStateOf(false)
    }
    var apiLoadedVersion by remember { mutableIntStateOf(if (com.example.data.network.IptvOrgLiveApi.isLoaded) 1 else 0) }
    var isRefreshingMirrorApi by remember { mutableStateOf(false) }
    var activeMirrorUrl by remember(currentChannel.id, activeOverride?.streamUrl) { mutableStateOf("") }
    var activeMirrorFormat by remember(currentChannel.id, activeOverride?.streamUrl) { mutableStateOf("HLS") }
    var activeMirrorIndex by remember(currentChannel.id, activeOverride?.streamUrl) { mutableIntStateOf(1) }
    var autoMirrorSwitches by remember(currentChannel.id, activeOverride?.streamUrl) { mutableIntStateOf(0) }
    var triedMirrorUrls by remember(currentChannel.id, activeOverride?.streamUrl) {
        mutableStateOf(
            if (currentChannel.streamUrl.isNotBlank()) setOf(currentChannel.streamUrl.trim().lowercase()) else emptySet()
        )
    }
    val effectivePlaybackChannel = remember(
        currentChannel,
        activeMirrorUrl,
        activeMirrorFormat,
        backupFallbackActive,
        backupFallbackCandidate
    ) {
        when {
            activeMirrorUrl.isNotBlank() -> currentChannel.copy(
                streamUrl = activeMirrorUrl,
                streamFormat = activeMirrorFormat
            )
            backupFallbackActive && backupFallbackCandidate != null && backupFallbackCandidate.url.isNotBlank() ->
                currentChannel.copy(
                    streamUrl = backupFallbackCandidate.url,
                    streamFormat = backupFallbackCandidate.streamFormat
                )
            else -> currentChannel
        }
    }
    val availableApiMirrorCount = remember(currentChannel.id, currentChannel.name, apiLoadedVersion, triedMirrorUrls) {
        com.example.data.network.IptvOrgLiveApi.findNextMirrors(currentChannel, triedMirrorUrls).size
    }
    LaunchedEffect(context) {
        // Disk cache read only (~15ms, zero network) so video startup gets 100% bandwidth
        val cacheReady = com.example.data.network.IptvOrgLiveApi.ensureCacheOnlyLoaded(context.applicationContext)
        if (cacheReady) apiLoadedVersion += 1
    }
    var lastLoadedStreamKey by remember { mutableStateOf("") }
    var currentLiveStatus by remember(currentChannel.id) {
        mutableStateOf(
            when {
                currentChannel.isYouTubeEmbed -> LivePlaybackStatus.CONNECTING
                currentChannel.isLivePlayable -> LivePlaybackStatus.CONNECTING
                currentChannel.hasOfficialYouTubeChannel -> LivePlaybackStatus.YOUTUBE_AVAILABLE
                currentChannel.isHttp404 || currentChannel.isTempUnavailable || currentChannel.isOffline -> LivePlaybackStatus.OFFLINE
                else -> LivePlaybackStatus.STREAM_ERROR
            }
        )
    }
    val isYouTubeChannel = remember(currentChannel, youtubeFallbackActive) {
        currentChannel.isYouTubeEmbed || youtubeFallbackActive
    }
    var ytPlaybackMode by remember(currentChannel.id, youtubeFallbackActive) {
        mutableStateOf(YouTubePlaybackMode.LOADING)
    }

    fun pushLiveStatus(channelId: String, status: LivePlaybackStatus, errorText: String? = null) {
        if (channelId == currentChannel.id) {
            currentLiveStatus = status
            val totalMirrors = (com.example.data.network.IptvOrgLiveApi.resolveMirrorsForChannel(currentChannel).size)
                .coerceAtLeast(1)
            com.example.playback.DeveloperDiagnosticsState.updatePlayerTelemetry(
                playerState = status.name,
                activeChannelName = currentChannel.name,
                activeStreamUrl = effectivePlaybackChannel.streamUrl,
                activeMirrorNumber = activeMirrorIndex,
                totalMirrorsForChannel = maxOf(totalMirrors, activeMirrorIndex),
                playbackError = errorText
            )
        }
        PlaybackRuntimeState.updateChannelRuntimeStatus(channelId, status)
    }

    val deviceBudget = remember(context) { DeviceMemoryProfile.budgetForContext(context.applicationContext) }
    var activeNetworkTier by remember(context) {
        mutableStateOf(LivePlayerSessionManager.currentNetworkSpeedTier(context.applicationContext))
    }
    var mediaController by remember {
        mutableStateOf<MediaController?>(LivePlayerSessionManager.getWarmController())
    }
    var appliedTrackQualityKey by remember { mutableStateOf("") }
    var appliedTrackNetworkTier by remember { mutableStateOf<NetworkSpeedTier?>(null) }
    var isChannelSwitchOperation by remember { mutableStateOf(false) }
    var isPlaying by remember { mutableStateOf(false) }
    var isPausedByUser by remember { mutableStateOf(false) }
    var isBuffering by remember { mutableStateOf(true) }
    var isInitialLoading by remember { mutableStateOf(true) }
    var isFullscreen by rememberSaveable { mutableStateOf(userSettings.autoFullscreen) }
    var appliedInitialAutoFullscreen by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(userSettings.autoFullscreen) {
        if (!appliedInitialAutoFullscreen) {
            if (userSettings.autoFullscreen) isFullscreen = true
            appliedInitialAutoFullscreen = true
        }
    }
    var isMuted by remember { mutableStateOf(false) }
    var volume by remember { mutableFloatStateOf(1f) }
    val audioBoostPercent by PlaybackRuntimeState.audioBoostPercent.collectAsStateWithLifecycle()
    var volumePercent by remember {
        mutableIntStateOf(PlayerDeviceControls.readEffectiveVolumeBoostPercent(context, mediaController))
    }
    var brightnessFraction by remember {
        mutableFloatStateOf(PlayerDeviceControls.readInitialBrightness(context, activity?.window))
    }
    var activeGestureHud by remember { mutableStateOf<Pair<PlayerGestureKind, Int>?>(null) }
    var gestureHudNonce by remember { mutableIntStateOf(0) }
    var playerBoxSize by remember { mutableStateOf(IntSize.Zero) }
    var controlsVisible by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var reconnectAttempt by remember { mutableIntStateOf(0) }
    var isReconnecting by remember { mutableStateOf(false) }
    var isNetworkOffline by remember { mutableStateOf(false) }
    var triedAutoSniffFallback by remember { mutableStateOf(false) }
    var lastHttpErrorCode by remember(currentChannel.id, activeMirrorUrl) { mutableStateOf<Int?>(null) }
    var triedHeaderReloadUrls by remember(currentChannel.id) { mutableStateOf<Set<String>>(emptySet()) }
    var headerRetryJob by remember { mutableStateOf<Job?>(null) }
    var showOfficialIntegrationDialog by remember { mutableStateOf(false) }
    var showDeviceChecklistDialog by remember { mutableStateOf(false) }
    var qualityOptions by remember { mutableStateOf(defaultQualityOptions()) }
    var selectedQualityKey by remember { mutableStateOf(preferredQuality.key) }
    var selectedQualityShortLabel by remember { mutableStateOf(preferredQuality.shortLabel) }
    var showQualityMenu by remember { mutableStateOf(false) }
    var activeAspectMode by rememberSaveable(userSettings.defaultAspectRatio) {
        mutableStateOf(userSettings.defaultAspectRatio)
    }
    val isCropFill = activeAspectMode == com.example.settings.AspectRatioMode.FILL_CROP
    var zoomScale by remember { mutableFloatStateOf(PlayerZoomHelper.MIN_ZOOM) }
    var zoomOffset by remember { mutableStateOf(Offset.Zero) }
    var actualVideoWidth by remember { mutableIntStateOf(0) }
    var actualVideoHeight by remember { mutableIntStateOf(0) }
    var hasRenderedFirstFrame by remember { mutableStateOf(false) }
    var sessionFirstFrameObserved by remember { mutableStateOf(false) }
    var sessionBufferingCount by remember { mutableIntStateOf(0) }
    var sessionLastError by remember { mutableStateOf<String?>(null) }
    var sessionYtOnReady by remember { mutableStateOf(false) }
    var sessionYtStateCode by remember { mutableStateOf<Int?>(null) }
    var sessionYtErrorCode by remember { mutableStateOf<Int?>(null) }

    // Background-refresh iptv-org mirror index ONLY after first video frame settles so startup isn't slowed
    LaunchedEffect(hasRenderedFirstFrame) {
        if (hasRenderedFirstFrame && !com.example.data.network.IptvOrgLiveApi.isLoaded) {
            delay(1_200L)
            val loaded = com.example.data.network.IptvOrgLiveApi.ensureLoaded(context.applicationContext)
            if (loaded) apiLoadedVersion += 1
        }
    }

    // Acquire pre-warmed shared MediaController immediately (zero binder cold-start when warm)
    DisposableEffect(context) {
        var disposed = false
        LivePlayerSessionManager.acquireController(
            context = context,
            onReady = { controller ->
                if (disposed) return@acquireController
                mediaController = controller
                val initialVolPct = PlayerDeviceControls.readEffectiveVolumeBoostPercent(context, controller)
                volumePercent = initialVolPct
                volume = (initialVolPct / 100f).coerceIn(0f, 2f)
                isMuted = initialVolPct == 0
                val vs = controller.videoSize
                actualVideoWidth = vs.width
                actualVideoHeight = vs.height
                isPlaying = controller.isPlaying
                isBuffering = controller.playbackState == Player.STATE_BUFFERING
                PlaybackRuntimeState.isPlayingLive = controller.isPlaying
                PlaybackRuntimeState.isMuted = isMuted
                PlaybackRuntimeState.notifyPipParamsChanged()
            },
            onError = { err ->
                if (disposed) return@acquireController
                Log.e("LivePlayer", "Failed to connect to LivePlaybackService", err)
                isInitialLoading = false
                isBuffering = false
                errorMessage = "প্লেয়ার সার্ভিস চালু করা যায়নি। পুনরায় চেষ্টা করুন।"
            }
        )

        onDispose {
            disposed = true
        }
    }

    // Track player active state & wire PiP remote actions (Play/Pause & Mute)
    DisposableEffect(mediaController, backgroundPlayEnabled) {
        PlaybackRuntimeState.isPlayerScreenActive = true
        PlaybackRuntimeState.backgroundPlayEnabled = backgroundPlayEnabled
        PlaybackRuntimeState.onTogglePlayPauseFromPip = {
            mediaController?.let { player ->
                if (player.isPlaying) {
                    isPausedByUser = true
                    player.pause()
                } else {
                    isPausedByUser = false
                    player.play()
                }
            }
        }
        PlaybackRuntimeState.onToggleMuteFromPip = {
            mediaController?.let { player ->
                val newMuted = !isMuted
                isMuted = newMuted
                player.volume = if (newMuted) 0f else volume.coerceAtLeast(0.5f)
                PlaybackRuntimeState.isMuted = newMuted
                PlaybackRuntimeState.notifyPipParamsChanged()
            }
        }
        PlaybackRuntimeState.notifyPipParamsChanged()

        onDispose {
            PlaybackRuntimeState.isPlayerScreenActive = false
            PlaybackRuntimeState.onTogglePlayPauseFromPip = null
            PlaybackRuntimeState.onToggleMuteFromPip = null
            // Leaving the player screen explicitly (Back button) stops stream so audio doesn't linger while browsing.
            // Pressing Home / App Switcher / Screen Off does NOT dispose this composable, so video/audio keeps playing!
            if (activity?.isChangingConfigurations != true && !PlaybackRuntimeState.isInPipMode.value) {
                PlaybackRuntimeState.isPlayingLive = false
                mediaController?.let { player ->
                    player.pause()
                    player.stop()
                    player.clearMediaItems()
                }
            }
            PlaybackRuntimeState.notifyPipParamsChanged()
        }
    }

    fun loadChannelStream(player: MediaController, channel: Channel, forceReload: Boolean = false) {
        isReconnecting = false
        isPausedByUser = false
        triedAutoSniffFallback = false
        if (forceReload) {
            sessionFirstFrameObserved = false
            sessionBufferingCount = 0
            sessionLastError = null
        }
        qualityOptions = defaultQualityOptions()
        selectedQualityKey = preferredQuality.key
        selectedQualityShortLabel = preferredQuality.shortLabel

        if (channel.isYouTubeEmbed || youtubeFallbackActive) {
            player.stop()
            player.clearMediaItems()
            lastLoadedStreamKey = "yt:${channel.id}:${channel.youtubeVideoId}:${channel.youtubeChannelId}"
            isPlaying = false
            isBuffering = false
            isInitialLoading = false
            hasRenderedFirstFrame = false
            actualVideoWidth = 0
            actualVideoHeight = 0
            errorMessage = null
            pushLiveStatus(channel.id, LivePlaybackStatus.CONNECTING)
            PlaybackRuntimeState.isPlayingLive = false
            PlaybackRuntimeState.notifyPipParamsChanged()
            return
        }

        if (!channel.isLivePlayable) {
            player.stop()
            player.clearMediaItems()
            lastLoadedStreamKey = ""
            isPlaying = false
            isBuffering = false
            isInitialLoading = false
            hasRenderedFirstFrame = false
            actualVideoWidth = 0
            actualVideoHeight = 0
            PlaybackRuntimeState.isPlayingLive = false
            PlaybackRuntimeState.notifyPipParamsChanged()
            val failure = MultiSourcePlaybackManager.classifyFailure(
                httpStatusCode = when {
                    channel.isHttp404 -> 404
                    channel.isHttp403 -> 403
                    else -> null
                },
                errorCode = 0,
                errorCodeName = channel.healthStatus,
                isNetworkOffline = isNetworkOffline,
                isGeoRestricted = channel.isRegionRestricted,
                isAuthRequired = channel.isAuthRequired || channel.isPaid,
                isStreamOffline = channel.isOffline,
                hasYouTubeFallback = youtubeFallbackCandidate != null
            )
            Log.w(
                "LivePlayer",
                "Non-playable channel ${channel.name} (${channel.id}): status=${channel.status} health=${channel.healthStatus} detail=${failure.developerDetail} reason=${channel.healthError}"
            )
            pushLiveStatus(
                channel.id,
                if (youtubeFallbackCandidate != null) LivePlaybackStatus.YOUTUBE_AVAILABLE else failure.runtimeStatus,
                errorText = failure.userMessageBn
            )
            errorMessage = failure.userMessageBn
            sessionLastError = failure.userMessageBn
            return
        }

        val streamKey = "hls:${channel.id}:${channel.streamUrl}:${channel.playbackMethod}"
        // Guard against duplicate player initialization on the same active stream
        if (!forceReload &&
            lastLoadedStreamKey == streamKey &&
            player.currentMediaItem?.mediaId == channel.id &&
            player.playbackState != Player.STATE_IDLE
        ) {
            errorMessage = null
            isInitialLoading = false
            isBuffering = player.playbackState == Player.STATE_BUFFERING
            isPlaying = player.isPlaying
            pushLiveStatus(
                channel.id,
                when {
                    player.isPlaying -> LivePlaybackStatus.PLAYING
                    player.playbackState == Player.STATE_BUFFERING -> LivePlaybackStatus.BUFFERING
                    else -> LivePlaybackStatus.CONNECTING
                }
            )
            return
        }

        val switchingFromActiveStream = lastLoadedStreamKey.isNotBlank() &&
            player.currentMediaItem != null &&
            player.currentMediaItem?.mediaId != channel.id
        isChannelSwitchOperation = switchingFromActiveStream
        lastLoadedStreamKey = streamKey
        LivePlayerSessionManager.markPlaybackLoadStarted(channel.id)
        errorMessage = null
        isPlaying = false
        isBuffering = true
        isInitialLoading = true
        hasRenderedFirstFrame = false
        actualVideoWidth = 0
        actualVideoHeight = 0
        pushLiveStatus(channel.id, LivePlaybackStatus.CONNECTING)

        // Apply quality/network ABR constraints only when changed so pipeline re-selection is skipped on channel zapping
        if (appliedTrackQualityKey != preferredQuality.key || appliedTrackNetworkTier != activeNetworkTier) {
            player.trackSelectionParameters = PlaybackQuality.applyQualityPreference(
                base = player.trackSelectionParameters,
                preference = preferredQuality,
                maxWidth = deviceBudget.defaultMaxVideoWidth,
                maxHeight = deviceBudget.defaultMaxVideoHeight,
                networkSpeedTier = activeNetworkTier
            )
            appliedTrackQualityKey = preferredQuality.key
            appliedTrackNetworkTier = activeNetworkTier
        }
        // Stop old stream first so previous buffers & frozen decoder frame clear immediately
        if (switchingFromActiveStream || player.playbackState != Player.STATE_IDLE) {
            player.stop()
        }
        val shouldStartPlaying = forceReload || userSettings.autoPlayEnabled
        if (!shouldStartPlaying) {
            isPausedByUser = true
            isBuffering = false
            isInitialLoading = false
        }
        player.setMediaItem(buildChannelMediaItem(channel), true)
        player.prepare()
        player.playWhenReady = shouldStartPlaying

        // Pre-prepare lightweight metadata only for immediate prev & next channels (no stream sockets opened)
        if (channelList.size > 1) {
            val prevIdx = if (currentIndex == 0) channelList.lastIndex else currentIndex - 1
            val nextIdx = (currentIndex + 1) % channelList.size
            LivePlayerSessionManager.prepareAdjacentMetadata(
                listOf(channelList.getOrNull(prevIdx), channelList.getOrNull(nextIdx))
            )
        }
    }

    fun trySwitchToNextLiveMirror(
        player: MediaController,
        baseChannel: Channel,
        isManual: Boolean = false
    ): Boolean {
        if (youtubeFallbackActive) return false
        if (!isManual && !com.example.playback.DeveloperDiagnosticsState.canAutoSwitchMirror(autoMirrorSwitches)) {
            Log.w("LivePlayer", "Reached max automatic mirror switches for ${baseChannel.name} (${baseChannel.id})")
            return false
        }
        val apiMirrors = com.example.data.network.IptvOrgLiveApi.findNextMirrors(baseChannel, triedMirrorUrls)
        val nextApiMirror = apiMirrors.firstOrNull()
        if (nextApiMirror != null) {
            if (nextApiMirror.referrer.isNotBlank() || nextApiMirror.userAgent.isNotBlank()) {
                com.example.data.network.IptvOrgLiveApi.registerInlineHeaders(
                    url = nextApiMirror.url,
                    referrer = nextApiMirror.referrer,
                    userAgent = nextApiMirror.userAgent
                )
            }
            val fmt = PlaybackQuality.describeStreamFormatBadge(nextApiMirror.url, baseChannel.streamFormat)
            val safeLogUrl = com.example.playback.DeveloperDiagnosticsState.redactSensitiveUrl(nextApiMirror.url)
            Log.i(
                "LivePlayer",
                "Auto-switching ${baseChannel.name} (${baseChannel.id}) to iptv-org live API mirror=$safeLogUrl quality=${nextApiMirror.quality} headers=${nextApiMirror.buildHeaders().keys}"
            )
            triedMirrorUrls = triedMirrorUrls + nextApiMirror.url.trim().lowercase()
            activeMirrorUrl = nextApiMirror.url
            activeMirrorFormat = fmt
            activeMirrorIndex += 1
            if (!isManual) autoMirrorSwitches += 1
            backupFallbackActive = true
            reconnectAttempt = 0
            triedAutoSniffFallback = false
            isBuffering = true
            isInitialLoading = true
            hasRenderedFirstFrame = false
            actualVideoWidth = 0
            actualVideoHeight = 0
            isReconnecting = false
            errorMessage = null
            val mirrorChannel = baseChannel.copy(streamUrl = nextApiMirror.url, streamFormat = fmt)
            lastLoadedStreamKey = "hls:${mirrorChannel.id}:${mirrorChannel.streamUrl}:${mirrorChannel.playbackMethod}"
            pushLiveStatus(baseChannel.id, LivePlaybackStatus.CONNECTING)
            player.stop()
            player.setMediaItem(buildChannelMediaItem(mirrorChannel), true)
            player.prepare()
            player.playWhenReady = true
            return true
        }
        val backup = backupFallbackCandidate
        if (backup != null && backup.url.trim().lowercase() !in triedMirrorUrls) {
            Log.i("LivePlayer", "Auto-switching ${baseChannel.name} (${baseChannel.id}) to verified backup HLS source")
            triedMirrorUrls = triedMirrorUrls + backup.url.trim().lowercase()
            activeMirrorUrl = backup.url
            activeMirrorFormat = backup.streamFormat
            activeMirrorIndex += 1
            if (!isManual) autoMirrorSwitches += 1
            backupFallbackActive = true
            reconnectAttempt = 0
            triedAutoSniffFallback = false
            isBuffering = true
            isInitialLoading = true
            hasRenderedFirstFrame = false
            actualVideoWidth = 0
            actualVideoHeight = 0
            isReconnecting = false
            errorMessage = null
            val backupChannel = baseChannel.copy(streamUrl = backup.url, streamFormat = backup.streamFormat)
            lastLoadedStreamKey = "hls:${backupChannel.id}:${backupChannel.streamUrl}:${backupChannel.playbackMethod}"
            pushLiveStatus(baseChannel.id, LivePlaybackStatus.CONNECTING)
            player.stop()
            player.setMediaItem(buildChannelMediaItem(backupChannel), true)
            player.prepare()
            player.playWhenReady = true
            return true
        }
        return false
    }

    // Listen to MediaController playback events once without re-registering on every channel switch
    val latestChannel by rememberUpdatedState(effectivePlaybackChannel)
    val latestRawChannel by rememberUpdatedState(currentChannel)
    val latestTryNextMirror by rememberUpdatedState(::trySwitchToNextLiveMirror)
    DisposableEffect(mediaController) {
        val player = mediaController ?: return@DisposableEffect onDispose {}
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                val buffering = playbackState == Player.STATE_BUFFERING
                if (isBuffering != buffering) {
                    isBuffering = buffering
                    if (buffering && !latestChannel.isYouTubeEmbed && !youtubeFallbackActive) {
                        sessionBufferingCount += 1
                    }
                }
                if (buffering && !latestChannel.isYouTubeEmbed && !youtubeFallbackActive) {
                    pushLiveStatus(
                        latestChannel.id,
                        if (isInitialLoading) LivePlaybackStatus.CONNECTING else LivePlaybackStatus.BUFFERING
                    )
                }
                if (playbackState == Player.STATE_READY) {
                    if (isInitialLoading) isInitialLoading = false
                    if (errorMessage != null) errorMessage = null
                    if (isReconnecting) isReconnecting = false
                    if (reconnectAttempt != 0) reconnectAttempt = 0
                    sessionLastError = null
                    if (player.isPlaying) {
                        pushLiveStatus(latestChannel.id, LivePlaybackStatus.PLAYING)
                    }
                } else if (playbackState == Player.STATE_ENDED &&
                    latestChannel.isLivePlayable &&
                    !latestChannel.isYouTubeEmbed &&
                    !youtubeFallbackActive &&
                    !isPausedByUser &&
                    !isNetworkOffline &&
                    reconnectAttempt < com.example.playback.DeveloperDiagnosticsState.MAX_AUTO_RECONNECT_PER_MIRROR
                ) {
                    reconnectAttempt += 1
                    isReconnecting = true
                    pushLiveStatus(latestChannel.id, LivePlaybackStatus.CONNECTING)
                }
            }

            override fun onIsPlayingChanged(playing: Boolean) {
                if (isPlaying != playing) isPlaying = playing
                val isDirectPlaying = playing && !latestChannel.isYouTubeEmbed && !youtubeFallbackActive
                PlaybackRuntimeState.isPlayingLive = isDirectPlaying
                PlaybackRuntimeState.notifyPipParamsChanged()
                if (playing) {
                    if (isPausedByUser) isPausedByUser = false
                    if (isInitialLoading) isInitialLoading = false
                    pushLiveStatus(latestChannel.id, LivePlaybackStatus.PLAYING)
                } else if (!latestChannel.isYouTubeEmbed && !youtubeFallbackActive && errorMessage == null && isNetworkOffline) {
                    pushLiveStatus(latestChannel.id, LivePlaybackStatus.OFFLINE)
                }
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0 &&
                    (actualVideoWidth != videoSize.width || actualVideoHeight != videoSize.height)
                ) {
                    actualVideoWidth = videoSize.width
                    actualVideoHeight = videoSize.height
                }
            }

            override fun onRenderedFirstFrame() {
                hasRenderedFirstFrame = true
                sessionFirstFrameObserved = true
                sessionLastError = null
                isInitialLoading = false
                isBuffering = false
                LivePlayerSessionManager.markFirstFrameRendered(latestChannel.id, isChannelSwitchOperation)
                pushLiveStatus(latestChannel.id, LivePlaybackStatus.PLAYING)
            }

            override fun onTracksChanged(tracks: Tracks) {
                val options = mutableListOf<VideoQualityOption>()
                options.addAll(defaultQualityOptions())
                val streamHeights = mutableListOf<VideoQualityOption>()
                for (group in tracks.groups) {
                    if (group.type == C.TRACK_TYPE_VIDEO && group.isSupported) {
                        for (i in 0 until group.length) {
                            if (group.isTrackSupported(i)) {
                                val fmt = group.getTrackFormat(i)
                                if (fmt.height > 0) {
                                    val label = PlaybackQuality.formatResolutionLabel(fmt.height)
                                    streamHeights.add(
                                        VideoQualityOption(
                                            key = "track_${fmt.height}",
                                            label = label,
                                            trackGroup = group.mediaTrackGroup,
                                            trackIndex = i,
                                            height = fmt.height
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
                val distinctTracks = streamHeights
                    .distinctBy { it.height }
                    .sortedByDescending { it.height }
                qualityOptions = options + distinctTracks
            }

            override fun onPlayerError(error: PlaybackException) {
                if (error.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW) {
                    player.seekToDefaultPosition()
                    player.prepare()
                    return
                }
                val ch = latestChannel
                val httpCode = findPlaybackHttpStatusCode(error)
                lastHttpErrorCode = httpCode
                com.example.playback.DeveloperDiagnosticsState.recordFailedRequest(
                    url = ch.streamUrl,
                    httpStatusCode = httpCode,
                    errorSummary = error.errorCodeName
                )
                val ytCandidate = MultiSourcePlaybackManager.findYouTubeCandidate(
                    MultiSourcePlaybackManager.buildSourceChain(ch, activeOverride, officialSpec)
                )
                val failure = MultiSourcePlaybackManager.classifyFailure(
                    httpStatusCode = httpCode,
                    errorCode = error.errorCode,
                    errorCodeName = error.errorCodeName,
                    isNetworkOffline = isNetworkOffline,
                    isGeoRestricted = ch.isRegionRestricted,
                    isAuthRequired = ch.isAuthRequired || ch.isPaid,
                    isEmbedDisabled = ch.healthStatus.equals("embed_disabled", ignoreCase = true),
                    isStreamOffline = ch.healthStatus.equals("vod_offline", ignoreCase = true) ||
                        ch.healthStatus.equals("video_offline", ignoreCase = true),
                    hasYouTubeFallback = ytCandidate != null
                )
                // Break HTTP 403/401 header deadlock: load iptv-org headers on demand and retry same URL once ONLY if API was not already loaded
                val errorChannelId = ch.id
                val normErrorUrl = ch.streamUrl.trim().lowercase()
                val hadApiLoaded = com.example.data.network.IptvOrgLiveApi.isLoaded
                if ((httpCode == 403 || httpCode == 401) &&
                    !hadApiLoaded &&
                    normErrorUrl.isNotEmpty() &&
                    normErrorUrl !in triedHeaderReloadUrls &&
                    !isNetworkOffline &&
                    !youtubeFallbackActive
                ) {
                    triedHeaderReloadUrls = triedHeaderReloadUrls + normErrorUrl
                    headerRetryJob?.cancel()
                    headerRetryJob = coroutineScope.launch {
                        val loaded = com.example.data.network.IptvOrgLiveApi.ensureLoaded(context.applicationContext)
                        if (loaded) apiLoadedVersion += 1
                        val stillSameChannel = isActive && isSameChannelIdentity(
                            expectedChannelId = errorChannelId,
                            expectedStreamUrl = normErrorUrl,
                            activeChannelId = latestChannel.id,
                            activeStreamUrl = latestChannel.streamUrl
                        )
                        if (!stillSameChannel) {
                            return@launch
                        }
                        val foundHeaders = if (loaded) {
                            com.example.data.network.IptvOrgLiveApi.headersForUri(ch.streamUrl)
                        } else {
                            emptyMap()
                        }
                        if (shouldRetryAfterHeaderLoad(
                                hadApiLoaded = hadApiLoaded,
                                hasFoundHeaders = foundHeaders.isNotEmpty(),
                                isSameChannel = stillSameChannel
                            )
                        ) {
                            Log.i(
                                "LivePlayer",
                                "Retrying ${ch.name} (${ch.id}) once after HTTP $httpCode with required headers=${foundHeaders.keys}"
                            )
                            isBuffering = true
                            isInitialLoading = true
                            errorMessage = null
                            pushLiveStatus(ch.id, LivePlaybackStatus.CONNECTING)
                            player.stop()
                            player.setMediaItem(buildChannelMediaItem(ch, forceAutoSniffMime = triedAutoSniffFallback), true)
                            player.prepare()
                            player.playWhenReady = true
                            return@launch
                        }
                        if (failure.shouldTryNextSource && !youtubeFallbackActive && latestTryNextMirror(player, latestRawChannel, false)) {
                            return@launch
                        }
                        if (failure.shouldTryNextSource && ytCandidate != null && !youtubeFallbackActive) {
                            player.stop()
                            player.clearMediaItems()
                            youtubeFallbackActive = true
                            isInitialLoading = false
                            isBuffering = false
                            isReconnecting = false
                            errorMessage = null
                            pushLiveStatus(ch.id, LivePlaybackStatus.CONNECTING)
                            return@launch
                        }
                        isInitialLoading = false
                        isBuffering = false
                        isReconnecting = false
                        PlaybackRuntimeState.isPlayingLive = false
                        PlaybackRuntimeState.notifyPipParamsChanged()
                        pushLiveStatus(ch.id, failure.runtimeStatus, errorText = failure.userMessageBn)
                        errorMessage = failure.userMessageBn
                        sessionLastError = failure.userMessageBn
                    }
                    return
                }
                if (httpCode != null && httpCode in PERMANENT_HTTP_ERRORS) {
                    val safeLogUrl = ch.streamUrl
                        .substringBefore('?')
                        .replace(Regex("(/live/)([^/]+)/([^/]+)(/.*)"), "$1***/***$4")
                    Log.w(
                        "LivePlayer",
                        "Permanent HTTP $httpCode for ${ch.name} (${ch.id}) url=$safeLogUrl detail=${failure.developerDetail}"
                    )
                    // Smart Multi-Source Failover: try live iptv-org API mirrors (with Referer/UA) & backup HLS before YouTube/error
                    if (failure.shouldTryNextSource && !youtubeFallbackActive && latestTryNextMirror(player, latestRawChannel, false)) {
                        return
                    }
                    // Smart Multi-Source Fallback: auto-switch to Official YouTube Embed when HLS is 404/403/410
                    if (failure.shouldTryNextSource && ytCandidate != null && !youtubeFallbackActive) {
                        Log.i(
                            "LivePlayer",
                            "Auto-switching ${ch.name} (${ch.id}) to authorized Official YouTube fallback"
                        )
                        player.stop()
                        player.clearMediaItems()
                        youtubeFallbackActive = true
                        isInitialLoading = false
                        isBuffering = false
                        isReconnecting = false
                        errorMessage = null
                        pushLiveStatus(ch.id, LivePlaybackStatus.CONNECTING)
                        return
                    }
                    isInitialLoading = false
                    isBuffering = false
                    isReconnecting = false
                    PlaybackRuntimeState.isPlayingLive = false
                    PlaybackRuntimeState.notifyPipParamsChanged()
                    pushLiveStatus(ch.id, failure.runtimeStatus)
                    errorMessage = failure.userMessageBn
                    sessionLastError = failure.userMessageBn
                    return
                }
                // Automatic demuxer fallback recovery when server sends raw TS/MP4/malformed manifest under HLS metadata
                val isParseError = error.errorCode in setOf(
                    PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
                    PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED,
                    PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
                    PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED
                )
                if (isParseError && !triedAutoSniffFallback && ch.isLivePlayable && !isNetworkOffline) {
                    triedAutoSniffFallback = true
                    isBuffering = true
                    errorMessage = null
                    pushLiveStatus(ch.id, LivePlaybackStatus.CONNECTING)
                    player.setMediaItem(buildChannelMediaItem(ch, forceAutoSniffMime = true))
                    player.prepare()
                    player.playWhenReady = true
                    return
                }
                if (userSettings.autoRetryPlayback && !isNetworkOffline && reconnectAttempt < 2) {
                    reconnectAttempt += 1
                    isInitialLoading = false
                    isReconnecting = true
                    errorMessage = null
                    pushLiveStatus(ch.id, LivePlaybackStatus.CONNECTING)
                } else {
                    Log.w(
                        "LivePlayer",
                        "Playback failed for ${ch.name} (${ch.id}): ${failure.developerDetail}"
                    )
                    if (failure.shouldTryNextSource && !youtubeFallbackActive && !isNetworkOffline && latestTryNextMirror(player, latestRawChannel, false)) {
                        return
                    }
                    if (userSettings.playbackEngineMode == com.example.settings.PlaybackEngineMode.EXOPLAYER_HYBRID &&
                        failure.shouldTryNextSource && ytCandidate != null && !youtubeFallbackActive && !isNetworkOffline
                    ) {
                        Log.i(
                            "LivePlayer",
                            "Auto-switching ${ch.name} (${ch.id}) to Official YouTube fallback after retries"
                        )
                        player.stop()
                        player.clearMediaItems()
                        youtubeFallbackActive = true
                        isInitialLoading = false
                        isBuffering = false
                        isReconnecting = false
                        errorMessage = null
                        pushLiveStatus(ch.id, LivePlaybackStatus.CONNECTING)
                        return
                    }
                    isInitialLoading = false
                    isBuffering = false
                    isReconnecting = false
                    PlaybackRuntimeState.isPlayingLive = false
                    PlaybackRuntimeState.notifyPipParamsChanged()
                    pushLiveStatus(ch.id, failure.runtimeStatus, errorText = failure.userMessageBn)
                    errorMessage = failure.userMessageBn
                    sessionLastError = failure.userMessageBn
                }
            }
        }
        player.addListener(listener)
        onDispose {
            headerRetryJob?.cancel()
            headerRetryJob = null
            player.removeListener(listener)
        }
    }

    // Lifecycle awareness: do NOT pause playback on ON_STOP when background play is enabled!
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, mediaController, backgroundPlayEnabled) {
        var pausedForBgOnly = false
        val observer = LifecycleEventObserver { _, event ->
            val player = mediaController ?: return@LifecycleEventObserver
            when (event) {
                Lifecycle.Event.ON_STOP -> {
                    val keepPlaying = backgroundPlayEnabled || PlaybackRuntimeState.isInPipMode.value
                    if (!keepPlaying && player.playWhenReady) {
                        pausedForBgOnly = true
                        player.pause()
                    }
                }
                Lifecycle.Event.ON_START -> {
                    if (pausedForBgOnly) {
                        pausedForBgOnly = false
                        player.play()
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // Monitor real device connectivity & adapt ABR bitrate smoothly between Wi-Fi and Mobile Data
    DisposableEffect(context, mediaController) {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        if (cm == null) return@DisposableEffect onDispose {}
        fun checkCurrentlyOnline(): Boolean {
            val active = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(active) ?: return false
            return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        }
        isNetworkOffline = !checkCurrentlyOnline()
        var lastNetworkHandle: Long? = runCatching { cm.activeNetwork?.networkHandle }.getOrNull()
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                view.post {
                    val wasOffline = isNetworkOffline
                    val newHandle = runCatching { network.networkHandle }.getOrNull()
                    val networkSwitched = lastNetworkHandle != null && newHandle != null && lastNetworkHandle != newHandle
                    lastNetworkHandle = newHandle
                    isNetworkOffline = false
                    val tier = LivePlayerSessionManager.classifyNetworkSpeedTier(cm.getNetworkCapabilities(network))
                    activeNetworkTier = tier
                    val player = mediaController
                    val ch = latestChannel
                    if (player != null && appliedTrackQualityKey != VideoQualityPreference.MAX_8K.key &&
                        appliedTrackNetworkTier != tier
                    ) {
                        player.trackSelectionParameters = PlaybackQuality.applyQualityPreference(
                            base = player.trackSelectionParameters,
                            preference = preferredQuality,
                            maxWidth = deviceBudget.defaultMaxVideoWidth,
                            maxHeight = deviceBudget.defaultMaxVideoHeight,
                            networkSpeedTier = tier
                        )
                        appliedTrackNetworkTier = tier
                    }
                    val needsRecovery = wasOffline || (networkSwitched && player != null && (player.playerError != null || player.playbackState == Player.STATE_IDLE))
                    if (needsRecovery) {
                        if (player != null && ch.isLivePlayable && !ch.isYouTubeEmbed && !isPausedByUser && !player.isPlaying) {
                            reconnectAttempt = 0
                            isReconnecting = false
                            errorMessage = null
                            isBuffering = true
                            player.setMediaItem(buildChannelMediaItem(ch, forceAutoSniffMime = triedAutoSniffFallback), true)
                            player.prepare()
                            player.playWhenReady = true
                        }
                    }
                }
            }

            override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                view.post {
                    val tier = LivePlayerSessionManager.classifyNetworkSpeedTier(networkCapabilities)
                    if (activeNetworkTier != tier) {
                        activeNetworkTier = tier
                        val player = mediaController
                        if (player != null && selectedQualityKey == VideoQualityPreference.AUTO.key &&
                            appliedTrackNetworkTier != tier
                        ) {
                            player.trackSelectionParameters = PlaybackQuality.applyQualityPreference(
                                base = player.trackSelectionParameters,
                                preference = VideoQualityPreference.AUTO,
                                maxWidth = deviceBudget.defaultMaxVideoWidth,
                                maxHeight = deviceBudget.defaultMaxVideoHeight,
                                networkSpeedTier = tier
                            )
                            appliedTrackNetworkTier = tier
                        }
                    }
                }
            }

            override fun onLost(network: Network) {
                if (!checkCurrentlyOnline()) {
                    view.post {
                        isNetworkOffline = true
                        if (latestChannel.isLivePlayable) {
                            errorMessage = "ইন্টারনেট সংযোগ বিচ্ছিন্ন। সংযোগ ফিরে এলে স্বয়ংক্রিয়ভাবে লাইভ চালু হবে..."
                        }
                    }
                }
            }
        }
        val request = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()
        runCatching { cm.registerNetworkCallback(request, callback) }
        onDispose {
            runCatching { cm.unregisterNetworkCallback(callback) }
        }
    }

    // Automatic stream reconnection with tight backoff on transient errors
    LaunchedEffect(isReconnecting, reconnectAttempt, effectivePlaybackChannel.id, effectivePlaybackChannel.streamUrl, mediaController, isNetworkOffline, isYouTubeChannel) {
        val player = mediaController ?: return@LaunchedEffect
        if (isReconnecting && reconnectAttempt > 0 && effectivePlaybackChannel.isLivePlayable && !isYouTubeChannel && !isNetworkOffline) {
            val backoffMs = if (lastHttpErrorCode == 429) {
                when (reconnectAttempt) {
                    1 -> 2_500L
                    2 -> 4_500L
                    else -> 6_000L
                }
            } else {
                when (reconnectAttempt) {
                    1 -> 500L
                    2 -> 1_200L
                    else -> 2_000L
                }
            }
            delay(backoffMs)
            player.setMediaItem(buildChannelMediaItem(effectivePlaybackChannel, forceAutoSniffMime = triedAutoSniffFallback), true)
            player.prepare()
            player.playWhenReady = true
            isBuffering = true
            isReconnecting = false
        }
    }

    // Prevent indefinite buffering/loading stall on dead or silent sockets (9.5s balanced failover)
    LaunchedEffect(
        currentChannel.id,
        effectivePlaybackChannel.streamUrl,
        isYouTubeChannel,
        isInitialLoading,
        isBuffering,
        isReconnecting,
        isPlaying,
        isPausedByUser,
        errorMessage,
        isNetworkOffline
    ) {
        if (effectivePlaybackChannel.isLivePlayable &&
            !isYouTubeChannel &&
            (isInitialLoading || isBuffering) &&
            !isReconnecting &&
            !isPlaying &&
            !isPausedByUser &&
            errorMessage == null &&
            !isNetworkOffline
        ) {
            val baseTimeoutMs = userSettings.connectionTimeoutSeconds.coerceIn(5, 20) * 1_000L
            val stallTimeoutMs = when (activeNetworkTier) {
                NetworkSpeedTier.SLOW_CELLULAR -> baseTimeoutMs + 3_500L
                NetworkSpeedTier.MODERATE -> baseTimeoutMs + 1_500L
                NetworkSpeedTier.FAST -> baseTimeoutMs
            }
            delay(stallTimeoutMs)
            if (userSettings.autoRetryPlayback && reconnectAttempt < 1) {
                reconnectAttempt += 1
                isInitialLoading = false
                isReconnecting = true
                pushLiveStatus(currentChannel.id, LivePlaybackStatus.CONNECTING)
            } else {
                // Lazy-load mirror index cache/API if still unloaded on failover
                if (!com.example.data.network.IptvOrgLiveApi.isLoaded) {
                    val loaded = com.example.data.network.IptvOrgLiveApi.ensureLoaded(context.applicationContext)
                    if (loaded) apiLoadedVersion += 1
                }
                if (!youtubeFallbackActive && mediaController?.let { trySwitchToNextLiveMirror(it, currentChannel) } == true) {
                    Log.w("LivePlayer", "HLS startup timeout for ${currentChannel.name} (${currentChannel.id}); switched to alternate live mirror")
                } else if (userSettings.playbackEngineMode == com.example.settings.PlaybackEngineMode.EXOPLAYER_HYBRID &&
                    youtubeFallbackCandidate != null && !youtubeFallbackActive
                ) {
                    Log.w(
                        "LivePlayer",
                        "HLS startup timeout for ${currentChannel.name} (${currentChannel.id}); switching to Official YouTube fallback"
                    )
                    mediaController?.stop()
                    mediaController?.clearMediaItems()
                    youtubeFallbackActive = true
                    isInitialLoading = false
                    isBuffering = false
                    isReconnecting = false
                    errorMessage = null
                    pushLiveStatus(currentChannel.id, LivePlaybackStatus.CONNECTING)
                } else {
                    Log.w("LivePlayer", "HLS startup timeout for ${currentChannel.name} (${currentChannel.id})")
                    isInitialLoading = false
                    isBuffering = false
                    isReconnecting = false
                    PlaybackRuntimeState.isPlayingLive = false
                    PlaybackRuntimeState.notifyPipParamsChanged()
                    val timeoutMsg = "স্ট্রিমটি লোড হতে অতিরিক্ত সময় লাগছে। নেটওয়ার্ক যাচাই করে পুনরায় চেষ্টা করুন অথবা অন্য চ্যানেল দেখুন।"
                    pushLiveStatus(currentChannel.id, LivePlaybackStatus.OFFLINE, errorText = timeoutMsg)
                    errorMessage = timeoutMsg
                    sessionLastError = timeoutMsg
                }
            }
        }
    }

    // Reset per-channel telemetry safely when switching channels without re-creating captured MutableStates
    LaunchedEffect(currentChannel.id) {
        headerRetryJob?.cancel()
        headerRetryJob = null
        sessionFirstFrameObserved = false
        sessionBufferingCount = 0
        sessionLastError = null
        sessionYtOnReady = false
        sessionYtStateCode = null
        sessionYtErrorCode = null
        zoomScale = PlayerZoomHelper.MIN_ZOOM
        zoomOffset = Offset.Zero
    }

    LaunchedEffect(isInPipMode) {
        if (isInPipMode) {
            zoomScale = PlayerZoomHelper.MIN_ZOOM
            zoomOffset = Offset.Zero
        }
    }

    LaunchedEffect(playerBoxSize) {
        if (!PlayerZoomHelper.isZoomed(zoomScale)) {
            zoomOffset = Offset.Zero
        } else if (playerBoxSize.width > 0 && playerBoxSize.height > 0) {
            val (cx, cy) = PlayerZoomHelper.clampOffset(
                offsetX = zoomOffset.x,
                offsetY = zoomOffset.y,
                scale = zoomScale,
                containerWidthPx = playerBoxSize.width.toFloat(),
                containerHeightPx = playerBoxSize.height.toFloat()
            )
            zoomOffset = Offset(cx, cy)
        }
    }

    // Load current channel when controller connects or channel changes
    LaunchedEffect(
        mediaController,
        currentChannel.id,
        currentChannel.streamUrl,
        currentChannel.youtubeVideoId,
        currentChannel.youtubeChannelId,
        currentChannel.playbackMethod,
        currentChannel.status
    ) {
        if (currentChannel.isLivePlayable) {
            onRecordWatch(currentChannel)
        }
        val player = mediaController ?: return@LaunchedEffect
        reconnectAttempt = 0
        if (player.currentMediaItem?.mediaId != currentChannel.id) {
            PlaybackRuntimeState.isPlayingLive = false
            PlaybackRuntimeState.notifyPipParamsChanged()
        }
        loadChannelStream(player, currentChannel)
    }

    // Auto-hide overlay controls during playback
    LaunchedEffect(controlsVisible, isPlaying, errorMessage, isInPipMode) {
        if (!isInPipMode && controlsVisible && isPlaying && errorMessage == null) {
            delay(4500L)
            controlsVisible = false
        }
    }

    // Sync live subtitle & preferred audio language preferences onto active player
    LaunchedEffect(mediaController, userSettings.subtitlesEnabled, userSettings.preferredAudioLanguage) {
        val player = mediaController ?: return@LaunchedEffect
        val builder = player.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(androidx.media3.common.C.TRACK_TYPE_TEXT, !userSettings.subtitlesEnabled)
        val audioLang = userSettings.preferredAudioLanguage.trim()
        if (audioLang.isNotEmpty()) {
            builder.setPreferredAudioLanguage(audioLang)
        } else {
            builder.setPreferredAudioLanguage(null)
        }
        player.trackSelectionParameters = builder.build()
    }

    // Keep screen on & handle fullscreen orientation + system bars
    DisposableEffect(isFullscreen, isInPipMode, activity, userSettings.keepScreenOn, userSettings.screenOrientationPref) {
        if (!isInPipMode && userSettings.keepScreenOn) {
            activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        val window = activity?.window
        if (window != null && !isInPipMode) {
            val controller = WindowCompat.getInsetsController(window, view)
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            if (isFullscreen) {
                activity.requestedOrientation = when (userSettings.screenOrientationPref) {
                    com.example.settings.ScreenOrientationPref.PORTRAIT -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                    com.example.settings.ScreenOrientationPref.LANDSCAPE,
                    com.example.settings.ScreenOrientationPref.AUTO_ROTATE -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                }
                controller.hide(WindowInsetsCompat.Type.systemBars())
            } else {
                activity.requestedOrientation = when (userSettings.screenOrientationPref) {
                    com.example.settings.ScreenOrientationPref.LANDSCAPE -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                    com.example.settings.ScreenOrientationPref.PORTRAIT -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                    com.example.settings.ScreenOrientationPref.AUTO_ROTATE -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                }
                controller.show(WindowInsetsCompat.Type.systemBars())
            }
        }
        onDispose {
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            activity?.window?.let { win ->
                WindowCompat.getInsetsController(win, view).show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    // Restore system brightness when exiting player screen
    DisposableEffect(activity) {
        onDispose {
            PlayerDeviceControls.restoreSystemBrightness(activity?.window)
        }
    }

    // Auto-hide gesture HUD overlay shortly after drag/tap finishes
    LaunchedEffect(gestureHudNonce) {
        if (gestureHudNonce > 0) {
            delay(950L)
            activeGestureHud = null
        }
    }

    fun updateVolumeAndBoost(targetPercent: Int, showHud: Boolean = false) {
        val applied = PlayerDeviceControls.applyVolumeAndBoost(context, targetPercent, mediaController)
        volumePercent = applied
        volume = (applied / 100f).coerceIn(0f, 2f)
        isMuted = applied == 0
        if (showHud) {
            activeGestureHud = PlayerGestureKind.VOLUME to applied
            gestureHudNonce += 1
        }
    }

    fun cycleVoiceBoostPreset() {
        val nextBoost = when {
            audioBoostPercent < 135 -> 140
            audioBoostPercent < 170 -> 175
            audioBoostPercent < 200 -> 200
            else -> 100
        }
        updateVolumeAndBoost(nextBoost, showHud = true)
    }

    fun adjustBrightnessByDelta(deltaFraction: Float) {
        val updated = PlayerDeviceControls.applyWindowBrightness(
            window = activity?.window,
            fraction = (brightnessFraction + deltaFraction).coerceIn(0.02f, 1.0f)
        )
        brightnessFraction = updated
        activeGestureHud = PlayerGestureKind.BRIGHTNESS to (updated * 100f).roundToInt().coerceIn(2, 100)
        gestureHudNonce += 1
    }

    BackHandler(enabled = isFullscreen && !isInPipMode) {
        isFullscreen = false
    }

    val related = remember(channelList, currentChannel.id) {
        channelList.asSequence()
            .filter { it.id != currentChannel.id }
            .distinctBy { it.id }
            .take(30)
            .toList()
    }

    val isCurrentFav = currentChannel.id in favoriteIds
    val actualResolutionText = remember(actualVideoWidth, actualVideoHeight) {
        PlaybackQuality.formatResolutionTier(actualVideoWidth, actualVideoHeight)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(if (isFullscreen || isInPipMode) ObsidianBlack else MaterialTheme.colorScheme.background)
            .let { if (!isFullscreen && !isInPipMode) it.safeDrawingPadding() else it }
            .testTag("live_player_screen")
    ) {
        // Video Player Surface Box
        Box(
            modifier = (if (isFullscreen || isInPipMode) {
                Modifier.fillMaxSize()
            } else {
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(
                        if (activeAspectMode == com.example.settings.AspectRatioMode.RATIO_4_3) 4f / 3f else 16f / 9f
                    )
            })
                .background(ObsidianBlack)
                .clipToBounds()
                .onSizeChanged { playerBoxSize = it }
                .pointerInput(isInPipMode, isYouTubeChannel, userSettings.playerGesturesEnabled) {
                    if (isInPipMode || isYouTubeChannel) return@pointerInput
                    detectTapGestures(
                        onTap = { controlsVisible = !controlsVisible },
                        onDoubleTap = {
                            if (!userSettings.playerGesturesEnabled) return@detectTapGestures
                            val nextScale = PlayerZoomHelper.nextDoubleTapScale(zoomScale)
                            zoomScale = nextScale
                            if (!PlayerZoomHelper.isZoomed(nextScale)) {
                                zoomOffset = Offset.Zero
                            } else {
                                val w = playerBoxSize.width.coerceAtLeast(size.width).toFloat()
                                val h = playerBoxSize.height.coerceAtLeast(size.height).toFloat()
                                val (cx, cy) = PlayerZoomHelper.clampOffset(zoomOffset.x, zoomOffset.y, nextScale, w, h)
                                zoomOffset = Offset(cx, cy)
                            }
                            controlsVisible = true
                        }
                    )
                }
                .pointerInput(mediaController, isInPipMode, isYouTubeChannel, playerBoxSize, userSettings.playerGesturesEnabled) {
                    if (isInPipMode || isYouTubeChannel || !userSettings.playerGesturesEnabled) return@pointerInput
                    awaitEachGesture {
                        val firstDown = awaitFirstDown(requireUnconsumed = false)
                        val widthPx = playerBoxSize.width.coerceAtLeast(size.width).coerceAtLeast(2).toFloat()
                        val heightPx = playerBoxSize.height.coerceAtLeast(size.height).coerceAtLeast(180).toFloat()
                        val dragRightSide = firstDown.position.x >= (widthPx / 2f)
                        var dragBrightness = brightnessFraction
                        var dragVolume = PlayerDeviceControls.readEffectiveVolumeBoostPercent(context, mediaController) / 100f
                        var gestureMode = 0 // 0 = undecided, 1 = vertical brightness/vol, 2 = zoom/pan
                        var accumulatedDy = 0f

                        do {
                            val event = awaitPointerEvent()
                            val activePointers = event.changes.count { it.pressed }

                            if (activePointers >= 2) {
                                // Two-finger pinch-to-zoom & pan takes priority anytime
                                gestureMode = 2
                                val zoomChange = event.calculateZoom()
                                val panChange = event.calculatePan()
                                val newScale = PlayerZoomHelper.clampScale(zoomScale * zoomChange)
                                zoomScale = newScale
                                if (PlayerZoomHelper.isZoomed(newScale)) {
                                    val (cx, cy) = PlayerZoomHelper.clampOffset(
                                        zoomOffset.x + panChange.x,
                                        zoomOffset.y + panChange.y,
                                        newScale,
                                        widthPx,
                                        heightPx
                                    )
                                    zoomOffset = Offset(cx, cy)
                                } else {
                                    zoomOffset = Offset.Zero
                                }
                                event.changes.forEach { if (it.positionChanged()) it.consume() }
                            } else if (activePointers == 1 && gestureMode != 2) {
                                val change = event.changes.firstOrNull { it.pressed } ?: continue
                                val delta = change.position - change.previousPosition
                                if (delta == Offset.Zero) continue

                                if (PlayerZoomHelper.isZoomed(zoomScale)) {
                                    // Pan smoothly when zoomed in
                                    gestureMode = 2
                                    val (cx, cy) = PlayerZoomHelper.clampOffset(
                                        zoomOffset.x + delta.x,
                                        zoomOffset.y + delta.y,
                                        zoomScale,
                                        widthPx,
                                        heightPx
                                    )
                                    zoomOffset = Offset(cx, cy)
                                    change.consume()
                                } else {
                                    // Preserve existing left/right vertical brightness & volume swipe when unzoomed
                                    accumulatedDy += delta.y
                                    if (gestureMode == 0 && abs(accumulatedDy) > viewConfiguration.touchSlop * 0.6f && abs(delta.y) >= abs(delta.x)) {
                                        gestureMode = 1
                                    }
                                    if (gestureMode == 1) {
                                        change.consume()
                                        val normDelta = -delta.y / (heightPx * 0.72f)
                                        if (dragRightSide) {
                                            dragVolume = (dragVolume + normDelta * 2.0f).coerceIn(0f, 2.0f)
                                            updateVolumeAndBoost((dragVolume * 100f).roundToInt(), showHud = true)
                                        } else {
                                            dragBrightness = (dragBrightness + normDelta).coerceIn(0.02f, 1.0f)
                                            brightnessFraction = PlayerDeviceControls.applyWindowBrightness(activity?.window, dragBrightness)
                                            activeGestureHud = PlayerGestureKind.BRIGHTNESS to (brightnessFraction * 100f).roundToInt().coerceIn(2, 100)
                                            gestureHudNonce += 1
                                        }
                                    }
                                }
                            }
                        } while (event.changes.any { it.pressed })
                    }
                }
        ) {
            if (isYouTubeChannel) {
                YouTubeLivePlayerSection(
                    channel = currentChannel,
                    isFullscreen = isFullscreen,
                    hasNextChannel = channelList.size > 1,
                    onBack = {
                        if (isFullscreen) isFullscreen = false else onBack()
                    },
                    onToggleFullscreen = { isFullscreen = !isFullscreen },
                    onNextChannel = {
                        if (channelList.size > 1) {
                            val nextIdx = (currentIndex + 1) % channelList.size
                            currentChannelId = channelList[nextIdx].id
                        }
                    },
                    onFirstFramePlaying = {
                        sessionFirstFrameObserved = true
                        hasRenderedFirstFrame = true
                        sessionLastError = null
                        pushLiveStatus(currentChannel.id, LivePlaybackStatus.PLAYING)
                    },
                    onBufferingEvent = {
                        sessionBufferingCount += 1
                        pushLiveStatus(currentChannel.id, LivePlaybackStatus.BUFFERING)
                    },
                    onPlaybackError = { ytErr ->
                        sessionLastError = ytErr
                    },
                    onBrightnessDelta = { delta -> adjustBrightnessByDelta(delta) },
                    onVolumeDelta = { delta ->
                        val step = (delta * 200f).roundToInt()
                        if (step != 0) {
                            updateVolumeAndBoost((volumePercent + step).coerceIn(0, 200), showHud = true)
                        }
                    },
                    isNetworkOffline = isNetworkOffline,
                    portalUrl = officialSpec?.portalUrl.orEmpty(),
                    onPlaybackModeChanged = { mode ->
                        ytPlaybackMode = mode
                        val mappedStatus = when (mode) {
                            YouTubePlaybackMode.LIVE_NOW,
                            YouTubePlaybackMode.PLAYING,
                            YouTubePlaybackMode.IN_APP_LIVE -> LivePlaybackStatus.PLAYING
                            YouTubePlaybackMode.LOADING -> LivePlaybackStatus.CONNECTING
                            YouTubePlaybackMode.BUFFERING -> LivePlaybackStatus.BUFFERING
                            YouTubePlaybackMode.OFFLINE,
                            YouTubePlaybackMode.LIVE_ENDED,
                            YouTubePlaybackMode.TEMPORARILY_UNAVAILABLE,
                            YouTubePlaybackMode.UNAVAILABLE -> LivePlaybackStatus.OFFLINE
                            YouTubePlaybackMode.EXTERNAL_YOUTUBE_ONLY,
                            YouTubePlaybackMode.EMBED_NOT_ALLOWED -> LivePlaybackStatus.YOUTUBE_AVAILABLE
                            YouTubePlaybackMode.ERROR_RETRYABLE -> LivePlaybackStatus.STREAM_ERROR
                            YouTubePlaybackMode.PAUSED -> LivePlaybackStatus.YOUTUBE_AVAILABLE
                        }
                        pushLiveStatus(currentChannel.id, mappedStatus)
                    },
                    onTelemetryEvent = { ev ->
                        if (ev.onReadyFired) sessionYtOnReady = true
                        if (ev.stateCode != null) sessionYtStateCode = ev.stateCode
                        if (ev.firstFrameConfirmed || ev.stateCode == 1) {
                            sessionYtErrorCode = null
                        } else if (ev.errorCode != null) {
                            sessionYtErrorCode = ev.errorCode
                        }
                        val targetChannelId = currentChannel.id
                        val targetChannelName = currentChannel.name
                        coroutineScope.launch {
                            preferences.recordYouTubeTelemetry(
                                channelId = targetChannelId,
                                channelName = targetChannelName,
                                onReadyFired = ev.onReadyFired,
                                stateCode = ev.stateCode,
                                errorCode = ev.errorCode,
                                errorMessage = ev.errorMessage,
                                firstFrameConfirmed = ev.firstFrameConfirmed,
                                isBufferingEvent = ev.isBufferingEvent
                            )
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            } else {
            mediaController?.let { player ->
                val frameModifier = when (activeAspectMode) {
                    com.example.settings.AspectRatioMode.RATIO_16_9 -> if (isFullscreen) {
                        Modifier.align(Alignment.Center).aspectRatio(16f / 9f)
                    } else {
                        Modifier.fillMaxSize()
                    }
                    com.example.settings.AspectRatioMode.RATIO_4_3 -> if (isFullscreen) {
                        Modifier.align(Alignment.Center).aspectRatio(4f / 3f)
                    } else {
                        Modifier.fillMaxSize()
                    }
                    else -> Modifier.fillMaxSize()
                }
                ContentFrame(
                    player = player,
                    modifier = frameModifier
                        .graphicsLayer {
                            scaleX = zoomScale
                            scaleY = zoomScale
                            translationX = zoomOffset.x
                            translationY = zoomOffset.y
                        },
                    contentScale = if (isCropFill) ContentScale.Crop else ContentScale.Fit
                )
            }

            // Zoom level badge + quick Reset chip when zoomed in
            if (!isInPipMode && PlayerZoomHelper.isZoomed(zoomScale)) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = DeepNavy.copy(alpha = 0.86f),
                    border = BorderStroke(1.dp, ElectricBlueBright.copy(alpha = 0.65f)),
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = if (controlsVisible) 58.dp else 12.dp)
                        .minimumInteractiveComponentSize()
                        .clickable {
                            zoomScale = PlayerZoomHelper.MIN_ZOOM
                            zoomOffset = Offset.Zero
                        }
                        .testTag("player_zoom_reset_chip")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ZoomOutMap,
                            contentDescription = stringResource(R.string.cd_zoom_reset),
                            tint = ElectricBlueBright,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "${PlayerZoomHelper.formatZoomLabel(zoomScale)} • Reset",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = CrispWhite
                        )
                    }
                }
            }

            // Buffering / Reconnecting Overlay: hides frozen previous-channel frame until new first frame renders
            if (!isInPipMode && (!hasRenderedFirstFrame || isBuffering || isReconnecting) && errorMessage == null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            if (!hasRenderedFirstFrame) ObsidianBlack
                            else ObsidianBlack.copy(alpha = 0.48f)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (!hasRenderedFirstFrame) {
                            ChannelLogoAvatar(
                                logoUrl = currentChannel.logoUrl,
                                channelName = currentChannel.name,
                                size = 46.dp
                            )
                        }
                        CircularProgressIndicator(
                            color = ElectricBlueBright,
                            strokeWidth = 3.dp,
                            modifier = Modifier
                                .size(38.dp)
                                .testTag(if (isInitialLoading || !hasRenderedFirstFrame) "player_loading_indicator" else "player_buffering_indicator")
                        )
                        Text(
                            text = when {
                                isReconnecting -> "পুনরায় সংযোগ হচ্ছে ($reconnectAttempt/2)..."
                                isInitialLoading || !hasRenderedFirstFrame -> "${currentChannel.name} চালু হচ্ছে..."
                                else -> "বাফার হচ্ছে..."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = CrispWhite
                        )
                    }
                }
            }

            // Playback Error Overlay
            if (!isInPipMode && errorMessage != null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(ObsidianBlack.copy(alpha = 0.90f))
                        .padding(16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = if (currentChannel.isAuthRequired) Icons.Filled.Lock else Icons.Filled.Warning,
                            contentDescription = null,
                            tint = if (currentChannel.isAuthRequired) AmberWarning else LivePulseRed,
                            modifier = Modifier.size(34.dp)
                        )
                        Text(
                            text = errorMessage ?: "Playback error",
                            style = MaterialTheme.typography.bodySmall,
                            color = CrispWhite,
                            textAlign = TextAlign.Center
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            val showBroadcasterButtons = !isYouTubeChannel &&
                                (OfficialBroadcasterIntegration.isDesignatedBroadcaster(currentChannel.id) || activeOverride != null)
                            if (showBroadcasterButtons && officialSpec != null) {
                                val spec = officialSpec
                                Button(
                                    onClick = {
                                        runCatching { uriHandler.openUri(spec.portalUrl) }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = AmberWarning),
                                    modifier = Modifier.testTag("player_official_portal_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                        contentDescription = "Open official portal",
                                        tint = ObsidianBlack,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text(
                                        text = if (spec.portalUrl.contains("/channel/", ignoreCase = true)) {
                                            "Official Channel Page"
                                        } else {
                                            "Official Portal"
                                        },
                                        color = ObsidianBlack
                                    )
                                }
                                Button(
                                    onClick = { showOfficialIntegrationDialog = true },
                                    colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue),
                                    modifier = Modifier.testTag("player_bind_authorized_stream_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Lock,
                                        contentDescription = "Connect authorized stream",
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text("Authorized Stream")
                                }
                            }
                            Button(
                                onClick = {
                                    reconnectAttempt = 0
                                    activeMirrorUrl = ""
                                    backupFallbackActive = false
                                    triedMirrorUrls = if (currentChannel.streamUrl.isNotBlank()) {
                                        setOf(currentChannel.streamUrl.trim().lowercase())
                                    } else {
                                        emptySet()
                                    }
                                    mediaController?.let { loadChannelStream(it, currentChannel, forceReload = true) }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue),
                                modifier = Modifier.testTag("player_reconnect_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Refresh,
                                    contentDescription = stringResource(R.string.cd_reconnect),
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Reconnect")
                            }
                            Button(
                                onClick = {
                                    val player = mediaController ?: return@Button
                                    if (availableApiMirrorCount > 0) {
                                        trySwitchToNextLiveMirror(player, currentChannel, isManual = true)
                                    } else {
                                        coroutineScope.launch {
                                            isRefreshingMirrorApi = true
                                            val ok = com.example.data.network.IptvOrgLiveApi.ensureLoaded(
                                                context.applicationContext,
                                                forceRefresh = true
                                            )
                                            isRefreshingMirrorApi = false
                                            if (ok) {
                                                apiLoadedVersion += 1
                                                val switched = trySwitchToNextLiveMirror(player, currentChannel, isManual = true)
                                                if (!switched) {
                                                    triedMirrorUrls = emptySet()
                                                    activeMirrorIndex = 0
                                                    val retried = trySwitchToNextLiveMirror(player, currentChannel, isManual = true)
                                                    if (!retried) {
                                                        errorMessage = "অফিসিয়াল Live API-তে এই চ্যানেলের নতুন চালু স্ট্রিম পাওয়া যায়নি। অন্য চ্যানেল দেখুন।"
                                                    }
                                                }
                                            } else {
                                                errorMessage = "Live API রিফ্রেশ করা যায়নি। ইন্টারনেট সংযোগ যাচাই করে আবার চেষ্টা করুন।"
                                            }
                                        }
                                    }
                                },
                                enabled = !isRefreshingMirrorApi,
                                colors = ButtonDefaults.buttonColors(containerColor = SoftPurple),
                                modifier = Modifier.testTag("player_refresh_api_button")
                            ) {
                                if (isRefreshingMirrorApi) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = CrispWhite
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Filled.Refresh,
                                        contentDescription = "Try next live mirror from API",
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    when {
                                        isRefreshingMirrorApi -> "Syncing..."
                                        availableApiMirrorCount > 0 -> "Next Mirror ($availableApiMirrorCount)"
                                        else -> "Refresh Live API"
                                    }
                                )
                            }
                            if (youtubeFallbackCandidate != null) {
                                Button(
                                    onClick = {
                                        mediaController?.stop()
                                        mediaController?.clearMediaItems()
                                        youtubeFallbackActive = true
                                        isInitialLoading = false
                                        isBuffering = false
                                        isReconnecting = false
                                        errorMessage = null
                                        pushLiveStatus(currentChannel.id, LivePlaybackStatus.CONNECTING)
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = LivePulseRed),
                                    modifier = Modifier.testTag("player_error_youtube_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.PlayArrow,
                                        contentDescription = "Watch via Official YouTube Live Embed",
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text("Play YouTube Live")
                                }
                            } else {
                                val ytFallbackUrl = currentChannel.bestYouTubeWatchUrl()
                                if (ytFallbackUrl.isNotBlank()) {
                                    Button(
                                        onClick = { runCatching { uriHandler.openUri(ytFallbackUrl) } },
                                        colors = ButtonDefaults.buttonColors(containerColor = LivePulseRed),
                                        modifier = Modifier.testTag("player_error_youtube_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                            contentDescription = "Open official YouTube channel",
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(5.dp))
                                        Text("Official YouTube")
                                    }
                                }
                            }
                            if (channelList.size > 1) {
                                Button(
                                    onClick = {
                                        val nextIdx = (currentIndex + 1) % channelList.size
                                        currentChannelId = channelList[nextIdx].id
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = DeepNavy),
                                    modifier = Modifier.testTag("player_error_next_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.SkipNext,
                                        contentDescription = stringResource(R.string.cd_next_channel),
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Next")
                                }
                            }
                        }
                    }
                }
            }

            // Interactive Player Controls Overlay (strictly hidden in PiP mode)
            androidx.compose.animation.AnimatedVisibility(
                visible = !isInPipMode && (controlsVisible || errorMessage != null),
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.fillMaxSize()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    ObsidianBlack.copy(alpha = 0.78f),
                                    Color.Transparent,
                                    ObsidianBlack.copy(alpha = 0.84f)
                                )
                            )
                        )
                        .padding(10.dp)
                ) {
                    // Top Controls Row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.TopCenter),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            IconButton(
                                onClick = {
                                    if (isFullscreen) isFullscreen = false else onBack()
                                },
                                modifier = Modifier.testTag("player_back_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = stringResource(R.string.cd_back),
                                    tint = CrispWhite
                                )
                            }
                            ChannelLogoAvatar(
                                logoUrl = currentChannel.logoUrl,
                                channelName = currentChannel.name,
                                size = 34.dp
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = currentChannel.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = CrispWhite,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${currentChannel.countryName} • ${currentChannel.category}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = CrispWhite,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            when {
                                errorMessage != null -> {
                                    val pillColor = when {
                                        currentChannel.isAuthRequired -> AmberWarning
                                        currentChannel.isUnverified -> MaterialTheme.colorScheme.onSurfaceVariant
                                        else -> LivePulseRed
                                    }
                                    val pillText = when {
                                        currentChannel.isAuthRequired -> "AUTH REQ"
                                        currentChannel.isInvalidUrl -> "INVALID URL"
                                        currentChannel.isUnverified -> "UNVERIFIED"
                                        else -> "ERROR"
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = pillColor.copy(alpha = 0.24f),
                                        border = BorderStroke(1.dp, pillColor.copy(alpha = 0.7f))
                                    ) {
                                        Text(
                                            text = pillText,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = CrispWhite,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                                isReconnecting -> {
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = AmberWarning.copy(alpha = 0.24f)
                                    ) {
                                        Text(
                                            text = "RETRY $reconnectAttempt/${com.example.playback.DeveloperDiagnosticsState.MAX_AUTO_RECONNECT_PER_MIRROR}",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = AmberWarning,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                                isInitialLoading -> {
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = ElectricBlue.copy(alpha = 0.25f)
                                    ) {
                                        Text(
                                            text = "LOADING",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = ElectricBlueBright,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                                isBuffering -> {
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = ElectricBlue.copy(alpha = 0.25f)
                                    ) {
                                        Text(
                                            text = "BUFFERING",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = ElectricBlueBright,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                                isPausedByUser || !isPlaying -> {
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = DeepNavy.copy(alpha = 0.85f),
                                        border = BorderStroke(1.dp, CrispWhite.copy(alpha = 0.35f))
                                    ) {
                                        Text(
                                            text = "PAUSED",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = CrispWhite,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                                else -> LivePulseBadge()
                            }

                            if (supportsPip && currentChannel.isLivePlayable) {
                                IconButton(
                                    onClick = {
                                        (activity as? MainActivity)?.enterLivePipMode()
                                    },
                                    modifier = Modifier.testTag("player_pip_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.PictureInPictureAlt,
                                        contentDescription = stringResource(R.string.cd_pip),
                                        tint = CrispWhite
                                    )
                                }
                            }

                            Box {
                                IconButton(
                                    onClick = { showQualityMenu = true },
                                    modifier = Modifier.testTag("player_quality_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.HighQuality,
                                        contentDescription = stringResource(R.string.cd_quality),
                                        tint = if (selectedQualityKey == VideoQualityPreference.MAX_8K.key) {
                                            ElectricBlueBright
                                        } else {
                                            CrispWhite
                                        }
                                    )
                                }
                                DropdownMenu(
                                    expanded = showQualityMenu,
                                    onDismissRequest = { showQualityMenu = false }
                                ) {
                                    qualityOptions.forEach { option ->
                                        val isSelected = option.key == selectedQualityKey
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    text = if (isSelected) "✓ ${option.label}" else option.label,
                                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                                                )
                                            },
                                            onClick = {
                                                selectedQualityKey = option.key
                                                selectedQualityShortLabel = option.preference?.shortLabel
                                                    ?: option.label
                                                mediaController?.let { player ->
                                                    if (option.preference != null) {
                                                        player.trackSelectionParameters =
                                                            PlaybackQuality.applyQualityPreference(
                                                                player.trackSelectionParameters,
                                                                option.preference
                                                            )
                                                        coroutineScope.launch {
                                                            preferences.setPreferredQuality(option.preference)
                                                        }
                                                    } else if (option.trackGroup != null) {
                                                        player.trackSelectionParameters =
                                                            player.trackSelectionParameters.buildUpon()
                                                                .setForceHighestSupportedBitrate(false)
                                                                .setMaxVideoSize(
                                                                    PlaybackQuality.MAX_8K_WIDTH,
                                                                    PlaybackQuality.MAX_8K_HEIGHT
                                                                )
                                                                .setOverrideForType(
                                                                    TrackSelectionOverride(
                                                                        option.trackGroup,
                                                                        option.trackIndex
                                                                    )
                                                                )
                                                                .build()
                                                    }
                                                }
                                                showQualityMenu = false
                                            }
                                        )
                                    }
                                }
                            }

                            IconButton(
                                onClick = { onToggleFavorite(currentChannel) },
                                modifier = Modifier.testTag("player_favorite_button")
                            ) {
                                Icon(
                                    imageVector = if (isCurrentFav) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                                    contentDescription = stringResource(R.string.cd_favorite),
                                    tint = if (isCurrentFav) LivePulseRed else CrispWhite
                                )
                            }
                        }
                    }

                    // Center Transport Row (Previous, Play/Pause, Next) — avoid overlapping spinner during startup
                    if (errorMessage == null && !isInitialLoading && !isReconnecting) {
                        Row(
                            modifier = Modifier.align(Alignment.Center),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(20.dp)
                        ) {
                            IconButton(
                                onClick = {
                                    if (channelList.size > 1) {
                                        val prevIdx = if (currentIndex == 0) channelList.lastIndex else currentIndex - 1
                                        currentChannelId = channelList[prevIdx].id
                                    }
                                },
                                enabled = channelList.size > 1,
                                modifier = Modifier.testTag("player_previous_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.SkipPrevious,
                                    contentDescription = stringResource(R.string.cd_previous_channel),
                                    tint = if (channelList.size > 1) CrispWhite else CrispWhite.copy(alpha = 0.35f),
                                    modifier = Modifier.size(34.dp)
                                )
                            }

                            if (!isBuffering) {
                                Surface(
                                    shape = CircleShape,
                                    color = ElectricBlue.copy(alpha = 0.9f),
                                    modifier = Modifier.size(56.dp)
                                ) {
                                    IconButton(
                                        onClick = {
                                            mediaController?.let { player ->
                                                if (player.isPlaying) {
                                                    isPausedByUser = true
                                                    player.pause()
                                                } else {
                                                    isPausedByUser = false
                                                    if (player.playbackState == Player.STATE_IDLE ||
                                                        player.playbackState == Player.STATE_ENDED
                                                    ) {
                                                        player.prepare()
                                                    }
                                                    player.play()
                                                }
                                            }
                                        },
                                        modifier = Modifier.testTag("player_play_pause_button")
                                    ) {
                                        Icon(
                                            imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                            contentDescription = stringResource(R.string.cd_play_pause),
                                            tint = CrispWhite,
                                            modifier = Modifier.size(32.dp)
                                        )
                                    }
                                }
                            } else {
                                Spacer(modifier = Modifier.width(56.dp))
                            }

                            IconButton(
                                onClick = {
                                    if (channelList.size > 1) {
                                        val nextIdx = (currentIndex + 1) % channelList.size
                                        currentChannelId = channelList[nextIdx].id
                                    }
                                },
                                enabled = channelList.size > 1,
                                modifier = Modifier.testTag("player_next_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.SkipNext,
                                    contentDescription = stringResource(R.string.cd_next_channel),
                                    tint = if (channelList.size > 1) CrispWhite else CrispWhite.copy(alpha = 0.35f),
                                    modifier = Modifier.size(34.dp)
                                )
                            }
                        }
                    }

                    // Bottom Controls Row (Volume & 200% Boost, Voice+ Chip, Quality, Aspect, Fullscreen)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.BottomCenter),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                IconButton(
                                    onClick = {
                                        if (isMuted || volumePercent == 0) {
                                            updateVolumeAndBoost(audioBoostPercent.coerceAtLeast(120), showHud = true)
                                        } else {
                                            updateVolumeAndBoost(0, showHud = true)
                                        }
                                    },
                                    modifier = Modifier.testTag("player_mute_button")
                                ) {
                                    Icon(
                                        imageVector = if (isMuted || volumePercent == 0) {
                                            Icons.AutoMirrored.Filled.VolumeOff
                                        } else {
                                            Icons.AutoMirrored.Filled.VolumeUp
                                        },
                                        contentDescription = stringResource(R.string.cd_mute),
                                        tint = if (volumePercent > 100) EmeraldOnline else CrispWhite
                                    )
                                }
                                Slider(
                                    value = if (isMuted) 0f else (volumePercent / 100f).coerceIn(0f, 2f),
                                    onValueChange = { newVal ->
                                        updateVolumeAndBoost((newVal * 100f).roundToInt(), showHud = true)
                                    },
                                    valueRange = 0f..2f,
                                    modifier = Modifier
                                        .width(96.dp)
                                        .testTag("player_volume_slider"),
                                    colors = SliderDefaults.colors(
                                        thumbColor = if (volumePercent > 100) EmeraldOnline else ElectricBlueBright,
                                        activeTrackColor = if (volumePercent > 100) EmeraldOnline else ElectricBlue,
                                        inactiveTrackColor = CrispWhite.copy(alpha = 0.3f)
                                    )
                                )
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (audioBoostPercent > 100) EmeraldOnline.copy(alpha = 0.22f) else DeepNavy.copy(alpha = 0.85f),
                                    border = BorderStroke(
                                        1.dp,
                                        if (audioBoostPercent > 100) EmeraldOnline.copy(alpha = 0.75f) else CrispWhite.copy(alpha = 0.35f)
                                    ),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clickable { cycleVoiceBoostPreset() }
                                        .testTag("player_voice_boost_chip")
                                ) {
                                    Text(
                                        text = "${volumePercent}%",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (volumePercent > 100) EmeraldOnline else CrispWhite,
                                        maxLines = 1,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                                    )
                                }
                            }

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                val badgeText = if (actualVideoHeight > 0) {
                                    "$selectedQualityShortLabel • ${PlaybackQuality.formatResolutionLabel(actualVideoHeight)}"
                                } else {
                                    "$selectedQualityShortLabel • ${currentChannel.streamFormat}"
                                }
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = DeepNavy.copy(alpha = 0.85f),
                                    border = BorderStroke(1.dp, ElectricBlue.copy(alpha = 0.55f)),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clickable { showQualityMenu = true }
                                        .testTag("player_quality_badge")
                                ) {
                                    Text(
                                        text = badgeText,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = CrispWhite,
                                        maxLines = 1,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        val nextScale = PlayerZoomHelper.nextQuickZoomStep(zoomScale)
                                        zoomScale = nextScale
                                        if (!PlayerZoomHelper.isZoomed(nextScale)) {
                                            zoomOffset = Offset.Zero
                                        }
                                    },
                                    modifier = Modifier.testTag("player_zoom_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.ZoomIn,
                                        contentDescription = stringResource(R.string.cd_zoom_in),
                                        tint = if (PlayerZoomHelper.isZoomed(zoomScale)) ElectricBlueBright else CrispWhite
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        val values = com.example.settings.AspectRatioMode.entries
                                        val nextIdx = (values.indexOf(activeAspectMode) + 1) % values.size
                                        activeAspectMode = values[nextIdx]
                                    },
                                    modifier = Modifier.testTag("player_aspect_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.AspectRatio,
                                        contentDescription = activeAspectMode.label,
                                        tint = if (activeAspectMode != com.example.settings.AspectRatioMode.FIT) ElectricBlueBright else CrispWhite
                                    )
                                }
                                IconButton(
                                    onClick = { isFullscreen = !isFullscreen },
                                    modifier = Modifier.testTag("player_fullscreen_button")
                                ) {
                                    Icon(
                                        imageVector = if (isFullscreen) Icons.Filled.FullscreenExit else Icons.Filled.Fullscreen,
                                        contentDescription = stringResource(R.string.cd_fullscreen),
                                        tint = CrispWhite
                                    )
                                }
                            }
                        }
                        Text(
                            text = if (PlayerZoomHelper.isZoomed(zoomScale)) {
                                "Zoom ${PlayerZoomHelper.formatZoomLabel(zoomScale)} • Drag to pan  |  Double-tap or tap Reset"
                            } else {
                                "Pinch / Double-tap: Zoom  |  Left: Brightness  |  Right: Volume"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = CrispWhite.copy(alpha = 0.72f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 10.dp)
                        )
                    }
                }
            }
            }

            // Center Brightness / Volume+ Gesture HUD (works for both ExoPlayer and YouTube embed)
            val hudData = activeGestureHud
            Box(modifier = Modifier.align(Alignment.Center)) {
                androidx.compose.animation.AnimatedVisibility(
                    visible = hudData != null && !isInPipMode,
                    enter = fadeIn(),
                    exit = fadeOut()
                ) {
                    if (hudData != null) {
                        PlayerGestureHud(
                            kind = hudData.first,
                            percent = hudData.second
                        )
                    }
                }
            }
        }

        // Below Video Details & Playlist (hidden in fullscreen and PiP)
        if (!isFullscreen && !isInPipMode) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    Card(
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                ChannelLogoAvatar(
                                    logoUrl = currentChannel.logoUrl,
                                    channelName = currentChannel.name,
                                    size = 56.dp
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = currentChannel.name,
                                        style = MaterialTheme.typography.titleLarge
                                    )
                                    Text(
                                        text = "${currentChannel.countryName} • ${currentChannel.category} • ${currentChannel.language}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (currentChannel.description.isNotBlank()) {
                                        Text(
                                            text = currentChannel.description,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(top = 4.dp)
                                        )
                                    }
                                }
                            }
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                itemVerticalAlignment = Alignment.CenterVertically
                            ) {
                                val statusText = currentLiveStatus.labelEn
                                val statusColor = when (currentLiveStatus) {
                                    LivePlaybackStatus.PLAYING -> EmeraldOnline
                                    LivePlaybackStatus.YOUTUBE_AVAILABLE -> AmberWarning
                                    LivePlaybackStatus.CONNECTING,
                                    LivePlaybackStatus.BUFFERING -> ElectricBlueBright
                                    LivePlaybackStatus.OFFLINE,
                                    LivePlaybackStatus.STREAM_ERROR -> LivePulseRed
                                }
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = statusColor.copy(alpha = 0.16f),
                                    modifier = Modifier.testTag("player_info_status_badge")
                                ) {
                                    Text(
                                        text = statusText,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = statusColor,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                                val formatBadge = remember(
                                    currentChannel.streamUrl,
                                    currentChannel.streamFormat,
                                    currentChannel.playbackMethod
                                ) {
                                    PlaybackQuality.describeStreamFormatBadge(currentChannel.streamUrl, currentChannel.streamFormat)
                                }
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = (if (isYouTubeChannel) LivePulseRed else ElectricBlue).copy(alpha = 0.16f)
                                ) {
                                    Text(
                                        text = when {
                                            isYouTubeChannel -> "YouTube IFrame Embed • Official"
                                            actualVideoHeight > 0 && hasRenderedFirstFrame ->
                                                "Playing $actualResolutionText • $formatBadge"
                                            actualVideoHeight > 0 ->
                                                "$actualResolutionText • $formatBadge"
                                            isPlaying ->
                                                "Audio/Live • $formatBadge"
                                            else ->
                                                "Direct HLS • $formatBadge"
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (isYouTubeChannel) LivePulseRed else ElectricBlueBright,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                                if (!isYouTubeChannel) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = (if (backgroundPlayEnabled) EmeraldOnline else MaterialTheme.colorScheme.onSurfaceVariant).copy(alpha = 0.16f)
                                    ) {
                                        Text(
                                            text = if (backgroundPlayEnabled) "BG Play & PiP ON" else "BG Play OFF",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (backgroundPlayEnabled) EmeraldOnline else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                                if (youtubeFallbackCandidate != null && rawCurrentChannel.isLivePlayable) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = (if (isYouTubeChannel) ElectricBlue else LivePulseRed).copy(alpha = 0.16f),
                                        border = BorderStroke(1.dp, (if (isYouTubeChannel) ElectricBlue else LivePulseRed).copy(alpha = 0.6f)),
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .clickable {
                                                if (isYouTubeChannel) {
                                                    youtubeFallbackActive = false
                                                    mediaController?.let { loadChannelStream(it, currentChannel, forceReload = true) }
                                                } else {
                                                    mediaController?.stop()
                                                    mediaController?.clearMediaItems()
                                                    youtubeFallbackActive = true
                                                }
                                            }
                                            .testTag("player_source_switch_chip")
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                        ) {
                                            Icon(
                                                imageVector = if (isYouTubeChannel) Icons.Filled.PlayArrow else Icons.AutoMirrored.Filled.OpenInNew,
                                                contentDescription = if (isYouTubeChannel) "Switch to Direct HLS" else "Switch to YouTube Live",
                                                tint = if (isYouTubeChannel) ElectricBlueBright else LivePulseRed,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Text(
                                                text = if (isYouTubeChannel) "Direct HLS-এ দেখুন" else "YouTube Live-এ দেখুন",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = if (isYouTubeChannel) ElectricBlueBright else LivePulseRed
                                            )
                                        }
                                    }
                                }
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = ElectricBlue.copy(alpha = 0.16f)
                                ) {
                                    Text(
                                        text = "${currentChannel.viewCount} views",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = ElectricBlueBright,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                                if (!isYouTubeChannel) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = EmeraldOnline.copy(alpha = 0.15f),
                                        border = BorderStroke(1.dp, EmeraldOnline.copy(alpha = 0.55f)),
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .clickable { cycleVoiceBoostPreset() }
                                            .testTag("player_info_voice_boost_chip")
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.GraphicEq,
                                                contentDescription = stringResource(R.string.cd_audio_boost),
                                                tint = EmeraldOnline,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Text(
                                                text = "Voice+ Boost: ${audioBoostPercent}%",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = EmeraldOnline
                                            )
                                        }
                                    }
                                }
                                val activeChecklist = deviceChecklists[currentChannel.id]
                                val qaStatus = activeChecklist?.status ?: PlaybackCheckStatus.PENDING
                                val qaTint = when (qaStatus) {
                                    PlaybackCheckStatus.PASSED -> EmeraldOnline
                                    PlaybackCheckStatus.FAILED -> LivePulseRed
                                    PlaybackCheckStatus.PENDING -> AmberWarning
                                }
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = qaTint.copy(alpha = 0.14f),
                                    border = BorderStroke(1.dp, qaTint.copy(alpha = 0.5f)),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clickable { showDeviceChecklistDialog = true }
                                        .testTag("player_device_qa_button")
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    ) {
                                        Icon(
                                            imageVector = when (qaStatus) {
                                                PlaybackCheckStatus.PASSED -> Icons.Filled.CheckCircle
                                                PlaybackCheckStatus.FAILED -> Icons.Filled.ErrorOutline
                                                PlaybackCheckStatus.PENDING -> Icons.Filled.HourglassEmpty
                                            },
                                            contentDescription = "Open device playback QA checklist",
                                            tint = qaTint,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        val countSuffix = activeChecklist?.let { " (${it.passedChecksCount}/6)" }.orEmpty()
                                        Text(
                                            text = "Device QA$countSuffix",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = qaTint
                                        )
                                    }
                                }
                                val ytWatchUrl = currentChannel.bestYouTubeWatchUrl()
                                if (ytWatchUrl.isNotBlank()) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = LivePulseRed.copy(alpha = 0.14f),
                                        border = BorderStroke(1.dp, LivePulseRed.copy(alpha = 0.5f)),
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .clickable {
                                                runCatching { uriHandler.openUri(ytWatchUrl) }
                                            }
                                            .testTag("player_official_youtube_chip")
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                                contentDescription = "Open official YouTube channel",
                                                tint = LivePulseRed,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Text(
                                                text = if (currentChannel.isYouTubeEmbed) "Watch on YouTube" else "Official YouTube",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    }
                                }
                                val siteUrl = currentChannel.officialWebsite.trim()
                                if (siteUrl.startsWith("https://") || siteUrl.startsWith("http://")) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant,
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .clickable {
                                                runCatching { uriHandler.openUri(siteUrl) }
                                            }
                                            .testTag("player_official_website_chip")
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                                contentDescription = "Open official website",
                                                tint = ElectricBlueBright,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Text(
                                                text = "Official Website",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    }
                                }
                            }
                            val showDesignatedBroadcasterCard = !isYouTubeChannel &&
                                (OfficialBroadcasterIntegration.isDesignatedBroadcaster(rawCurrentChannel.id) || activeOverride != null)
                            if (showDesignatedBroadcasterCard && officialSpec != null) {
                                val spec = officialSpec
                                Surface(
                                    shape = MaterialTheme.shapes.medium,
                                    color = AmberWarning.copy(alpha = 0.10f),
                                    border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.4f))
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = "অফিসিয়াল ব্রডকাস্টার ইন্টিগ্রেশন (${spec.broadcasterName})",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = spec.integrationNoteBn,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            OutlinedButton(
                                                onClick = { runCatching { uriHandler.openUri(spec.portalUrl) } }
                                            ) {
                                                Icon(
                                                    imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                                    contentDescription = "Open official portal",
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text("Open Official Portal")
                                            }
                                            OutlinedButton(
                                                onClick = { showOfficialIntegrationDialog = true }
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.Lock,
                                                    contentDescription = "Bind authorized stream",
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text(
                                                    if (activeOverride != null) "Update Authorized Link"
                                                    else "Bind Authorized Stream"
                                                )
                                            }
                                            if (activeOverride != null) {
                                                TextButton(
                                                    onClick = {
                                                        coroutineScope.launch {
                                                            preferences.clearAuthorizedStream(rawCurrentChannel.id)
                                                        }
                                                    }
                                                ) {
                                                    Text("Remove Link", color = LivePulseRed)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            if (isYouTubeChannel) {
                                Text(
                                    text = "Official YouTube IFrame Embed • Foreground only (automatically pauses when leaving the screen or app).",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else if (selectedQualityKey == VideoQualityPreference.MAX_8K.key) {
                                Text(
                                    text = "8K Max Mode active (up to 7680×4320). Actual resolution depends on the broadcaster's live feed.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                if (related.isNotEmpty()) {
                    item {
                        SectionHeader(title = "More Live Channels")
                    }
                    items(related, key = { "rel_${it.id}" }, contentType = { "channel_card" }) { ch ->
                        ChannelCard(
                            channel = ch,
                            isFavorite = ch.id in favoriteIds,
                            onPlay = { selected ->
                                currentChannelId = selected.id
                            },
                            onToggleFavorite = onToggleFavorite
                        )
                    }
                }

                item { Spacer(modifier = Modifier.height(12.dp)) }
            }
        }
    }

    if (showOfficialIntegrationDialog && officialSpec != null) {
        var streamInput by remember(rawCurrentChannel.id, activeOverride) {
            mutableStateOf(activeOverride?.streamUrl.orEmpty())
        }
        var bearerInput by remember(rawCurrentChannel.id, activeOverride) {
            mutableStateOf(activeOverride?.bearerToken.orEmpty())
        }
        var refererInput by remember(rawCurrentChannel.id, activeOverride) {
            mutableStateOf(activeOverride?.referer.orEmpty().ifBlank { officialSpec.portalUrl })
        }
        var inputError by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { showOfficialIntegrationDialog = false },
            title = {
                Text("${officialSpec.channelName} • Official Integration")
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "অফিসিয়াল ব্রডকাস্টার পোর্টাল (${officialSpec.portalUrl}) থেকে প্রাপ্ত বৈধ ও অনুমোদিত .m3u8/.mpd স্ট্রিম লিংক ও প্রয়োজনীয় সেশন হেডার দিন।",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = streamInput,
                        onValueChange = {
                            streamInput = it
                            inputError = null
                        },
                        label = { Text("Authorized Stream URL (.m3u8 / .mpd)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = bearerInput,
                        onValueChange = { bearerInput = it },
                        label = { Text("Authorization / Bearer Token (Optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = refererInput,
                        onValueChange = { refererInput = it },
                        label = { Text("Referer Header (Optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    inputError?.let { err ->
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodySmall,
                            color = LivePulseRed
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val cleanUrl = streamInput.trim()
                        if (!BulkCatalogParser.isSafeHttpUrl(cleanUrl)) {
                            inputError = "বৈধ পাবলিক http:// বা https:// স্ট্রিম URL দিন।"
                        } else {
                            val cfg = AuthorizedStreamConfig(
                                channelId = rawCurrentChannel.id,
                                streamUrl = cleanUrl,
                                bearerToken = bearerInput.trim(),
                                referer = refererInput.trim()
                            )
                            coroutineScope.launch {
                                preferences.saveAuthorizedStream(cfg)
                                showOfficialIntegrationDialog = false
                            }
                        }
                    }
                ) {
                    Text("Save & Play")
                }
            },
            dismissButton = {
                TextButton(onClick = { showOfficialIntegrationDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showDeviceChecklistDialog) {
        PlaybackChecklistDialog(
            channel = currentChannel,
            existing = deviceChecklists[currentChannel.id],
            observedFirstFrame = sessionFirstFrameObserved,
            observedBufferingCount = sessionBufferingCount,
            observedLastError = sessionLastError,
            observedYtOnReady = sessionYtOnReady,
            observedYtStateCode = sessionYtStateCode,
            observedYtErrorCode = sessionYtErrorCode,
            onDismiss = { showDeviceChecklistDialog = false },
            onSave = { updatedChecklist ->
                coroutineScope.launch {
                    preferences.savePlaybackChecklist(updatedChecklist)
                }
            }
        )
    }
}
