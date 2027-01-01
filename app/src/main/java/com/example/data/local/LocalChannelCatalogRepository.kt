package com.example.data.local

import android.content.Context
import android.util.Log
import androidx.sqlite.db.SimpleSQLiteQuery
import com.example.data.model.BulkImportReport
import com.example.data.model.CatalogMetrics
import com.example.data.model.Channel
import com.example.data.model.ChannelStatus
import com.example.data.model.DuplicateGroup
import com.example.data.network.BulkCatalogParser
import com.example.data.network.StreamHealthCheckResult
import com.example.data.repository.ChannelExplorerFilter
import com.example.data.repository.ChannelPageResult
import com.example.data.repository.ChannelStatusFilter
import com.example.data.repository.CountryChannelStats
import com.example.data.repository.ExplorerCatalogSpecs
import com.example.data.seed.BundledCatalogAssetLoader
import com.example.data.seed.CatalogSeeder
import com.example.data.seed.WorldCountriesCatalog
import com.example.playback.DeveloperDiagnosticsState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/**
 * High-capacity Room SQLite local repository designed to store and paginate 30,000+ Live TV
 * channels with minimal RAM footprint, O(1) duplicate suppression, SQL COUNT/GROUP BY
 * aggregations, pre-modification compressed backups, and persistent verification statuses.
 */
class LocalChannelCatalogRepository(
    private val dao: ChannelDao
) {
    private val seedMutex = Mutex()
    private val writeMutex = Mutex()

    @Volatile
    private var lastSnapshotStats: LocalCatalogStats = cachedStatsFor(dao) ?: LocalCatalogStats()

    val statsFlow: Flow<LocalCatalogStats> = combine(
        dao.observeGlobalStats(),
        dao.observeCountryAggregates(),
        dao.observeCategoryAggregates()
    ) { global, countries, categories ->
        buildStatsFromAggregates(global, countries, categories).also {
            lastSnapshotStats = it
            cacheStatsFor(dao, it)
        }
    }

    val backupsFlow: Flow<List<CatalogBackupSummary>> = dao.observeBackups()

    fun currentStatsSnapshot(): LocalCatalogStats =
        lastSnapshotStats.takeIf { it.isSeeded } ?: cachedStatsFor(dao) ?: lastSnapshotStats

    fun cachedStatsSnapshot(): LocalCatalogStats? =
        lastSnapshotStats.takeIf { it.isSeeded } ?: cachedStatsFor(dao)

    suspend fun getPrioritySlice(limit: Int = 850): List<Channel> = withContext(Dispatchers.IO) {
        dao.getPrioritySlice(limit.coerceIn(50, 2500)).map { it.toDomain() }
    }

    suspend fun findById(channelId: String): Channel? = withContext(Dispatchers.IO) {
        if (channelId.isBlank()) null else dao.findById(channelId)?.toDomain()
    }

    suspend fun countAll(): Long = withContext(Dispatchers.IO) {
        dao.countAll()
    }

    suspend fun getCountryFilterChoices(countryCode: String): Pair<List<String>, List<String>> =
        withContext(Dispatchers.IO) {
            val cc = countryCode.trim().uppercase()
            val cats = dao.getDistinctCategoriesForCountry(cc)
            val langs = dao.getDistinctLanguagesForCountry(cc)
            cats to langs
        }

    suspend fun getCategoryFilterChoices(categoryName: String): Pair<List<String>, List<String>> =
        withContext(Dispatchers.IO) {
            val spec = ExplorerCatalogSpecs.findCategorySpec(categoryName)
            val cats = spec?.allNormalizedCategories ?: listOf(categoryName.trim())
            val countries = cats.flatMap { dao.getDistinctCountriesForCategory(it) }.distinct().sorted()
            val langs = cats.flatMap { dao.getDistinctLanguagesForCategory(it) }.distinct().sorted()
            countries to langs
        }

    suspend fun getCountryChannelStats(countryCode: String): CountryChannelStats = withContext(Dispatchers.IO) {
        val cc = countryCode.trim().uppercase()
        lastSnapshotStats.countryStats[cc]?.toCountryChannelStats()
            ?: run {
                val total = countMatching(ChannelExplorerFilter(countryCode = cc))
                CountryChannelStats(countryCode = cc, totalCount = total, fromServerAggregation = false)
            }
    }

    fun toCatalogMetrics(stats: LocalCatalogStats = lastSnapshotStats): CatalogMetrics = CatalogMetrics(
        totalRecords = stats.totalChannels,
        verifiedLiveStreams = stats.availablePlayableChannels,
        unverifiedChannels = stats.pendingVerificationChannels,
        brokenChannels = stats.brokenUnavailableChannels,
        authRequiredChannels = stats.authRequiredChannels,
        invalidUrlChannels = stats.invalidUrlChannels,
        disabledChannels = stats.disabledChannels,
        freeChannels = stats.availablePlayableChannels,
        paidChannels = stats.authRequiredChannels,
        directoryOnlyChannels = stats.metadataOnlyChannels,
        offlineChannels = stats.vodOfflineChannels + stats.brokenUnavailableChannels,
        totalCountries = stats.countriesWithChannelsCount.toLong(),
        totalCategories = stats.categoriesWithChannelsCount.toLong(),
        verifiedWorkingStrictCount = stats.verifiedWorkingChannels,
        metadataOnlyCount = stats.metadataOnlyChannels,
        fromServerAggregation = false
    )

    /**
     * Ensures the cleaned live-playable bundled catalog is safely synchronized into Room SQLite
     * in 500-row batches, automatically pruning legacy dead, broken, auth-blocked, or metadata-only
     * rows on upgrade (after saving a compressed backup) without touching manual/custom channels.
     */
    suspend fun ensureBundledCatalogSeeded(context: Context): BulkImportReport = seedMutex.withLock {
        withContext(Dispatchers.IO) {
            val full = BundledCatalogAssetLoader.loadFullCombinedCatalog(context)
            val validIds = full.mapTo(HashSet(full.size)) { it.id }
            val existing = dao.getAllExistingKeyProjections()

            val idsToPrune = ArrayList<String>()
            var existingPlayableManaged = 0
            val existingIds = HashSet<String>(existing.size + 16)
            for (proj in existing) {
                existingIds.add(proj.id)
                val isUserCustom = proj.source in USER_CUSTOM_SOURCES
                if (isUserCustom) continue
                val isDeadOrNonPlayable = !proj.isLivePlayableCol
                val isRemovedBundledEntry = proj.source in MANAGED_CATALOG_SOURCES &&
                    proj.id !in validIds &&
                    !proj.streamVerified
                if (isDeadOrNonPlayable || isRemovedBundledEntry) {
                    idsToPrune.add(proj.id)
                } else {
                    existingPlayableManaged++
                }
            }

            val missingPlayable = full.any { it.id !in existingIds || it.id in idsToPrune }
            if (idsToPrune.isEmpty() && existing.size >= full.size && !missingPlayable) {
                val stats = readCurrentStatsDirectly()
                DeveloperDiagnosticsState.updateCatalogCounts(
                    uniqueCount = stats.totalChannels.toInt(),
                    playableCount = stats.availablePlayableChannels.toInt()
                )
                return@withContext BulkImportReport(
                    totalParsed = existing.size,
                    skippedExisting = existing.size,
                    summaryMessage = "Room SQLite already holds ${existing.size} live playable channels."
                )
            }

            if (existing.isNotEmpty()) {
                val reason = if (idsToPrune.isNotEmpty()) {
                    "Before dead/non-playable cleanup (${idsToPrune.size} removed)"
                } else {
                    "Before live bundled catalog seed"
                }
                createBackupSnapshot(reason)
            }

            if (idsToPrune.isNotEmpty()) {
                dao.deleteByIdsChunked(idsToPrune, chunkSize = 500)
            }

            val report = upsertChannelsLosslessly(
                incoming = full,
                skipDuplicates = true,
                preserveExistingRecords = true,
                atomic = true
            )
            val updatedCount = dao.countAll()
            val stats = readCurrentStatsDirectly()
            DeveloperDiagnosticsState.updateCatalogCounts(
                uniqueCount = updatedCount.toInt(),
                playableCount = stats.availablePlayableChannels.toInt()
            )
            Log.i(
                TAG,
                "Synced clean Room catalog -> total=$updatedCount, pruned=${idsToPrune.size}, added=${report.imported}, kept=$existingPlayableManaged"
            )
            report.copy(
                summaryMessage = "Room DB: ${report.imported} added, ${idsToPrune.size} non-playable removed, ${report.skippedExisting} kept."
            )
        }
    }

    suspend fun readCurrentStatsDirectly(): LocalCatalogStats = withContext(Dispatchers.IO) {
        val global = dao.getGlobalStatsSnapshot()
        if (global.totalCount == 0L) {
            return@withContext LocalCatalogStats().also {
                lastSnapshotStats = it
                clearStatsFor(dao)
            }
        }
        val countries = dao.getCountryAggregatesSnapshot()
        val categories = dao.getCategoryAggregatesSnapshot()
        buildStatsFromAggregates(global, countries, categories).also {
            lastSnapshotStats = it
            cacheStatsFor(dao, it)
        }
    }

    private fun buildStatsFromAggregates(
        global: GlobalStatsRow,
        countries: List<CountryAggregateRow>,
        categories: List<CategoryAggregateRow>
    ): LocalCatalogStats {
        val countryMap = countries.associateBy { it.countryCode.uppercase() }
        val catMap = categories.associate { it.category.lowercase() to it.totalCount.toInt() }
        return LocalCatalogStats(
            totalChannels = global.totalCount,
            availablePlayableChannels = global.livePlayableCount,
            verifiedWorkingChannels = global.verifiedWorkingCount,
            youtubeLiveChannels = global.youtubeLiveCount,
            pendingVerificationChannels = global.pendingVerificationCount,
            metadataOnlyChannels = global.metadataOnlyCount,
            brokenUnavailableChannels = global.brokenUnavailableCount,
            authRequiredChannels = global.authRequiredCount,
            geoRestrictedChannels = global.geoRestrictedCount,
            vodOfflineChannels = global.vodOfflineCount,
            disabledChannels = global.disabledCount,
            invalidUrlChannels = global.invalidUrlCount,
            expiredOr404Channels = global.expiredOr404Count,
            temporarilyUnavailableChannels = global.temporarilyUnavailableCount,
            missingLogoChannels = global.missingLogoCount,
            httpsLogoChannels = global.httpsLogoCount,
            httpLogoChannels = global.httpLogoCount,
            countriesWithChannelsCount = global.countriesActiveCount.toInt(),
            categoriesWithChannelsCount = global.categoriesActiveCount.toInt(),
            bdTotalCount = global.bdTotalCount.toInt(),
            bdLiveCount = global.bdLiveCount.toInt(),
            inTotalCount = global.inTotalCount.toInt(),
            inLiveCount = global.inLiveCount.toInt(),
            countryStats = countryMap,
            categoryCounts = catMap,
            isSeeded = global.totalCount > 0L
        )
    }

    /**
     * Runs a real SQLite integrity audit across the full local catalog (including duplicate
     * identity keys, duplicate stream URLs, logo health, status breakdown, and disk size).
     */
    suspend fun runIntegrityAudit(context: Context? = null): DatabaseIntegrityAudit = withContext(Dispatchers.IO) {
        val stats = readCurrentStatsDirectly()
        val dupIdentity = dao.countDuplicateIdentityGroups()
        val dupUrls = dao.countDuplicateStreamUrls()
        val dbBytes = if (context != null) {
            runCatching {
                val base = context.applicationContext.getDatabasePath("iptv_channel_catalog.db")
                val wal = java.io.File(base.path + "-wal")
                val shm = java.io.File(base.path + "-shm")
                (if (base.exists()) base.length() else 0L) +
                    (if (wal.exists()) wal.length() else 0L) +
                    (if (shm.exists()) shm.length() else 0L)
            }.getOrDefault(0L)
        } else 0L

        val statusLabel = when {
            stats.totalChannels == 0L -> "Empty (Not Seeded)"
            stats.totalChannels >= PLAYABLE_CATALOG_SEED_THRESHOLD -> "Healthy (Clean Live Catalog)"
            else -> "Healthy (${stats.totalChannels} Rows)"
        }

        DatabaseIntegrityAudit(
            totalUniqueChannels = stats.totalChannels,
            verifiedWorkingStreams = stats.verifiedWorkingChannels,
            youtubeLiveStreams = stats.youtubeLiveChannels,
            pendingVerificationStreams = stats.pendingVerificationChannels,
            temporarilyUnavailableStreams = stats.temporarilyUnavailableChannels,
            expiredOr404Streams = stats.expiredOr404Channels,
            invalidUrlStreams = stats.invalidUrlChannels,
            authRequiredStreams = stats.authRequiredChannels,
            metadataOnlyChannels = stats.metadataOnlyChannels,
            duplicateIdentityGroups = dupIdentity,
            duplicateStreamUrls = dupUrls,
            totalCountries = stats.countriesWithChannelsCount,
            totalCategories = stats.categoriesWithChannelsCount,
            httpsLogosCount = stats.httpsLogoChannels,
            httpLogosCount = stats.httpLogoChannels,
            missingLogosCount = stats.missingLogoChannels,
            databaseSizeBytes = dbBytes,
            auditedAtMs = System.currentTimeMillis(),
            roomStatusLabel = statusLabel
        )
    }

    /**
     * Fetches a small batch of non-metadata-only channels that are due for verification
     * so background checks never repeatedly hammer the same servers.
     */
    suspend fun getChannelsDueForHealthCheck(
        minAgeMs: Long = 6L * 60L * 60L * 1000L,
        limit: Int = 25
    ): List<Channel> = withContext(Dispatchers.IO) {
        val cutoff = (System.currentTimeMillis() - minAgeMs.coerceAtLeast(60_000L)).coerceAtLeast(0L)
        dao.getChannelsDueForHealthCheck(cutoffMs = cutoff, limit = limit.coerceIn(1, 100))
            .map { it.toDomain() }
    }

    /**
     * Lossless batch upsert with O(1) ID/URL/Identity duplicate detection and strict preservation
     * of existing manual/verified channels.
     */
    suspend fun upsertChannelsLosslessly(
        incoming: List<Channel>,
        skipDuplicates: Boolean = true,
        preserveExistingRecords: Boolean = true,
        atomic: Boolean = false,
        onProgress: ((saved: Int, total: Int) -> Unit)? = null
    ): BulkImportReport = writeMutex.withLock {
        withContext(Dispatchers.IO) {
            if (incoming.isEmpty()) return@withContext BulkImportReport()

            val existing = dao.getAllExistingKeyProjections()
            val byId = HashMap<String, ExistingKeyProjection>(existing.size + 128)
            val idByUrl = HashMap<String, String>(existing.size + 128)
            val idByNormKey = HashMap<String, String>(existing.size + 128)
            for (proj in existing) {
                byId[proj.id] = proj
                if (proj.streamUrlLower.isNotEmpty()) idByUrl.putIfAbsent(proj.streamUrlLower, proj.id)
                if (proj.normIdentityKey.isNotEmpty()) idByNormKey.putIfAbsent(proj.normIdentityKey, proj.id)
            }

            val toWrite = ArrayList<ChannelEntity>(incoming.size)
            val importedIds = ArrayList<String>()
            val existingKeptIds = ArrayList<String>()
            val sampleDuplicates = ArrayList<String>(10)
            var skippedDup = 0
            var skippedExisting = 0
            var updated = 0
            var verifiedLiveCount = 0
            var unverifiedCount = 0

            for (raw in incoming) {
                if (raw.id.isBlank() || raw.name.isBlank() || raw.id == "iptv_BTVChittagong_bd") continue
                val entity = ChannelEntity.fromDomain(raw)
                val existingById = byId[entity.id]
                if (existingById != null) {
                    val protected = preserveExistingRecords ||
                        existingById.source == "manual" ||
                        (existingById.streamVerified && !entity.streamVerified)
                    if (protected) {
                        skippedExisting++
                        if (existingKeptIds.size < 300) existingKeptIds.add(entity.id)
                        continue
                    } else {
                        toWrite.add(entity)
                        updated++
                        continue
                    }
                }

                if (skipDuplicates) {
                    val dupUrlId = if (entity.streamUrlLower.isNotEmpty()) idByUrl[entity.streamUrlLower] else null
                    val dupKeyId = if (entity.normIdentityKey.isNotEmpty()) idByNormKey[entity.normIdentityKey] else null
                    if (dupUrlId != null || dupKeyId != null) {
                        skippedDup++
                        if (sampleDuplicates.size < 10) {
                            sampleDuplicates.add("${entity.name} (${entity.countryCode})")
                        }
                        continue
                    }
                }

                byId[entity.id] = ExistingKeyProjection(
                    id = entity.id,
                    streamUrlLower = entity.streamUrlLower,
                    normIdentityKey = entity.normIdentityKey,
                    source = entity.source,
                    streamVerified = entity.streamVerified,
                    isLivePlayableCol = entity.isLivePlayableCol
                )
                if (entity.streamUrlLower.isNotEmpty()) idByUrl[entity.streamUrlLower] = entity.id
                if (entity.normIdentityKey.isNotEmpty()) idByNormKey[entity.normIdentityKey] = entity.id
                toWrite.add(entity)
                if (importedIds.size < 300) importedIds.add(entity.id)
                if (raw.isLivePlayable) verifiedLiveCount++ else unverifiedCount++
            }

            if (toWrite.isNotEmpty()) {
                val totalWrite = toWrite.size
                if (atomic && onProgress == null) {
                    // Single SQLite WAL transaction: faster fsyncs & eliminates intermediate
                    // 726 -> 1,700 -> 2,700 Room Flow emissions during initial 30K seeding.
                    dao.upsertAllChunked(toWrite, chunkSize = 1000)
                } else {
                    var idx = 0
                    while (idx < totalWrite) {
                        val end = (idx + 1000).coerceAtMost(totalWrite)
                        dao.upsertBatch(toWrite.subList(idx, end))
                        idx = end
                        onProgress?.invoke(idx, totalWrite)
                    }
                }
            }

            val addedCount = toWrite.size - updated
            BulkImportReport(
                totalParsed = incoming.size,
                imported = addedCount.coerceAtLeast(0),
                updated = updated,
                skippedDuplicates = skippedDup,
                skippedExisting = skippedExisting,
                verifiedLiveCount = verifiedLiveCount,
                unverifiedCount = unverifiedCount,
                sampleDuplicates = sampleDuplicates,
                importedIds = importedIds,
                existingKeptIds = existingKeptIds,
                summaryMessage = "Room DB: $addedCount added, $updated updated, $skippedExisting preserved, $skippedDup duplicates skipped."
            )
        }
    }

    suspend fun searchPaged(
        filter: ChannelExplorerFilter,
        offset: Int = 0,
        pageSize: Int = ExplorerCatalogSpecs.DEFAULT_PAGE_SIZE.toInt(),
        excludeIds: Set<String> = emptySet()
    ): ChannelPageResult = withContext(Dispatchers.IO) {
        val safeOffset = offset.coerceAtLeast(0)
        val safeSize = pageSize.coerceIn(10, 250)
        val (whereSql, args) = buildWhereClause(filter)

        val countQuery = SimpleSQLiteQuery("SELECT COUNT(*) FROM channels $whereSql", args.toTypedArray())
        val totalMatching = dao.countChannelsRaw(countQuery).toInt()

        val sql = buildString {
            append("SELECT * FROM channels ")
            append(whereSql)
            append(" ORDER BY ")
            append("CASE WHEN advancedStatusLabel = 'VERIFIED WORKING' THEN 0 ")
            append("WHEN isLivePlayableCol = 1 THEN 1 ")
            append("WHEN advancedStatusLabel = 'PENDING VERIFICATION' THEN 2 ")
            append("ELSE 3 END ASC, ")
            append("viewCount DESC, nameLower ASC ")
            append("LIMIT ? OFFSET ?")
        }
        val mapped = ArrayList<Channel>(safeSize)
        var currentOffset = safeOffset
        val fetchWindow = maxOf(safeSize + 16, minOf(250, safeSize * 2))
        while (mapped.size < safeSize && currentOffset < totalMatching) {
            val queryArgs = args + listOf(fetchWindow, currentOffset)
            val rows = dao.queryChannelsRaw(SimpleSQLiteQuery(sql, queryArgs.toTypedArray()))
            if (rows.isEmpty()) break
            var consumedInBatch = 0
            for (entity in rows) {
                consumedInBatch++
                if (entity.id !in excludeIds) {
                    mapped.add(entity.toDomain())
                    if (mapped.size >= safeSize) break
                }
            }
            currentOffset += consumedInBatch
            if (rows.size < fetchWindow) break
        }
        val nextOffset = currentOffset
        val hasMore = nextOffset < totalMatching
        ChannelPageResult(
            items = mapped,
            lastCursor = null,
            localOffsetCursor = nextOffset,
            hasMore = hasMore,
            fromServer = false,
            totalMatchingLocal = totalMatching,
            clientRefinementNote = filter.buildClientRefinementNote()
        )
    }

    suspend fun searchAdminPaged(
        query: String,
        statusFilterKey: String,
        offset: Int = 0,
        pageSize: Int = 80
    ): ChannelPageResult = withContext(Dispatchers.IO) {
        val safeOffset = offset.coerceAtLeast(0)
        val safeSize = pageSize.coerceIn(10, 250)
        val clauses = ArrayList<String>(4)
        val args = ArrayList<Any>(16)

        val statusSql = adminStatusSqlClause(statusFilterKey)
        if (statusSql != null) {
            clauses.add(statusSql)
        }

        val cleanQuery = query.trim().lowercase()
        if (cleanQuery.isNotEmpty()) {
            val pat = "%$cleanQuery%"
            val matchingCodes = WorldCountriesCatalog.findCountryCodesMatchingQuery(cleanQuery)
            val codeInClause = if (matchingCodes.isNotEmpty()) {
                val placeholders = matchingCodes.joinToString(",") { "?" }
                " OR UPPER(countryCode) IN ($placeholders)"
            } else ""
            clauses.add(
                "(nameLower LIKE ? OR LOWER(countryName) LIKE ? OR LOWER(countryCode) LIKE ? OR LOWER(category) LIKE ? OR LOWER(language) LIKE ? OR LOWER(streamFormat) LIKE ? OR LOWER(accessType) LIKE ? OR LOWER(playbackType) LIKE ? OR LOWER(description) LIKE ? OR LOWER(networkType) LIKE ? OR LOWER(source) LIKE ?$codeInClause)"
            )
            repeat(11) { args.add(pat) }
            if (matchingCodes.isNotEmpty()) {
                matchingCodes.forEach { args.add(it) }
            }
        }

        val whereSql = if (clauses.isEmpty()) "" else "WHERE " + clauses.joinToString(" AND ")
        val totalMatching = dao.countChannelsRaw(
            SimpleSQLiteQuery("SELECT COUNT(*) FROM channels $whereSql", args.toTypedArray())
        ).toInt()

        val sql = buildString {
            append("SELECT * FROM channels ")
            append(whereSql)
            append(" ORDER BY ")
            append("CASE WHEN advancedStatusLabel = 'VERIFIED WORKING' THEN 0 ")
            append("WHEN isLivePlayableCol = 1 THEN 1 ")
            append("WHEN advancedStatusLabel = 'PENDING VERIFICATION' THEN 2 ")
            append("ELSE 3 END ASC, ")
            append("viewCount DESC, nameLower ASC ")
            append("LIMIT ? OFFSET ?")
        }
        val rows = dao.queryChannelsRaw(SimpleSQLiteQuery(sql, (args + listOf(safeSize, safeOffset)).toTypedArray()))
        val mapped = rows.map { it.toDomain() }
        val nextOffset = safeOffset + rows.size
        ChannelPageResult(
            items = mapped,
            lastCursor = null,
            localOffsetCursor = nextOffset,
            hasMore = nextOffset < totalMatching,
            fromServer = false,
            totalMatchingLocal = totalMatching
        )
    }

    suspend fun readAdminStatusCounts(): Map<String, Int> = withContext(Dispatchers.IO) {
        val keys = listOf(
            "All", "working", "verified_working", "pending_verification", "metadata_only",
            "geo_restricted", "direct_hls", "youtube", "vod_offline", "free", "paid",
            "directory_only", "unverified", "http_404", "http_403", "auth_required",
            "temp_unavailable", "broken", "offline", "invalid_url", "disabled"
        )
        val result = LinkedHashMap<String, Int>(keys.size)
        for (k in keys) {
            val clause = adminStatusSqlClause(k)
            val sql = if (clause == null) "SELECT COUNT(*) FROM channels" else "SELECT COUNT(*) FROM channels WHERE $clause"
            result[k] = dao.countChannelsRaw(SimpleSQLiteQuery(sql)).toInt()
        }
        result
    }

    private fun adminStatusSqlClause(statusKey: String): String? = when (statusKey) {
        "All" -> null
        "working" -> "isLivePlayableCol = 1"
        "verified_working" -> "advancedStatusLabel = 'VERIFIED WORKING'"
        "pending_verification" -> "advancedStatusLabel = 'PENDING VERIFICATION'"
        "metadata_only" -> "advancedStatusLabel = 'METADATA ONLY'"
        "geo_restricted" -> "advancedStatusLabel = 'GEO RESTRICTED'"
        "direct_hls" -> "isLivePlayableCol = 1 AND playbackMethod != 'YOUTUBE_EMBED' AND streamFormat != 'YOUTUBE' AND LOWER(streamUrl) NOT LIKE '%youtube.com/%' AND LOWER(streamUrl) NOT LIKE '%youtu.be/%'"
        "youtube" -> "isLivePlayableCol = 1 AND (playbackMethod = 'YOUTUBE_EMBED' OR streamFormat = 'YOUTUBE' OR LOWER(streamUrl) LIKE '%youtube.com/%' OR LOWER(streamUrl) LIKE '%youtu.be/%')"
        "vod_offline" -> "isLivePlayableCol = 0 AND youtubeChannelId != ''"
        "free" -> "isLivePlayableCol = 1 AND LOWER(accessType) NOT LIKE '%paid%' AND LOWER(accessType) NOT LIKE '%subscription%'"
        "paid" -> "(LOWER(accessType) LIKE '%paid%' OR LOWER(accessType) LIKE '%subscription%' OR status = 'paid' OR status = 'auth_required' OR LOWER(healthStatus) = 'http_403' OR LOWER(healthStatus) = 'auth_required')"
        "directory_only" -> "streamUrl = '' AND youtubeChannelId = '' AND youtubeVideoId = ''"
        "unverified" -> "isLivePlayableCol = 0 AND status != 'disabled' AND status != 'invalid_url' AND LOWER(healthStatus) != 'invalid_url' AND status != 'broken' AND status != 'auth_required' AND LOWER(healthStatus) != 'http_403'"
        "http_404" -> "isLivePlayableCol = 0 AND status = 'broken' AND (LOWER(healthStatus) = 'http_404' OR (LOWER(healthStatus) = 'broken' AND LOWER(healthError) LIKE '%http 404%'))"
        "http_403" -> "isLivePlayableCol = 0 AND status != 'invalid_url' AND LOWER(healthStatus) != 'invalid_url' AND (LOWER(healthStatus) = 'http_403' OR (status = 'auth_required' AND LOWER(healthError) LIKE '%http 403%'))"
        "auth_required" -> "isLivePlayableCol = 0 AND status != 'invalid_url' AND LOWER(healthStatus) != 'invalid_url' AND LOWER(healthStatus) != 'http_403' AND (status = 'auth_required' OR LOWER(healthStatus) = 'auth_required')"
        "temp_unavailable" -> "isLivePlayableCol = 0 AND status = 'broken' AND LOWER(healthStatus) NOT IN ('http_404', 'http_403', 'auth_required', 'invalid_url') AND LOWER(healthError) NOT LIKE '%http 404%'"
        "broken" -> "LOWER(status) = 'broken'"
        "offline" -> "(LOWER(status) = 'broken' OR status = 'invalid_url' OR LOWER(healthStatus) = 'invalid_url')"
        "invalid_url" -> "isLivePlayableCol = 0 AND status != 'disabled' AND (status = 'invalid_url' OR LOWER(healthStatus) = 'invalid_url')"
        "disabled" -> "LOWER(status) = 'disabled'"
        else -> null
    }

    suspend fun countMatching(filter: ChannelExplorerFilter): Long = withContext(Dispatchers.IO) {
        val (whereSql, args) = buildWhereClause(filter)
        dao.countChannelsRaw(SimpleSQLiteQuery("SELECT COUNT(*) FROM channels $whereSql", args.toTypedArray()))
    }

    suspend fun findDuplicateGroups(limitGroups: Int = 100): List<DuplicateGroup> = withContext(Dispatchers.IO) {
        val keys = dao.findDuplicateIdentityKeys(limitGroups).map { it.normIdentityKey }
        if (keys.isEmpty()) return@withContext emptyList()
        val entities = dao.getByNormIdentityKeys(keys)
        entities.groupBy { it.normIdentityKey }
            .mapNotNull { (k, rows) ->
                val domain = rows.map { it.toDomain() }
                val first = domain.firstOrNull() ?: return@mapNotNull null
                DuplicateGroup(
                    duplicateKey = k,
                    displayTitle = first.name,
                    countryCode = first.countryCode,
                    channels = domain
                )
            }
    }

    suspend fun deleteByIds(ids: List<String>): Int = writeMutex.withLock {
        withContext(Dispatchers.IO) {
            if (ids.isEmpty()) 0 else dao.deleteByIdsChunked(ids, chunkSize = 500)
        }
    }

    suspend fun saveChannel(channel: Channel) = writeMutex.withLock {
        withContext(Dispatchers.IO) {
            dao.upsertBatch(listOf(ChannelEntity.fromDomain(channel)))
        }
    }

    suspend fun applyHealthCheckResults(
        results: List<StreamHealthCheckResult>,
        autoFlagBroken: Boolean
    ) = writeMutex.withLock {
        withContext(Dispatchers.IO) {
            if (results.isEmpty()) return@withContext
            val now = System.currentTimeMillis()
            val updated = ArrayList<ChannelEntity>(results.size)
            for (raw in results) {
                val cur = dao.findById(raw.channelId)?.toDomain() ?: continue
                val hasPlayablePointer = cur.streamUrl.isNotBlank() ||
                    cur.youtubeVideoId.isNotBlank() ||
                    cur.youtubeChannelId.isNotBlank()
                if (!hasPlayablePointer) {
                    // Metadata-only channels must never be promoted to Working/Active.
                    continue
                }
                val isGeo = raw.statusCategory == "region_restricted" || raw.statusCategory == "geo_restricted"
                val isTransient = raw.statusCategory == "temporarily_unavailable" ||
                    raw.statusCategory == "timeout" ||
                    raw.statusCategory == "rate_limited"
                val nextStatus = when {
                    raw.isHealthy -> ChannelStatus.ACTIVE.value
                    !autoFlagBroken -> cur.status
                    isGeo -> if (cur.status == ChannelStatus.ACTIVE.value) ChannelStatus.ACTIVE.value else cur.status
                    isTransient -> cur.status
                    raw.statusCategory == "auth_required" || raw.statusCategory == "http_403" -> ChannelStatus.AUTH_REQUIRED.value
                    raw.statusCategory == "invalid_url" -> ChannelStatus.INVALID_URL.value
                    else -> ChannelStatus.BROKEN.value
                }
                val nextHealth = when {
                    raw.isHealthy -> "healthy"
                    isGeo -> "region_restricted"
                    else -> raw.statusCategory
                }
                val next = cur.copy(
                    status = nextStatus,
                    healthStatus = nextHealth,
                    healthError = if (raw.isHealthy) "" else raw.errorMessage,
                    isPermanentError = if (isGeo || isTransient) false else raw.isPermanent,
                    lastCheckedMs = now,
                    lastSuccessfulPlaybackMs = if (raw.isHealthy) now else cur.lastSuccessfulPlaybackMs,
                    streamVerified = when {
                        raw.isHealthy -> true
                        isTransient || isGeo -> cur.streamVerified
                        else -> false
                    }
                )
                updated.add(ChannelEntity.fromDomain(next))
            }
            if (updated.isNotEmpty()) {
                dao.upsertAllChunked(updated, chunkSize = 500)
            }
        }
    }

    suspend fun createBackupSnapshot(reason: String): CatalogBackupSummary = writeMutex.withLock {
        withContext(Dispatchers.IO) {
            val total = dao.countAll().toInt()
            val jsonArray = JSONArray()
            var offset = 0
            val pageSize = 1000
            while (true) {
                val chunk = dao.getChunk(limit = pageSize, offset = offset)
                if (chunk.isEmpty()) break
                for (e in chunk) {
                    jsonArray.put(
                        JSONObject().apply {
                            put("id", e.id)
                            put("name", e.name)
                            put("logoUrl", e.logoUrl)
                            put("countryCode", e.countryCode)
                            put("countryName", e.countryName)
                            put("countryFlag", e.countryFlag)
                            put("category", e.category)
                            put("language", e.language)
                            put("networkType", e.networkType)
                            put("description", e.description)
                            put("streamUrl", e.streamUrl)
                            put("officialWebsite", e.officialWebsite)
                            put("streamFormat", e.streamFormat)
                            put("playbackMethod", e.playbackMethod)
                            put("youtubeChannelId", e.youtubeChannelId)
                            put("youtubeVideoId", e.youtubeVideoId)
                            put("status", e.status)
                            put("healthStatus", e.healthStatus)
                            put("healthError", e.healthError)
                            put("isPermanentError", e.isPermanentError)
                            put("lastCheckedMs", e.lastCheckedMs)
                            e.lastSuccessfulPlaybackMs?.let { put("lastSuccessfulPlaybackMs", it) }
                            put("source", e.source)
                            put("duplicateKey", e.duplicateKey)
                            put("streamVerified", e.streamVerified)
                            put("featured", e.featured)
                            put("popular", e.popular)
                            put("trending", e.trending)
                            put("viewCount", e.viewCount)
                            put("accessType", e.accessType)
                            put("playbackType", e.playbackType)
                        }
                    )
                }
                offset += chunk.size
                if (chunk.size < pageSize) break
            }

            val baos = ByteArrayOutputStream()
            GZIPOutputStream(baos).bufferedWriter(Charsets.UTF_8).use { writer ->
                writer.write(jsonArray.toString())
            }
            val now = System.currentTimeMillis()
            val backupId = dao.insertBackup(
                CatalogBackupEntity(
                    createdAtMs = now,
                    reason = reason.take(120),
                    channelCount = total,
                    compressedJson = baos.toByteArray()
                )
            )
            dao.pruneOldBackups(keepLatest = 5)
            CatalogBackupSummary(
                backupId = backupId,
                createdAtMs = now,
                reason = reason.take(120),
                channelCount = total
            )
        }
    }

    suspend fun restoreBackupSnapshot(backupId: Long, overwriteExisting: Boolean = false): BulkImportReport =
        withContext(Dispatchers.IO) {
            val backup = dao.getBackupById(backupId)
                ?: return@withContext BulkImportReport(summaryMessage = "Backup #$backupId not found.")
            val jsonText = GZIPInputStream(ByteArrayInputStream(backup.compressedJson))
                .bufferedReader(Charsets.UTF_8)
                .use { it.readText() }
            val arr = JSONArray(jsonText)
            val parsed = ArrayList<Channel>(arr.length())
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                parsed.add(
                    Channel(
                        id = o.optString("id"),
                        name = o.optString("name"),
                        logoUrl = o.optString("logoUrl"),
                        countryCode = o.optString("countryCode"),
                        countryName = o.optString("countryName"),
                        countryFlag = o.optString("countryFlag"),
                        category = o.optString("category"),
                        language = o.optString("language"),
                        networkType = o.optString("networkType"),
                        description = o.optString("description"),
                        streamUrl = o.optString("streamUrl"),
                        officialWebsite = o.optString("officialWebsite"),
                        streamFormat = o.optString("streamFormat", "HLS"),
                        playbackMethod = o.optString("playbackMethod", "DIRECT_HLS"),
                        youtubeChannelId = o.optString("youtubeChannelId"),
                        youtubeVideoId = o.optString("youtubeVideoId"),
                        status = o.optString("status", ChannelStatus.PENDING_STREAM.value),
                        healthStatus = o.optString("healthStatus", "unknown"),
                        healthError = o.optString("healthError"),
                        isPermanentError = o.optBoolean("isPermanentError", false),
                        lastCheckedMs = o.optLong("lastCheckedMs", 0L),
                        lastSuccessfulPlaybackMs = if (o.has("lastSuccessfulPlaybackMs")) o.optLong("lastSuccessfulPlaybackMs") else null,
                        source = o.optString("source", "backup_restore"),
                        duplicateKey = o.optString("duplicateKey"),
                        streamVerified = o.optBoolean("streamVerified", false),
                        featured = o.optBoolean("featured", false),
                        popular = o.optBoolean("popular", false),
                        trending = o.optBoolean("trending", false),
                        viewCount = o.optLong("viewCount", 0L),
                        accessType = o.optString("accessType"),
                        playbackType = o.optString("playbackType")
                    )
                )
            }
            upsertChannelsLosslessly(
                incoming = parsed,
                skipDuplicates = false,
                preserveExistingRecords = !overwriteExisting
            )
        }

    private fun buildWhereClause(filter: ChannelExplorerFilter): Pair<String, List<Any>> {
        val clauses = ArrayList<String>(8)
        val args = ArrayList<Any>(12)

        if (filter.cleanCountryCode.isNotEmpty()) {
            clauses.add("countryCode = ?")
            args.add(filter.cleanCountryCode)
        }

        if (filter.cleanCategory.isNotEmpty()) {
            val spec = ExplorerCatalogSpecs.findCategorySpec(filter.cleanCategory)
            if (spec != null && spec.usesKeywordRefinement &&
                !spec.firestoreCategory.equals(filter.cleanCategory, ignoreCase = true)
            ) {
                val allCats = spec.allNormalizedCategories
                val catOr = allCats.joinToString(" OR ") { "category = ? COLLATE NOCASE" }
                val expandedKwSql = ArrayList<String>(spec.keywordRefinements.size)
                val kwArgs = ArrayList<Any>(spec.keywordRefinements.size * 3)
                for (kw in spec.keywordRefinements) {
                    val pat = "%${kw.lowercase()}%"
                    expandedKwSql.add("(nameLower LIKE ? OR LOWER(description) LIKE ? OR LOWER(category) LIKE ?)")
                    kwArgs.add(pat)
                    kwArgs.add(pat)
                    kwArgs.add(pat)
                }
                if (spec.matchAllCategoriesWhenKeywordRefined) {
                    clauses.add("((category = ? COLLATE NOCASE OR category = ? COLLATE NOCASE) OR (($catOr) AND (${expandedKwSql.joinToString(" OR ")})))")
                    args.add(spec.firestoreCategory)
                    args.add(spec.displayName)
                    allCats.forEach { args.add(it) }
                    args.addAll(kwArgs)
                } else {
                    clauses.add("($catOr)")
                    allCats.forEach { args.add(it) }
                    clauses.add("(${expandedKwSql.joinToString(" OR ")})")
                    args.addAll(kwArgs)
                }
            } else if (spec != null) {
                val allCats = (spec.allNormalizedCategories + filter.cleanCategory).distinct()
                val catOr = allCats.joinToString(" OR ") { "category = ? COLLATE NOCASE" }
                clauses.add("($catOr)")
                allCats.forEach { args.add(it) }
            } else {
                clauses.add("category = ? COLLATE NOCASE")
                args.add(filter.cleanCategory)
            }
        }

        if (filter.cleanLanguage.isNotEmpty()) {
            clauses.add("language = ? COLLATE NOCASE")
            args.add(filter.cleanLanguage)
        }

        when (filter.playbackType) {
            "Direct Stream (HLS)" -> clauses.add("streamUrl != '' AND playbackMethod != 'YOUTUBE_EMBED' AND streamFormat != 'YOUTUBE'")
            "YouTube Live" -> clauses.add("(playbackMethod = 'YOUTUBE_EMBED' OR streamFormat = 'YOUTUBE' OR LOWER(streamUrl) LIKE '%youtube.com/%' OR LOWER(streamUrl) LIKE '%youtu.be/%')")
            "Directory Only" -> clauses.add("streamUrl = '' AND youtubeChannelId = '' AND youtubeVideoId = ''")
        }

        when (filter.accessType) {
            "Verified Live" -> clauses.add("advancedStatusLabel = 'VERIFIED WORKING'")
            "Free Channels" -> clauses.add("isLivePlayableCol = 1 AND LOWER(accessType) NOT LIKE '%paid%' AND LOWER(accessType) NOT LIKE '%subscription%'")
            "Paid / Subscription" -> clauses.add("(LOWER(accessType) LIKE '%paid%' OR LOWER(accessType) LIKE '%subscription%' OR status = 'auth_required' OR healthStatus = 'http_403')")
        }

        if (filter.liveOnly) {
            clauses.add("isLivePlayableCol = 1")
        }

        if (filter.statusFilter != ChannelStatusFilter.ALL) {
            clauses.add("advancedStatusLabel = ?")
            args.add(filter.statusFilter.label)
        }

        if (filter.cleanQuery.isNotEmpty()) {
            val pat = "%${filter.cleanQuery}%"
            val matchingCodes = WorldCountriesCatalog.findCountryCodesMatchingQuery(filter.cleanQuery)
            val codeInClause = if (matchingCodes.isNotEmpty()) {
                val placeholders = matchingCodes.joinToString(",") { "?" }
                " OR UPPER(countryCode) IN ($placeholders)"
            } else ""
            clauses.add("(nameLower LIKE ? OR LOWER(countryName) LIKE ? OR LOWER(countryCode) LIKE ? OR LOWER(category) LIKE ? OR LOWER(language) LIKE ?$codeInClause)")
            args.add(pat)
            args.add(pat)
            args.add(pat)
            args.add(pat)
            args.add(pat)
            if (matchingCodes.isNotEmpty()) {
                matchingCodes.forEach { args.add(it) }
            }
        }

        val whereSql = if (clauses.isEmpty()) "" else "WHERE " + clauses.joinToString(" AND ")
        return whereSql to args
    }

    companion object {
        private const val TAG = "LocalChannelCatalogRepo"
        const val PLAYABLE_CATALOG_SEED_THRESHOLD = 8_500L
        private val USER_CUSTOM_SOURCES = setOf("manual", "m3u", "xtream", "custom")
        private val MANAGED_CATALOG_SOURCES = setOf(
            "starter",
            "iptv_org",
            "official_youtube",
            "iptv_org_bundled",
            "iptv_org_directory",
            "iptv_org_live",
            "iptv_org_public",
            "legacy",
            "firestore_sync"
        )
        private val statsByDao = java.util.WeakHashMap<ChannelDao, LocalCatalogStats>()

        private fun cachedStatsFor(dao: ChannelDao): LocalCatalogStats? =
            synchronized(statsByDao) { statsByDao[dao] }

        private fun cacheStatsFor(dao: ChannelDao, stats: LocalCatalogStats) {
            synchronized(statsByDao) { statsByDao[dao] = stats }
        }

        private fun clearStatsFor(dao: ChannelDao) {
            synchronized(statsByDao) { statsByDao.remove(dao) }
        }
    }
}
