package com.example.playback

import com.example.data.model.Channel
import com.example.data.model.ChannelStatus
import com.example.data.network.BulkCatalogParser
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap

data class AuthorizedStreamConfig(
    val channelId: String,
    val streamUrl: String,
    val bearerToken: String = "",
    val referer: String = "",
    val userAgent: String = "",
    val updatedAtMs: Long = System.currentTimeMillis()
) {
    fun buildRequestHeaders(): Map<String, String> {
        val headers = linkedMapOf<String, String>()
        val token = bearerToken.trim()
        if (token.isNotEmpty()) {
            headers["Authorization"] = if (token.startsWith("Bearer ", ignoreCase = true)) {
                token
            } else {
                "Bearer $token"
            }
        }
        val ref = referer.trim()
        if (ref.isNotEmpty() && BulkCatalogParser.isSafeHttpUrl(ref)) {
            headers["Referer"] = ref
        }
        val ua = userAgent.trim()
        if (ua.isNotEmpty()) {
            headers["User-Agent"] = ua
        }
        return headers
    }
}

data class OfficialBroadcasterSpec(
    val channelId: String,
    val channelName: String,
    val broadcasterName: String,
    val portalUrl: String,
    val integrationNoteBn: String
)

/**
 * Registry and integration helper for official authorized broadcaster portals
 * (BTV National, BTV News, BTV Chattogram, Sangsad TV, T Sports, etc.).
 * Never guesses or bypasses tokens — accepts only official portal viewing or
 * user/admin-supplied authorized session stream links and HTTP headers.
 */
object OfficialBroadcasterIntegration {

    val officialBroadcasters: Map<String, OfficialBroadcasterSpec> = listOf(
        OfficialBroadcasterSpec(
            channelId = "iptv_BTVNational_bd",
            channelName = "BTV National",
            broadcasterName = "Bangladesh Television (BTV)",
            portalUrl = "https://www.btvlive.gov.bd/channel/BTV",
            integrationNoteBn = "btvlive.gov.bd-এর প্লেলিস্ট (.m3u8) HTTP 200 দিলেও CloudFront প্রতিটি ভিডিও সেগমেন্ট (.ts) অফিসিয়াল ওয়েব প্লেয়ারের বাইরে HTTP 403 দিয়ে সুরক্ষিত রাখে। নিচের বাটন থেকে সরাসরি BTV National অফিসিয়াল চ্যানেল পেজে দেখুন অথবা অনুমোদিত সেশন লিংক যুক্ত করুন।"
        ),
        OfficialBroadcasterSpec(
            channelId = "iptv_BTVNews_bd",
            channelName = "BTV News",
            broadcasterName = "Bangladesh Television (BTV News)",
            portalUrl = "https://www.btvlive.gov.bd/channel/BTV-News",
            integrationNoteBn = "btvlive.gov.bd-এ BTV News-এর ভিডিও সেগমেন্ট (.ts) CloudFront HTTP 403 দিয়ে সুরক্ষিত। সরাসরি অফিসিয়াল BTV News পেজে দেখুন অথবা অনুমোদিত সেশন লিংক যুক্ত করুন।"
        ),
        OfficialBroadcasterSpec(
            channelId = "iptv_BTVChattogram_bd",
            channelName = "BTV Chattogram",
            broadcasterName = "BTV Chattogram Center",
            portalUrl = "https://www.btvlive.gov.bd/channel/BTV-Chattogram",
            integrationNoteBn = "btvlive.gov.bd-এ BTV Chattogram-এর ভিডিও সেগমেন্ট (.ts) CloudFront HTTP 403 দিয়ে সুরক্ষিত। সরাসরি অফিসিয়াল BTV Chattogram পেজে দেখুন অথবা অনুমোদিত সেশন লিংক যুক্ত করুন।"
        ),
        OfficialBroadcasterSpec(
            channelId = "iptv_BTVWorld_bd",
            channelName = "BTV World",
            broadcasterName = "Bangladesh Television (BTV World)",
            portalUrl = "https://www.btvlive.gov.bd/",
            integrationNoteBn = "বর্তমানে btvlive.gov.bd-এর ৪টি চ্যানেলের তালিকায় (BTV, BTV News, BTV Chattogram, Sangsad TV) BTV World অন্তর্ভুক্ত নেই। অফিসিয়াল পোর্টাল বা অনুমোদিত স্ট্রিম লিংক দিয়ে যাচাই করুন।"
        ),
        OfficialBroadcasterSpec(
            channelId = "iptv_SangsadTV_bd",
            channelName = "Sangsad TV",
            broadcasterName = "Sangsad Bangladesh Television",
            portalUrl = "https://www.btvlive.gov.bd/channel/Sangsad-Television",
            integrationNoteBn = "btvlive.gov.bd-এ Sangsad TV-এর ভিডিও সেগমেন্ট (.ts) CloudFront HTTP 403 দিয়ে সুরক্ষিত। সরাসরি অফিসিয়াল Sangsad TV পেজে দেখুন অথবা অনুমোদিত সেশন লিংক যুক্ত করুন।"
        ),
        OfficialBroadcasterSpec(
            channelId = "iptv_TSports_bd",
            channelName = "T Sports",
            broadcasterName = "Bashundhara Group (T Sports)",
            portalUrl = "https://www.tsports.com.bd/",
            integrationNoteBn = "T Sports-এর অফিসিয়াল পোর্টাল বা অনুমোদিত সাবস্ক্রিপশন/CDN টোকেন লিংক প্রয়োজন।"
        )
    ).associateBy { it.channelId }

    /**
     * Deep-segment verified authorized backup HLS streams used strictly as Tier 5 failover
     * when a channel's primary public stream returns an error or times out.
     */
    val verifiedBackupStreams: Map<String, String> = mapOf(
        "iptv_RajdhaniTV_bd" to "https://stream.shariarsuvo.com/hls6/rajdhanicable.m3u8"
    )

    fun backupStreamUrlFor(channelId: String): String? =
        verifiedBackupStreams[channelId]?.trim()?.takeIf { BulkCatalogParser.isSafeHttpUrl(it) }

    private val activeOverrides = ConcurrentHashMap<String, AuthorizedStreamConfig>()

    fun isDesignatedBroadcaster(channelId: String): Boolean =
        officialBroadcasters.containsKey(channelId)

    fun findSpec(channel: Channel): OfficialBroadcasterSpec? =
        officialBroadcasters[channel.id] ?: channel.officialWebsite
            .trim()
            .takeIf { BulkCatalogParser.isSafeHttpUrl(it) }
            ?.let { url ->
                OfficialBroadcasterSpec(
                    channelId = channel.id,
                    channelName = channel.name,
                    broadcasterName = channel.networkType.ifBlank { channel.name },
                    portalUrl = url,
                    integrationNoteBn = "এই ব্রডকাস্টারের অনুমোদিত অফিসিয়াল পোর্টাল বা বৈধ টোকেন স্ট্রিম ব্যবহার করুন।"
                )
            }

    fun applyOverrideToChannel(channel: Channel, overrideConfig: AuthorizedStreamConfig?): Channel {
        val cfg = overrideConfig ?: return channel
        val cleanUrl = cfg.streamUrl.trim()
        if (!BulkCatalogParser.isSafeHttpUrl(cleanUrl)) return channel
        return channel.copy(
            streamUrl = cleanUrl,
            streamFormat = PlaybackQuality.describeStreamFormatBadge(cleanUrl, channel.streamFormat),
            status = ChannelStatus.ACTIVE.value,
            healthStatus = "healthy",
            healthError = "",
            streamVerified = true
        )
    }

    fun registerRuntimeOverride(config: AuthorizedStreamConfig) {
        if (BulkCatalogParser.isSafeHttpUrl(config.streamUrl)) {
            activeOverrides[config.streamUrl.trim()] = config
        }
    }

    fun unregisterRuntimeOverride(streamUrl: String) {
        if (streamUrl.isNotBlank()) {
            activeOverrides.remove(streamUrl.trim())
        }
    }

    fun syncRuntimeRegistry(configs: Map<String, AuthorizedStreamConfig>) {
        activeOverrides.clear()
        configs.values.forEach { cfg ->
            if (BulkCatalogParser.isSafeHttpUrl(cfg.streamUrl)) {
                activeOverrides[cfg.streamUrl.trim()] = cfg
            }
        }
    }

    fun headersForStreamUri(uriString: String): Map<String, String> {
        val clean = uriString.trim()
        if (!BulkCatalogParser.isSafeHttpUrl(clean)) return emptyMap()

        val exact = activeOverrides[clean]?.buildRequestHeaders()
        val matched = when {
            !exact.isNullOrEmpty() -> exact
            else -> {
                // Match HLS child segment/variant requests under the same host + directory prefix
                val targetHost = runCatching { java.net.URI(clean).host?.lowercase().orEmpty() }.getOrDefault("")
                val matchingParent = activeOverrides.entries.firstOrNull { (registeredUrl, _) ->
                    val regHost = runCatching { java.net.URI(registeredUrl).host?.lowercase().orEmpty() }.getOrDefault("")
                    val basePrefix = registeredUrl.substringBeforeLast('/')
                    targetHost.isNotEmpty() &&
                        regHost == targetHost &&
                        basePrefix.length > 12 &&
                        clean.startsWith(basePrefix)
                }
                matchingParent?.value?.buildRequestHeaders().orEmpty()
                    .ifEmpty { com.example.data.network.IptvOrgLiveApi.headersForUri(clean) }
            }
        }

        if (matched.isEmpty()) return emptyMap()
        // Never transmit Bearer / Authorization credentials over unencrypted cleartext HTTP
        return if (clean.startsWith("https://", ignoreCase = true)) {
            matched
        } else {
            matched.filterKeys { !it.equals("Authorization", ignoreCase = true) }
        }
    }

    fun decodeOverrides(rawJson: String?): Map<String, AuthorizedStreamConfig> {
        if (rawJson.isNullOrBlank()) return emptyMap()
        return runCatching {
            val root = JSONObject(rawJson)
            val result = linkedMapOf<String, AuthorizedStreamConfig>()
            val keys = root.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val obj = root.optJSONObject(k) ?: continue
                val streamUrl = obj.optString("streamUrl", "").trim()
                if (BulkCatalogParser.isSafeHttpUrl(streamUrl)) {
                    result[k] = AuthorizedStreamConfig(
                        channelId = obj.optString("channelId", k),
                        streamUrl = streamUrl,
                        bearerToken = obj.optString("bearerToken", ""),
                        referer = obj.optString("referer", ""),
                        userAgent = obj.optString("userAgent", ""),
                        updatedAtMs = obj.optLong("updatedAtMs", System.currentTimeMillis())
                    )
                }
            }
            result.toMap()
        }.getOrDefault(emptyMap())
    }

    fun encodeOverrides(map: Map<String, AuthorizedStreamConfig>): String {
        val root = JSONObject()
        map.forEach { (k, cfg) ->
            val obj = JSONObject().apply {
                put("channelId", cfg.channelId)
                put("streamUrl", cfg.streamUrl)
                put("bearerToken", cfg.bearerToken)
                put("referer", cfg.referer)
                put("userAgent", cfg.userAgent)
                put("updatedAtMs", cfg.updatedAtMs)
            }
            root.put(k, obj)
        }
        return root.toString()
    }
}
