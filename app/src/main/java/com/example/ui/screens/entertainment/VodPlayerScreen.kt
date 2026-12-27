package com.example.ui.screens.entertainment

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.ActivityInfo
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.http.SslError
import android.os.Build
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.JavascriptInterface
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.net.toUri
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.compose.ContentFrame
import com.example.MainActivity
import com.example.R
import com.example.data.download.DownloadStatus
import com.example.data.download.OfflineDownloadManager
import com.example.data.model.ContentAvailabilityStatus
import com.example.data.model.EntertainmentDomainHelpers
import com.example.data.model.EntertainmentMediaItem
import com.example.data.model.MediaEpisode
import com.example.data.model.MediaPlaybackSource
import com.example.data.model.MediaSourceFormat
import com.example.data.model.VodPlaybackMode
import com.example.data.network.BulkCatalogParser
import com.example.playback.AudioTrackOption
import com.example.playback.Media3TrackInspector
import com.example.playback.OfficialBroadcasterIntegration
import com.example.playback.PlaybackQuality
import com.example.playback.PlaybackRuntimeState
import com.example.playback.SubtitleTrackOption
import com.example.playback.VideoTrackOption
import com.example.ui.screens.player.PlayerDeviceControls
import com.example.ui.screens.player.PlayerGestureHud
import com.example.ui.screens.player.PlayerGestureKind
import com.example.ui.screens.player.buildYouTubeEmbedHtml
import com.example.ui.screens.player.resolveYouTubeEmbedOrigin
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricBlueBright
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.LivePulseRed
import com.example.ui.theme.NavySurface
import kotlinx.coroutines.delay
import java.io.IOException
import kotlin.math.roundToInt

@OptIn(UnstableApi::class)
@Composable
fun VodPlayerScreen(
    mediaItem: EntertainmentMediaItem,
    episode: MediaEpisode?,
    allEpisodes: List<MediaEpisode>,
    initialPositionMs: Long,
    playbackMode: VodPlaybackMode = VodPlaybackMode.FULL,
    initialSourceUrl: String = "",
    onSwitchToTrailer: (() -> Unit)? = null,
    onBack: () -> Unit,
    onSelectEpisode: (MediaEpisode) -> Unit,
    onSaveProgress: (positionMs: Long, durationMs: Long, activeSourceUrl: String) -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val activity = remember(context) { context.findActivityOrNull() }
    val downloadManager = remember(context) { OfflineDownloadManager.getInstance(context) }
    val downloads by downloadManager.downloads.collectAsState()

    val currentDownloadId = remember(mediaItem.id, episode?.id) {
        OfflineDownloadManager.buildDownloadId(mediaItem.id, episode?.id.orEmpty())
    }
    val activeDownload = downloads.firstOrNull { it.id == currentDownloadId }
    val offlineFilePath = activeDownload
        ?.takeIf { it.status == DownloadStatus.COMPLETED && it.localFilePath.isNotBlank() }
        ?.localFilePath
        .orEmpty()

    val availableSources = remember(mediaItem, episode, offlineFilePath, playbackMode, initialSourceUrl) {
        resolveVodPlayerSources(
            mediaItem = mediaItem,
            episode = episode,
            offlineFilePath = offlineFilePath,
            playbackMode = playbackMode,
            initialSourceUrl = initialSourceUrl
        )
    }

    if (availableSources.isEmpty()) {
        BackHandler(onBack = onBack)
        VodSourceUnavailableOverlay(
            mediaItem = mediaItem,
            episode = episode,
            allEpisodes = allEpisodes,
            playbackMode = playbackMode,
            onBack = onBack,
            onSelectEpisode = onSelectEpisode,
            onSwitchToTrailer = onSwitchToTrailer
        )
        return
    }

    var selectedSourceUrl by remember(mediaItem.id, episode?.id, playbackMode, initialSourceUrl, offlineFilePath) {
        mutableStateOf(availableSources.firstOrNull()?.url.orEmpty())
    }
    LaunchedEffect(availableSources) {
        if (selectedSourceUrl.isBlank() || availableSources.none { it.url.equals(selectedSourceUrl, ignoreCase = true) }) {
            selectedSourceUrl = availableSources.firstOrNull()?.url.orEmpty()
        }
    }
    var attemptedUrls by remember(mediaItem.id, episode?.id, playbackMode) {
        mutableStateOf(emptySet<String>())
    }
    var failoverNotice by remember(mediaItem.id, episode?.id, playbackMode) {
        mutableStateOf<String?>(null)
    }
    var showSourcesDialog by remember { mutableStateOf(false) }

    val playbackUrl = selectedSourceUrl.ifBlank { availableSources.first().url }
    val activeSource = availableSources.firstOrNull { it.url.equals(playbackUrl, ignoreCase = true) }
        ?: availableSources.first()
    val youtubeVideoId = remember(playbackUrl) {
        EntertainmentDomainHelpers.extractYouTubeVideoId(playbackUrl)
    }

    val adjacent = remember(allEpisodes, episode) {
        if (episode != null) EntertainmentDomainHelpers.findAdjacentEpisodes(allEpisodes, episode.id)
        else EntertainmentDomainHelpers.findAdjacentEpisodes(emptyList(), "")
    }

    var isPlaying by remember { mutableStateOf(false) }
    var isBuffering by remember { mutableStateOf(true) }
    var hasRenderedFirstFrame by remember(playbackUrl) { mutableStateOf(false) }
    var bufferingStatusLabel by remember(playbackUrl) { mutableStateOf("Loading video…") }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var isNetworkOffline by remember { mutableStateOf(false) }
    var isPausedByUser by remember { mutableStateOf(false) }
    var positionMs by remember(mediaItem.id, episode?.id, playbackMode) {
        mutableLongStateOf(if (playbackMode == VodPlaybackMode.TRAILER) 0L else initialPositionMs.coerceAtLeast(0L))
    }
    var durationMs by remember(playbackUrl) { mutableLongStateOf(0L) }
    var isDraggingSlider by remember { mutableStateOf(false) }
    var dragSliderFraction by remember { mutableFloatStateOf(0f) }
    var controlsVisible by remember { mutableStateOf(true) }
    var isFullscreen by remember { mutableStateOf(false) }
    var isScreenLocked by remember { mutableStateOf(false) }

    // Speed, Quality, Audio, Subtitle & PiP Controls
    val deviceCap = remember { Media3TrackInspector.inspectDeviceVideoCapability() }
    val isInPipMode by PlaybackRuntimeState.isInPipMode.collectAsState()
    var playbackSpeed by remember { mutableFloatStateOf(1.0f) }
    var showSpeedDialog by remember { mutableStateOf(false) }
    var selectedQuality by remember(playbackUrl) { mutableStateOf("Auto") }
    var detectedResolutionLabel by remember { mutableStateOf("") }
    var currentTracks by remember { mutableStateOf(Tracks.EMPTY) }
    var videoTrackOptions by remember { mutableStateOf<List<VideoTrackOption>>(emptyList()) }
    var audioTrackOptions by remember { mutableStateOf<List<AudioTrackOption>>(emptyList()) }
    var subtitleTrackOptions by remember { mutableStateOf<List<SubtitleTrackOption>>(emptyList()) }
    var subtitlesEnabled by remember { mutableStateOf(false) }
    var showQualityDialog by remember { mutableStateOf(false) }
    var showAudioDialog by remember { mutableStateOf(false) }
    var showSubtitleDialog by remember { mutableStateOf(false) }

    val latestPlaybackMode by rememberUpdatedState(playbackMode)
    val latestPlaybackUrl by rememberUpdatedState(playbackUrl)
    val latestAvailableSources by rememberUpdatedState(availableSources)
    val latestAttemptedUrls by rememberUpdatedState(attemptedUrls)
    val latestOnSaveProgress by rememberUpdatedState(onSaveProgress)
    val latestOnSelectEpisode by rememberUpdatedState(onSelectEpisode)
    val latestAdjacent by rememberUpdatedState(adjacent)
    val latestIsNetworkOffline by rememberUpdatedState(isNetworkOffline)

    fun saveFullProgressIfEligible(pos: Long, dur: Long) {
        if (latestPlaybackMode == VodPlaybackMode.FULL && latestPlaybackUrl.isNotBlank()) {
            latestOnSaveProgress(pos, dur, latestPlaybackUrl)
        }
    }

    // Gestures state
    var activeGesture by remember { mutableStateOf<PlayerGestureKind?>(null) }
    var gesturePercent by remember { mutableIntStateOf(100) }
    var brightnessFraction by remember {
        mutableFloatStateOf(PlayerDeviceControls.readInitialBrightness(context, activity?.window))
    }
    var dragVolumeAccum by remember { mutableFloatStateOf(0f) }
    var dragBrightnessAccum by remember { mutableFloatStateOf(0f) }

    val exoPlayer = remember(context) {
        val httpFactory = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(15_000)
            .setReadTimeoutMs(20_000)
            .setUserAgent(
                "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
            )
        val baseDataSourceFactory = DefaultDataSource.Factory(context, httpFactory)
        val dataSourceFactory = ResolvingDataSource.Factory(baseDataSourceFactory) { dataSpec ->
            val uriStr = dataSpec.uri.toString()
            val scheme = dataSpec.uri.scheme?.lowercase().orEmpty()
            val isLocalOfflineFile = scheme == "file" || uriStr.startsWith("/")
            if (!isLocalOfflineFile) {
                if (!BulkCatalogParser.isSafeHttpUrl(uriStr)) {
                    throw IOException("Blocked unsafe or unsupported VOD URI")
                }
                val headers = OfficialBroadcasterIntegration.headersForStreamUri(uriStr)
                if (headers.isEmpty()) {
                    dataSpec
                } else {
                    dataSpec.buildUpon()
                        .setHttpRequestHeaders(dataSpec.httpRequestHeaders + headers)
                        .build()
                }
            } else {
                dataSpec
            }
        }
        val renderersFactory = DefaultRenderersFactory(context)
            .setEnableDecoderFallback(true)
        val audioAttributes = AudioAttributes.Builder()
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .setUsage(C.USAGE_MEDIA)
            .build()
        ExoPlayer.Builder(context, renderersFactory)
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
            .build()
            .apply {
                trackSelectionParameters = trackSelectionParameters.buildUpon()
                    .setMaxVideoSize(deviceCap.maxWidth, deviceCap.maxHeight)
                    .setMaxVideoBitrate(Int.MAX_VALUE)
                    .build()
                playWhenReady = true
            }
    }

    fun prepareAndPlay(seekToMs: Long) {
        if (youtubeVideoId != null) {
            exoPlayer.stop()
            errorMessage = null
            isBuffering = false
            hasRenderedFirstFrame = false
            return
        }
        val isLocalFile = playbackUrl.startsWith("/")
        if (!isLocalFile && !EntertainmentDomainHelpers.isSafePlaybackUrl(playbackUrl)) {
            errorMessage = "No authorized playback URL is configured for this title."
            isBuffering = false
            hasRenderedFirstFrame = false
            return
        }
        errorMessage = null
        isBuffering = true
        hasRenderedFirstFrame = false
        bufferingStatusLabel = if (isLocalFile) "Loading offline file…" else "Loading video stream…"
        durationMs = 0L
        val safeSeek = seekToMs.coerceAtLeast(0L)
        positionMs = safeSeek
        exoPlayer.stop()
        exoPlayer.clearMediaItems()
        exoPlayer.setMediaItem(MediaItem.fromUri(playbackUrl))
        if (safeSeek > 1_000L) exoPlayer.seekTo(safeSeek)
        exoPlayer.setPlaybackSpeed(playbackSpeed)
        exoPlayer.prepare()
        exoPlayer.playWhenReady = true
    }

    LaunchedEffect(playbackUrl, youtubeVideoId) {
        val startPos = if (playbackMode == VodPlaybackMode.TRAILER) 0L else positionMs.coerceAtLeast(0L)
        prepareAndPlay(startPos)
    }

    BackHandler {
        if (isFullscreen && !isInPipMode) {
            isFullscreen = false
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        } else {
            val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
            val dur = resolveValidDurationMs(exoPlayer.duration)
            if (pos > 0L) saveFullProgressIfEligible(pos, dur)
            onBack()
        }
    }

    DisposableEffect(exoPlayer) {
        PlaybackRuntimeState.isPlayerScreenActive = true
        PlaybackRuntimeState.onTogglePlayPauseFromPip = {
            if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
        }
        PlaybackRuntimeState.onToggleMuteFromPip = {
            val nextMute = !PlaybackRuntimeState.isMuted
            PlaybackRuntimeState.isMuted = nextMute
            exoPlayer.volume = if (nextMute) 0f else 1f
            PlaybackRuntimeState.notifyPipParamsChanged()
        }

        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                isBuffering = playbackState == Player.STATE_BUFFERING
                if (playbackState == Player.STATE_BUFFERING) {
                    bufferingStatusLabel = "Buffering stream…"
                } else if (playbackState == Player.STATE_READY) {
                    failoverNotice = null
                    val validDur = resolveValidDurationMs(exoPlayer.duration)
                    if (validDur > 0L) durationMs = validDur
                    positionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
                    if (!hasRenderedFirstFrame) {
                        bufferingStatusLabel = "Preparing video frame…"
                    }
                } else if (playbackState == Player.STATE_ENDED) {
                    val validDur = resolveValidDurationMs(exoPlayer.duration)
                    saveFullProgressIfEligible(validDur, validDur)
                    // Auto-advance to next playable episode if available
                    val nextEp = latestAdjacent.next
                    if (latestPlaybackMode == VodPlaybackMode.FULL &&
                        nextEp != null &&
                        EntertainmentDomainHelpers.isPlayableEpisode(nextEp)
                    ) {
                        latestOnSelectEpisode(nextEp)
                    }
                }
            }

            override fun onTimelineChanged(timeline: androidx.media3.common.Timeline, reason: Int) {
                val validDur = resolveValidDurationMs(exoPlayer.duration)
                if (validDur > 0L) durationMs = validDur
            }

            override fun onRenderedFirstFrame() {
                hasRenderedFirstFrame = true
                isBuffering = false
                failoverNotice = null
            }

            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
                PlaybackRuntimeState.isPlayingLive = playing
                PlaybackRuntimeState.notifyPipParamsChanged()
            }

            override fun onTracksChanged(tracks: Tracks) {
                currentTracks = tracks
                videoTrackOptions = Media3TrackInspector.extractVideoTrackOptions(tracks, deviceCap.maxHeight)
                audioTrackOptions = Media3TrackInspector.extractAudioTrackOptions(tracks)
                subtitleTrackOptions = Media3TrackInspector.extractSubtitleTrackOptions(tracks)
                subtitlesEnabled = subtitleTrackOptions.any { it.isSelected }
                val validDur = resolveValidDurationMs(exoPlayer.duration)
                if (validDur > 0L) durationMs = validDur
                // If stream is audio-only with no video tracks, clear first-frame wait
                if (tracks.groups.isNotEmpty() && tracks.groups.none { it.type == C.TRACK_TYPE_VIDEO }) {
                    hasRenderedFirstFrame = true
                }
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.height > 0) {
                    detectedResolutionLabel = Media3TrackInspector.formatResolutionTierStrict(videoSize.height)
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                isBuffering = false
                hasRenderedFirstFrame = false
                val failedUrl = latestPlaybackUrl
                val nextAttempted = latestAttemptedUrls + failedUrl
                attemptedUrls = nextAttempted
                val backup = if (!latestIsNetworkOffline && latestPlaybackMode == VodPlaybackMode.FULL) {
                    nextFailoverSource(latestAvailableSources, nextAttempted)
                } else null

                if (backup != null) {
                    failoverNotice = "Source failed — switching to ${backup.label}…"
                    errorMessage = null
                    selectedSourceUrl = backup.url
                } else {
                    failoverNotice = null
                    errorMessage = mapVodPlaybackError(error)
                }
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            PlaybackRuntimeState.isPlayerScreenActive = false
            PlaybackRuntimeState.isPlayingLive = false
            PlaybackRuntimeState.onTogglePlayPauseFromPip = null
            PlaybackRuntimeState.onToggleMuteFromPip = null
            val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
            val dur = resolveValidDurationMs(exoPlayer.duration)
            if (pos > 0L) saveFullProgressIfEligible(pos, dur)
            exoPlayer.removeListener(listener)
            exoPlayer.release()
            PlayerDeviceControls.restoreSystemBrightness(activity?.window)
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    // Keep screen on while player screen is active and restore window state on exit
    DisposableEffect(activity) {
        activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose {
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            if (!PlaybackRuntimeState.isInPipMode.value) {
                activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                activity?.window?.let { win ->
                    WindowCompat.getInsetsController(win, view).show(WindowInsetsCompat.Type.systemBars())
                }
            }
        }
    }

    // Apply immersive fullscreen system bars + orientation without resetting state on PiP entry
    LaunchedEffect(isFullscreen, isInPipMode, activity) {
        val window = activity?.window ?: return@LaunchedEffect
        if (isInPipMode) return@LaunchedEffect
        val controller = WindowCompat.getInsetsController(window, view)
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (isFullscreen) {
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    // Pause VOD ExoPlayer cleanly when backgrounded (unless in PiP) and resume on foreground
    DisposableEffect(lifecycleOwner, exoPlayer, youtubeVideoId) {
        var pausedByLifecycle = false
        val observer = LifecycleEventObserver { _, event ->
            if (youtubeVideoId != null) return@LifecycleEventObserver
            when (event) {
                Lifecycle.Event.ON_STOP -> {
                    if (!PlaybackRuntimeState.isInPipMode.value && exoPlayer.playWhenReady) {
                        pausedByLifecycle = true
                        val cur = exoPlayer.currentPosition.coerceAtLeast(0L)
                        val dur = resolveValidDurationMs(exoPlayer.duration)
                        if (cur > 0L) saveFullProgressIfEligible(cur, dur)
                        exoPlayer.pause()
                    }
                }
                Lifecycle.Event.ON_START -> {
                    if (pausedByLifecycle) {
                        pausedByLifecycle = false
                        exoPlayer.play()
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

    // Monitor connectivity for direct streams: notify offline and auto-recover when connection returns
    DisposableEffect(context, exoPlayer, playbackUrl, youtubeVideoId) {
        if (youtubeVideoId != null || playbackUrl.startsWith("/")) {
            return@DisposableEffect onDispose {}
        }
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        if (cm == null) return@DisposableEffect onDispose {}
        fun isOnline(): Boolean {
            val net = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(net) ?: return false
            return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        }
        isNetworkOffline = !isOnline()
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                view.post {
                    val wasOffline = isNetworkOffline
                    isNetworkOffline = false
                    if (wasOffline && !isPausedByUser && errorMessage != null) {
                        prepareAndPlay(positionMs)
                    }
                }
            }

            override fun onLost(network: Network) {
                if (!isOnline()) {
                    view.post {
                        isNetworkOffline = true
                        if (!exoPlayer.isPlaying) {
                            errorMessage = "Internet connection lost. Playback will resume automatically when back online."
                        }
                    }
                }
            }
        }
        val req = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()
        runCatching { cm.registerNetworkCallback(req, cb) }
        onDispose {
            runCatching { cm.unregisterNetworkCallback(cb) }
        }
    }

    // Buffering / black-screen watchdog so playback never hangs silently forever
    LaunchedEffect(playbackUrl, youtubeVideoId, isBuffering, hasRenderedFirstFrame, errorMessage, isPausedByUser) {
        if (youtubeVideoId != null || errorMessage != null || isPausedByUser) return@LaunchedEffect
        if (isBuffering || !hasRenderedFirstFrame) {
            delay(20_000L)
            if ((isBuffering || !hasRenderedFirstFrame) && errorMessage == null && !isPausedByUser) {
                val cur = exoPlayer.currentPosition.coerceAtLeast(0L)
                if (cur <= 500L || !hasRenderedFirstFrame) {
                    isBuffering = false
                    errorMessage = "Video took too long to start (timeout after 20s). The source may be slow, blocked, expired, or unsupported on this device."
                }
            }
        }
    }

    // Smooth position/duration polling & periodic progress save
    LaunchedEffect(exoPlayer, playbackUrl, youtubeVideoId) {
        if (youtubeVideoId != null) return@LaunchedEffect
        var tick = 0
        while (true) {
            delay(500L)
            val state = exoPlayer.playbackState
            if (state == Player.STATE_READY || state == Player.STATE_BUFFERING) {
                val validDur = resolveValidDurationMs(exoPlayer.duration)
                if (validDur > 0L) durationMs = validDur
                if (!isDraggingSlider) {
                    positionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
                }
                tick++
                if (tick % 10 == 0 && state == Player.STATE_READY && positionMs > 0L) {
                    saveFullProgressIfEligible(positionMs, durationMs)
                }
            }
        }
    }

    if (youtubeVideoId != null) {
        VodYouTubeEmbedPlayer(
            title = mediaItem.displayTitle,
            subtitle = if (episode != null) {
                "S${episode.seasonNumber} E${episode.episodeNumber} • Official Trailer"
            } else {
                "Official Trailer / Preview"
            },
            videoId = youtubeVideoId,
            watchUrl = playbackUrl,
            isFullscreen = isFullscreen,
            onToggleFullscreen = {
                isFullscreen = !isFullscreen
                activity?.requestedOrientation = if (isFullscreen) {
                    ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                } else {
                    ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                }
            },
            onBack = {
                if (isFullscreen) {
                    isFullscreen = false
                    activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                } else {
                    onBack()
                }
            }
        )
        return
    }

    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(focusRequester)
            .focusable()
            .onPreviewKeyEvent { keyEvent ->
                if (keyEvent.type != KeyEventType.KeyDown || isScreenLocked) {
                    false
                } else {
                    when (keyEvent.key) {
                        Key.DirectionCenter, Key.Enter, Key.Spacebar, Key.MediaPlayPause -> {
                            controlsVisible = true
                            if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                            true
                        }
                        Key.DirectionLeft -> {
                            controlsVisible = true
                            val newPos = (exoPlayer.currentPosition - 10_000L).coerceAtLeast(0L)
                            exoPlayer.seekTo(newPos)
                            positionMs = newPos
                            true
                        }
                        Key.DirectionRight -> {
                            controlsVisible = true
                            val effectiveDur = resolveValidDurationMs(exoPlayer.duration).takeIf { it > 0L } ?: durationMs
                            val newPos = computeForwardSeekPositionMs(exoPlayer.currentPosition, effectiveDur)
                            exoPlayer.seekTo(newPos)
                            positionMs = newPos
                            true
                        }
                        else -> false
                    }
                }
            }
            .testTag("vod_player_screen")
    ) {
        val screenWidth = maxWidth
        val screenHeight = maxHeight

        // Video Surface with Gesture Detection
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(isScreenLocked) {
                    if (!isScreenLocked) {
                        detectDragGestures(
                            onDragStart = { offset ->
                                val isLeftSide = offset.x < size.width / 2f
                                if (isLeftSide) {
                                    activeGesture = PlayerGestureKind.BRIGHTNESS
                                    dragBrightnessAccum = brightnessFraction
                                    gesturePercent = (brightnessFraction * 100f).roundToInt()
                                } else {
                                    activeGesture = PlayerGestureKind.VOLUME
                                    val currentVolPct = PlayerDeviceControls.readEffectiveVolumeBoostPercent(context, null)
                                    dragVolumeAccum = currentVolPct / 100f
                                    gesturePercent = currentVolPct
                                }
                            },
                            onDragEnd = {
                                activeGesture = null
                            },
                            onDragCancel = {
                                activeGesture = null
                            },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                val delta = -dragAmount.y / (size.height * 0.7f)
                                if (activeGesture == PlayerGestureKind.BRIGHTNESS) {
                                    dragBrightnessAccum = (dragBrightnessAccum + delta).coerceIn(0.02f, 1.0f)
                                    brightnessFraction = PlayerDeviceControls.applyWindowBrightness(activity?.window, dragBrightnessAccum)
                                    gesturePercent = (brightnessFraction * 100f).roundToInt()
                                } else if (activeGesture == PlayerGestureKind.VOLUME) {
                                    dragVolumeAccum = (dragVolumeAccum + delta * 2.0f).coerceIn(0f, 2.0f)
                                    val targetPct = (dragVolumeAccum * 100f).roundToInt()
                                    val applied = PlayerDeviceControls.applyVolumeAndBoost(context, targetPct, null)
                                    gesturePercent = applied
                                }
                            }
                        )
                    }
                }
                .clickable {
                    if (!isScreenLocked) {
                        controlsVisible = !controlsVisible
                    }
                }
        ) {
            ContentFrame(
                player = exoPlayer,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Fit
            )
        }

        // Gesture HUD indicator
        activeGesture?.let { kind ->
            PlayerGestureHud(
                kind = kind,
                percent = gesturePercent,
                modifier = Modifier.align(Alignment.Center)
            )
        }

        // Buffering / first-frame loading indicator so screen is never blank black
        if ((isBuffering || !hasRenderedFirstFrame) && errorMessage == null) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.align(Alignment.Center)
            ) {
                CircularProgressIndicator(color = ElectricBlueBright)
                Text(
                    text = bufferingStatusLabel,
                    color = Color.White.copy(alpha = 0.9f),
                    style = MaterialTheme.typography.labelMedium
                )
            }
        }

        // Failover notice pill
        failoverNotice?.let { notice ->
            Surface(
                color = Color(0xFF261E0F).copy(alpha = 0.92f),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, ElectricBlueBright.copy(alpha = 0.6f)),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 68.dp, start = 16.dp, end = 16.dp)
            ) {
                Text(
                    text = notice,
                    color = Color.White,
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                )
            }
        }

        // Error message card
        if (errorMessage != null) {
            Surface(
                color = Color.Black.copy(alpha = 0.90f),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, LivePulseRed.copy(alpha = 0.45f)),
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(24.dp)
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = errorMessage.orEmpty(),
                        color = Color.White,
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(onClick = { prepareAndPlay(positionMs) }) {
                            Icon(Icons.Filled.Refresh, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Retry")
                        }
                        if (availableSources.size > 1) {
                            OutlinedButton(
                                onClick = { showSourcesDialog = true },
                                border = BorderStroke(1.dp, ElectricBlueBright)
                            ) {
                                Icon(Icons.Filled.Tune, contentDescription = null, tint = ElectricBlueBright)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Sources", color = Color.White)
                            }
                        }
                        if (playbackMode == VodPlaybackMode.FULL &&
                            EntertainmentDomainHelpers.hasDistinctTrailer(mediaItem) &&
                            onSwitchToTrailer != null
                        ) {
                            OutlinedButton(
                                onClick = onSwitchToTrailer,
                                border = BorderStroke(1.dp, ElectricBlueBright)
                            ) {
                                Icon(Icons.Filled.Movie, contentDescription = null, tint = ElectricBlueBright)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Watch Trailer", color = Color.White)
                            }
                        }
                    }
                }
            }
        }

        // Screen Lock Floating Button (Always visible when locked)
        if (isScreenLocked && !isInPipMode) {
            Surface(
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.65f),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(16.dp)
                    .clickable { isScreenLocked = false }
                    .testTag("unlock_screen_btn")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Filled.LockOpen,
                        contentDescription = "Unlock",
                        tint = EmeraldOnline,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Unlock",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // Full Controls Overlay
        AnimatedVisibility(
            visible = controlsVisible && !isScreenLocked && !isInPipMode,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .let { if (!isFullscreen) it.safeDrawingPadding() else it }
            ) {
                // Top Action Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color.Black.copy(alpha = 0.65f))
                        .padding(horizontal = 8.dp, vertical = 8.dp)
                        .align(Alignment.TopCenter),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
                            val dur = resolveValidDurationMs(exoPlayer.duration)
                            if (pos > 0L) saveFullProgressIfEligible(pos, dur)
                            onBack()
                        },
                        modifier = Modifier.testTag("vod_back_btn")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back),
                            tint = Color.White
                        )
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = mediaItem.displayTitle,
                            color = Color.White,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val subtitleLine = when {
                            playbackMode == VodPlaybackMode.TRAILER -> "Official Trailer • ${activeSource.format}"
                            episode != null -> "S${episode.seasonNumber} E${episode.episodeNumber} • ${episode.episodeTitle} • ${activeSource.label}"
                            else -> activeSource.label
                        }
                        Text(
                            text = subtitleLine,
                            color = ElectricBlueBright,
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    // Source Switcher Button when multiple full sources exist
                    if (availableSources.size > 1) {
                        IconButton(
                            onClick = { showSourcesDialog = true },
                            modifier = Modifier.testTag("vod_sources_btn")
                        ) {
                            Icon(Icons.Filled.Tune, contentDescription = "Switch Source", tint = EmeraldOnline)
                        }
                    }

                    // Download Button (Authorized Full Content Only — never trailers)
                    val dlUrl = if (episode != null) episode.playbackUrl else mediaItem.authorizedPlaybackSource
                    if (playbackMode == VodPlaybackMode.FULL &&
                        mediaItem.downloadAllowed &&
                        !mediaItem.drmProtected &&
                        EntertainmentDomainHelpers.isSafePlaybackUrl(dlUrl)
                    ) {
                        IconButton(
                            onClick = {
                                downloadManager.enqueueDownload(
                                    mediaId = mediaItem.id,
                                    episodeId = episode?.id.orEmpty(),
                                    title = if (episode != null) "${mediaItem.displayTitle} - S${episode.seasonNumber}E${episode.episodeNumber}" else mediaItem.displayTitle,
                                    displaySubtitle = if (episode != null) episode.episodeTitle else "Movie",
                                    posterUrl = mediaItem.posterUrl,
                                    contentType = mediaItem.contentType,
                                    downloadUrl = dlUrl
                                )
                            },
                            modifier = Modifier.testTag("vod_download_btn")
                        ) {
                            Icon(
                                imageVector = if (activeDownload?.status == DownloadStatus.COMPLETED) Icons.Filled.DownloadDone else Icons.Filled.Download,
                                contentDescription = "Download Offline",
                                tint = if (activeDownload?.status == DownloadStatus.COMPLETED) EmeraldOnline else Color.White
                            )
                        }
                    }

                    // Audio Track Button
                    IconButton(
                        onClick = { showAudioDialog = true },
                        modifier = Modifier.testTag("vod_audio_btn")
                    ) {
                        Icon(Icons.Filled.Audiotrack, contentDescription = "Audio Track", tint = Color.White)
                    }

                    // Subtitle Track Button
                    IconButton(
                        onClick = { showSubtitleDialog = true },
                        modifier = Modifier.testTag("vod_subtitle_btn")
                    ) {
                        Icon(
                            Icons.Filled.Subtitles,
                            contentDescription = "Subtitles",
                            tint = if (subtitlesEnabled) ElectricBlueBright else Color.White
                        )
                    }

                    // Speed Button
                    IconButton(
                        onClick = { showSpeedDialog = true },
                        modifier = Modifier.testTag("vod_speed_btn")
                    ) {
                        Icon(Icons.Filled.Speed, contentDescription = "Playback Speed", tint = Color.White)
                    }

                    // Quality Button (Strict Source-Gated 360p-8K)
                    IconButton(
                        onClick = { showQualityDialog = true },
                        modifier = Modifier.testTag("vod_quality_btn")
                    ) {
                        Icon(Icons.Filled.HighQuality, contentDescription = "Video Quality", tint = Color.White)
                    }

                    // Picture-in-Picture Button
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && activity is MainActivity) {
                        IconButton(
                            onClick = { activity.enterLivePipMode() },
                            modifier = Modifier.testTag("vod_pip_btn")
                        ) {
                            Icon(Icons.Filled.PictureInPictureAlt, contentDescription = "Picture in Picture", tint = Color.White)
                        }
                    }

                    // Lock Button
                    IconButton(
                        onClick = {
                            isScreenLocked = true
                            controlsVisible = false
                        },
                        modifier = Modifier.testTag("lock_screen_btn")
                    ) {
                        Icon(Icons.Filled.Lock, contentDescription = "Lock Screen", tint = Color.White)
                    }

                    // Fullscreen Toggle
                    IconButton(
                        onClick = {
                            isFullscreen = !isFullscreen
                            activity?.requestedOrientation = if (isFullscreen) {
                                ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                            } else {
                                ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                            }
                        },
                        modifier = Modifier.testTag("vod_fullscreen_btn")
                    ) {
                        Icon(
                            imageVector = if (isFullscreen) Icons.Filled.FullscreenExit else Icons.Filled.Fullscreen,
                            contentDescription = "Fullscreen",
                            tint = Color.White
                        )
                    }
                }

                // Center Seek & Play Controls
                Row(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Previous Episode
                    if (adjacent.previous != null) {
                        IconButton(
                            onClick = { onSelectEpisode(adjacent.previous) },
                            modifier = Modifier.testTag("vod_prev_episode_btn")
                        ) {
                            Icon(Icons.Filled.SkipPrevious, contentDescription = "Previous Episode", tint = Color.White, modifier = Modifier.size(36.dp))
                        }
                    }

                    // 10s Rewind
                    IconButton(
                        onClick = {
                            val newPos = (exoPlayer.currentPosition - 10_000L).coerceAtLeast(0L)
                            exoPlayer.seekTo(newPos)
                            positionMs = newPos
                        },
                        modifier = Modifier.testTag("vod_rewind_10s_btn")
                    ) {
                        Icon(Icons.Filled.FastRewind, contentDescription = "Rewind 10s", tint = Color.White, modifier = Modifier.size(36.dp))
                    }

                    // Play / Pause
                    Surface(
                        shape = CircleShape,
                        color = ElectricBlue.copy(alpha = 0.85f),
                        modifier = Modifier.size(64.dp)
                    ) {
                        IconButton(
                            onClick = {
                                if (exoPlayer.isPlaying) {
                                    isPausedByUser = true
                                    exoPlayer.pause()
                                } else {
                                    isPausedByUser = false
                                    exoPlayer.play()
                                }
                            },
                            modifier = Modifier.fillMaxSize().testTag("vod_play_pause_btn")
                        ) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                contentDescription = if (isPlaying) "Pause" else "Play",
                                tint = Color.White,
                                modifier = Modifier.size(36.dp)
                            )
                        }
                    }

                    // 10s Forward
                    IconButton(
                        onClick = {
                            val effectiveDur = resolveValidDurationMs(exoPlayer.duration).takeIf { it > 0L } ?: durationMs
                            val newPos = computeForwardSeekPositionMs(exoPlayer.currentPosition, effectiveDur)
                            exoPlayer.seekTo(newPos)
                            positionMs = newPos
                        },
                        modifier = Modifier.testTag("vod_forward_10s_btn")
                    ) {
                        Icon(Icons.Filled.FastForward, contentDescription = "Forward 10s", tint = Color.White, modifier = Modifier.size(36.dp))
                    }

                    // Next Episode
                    if (adjacent.next != null) {
                        IconButton(
                            onClick = { onSelectEpisode(adjacent.next) },
                            modifier = Modifier.testTag("vod_next_episode_btn")
                        ) {
                            Icon(Icons.Filled.SkipNext, contentDescription = "Next Episode", tint = Color.White, modifier = Modifier.size(36.dp))
                        }
                    }
                }

                // Bottom Seek Bar & Stats
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color.Black.copy(alpha = 0.7f))
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                        .align(Alignment.BottomCenter)
                ) {
                    val sliderDisplayValue = if (isDraggingSlider) {
                        dragSliderFraction.coerceIn(0f, 1f)
                    } else if (durationMs > 0L) {
                        (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                    } else {
                        0f
                    }
                    Slider(
                        value = sliderDisplayValue,
                        enabled = durationMs > 0L,
                        onValueChange = { frac ->
                            if (durationMs > 0L) {
                                isDraggingSlider = true
                                dragSliderFraction = frac
                                positionMs = (frac * durationMs).toLong()
                            }
                        },
                        onValueChangeFinished = {
                            if (durationMs > 0L) {
                                val target = (dragSliderFraction * durationMs).toLong().coerceIn(0L, durationMs)
                                positionMs = target
                                exoPlayer.seekTo(target)
                            }
                            isDraggingSlider = false
                        },
                        colors = SliderDefaults.colors(
                            thumbColor = ElectricBlueBright,
                            activeTrackColor = ElectricBlueBright,
                            inactiveTrackColor = Color.DarkGray
                        )
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = EntertainmentDomainHelpers.formatDuration(positionMs),
                            color = Color.White,
                            style = MaterialTheme.typography.labelMedium
                        )

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                shape = RoundedCornerShape(4.dp),
                                color = Color(0xFF222B3D)
                            ) {
                                Text(
                                    text = "${playbackSpeed}x",
                                    color = ElectricBlueBright,
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Surface(
                                shape = RoundedCornerShape(4.dp),
                                color = Color(0xFF222B3D)
                            ) {
                                val badgeText = if (selectedQuality == "Auto" && detectedResolutionLabel.isNotBlank()) {
                                    "Auto • $detectedResolutionLabel"
                                } else {
                                    selectedQuality
                                }
                                Text(
                                    text = badgeText,
                                    color = EmeraldOnline,
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }

                        Text(
                            text = EntertainmentDomainHelpers.formatDuration(durationMs),
                            color = Color.White,
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
            }
        }

        // Playback Speed Dialog
        if (showSpeedDialog) {
            val speedOptions = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
            AlertDialog(
                onDismissRequest = { showSpeedDialog = false },
                title = { Text("Playback Speed", color = Color.White) },
                text = {
                    Column {
                        speedOptions.forEach { spd ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        playbackSpeed = spd
                                        exoPlayer.setPlaybackSpeed(spd)
                                        showSpeedDialog = false
                                    }
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(
                                    selected = playbackSpeed == spd,
                                    onClick = {
                                        playbackSpeed = spd
                                        exoPlayer.setPlaybackSpeed(spd)
                                        showSpeedDialog = false
                                    },
                                    colors = RadioButtonDefaults.colors(selectedColor = ElectricBlueBright)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(text = "${spd}x Normal", color = Color.White)
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showSpeedDialog = false }) {
                        Text("Close", color = ElectricBlueBright)
                    }
                },
                containerColor = NavySurface
            )
        }

        // Strict Stream & Hardware-Gated Quality Selection Dialog (360p to 8K)
        if (showQualityDialog) {
            AlertDialog(
                onDismissRequest = { showQualityDialog = false },
                title = { Text("Video Quality (Source Verified)", color = Color.White) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Device Max Decode: ${deviceCap.displayLabel}",
                            style = MaterialTheme.typography.labelSmall,
                            color = ElectricBlueBright
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    selectedQuality = "Auto"
                                    Media3TrackInspector.applyVideoTrackOverride(exoPlayer, currentTracks, null, deviceCap)
                                    showQualityDialog = false
                                }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = selectedQuality == "Auto",
                                onClick = {
                                    selectedQuality = "Auto"
                                    Media3TrackInspector.applyVideoTrackOverride(exoPlayer, currentTracks, null, deviceCap)
                                    showQualityDialog = false
                                },
                                colors = RadioButtonDefaults.colors(selectedColor = EmeraldOnline)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (detectedResolutionLabel.isNotBlank()) {
                                    "Auto Adaptive (Active: $detectedResolutionLabel)"
                                } else {
                                    "Auto Adaptive (Bandwidth & Device)"
                                },
                                color = Color.White
                            )
                        }

                        if (videoTrackOptions.isNotEmpty()) {
                            videoTrackOptions.forEach { opt ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            selectedQuality = opt.label
                                            Media3TrackInspector.applyVideoTrackOverride(exoPlayer, currentTracks, opt, deviceCap)
                                            showQualityDialog = false
                                        }
                                        .padding(vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    RadioButton(
                                        selected = selectedQuality == opt.label,
                                        onClick = {
                                            selectedQuality = opt.label
                                            Media3TrackInspector.applyVideoTrackOverride(exoPlayer, currentTracks, opt, deviceCap)
                                            showQualityDialog = false
                                        },
                                        colors = RadioButtonDefaults.colors(selectedColor = EmeraldOnline)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(text = opt.label, color = Color.White)
                                }
                            }
                        } else if (detectedResolutionLabel.isNotBlank()) {
                            Text(
                                text = "Detected stream tier: $detectedResolutionLabel",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.LightGray,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                        Text(
                            text = "Only resolutions actually delivered by this stream source are shown.",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.Gray,
                            modifier = Modifier.padding(top = 6.dp)
                        )
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showQualityDialog = false }) {
                        Text("Done", color = ElectricBlueBright)
                    }
                },
                containerColor = NavySurface
            )
        }

        // Audio Track Selection Dialog
        if (showAudioDialog) {
            AlertDialog(
                onDismissRequest = { showAudioDialog = false },
                title = { Text("Audio Track", color = Color.White) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (audioTrackOptions.isEmpty()) {
                            val fallbackAudio = mediaItem.availableAudioTracks.firstOrNull() ?: mediaItem.language.ifBlank { "Default" }
                            Text(
                                text = "Active container audio: $fallbackAudio (single audio stream).",
                                color = Color.LightGray,
                                style = MaterialTheme.typography.bodySmall
                            )
                        } else {
                            audioTrackOptions.forEach { audioOpt ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            Media3TrackInspector.applyAudioTrackOverride(exoPlayer, currentTracks, audioOpt)
                                            showAudioDialog = false
                                        }
                                        .padding(vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    RadioButton(
                                        selected = audioOpt.isSelected,
                                        onClick = {
                                            Media3TrackInspector.applyAudioTrackOverride(exoPlayer, currentTracks, audioOpt)
                                            showAudioDialog = false
                                        },
                                        colors = RadioButtonDefaults.colors(selectedColor = ElectricBlueBright)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(text = audioOpt.label, color = Color.White)
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showAudioDialog = false }) {
                        Text("Close", color = ElectricBlueBright)
                    }
                },
                containerColor = NavySurface
            )
        }

        // Subtitle Selection Dialog
        if (showSubtitleDialog) {
            AlertDialog(
                onDismissRequest = { showSubtitleDialog = false },
                title = { Text("Subtitles", color = Color.White) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    subtitlesEnabled = false
                                    Media3TrackInspector.applySubtitleTrackOverride(exoPlayer, currentTracks, null)
                                    showSubtitleDialog = false
                                }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = !subtitlesEnabled,
                                onClick = {
                                    subtitlesEnabled = false
                                    Media3TrackInspector.applySubtitleTrackOverride(exoPlayer, currentTracks, null)
                                    showSubtitleDialog = false
                                },
                                colors = RadioButtonDefaults.colors(selectedColor = ElectricBlueBright)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(text = "Off", color = Color.White)
                        }
                        if (subtitleTrackOptions.isEmpty()) {
                            Text(
                                text = "No embedded subtitle tracks in this stream container.",
                                color = Color.Gray,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        } else {
                            subtitleTrackOptions.forEach { subOpt ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            subtitlesEnabled = true
                                            Media3TrackInspector.applySubtitleTrackOverride(exoPlayer, currentTracks, subOpt)
                                            showSubtitleDialog = false
                                        }
                                        .padding(vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    RadioButton(
                                        selected = subtitlesEnabled && subOpt.isSelected,
                                        onClick = {
                                            subtitlesEnabled = true
                                            Media3TrackInspector.applySubtitleTrackOverride(exoPlayer, currentTracks, subOpt)
                                            showSubtitleDialog = false
                                        },
                                        colors = RadioButtonDefaults.colors(selectedColor = EmeraldOnline)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(text = subOpt.label, color = Color.White)
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showSubtitleDialog = false }) {
                        Text("Close", color = ElectricBlueBright)
                    }
                },
                containerColor = NavySurface
            )
        }

        // Source Selector Dialog (Primary / Backup Servers)
        if (showSourcesDialog) {
            AlertDialog(
                onDismissRequest = { showSourcesDialog = false },
                title = { Text("Playback Sources", color = Color.White) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        availableSources.forEach { src ->
                            val isSelected = src.url.equals(playbackUrl, ignoreCase = true)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        attemptedUrls = attemptedUrls - src.url
                                        failoverNotice = null
                                        errorMessage = null
                                        selectedSourceUrl = src.url
                                        showSourcesDialog = false
                                    }
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(
                                    selected = isSelected,
                                    onClick = {
                                        attemptedUrls = attemptedUrls - src.url
                                        failoverNotice = null
                                        errorMessage = null
                                        selectedSourceUrl = src.url
                                        showSourcesDialog = false
                                    },
                                    colors = RadioButtonDefaults.colors(selectedColor = EmeraldOnline)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Column {
                                    Text(text = src.label, color = Color.White, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        text = if (src.url.startsWith("/")) "Local offline storage" else src.format,
                                        color = ElectricBlueBright,
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showSourcesDialog = false }) {
                        Text("Close", color = ElectricBlueBright)
                    }
                },
                containerColor = NavySurface
            )
        }
    }
}

@Composable
private fun VodSourceUnavailableOverlay(
    mediaItem: EntertainmentMediaItem,
    episode: MediaEpisode?,
    allEpisodes: List<MediaEpisode>,
    playbackMode: VodPlaybackMode,
    onBack: () -> Unit,
    onSelectEpisode: (MediaEpisode) -> Unit,
    onSwitchToTrailer: (() -> Unit)?
) {
    val nextPlayableEpisode = remember(allEpisodes, episode) {
        if (episode == null) null
        else {
            val ordered = allEpisodes.sortedWith(compareBy<MediaEpisode> { it.seasonNumber }.thenBy { it.episodeNumber })
            val idx = ordered.indexOfFirst { it.id == episode.id }
            ordered.drop((idx + 1).coerceAtLeast(0)).firstOrNull { EntertainmentDomainHelpers.isPlayableEpisode(it) }
                ?: ordered.firstOrNull { it.id != episode.id && EntertainmentDomainHelpers.isPlayableEpisode(it) }
        }
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .safeDrawingPadding()
            .padding(24.dp)
            .testTag("vod_source_unavailable_card")
    ) {
        IconButton(
            onClick = onBack,
            modifier = Modifier
                .align(Alignment.TopStart)
                .testTag("vod_back_btn")
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(R.string.cd_back),
                tint = Color.White
            )
        }
        Surface(
            color = Color(0xFF141824),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, LivePulseRed.copy(alpha = 0.45f)),
            modifier = Modifier.align(Alignment.Center)
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Movie,
                    contentDescription = null,
                    tint = LivePulseRed,
                    modifier = Modifier.size(36.dp)
                )
                Text(
                    text = when {
                        playbackMode == VodPlaybackMode.TRAILER -> "Official Trailer Not Available"
                        episode != null -> "Episode Playback Source Not Available"
                        else -> "Full Movie Playback Source Not Available"
                    },
                    color = Color.White,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = if (episode != null) {
                        "\"${mediaItem.displayTitle}\" S${episode.seasonNumber} E${episode.episodeNumber} has verified metadata, but no licensed video stream URL (.m3u8 / .mpd / .mp4) is linked to this episode yet."
                    } else if (playbackMode == VodPlaybackMode.TRAILER) {
                        "No verified trailer URL is currently available for \"${mediaItem.displayTitle}\"."
                    } else {
                        "\"${mediaItem.displayTitle}\" currently provides TMDB metadata only. Full playback requires attaching an authorized video stream in Admin Console."
                    },
                    color = Color.LightGray,
                    style = MaterialTheme.typography.bodySmall,
                    textAlign = TextAlign.Center
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = onBack) {
                        Text("Go Back", color = Color.White)
                    }
                    if (nextPlayableEpisode != null) {
                        Button(onClick = { onSelectEpisode(nextPlayableEpisode) }) {
                            Text("Play S${nextPlayableEpisode.seasonNumber} E${nextPlayableEpisode.episodeNumber}")
                        }
                    } else if (playbackMode == VodPlaybackMode.FULL &&
                        EntertainmentDomainHelpers.hasDistinctTrailer(mediaItem) &&
                        onSwitchToTrailer != null
                    ) {
                        Button(
                            onClick = onSwitchToTrailer,
                            colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue)
                        ) {
                            Text("Watch Official Trailer")
                        }
                    }
                }
            }
        }
    }
}

internal fun resolveVodPlayerSources(
    mediaItem: EntertainmentMediaItem,
    episode: MediaEpisode?,
    offlineFilePath: String = "",
    playbackMode: VodPlaybackMode = VodPlaybackMode.FULL,
    initialSourceUrl: String = ""
): List<MediaPlaybackSource> {
    if (playbackMode == VodPlaybackMode.TRAILER) {
        val trailer = mediaItem.trailerUrl.trim()
        if (!EntertainmentDomainHelpers.isSafePlaybackUrl(trailer)) return emptyList()
        val fmt = EntertainmentDomainHelpers.detectSourceFormat(trailer)
        return listOf(
            MediaPlaybackSource(
                url = trailer,
                label = "Official Trailer (${fmt.label})",
                format = fmt.value,
                isPrimary = true,
                isAuthorized = true,
                status = ContentAvailabilityStatus.AVAILABLE.value
            )
        )
    }

    val offline = offlineFilePath.trim().takeIf { it.isNotBlank() }?.let { path ->
        MediaPlaybackSource(
            url = path,
            label = "Offline Downloaded File",
            format = MediaSourceFormat.MP4.value,
            isPrimary = true,
            isAuthorized = true,
            status = ContentAvailabilityStatus.AVAILABLE.value
        )
    }

    val remoteSources = if (episode != null) {
        EntertainmentDomainHelpers.resolveEpisodeFullSources(episode)
    } else {
        EntertainmentDomainHelpers.resolveMediaFullSources(mediaItem)
    }

    val combined = buildList {
        if (offline != null) add(offline)
        addAll(remoteSources)
    }
    val preferred = initialSourceUrl.trim()
    if (preferred.isNotBlank()) {
        val matched = combined.firstOrNull { it.url.equals(preferred, ignoreCase = true) }
        if (matched != null) {
            return listOf(matched) + combined.filterNot { it.url.equals(preferred, ignoreCase = true) }
        }
    }
    return combined
}

internal fun nextFailoverSource(
    sources: List<MediaPlaybackSource>,
    attemptedUrls: Set<String>
): MediaPlaybackSource? {
    return sources.firstOrNull { src ->
        attemptedUrls.none { it.equals(src.url, ignoreCase = true) }
    }
}

internal fun resolveValidDurationMs(rawDuration: Long): Long =
    if (rawDuration > 0L && rawDuration != C.TIME_UNSET) rawDuration else 0L

internal fun computeForwardSeekPositionMs(
    currentPositionMs: Long,
    durationMs: Long,
    deltaMs: Long = 10_000L
): Long {
    val safeCurrent = currentPositionMs.coerceAtLeast(0L)
    val target = safeCurrent + deltaMs.coerceAtLeast(0L)
    return if (durationMs > 0L) target.coerceAtMost(durationMs) else target
}

internal fun mapVodPlaybackError(error: PlaybackException): String {
    val causeMsg = generateSequence<Throwable>(error) { it.cause }
        .mapNotNull { it.message }
        .joinToString(" ")
    return when (error.errorCode) {
        PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS -> {
            when {
                causeMsg.contains("403") -> "Access denied by server (HTTP 403). Source may be expired or geo-restricted."
                causeMsg.contains("404") -> "Video source not found (HTTP 404). Link may be broken or removed."
                causeMsg.contains("410") -> "Video link has expired (HTTP 410 Gone)."
                causeMsg.contains("429") -> "Server rate-limited this request (HTTP 429). Wait a moment and retry."
                else -> "Server returned an HTTP error (${error.errorCodeName}). Source unavailable."
            }
        }
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT ->
            "Network connection failed or timed out. Check your internet and retry."
        PlaybackException.ERROR_CODE_IO_CLEARTEXT_NOT_PERMITTED ->
            "Blocked insecure HTTP video link. Use an HTTPS source."
        PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
        PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED,
        PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
        PlaybackException.ERROR_CODE_DECODER_INIT_FAILED ->
            "This video format/codec is unsupported on this device (${error.errorCodeName})."
        PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND ->
            "Offline or remote video file not found."
        else -> "Playback failed (${error.errorCodeName}). Check network or try another source."
    }
}

private tailrec fun Context.findActivityOrNull(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivityOrNull()
    else -> null
}

private class VodYtBridge(
    private val onReady: () -> Unit,
    private val onPlaying: () -> Unit,
    private val onError: (Int) -> Unit,
    private val onApiFailed: () -> Unit
) {
    @JavascriptInterface
    fun onPlayerReady() = onReady()

    @JavascriptInterface
    fun onPlayerStateChange(state: Int) {
        if (state == 1) onPlaying()
    }

    @JavascriptInterface
    fun onPlayerError(code: Int) = onError(code)

    @JavascriptInterface
    fun onApiLoadFailed() = onApiFailed()
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun VodYouTubeEmbedPlayer(
    title: String,
    subtitle: String,
    videoId: String,
    watchUrl: String,
    isFullscreen: Boolean,
    onToggleFullscreen: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val appOrigin = remember(context.packageName) { resolveYouTubeEmbedOrigin(context.packageName) }
    val embedHtml = remember(videoId, appOrigin) {
        buildYouTubeEmbedHtml(videoId = videoId, channelId = "", appOrigin = appOrigin, preferChannelLive = false)
    }

    var reloadNonce by remember(videoId) { mutableIntStateOf(0) }
    var isLoading by remember(videoId, reloadNonce) { mutableStateOf(true) }
    var errorMessage by remember(videoId, reloadNonce) { mutableStateOf<String?>(null) }

    BackHandler(onBack = onBack)

    LaunchedEffect(videoId, reloadNonce) {
        delay(14_000L)
        if (isLoading && errorMessage == null) {
            isLoading = false
            errorMessage = "YouTube trailer took too long to load. Tap Retry or Open YouTube."
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .testTag("vod_youtube_player_screen")
    ) {
        if (embedHtml != null && errorMessage == null) {
            key(videoId, reloadNonce) {
                var webViewRef by remember { mutableStateOf<WebView?>(null) }
                val ytLifecycleOwner = LocalLifecycleOwner.current
                DisposableEffect(ytLifecycleOwner, webViewRef) {
                    val observer = LifecycleEventObserver { _, event ->
                        when (event) {
                            Lifecycle.Event.ON_PAUSE -> runCatching { webViewRef?.onPause() }
                            Lifecycle.Event.ON_RESUME -> runCatching { webViewRef?.onResume() }
                            else -> Unit
                        }
                    }
                    ytLifecycleOwner.lifecycle.addObserver(observer)
                    onDispose {
                        ytLifecycleOwner.lifecycle.removeObserver(observer)
                    }
                }
                DisposableEffect(Unit) {
                    onDispose {
                        runCatching {
                            webViewRef?.onPause()
                            webViewRef?.stopLoading()
                            webViewRef?.removeJavascriptInterface("AndroidYt")
                            webViewRef?.loadUrl("about:blank")
                            webViewRef?.destroy()
                        }
                        webViewRef = null
                    }
                }
                AndroidView(
                    factory = { ctx ->
                        WebView(ctx).apply {
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                            setBackgroundColor(android.graphics.Color.BLACK)
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.mediaPlaybackRequiresUserGesture = false
                            settings.loadWithOverviewMode = true
                            settings.useWideViewPort = true
                            settings.allowFileAccess = false
                            settings.allowContentAccess = false
                            settings.setSupportMultipleWindows(false)
                            settings.javaScriptCanOpenWindowsAutomatically = false
                            settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                            webChromeClient = WebChromeClient()
                            webViewClient = object : WebViewClient() {
                                override fun shouldOverrideUrlLoading(
                                    view: WebView?,
                                    request: WebResourceRequest?
                                ): Boolean {
                                    val target = request?.url?.toString().orEmpty()
                                    if (target.startsWith("https://www.youtube.com/embed/") ||
                                        target.startsWith("https://www.youtube-nocookie.com/embed/") ||
                                        target == appOrigin ||
                                        target.startsWith("$appOrigin/")
                                    ) {
                                        return false
                                    }
                                    if (request?.hasGesture() == true &&
                                        EntertainmentDomainHelpers.isSafePlaybackUrl(target)
                                    ) {
                                        runCatching {
                                            ctx.startActivity(
                                                Intent(Intent.ACTION_VIEW, target.toUri()).apply {
                                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                }
                                            )
                                        }
                                    }
                                    return true
                                }

                                override fun onReceivedError(
                                    view: WebView?,
                                    request: WebResourceRequest?,
                                    error: WebResourceError?
                                ) {
                                    if (request?.isForMainFrame == true) {
                                        isLoading = false
                                        errorMessage = "Unable to load YouTube trailer player."
                                    }
                                }

                                override fun onReceivedSslError(
                                    view: WebView?,
                                    handler: SslErrorHandler?,
                                    error: SslError?
                                ) {
                                    handler?.cancel()
                                    isLoading = false
                                    errorMessage = "Secure connection error while loading trailer."
                                }
                            }
                            addJavascriptInterface(
                                VodYtBridge(
                                    onReady = { post { isLoading = false } },
                                    onPlaying = { post { isLoading = false; errorMessage = null } },
                                    onError = { code ->
                                        post {
                                            isLoading = false
                                            errorMessage = if (code in listOf(101, 150, 152, 153)) {
                                                "This video owner restricted embedded playback (Error $code). Open it in YouTube or try another title."
                                            } else {
                                                "Trailer playback failed (Error $code). Tap Retry or open in YouTube."
                                            }
                                        }
                                    },
                                    onApiFailed = {
                                        post {
                                            isLoading = false
                                            errorMessage = "YouTube player failed to load. Check internet and Retry."
                                        }
                                    }
                                ),
                                "AndroidYt"
                            )
                            loadDataWithBaseURL(appOrigin, embedHtml, "text/html", "utf-8", null)
                            webViewRef = this
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }
        } else {
            Surface(
                color = Color(0xFF141824),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, LivePulseRed.copy(alpha = 0.45f)),
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(24.dp)
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = errorMessage ?: "Trailer stream unavailable.",
                        color = Color.White,
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(onClick = { reloadNonce++ }) {
                            Icon(Icons.Filled.Refresh, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Retry")
                        }
                        if (EntertainmentDomainHelpers.isSafePlaybackUrl(watchUrl)) {
                            OutlinedButton(
                                onClick = {
                                    runCatching {
                                        context.startActivity(
                                            Intent(Intent.ACTION_VIEW, watchUrl.toUri()).apply {
                                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                            }
                                        )
                                    }
                                },
                                border = BorderStroke(1.dp, LivePulseRed)
                            ) {
                                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, tint = LivePulseRed)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Open YouTube", color = Color.White)
                            }
                        }
                    }
                }
            }
        }

        if (isLoading && errorMessage == null) {
            CircularProgressIndicator(
                color = LivePulseRed,
                modifier = Modifier.align(Alignment.Center)
            )
        }

        // Top Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .background(Color.Black.copy(alpha = 0.65f))
                .let { if (!isFullscreen) it.safeDrawingPadding() else it }
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("vod_back_btn")) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.cd_back),
                    tint = Color.White
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = Color.White,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    color = ElectricBlueBright,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = { reloadNonce++ }) {
                Icon(Icons.Filled.Refresh, contentDescription = "Reload", tint = Color.White)
            }
            IconButton(onClick = onToggleFullscreen) {
                Icon(
                    imageVector = if (isFullscreen) Icons.Filled.FullscreenExit else Icons.Filled.Fullscreen,
                    contentDescription = "Fullscreen",
                    tint = Color.White
                )
            }
        }
    }
}
