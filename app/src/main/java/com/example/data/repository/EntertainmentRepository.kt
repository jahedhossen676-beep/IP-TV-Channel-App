package com.example.data.repository

import com.example.data.model.ContentAvailabilityStatus
import com.example.data.model.EntertainmentContentType
import com.example.data.model.EntertainmentDomainHelpers
import com.example.data.model.EntertainmentMediaItem
import com.example.data.model.MediaDeleteDependencyReport
import com.example.data.model.MediaEpisode
import com.example.data.model.MediaFilter
import com.example.data.model.MediaPlaybackProgress
import com.example.data.model.MediaReviewStatus
import com.example.data.model.MediaSeason
import com.example.data.model.MediaSortOption
import com.example.data.model.MediaWatchlistItem
import com.example.data.model.PlaybackSourceVerificationResult
import com.example.data.model.RecentlyViewedMedia
import com.example.data.network.VodSourceVerifier
import com.example.data.seed.BundledEntertainmentCatalog
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.DocumentSnapshot.ServerTimestampBehavior
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.tasks.await

data class MediaPageResult(
    val items: List<EntertainmentMediaItem> = emptyList(),
    val lastCursor: DocumentSnapshot? = null,
    val hasMore: Boolean = false
)

interface EntertainmentRepositoryContract {
    suspend fun queryMediaPage(
        contentType: EntertainmentContentType?,
        filter: MediaFilter,
        pageSize: Int = 20,
        lastCursor: DocumentSnapshot? = null
    ): Result<MediaPageResult>

    suspend fun getMediaById(mediaId: String): Result<EntertainmentMediaItem?>
    suspend fun fetchAllMediaForAdmin(limit: Int = 100): Result<List<EntertainmentMediaItem>>
    fun observeNonArchivedMediaFlow(limit: Int = 100): Flow<List<EntertainmentMediaItem>> = flowOf(emptyList())
    suspend fun fetchRelatedMedia(target: EntertainmentMediaItem, maxItems: Int = 10): Result<List<EntertainmentMediaItem>>
    suspend fun saveMediaItem(item: EntertainmentMediaItem, allowDuplicate: Boolean = false): Result<String>
    suspend fun updateReviewStatus(mediaId: String, reviewStatus: MediaReviewStatus, archived: Boolean): Result<Unit>
    suspend fun checkDeleteDependencies(mediaId: String, userId: String?): Result<MediaDeleteDependencyReport>
    suspend fun deleteMediaItem(mediaId: String): Result<Unit>

    suspend fun fetchSeasons(mediaId: String): Result<List<MediaSeason>>
    suspend fun saveSeason(season: MediaSeason): Result<String>
    suspend fun deleteSeason(mediaId: String, seasonId: String): Result<Unit>

    suspend fun fetchEpisodes(mediaId: String, seasonId: String? = null): Result<List<MediaEpisode>>
    suspend fun saveEpisode(episode: MediaEpisode): Result<String>
    suspend fun deleteEpisode(mediaId: String, episodeId: String): Result<Unit>

    fun observeWatchlist(userId: String): Flow<List<MediaWatchlistItem>>
    suspend fun addToWatchlist(userId: String, item: EntertainmentMediaItem): Result<Unit>
    suspend fun removeFromWatchlist(userId: String, mediaId: String): Result<Unit>

    fun observePlaybackProgress(userId: String): Flow<List<MediaPlaybackProgress>>
    suspend fun savePlaybackProgress(userId: String, progress: MediaPlaybackProgress): Result<Unit>
    suspend fun removePlaybackProgress(userId: String, progressId: String): Result<Unit>

    suspend fun removeInvalidMediaSource(mediaId: String): Result<Unit> = Result.success(Unit)
    suspend fun removeInvalidEpisodeSource(mediaId: String, episodeId: String): Result<Unit> = Result.success(Unit)
    suspend fun verifyPlaybackSource(url: String): PlaybackSourceVerificationResult = VodSourceVerifier.verifyUrl(url)

    fun observeRecentlyViewed(userId: String): Flow<List<RecentlyViewedMedia>>
    suspend fun recordRecentlyViewed(userId: String, item: EntertainmentMediaItem): Result<Unit>
    suspend fun clearRecentlyViewed(userId: String): Result<Unit>
}

class FirestoreEntertainmentRepository(
    private val db: FirebaseFirestore
) : EntertainmentRepositoryContract {

    @Volatile
    private var cachedAdminMedia: List<EntertainmentMediaItem>? = null
    @Volatile
    private var cachedAdminMediaAtMs: Long = 0L

    private fun invalidateAdminCache() {
        cachedAdminMedia = null
        cachedAdminMediaAtMs = 0L
    }

    private fun mediaCol() = db.collection(COL_MEDIA_ITEMS)
    private fun seasonsCol(mediaId: String) = mediaCol().document(mediaId).collection(COL_SEASONS)
    private fun episodesCol(mediaId: String) = mediaCol().document(mediaId).collection(COL_EPISODES)
    private fun watchlistCol(userId: String) = db.collection(COL_USERS).document(userId).collection(COL_MEDIA_WATCHLIST)
    private fun progressCol(userId: String) = db.collection(COL_USERS).document(userId).collection(COL_PLAYBACK_PROGRESS)
    private fun recentlyViewedCol(userId: String) = db.collection(COL_USERS).document(userId).collection(COL_RECENTLY_VIEWED)

    private fun requireValidId(id: String, label: String): String {
        val clean = id.trim()
        require(clean.isNotEmpty() && clean.length <= 128 && ID_REGEX.matches(clean)) {
            "Invalid $label ID"
        }
        return clean
    }

    private fun sanitizeId(raw: String): String {
        val cleaned = raw.trim().lowercase().replace(Regex("[^a-z0-9_\\-]"), "_").trim('_').take(100)
        return if (cleaned.isNotEmpty()) cleaned else "item_${System.currentTimeMillis()}"
    }

    private fun DocumentSnapshot.toMediaItem(): EntertainmentMediaItem? {
        val base = toObject(EntertainmentMediaItem::class.java, ServerTimestampBehavior.ESTIMATE) ?: return null
        val backups = (get("backupPlaybackSources") as? List<*>)
            ?.mapNotNull { it as? String }
            ?.map { it.trim() }
            ?.filter { EntertainmentDomainHelpers.isSafePlaybackUrl(it) }
            ?.distinct()
            ?: base.backupPlaybackSources
        return base.copy(
            id = id,
            contentId = base.contentId.ifBlank { id },
            tmdbId = (get("tmdbId") as? Number)?.toLong() ?: base.tmdbId,
            backupPlaybackSources = backups,
            releaseYear = (get("releaseYear") as? Number)?.toInt() ?: base.releaseYear,
            durationMinutes = (get("durationMinutes") as? Number)?.toInt() ?: base.durationMinutes,
            rating = (get("rating") as? Number)?.toDouble() ?: base.rating,
            seasonsCount = (get("seasonsCount") as? Number)?.toInt() ?: base.seasonsCount,
            episodesCount = (get("episodesCount") as? Number)?.toInt() ?: base.episodesCount,
            viewCount = (get("viewCount") as? Number)?.toLong() ?: base.viewCount
        )
    }

    private fun DocumentSnapshot.toSeason(): MediaSeason? {
        val base = toObject(MediaSeason::class.java, ServerTimestampBehavior.ESTIMATE) ?: return null
        return base.copy(
            id = id,
            seasonNumber = (get("seasonNumber") as? Number)?.toInt() ?: base.seasonNumber,
            episodeCount = (get("episodeCount") as? Number)?.toInt() ?: base.episodeCount
        )
    }

    private fun DocumentSnapshot.toEpisode(): MediaEpisode? {
        val base = toObject(MediaEpisode::class.java, ServerTimestampBehavior.ESTIMATE) ?: return null
        val backups = (get("backupPlaybackSources") as? List<*>)
            ?.mapNotNull { it as? String }
            ?.map { it.trim() }
            ?.filter { EntertainmentDomainHelpers.isSafePlaybackUrl(it) }
            ?.distinct()
            ?: base.backupPlaybackSources
        return base.copy(
            id = id,
            backupPlaybackSources = backups,
            seasonNumber = (get("seasonNumber") as? Number)?.toInt() ?: base.seasonNumber,
            episodeNumber = (get("episodeNumber") as? Number)?.toInt() ?: base.episodeNumber,
            durationMinutes = (get("durationMinutes") as? Number)?.toInt() ?: base.durationMinutes
        )
    }

    override suspend fun queryMediaPage(
        contentType: EntertainmentContentType?,
        filter: MediaFilter,
        pageSize: Int,
        lastCursor: DocumentSnapshot?
    ): Result<MediaPageResult> = runCatching {
        if (FirestoreQuotaGuard.isPaused()) {
            if (lastCursor == null) {
                return@runCatching BundledEntertainmentCatalog.query(contentType, filter, pageSize)
            } else {
                throw FirestoreQuotaPausedException()
            }
        }
        val safePageSize = pageSize.coerceIn(1, 50)
        var query: Query = mediaCol()
        if (!filter.includeArchived) {
            query = query.whereEqualTo("archived", false)
        }
        if (contentType != null && contentType != EntertainmentContentType.LIVE_TV) {
            query = query.whereEqualTo("contentType", contentType.value)
        }
        if (filter.country != "ALL" && filter.country.isNotBlank()) {
            query = query.whereEqualTo("country", filter.country)
        }
        if (filter.language != "ALL" && filter.language.isNotBlank()) {
            query = query.whereEqualTo("language", filter.language)
        }
        if (filter.availability != "ALL" && filter.availability.isNotBlank()) {
            query = query.whereEqualTo("availabilityStatus", filter.availability)
        }
        val searchLower = filter.searchQuery.trim().lowercase()
        query = when {
            searchLower.isNotEmpty() -> {
                query
                    .orderBy("titleLower")
                    .startAt(searchLower)
                    .endAt("$searchLower\uf8ff")
            }
            filter.sortOption == MediaSortOption.NEWEST -> query.orderBy("createdAt", Query.Direction.DESCENDING)
            filter.sortOption == MediaSortOption.POPULAR -> query.orderBy("viewCount", Query.Direction.DESCENDING)
            filter.sortOption == MediaSortOption.YEAR_DESC -> query.orderBy("releaseYear", Query.Direction.DESCENDING)
            else -> query.orderBy("titleLower", Query.Direction.ASCENDING)
        }
        if (lastCursor != null) {
            query = query.startAfter(lastCursor)
        }
        val snap = query.limit((safePageSize + 1).toLong()).get().await()
        val docs = snap.documents
        val hasMore = docs.size > safePageSize
        val pageDocs = if (hasMore) docs.take(safePageSize) else docs
        val rawItems = pageDocs.mapNotNull { it.toMediaItem() }
        // Apply fine-grained secondary filters (genre, subCategory, releaseYear, minRating, mediaForm) safely client-side
        val secondaryFiltered = rawItems.filter { item ->
            EntertainmentDomainHelpers.matchesGenre(item, filter.genre) &&
                EntertainmentDomainHelpers.matchesSubCategory(item, filter.subCategory) &&
                (filter.releaseYear <= 0 || item.releaseYear == filter.releaseYear) &&
                (filter.minRating <= 0.0 || item.rating >= filter.minRating) &&
                (filter.mediaForm == "ALL" || item.mediaForm.equals(filter.mediaForm, ignoreCase = true))
        }
        if (lastCursor == null) {
            val bundledPage = BundledEntertainmentCatalog.query(contentType, filter, safePageSize)
            val excludedIds = rawItems.map { it.id }.toSet()
            val merged = (secondaryFiltered + bundledPage.items.filterNot { it.id in excludedIds })
                .distinctBy { it.id }
            MediaPageResult(
                items = merged,
                lastCursor = pageDocs.lastOrNull(),
                hasMore = hasMore
            )
        } else {
            MediaPageResult(
                items = secondaryFiltered,
                lastCursor = pageDocs.lastOrNull(),
                hasMore = hasMore
            )
        }
    }.recover { err ->
        if (err is CancellationException) throw err
        if (FirestoreQuotaGuard.isQuotaExceededError(err)) {
            FirestoreQuotaGuard.tripQuotaPause(err.message.orEmpty(), "list:$COL_MEDIA_ITEMS")
        }
        if (lastCursor == null) {
            BundledEntertainmentCatalog.query(contentType, filter, pageSize)
        } else {
            handleFirestoreError(err, OperationType.LIST, COL_MEDIA_ITEMS)
            throw err
        }
    }

    override suspend fun getMediaById(mediaId: String): Result<EntertainmentMediaItem?> = runCatching {
        val cleanId = requireValidId(mediaId, "media")
        if (FirestoreQuotaGuard.isPaused()) {
            return@runCatching cachedAdminMedia?.firstOrNull { it.id == cleanId }
                ?: BundledEntertainmentCatalog.getMediaById(cleanId)
        }
        val fromDb = mediaCol().document(cleanId).get().await().toMediaItem()
        fromDb ?: BundledEntertainmentCatalog.getMediaById(cleanId)
    }.recover { err ->
        if (err is CancellationException) throw err
        if (FirestoreQuotaGuard.isQuotaExceededError(err)) {
            FirestoreQuotaGuard.tripQuotaPause(err.message.orEmpty(), "get:$COL_MEDIA_ITEMS/$mediaId")
        }
        val bundled = BundledEntertainmentCatalog.getMediaById(mediaId)
        if (bundled != null) {
            bundled
        } else {
            handleFirestoreError(err, OperationType.GET, "$COL_MEDIA_ITEMS/$mediaId")
            throw err
        }
    }

    override suspend fun fetchAllMediaForAdmin(limit: Int): Result<List<EntertainmentMediaItem>> = runCatching {
        val now = System.currentTimeMillis()
        val cached = cachedAdminMedia
        if (cached != null && (now - cachedAdminMediaAtMs) < ADMIN_MEDIA_CACHE_TTL_MS) {
            return@runCatching cached
        }
        if (FirestoreQuotaGuard.isPaused()) {
            return@runCatching cached ?: BundledEntertainmentCatalog.allMedia
        }
        val snap = mediaCol()
            .orderBy("titleLower", Query.Direction.ASCENDING)
            .limit(limit.coerceIn(1, 200).toLong())
            .get()
            .await()
        val fromDb = snap.documents.mapNotNull { it.toMediaItem() }
        val dbIds = fromDb.map { it.id }.toSet()
        val merged = (fromDb + BundledEntertainmentCatalog.allMedia.filterNot { it.id in dbIds }).distinctBy { it.id }
        cachedAdminMedia = merged
        cachedAdminMediaAtMs = System.currentTimeMillis()
        merged
    }.recover { err ->
        if (err is CancellationException) throw err
        if (FirestoreQuotaGuard.isQuotaExceededError(err)) {
            FirestoreQuotaGuard.tripQuotaPause(err.message.orEmpty(), "list:$COL_MEDIA_ITEMS")
        }
        cachedAdminMedia ?: BundledEntertainmentCatalog.allMedia
    }

    override fun observeNonArchivedMediaFlow(limit: Int): Flow<List<EntertainmentMediaItem>> = callbackFlow {
        if (FirestoreQuotaGuard.isPaused()) {
            trySend(cachedAdminMedia ?: BundledEntertainmentCatalog.allMedia)
            close()
            return@callbackFlow
        }
        val registration = mediaCol()
            .whereEqualTo("archived", false)
            .limit(limit.coerceIn(10, 100).toLong())
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    if (FirestoreQuotaGuard.isQuotaExceededError(err)) {
                        FirestoreQuotaGuard.tripQuotaPause(err.message.orEmpty(), "listen:$COL_MEDIA_ITEMS")
                    }
                    trySend(cachedAdminMedia ?: BundledEntertainmentCatalog.allMedia)
                    return@addSnapshotListener
                }
                val fromDb = snap?.documents?.mapNotNull { it.toMediaItem() }.orEmpty()
                val dbIds = fromDb.map { it.id }.toSet()
                val sortedDb = fromDb.sortedByDescending { it.updatedAt?.seconds ?: it.createdAt?.seconds ?: 0L }
                val merged = (sortedDb + BundledEntertainmentCatalog.allMedia.filterNot { it.id in dbIds })
                    .distinctBy { it.id }
                cachedAdminMedia = merged
                cachedAdminMediaAtMs = System.currentTimeMillis()
                trySend(merged)
            }
        awaitClose { registration.remove() }
    }

    override suspend fun fetchRelatedMedia(
        target: EntertainmentMediaItem,
        maxItems: Int
    ): Result<List<EntertainmentMediaItem>> = runCatching {
        val queryField: Pair<String, String>? = when {
            target.genre.isNotBlank() -> "genre" to target.genre
            target.language.isNotBlank() -> "language" to target.language
            target.country.isNotBlank() -> "country" to target.country
            else -> null
        }
        val candidates = if (queryField != null) {
            val snap = mediaCol()
                .whereEqualTo("archived", false)
                .whereEqualTo(queryField.first, queryField.second)
                .limit(25L)
                .get()
                .await()
            snap.documents.mapNotNull { it.toMediaItem() }
        } else emptyList()
        val related = EntertainmentDomainHelpers.computeRelatedMedia(target, candidates, maxItems)
        if (related.isNotEmpty()) related
        else EntertainmentDomainHelpers.computeRelatedMedia(target, BundledEntertainmentCatalog.allMedia, maxItems)
    }.recover { err ->
        if (err is CancellationException) throw err
        EntertainmentDomainHelpers.computeRelatedMedia(target, BundledEntertainmentCatalog.allMedia, maxItems)
    }

    override suspend fun saveMediaItem(item: EntertainmentMediaItem, allowDuplicate: Boolean): Result<String> = runCatching {
        invalidateAdminCache()
        val title = item.displayTitle.ifBlank { item.originalTitle }.trim()
        require(title.isNotEmpty() && title.length <= 160) { "Title is required (max 160 chars)" }
        val cleanType = EntertainmentContentType.fromRaw(item.contentType).value
        require(cleanType != EntertainmentContentType.LIVE_TV.value) { "Use Channels collection for Live TV" }
        val cleanSource = item.authorizedPlaybackSource.trim()
        if (cleanSource.isNotEmpty()) {
            require(EntertainmentDomainHelpers.isSafePlaybackUrl(cleanSource)) {
                "Playback source URL must start with http:// or https://"
            }
            require(EntertainmentDomainHelpers.extractYouTubeVideoId(cleanSource) == null) {
                "YouTube links must be saved in Trailer URL, not Full Movie Playback Source"
            }
        }
        val cleanBackups = item.backupPlaybackSources
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .take(10)
        cleanBackups.forEach { backup ->
            require(EntertainmentDomainHelpers.isSafePlaybackUrl(backup)) {
                "Backup source URL must start with http:// or https://"
            }
            require(EntertainmentDomainHelpers.extractYouTubeVideoId(backup) == null) {
                "Backup playback sources cannot be YouTube trailer URLs"
            }
        }
        val dupKey = EntertainmentDomainHelpers.buildDuplicateKey(cleanType, title, item.releaseYear)
        val isNew = item.id.isBlank()
        val docId = if (isNew) {
            sanitizeId("${cleanType}_${title}_${item.releaseYear.takeIf { it > 0 } ?: System.currentTimeMillis() % 100000}")
        } else {
            requireValidId(item.id, "media")
        }

        if (isNew && !allowDuplicate && dupKey.isNotBlank()) {
            val dupSnap = mediaCol()
                .whereEqualTo("duplicateKey", dupKey)
                .limit(1L)
                .get()
                .await()
            if (!dupSnap.isEmpty) {
                error("Duplicate content already exists: ${dupSnap.documents.first().getString("displayTitle") ?: title}")
            }
        }

        val effectiveAvailability = EntertainmentDomainHelpers.computeAvailability(
            item.copy(
                contentType = cleanType,
                authorizedPlaybackSource = cleanSource,
                backupPlaybackSources = cleanBackups
            )
        ).value

        val payload = hashMapOf<String, Any>(
            "contentId" to docId,
            "tmdbId" to item.tmdbId.coerceAtLeast(0L),
            "originalTitle" to item.originalTitle.ifBlank { title }.trim().take(160),
            "displayTitle" to title,
            "titleLower" to EntertainmentDomainHelpers.normalizeTitleLower(title),
            "contentType" to cleanType,
            "mediaForm" to if (cleanType == EntertainmentContentType.SERIES.value || cleanType == EntertainmentContentType.WEB_SERIES.value || item.mediaForm == "episodic") "episodic" else "standalone",
            "subCategory" to item.subCategory.trim().take(60),
            "country" to item.country.trim().take(80),
            "language" to item.language.trim().take(60),
            "releaseYear" to item.releaseYear.coerceIn(0, 2100),
            "genre" to item.genre.trim().take(80),
            "durationMinutes" to item.durationMinutes.coerceIn(0, 1200),
            "posterUrl" to item.posterUrl.trim().take(1000),
            "backdropUrl" to item.backdropUrl.trim().take(1000),
            "description" to item.description.trim().take(2000),
            "cast" to item.cast.map { it.trim().take(80) }.filter { it.isNotEmpty() }.take(30),
            "director" to item.director.trim().take(120),
            "rating" to item.rating.coerceIn(0.0, 10.0),
            "trailerUrl" to item.trailerUrl.trim().take(1000),
            "availableAudioTracks" to item.availableAudioTracks.map { it.trim().take(60) }.filter { it.isNotEmpty() }.take(20),
            "availableSubtitles" to item.availableSubtitles.map { it.trim().take(60) }.filter { it.isNotEmpty() }.take(20),
            "availableResolutions" to item.availableResolutions.map { it.trim().take(40) }.filter { it.isNotEmpty() }.take(10),
            "providerId" to item.providerId.trim().take(80),
            "downloadAllowed" to item.downloadAllowed,
            "drmProtected" to item.drmProtected,
            "drmScheme" to item.drmScheme.trim().take(60),
            "seasonsCount" to item.seasonsCount.coerceAtLeast(0),
            "episodesCount" to item.episodesCount.coerceAtLeast(0),
            "availabilityStatus" to effectiveAvailability,
            "reviewStatus" to MediaReviewStatus.fromRaw(item.reviewStatus).value,
            "archived" to item.archived,
            "duplicateKey" to dupKey,
            "authorizedPlaybackSource" to cleanSource.take(1000),
            "backupPlaybackSources" to cleanBackups.map { it.take(1000) },
            "metadataSource" to item.metadataSource.ifBlank { "admin_curated" }.take(60),
            "featured" to item.featured,
            "popular" to item.popular,
            "trending" to item.trending,
            "viewCount" to item.viewCount.coerceAtLeast(0L),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (isNew) {
            payload["createdAt"] = FieldValue.serverTimestamp()
            mediaCol().document(docId).set(payload).await()
        } else {
            val docRef = mediaCol().document(docId)
            val existsInCloud = docRef.get().await().exists()
            if (existsInCloud) {
                docRef.update(payload).await()
            } else {
                payload["createdAt"] = FieldValue.serverTimestamp()
                docRef.set(payload).await()
            }
        }
        docId
    }.onFailure { err ->
        if (err is CancellationException) throw err
        handleFirestoreError(err, OperationType.WRITE, "$COL_MEDIA_ITEMS/${item.id}")
    }

    override suspend fun updateReviewStatus(
        mediaId: String,
        reviewStatus: MediaReviewStatus,
        archived: Boolean
    ): Result<Unit> = runCatching {
        val cleanId = requireValidId(mediaId, "media")
        val updates = mapOf<String, Any>(
            "reviewStatus" to reviewStatus.value,
            "archived" to archived,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        mediaCol().document(cleanId).update(updates).await()
        invalidateAdminCache()
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
        handleFirestoreError(err, OperationType.UPDATE, "$COL_MEDIA_ITEMS/$mediaId")
    }

    override suspend fun checkDeleteDependencies(
        mediaId: String,
        userId: String?
    ): Result<MediaDeleteDependencyReport> = runCatching {
        val cleanId = requireValidId(mediaId, "media")
        val mediaDoc = mediaCol().document(cleanId).get().await()
        val title = mediaDoc.getString("displayTitle").orEmpty().ifBlank { cleanId }
        val seasonsCount = seasonsCol(cleanId).limit(100L).get().await().size()
        val episodesCount = episodesCol(cleanId).limit(200L).get().await().size()
        var inWatchlist = false
        var hasProgress = false
        if (!userId.isNullOrBlank()) {
            inWatchlist = watchlistCol(userId).document(cleanId).get().await().exists()
            hasProgress = !progressCol(userId).whereEqualTo("mediaId", cleanId).limit(1L).get().await().isEmpty
        }
        MediaDeleteDependencyReport(
            mediaId = cleanId,
            title = title,
            seasonsCount = seasonsCount,
            episodesCount = episodesCount,
            inCurrentWatchlist = inWatchlist,
            hasPlaybackProgress = hasProgress
        )
    }.onFailure { err ->
        if (err is CancellationException) throw err
        handleFirestoreError(err, OperationType.GET, "$COL_MEDIA_ITEMS/$mediaId")
    }

    override suspend fun deleteMediaItem(mediaId: String): Result<Unit> = runCatching {
        val cleanId = requireValidId(mediaId, "media")
        // Delete child episodes & seasons cleanly first (batch <= 450 ops)
        val episodesSnap = episodesCol(cleanId).limit(400L).get().await()
        val seasonsSnap = seasonsCol(cleanId).limit(100L).get().await()
        val batch = db.batch()
        episodesSnap.documents.forEach { batch.delete(it.reference) }
        seasonsSnap.documents.forEach { batch.delete(it.reference) }
        batch.delete(mediaCol().document(cleanId))
        batch.commit().await()
        invalidateAdminCache()
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
        handleFirestoreError(err, OperationType.DELETE, "$COL_MEDIA_ITEMS/$mediaId")
    }

    override suspend fun fetchSeasons(mediaId: String): Result<List<MediaSeason>> = runCatching {
        val cleanId = requireValidId(mediaId, "media")
        val docs = seasonsCol(cleanId)
            .orderBy("seasonNumber", Query.Direction.ASCENDING)
            .limit(100L)
            .get()
            .await()
            .documents
            .mapNotNull { it.toSeason() }
        if (docs.isNotEmpty()) docs else BundledEntertainmentCatalog.getSeasons(cleanId)
    }.recover { err ->
        if (err is CancellationException) throw err
        val bundled = BundledEntertainmentCatalog.getSeasons(mediaId)
        if (bundled.isNotEmpty()) {
            bundled
        } else {
            handleFirestoreError(err, OperationType.LIST, "$COL_MEDIA_ITEMS/$mediaId/$COL_SEASONS")
            throw err
        }
    }

    override suspend fun saveSeason(season: MediaSeason): Result<String> = runCatching {
        val mediaId = requireValidId(season.seriesContentId, "series")
        val isNew = season.id.isBlank()
        val seasonId = if (isNew) "s${season.seasonNumber.coerceAtLeast(1)}" else requireValidId(season.id, "season")
        val payload = hashMapOf<String, Any>(
            "seriesContentId" to mediaId,
            "seasonNumber" to season.seasonNumber.coerceIn(1, 200),
            "title" to season.title.ifBlank { "Season ${season.seasonNumber}" }.trim().take(120),
            "description" to season.description.trim().take(1000),
            "posterUrl" to season.posterUrl.trim().take(1000),
            "episodeCount" to season.episodeCount.coerceAtLeast(0),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (isNew) {
            payload["createdAt"] = FieldValue.serverTimestamp()
            seasonsCol(mediaId).document(seasonId).set(payload).await()
        } else {
            seasonsCol(mediaId).document(seasonId).update(payload).await()
        }
        val totalSeasons = seasonsCol(mediaId).get().await().size()
        mediaCol().document(mediaId).update(
            mapOf("seasonsCount" to totalSeasons, "updatedAt" to FieldValue.serverTimestamp())
        ).await()
        invalidateAdminCache()
        seasonId
    }.onFailure { err ->
        if (err is CancellationException) throw err
        handleFirestoreError(err, OperationType.WRITE, "$COL_MEDIA_ITEMS/${season.seriesContentId}/$COL_SEASONS")
    }

    override suspend fun deleteSeason(mediaId: String, seasonId: String): Result<Unit> = runCatching {
        val cleanMediaId = requireValidId(mediaId, "media")
        val cleanSeasonId = requireValidId(seasonId, "season")
        val eps = episodesCol(cleanMediaId).whereEqualTo("seasonId", cleanSeasonId).limit(300L).get().await()
        val batch = db.batch()
        eps.documents.forEach { batch.delete(it.reference) }
        batch.delete(seasonsCol(cleanMediaId).document(cleanSeasonId))
        batch.commit().await()
        val totalSeasons = seasonsCol(cleanMediaId).get().await().size()
        val totalEpisodes = episodesCol(cleanMediaId).get().await().size()
        mediaCol().document(cleanMediaId).update(
            mapOf(
                "seasonsCount" to totalSeasons,
                "episodesCount" to totalEpisodes,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        invalidateAdminCache()
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
        handleFirestoreError(err, OperationType.DELETE, "$COL_MEDIA_ITEMS/$mediaId/$COL_SEASONS/$seasonId")
    }

    override suspend fun fetchEpisodes(mediaId: String, seasonId: String?): Result<List<MediaEpisode>> = runCatching {
        val cleanId = requireValidId(mediaId, "media")
        val snap = if (!seasonId.isNullOrBlank()) {
            episodesCol(cleanId)
                .whereEqualTo("seasonId", seasonId)
                .orderBy("episodeNumber", Query.Direction.ASCENDING)
                .limit(200L)
                .get()
                .await()
        } else {
            episodesCol(cleanId)
                .orderBy("seasonNumber", Query.Direction.ASCENDING)
                .orderBy("episodeNumber", Query.Direction.ASCENDING)
                .limit(300L)
                .get()
                .await()
        }
        val list = snap.documents.mapNotNull { it.toEpisode() }
        if (list.isNotEmpty()) list else BundledEntertainmentCatalog.getEpisodes(cleanId, seasonId)
    }.recover { err ->
        if (err is CancellationException) throw err
        val bundled = BundledEntertainmentCatalog.getEpisodes(mediaId, seasonId)
        if (bundled.isNotEmpty()) {
            bundled
        } else {
            handleFirestoreError(err, OperationType.LIST, "$COL_MEDIA_ITEMS/$mediaId/$COL_EPISODES")
            throw err
        }
    }

    override suspend fun saveEpisode(episode: MediaEpisode): Result<String> = runCatching {
        val mediaId = requireValidId(episode.seriesContentId, "series")
        val seasonId = episode.seasonId.ifBlank { "s${episode.seasonNumber.coerceAtLeast(1)}" }
        val cleanUrl = episode.playbackUrl.trim()
        if (cleanUrl.isNotEmpty()) {
            require(EntertainmentDomainHelpers.isSafePlaybackUrl(cleanUrl)) {
                "Episode playback URL must start with http:// or https://"
            }
            require(EntertainmentDomainHelpers.extractYouTubeVideoId(cleanUrl) == null) {
                "YouTube links cannot be attached as Full Episode playback URLs"
            }
        }
        val cleanBackups = episode.backupPlaybackSources
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .take(10)
        cleanBackups.forEach { backup ->
            require(EntertainmentDomainHelpers.isSafePlaybackUrl(backup)) {
                "Backup episode URL must start with http:// or https://"
            }
            require(EntertainmentDomainHelpers.extractYouTubeVideoId(backup) == null) {
                "Backup episode URLs cannot be YouTube trailer links"
            }
        }
        val isNew = episode.id.isBlank()
        val epId = if (isNew) {
            "s${episode.seasonNumber.coerceAtLeast(1)}_e${episode.episodeNumber.coerceAtLeast(1)}"
        } else {
            requireValidId(episode.id, "episode")
        }
        val availability = EntertainmentDomainHelpers.computeEpisodeAvailability(
            episode.copy(playbackUrl = cleanUrl, backupPlaybackSources = cleanBackups)
        ).value
        val payload = hashMapOf<String, Any>(
            "seriesContentId" to mediaId,
            "seasonId" to seasonId,
            "seasonNumber" to episode.seasonNumber.coerceIn(1, 200),
            "episodeNumber" to episode.episodeNumber.coerceIn(1, 2000),
            "episodeTitle" to episode.episodeTitle.ifBlank { "Episode ${episode.episodeNumber}" }.trim().take(160),
            "thumbnailUrl" to episode.thumbnailUrl.trim().take(1000),
            "durationMinutes" to episode.durationMinutes.coerceIn(0, 600),
            "description" to episode.description.trim().take(1000),
            "playbackUrl" to cleanUrl.take(1000),
            "backupPlaybackSources" to cleanBackups.map { it.take(1000) },
            "availabilityStatus" to availability,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        val epRef = episodesCol(mediaId).document(epId)
        val existsInCloud = if (isNew) false else epRef.get().await().exists()
        if (existsInCloud) {
            epRef.update(payload).await()
        } else {
            payload["createdAt"] = FieldValue.serverTimestamp()
            epRef.set(payload).await()
        }
        val seasonEpCount = episodesCol(mediaId).whereEqualTo("seasonId", seasonId).get().await().size()
        runCatching {
            seasonsCol(mediaId).document(seasonId).update(
                mapOf("episodeCount" to seasonEpCount, "updatedAt" to FieldValue.serverTimestamp())
            ).await()
        }
        val allEpisodesSnap = episodesCol(mediaId).get().await()
        val totalEpisodes = allEpisodesSnap.size()
        val hasPlayableEpisode = allEpisodesSnap.documents.any { doc ->
            val pUrl = doc.getString("playbackUrl")
            val bUrls = (doc.get("backupPlaybackSources") as? List<*>)?.mapNotNull { it as? String }.orEmpty()
            (EntertainmentDomainHelpers.isSafePlaybackUrl(pUrl) || bUrls.any { EntertainmentDomainHelpers.isSafePlaybackUrl(it) }) &&
                doc.getString("availabilityStatus") == ContentAvailabilityStatus.AVAILABLE.value
        }
        val mediaAvailability = if (hasPlayableEpisode) {
            ContentAvailabilityStatus.AVAILABLE.value
        } else {
            ContentAvailabilityStatus.SOURCE_MISSING.value
        }
        runCatching {
            mediaCol().document(mediaId).update(
                mapOf(
                    "episodesCount" to totalEpisodes,
                    "availabilityStatus" to mediaAvailability,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
        invalidateAdminCache()
        epId
    }.onFailure { err ->
        if (err is CancellationException) throw err
        handleFirestoreError(err, OperationType.WRITE, "$COL_MEDIA_ITEMS/${episode.seriesContentId}/$COL_EPISODES")
    }

    override suspend fun deleteEpisode(mediaId: String, episodeId: String): Result<Unit> = runCatching {
        val cleanMediaId = requireValidId(mediaId, "media")
        val cleanEpId = requireValidId(episodeId, "episode")
        val epDoc = episodesCol(cleanMediaId).document(cleanEpId).get().await()
        val seasonId = epDoc.getString("seasonId").orEmpty()
        episodesCol(cleanMediaId).document(cleanEpId).delete().await()
        if (seasonId.isNotBlank()) {
            val sCount = episodesCol(cleanMediaId).whereEqualTo("seasonId", seasonId).get().await().size()
            runCatching {
                seasonsCol(cleanMediaId).document(seasonId).update(
                    mapOf("episodeCount" to sCount, "updatedAt" to FieldValue.serverTimestamp())
                ).await()
            }
        }
        val totalEpisodes = episodesCol(cleanMediaId).get().await().size()
        mediaCol().document(cleanMediaId).update(
            mapOf(
                "episodesCount" to totalEpisodes,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        invalidateAdminCache()
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
        handleFirestoreError(err, OperationType.DELETE, "$COL_MEDIA_ITEMS/$mediaId/$COL_EPISODES/$episodeId")
    }

    override suspend fun removeInvalidMediaSource(mediaId: String): Result<Unit> = runCatching {
        val cleanId = requireValidId(mediaId, "media")
        mediaCol().document(cleanId).update(
            mapOf(
                "authorizedPlaybackSource" to "",
                "backupPlaybackSources" to emptyList<String>(),
                "availabilityStatus" to ContentAvailabilityStatus.SOURCE_MISSING.value,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        invalidateAdminCache()
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
        handleFirestoreError(err, OperationType.UPDATE, "$COL_MEDIA_ITEMS/$mediaId")
    }

    override suspend fun removeInvalidEpisodeSource(mediaId: String, episodeId: String): Result<Unit> = runCatching {
        val cleanMediaId = requireValidId(mediaId, "media")
        val cleanEpId = requireValidId(episodeId, "episode")
        episodesCol(cleanMediaId).document(cleanEpId).update(
            mapOf(
                "playbackUrl" to "",
                "backupPlaybackSources" to emptyList<String>(),
                "availabilityStatus" to ContentAvailabilityStatus.SOURCE_MISSING.value,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        val allEpisodesSnap = episodesCol(cleanMediaId).get().await()
        val hasAnyPlayable = allEpisodesSnap.documents.any { doc ->
            val pUrl = doc.getString("playbackUrl")
            val bUrls = (doc.get("backupPlaybackSources") as? List<*>)?.mapNotNull { it as? String }.orEmpty()
            (EntertainmentDomainHelpers.isSafePlaybackUrl(pUrl) || bUrls.any { EntertainmentDomainHelpers.isSafePlaybackUrl(it) }) &&
                doc.getString("availabilityStatus") == ContentAvailabilityStatus.AVAILABLE.value
        }
        runCatching {
            mediaCol().document(cleanMediaId).update(
                mapOf(
                    "availabilityStatus" to if (hasAnyPlayable) ContentAvailabilityStatus.AVAILABLE.value else ContentAvailabilityStatus.SOURCE_MISSING.value,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
        invalidateAdminCache()
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
        handleFirestoreError(err, OperationType.UPDATE, "$COL_MEDIA_ITEMS/$mediaId/$COL_EPISODES/$episodeId")
    }

    override suspend fun verifyPlaybackSource(url: String): PlaybackSourceVerificationResult =
        VodSourceVerifier.verifyUrl(url)

    override fun observeWatchlist(userId: String): Flow<List<MediaWatchlistItem>> {
        if (userId.isBlank()) return flowOf(emptyList())
        return callbackFlow {
            val registration = watchlistCol(userId)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(200L)
                .addSnapshotListener { snap, err ->
                    if (err != null) {
                        close(err)
                        return@addSnapshotListener
                    }
                    val list = snap?.documents?.mapNotNull { doc ->
                        val item = doc.toObject(MediaWatchlistItem::class.java, ServerTimestampBehavior.ESTIMATE)
                        item?.copy(
                            id = doc.id,
                            mediaId = item.mediaId.ifBlank { doc.id },
                            releaseYear = (doc.get("releaseYear") as? Number)?.toInt() ?: item.releaseYear
                        )
                    }.orEmpty()
                    trySend(list)
                }
            awaitClose { registration.remove() }
        }
    }

    override suspend fun addToWatchlist(userId: String, item: EntertainmentMediaItem): Result<Unit> = runCatching {
        val cleanUid = requireValidId(userId, "user")
        val mediaId = requireValidId(item.id, "media")
        val payload = hashMapOf<String, Any>(
            "mediaId" to mediaId,
            "contentType" to EntertainmentContentType.fromRaw(item.contentType).value,
            "title" to item.displayTitle.ifBlank { item.originalTitle }.trim().take(160),
            "posterUrl" to item.posterUrl.trim().take(1000),
            "country" to item.country.trim().take(80),
            "language" to item.language.trim().take(60),
            "genre" to item.genre.trim().take(80),
            "releaseYear" to item.releaseYear.coerceIn(0, 2100),
            "availabilityStatus" to EntertainmentDomainHelpers.computeAvailability(item).value,
            "createdAt" to FieldValue.serverTimestamp()
        )
        watchlistCol(cleanUid).document(mediaId).set(payload).await()
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
        handleFirestoreError(err, OperationType.CREATE, "$COL_USERS/$userId/$COL_MEDIA_WATCHLIST/${item.id}")
    }

    override suspend fun removeFromWatchlist(userId: String, mediaId: String): Result<Unit> = runCatching {
        val cleanUid = requireValidId(userId, "user")
        val cleanMediaId = requireValidId(mediaId, "media")
        watchlistCol(cleanUid).document(cleanMediaId).delete().await()
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
        handleFirestoreError(err, OperationType.DELETE, "$COL_USERS/$userId/$COL_MEDIA_WATCHLIST/$mediaId")
    }

    override fun observePlaybackProgress(userId: String): Flow<List<MediaPlaybackProgress>> {
        if (userId.isBlank()) return flowOf(emptyList())
        return callbackFlow {
            val registration = progressCol(userId)
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .limit(50L)
                .addSnapshotListener { snap, err ->
                    if (err != null) {
                        close(err)
                        return@addSnapshotListener
                    }
                    val list = snap?.documents?.mapNotNull { doc ->
                        val item = doc.toObject(MediaPlaybackProgress::class.java, ServerTimestampBehavior.ESTIMATE)
                        item?.copy(
                            id = doc.id,
                            progressId = item.progressId.ifBlank { doc.id },
                            seasonNumber = (doc.get("seasonNumber") as? Number)?.toInt() ?: item.seasonNumber,
                            episodeNumber = (doc.get("episodeNumber") as? Number)?.toInt() ?: item.episodeNumber,
                            positionMs = (doc.get("positionMs") as? Number)?.toLong() ?: item.positionMs,
                            durationMs = (doc.get("durationMs") as? Number)?.toLong() ?: item.durationMs
                        )
                    }.orEmpty()
                    trySend(list)
                }
            awaitClose { registration.remove() }
        }
    }

    override suspend fun savePlaybackProgress(
        userId: String,
        progress: MediaPlaybackProgress
    ): Result<Unit> = runCatching {
        val cleanUid = requireValidId(userId, "user")
        val mediaId = requireValidId(progress.mediaId, "media")
        val progId = progress.progressId.ifBlank {
            if (progress.episodeId.isNotBlank()) "${mediaId}__${progress.episodeId}".take(128) else mediaId
        }
        val cleanProgId = requireValidId(progId, "progress")
        val payload = hashMapOf<String, Any>(
            "progressId" to cleanProgId,
            "mediaId" to mediaId,
            "contentType" to EntertainmentContentType.fromRaw(progress.contentType).value,
            "episodeId" to progress.episodeId.trim().take(128),
            "seasonNumber" to progress.seasonNumber.coerceAtLeast(0),
            "episodeNumber" to progress.episodeNumber.coerceAtLeast(0),
            "title" to progress.title.trim().take(160),
            "episodeTitle" to progress.episodeTitle.trim().take(160),
            "posterUrl" to progress.posterUrl.trim().take(1000),
            "playbackUrl" to progress.playbackUrl.trim().take(1000),
            "positionMs" to progress.positionMs.coerceAtLeast(0L),
            "durationMs" to progress.durationMs.coerceAtLeast(0L),
            "completed" to progress.completed,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        progressCol(cleanUid).document(cleanProgId).set(payload).await()
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
        handleFirestoreError(err, OperationType.WRITE, "$COL_USERS/$userId/$COL_PLAYBACK_PROGRESS/${progress.mediaId}")
    }

    override suspend fun removePlaybackProgress(userId: String, progressId: String): Result<Unit> = runCatching {
        val cleanUid = requireValidId(userId, "user")
        val cleanId = requireValidId(progressId, "progress")
        progressCol(cleanUid).document(cleanId).delete().await()
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
        handleFirestoreError(err, OperationType.DELETE, "$COL_USERS/$userId/$COL_PLAYBACK_PROGRESS/$progressId")
    }

    override fun observeRecentlyViewed(userId: String): Flow<List<RecentlyViewedMedia>> {
        if (userId.isBlank()) return flowOf(emptyList())
        return callbackFlow {
            val registration = recentlyViewedCol(userId)
                .orderBy("viewedAt", Query.Direction.DESCENDING)
                .limit(50L)
                .addSnapshotListener { snap, err ->
                    if (err != null) {
                        close(err)
                        return@addSnapshotListener
                    }
                    val list = snap?.documents?.mapNotNull { doc ->
                        val item = doc.toObject(RecentlyViewedMedia::class.java, ServerTimestampBehavior.ESTIMATE)
                        item?.copy(
                            id = doc.id,
                            mediaId = item.mediaId.ifBlank { doc.id },
                            releaseYear = (doc.get("releaseYear") as? Number)?.toInt() ?: item.releaseYear
                        )
                    }.orEmpty()
                    trySend(list)
                }
            awaitClose { registration.remove() }
        }
    }

    override suspend fun recordRecentlyViewed(userId: String, item: EntertainmentMediaItem): Result<Unit> = runCatching {
        val cleanUid = requireValidId(userId, "user")
        val mediaId = requireValidId(item.id, "media")
        val payload = hashMapOf<String, Any>(
            "mediaId" to mediaId,
            "contentType" to EntertainmentContentType.fromRaw(item.contentType).value,
            "title" to item.displayTitle.ifBlank { item.originalTitle }.trim().take(160),
            "posterUrl" to item.posterUrl.trim().take(1000),
            "country" to item.country.trim().take(80),
            "language" to item.language.trim().take(60),
            "genre" to item.genre.trim().take(80),
            "releaseYear" to item.releaseYear.coerceIn(0, 2100),
            "viewedAt" to FieldValue.serverTimestamp()
        )
        recentlyViewedCol(cleanUid).document(mediaId).set(payload).await()
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
        handleFirestoreError(err, OperationType.WRITE, "$COL_USERS/$userId/$COL_RECENTLY_VIEWED/${item.id}")
    }

    override suspend fun clearRecentlyViewed(userId: String): Result<Unit> = runCatching {
        val cleanUid = requireValidId(userId, "user")
        val snap = recentlyViewedCol(cleanUid).limit(200L).get().await()
        val batch = db.batch()
        snap.documents.forEach { batch.delete(it.reference) }
        batch.commit().await()
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
        handleFirestoreError(err, OperationType.DELETE, "$COL_USERS/$userId/$COL_RECENTLY_VIEWED")
    }

    companion object {
        const val COL_MEDIA_ITEMS = "mediaItems"
        const val COL_SEASONS = "seasons"
        const val COL_EPISODES = "episodes"
        const val COL_USERS = "users"
        const val COL_MEDIA_WATCHLIST = "mediaWatchlist"
        const val COL_PLAYBACK_PROGRESS = "playbackProgress"
        const val COL_RECENTLY_VIEWED = "recentlyViewed"
        const val ADMIN_MEDIA_CACHE_TTL_MS = 5L * 60L * 1000L
        private val ID_REGEX = Regex("^[a-zA-Z0-9_\\-]+$")
    }
}
