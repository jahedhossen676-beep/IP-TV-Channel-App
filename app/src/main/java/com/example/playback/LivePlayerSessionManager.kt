package com.example.playback

import android.content.ComponentName
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.example.data.model.Channel
import com.example.data.network.IptvOrgLiveApi
import com.google.common.util.concurrent.ListenableFuture
import java.util.concurrent.ConcurrentHashMap

enum class NetworkSpeedTier {
    SLOW_CELLULAR,
    MODERATE,
    FAST
}

data class PrecomputedChannelPlaybackMeta(
    val channelId: String,
    val mediaItem: MediaItem,
    val sourceChain: List<PlaybackCandidate>,
    val mirrorCount: Int,
    val cachedAtMs: Long = System.currentTimeMillis()
)

/**
 * Keeps a single warm MediaController connected to LivePlaybackService across channel opens
 * and stores lightweight bounded metadata (max 6 entries) for fast previous/next channel switching.
 * Never opens extra video streams or preloads the 10,402-channel catalog.
 */
object LivePlayerSessionManager {

    private const val TAG = "LivePlayerSessionMgr"
    private const val MAX_ADJACENT_METADATA_CACHE = 6

    private val mainHandler = Handler(Looper.getMainLooper())

    @Volatile
    private var controllerFuture: ListenableFuture<MediaController>? = null

    @Volatile
    private var cachedController: MediaController? = null

    private val pendingCallbacks = mutableListOf<Pair<(MediaController) -> Unit, (Throwable) -> Unit>>()

    private val adjacentMetadataLock = Any()
    private val adjacentMetadataCache = object : LinkedHashMap<String, PrecomputedChannelPlaybackMeta>(8, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, PrecomputedChannelPlaybackMeta>?): Boolean =
            size > MAX_ADJACENT_METADATA_CACHE
    }

    private val channelStartupTimestamps = ConcurrentHashMap<String, Long>()

    @Volatile
    var lastObservedStartupMs: Long = 0L
        private set

    @Volatile
    var lastObservedSwitchMs: Long = 0L
        private set

    fun getWarmController(): MediaController? =
        cachedController?.takeIf { it.isConnected }

    fun markPlaybackLoadStarted(channelId: String) {
        if (channelId.isNotBlank()) {
            channelStartupTimestamps[channelId] = System.currentTimeMillis()
        }
    }

    fun markFirstFrameRendered(channelId: String, isChannelSwitch: Boolean): Long {
        val startedAt = channelStartupTimestamps.remove(channelId) ?: return 0L
        val elapsed = (System.currentTimeMillis() - startedAt).coerceAtLeast(1L)
        if (isChannelSwitch) {
            lastObservedSwitchMs = elapsed
        } else {
            lastObservedStartupMs = elapsed
        }
        return elapsed
    }

    /**
     * Pre-warms LivePlaybackService & MediaController asynchronously on the main thread
     * before a user taps a channel. Opens zero video streams and allocates no stream buffers.
     */
    fun warmUp(context: Context) {
        if (android.os.Build.FINGERPRINT.equals("robolectric", ignoreCase = true)) return
        val appCtx = context.applicationContext
        mainHandler.post {
            if (getWarmController() != null || controllerFuture != null) return@post
            startConnectInternal(appCtx)
        }
    }

    fun acquireController(
        context: Context,
        onReady: (MediaController) -> Unit,
        onError: (Throwable) -> Unit
    ) {
        val existing = getWarmController()
        if (existing != null) {
            onReady(existing)
            return
        }
        val appCtx = context.applicationContext
        synchronized(pendingCallbacks) {
            pendingCallbacks.add(onReady to onError)
        }
        mainHandler.post {
            val recheck = getWarmController()
            if (recheck != null) {
                dispatchReady(recheck)
                return@post
            }
            if (controllerFuture == null) {
                startConnectInternal(appCtx)
            }
        }
    }

    private fun startConnectInternal(appCtx: Context) {
        runCatching {
            val token = SessionToken(appCtx, ComponentName(appCtx, LivePlaybackService::class.java))
            val future = MediaController.Builder(appCtx, token).buildAsync()
            controllerFuture = future
            future.addListener(
                {
                    runCatching { future.get() }
                        .onSuccess { controller ->
                            cachedController = controller
                            dispatchReady(controller)
                        }
                        .onFailure { err ->
                            Log.w(TAG, "Warm MediaController connect failed", err)
                            controllerFuture = null
                            cachedController = null
                            dispatchError(err)
                        }
                },
                ContextCompat.getMainExecutor(appCtx)
            )
        }.onFailure { err ->
            controllerFuture = null
            cachedController = null
            dispatchError(err)
        }
    }

    private fun dispatchReady(controller: MediaController) {
        val copy: List<Pair<(MediaController) -> Unit, (Throwable) -> Unit>>
        synchronized(pendingCallbacks) {
            copy = pendingCallbacks.toList()
            pendingCallbacks.clear()
        }
        copy.forEach { (onReady, _) -> onReady(controller) }
    }

    private fun dispatchError(err: Throwable) {
        val copy: List<Pair<(MediaController) -> Unit, (Throwable) -> Unit>>
        synchronized(pendingCallbacks) {
            copy = pendingCallbacks.toList()
            pendingCallbacks.clear()
        }
        copy.forEach { (_, onError) -> onError(err) }
    }

    fun buildChannelMediaItem(
        channel: Channel,
        forceAutoSniffMime: Boolean = false
    ): MediaItem {
        if (!forceAutoSniffMime) {
            synchronized(adjacentMetadataLock) {
                val cached = adjacentMetadataCache[channel.id]
                if (cached != null && cached.mediaItem.localConfiguration?.uri?.toString() == channel.streamUrl) {
                    return cached.mediaItem
                }
            }
        }
        val metadataBuilder = MediaMetadata.Builder()
            .setTitle(channel.name)
            .setSubtitle("${channel.countryName} • ${channel.category}")
            .setArtist(channel.countryName)
        val logo = channel.logoUrl.trim()
        if (logo.startsWith("https://") || logo.startsWith("http://")) {
            metadataBuilder.setArtworkUri(logo.toUri())
        }

        val builder = MediaItem.Builder()
            .setMediaId(channel.id)
            .setUri(channel.streamUrl)
            .setMediaMetadata(metadataBuilder.build())

        if (!forceAutoSniffMime) {
            PlaybackQuality.resolvePlaybackMimeType(channel.streamUrl, channel.streamFormat)?.let { mime ->
                builder.setMimeType(mime)
            }
        }
        return builder.build()
    }

    /**
     * Prepares only in-memory MediaItem, source chain, and YouTube live ID lookup
     * for the immediate previous & next channels. Zero sockets opened!
     */
    fun prepareAdjacentMetadata(channels: List<Channel?>) {
        for (ch in channels) {
            if (ch == null || ch.id.isBlank()) continue
            if (!ch.isLivePlayable || ch.isYouTubeEmbed) continue
            synchronized(adjacentMetadataLock) {
                val existing = adjacentMetadataCache[ch.id]
                if (existing != null && existing.mediaItem.localConfiguration?.uri?.toString() == ch.streamUrl) {
                    return@synchronized
                }
            }
            val item = buildChannelMediaItem(ch, forceAutoSniffMime = false)
            val chain = MultiSourcePlaybackManager.buildSourceChain(
                channel = ch,
                overrideConfig = null,
                officialSpec = OfficialBroadcasterIntegration.findSpec(ch)
            )
            val mirrorCount = if (IptvOrgLiveApi.isLoaded) {
                IptvOrgLiveApi.resolveMirrorsForChannel(ch).size
            } else {
                0
            }
            synchronized(adjacentMetadataLock) {
                adjacentMetadataCache[ch.id] = PrecomputedChannelPlaybackMeta(
                    channelId = ch.id,
                    mediaItem = item,
                    sourceChain = chain,
                    mirrorCount = mirrorCount
                )
            }
        }
    }

    fun getAdjacentMetadataCount(): Int = synchronized(adjacentMetadataLock) { adjacentMetadataCache.size }

    fun classifyNetworkSpeedTier(caps: NetworkCapabilities?): NetworkSpeedTier {
        if (caps == null) return NetworkSpeedTier.MODERATE
        val isUnmetered = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
        val hasWifiOrEthernet = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
        val downKbps = caps.linkDownstreamBandwidthKbps

        return when {
            downKbps in 1..2_400 -> NetworkSpeedTier.SLOW_CELLULAR
            !hasWifiOrEthernet && !isUnmetered && downKbps in 1..5_000 -> NetworkSpeedTier.SLOW_CELLULAR
            hasWifiOrEthernet || isUnmetered || downKbps >= 10_000 -> NetworkSpeedTier.FAST
            else -> NetworkSpeedTier.MODERATE
        }
    }

    fun currentNetworkSpeedTier(context: Context): NetworkSpeedTier {
        return runCatching {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return@runCatching NetworkSpeedTier.MODERATE
            val network = cm.activeNetwork ?: return@runCatching NetworkSpeedTier.SLOW_CELLULAR
            classifyNetworkSpeedTier(cm.getNetworkCapabilities(network))
        }.getOrDefault(NetworkSpeedTier.MODERATE)
    }
}
