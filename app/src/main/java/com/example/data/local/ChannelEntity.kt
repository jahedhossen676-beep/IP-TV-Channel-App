package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.data.model.Channel
import com.example.data.repository.CountryChannelStats
import com.example.data.seed.CatalogSeeder
import com.google.firebase.Timestamp

@Entity(
    tableName = "channels",
    indices = [
        Index(value = ["countryCode"]),
        Index(value = ["category"]),
        Index(value = ["status"]),
        Index(value = ["healthStatus"]),
        Index(value = ["nameLower"]),
        Index(value = ["duplicateKey"]),
        Index(value = ["streamVerified"]),
        Index(value = ["isLivePlayableCol"]),
        Index(value = ["advancedStatusLabel"]),
        Index(value = ["streamUrlLower"]),
        Index(value = ["normIdentityKey"]),
        Index(value = ["countryCode", "status", "nameLower"]),
        Index(value = ["category", "status", "nameLower"])
    ]
)
data class ChannelEntity(
    @PrimaryKey val id: String,
    val name: String,
    val logoUrl: String,
    val countryCode: String,
    val countryName: String,
    val countryFlag: String,
    val category: String,
    val language: String,
    val networkType: String,
    val description: String,
    val officialWebsite: String,
    val streamUrl: String,
    val streamUrlLower: String,
    val streamFormat: String,
    val playbackMethod: String,
    val youtubeChannelId: String,
    val youtubeVideoId: String,
    val status: String,
    val healthStatus: String,
    val healthError: String,
    val isPermanentError: Boolean,
    val lastCheckedMs: Long,
    val lastSuccessfulPlaybackMs: Long?,
    val source: String,
    val nameLower: String,
    val duplicateKey: String,
    val normIdentityKey: String,
    val streamVerified: Boolean,
    val featured: Boolean,
    val popular: Boolean,
    val trending: Boolean,
    val viewCount: Long,
    val accessType: String,
    val playbackType: String,
    val createdAtMs: Long,
    val updatedAtMs: Long,
    val isLivePlayableCol: Boolean,
    val advancedStatusLabel: String
) {
    fun toDomain(): Channel = Channel(
        id = id,
        name = name,
        logoUrl = logoUrl,
        countryCode = countryCode,
        countryName = countryName,
        countryFlag = countryFlag,
        category = category,
        language = language,
        networkType = networkType,
        description = description,
        officialWebsite = officialWebsite,
        streamUrl = streamUrl,
        streamFormat = streamFormat,
        playbackMethod = playbackMethod,
        youtubeChannelId = youtubeChannelId,
        youtubeVideoId = youtubeVideoId,
        status = status,
        healthStatus = healthStatus,
        healthError = healthError,
        isPermanentError = isPermanentError,
        lastCheckedAt = if (lastCheckedMs > 0L) Timestamp(lastCheckedMs / 1000L, 0) else null,
        lastCheckedMs = lastCheckedMs,
        lastSuccessfulPlaybackMs = lastSuccessfulPlaybackMs,
        source = source,
        nameLower = nameLower,
        duplicateKey = duplicateKey,
        streamVerified = streamVerified,
        featured = featured,
        popular = popular,
        trending = trending,
        viewCount = viewCount,
        accessType = accessType,
        playbackType = playbackType,
        createdAt = if (createdAtMs > 0L) Timestamp(createdAtMs / 1000L, 0) else null,
        updatedAt = if (updatedAtMs > 0L) Timestamp(updatedAtMs / 1000L, 0) else null
    )

    companion object {
        fun fromDomain(channel: Channel): ChannelEntity {
            val cleanCode = channel.countryCode.trim().uppercase().let { if (it == "UK") "GB" else it }
            val normName = channel.nameLower.ifBlank { channel.name.trim().lowercase() }.take(120)
            val normUrl = channel.streamUrl.trim().lowercase().take(1000)
            val normKey = CatalogSeeder.normalizedIdentityKey(channel.copy(countryCode = cleanCode))
            val createdMs = channel.createdAt?.let { it.seconds * 1000L + it.nanoseconds / 1_000_000L } ?: 0L
            val updatedMs = channel.updatedAt?.let { it.seconds * 1000L + it.nanoseconds / 1_000_000L } ?: 0L
            return ChannelEntity(
                id = channel.id,
                name = channel.name,
                logoUrl = channel.logoUrl,
                countryCode = cleanCode,
                countryName = channel.countryName,
                countryFlag = channel.countryFlag,
                category = channel.category,
                language = channel.language,
                networkType = channel.networkType,
                description = channel.description,
                officialWebsite = channel.officialWebsite,
                streamUrl = channel.streamUrl,
                streamUrlLower = normUrl,
                streamFormat = channel.streamFormat,
                playbackMethod = channel.playbackMethod,
                youtubeChannelId = channel.youtubeChannelId,
                youtubeVideoId = channel.youtubeVideoId,
                status = channel.status,
                healthStatus = channel.healthStatus,
                healthError = channel.healthError,
                isPermanentError = channel.isPermanentError,
                lastCheckedMs = channel.lastCheckedMs,
                lastSuccessfulPlaybackMs = channel.lastSuccessfulPlaybackMs,
                source = channel.source,
                nameLower = normName,
                duplicateKey = channel.duplicateKey,
                normIdentityKey = normKey,
                streamVerified = channel.streamVerified,
                featured = channel.featured,
                popular = channel.popular,
                trending = channel.trending,
                viewCount = channel.viewCount,
                accessType = channel.accessType,
                playbackType = channel.playbackType,
                createdAtMs = createdMs,
                updatedAtMs = updatedMs,
                isLivePlayableCol = channel.isLivePlayable,
                advancedStatusLabel = channel.advancedStatusLabel()
            )
        }
    }
}

data class GlobalStatsRow(
    val totalCount: Long = 0L,
    val livePlayableCount: Long = 0L,
    val verifiedWorkingCount: Long = 0L,
    val youtubeLiveCount: Long = 0L,
    val pendingVerificationCount: Long = 0L,
    val metadataOnlyCount: Long = 0L,
    val brokenUnavailableCount: Long = 0L,
    val authRequiredCount: Long = 0L,
    val geoRestrictedCount: Long = 0L,
    val vodOfflineCount: Long = 0L,
    val disabledCount: Long = 0L,
    val invalidUrlCount: Long = 0L,
    val expiredOr404Count: Long = 0L,
    val temporarilyUnavailableCount: Long = 0L,
    val missingLogoCount: Long = 0L,
    val httpsLogoCount: Long = 0L,
    val httpLogoCount: Long = 0L,
    val countriesActiveCount: Long = 0L,
    val categoriesActiveCount: Long = 0L,
    val bdTotalCount: Long = 0L,
    val bdLiveCount: Long = 0L,
    val inTotalCount: Long = 0L,
    val inLiveCount: Long = 0L
)

data class CountryAggregateRow(
    val countryCode: String,
    val totalCount: Long,
    val livePlayableCount: Long,
    val verifiedWorkingCount: Long,
    val pendingVerificationCount: Long,
    val metadataOnlyCount: Long
) {
    fun toCountryChannelStats(): CountryChannelStats = CountryChannelStats(
        countryCode = countryCode,
        totalCount = totalCount,
        verifiedWorkingCount = verifiedWorkingCount,
        pendingVerificationCount = pendingVerificationCount,
        metadataOnlyCount = metadataOnlyCount,
        fromServerAggregation = false
    )
}

data class CategoryAggregateRow(
    val category: String,
    val totalCount: Long,
    val livePlayableCount: Long
)

data class ExistingKeyProjection(
    val id: String,
    val streamUrlLower: String,
    val normIdentityKey: String,
    val source: String,
    val streamVerified: Boolean,
    val isLivePlayableCol: Boolean
)

data class DuplicateKeyCountRow(
    val normIdentityKey: String,
    val cnt: Int
)

data class DatabaseIntegrityAudit(
    val totalUniqueChannels: Long = 0L,
    val verifiedWorkingStreams: Long = 0L,
    val youtubeLiveStreams: Long = 0L,
    val pendingVerificationStreams: Long = 0L,
    val temporarilyUnavailableStreams: Long = 0L,
    val expiredOr404Streams: Long = 0L,
    val invalidUrlStreams: Long = 0L,
    val authRequiredStreams: Long = 0L,
    val metadataOnlyChannels: Long = 0L,
    val duplicateIdentityGroups: Long = 0L,
    val duplicateStreamUrls: Long = 0L,
    val totalCountries: Int = 0,
    val totalCategories: Int = 0,
    val httpsLogosCount: Long = 0L,
    val httpLogosCount: Long = 0L,
    val missingLogosCount: Long = 0L,
    val databaseSizeBytes: Long = 0L,
    val auditedAtMs: Long = 0L,
    val roomStatusLabel: String = "Not Audited"
)

data class LocalCatalogStats(
    val totalChannels: Long = 0L,
    val availablePlayableChannels: Long = 0L,
    val verifiedWorkingChannels: Long = 0L,
    val youtubeLiveChannels: Long = 0L,
    val pendingVerificationChannels: Long = 0L,
    val metadataOnlyChannels: Long = 0L,
    val brokenUnavailableChannels: Long = 0L,
    val authRequiredChannels: Long = 0L,
    val geoRestrictedChannels: Long = 0L,
    val vodOfflineChannels: Long = 0L,
    val disabledChannels: Long = 0L,
    val invalidUrlChannels: Long = 0L,
    val expiredOr404Channels: Long = 0L,
    val temporarilyUnavailableChannels: Long = 0L,
    val missingLogoChannels: Long = 0L,
    val httpsLogoChannels: Long = 0L,
    val httpLogoChannels: Long = 0L,
    val countriesWithChannelsCount: Int = 0,
    val categoriesWithChannelsCount: Int = 0,
    val bdTotalCount: Int = 0,
    val bdLiveCount: Int = 0,
    val inTotalCount: Int = 0,
    val inLiveCount: Int = 0,
    val countryStats: Map<String, CountryAggregateRow> = emptyMap(),
    val categoryCounts: Map<String, Int> = emptyMap(),
    val isSeeded: Boolean = false
) {
    val totalUnavailableAndOffline: Long
        get() = brokenUnavailableChannels + authRequiredChannels + geoRestrictedChannels + vodOfflineChannels + disabledChannels

    val totalPendingAndMetadata: Long
        get() = pendingVerificationChannels + metadataOnlyChannels

    val untestedPlayableCount: Long
        get() = (availablePlayableChannels - verifiedWorkingChannels - youtubeLiveChannels).coerceAtLeast(0L)
}
