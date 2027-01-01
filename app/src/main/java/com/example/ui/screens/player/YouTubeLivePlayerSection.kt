package com.example.ui.screens.player

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.net.http.SslError
import android.util.Log
import androidx.core.net.toUri
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.data.model.Channel
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CrispWhite
import com.example.ui.theme.DeepNavy
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricBlueBright
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.LivePulseRed
import com.example.ui.theme.ObsidianBlack
import kotlinx.coroutines.delay
import java.net.URLEncoder

private val SAFE_YT_VIDEO_REGEX = Regex("^[a-zA-Z0-9_-]{11}$")
private val SAFE_YT_CHANNEL_REGEX = Regex("^UC[a-zA-Z0-9_-]{20,26}$")
private val SAFE_ORIGIN_HOST_REGEX = Regex("^[a-z0-9][a-z0-9.-]*[a-z0-9]$")

internal const val YOUTUBE_LOADING_TIMEOUT_MS = 9_500L

enum class YouTubePlaybackMode(val badgeLabel: String) {
    LIVE_NOW("LIVE NOW"),
    LOADING("LOADING"),
    PLAYING("PLAYING"),
    BUFFERING("BUFFERING"),
    EXTERNAL_YOUTUBE_ONLY("YOUTUBE ONLY"),
    EMBED_NOT_ALLOWED("EMBED NOT ALLOWED"),
    LIVE_ENDED("LIVE ENDED"),
    TEMPORARILY_UNAVAILABLE("TEMPORARILY UNAVAILABLE"),
    OFFLINE("OFFLINE"),
    PAUSED("PAUSED"),
    // Backwards compatibility aliases
    IN_APP_LIVE("LIVE NOW"),
    UNAVAILABLE("TEMPORARILY UNAVAILABLE"),
    ERROR_RETRYABLE("RETRY NEEDED")
}

data class YouTubeErrorInfo(
    val code: Int,
    val title: String,
    val messageBn: String,
    val isEmbedRestricted: Boolean = false,
    val isRetryable: Boolean = true,
    val externalOnly: Boolean = false,
    val canFallbackToChannelLive: Boolean = false,
    val userTitleBn: String = title,
    val userMessageBn: String = messageBn
)

data class YouTubeTelemetryEvent(
    val onReadyFired: Boolean = false,
    val stateCode: Int? = null,
    val errorCode: Int? = null,
    val errorMessage: String = "",
    val firstFrameConfirmed: Boolean = false,
    val isBufferingEvent: Boolean = false
)

internal fun resolveYouTubeEmbedOrigin(packageName: String): String {
    val sanitized = packageName.trim().lowercase().replace(Regex("[^a-z0-9.-]"), "")
    val host = if (SAFE_ORIGIN_HOST_REGEX.matches(sanitized) && sanitized.contains('.')) {
        sanitized
    } else {
        "com.aistudio.iptvchannel.rxkwzp"
    }
    return "https://$host"
}

internal fun classifyYouTubeErrorInfo(code: Int): YouTubeErrorInfo = when (code) {
    2 -> YouTubeErrorInfo(
        code = 2,
        title = "Invalid Video Parameter (Error 2)",
        messageBn = "YouTube ভিডিও আইডি বা প্লেয়ার প্যারামিটার সঠিক নয় (Error 2)। চ্যানেলের লাইভ ফিড আবার চেক করা হচ্ছে অথবা YouTube-এ খুলুন।",
        isEmbedRestricted = false,
        isRetryable = true,
        externalOnly = false,
        canFallbackToChannelLive = true,
        userTitleBn = "লাইভ লিংক যাচাই হচ্ছে",
        userMessageBn = "এই ভিডিওটির লিংক পুরোনো হতে পারে। অফিসিয়াল চ্যানেলের লাইভ ফিড খোঁজা হচ্ছে অথবা নিচের বাটন থেকে YouTube-এ দেখুন।"
    )
    5 -> YouTubeErrorInfo(
        code = 5,
        title = "HTML5 Player Error (Error 5)",
        messageBn = "ডিভাইসের HTML5 WebView প্লেয়ারে ভিডিও চালু করা যায়নি (Error 5)। 'Retry' চাপুন অথবা YouTube-এ দেখুন।",
        isEmbedRestricted = false,
        isRetryable = true,
        externalOnly = false,
        canFallbackToChannelLive = false,
        userTitleBn = "প্লেয়ারে সাময়িক সমস্যা",
        userMessageBn = "অ্যাপের ভেতরের প্লেয়ারে ভিডিওটি চালু করা যায়নি। পুনরায় চেষ্টা করুন অথবা সরাসরি YouTube-এ দেখুন।"
    )
    100 -> YouTubeErrorInfo(
        code = 100,
        title = "Stream Unavailable / Ended (Error 100)",
        messageBn = "এই YouTube লাইভ ভিডিওটি শেষ হয়ে গেছে, প্রাইভেট বা সরিয়ে ফেলা হয়েছে (Error 100)।",
        isEmbedRestricted = false,
        isRetryable = false,
        externalOnly = true,
        canFallbackToChannelLive = true,
        userTitleBn = "সম্প্রচারটি এখন অফলাইন",
        userMessageBn = "এই লাইভ ভিডিওটি শেষ হয়ে গেছে অথবা বর্তমানে পাওয়া যাচ্ছে না। অফিসিয়াল চ্যানেলটি YouTube-এ খুলে দেখতে পারেন।"
    )
    101, 150 -> YouTubeErrorInfo(
        code = code,
        title = "Embedding Restricted by Owner (Error $code)",
        messageBn = "ব্রডকাস্টার বাইরের অ্যাপে সরাসরি প্লেব্যাক বন্ধ রেখেছে (Error $code)। নিচের 'Watch on YouTube' বাটনে অফিসিয়াল চ্যানেলে দেখুন।",
        isEmbedRestricted = true,
        isRetryable = false,
        externalOnly = true,
        canFallbackToChannelLive = false,
        userTitleBn = "অফিসিয়াল YouTube-এ দেখুন",
        userMessageBn = "ব্রডকাস্টার অ্যাপের ভেতরে সরাসরি এম্বেড প্লেব্যাক বন্ধ রেখেছে। নিচের বাটনে চাপ দিয়ে অফিসিয়াল YouTube-এ দেখুন।"
    )
    152 -> YouTubeErrorInfo(
        code = 152,
        title = "Embed Configuration / Restriction (Error 152)",
        messageBn = "YouTube এই ভিডিওটির ইন-অ্যাপ এম্বেড প্লেব্যাক গ্রহণ করেনি (Error 152)। ব্রডকাস্টারের এম্বেড সীমাবদ্ধতা বা WebView অরিজিন যাচাই ব্যর্থ হয়েছে। 'Retry' চেষ্টা করুন অথবা অফিসিয়াল YouTube-এ দেখুন।",
        isEmbedRestricted = true,
        isRetryable = true,
        externalOnly = true,
        canFallbackToChannelLive = false,
        userTitleBn = "অফিসিয়াল YouTube-এ দেখুন",
        userMessageBn = "এই লাইভ সম্প্রচারটি অ্যাপের ভেতরে চালানো যাচ্ছে না। নিরবচ্ছিন্নভাবে দেখতে নিচের বাটন থেকে অফিসিয়াল YouTube বা পোর্টাল খুলুন।"
    )
    153 -> YouTubeErrorInfo(
        code = 153,
        title = "Referrer / Origin Required (Error 153)",
        messageBn = "YouTube প্লেয়ারের জন্য বৈধ HTTP Referer/Origin প্রয়োজন (Error 153)। 'Retry' চেষ্টা করুন অথবা 'Watch on YouTube' ব্যবহার করুন।",
        isEmbedRestricted = true,
        isRetryable = true,
        externalOnly = true,
        canFallbackToChannelLive = false,
        userTitleBn = "অফিসিয়াল YouTube-এ দেখুন",
        userMessageBn = "ব্রডকাস্টারের নিরাপত্তাজনিত শর্তের কারণে ভিডিওটি সরাসরি এখানে চালু হচ্ছে না। অফিসিয়াল YouTube বা পোর্টালে দেখতে পারেন।"
    )
    else -> YouTubeErrorInfo(
        code = code,
        title = "YouTube Playback Error ($code)",
        messageBn = "YouTube Live প্লেব্যাক ত্রুটি (Error $code)। 'Retry' অথবা 'Watch on YouTube' চেষ্টা করুন।",
        isEmbedRestricted = false,
        isRetryable = true,
        externalOnly = false,
        canFallbackToChannelLive = false,
        userTitleBn = "স্ট্রিমে সমস্যা হয়েছে",
        userMessageBn = "এই মুহূর্তে ভিডিওটি চালু করা যায়নি। পুনরায় চেষ্টা করুন অথবা সরাসরি YouTube-এ দেখুন।"
    )
}

internal fun classifyYouTubeError(code: Int): String = classifyYouTubeErrorInfo(code).messageBn

private class YouTubeBridgeCallbacks(
    private val onReady: () -> Unit,
    private val onState: (Int) -> Unit,
    private val onError: (Int) -> Unit,
    private val onApiFailed: () -> Unit
) {
    @JavascriptInterface
    fun onPlayerReady() {
        onReady()
    }

    @JavascriptInterface
    fun onPlayerStateChange(state: Int) {
        onState(state)
    }

    @JavascriptInterface
    fun onPlayerError(code: Int) {
        onError(code)
    }

    @JavascriptInterface
    fun onApiLoadFailed() {
        onApiFailed()
    }
}

private fun openExternalYouTubeUrl(
    context: Context,
    uriHandler: UriHandler,
    url: String
) {
    val raw = url.trim()
    val clean = when {
        raw.startsWith("http://www.youtube.com/", ignoreCase = true) ||
            raw.startsWith("http://youtube.com/", ignoreCase = true) ||
            raw.startsWith("http://m.youtube.com/", ignoreCase = true) ||
            raw.startsWith("http://youtu.be/", ignoreCase = true) ->
            "https://" + raw.removePrefix("http://").removePrefix("HTTP://")
        else -> raw
    }
    if (!com.example.data.network.BulkCatalogParser.isSafeHttpUrl(clean)) return
    val ytIntent = Intent(Intent.ACTION_VIEW, clean.toUri()).apply {
        setPackage("com.google.android.youtube")
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    val launchedYt = runCatching { context.startActivity(ytIntent) }.isSuccess
    if (!launchedYt) {
        val browserIntent = Intent(Intent.ACTION_VIEW, clean.toUri()).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val launchedBrowser = runCatching { context.startActivity(browserIntent) }.isSuccess
        if (!launchedBrowser) {
            runCatching { uriHandler.openUri(clean) }
        }
    }
}

internal fun buildYouTubeEmbedHtml(
    videoId: String,
    channelId: String,
    appOrigin: String,
    preferChannelLive: Boolean = false
): String? {
    val cleanVid = if (preferChannelLive) {
        null
    } else {
        videoId.trim().takeIf { SAFE_YT_VIDEO_REGEX.matches(it) }
    }
    val cleanCid = channelId.trim().takeIf { SAFE_YT_CHANNEL_REGEX.matches(it) }
    if (cleanVid == null && cleanCid == null) return null

    val encodedOrigin = URLEncoder.encode(appOrigin, "UTF-8")

    val iframeOrDiv = if (cleanVid != null) {
        """<div id="ytplayer"></div>"""
    } else {
        """<iframe id="ytplayer" src="https://www.youtube.com/embed/live_stream?channel=$cleanCid&autoplay=1&playsinline=1&controls=1&enablejsapi=1&rel=0&modestbranding=1&fs=1&origin=$encodedOrigin&widget_referrer=$encodedOrigin" referrerpolicy="strict-origin-when-cross-origin" allow="autoplay; encrypted-media; picture-in-picture; fullscreen; web-share" allowfullscreen frameborder="0" onload="if (window.AndroidYt) window.AndroidYt.onPlayerReady();"></iframe>"""
    }

    val playerInitJs = if (cleanVid != null) {
        """
        function applyIframePolicies() {
            var frame = document.getElementById('ytplayer');
            if (frame && frame.tagName === 'IFRAME') {
                frame.setAttribute('referrerpolicy', 'strict-origin-when-cross-origin');
                frame.setAttribute('allow', 'autoplay; encrypted-media; picture-in-picture; fullscreen');
                frame.setAttribute('allowfullscreen', 'true');
            }
        }
        function onYouTubeIframeAPIReady() {
            window.ytPlayer = new YT.Player('ytplayer', {
                width: '100%',
                height: '100%',
                videoId: '$cleanVid',
                host: 'https://www.youtube.com',
                playerVars: {
                    autoplay: 1,
                    playsinline: 1,
                    controls: 1,
                    rel: 0,
                    modestbranding: 1,
                    fs: 1,
                    enablejsapi: 1,
                    origin: '$appOrigin',
                    widget_referrer: '$appOrigin'
                },
                events: {
                    onReady: function(e) {
                        applyIframePolicies();
                        if (window.AndroidYt) window.AndroidYt.onPlayerReady();
                        try { e.target.playVideo(); } catch (_) {}
                    },
                    onStateChange: function(e) {
                        if (window.AndroidYt) window.AndroidYt.onPlayerStateChange(e.data);
                    },
                    onError: function(e) {
                        if (window.AndroidYt) window.AndroidYt.onPlayerError(e.data);
                    }
                }
            });
            applyIframePolicies();
        }
        """.trimIndent()
    } else {
        """
        function onYouTubeIframeAPIReady() {
            window.ytPlayer = new YT.Player('ytplayer', {
                events: {
                    onReady: function(e) {
                        if (window.AndroidYt) window.AndroidYt.onPlayerReady();
                        try { e.target.playVideo(); } catch (_) {}
                    },
                    onStateChange: function(e) {
                        if (window.AndroidYt) window.AndroidYt.onPlayerStateChange(e.data);
                    },
                    onError: function(e) {
                        if (window.AndroidYt) window.AndroidYt.onPlayerError(e.data);
                    }
                }
            });
        }
        """.trimIndent()
    }

    return """
        <!DOCTYPE html>
        <html>
        <head>
            <meta charset="utf-8">
            <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no">
            <meta name="referrer" content="strict-origin-when-cross-origin">
            <style>
                * { box-sizing: border-box; margin: 0; padding: 0; }
                html, body { width: 100%; height: 100%; background: #000; overflow: hidden; }
                #ytplayer, iframe { width: 100%; height: 100%; border: 0; display: block; background: #000; }
            </style>
        </head>
        <body>
            $iframeOrDiv
            <script>
                function handleYtApiError() {
                    if (window.AndroidYt) window.AndroidYt.onApiLoadFailed();
                }
                $playerInitJs
            </script>
            <script src="https://www.youtube.com/iframe_api" onerror="handleYtApiError()"></script>
        </body>
        </html>
    """.trimIndent()
}

private fun cleanupWebView(wv: WebView?) {
    if (wv == null) return
    runCatching {
        wv.evaluateJavascript(
            "try { if (window.ytPlayer && ytPlayer.stopVideo) ytPlayer.stopVideo(); } catch (_) {}",
            null
        )
        wv.onPause()
        wv.stopLoading()
        wv.removeJavascriptInterface("AndroidYt")
        wv.loadUrl("about:blank")
        wv.clearHistory()
        wv.removeAllViews()
        wv.destroy()
    }
}

/**
 * Policy-compliant foreground-only official YouTube IFrame Embed player.
 * Uses the app's own HTTPS package origin + strict-origin-when-cross-origin Referrer-Policy
 * to prevent Error 152/153 caused by invalid baseURL/missing referrers.
 * Never extracts raw streams and never bypasses broadcaster embed restrictions.
 */
@SuppressLint("SetJavaScriptEnabled")
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun YouTubeLivePlayerSection(
    channel: Channel,
    isFullscreen: Boolean,
    hasNextChannel: Boolean,
    onBack: () -> Unit,
    onToggleFullscreen: () -> Unit,
    onNextChannel: () -> Unit,
    onFirstFramePlaying: () -> Unit,
    onBufferingEvent: () -> Unit,
    onPlaybackError: (String) -> Unit,
    modifier: Modifier = Modifier,
    onBrightnessDelta: (Float) -> Unit = {},
    onVolumeDelta: (Float) -> Unit = {},
    isNetworkOffline: Boolean = false,
    portalUrl: String = "",
    onPlaybackModeChanged: (YouTubePlaybackMode) -> Unit = {},
    onTelemetryEvent: (YouTubeTelemetryEvent) -> Unit = {}
) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val appOrigin = remember(context.packageName) {
        resolveYouTubeEmbedOrigin(context.packageName)
    }

    val videoId = channel.youtubeVideoId.trim()
    val ytChannelId = channel.youtubeChannelId.trim()
    val initialKnownVid = remember(channel.id, videoId, ytChannelId) {
        videoId.takeIf { SAFE_YT_VIDEO_REGEX.matches(it) }
            ?: if (ytChannelId.isBlank()) {
                com.example.playback.YouTubeLiveResolver.getKnownLiveVideoId(channel.id).orEmpty()
            } else {
                ""
            }
    }
    var activeVideoId by remember(channel.id, videoId) { mutableStateOf(initialKnownVid) }

    val hasValidVideoId = remember(activeVideoId) { SAFE_YT_VIDEO_REGEX.matches(activeVideoId) }
    val hasValidChannelId = remember(ytChannelId) { SAFE_YT_CHANNEL_REGEX.matches(ytChannelId) }
    val watchUrl = remember(channel, activeVideoId) {
        if (activeVideoId.isNotBlank()) "https://www.youtube.com/watch?v=$activeVideoId"
        else channel.bestYouTubeWatchUrl()
    }

    val cleanPortalUrl = remember(portalUrl, channel.officialWebsite) {
        portalUrl.trim().takeIf { com.example.data.network.BulkCatalogParser.isSafeHttpUrl(it) }
            ?: channel.officialWebsite.trim().takeIf { com.example.data.network.BulkCatalogParser.isSafeHttpUrl(it) }
            ?: ""
    }

    var reloadNonce by remember(channel.id) { mutableIntStateOf(0) }
    var useChannelLiveFallback by remember(channel.id, hasValidVideoId, hasValidChannelId) {
        mutableStateOf(!hasValidVideoId && hasValidChannelId)
    }
    var isResolvingChannelLive by remember(channel.id, hasValidVideoId, hasValidChannelId, reloadNonce) {
        mutableStateOf(false)
    }
    var playerReadyFired by remember(channel.id, activeVideoId, useChannelLiveFallback, reloadNonce) {
        mutableStateOf(false)
    }
    var embedRestrictionRetryUsed by remember(channel.id) { mutableStateOf(false) }
    var isLoading by remember(channel.id, useChannelLiveFallback, reloadNonce, activeVideoId) { mutableStateOf(true) }
    var activeError by remember(channel.id, useChannelLiveFallback, reloadNonce) { mutableStateOf<YouTubeErrorInfo?>(null) }
    var isPlayingState by remember(channel.id, useChannelLiveFallback, reloadNonce) { mutableStateOf(false) }
    var playbackMode by remember(channel.id, useChannelLiveFallback, reloadNonce) {
        mutableStateOf(
            when {
                isNetworkOffline -> YouTubePlaybackMode.OFFLINE
                !hasValidVideoId && !hasValidChannelId -> YouTubePlaybackMode.TEMPORARILY_UNAVAILABLE
                else -> YouTubePlaybackMode.LOADING
            }
        )
    }
    var wasOffline by remember(channel.id) { mutableStateOf(isNetworkOffline) }

    // Background refresh of active live Video ID without blocking WebView rendering.
    // On background bot-checks or stale video errors, keep the official /embed/live_stream?channel=... WebView active.
    LaunchedEffect(channel.id, ytChannelId, reloadNonce) {
        if (ytChannelId.isNotBlank() && !isNetworkOffline) {
            val res = com.example.playback.YouTubeLiveResolver.resolveActiveLiveVideo(
                ytChannelId = ytChannelId,
                initialVideoId = activeVideoId,
                forceRefresh = reloadNonce > 0
            )
            when (res) {
                is com.example.playback.YouTubeLiveResolution.ActiveLive -> {
                    if (res.videoId.isNotBlank() && res.videoId != activeVideoId && !isPlayingState) {
                        activeVideoId = res.videoId
                        useChannelLiveFallback = false
                        com.example.playback.YouTubeLiveResolver.updateKnownLiveVideoId(channel.id, res.videoId)
                        if (activeError != null) {
                            activeError = null
                            isLoading = true
                            playbackMode = YouTubePlaybackMode.LOADING
                        }
                    }
                }
                is com.example.playback.YouTubeLiveResolution.EmbedRestricted -> {
                    if (!useChannelLiveFallback && hasValidChannelId && !isPlayingState) {
                        useChannelLiveFallback = true
                        activeVideoId = ""
                    } else if (!isPlayingState) {
                        playbackMode = YouTubePlaybackMode.EMBED_NOT_ALLOWED
                        activeError = YouTubeErrorInfo(
                            code = 150,
                            title = "Embed Not Allowed",
                            messageBn = "ব্রডকাস্টার বাইরের অ্যাপে সরাসরি প্লেব্যাক বন্ধ রেখেছে। নিরবচ্ছিন্নভাবে দেখতে নিচের বাটন থেকে অফিসিয়াল YouTube খুলুন।",
                            isEmbedRestricted = true,
                            isRetryable = false,
                            externalOnly = true,
                            userTitleBn = "অফিসিয়াল YouTube-এ সম্প্রচারটি দেখুন",
                            userMessageBn = "ব্রডকাস্টার এই চ্যানেলটির লাইভ স্ট্রিমিং সরাসরি অফিসিয়াল YouTube অ্যাপে দেখার অনুমোদন দিয়েছেন। নিচের বাটন চেপে উপভোগ করুন।"
                        )
                        isLoading = false
                        isPlayingState = false
                    }
                }
                is com.example.playback.YouTubeLiveResolution.NoActiveLive -> {
                    // Always allow the official live_stream iframe to load inside the real Android WebView
                    if (!isPlayingState && !useChannelLiveFallback && hasValidChannelId) {
                        useChannelLiveFallback = true
                    }
                }
                else -> {
                    if (!isPlayingState && activeVideoId.isBlank() && hasValidChannelId) {
                        useChannelLiveFallback = true
                    }
                }
            }
        }
        isResolvingChannelLive = false
    }

    val embedHtml = remember(activeVideoId, ytChannelId, appOrigin, useChannelLiveFallback, hasValidChannelId) {
        buildYouTubeEmbedHtml(
            videoId = activeVideoId,
            channelId = ytChannelId,
            appOrigin = appOrigin,
            preferChannelLive = useChannelLiveFallback && hasValidChannelId
        )
    }

    LaunchedEffect(playbackMode) {
        onPlaybackModeChanged(playbackMode)
    }

    // Automatically recover when internet reconnects after being offline
    LaunchedEffect(isNetworkOffline) {
        if (isNetworkOffline) {
            wasOffline = true
            isLoading = false
            isPlayingState = false
            playbackMode = YouTubePlaybackMode.OFFLINE
            val offlineError = YouTubeErrorInfo(
                code = -1,
                title = "ইন্টারনেট সংযোগ বিচ্ছিন্ন",
                messageBn = "ইন্টারনেট সংযোগ নেই। সংযোগ ফিরে এলে YouTube Live স্বয়ংক্রিয়ভাবে চালু হবে।",
                isRetryable = true,
                userTitleBn = "ইন্টারনেট সংযোগ বিচ্ছিন্ন",
                userMessageBn = "ইন্টারনেট সংযোগ পাওয়া যাচ্ছে না। সংযোগ ফিরে এলে পুনরায় চালু হবে।"
            )
            activeError = offlineError
            onTelemetryEvent(
                YouTubeTelemetryEvent(
                    errorCode = offlineError.code,
                    errorMessage = offlineError.messageBn
                )
            )
        } else if (wasOffline) {
            wasOffline = false
            activeError = null
            isLoading = true
            playbackMode = YouTubePlaybackMode.LOADING
            reloadNonce++
        }
    }

    // Hard startup deadline decoupled from buffering flicker so the player NEVER hangs
    // indefinitely on "Loading Official YouTube Live Embed".
    LaunchedEffect(channel.id, useChannelLiveFallback, reloadNonce, isNetworkOffline, embedHtml) {
        if (embedHtml != null && !isNetworkOffline) {
            delay(YOUTUBE_LOADING_TIMEOUT_MS)
            // Only time out if the YouTube player never became ready and is not playing.
            if (!isPlayingState && !playerReadyFired && activeError == null) {
                // If a specific videoId stayed unstarted/hung, try the official channel live stream ONCE
                if (!useChannelLiveFallback && hasValidVideoId && hasValidChannelId) {
                    Log.w(
                        "YouTubeLivePlayer",
                        "Startup timeout on videoId=$videoId for ${channel.name} (${channel.id}); trying official channel live embed $ytChannelId"
                    )
                    useChannelLiveFallback = true
                    isLoading = true
                    activeError = null
                    playbackMode = YouTubePlaybackMode.LOADING
                    return@LaunchedEffect
                }
                Log.w(
                    "YouTubeLivePlayer",
                    "Startup timeout (${YOUTUBE_LOADING_TIMEOUT_MS}ms) for ${channel.name} (${channel.id}), vid=$videoId, cid=$ytChannelId, channelFallback=$useChannelLiveFallback"
                )
                isLoading = false
                isPlayingState = false
                val timeoutError = YouTubeErrorInfo(
                    code = -2,
                    title = "Loading Timeout",
                    messageBn = "YouTube Live প্লেয়ার লোড হতে অতিরিক্ত সময় নিচ্ছে। আপনার নেটওয়ার্ক চেক করে 'Retry' চাপুন অথবা নিচের 'Watch on YouTube' বাটনে দেখুন।",
                    isRetryable = true,
                    externalOnly = watchUrl.isNotBlank(),
                    userTitleBn = "সংযোগে অতিরিক্ত সময় লাগছে",
                    userMessageBn = "লাইভ ভিডিওটি এখন চালু করা যাচ্ছে না। পুনরায় চেষ্টা করুন অথবা সরাসরি অফিসিয়াল YouTube-এ দেখুন।"
                )
                activeError = timeoutError
                playbackMode = if (watchUrl.isNotBlank()) {
                    YouTubePlaybackMode.EXTERNAL_YOUTUBE_ONLY
                } else {
                    YouTubePlaybackMode.ERROR_RETRYABLE
                }
                onTelemetryEvent(
                    YouTubeTelemetryEvent(
                        errorCode = timeoutError.code,
                        errorMessage = timeoutError.messageBn
                    )
                )
                onPlaybackError(timeoutError.userMessageBn)
            }
        }
    }

    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var containerSize by remember { mutableStateOf(IntSize.Zero) }

    DisposableEffect(lifecycleOwner, webViewRef) {
        val observer = LifecycleEventObserver { _, event ->
            val wv = webViewRef ?: return@LifecycleEventObserver
            when (event) {
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> {
                    wv.evaluateJavascript(
                        "try { if (window.ytPlayer && ytPlayer.pauseVideo) ytPlayer.pauseVideo(); } catch (_) {}",
                        null
                    )
                    wv.onPause()
                }
                Lifecycle.Event.ON_RESUME -> {
                    wv.onResume()
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    fun triggerManualRetry() {
        activeError = null
        isLoading = true
        isPlayingState = false
        playbackMode = YouTubePlaybackMode.LOADING
        reloadNonce++
    }

    val badgeColor = when (playbackMode) {
        YouTubePlaybackMode.LIVE_NOW,
        YouTubePlaybackMode.PLAYING,
        YouTubePlaybackMode.IN_APP_LIVE -> EmeraldOnline
        YouTubePlaybackMode.EXTERNAL_YOUTUBE_ONLY,
        YouTubePlaybackMode.EMBED_NOT_ALLOWED -> AmberWarning
        YouTubePlaybackMode.OFFLINE,
        YouTubePlaybackMode.LIVE_ENDED,
        YouTubePlaybackMode.TEMPORARILY_UNAVAILABLE,
        YouTubePlaybackMode.UNAVAILABLE,
        YouTubePlaybackMode.ERROR_RETRYABLE -> LivePulseRed
        YouTubePlaybackMode.LOADING,
        YouTubePlaybackMode.BUFFERING -> ElectricBlueBright
        YouTubePlaybackMode.PAUSED -> DeepNavy
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBlack)
            .onSizeChanged { containerSize = it }
            .testTag("youtube_live_player_container")
    ) {
        if (embedHtml != null && activeError == null && !isNetworkOffline) {
            key(channel.id, activeVideoId, useChannelLiveFallback, reloadNonce) {
                var instanceWebView by remember { mutableStateOf<WebView?>(null) }
                DisposableEffect(Unit) {
                    onDispose {
                        cleanupWebView(instanceWebView)
                        if (webViewRef === instanceWebView) {
                            webViewRef = null
                        }
                        instanceWebView = null
                    }
                }
                AndroidView(
                    factory = { ctx ->
                        WebView(ctx).apply {
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                            setBackgroundColor(Color.BLACK)
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.mediaPlaybackRequiresUserGesture = false
                            settings.loadWithOverviewMode = true
                            settings.useWideViewPort = true
                            settings.allowFileAccess = false
                            settings.allowContentAccess = false
                            @Suppress("DEPRECATION")
                            settings.allowFileAccessFromFileURLs = false
                            @Suppress("DEPRECATION")
                            settings.allowUniversalAccessFromFileURLs = false
                            settings.setSupportMultipleWindows(false)
                            settings.javaScriptCanOpenWindowsAutomatically = false
                            settings.setSupportZoom(false)
                            settings.cacheMode = WebSettings.LOAD_DEFAULT
                            settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                            settings.userAgentString = settings.userAgentString
                                ?.replace("; wv", "")
                                ?.replace("wv ", "")
                            runCatching {
                                val cm = CookieManager.getInstance()
                                cm.setAcceptCookie(true)
                                cm.setAcceptThirdPartyCookies(this, true)
                            }
                            webChromeClient = object : WebChromeClient() {
                                override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                                    if (!isFullscreen) onToggleFullscreen()
                                    callback?.onCustomViewHidden()
                                }

                                override fun onHideCustomView() {
                                    if (isFullscreen) onToggleFullscreen()
                                }
                            }
                            webViewClient = object : WebViewClient() {
                                override fun shouldOverrideUrlLoading(
                                    view: WebView?,
                                    request: WebResourceRequest?
                                ): Boolean {
                                    val target = request?.url?.toString().orEmpty()
                                    if (target.startsWith("https://www.youtube.com/embed/") ||
                                        target.startsWith("https://www.youtube-nocookie.com/embed/") ||
                                        target.startsWith("https://m.youtube.com/embed/") ||
                                        target.startsWith("https://consent.youtube.com/") ||
                                        target == appOrigin ||
                                        target.startsWith("$appOrigin/")
                                    ) {
                                        return false
                                    }
                                    if (request?.hasGesture() == true &&
                                        com.example.data.network.BulkCatalogParser.isSafeHttpUrl(target)
                                    ) {
                                        openExternalYouTubeUrl(ctx, uriHandler, target)
                                    }
                                    return true
                                }

                                override fun onReceivedError(
                                    view: WebView?,
                                    request: WebResourceRequest?,
                                    error: WebResourceError?
                                ) {
                                    val failingUrl = request?.url?.toString().orEmpty()
                                    val isCritical = request?.isForMainFrame == true ||
                                        failingUrl.contains("youtube.com/iframe_api")
                                    if (isCritical) {
                                        val desc = error?.description?.toString()?.takeIf { it.isNotBlank() }
                                            ?: "Network error"
                                        Log.w(
                                            "YouTubeLivePlayer",
                                            "WebView error for ${channel.name} (${channel.id}): $desc url=$failingUrl"
                                        )
                                        val errInfo = YouTubeErrorInfo(
                                            code = -3,
                                            title = "Connection Failed",
                                            messageBn = "YouTube এম্বেড লোড করা যায়নি ($desc)। ইন্টারনেট চেক করে 'Retry' চাপুন।",
                                            isRetryable = true,
                                            userTitleBn = "সংযোগ স্থাপন করা যায়নি",
                                            userMessageBn = "ভিডিও প্লেয়ার লোড করা যায়নি। ইন্টারনেট সংযোগ যাচাই করে পুনরায় চেষ্টা করুন।"
                                        )
                                        isLoading = false
                                        isPlayingState = false
                                        activeError = errInfo
                                        playbackMode = YouTubePlaybackMode.ERROR_RETRYABLE
                                        onTelemetryEvent(
                                            YouTubeTelemetryEvent(
                                                errorCode = errInfo.code,
                                                errorMessage = errInfo.messageBn
                                            )
                                        )
                                        onPlaybackError(errInfo.userMessageBn)
                                    }
                                }

                                override fun onReceivedHttpError(
                                    view: WebView?,
                                    request: WebResourceRequest?,
                                    errorResponse: WebResourceResponse?
                                ) {
                                    val status = errorResponse?.statusCode ?: 0
                                    if (request?.isForMainFrame == true && status >= 400) {
                                        Log.w(
                                            "YouTubeLivePlayer",
                                            "WebView HTTP $status for ${channel.name} (${channel.id}) url=${request.url}"
                                        )
                                        val errInfo = YouTubeErrorInfo(
                                            code = status,
                                            title = "HTTP Error $status",
                                            messageBn = "YouTube এম্বেড সার্ভার HTTP $status ত্রুটি দিয়েছে। 'Retry' চেষ্টা করুন অথবা YouTube-এ দেখুন।",
                                            isRetryable = status in 500..599,
                                            externalOnly = status in listOf(401, 403, 404, 410),
                                            userTitleBn = "স্ট্রিমে সমস্যা হয়েছে",
                                            userMessageBn = "YouTube সার্ভার থেকে এই মুহূর্তে সাড়া পাওয়া যাচ্ছে না। অফিসিয়াল YouTube-এ দেখতে পারেন।"
                                        )
                                        isLoading = false
                                        isPlayingState = false
                                        activeError = errInfo
                                        playbackMode = if (errInfo.externalOnly) {
                                            YouTubePlaybackMode.EXTERNAL_YOUTUBE_ONLY
                                        } else {
                                            YouTubePlaybackMode.ERROR_RETRYABLE
                                        }
                                        onTelemetryEvent(
                                            YouTubeTelemetryEvent(
                                                errorCode = errInfo.code,
                                                errorMessage = errInfo.messageBn
                                            )
                                        )
                                        onPlaybackError(errInfo.userMessageBn)
                                    }
                                }

                                override fun onReceivedSslError(
                                    view: WebView?,
                                    handler: SslErrorHandler?,
                                    error: SslError?
                                ) {
                                    handler?.cancel()
                                    Log.w(
                                        "YouTubeLivePlayer",
                                        "SSL error for ${channel.name} (${channel.id}): primary=${error?.primaryError}"
                                    )
                                    val errInfo = YouTubeErrorInfo(
                                        code = -4,
                                        title = "SSL Security Error",
                                        messageBn = "নিরাপদ HTTPS সংযোগ যাচাই করা যায়নি। আপনার নেটওয়ার্ক বা ফোনের তারিখ/সময় পরীক্ষা করুন।",
                                        isRetryable = true,
                                        userTitleBn = "নিরাপদ সংযোগে সমস্যা",
                                        userMessageBn = "নিরাপদ সংযোগ যাচাই করা যায়নি। আপনার ইন্টারনেট বা ফোনের তারিখ ও সময় পরীক্ষা করুন।"
                                    )
                                    isLoading = false
                                    isPlayingState = false
                                    activeError = errInfo
                                    playbackMode = YouTubePlaybackMode.ERROR_RETRYABLE
                                    onTelemetryEvent(
                                        YouTubeTelemetryEvent(
                                            errorCode = errInfo.code,
                                            errorMessage = errInfo.messageBn
                                        )
                                    )
                                    onPlaybackError(errInfo.userMessageBn)
                                }
                            }
                            addJavascriptInterface(
                                YouTubeBridgeCallbacks(
                                    onReady = {
                                        post {
                                            playerReadyFired = true
                                            onTelemetryEvent(YouTubeTelemetryEvent(onReadyFired = true))
                                            if (activeError == null) {
                                                isLoading = false
                                                if (!isPlayingState) {
                                                    playbackMode = YouTubePlaybackMode.BUFFERING
                                                }
                                            }
                                        }
                                    },
                                    onState = { state ->
                                        post {
                                            when (state) {
                                                -1 -> { // unstarted
                                                    onTelemetryEvent(YouTubeTelemetryEvent(stateCode = -1))
                                                }
                                                0 -> { // ended
                                                    isPlayingState = false
                                                    isLoading = false
                                                    playbackMode = YouTubePlaybackMode.LIVE_ENDED
                                                    activeError = YouTubeErrorInfo(
                                                        code = 100,
                                                        title = "Live Broadcast Ended",
                                                        messageBn = "এই লাইভ সম্প্রচারটি শেষ হয়ে গেছে। অফিসিয়াল YouTube-এ দেখতে পারেন।",
                                                        isRetryable = true,
                                                        externalOnly = true,
                                                        userTitleBn = "লাইভ সম্প্রচার সমাপ্ত",
                                                        userMessageBn = "এই লাইভ ভিডিওটির সম্প্রচার শেষ হয়েছে। অফিসিয়াল YouTube-এ নতুন লাইভ দেখতে পারেন।"
                                                    )
                                                    onTelemetryEvent(YouTubeTelemetryEvent(stateCode = 0))
                                                }
                                                1 -> { // playing (real playback start evidence)
                                                    isLoading = false
                                                    isPlayingState = true
                                                    activeError = null
                                                    playbackMode = YouTubePlaybackMode.LIVE_NOW
                                                    onTelemetryEvent(
                                                        YouTubeTelemetryEvent(
                                                            stateCode = 1,
                                                            firstFrameConfirmed = true
                                                        )
                                                    )
                                                    onFirstFramePlaying()
                                                }
                                                2 -> { // paused
                                                    isLoading = false
                                                    isPlayingState = false
                                                    playbackMode = YouTubePlaybackMode.PAUSED
                                                    onTelemetryEvent(YouTubeTelemetryEvent(stateCode = 2))
                                                }
                                                3 -> { // buffering
                                                    playbackMode = YouTubePlaybackMode.BUFFERING
                                                    onTelemetryEvent(
                                                        YouTubeTelemetryEvent(
                                                            stateCode = 3,
                                                            isBufferingEvent = true
                                                        )
                                                    )
                                                    onBufferingEvent()
                                                }
                                                5 -> { // video cued
                                                    isLoading = false
                                                    onTelemetryEvent(YouTubeTelemetryEvent(stateCode = 5))
                                                }
                                                else -> {
                                                    onTelemetryEvent(YouTubeTelemetryEvent(stateCode = state))
                                                }
                                            }
                                        }
                                    },
                                    onError = { code ->
                                        post {
                                            val rawErrInfo = classifyYouTubeErrorInfo(code)
                                            Log.w(
                                                "YouTubeLivePlayer",
                                                "YT onError code=$code for ${channel.name} (${channel.id}), vid=$videoId, cid=$ytChannelId, channelFallback=$useChannelLiveFallback"
                                            )
                                            onTelemetryEvent(
                                                YouTubeTelemetryEvent(
                                                    errorCode = code,
                                                    errorMessage = rawErrInfo.messageBn
                                                )
                                            )
                                            if (code == 101 || code == 150) {
                                                isLoading = false
                                                isPlayingState = false
                                                playbackMode = YouTubePlaybackMode.EMBED_NOT_ALLOWED
                                                activeError = rawErrInfo
                                                onPlaybackError(rawErrInfo.userMessageBn)
                                                return@post
                                            }
                                            // If a specific live videoId rotated/ended (Error 100 or 2) or hit 152/153,
                                            // try the channel's official live_stream embed ONCE.
                                            if ((rawErrInfo.canFallbackToChannelLive || code == 152 || code == 153) &&
                                                !useChannelLiveFallback &&
                                                hasValidChannelId
                                            ) {
                                                useChannelLiveFallback = true
                                                isLoading = true
                                                activeError = null
                                                playbackMode = YouTubePlaybackMode.LOADING
                                                return@post
                                            }
                                            // Prevent Error 152/153 repeat loop after one manual retry
                                            val effectiveErr = if (rawErrInfo.isEmbedRestricted &&
                                                (code == 152 || code == 153) &&
                                                embedRestrictionRetryUsed
                                            ) {
                                                rawErrInfo.copy(isRetryable = false)
                                            } else {
                                                rawErrInfo
                                            }
                                            isLoading = false
                                            isPlayingState = false
                                            activeError = effectiveErr
                                            playbackMode = when {
                                                effectiveErr.isEmbedRestricted -> YouTubePlaybackMode.EMBED_NOT_ALLOWED
                                                code == 100 -> YouTubePlaybackMode.LIVE_ENDED
                                                else -> YouTubePlaybackMode.ERROR_RETRYABLE
                                            }
                                            onPlaybackError(effectiveErr.userMessageBn)
                                        }
                                    },
                                    onApiFailed = {
                                        post {
                                            if (!useChannelLiveFallback && hasValidChannelId) {
                                                Log.w(
                                                    "YouTubeLivePlayer",
                                                    "YouTube IFrame API failed for ${channel.name} (${channel.id}); falling back to channel live_stream iframe $ytChannelId"
                                                )
                                                useChannelLiveFallback = true
                                                activeVideoId = ""
                                                activeError = null
                                                isLoading = true
                                                playbackMode = YouTubePlaybackMode.LOADING
                                                return@post
                                            }
                                            Log.w(
                                                "YouTubeLivePlayer",
                                                "YouTube IFrame API script failed to load for ${channel.name} (${channel.id})"
                                            )
                                            val errInfo = YouTubeErrorInfo(
                                                code = -5,
                                                title = "YouTube API Unavailable",
                                                messageBn = "YouTube IFrame API লোড করা যায়নি। ইন্টারনেট সংযোগ চেক করে 'Retry' চাপুন।",
                                                isRetryable = true,
                                                userTitleBn = "প্লেয়ার লোড হয়নি",
                                                userMessageBn = "ভিডিও প্লেয়ার লোড করা যায়নি। ইন্টারনেট সংযোগ যাচাই করে পুনরায় চেষ্টা করুন অথবা YouTube-এ দেখুন।"
                                            )
                                            isLoading = false
                                            isPlayingState = false
                                            activeError = errInfo
                                            playbackMode = YouTubePlaybackMode.ERROR_RETRYABLE
                                            onTelemetryEvent(
                                                YouTubeTelemetryEvent(
                                                    errorCode = errInfo.code,
                                                    errorMessage = errInfo.messageBn
                                                )
                                            )
                                            onPlaybackError(errInfo.userMessageBn)
                                        }
                                    }
                                ),
                                "AndroidYt"
                            )
                            loadDataWithBaseURL(
                                appOrigin,
                                embedHtml,
                                "text/html",
                                "utf-8",
                                null
                            )
                            instanceWebView = this
                            webViewRef = this
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }
        } else {
            val resolvedError = activeError ?: YouTubeErrorInfo(
                code = 0,
                title = "No Active Live Embed Source",
                messageBn = "এই চ্যানেলের জন্য কোনো সক্রিয় অফিসিয়াল YouTube Video ID বা Channel ID পাওয়া যায়নি (VOD / Offline হতে পারে)।",
                isRetryable = false,
                externalOnly = watchUrl.isNotBlank(),
                userTitleBn = "লাইভ সম্প্রচার উপলব্ধ নয়",
                userMessageBn = "এই মুহূর্তে সক্রিয় লাইভ ভিডিও পাওয়া যায়নি। অফিসিয়াল YouTube বা পোর্টাল থেকে দেখতে পারেন।"
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(ObsidianBlack.copy(alpha = 0.96f), DeepNavy.copy(alpha = 0.88f))
                        )
                    )
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = when {
                            isNetworkOffline -> Icons.Filled.WifiOff
                            resolvedError.isEmbedRestricted -> Icons.AutoMirrored.Filled.OpenInNew
                            else -> Icons.Filled.Warning
                        },
                        contentDescription = resolvedError.userTitleBn,
                        tint = if (resolvedError.isEmbedRestricted) AmberWarning else LivePulseRed,
                        modifier = Modifier.size(32.dp)
                    )
                    Text(
                        text = resolvedError.userTitleBn,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = CrispWhite,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.testTag("youtube_error_title")
                    )
                    Text(
                        text = resolvedError.userMessageBn,
                        style = MaterialTheme.typography.bodySmall,
                        color = CrispWhite.copy(alpha = 0.88f),
                        textAlign = TextAlign.Center,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("youtube_error_message")
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (resolvedError.isRetryable && embedHtml != null) {
                            Button(
                                onClick = {
                                    if (resolvedError.isEmbedRestricted) {
                                        embedRestrictionRetryUsed = true
                                    }
                                    triggerManualRetry()
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue),
                                modifier = Modifier.testTag("youtube_retry_button")
                            ) {
                                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("পুনরায় চেষ্টা", color = CrispWhite)
                            }
                        }
                        if (watchUrl.isNotBlank()) {
                            OutlinedButton(
                                onClick = { openExternalYouTubeUrl(context, uriHandler, watchUrl) },
                                border = BorderStroke(1.dp, LivePulseRed.copy(alpha = 0.85f)),
                                modifier = Modifier.testTag("youtube_watch_official_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                    contentDescription = "Watch on Official YouTube",
                                    tint = LivePulseRed,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Watch on YouTube", color = CrispWhite)
                            }
                        }
                        if (cleanPortalUrl.isNotBlank()) {
                            OutlinedButton(
                                onClick = { openExternalYouTubeUrl(context, uriHandler, cleanPortalUrl) },
                                border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.8f)),
                                modifier = Modifier.testTag("youtube_official_portal_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                    contentDescription = "Open Official Portal",
                                    tint = AmberWarning,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("অফিসিয়াল পোর্টাল", color = CrispWhite)
                            }
                        }
                        if (hasNextChannel) {
                            OutlinedButton(
                                onClick = onNextChannel,
                                border = BorderStroke(1.dp, ElectricBlueBright.copy(alpha = 0.5f)),
                                modifier = Modifier.testTag("youtube_next_channel_button")
                            ) {
                                Icon(Icons.Filled.SkipNext, contentDescription = null, tint = CrispWhite, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Next", color = CrispWhite)
                            }
                        }
                    }
                }
            }
        }

        if ((isLoading || isResolvingChannelLive) && activeError == null && !isNetworkOffline) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(ObsidianBlack.copy(alpha = 0.78f))
                    .testTag("youtube_loading_overlay"),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(horizontal = 24.dp)
                ) {
                    CircularProgressIndicator(
                        color = LivePulseRed,
                        trackColor = ElectricBlue.copy(alpha = 0.25f),
                        strokeWidth = 3.dp,
                        modifier = Modifier.size(38.dp)
                    )
                    Text(
                        text = if (isResolvingChannelLive || useChannelLiveFallback) {
                            "${channel.name} লাইভ স্ট্রিম যাচাই হচ্ছে..."
                        } else {
                            "${channel.name} (Official YouTube Live) লোড হচ্ছে..."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        color = CrispWhite,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // Side-edge vertical drag strips for Left Brightness & Right Volume without blocking YouTube center/bottom controls
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(top = 50.dp, bottom = 38.dp)
                .width(40.dp)
                .fillMaxHeight()
                .pointerInput(containerSize) {
                    detectVerticalDragGestures { change, dragAmount ->
                        change.consume()
                        val h = containerSize.height.coerceAtLeast(180).toFloat()
                        onBrightnessDelta(-dragAmount / (h * 0.72f))
                    }
                }
        )
        Box(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(top = 50.dp, bottom = 38.dp)
                .width(40.dp)
                .fillMaxHeight()
                .pointerInput(containerSize) {
                    detectVerticalDragGestures { change, dragAmount ->
                        change.consume()
                        val h = containerSize.height.coerceAtLeast(180).toFloat()
                        onVolumeDelta(-dragAmount / (h * 0.72f))
                    }
                }
        )

        // Compact top bar (leaves center & YouTube bottom controls unobstructed)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .background(
                    Brush.verticalGradient(
                        listOf(
                            ObsidianBlack.copy(alpha = 0.72f),
                            androidx.compose.ui.graphics.Color.Transparent
                        )
                    )
                )
                .padding(horizontal = 4.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("youtube_player_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.cd_back),
                        tint = CrispWhite
                    )
                }
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = badgeColor.copy(alpha = 0.9f),
                    border = BorderStroke(1.dp, CrispWhite.copy(alpha = 0.28f))
                ) {
                    Text(
                        text = playbackMode.badgeLabel,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (badgeColor == AmberWarning) ObsidianBlack else CrispWhite,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = channel.name,
                    style = MaterialTheme.typography.labelLarge,
                    color = CrispWhite,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (watchUrl.isNotBlank()) {
                    IconButton(
                        onClick = { openExternalYouTubeUrl(context, uriHandler, watchUrl) },
                        modifier = Modifier.testTag("youtube_topbar_open_official_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                            contentDescription = "Open in YouTube",
                            tint = CrispWhite
                        )
                    }
                }
                if (activeError == null && embedHtml != null && !isNetworkOffline) {
                    IconButton(
                        onClick = { triggerManualRetry() },
                        modifier = Modifier.testTag("youtube_topbar_reload_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = "Reload YouTube player",
                            tint = CrispWhite
                        )
                    }
                }
                IconButton(
                    onClick = onToggleFullscreen,
                    modifier = Modifier.testTag("youtube_fullscreen_button")
                ) {
                    Icon(
                        imageVector = if (isFullscreen) Icons.Filled.FullscreenExit else Icons.Filled.Fullscreen,
                        contentDescription = stringResource(R.string.cd_fullscreen),
                        tint = CrispWhite
                    )
                }
            }
        }
    }
}
