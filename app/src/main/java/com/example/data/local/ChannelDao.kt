package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.RawQuery
import androidx.room.Transaction
import androidx.sqlite.db.SupportSQLiteQuery
import kotlinx.coroutines.flow.Flow

@Dao
interface ChannelDao {

    @Query(
        """
        SELECT
            COUNT(*) AS totalCount,
            COALESCE(SUM(CASE WHEN isLivePlayableCol = 1 THEN 1 ELSE 0 END), 0) AS livePlayableCount,
            COALESCE(SUM(CASE WHEN advancedStatusLabel = 'VERIFIED WORKING' THEN 1 ELSE 0 END), 0) AS verifiedWorkingCount,
            COALESCE(SUM(CASE WHEN advancedStatusLabel = 'OFFICIAL YOUTUBE LIVE' THEN 1 ELSE 0 END), 0) AS youtubeLiveCount,
            COALESCE(SUM(CASE WHEN advancedStatusLabel = 'PENDING VERIFICATION' THEN 1 ELSE 0 END), 0) AS pendingVerificationCount,
            COALESCE(SUM(CASE WHEN advancedStatusLabel = 'METADATA ONLY' THEN 1 ELSE 0 END), 0) AS metadataOnlyCount,
            COALESCE(SUM(CASE WHEN advancedStatusLabel = 'BROKEN / UNAVAILABLE' THEN 1 ELSE 0 END), 0) AS brokenUnavailableCount,
            COALESCE(SUM(CASE WHEN advancedStatusLabel = 'AUTHORIZATION REQUIRED' THEN 1 ELSE 0 END), 0) AS authRequiredCount,
            COALESCE(SUM(CASE WHEN advancedStatusLabel = 'GEO RESTRICTED' THEN 1 ELSE 0 END), 0) AS geoRestrictedCount,
            COALESCE(SUM(CASE WHEN advancedStatusLabel = 'VOD / OFFLINE' THEN 1 ELSE 0 END), 0) AS vodOfflineCount,
            COALESCE(SUM(CASE WHEN advancedStatusLabel = 'DISABLED' THEN 1 ELSE 0 END), 0) AS disabledCount,
            COALESCE(SUM(CASE WHEN status = 'invalid_url' OR healthStatus = 'invalid_url' THEN 1 ELSE 0 END), 0) AS invalidUrlCount,
            COALESCE(SUM(CASE WHEN healthStatus IN ('http_404', 'http_410', 'expired') THEN 1 ELSE 0 END), 0) AS expiredOr404Count,
            COALESCE(SUM(CASE WHEN healthStatus IN ('temporarily_unavailable', 'timeout') THEN 1 ELSE 0 END), 0) AS temporarilyUnavailableCount,
            COALESCE(SUM(CASE WHEN logoUrl = '' THEN 1 ELSE 0 END), 0) AS missingLogoCount,
            COALESCE(SUM(CASE WHEN logoUrl LIKE 'https://%' THEN 1 ELSE 0 END), 0) AS httpsLogoCount,
            COALESCE(SUM(CASE WHEN logoUrl LIKE 'http://%' THEN 1 ELSE 0 END), 0) AS httpLogoCount,
            COUNT(DISTINCT CASE WHEN countryCode != '' THEN countryCode END) AS countriesActiveCount,
            COUNT(DISTINCT CASE WHEN category != '' THEN category END) AS categoriesActiveCount,
            COALESCE(SUM(CASE WHEN countryCode = 'BD' THEN 1 ELSE 0 END), 0) AS bdTotalCount,
            COALESCE(SUM(CASE WHEN countryCode = 'BD' AND isLivePlayableCol = 1 THEN 1 ELSE 0 END), 0) AS bdLiveCount,
            COALESCE(SUM(CASE WHEN countryCode = 'IN' THEN 1 ELSE 0 END), 0) AS inTotalCount,
            COALESCE(SUM(CASE WHEN countryCode = 'IN' AND isLivePlayableCol = 1 THEN 1 ELSE 0 END), 0) AS inLiveCount
        FROM channels
        """
    )
    fun observeGlobalStats(): Flow<GlobalStatsRow>

    @Query(
        """
        SELECT
            COUNT(*) AS totalCount,
            COALESCE(SUM(CASE WHEN isLivePlayableCol = 1 THEN 1 ELSE 0 END), 0) AS livePlayableCount,
            COALESCE(SUM(CASE WHEN advancedStatusLabel = 'VERIFIED WORKING' THEN 1 ELSE 0 END), 0) AS verifiedWorkingCount,
            COALESCE(SUM(CASE WHEN advancedStatusLabel = 'OFFICIAL YOUTUBE LIVE' THEN 1 ELSE 0 END), 0) AS youtubeLiveCount,
            COALESCE(SUM(CASE WHEN advancedStatusLabel = 'PENDING VERIFICATION' THEN 1 ELSE 0 END), 0) AS pendingVerificationCount,
            COALESCE(SUM(CASE WHEN advancedStatusLabel = 'METADATA ONLY' THEN 1 ELSE 0 END), 0) AS metadataOnlyCount,
            COALESCE(SUM(CASE WHEN advancedStatusLabel = 'BROKEN / UNAVAILABLE' THEN 1 ELSE 0 END), 0) AS brokenUnavailableCount,
            COALESCE(SUM(CASE WHEN advancedStatusLabel = 'AUTHORIZATION REQUIRED' THEN 1 ELSE 0 END), 0) AS authRequiredCount,
            COALESCE(SUM(CASE WHEN advancedStatusLabel = 'GEO RESTRICTED' THEN 1 ELSE 0 END), 0) AS geoRestrictedCount,
            COALESCE(SUM(CASE WHEN advancedStatusLabel = 'VOD / OFFLINE' THEN 1 ELSE 0 END), 0) AS vodOfflineCount,
            COALESCE(SUM(CASE WHEN advancedStatusLabel = 'DISABLED' THEN 1 ELSE 0 END), 0) AS disabledCount,
            COALESCE(SUM(CASE WHEN status = 'invalid_url' OR healthStatus = 'invalid_url' THEN 1 ELSE 0 END), 0) AS invalidUrlCount,
            COALESCE(SUM(CASE WHEN healthStatus IN ('http_404', 'http_410', 'expired') THEN 1 ELSE 0 END), 0) AS expiredOr404Count,
            COALESCE(SUM(CASE WHEN healthStatus IN ('temporarily_unavailable', 'timeout') THEN 1 ELSE 0 END), 0) AS temporarilyUnavailableCount,
            COALESCE(SUM(CASE WHEN logoUrl = '' THEN 1 ELSE 0 END), 0) AS missingLogoCount,
            COALESCE(SUM(CASE WHEN logoUrl LIKE 'https://%' THEN 1 ELSE 0 END), 0) AS httpsLogoCount,
            COALESCE(SUM(CASE WHEN logoUrl LIKE 'http://%' THEN 1 ELSE 0 END), 0) AS httpLogoCount,
            COUNT(DISTINCT CASE WHEN countryCode != '' THEN countryCode END) AS countriesActiveCount,
            COUNT(DISTINCT CASE WHEN category != '' THEN category END) AS categoriesActiveCount,
            COALESCE(SUM(CASE WHEN countryCode = 'BD' THEN 1 ELSE 0 END), 0) AS bdTotalCount,
            COALESCE(SUM(CASE WHEN countryCode = 'BD' AND isLivePlayableCol = 1 THEN 1 ELSE 0 END), 0) AS bdLiveCount,
            COALESCE(SUM(CASE WHEN countryCode = 'IN' THEN 1 ELSE 0 END), 0) AS inTotalCount,
            COALESCE(SUM(CASE WHEN countryCode = 'IN' AND isLivePlayableCol = 1 THEN 1 ELSE 0 END), 0) AS inLiveCount
        FROM channels
        """
    )
    suspend fun getGlobalStatsSnapshot(): GlobalStatsRow

    @Query(
        """
        SELECT
            countryCode,
            COUNT(*) AS totalCount,
            COALESCE(SUM(CASE WHEN isLivePlayableCol = 1 THEN 1 ELSE 0 END), 0) AS livePlayableCount,
            COALESCE(SUM(CASE WHEN advancedStatusLabel = 'VERIFIED WORKING' THEN 1 ELSE 0 END), 0) AS verifiedWorkingCount,
            COALESCE(SUM(CASE WHEN advancedStatusLabel = 'PENDING VERIFICATION' THEN 1 ELSE 0 END), 0) AS pendingVerificationCount,
            COALESCE(SUM(CASE WHEN advancedStatusLabel = 'METADATA ONLY' THEN 1 ELSE 0 END), 0) AS metadataOnlyCount
        FROM channels
        WHERE countryCode != ''
        GROUP BY countryCode
        """
    )
    fun observeCountryAggregates(): Flow<List<CountryAggregateRow>>

    @Query(
        """
        SELECT
            countryCode,
            COUNT(*) AS totalCount,
            COALESCE(SUM(CASE WHEN isLivePlayableCol = 1 THEN 1 ELSE 0 END), 0) AS livePlayableCount,
            COALESCE(SUM(CASE WHEN advancedStatusLabel = 'VERIFIED WORKING' THEN 1 ELSE 0 END), 0) AS verifiedWorkingCount,
            COALESCE(SUM(CASE WHEN advancedStatusLabel = 'PENDING VERIFICATION' THEN 1 ELSE 0 END), 0) AS pendingVerificationCount,
            COALESCE(SUM(CASE WHEN advancedStatusLabel = 'METADATA ONLY' THEN 1 ELSE 0 END), 0) AS metadataOnlyCount
        FROM channels
        WHERE countryCode != ''
        GROUP BY countryCode
        """
    )
    suspend fun getCountryAggregatesSnapshot(): List<CountryAggregateRow>

    @Query(
        """
        SELECT
            category,
            COUNT(*) AS totalCount,
            COALESCE(SUM(CASE WHEN isLivePlayableCol = 1 THEN 1 ELSE 0 END), 0) AS livePlayableCount
        FROM channels
        WHERE category != ''
        GROUP BY category
        """
    )
    fun observeCategoryAggregates(): Flow<List<CategoryAggregateRow>>

    @Query(
        """
        SELECT
            category,
            COUNT(*) AS totalCount,
            COALESCE(SUM(CASE WHEN isLivePlayableCol = 1 THEN 1 ELSE 0 END), 0) AS livePlayableCount
        FROM channels
        WHERE category != ''
        GROUP BY category
        """
    )
    suspend fun getCategoryAggregatesSnapshot(): List<CategoryAggregateRow>

    @Query("SELECT COUNT(*) FROM channels")
    suspend fun countAll(): Long

    @Query("SELECT * FROM channels WHERE id = :channelId LIMIT 1")
    suspend fun findById(channelId: String): ChannelEntity?

    @Query(
        """
        SELECT * FROM channels
        ORDER BY
            CASE WHEN countryCode = 'BD' THEN 0 WHEN countryCode = 'IN' THEN 1 ELSE 2 END ASC,
            isLivePlayableCol DESC,
            streamVerified DESC,
            featured DESC,
            popular DESC,
            viewCount DESC,
            nameLower ASC
        LIMIT :limit
        """
    )
    suspend fun getPrioritySlice(limit: Int): List<ChannelEntity>

    @Query("SELECT id, streamUrlLower, normIdentityKey, source, streamVerified, isLivePlayableCol FROM channels")
    suspend fun getAllExistingKeyProjections(): List<ExistingKeyProjection>

    @Query(
        """
        SELECT * FROM channels
        ORDER BY isLivePlayableCol DESC, streamVerified DESC, nameLower ASC
        LIMIT :limit OFFSET :offset
        """
    )
    suspend fun getChunk(limit: Int, offset: Int): List<ChannelEntity>

    @Query("SELECT DISTINCT category FROM channels WHERE countryCode = :countryCode AND category != '' ORDER BY category ASC")
    suspend fun getDistinctCategoriesForCountry(countryCode: String): List<String>

    @Query("SELECT DISTINCT language FROM channels WHERE countryCode = :countryCode AND language != '' ORDER BY language ASC")
    suspend fun getDistinctLanguagesForCountry(countryCode: String): List<String>

    @Query("SELECT DISTINCT countryName FROM channels WHERE category = :category COLLATE NOCASE AND countryName != '' ORDER BY countryName ASC")
    suspend fun getDistinctCountriesForCategory(category: String): List<String>

    @Query("SELECT DISTINCT language FROM channels WHERE category = :category COLLATE NOCASE AND language != '' ORDER BY language ASC")
    suspend fun getDistinctLanguagesForCategory(category: String): List<String>

    @RawQuery
    suspend fun queryChannelsRaw(query: SupportSQLiteQuery): List<ChannelEntity>

    @RawQuery
    suspend fun countChannelsRaw(query: SupportSQLiteQuery): Long

    @Query(
        """
        SELECT normIdentityKey, COUNT(*) AS cnt
        FROM channels
        WHERE normIdentityKey != ''
        GROUP BY normIdentityKey
        HAVING COUNT(*) > 1
        LIMIT :limit
        """
    )
    suspend fun findDuplicateIdentityKeys(limit: Int = 200): List<DuplicateKeyCountRow>

    @Query("SELECT * FROM channels WHERE normIdentityKey IN (:keys) ORDER BY isLivePlayableCol DESC, streamVerified DESC")
    suspend fun getByNormIdentityKeys(keys: List<String>): List<ChannelEntity>

    @Query("SELECT COUNT(*) FROM (SELECT normIdentityKey FROM channels WHERE normIdentityKey != '' GROUP BY normIdentityKey HAVING COUNT(*) > 1)")
    suspend fun countDuplicateIdentityGroups(): Long

    @Query("SELECT COUNT(*) FROM (SELECT streamUrlLower FROM channels WHERE streamUrlLower != '' GROUP BY streamUrlLower HAVING COUNT(*) > 1)")
    suspend fun countDuplicateStreamUrls(): Long

    @Query(
        """
        SELECT * FROM channels
        WHERE (streamUrl != '' OR youtubeVideoId != '' OR youtubeChannelId != '')
          AND isPermanentError = 0
          AND status != 'disabled'
          AND lastCheckedMs < :cutoffMs
        ORDER BY
          CASE WHEN countryCode = 'BD' THEN 0 WHEN countryCode = 'IN' THEN 1 WHEN featured = 1 THEN 2 ELSE 3 END ASC,
          lastCheckedMs ASC,
          viewCount DESC
        LIMIT :limit
        """
    )
    suspend fun getChannelsDueForHealthCheck(cutoffMs: Long, limit: Int): List<ChannelEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBatch(items: List<ChannelEntity>)

    @Transaction
    suspend fun upsertAllChunked(items: List<ChannelEntity>, chunkSize: Int = 500) {
        if (items.isEmpty()) return
        val safeChunk = chunkSize.coerceIn(50, 1000)
        var i = 0
        while (i < items.size) {
            val end = (i + safeChunk).coerceAtMost(items.size)
            upsertBatch(items.subList(i, end))
            i = end
        }
    }

    @Query("DELETE FROM channels WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<String>): Int

    @Transaction
    suspend fun deleteByIdsChunked(ids: List<String>, chunkSize: Int = 500): Int {
        if (ids.isEmpty()) return 0
        val safeChunk = chunkSize.coerceIn(50, 900)
        var deleted = 0
        var i = 0
        while (i < ids.size) {
            val end = (i + safeChunk).coerceAtMost(ids.size)
            deleted += deleteByIds(ids.subList(i, end))
            i = end
        }
        return deleted
    }

    @Query("DELETE FROM channels WHERE id = :id")
    suspend fun deleteById(id: String): Int

    @Insert
    suspend fun insertBackup(backup: CatalogBackupEntity): Long

    @Query("SELECT backupId, createdAtMs, reason, channelCount FROM catalog_backups ORDER BY createdAtMs DESC LIMIT :limit")
    fun observeBackups(limit: Int = 15): Flow<List<CatalogBackupSummary>>

    @Query("SELECT * FROM catalog_backups WHERE backupId = :backupId LIMIT 1")
    suspend fun getBackupById(backupId: Long): CatalogBackupEntity?

    @Query("DELETE FROM catalog_backups WHERE backupId NOT IN (SELECT backupId FROM catalog_backups ORDER BY createdAtMs DESC LIMIT :keepLatest)")
    suspend fun pruneOldBackups(keepLatest: Int = 5)
}
