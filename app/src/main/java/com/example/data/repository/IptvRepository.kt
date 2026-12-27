package com.example.data.repository

import android.content.Context
import android.util.Log
import com.example.R
import com.example.data.model.ActivityAction
import com.example.data.model.ActivityLog
import com.example.data.model.AdminRecord
import com.example.data.model.BlockedEmailRecord
import com.example.data.model.BulkImportReport
import com.example.data.model.CatalogMetrics
import com.example.data.model.Category
import com.example.data.model.Channel
import com.example.data.model.ChannelStatus
import com.example.data.model.Country
import com.example.data.model.DuplicateGroup
import com.example.data.model.FavoriteChannel
import com.example.data.model.UserProfile
import com.example.data.model.WatchHistoryEntry
import com.example.data.network.BulkCatalogParser
import com.example.data.network.StreamHealthCheckResult
import com.example.data.seed.CatalogSeeder
import com.example.data.seed.WorldCountriesCatalog
import java.security.MessageDigest
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.AggregateSource
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldPath
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

data class ChannelPage(
    val items: List<Channel>,
    val lastCursor: DocumentSnapshot?,
    val hasMore: Boolean
)

class IptvRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    companion object {
        const val BOOTSTRAP_ADMIN_EMAIL = "jahedhossen676@gmail.com"
        private const val BATCH_CHUNK_SIZE = 400
        private const val ID_LOOKUP_CHUNK_SIZE = 30
        const val DEFAULT_REALTIME_WINDOW = 250L
        const val METRICS_CACHE_TTL_MS = 10L * 60L * 1000L
        private val EMAIL_REGEX = Regex("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")

        @Volatile
        private var cachedMetrics: CatalogMetrics? = null
        @Volatile
        private var cachedMetricsAtMs: Long = 0L

        fun invalidateMetricsCache() {
            cachedMetrics = null
            cachedMetricsAtMs = 0L
        }

        fun normalizeEmailLower(raw: String): String = raw.trim().lowercase()

        fun isValidEmailFormat(raw: String): Boolean {
            val clean = normalizeEmailLower(raw)
            return clean.length in 3..160 && EMAIL_REGEX.matches(clean)
        }

        fun blockedEmailDocId(rawEmail: String): String {
            val clean = normalizeEmailLower(rawEmail)
            if (clean.isEmpty()) return ""
            val digest = MessageDigest.getInstance("SHA-256").digest(clean.toByteArray(Charsets.UTF_8))
            return digest.joinToString("") { "%02x".format(it) }
        }

        fun isVerifiedBootstrapEmail(email: String, isEmailVerified: Boolean): Boolean =
            isEmailVerified && normalizeEmailLower(email) == BOOTSTRAP_ADMIN_EMAIL.lowercase()

        /**
         * Resolves Google Sign-In providerData email as well as top-level FirebaseUser.email
         * so verified bootstrap admin is recognized immediately on cold start without waiting
         * for Firestore round-trips.
         */
        fun isVerifiedBootstrapAdmin(user: FirebaseUser): Boolean =
            isVerifiedBootstrapEmail(
                email = user.resolveEmailAddress(),
                isEmailVerified = user.isEmailVerified
            )

        const val ADMIN_CACHE_OFFLINE_TTL_MS = 24L * 60L * 60L * 1000L

        fun isAdminCacheFresh(
            verifiedAtMs: Long,
            nowMs: Long = System.currentTimeMillis()
        ): Boolean {
            if (verifiedAtMs <= 0L || verifiedAtMs > nowMs + 60_000L) return false
            return (nowMs - verifiedAtMs) <= ADMIN_CACHE_OFFLINE_TTL_MS
        }

        /**
         * Single-source-of-truth startup admin role resolver.
         * Returns Pair(isAdmin, shouldClearCachedUid).
         * Non-bootstrap cached admin status expires after [ADMIN_CACHE_OFFLINE_TTL_MS]
         * so offline/timeout/quota pauses can never grant permanent access without server confirmation.
         */
        fun resolveAdminDecision(
            isBootstrapAdmin: Boolean,
            matchesCachedUid: Boolean,
            serverResult: Boolean?,
            isCacheFresh: Boolean = true
        ): Pair<Boolean, Boolean> {
            if (isBootstrapAdmin) return true to false
            return when (serverResult) {
                true -> true to false
                false -> false to matchesCachedUid
                null -> (matchesCachedUid && isCacheFresh) to (matchesCachedUid && !isCacheFresh)
            }
        }
    }

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    // --- Public Catalog Streams (Bounded for 500,000+ record safety; matches firestore.rules) ---

    fun observePublicChannels(limitCount: Long = DEFAULT_REALTIME_WINDOW): Flow<List<Channel>> = flow {
        val uid = requireUserId()
        if (FirestoreQuotaGuard.isPaused()) {
            emit(emptyList())
            return@flow
        }
        emitAll(
            db.collection("channels")
                .whereIn(
                    "status",
                    listOf(
                        ChannelStatus.ACTIVE.value,
                        ChannelStatus.PENDING_STREAM.value,
                        ChannelStatus.BROKEN.value,
                        ChannelStatus.AUTH_REQUIRED.value
                    )
                )
                .limit(limitCount.coerceIn(1L, 5000L))
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(Channel::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error -> logFlowError(error, OperationType.LIST, "channels", uid) }
        )
    }

    fun observeActiveCountries(): Flow<List<Country>> = flow {
        val uid = requireUserId()
        if (FirestoreQuotaGuard.isPaused()) {
            emit(emptyList())
            return@flow
        }
        emitAll(
            db.collection("countries")
                .whereEqualTo("status", "active")
                .limit(300L)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(Country::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.displayOrder }
                }
                .catch { error -> logFlowError(error, OperationType.LIST, "countries", uid) }
        )
    }

    fun observeActiveCategories(): Flow<List<Category>> = flow {
        val uid = requireUserId()
        if (FirestoreQuotaGuard.isPaused()) {
            emit(emptyList())
            return@flow
        }
        emitAll(
            db.collection("categories")
                .whereEqualTo("status", "active")
                .limit(100L)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(Category::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.displayOrder }
                }
                .catch { error -> logFlowError(error, OperationType.LIST, "categories", uid) }
        )
    }

    // --- Scalable Server Aggregations & Cursor Pagination (500,000+ records) ---

    suspend fun fetchCatalogMetrics(forceRefresh: Boolean = false): CatalogMetrics {
        val now = System.currentTimeMillis()
        val cached = cachedMetrics
        if (!forceRefresh && cached != null && (now - cachedMetricsAtMs) < METRICS_CACHE_TTL_MS) {
            return cached
        }
        if (FirestoreQuotaGuard.isPaused()) {
            return cached ?: CatalogMetrics(fromServerAggregation = false)
        }
        return try {
            requireUserId()
            val channelsCol = db.collection("channels")
            val total = channelsCol.count().get(AggregateSource.SERVER).await().count
            val active = channelsCol.whereEqualTo("status", ChannelStatus.ACTIVE.value)
                .count().get(AggregateSource.SERVER).await().count
            val pending = channelsCol.whereEqualTo("status", ChannelStatus.PENDING_STREAM.value)
                .count().get(AggregateSource.SERVER).await().count
            val broken = channelsCol.whereEqualTo("status", ChannelStatus.BROKEN.value)
                .count().get(AggregateSource.SERVER).await().count
            val authRequired = channelsCol.whereEqualTo("status", ChannelStatus.AUTH_REQUIRED.value)
                .count().get(AggregateSource.SERVER).await().count
            val invalidUrl = channelsCol.whereEqualTo("status", ChannelStatus.INVALID_URL.value)
                .count().get(AggregateSource.SERVER).await().count
            val disabled = channelsCol.whereEqualTo("status", ChannelStatus.DISABLED.value)
                .count().get(AggregateSource.SERVER).await().count
            val countriesCount = db.collection("countries").count().get(AggregateSource.SERVER).await().count
            val categoriesCount = db.collection("categories").count().get(AggregateSource.SERVER).await().count
            val verifiedStrict = runCatching {
                channelsCol
                    .whereEqualTo("status", ChannelStatus.ACTIVE.value)
                    .whereEqualTo("streamVerified", true)
                    .count().get(AggregateSource.SERVER).await().count
            }.getOrDefault(0L)
            val metadataOnly = runCatching {
                channelsCol
                    .whereEqualTo("healthStatus", "metadata_only")
                    .count().get(AggregateSource.SERVER).await().count
            }.getOrDefault(0L)
            FirestoreQuotaGuard.recordReads(11, "catalog_metrics_aggregation")
            val fresh = CatalogMetrics(
                totalRecords = total,
                verifiedLiveStreams = active,
                unverifiedChannels = pending,
                brokenChannels = broken,
                authRequiredChannels = authRequired,
                invalidUrlChannels = invalidUrl,
                disabledChannels = disabled,
                freeChannels = active,
                paidChannels = authRequired,
                directoryOnlyChannels = pending,
                offlineChannels = broken + invalidUrl,
                totalCountries = countriesCount,
                totalCategories = categoriesCount,
                verifiedWorkingStrictCount = verifiedStrict,
                metadataOnlyCount = metadataOnly,
                fromServerAggregation = true
            )
            cachedMetrics = fresh
            cachedMetricsAtMs = System.currentTimeMillis()
            fresh
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (FirestoreQuotaGuard.isQuotaExceededError(e)) {
                FirestoreQuotaGuard.tripQuotaPause(
                    reason = e.message ?: "RESOURCE_EXHAUSTED: Quota limit exceeded.",
                    operation = "aggregate:catalogMetrics"
                )
            }
            cached ?: CatalogMetrics(fromServerAggregation = false)
        }
    }

    suspend fun fetchChannelsPage(
        pageSize: Long = ExplorerCatalogSpecs.DEFAULT_PAGE_SIZE,
        lastCursor: DocumentSnapshot? = null,
        statusFilter: String? = null,
        healthStatusFilter: String? = null,
        playbackMethodFilter: String? = null,
        streamVerifiedFilter: Boolean? = null,
        countryCode: String? = null,
        category: String? = null,
        language: String? = null,
        searchPrefix: String? = null
    ): Result<ChannelPage> = try {
        requireUserId()
        if (FirestoreQuotaGuard.isPaused()) {
            return Result.failure(FirestoreQuotaPausedException())
        }
        val safePageSize = pageSize.coerceIn(10L, 250L)
        var query: Query = db.collection("channels")

        if (!statusFilter.isNullOrBlank()) {
            query = query.whereEqualTo("status", statusFilter)
        }
        if (!healthStatusFilter.isNullOrBlank()) {
            query = query.whereEqualTo("healthStatus", healthStatusFilter)
        }
        if (!playbackMethodFilter.isNullOrBlank()) {
            query = query.whereEqualTo("playbackMethod", playbackMethodFilter)
        }
        if (streamVerifiedFilter != null) {
            query = query.whereEqualTo("streamVerified", streamVerifiedFilter)
        }
        if (!countryCode.isNullOrBlank()) {
            query = query.whereEqualTo("countryCode", BulkCatalogParser.normalizeCountryCode(countryCode))
        }
        if (!category.isNullOrBlank()) {
            query = query.whereEqualTo("category", category.trim())
        }
        if (!language.isNullOrBlank()) {
            query = query.whereEqualTo("language", language.trim())
        }

        val cleanPrefix = searchPrefix?.trim()?.lowercase().orEmpty()
        query = if (cleanPrefix.isNotEmpty()) {
            query.orderBy("nameLower")
                .startAt(cleanPrefix)
                .endAt(cleanPrefix + "\uf8ff")
        } else {
            query.orderBy(FieldPath.documentId())
        }

        if (lastCursor != null) {
            query = query.startAfter(lastCursor)
        }

        val snap = query.limit(safePageSize + 1L).get().await()
        val docs = snap.documents
        FirestoreQuotaGuard.recordReads(docs.size.coerceAtLeast(1), "channels_page")
        val hasMore = docs.size > safePageSize
        val pageDocs = if (hasMore) docs.take(safePageSize.toInt()) else docs
        val items = pageDocs.mapNotNull {
            it.toObject(Channel::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        }
        Result.success(
            ChannelPage(
                items = items,
                lastCursor = pageDocs.lastOrNull(),
                hasMore = hasMore
            )
        )
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.LIST, "channels_page")
        Result.failure(e)
    }

    suspend fun fetchChannelsByCountry(
        countryCode: String,
        pageSize: Long = ExplorerCatalogSpecs.DEFAULT_PAGE_SIZE,
        lastCursor: DocumentSnapshot? = null,
        statusFilter: ChannelStatusFilter = ChannelStatusFilter.ALL,
        category: String? = null,
        language: String? = null,
        searchPrefix: String? = null
    ): Result<ChannelPageResult> = searchChannelsServerSide(
        filter = ChannelExplorerFilter(
            nameQuery = searchPrefix.orEmpty(),
            countryCode = countryCode,
            category = category.orEmpty(),
            language = language.orEmpty(),
            statusFilter = statusFilter
        ),
        pageSize = pageSize,
        lastCursor = lastCursor
    )

    suspend fun fetchChannelsByCategory(
        category: String,
        pageSize: Long = ExplorerCatalogSpecs.DEFAULT_PAGE_SIZE,
        lastCursor: DocumentSnapshot? = null,
        countryCode: String? = null,
        language: String? = null,
        statusFilter: ChannelStatusFilter = ChannelStatusFilter.ALL,
        searchPrefix: String? = null
    ): Result<ChannelPageResult> = searchChannelsServerSide(
        filter = ChannelExplorerFilter(
            nameQuery = searchPrefix.orEmpty(),
            countryCode = countryCode.orEmpty(),
            category = category,
            language = language.orEmpty(),
            statusFilter = statusFilter
        ),
        pageSize = pageSize,
        lastCursor = lastCursor
    )

    /**
     * Real Firestore server-side query with cursor pagination (`startAfter(lastCursor)`).
     * Automatically maps 20 requested category names to normalized Firestore categories,
     * uses indexed single-field `whereEqualTo` + `nameLower` prefix range queries when supported,
     * and reports an honest `clientRefinementNote` whenever Firestore's query model requires
     * post-page refinement (never fabricates or hides partial server coverage).
     */
    suspend fun searchChannelsServerSide(
        filter: ChannelExplorerFilter,
        pageSize: Long = ExplorerCatalogSpecs.DEFAULT_PAGE_SIZE,
        lastCursor: DocumentSnapshot? = null
    ): Result<ChannelPageResult> {
        val catSpec = filter.cleanCategory.takeIf { it.isNotEmpty() }?.let {
            ExplorerCatalogSpecs.findCategorySpec(it)
        }
        val firestoreCategory = when {
            filter.cleanCategory.isEmpty() -> null
            catSpec != null -> catSpec.firestoreCategory
            else -> filter.cleanCategory
        }
        val firestoreStatus = filter.statusFilter.toFirestoreStatusEquals()
        val firestoreHealth = filter.statusFilter.toFirestoreHealthEquals()
        val firestoreMethod = when {
            filter.statusFilter == ChannelStatusFilter.OFFICIAL_YOUTUBE_LIVE -> "YOUTUBE_EMBED"
            filter.playbackType == "YouTube Live" -> "YOUTUBE_EMBED"
            else -> null
        }
        val firestoreVerified = if (filter.statusFilter == ChannelStatusFilter.VERIFIED_WORKING) true else null

        val accumulated = mutableListOf<Channel>()
        var currentCursor = lastCursor
        var finalLastCursor = lastCursor
        var finalHasMore = false
        var fallbackNote: String? = null

        // Auto-advance up to 3 consecutive server batches if client refinement empties a page while more server rows exist
        for (attempt in 0 until 3) {
            val primaryResult = fetchChannelsPage(
                pageSize = pageSize,
                lastCursor = currentCursor,
                statusFilter = firestoreStatus,
                healthStatusFilter = firestoreHealth,
                playbackMethodFilter = firestoreMethod,
                streamVerifiedFilter = firestoreVerified,
                countryCode = filter.cleanCountryCode.ifEmpty { null },
                category = firestoreCategory,
                language = filter.cleanLanguage.ifEmpty { null },
                searchPrefix = filter.cleanQuery.ifEmpty { null }
            )

            val page = primaryResult.fold(
                onSuccess = { p ->
                    val refined = p.items.filter { ch ->
                        val statusOk = filter.statusFilter.matches(ch)
                        val playbackOk = when (filter.playbackType) {
                            "Direct Stream (HLS)" -> !ch.isYouTubeEmbed && ch.streamUrl.isNotBlank()
                            "YouTube Live" -> ch.isYouTubeEmbed
                            "Directory Only" -> ch.isDirectoryOnly
                            else -> true
                        }
                        val accessOk = when (filter.accessType) {
                            "Verified Live" -> ch.advancedStatusLabel() == "VERIFIED WORKING"
                            "Free Channels" -> ch.isLivePlayable && !ch.isPaid
                            "Paid / Subscription" -> ch.isPaid || ch.isAuthRequired || ch.isHttp403
                            else -> true
                        }
                        val kwOk = if (catSpec != null && catSpec.usesKeywordRefinement &&
                            !catSpec.firestoreCategory.equals(filter.cleanCategory, ignoreCase = true)
                        ) {
                            val hay = "${ch.name} ${ch.description} ${ch.category}".lowercase()
                            catSpec.keywordRefinements.any { hay.contains(it) }
                        } else true
                        statusOk && playbackOk && accessOk && kwOk
                    }
                    ChannelPageResult(
                        items = refined,
                        lastCursor = p.lastCursor,
                        hasMore = p.hasMore,
                        fromServer = true,
                        clientRefinementNote = filter.buildClientRefinementNote()
                    )
                },
                onFailure = { err ->
                    val needsIndex = (err as? FirebaseFirestoreException)?.code ==
                        FirebaseFirestoreException.Code.FAILED_PRECONDITION
                    if (needsIndex) {
                        val fallback = fetchChannelsPage(
                            pageSize = maxOf(pageSize, ExplorerCatalogSpecs.LARGE_PAGE_SIZE),
                            lastCursor = currentCursor,
                            countryCode = filter.cleanCountryCode.ifEmpty { null },
                            category = if (filter.cleanCountryCode.isEmpty()) firestoreCategory else null,
                            searchPrefix = if (filter.cleanCountryCode.isEmpty() && firestoreCategory == null) {
                                filter.cleanQuery.ifEmpty { null }
                            } else null
                        )
                        fallback.getOrElse { return Result.failure(it) }.let { p ->
                            fallbackNote = "Composite Firestore index pending — using single-field server query + client refinement."
                            ChannelPageResult(
                                items = p.items.filter { LocalCatalogPaginator.matchesClientFilter(it, filter) },
                                lastCursor = p.lastCursor,
                                hasMore = p.hasMore,
                                fromServer = true,
                                clientRefinementNote = fallbackNote
                            )
                        }
                    } else {
                        return Result.failure(err)
                    }
                }
            )

            accumulated.addAll(page.items)
            finalLastCursor = page.lastCursor ?: finalLastCursor
            finalHasMore = page.hasMore && page.lastCursor != null
            if (accumulated.isNotEmpty() || !finalHasMore) {
                break
            }
            currentCursor = page.lastCursor
        }

        return Result.success(
            ChannelPageResult(
                items = accumulated.distinctBy { it.id },
                lastCursor = finalLastCursor,
                hasMore = finalHasMore,
                fromServer = true,
                clientRefinementNote = fallbackNote ?: filter.buildClientRefinementNote()
            )
        )
    }

    suspend fun fetchChannelById(channelId: String): Channel? {
        val cleanId = sanitizeId(channelId)
        if (cleanId.isBlank()) return null
        return try {
            requireUserId()
            val doc = db.collection("channels").document(cleanId).get().await()
            if (doc.exists()) {
                doc.toObject(Channel::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            } else {
                null
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "channels/$cleanId")
            null
        }
    }

    suspend fun fetchNextPage(
        state: ChannelExplorerUiState,
        pageSize: Long = state.pageSize
    ): Result<ChannelPageResult> {
        if (!state.hasMore || state.lastCursor == null) {
            return Result.success(
                ChannelPageResult(
                    items = emptyList(),
                    lastCursor = state.lastCursor,
                    hasMore = false,
                    fromServer = state.fromServer,
                    clientRefinementNote = state.clientRefinementNote
                )
            )
        }
        return searchChannelsServerSide(
            filter = state.filter,
            pageSize = pageSize,
            lastCursor = state.lastCursor
        )
    }

    suspend fun refreshChannelPage(
        filter: ChannelExplorerFilter,
        pageSize: Long = ExplorerCatalogSpecs.DEFAULT_PAGE_SIZE
    ): Result<ChannelPageResult> = searchChannelsServerSide(
        filter = filter,
        pageSize = pageSize,
        lastCursor = null
    )

    suspend fun fetchCountryChannelStats(countryCode: String): CountryChannelStats {
        val cc = BulkCatalogParser.normalizeCountryCode(countryCode)
        return try {
            requireUserId()
            val col = db.collection("channels").whereEqualTo("countryCode", cc)
            val total = col.count().get(AggregateSource.SERVER).await().count
            val verified = runCatching {
                col.whereEqualTo("status", ChannelStatus.ACTIVE.value)
                    .whereEqualTo("streamVerified", true)
                    .count().get(AggregateSource.SERVER).await().count
            }.getOrDefault(0L)
            val metadataOnly = runCatching {
                col.whereEqualTo("healthStatus", "metadata_only")
                    .count().get(AggregateSource.SERVER).await().count
            }.getOrDefault(0L)
            val pending = (total - verified - metadataOnly).coerceAtLeast(0L)
            CountryChannelStats(
                countryCode = cc,
                totalCount = total,
                verifiedWorkingCount = verified,
                pendingVerificationCount = pending,
                metadataOnlyCount = metadataOnly,
                fromServerAggregation = true
            )
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            CountryChannelStats(countryCode = cc, fromServerAggregation = false)
        }
    }

    // --- Admin Streams (Bounded real-time window; use fetchChannelsPage for records beyond limit) ---

    fun observeAllChannelsAdmin(limitCount: Long = DEFAULT_REALTIME_WINDOW): Flow<List<Channel>> = flow {
        val uid = requireUserId()
        if (FirestoreQuotaGuard.isPaused()) {
            emit(emptyList())
            return@flow
        }
        emitAll(
            db.collection("channels")
                .limit(limitCount.coerceIn(1L, 5000L))
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(Channel::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error -> logFlowError(error, OperationType.LIST, "channels", uid) }
        )
    }

    fun observeAllCountriesAdmin(): Flow<List<Country>> = flow {
        val uid = requireUserId()
        if (FirestoreQuotaGuard.isPaused()) {
            emit(emptyList())
            return@flow
        }
        emitAll(
            db.collection("countries")
                .limit(300L)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(Country::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.displayOrder }
                }
                .catch { error -> logFlowError(error, OperationType.LIST, "countries", uid) }
        )
    }

    fun observeAllCategoriesAdmin(): Flow<List<Category>> = flow {
        val uid = requireUserId()
        if (FirestoreQuotaGuard.isPaused()) {
            emit(emptyList())
            return@flow
        }
        emitAll(
            db.collection("categories")
                .limit(100L)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(Category::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.displayOrder }
                }
                .catch { error -> logFlowError(error, OperationType.LIST, "categories", uid) }
        )
    }

    fun observeAllUsersAdmin(): Flow<List<UserProfile>> = flow {
        val uid = requireUserId()
        if (FirestoreQuotaGuard.isPaused()) {
            emit(emptyList())
            return@flow
        }
        emitAll(
            db.collection("users")
                .limit(200L)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error -> logFlowError(error, OperationType.LIST, "users", uid) }
        )
    }

    fun observeAdmins(): Flow<List<AdminRecord>> = flow {
        val uid = requireUserId()
        if (FirestoreQuotaGuard.isPaused()) {
            emit(emptyList())
            return@flow
        }
        emitAll(
            db.collection("admins")
                .limit(50L)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(AdminRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error -> logFlowError(error, OperationType.LIST, "admins", uid) }
        )
    }

    fun observeActivityLogs(limitCount: Long = 100L): Flow<List<ActivityLog>> = flow {
        val uid = requireUserId()
        if (FirestoreQuotaGuard.isPaused()) {
            emit(emptyList())
            return@flow
        }
        emitAll(
            db.collection("activityLogs")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(limitCount.coerceIn(1L, 200L))
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(ActivityLog::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error -> logFlowError(error, OperationType.LIST, "activityLogs", uid) }
        )
    }

    private fun isBootstrappedAdminUser(user: FirebaseUser): Boolean =
        isVerifiedBootstrapAdmin(user)

    suspend fun recordActivity(
        action: ActivityAction,
        targetName: String = "",
        details: String = "",
        actorIsAdmin: Boolean = false
    ) {
        val user = auth.currentUser ?: return
        val effectiveRole = if (actorIsAdmin || isBootstrappedAdminUser(user)) "admin" else "user"
        if (action.value.startsWith("ADMIN_") && effectiveRole != "admin") return
        val safeEmail = user.resolveEmailAddress().take(160)
        val safeName = user.resolveDisplayName().take(80).ifBlank { "Viewer" }
        val payload = mapOf(
            "userId" to user.uid,
            "userEmail" to safeEmail,
            "userName" to safeName,
            "userRole" to effectiveRole,
            "actionType" to action.value,
            "targetName" to targetName.trim().take(160),
            "details" to details.trim().take(300),
            "createdAt" to FieldValue.serverTimestamp()
        )
        try {
            db.collection("activityLogs").document().set(payload).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "activityLogs")
        }
    }

    suspend fun clearActivityLogs(): Result<Int> {
        return try {
            requireUserId()
            if (FirestoreQuotaGuard.isPaused()) {
                return Result.failure(FirestoreQuotaPausedException())
            }
            val docs = db.collection("activityLogs").limit(500L).get().await()
            var deleted = 0
            docs.documents.chunked(BATCH_CHUNK_SIZE).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach {
                    batch.delete(it.reference)
                    deleted++
                }
                batch.commit().await()
            }
            Result.success(deleted)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "activityLogs")
            Result.failure(e)
        }
    }

    // --- User Profile, Favorites & Watch History ---

    fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
        val uid = requireUserId()
        check(uid == userId) { "User mismatch" }
        emitAll(
            db.collection("users").document(userId)
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else null
                }
                .catch { error -> logFlowError(error, OperationType.GET, "users/$userId", uid) }
        )
    }

    fun observeFavorites(userId: String): Flow<List<FavoriteChannel>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "User mismatch" }
        emitAll(
            db.collection("users").document(userId).collection("favorites")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(FavoriteChannel::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error -> logFlowError(error, OperationType.LIST, "users/$userId/favorites", uid) }
        )
    }

    fun observeWatchHistory(userId: String): Flow<List<WatchHistoryEntry>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "User mismatch" }
        emitAll(
            db.collection("users").document(userId).collection("watchHistory")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(WatchHistoryEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error -> logFlowError(error, OperationType.LIST, "users/$userId/watchHistory", uid) }
        )
    }

    /**
     * Verifies admin membership against Firestore with a short timeout so offline or
     * quota-paused networks never stall app startup for minutes.
     * Returns:
     * - true: confirmed admin (verified bootstrap admin OR admins/{uid} exists)
     * - false: server responded and confirmed user is NOT an admin
     * - null: transient error, timeout, or quota pause (unknown — do not grant, do not evict UID-matched cache)
     */
    suspend fun verifyAdminStatusFromServer(
        user: FirebaseUser,
        timeoutMs: Long = 6_000L
    ): Boolean? {
        if (isVerifiedBootstrapAdmin(user)) {
            return true
        }
        if (FirestoreQuotaGuard.isPaused()) {
            return null
        }
        return try {
            val result = kotlinx.coroutines.withTimeoutOrNull(timeoutMs) {
                db.collection("admins").document(user.uid).get().await()
            } ?: return null
            FirestoreQuotaGuard.recordReads(1, "admins/${user.uid}")
            result.exists()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "admins/${user.uid}")
            null
        }
    }

    suspend fun checkIsAdmin(user: FirebaseUser): Boolean =
        verifyAdminStatusFromServer(user) == true

    suspend fun ensureUserProfile(user: FirebaseUser, preferredLang: String, darkMode: Boolean): Result<Unit> {
        val path = "users/${user.uid}"
        return try {
            val docRef = db.collection("users").document(user.uid)
            val snap = docRef.get().await()
            if (!snap.exists()) {
                val safeName = user.resolveDisplayName().take(80)
                val safeEmail = user.resolveEmailAddress().take(160)
                val safePhoto = user.resolvePhotoUrlString().take(1000)
                val payload = mapOf(
                    "userId" to user.uid,
                    "displayName" to safeName,
                    "email" to safeEmail,
                    "photoUrl" to safePhoto,
                    "preferredLanguage" to if (preferredLang in listOf("en", "bn")) preferredLang else "en",
                    "darkMode" to darkMode,
                    "role" to "user",
                    "status" to "active",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            } else {
                runCatching {
                    docRef.update("updatedAt", FieldValue.serverTimestamp()).await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateUserProfilePreferences(
        displayName: String,
        preferredLanguage: String,
        darkMode: Boolean
    ): Result<Unit> {
        var path = "users/unknown"
        return try {
            val uid = requireUserId()
            path = "users/$uid"
            val cleanName = displayName.trim().take(80)
            require(cleanName.isNotEmpty()) { "Display name cannot be empty" }
            val cleanLang = if (preferredLanguage == "bn") "bn" else "en"
            db.collection("users").document(uid).update(
                mapOf(
                    "displayName" to cleanName,
                    "preferredLanguage" to cleanLang,
                    "darkMode" to darkMode,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            recordActivity(
                action = ActivityAction.PROFILE_UPDATE,
                targetName = cleanName,
                details = "Language: ${cleanLang.uppercase()} • Theme: ${if (darkMode) "Dark" else "Light"}"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleFavorite(channel: Channel, isCurrentlyFavorite: Boolean): Result<Unit> {
        var path = "users/unknown/favorites/${channel.id}"
        return try {
            val uid = requireUserId()
            val safeChannelId = sanitizeId(channel.id)
            path = "users/$uid/favorites/$safeChannelId"
            val docRef = db.collection("users").document(uid)
                .collection("favorites").document(safeChannelId)
            if (isCurrentlyFavorite) {
                docRef.delete().await()
                recordActivity(
                    action = ActivityAction.FAVORITE_REMOVE,
                    targetName = channel.name,
                    details = "${channel.countryCode} • ${channel.category}"
                )
            } else {
                val effectiveUrl = channel.streamUrl.ifBlank { channel.bestYouTubeWatchUrl() }.take(1000)
                require(effectiveUrl.startsWith("http://") || effectiveUrl.startsWith("https://")) {
                    "Only active live streams can be bookmarked as playable favorites."
                }
                val payload = mapOf(
                    "channelId" to safeChannelId,
                    "channelName" to channel.name.take(120).ifBlank { "Live Channel" },
                    "logoUrl" to channel.logoUrl.take(100000),
                    "countryCode" to channel.countryCode.take(10).ifBlank { "INT" },
                    "countryName" to channel.countryName.take(80).ifBlank { "International" },
                    "category" to channel.category.take(60).ifBlank { "International TV" },
                    "language" to channel.language.take(60).ifBlank { "English" },
                    "streamUrl" to effectiveUrl,
                    "streamFormat" to safeFormat(channel.streamFormat),
                    "playbackMethod" to safePlaybackMethod(channel.playbackMethod),
                    "youtubeChannelId" to channel.youtubeChannelId.trim().take(64),
                    "youtubeVideoId" to channel.youtubeVideoId.trim().take(32),
                    "createdAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
                recordActivity(
                    action = ActivityAction.FAVORITE_ADD,
                    targetName = channel.name,
                    details = "${channel.countryCode} • ${channel.category}"
                )
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun recordWatchHistory(channel: Channel): Result<Unit> {
        var path = "users/unknown/watchHistory/${channel.id}"
        return try {
            val uid = requireUserId()
            if (!channel.isLivePlayable) return Result.success(Unit)
            val safeChannelId = sanitizeId(channel.id)
            val effectiveUrl = channel.streamUrl.ifBlank { channel.bestYouTubeWatchUrl() }.take(1000)
            if (!BulkCatalogParser.isSafeHttpUrl(effectiveUrl)) return Result.success(Unit)
            path = "users/$uid/watchHistory/$safeChannelId"
            val docRef = db.collection("users").document(uid)
                .collection("watchHistory").document(safeChannelId)
            val snap = docRef.get().await()
            if (snap.exists()) {
                val currentCount = snap.getLong("watchCount") ?: 1L
                docRef.update(
                    mapOf(
                        "channelName" to channel.name.take(120).ifBlank { "Live Channel" },
                        "logoUrl" to channel.logoUrl.take(100000),
                        "countryCode" to channel.countryCode.take(10).ifBlank { "INT" },
                        "countryName" to channel.countryName.take(80).ifBlank { "International" },
                        "category" to channel.category.take(60).ifBlank { "International TV" },
                        "language" to channel.language.take(60).ifBlank { "English" },
                        "streamUrl" to effectiveUrl,
                        "streamFormat" to safeFormat(channel.streamFormat),
                        "playbackMethod" to safePlaybackMethod(channel.playbackMethod),
                        "youtubeChannelId" to channel.youtubeChannelId.trim().take(64),
                        "youtubeVideoId" to channel.youtubeVideoId.trim().take(32),
                        "watchCount" to (currentCount + 1L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "channelId" to safeChannelId,
                        "channelName" to channel.name.take(120).ifBlank { "Live Channel" },
                        "logoUrl" to channel.logoUrl.take(100000),
                        "countryCode" to channel.countryCode.take(10).ifBlank { "INT" },
                        "countryName" to channel.countryName.take(80).ifBlank { "International" },
                        "category" to channel.category.take(60).ifBlank { "International TV" },
                        "language" to channel.language.take(60).ifBlank { "English" },
                        "streamUrl" to effectiveUrl,
                        "streamFormat" to safeFormat(channel.streamFormat),
                        "playbackMethod" to safePlaybackMethod(channel.playbackMethod),
                        "youtubeChannelId" to channel.youtubeChannelId.trim().take(64),
                        "youtubeVideoId" to channel.youtubeVideoId.trim().take(32),
                        "watchCount" to 1L,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            runCatching {
                db.collection("channels").document(safeChannelId).update(
                    mapOf(
                        "viewCount" to FieldValue.increment(1L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            recordActivity(
                action = ActivityAction.WATCH_CHANNEL,
                targetName = channel.name,
                details = "${channel.countryCode} • ${channel.category} • ${channel.language}"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun clearWatchHistory(): Result<Unit> {
        var path = "users/unknown/watchHistory"
        return try {
            val uid = requireUserId()
            path = "users/$uid/watchHistory"
            val docs = db.collection("users").document(uid).collection("watchHistory").get().await()
            docs.documents.chunked(BATCH_CHUNK_SIZE).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { batch.delete(it.reference) }
                batch.commit().await()
            }
            recordActivity(
                action = ActivityAction.HISTORY_CLEAR,
                targetName = "Watch History",
                details = "Cleared ${docs.size()} history entries"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- Admin Catalog Management (Batch-Enabled for Global Scale) ---

    suspend fun seedCatalogIfEmpty(forceSyncBaseline: Boolean = false): Result<Unit> {
        return try {
            requireUserId()
            if (FirestoreQuotaGuard.isPaused()) {
                return Result.failure(FirestoreQuotaPausedException())
            }

            val existingCountryIds = db.collection("countries").limit(400L).get().await().documents.map { it.id }.toSet()
            val countriesToInsert = if (forceSyncBaseline) {
                WorldCountriesCatalog.allCountries.filter { sanitizeId(it.id) !in existingCountryIds }
            } else if (existingCountryIds.size < 50) {
                WorldCountriesCatalog.allCountries.filter { sanitizeId(it.id) !in existingCountryIds }
            } else {
                emptyList()
            }
            countriesToInsert.chunked(BATCH_CHUNK_SIZE).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { country ->
                    val docRef = db.collection("countries").document(sanitizeId(country.id))
                    batch.set(
                        docRef,
                        mapOf(
                            "code" to country.code,
                            "name" to country.name,
                            "nativeName" to country.nativeName,
                            "flagEmoji" to country.flagEmoji,
                            "region" to country.region,
                            "popular" to country.popular,
                            "specialSection" to country.specialSection,
                            "status" to "active",
                            "displayOrder" to country.displayOrder,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                batch.commit().await()
            }

            val existingCategoryIds = db.collection("categories").get().await().documents.map { it.id }.toSet()
            val categoriesToInsert = if (forceSyncBaseline || existingCategoryIds.size < CatalogSeeder.defaultCategories.size) {
                CatalogSeeder.defaultCategories.filter { sanitizeId(it.id) !in existingCategoryIds }
            } else {
                emptyList()
            }
            categoriesToInsert.chunked(BATCH_CHUNK_SIZE).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { cat ->
                    val docRef = db.collection("categories").document(sanitizeId(cat.id))
                    batch.set(
                        docRef,
                        mapOf(
                            "name" to cat.name,
                            "bengaliName" to cat.bengaliName,
                            "iconKey" to cat.iconKey,
                            "accentHex" to cat.accentHex,
                            "status" to "active",
                            "displayOrder" to cat.displayOrder,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                batch.commit().await()
            }

            // Use server count() aggregations instead of scanning the entire channels collection
            val totalChannelsCount = db.collection("channels").count().get(AggregateSource.SERVER).await().count
            val liveBdCount = db.collection("channels")
                .whereEqualTo("countryCode", "BD")
                .whereEqualTo("status", ChannelStatus.ACTIVE.value)
                .count().get(AggregateSource.SERVER).await().count
            val liveInCount = db.collection("channels")
                .whereEqualTo("countryCode", "IN")
                .whereEqualTo("status", ChannelStatus.ACTIVE.value)
                .count().get(AggregateSource.SERVER).await().count
            val bdDiagnosedCount = db.collection("channels")
                .whereEqualTo("countryCode", "BD")
                .whereIn("status", listOf(ChannelStatus.BROKEN.value, ChannelStatus.AUTH_REQUIRED.value))
                .count().get(AggregateSource.SERVER).await().count
            val somoyYoutubeSynced = runCatching {
                val doc = db.collection("channels").document("iptv_SomoyNewsTV_bd").get().await()
                doc.getString("status") == ChannelStatus.ACTIVE.value &&
                    !doc.getString("youtubeVideoId").isNullOrBlank()
            }.getOrDefault(false)

            if (forceSyncBaseline || totalChannelsCount == 0L || liveBdCount < 25L || liveInCount < 100L || !somoyYoutubeSynced) {
                batchImportChannels(
                    channels = CatalogSeeder.starterAllDirectoryChannels,
                    skipDuplicates = true,
                    overwriteExistingStreams = forceSyncBaseline
                ).getOrThrow()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "catalog_seed")
            Result.failure(e)
        }
    }

    suspend fun batchImportChannels(
        channels: List<Channel>,
        skipDuplicates: Boolean = true,
        overwriteExistingStreams: Boolean = false,
        preserveExistingRecords: Boolean = false,
        shouldPause: () -> Boolean = { false },
        onProgress: (saved: Int, total: Int) -> Unit = { _, _ -> }
    ): Result<BulkImportReport> {
        return try {
            requireUserId()
            if (channels.isEmpty()) {
                return Result.success(BulkImportReport(summaryMessage = "No channels to import."))
            }

            val seenDupKeys = mutableSetOf<String>()
            val sampleDuplicates = mutableListOf<String>()
            var skippedDuplicates = 0
            var invalidRows = 0
            val prepared = mutableListOf<Pair<String, Channel>>()

            for (raw in channels) {
                val cleanName = raw.name.trim().take(120)
                if (cleanName.isBlank()) {
                    invalidRows++
                    continue
                }
                val cleanYtChannel = raw.youtubeChannelId.trim().take(64)
                val cleanYtVideo = raw.youtubeVideoId.trim().take(32)
                val safeMethod = safePlaybackMethod(raw.playbackMethod)
                val rawUrl = raw.streamUrl.trim().ifBlank {
                    if (safeMethod == "YOUTUBE_EMBED") raw.bestYouTubeWatchUrl() else ""
                }
                val safeUrl = if (BulkCatalogParser.isSafeHttpUrl(rawUrl)) rawUrl.take(1000) else ""
                val safeStatus = normalizeChannelStatus(raw.status, safeUrl)
                val normalizedCountry = BulkCatalogParser.normalizeCountryCode(raw.countryCode)
                    .take(10).ifBlank { "INT" }
                val dupKey = raw.duplicateKey.ifBlank {
                    BulkCatalogParser.computeDuplicateKey(normalizedCountry, cleanName, safeUrl)
                }.take(128)

                if (skipDuplicates && !seenDupKeys.add(dupKey)) {
                    skippedDuplicates++
                    if (sampleDuplicates.size < 10) sampleDuplicates += "$cleanName ($normalizedCountry)"
                    continue
                }

                val docId = sanitizeId(
                    raw.id.ifBlank { BulkCatalogParser.computeStableChannelId(normalizedCountry, cleanName, safeUrl) }
                )
                val cleanWebsite = raw.officialWebsite.trim()
                    .takeIf { BulkCatalogParser.isSafeHttpUrl(it) }
                    ?.take(300).orEmpty()
                val cleanLogo = raw.logoUrl.trim().let {
                    if (it.startsWith("data:image/") || BulkCatalogParser.isSafeHttpUrl(it)) it.take(100000) else ""
                }
                val cleanCountryName = raw.countryName.trim().take(80).ifBlank {
                    WorldCountriesCatalog.findByCode(normalizedCountry)?.name ?: "International"
                }
                val cleanCategory = CatalogSeeder.normalizeCategoryName(raw.category).take(60)
                val cleanLanguage = raw.language.trim().take(60).ifBlank { "English" }
                val cleanDesc = raw.description.trim().take(600).ifBlank {
                    "$cleanCountryName • $cleanCategory • $cleanLanguage".take(240)
                }

                val sanitizedChannel = raw.copy(
                    id = docId,
                    name = cleanName,
                    logoUrl = cleanLogo,
                    countryCode = normalizedCountry,
                    countryName = cleanCountryName,
                    countryFlag = raw.countryFlag.ifBlank { WorldCountriesCatalog.isoToFlagEmoji(normalizedCountry) }.take(16),
                    category = cleanCategory,
                    language = cleanLanguage,
                    networkType = raw.networkType.trim().take(40).ifBlank { "Public" },
                    description = cleanDesc,
                    officialWebsite = cleanWebsite,
                    streamUrl = safeUrl,
                    streamFormat = safeFormat(raw.streamFormat),
                    playbackMethod = safeMethod,
                    youtubeChannelId = cleanYtChannel,
                    youtubeVideoId = cleanYtVideo,
                    status = safeStatus,
                    healthStatus = safeHealthStatus(raw.healthStatus),
                    healthError = raw.healthError.take(300),
                    isPermanentError = raw.isPermanentError,
                    source = raw.source.take(40).ifBlank { "iptv_org" },
                    nameLower = cleanName.lowercase().take(120),
                    duplicateKey = dupKey,
                    streamVerified = raw.streamVerified && safeStatus == ChannelStatus.ACTIVE.value && safeUrl.isNotEmpty()
                )
                prepared += (docId to sanitizedChannel)
            }

            if (prepared.isEmpty()) {
                val msg = "No valid new records ($skippedDuplicates duplicates skipped, $invalidRows invalid)."
                return Result.success(
                    BulkImportReport(
                        totalParsed = channels.size,
                        skippedDuplicates = skippedDuplicates,
                        invalidRows = invalidRows,
                        sampleDuplicates = sampleDuplicates,
                        summaryMessage = msg
                    )
                )
            }

            // Scalable ID-based lookup using chunks of 30 (never loads the entire collection)
            val existingDocsById = HashMap<String, DocumentSnapshot>(prepared.size)
            prepared.map { it.first }.distinct().chunked(ID_LOOKUP_CHUNK_SIZE).forEach { idChunk ->
                val snap = db.collection("channels")
                    .whereIn(FieldPath.documentId(), idChunk)
                    .get()
                    .await()
                snap.documents.forEach { doc -> existingDocsById[doc.id] = doc }
            }

            var importedCount = 0
            var updatedCount = 0
            var skippedExistingCount = 0
            var failedImportsCount = 0
            val importedIds = mutableListOf<String>()
            val existingKeptIds = mutableListOf<String>()
            val failedIds = mutableListOf<String>()
            var verifiedLiveCount = 0
            var unverifiedCount = 0
            val totalToProcess = prepared.size
            var processedSoFar = 0

            val chunks = prepared.chunked(BATCH_CHUNK_SIZE)
            for (chunk in chunks) {
                if (shouldPause()) break
                val batch = db.batch()
                var opsInBatch = 0
                var batchImported = 0
                var batchUpdated = 0
                var batchVerified = 0
                var batchUnverified = 0
                val batchChannelIds = mutableListOf<String>()
                val batchNewIds = mutableListOf<String>()
                chunk.forEach { (docId, ch) ->
                    val docRef = db.collection("channels").document(docId)
                    val existingDoc = existingDocsById[docId]
                    val incomingHasValidUrl = ch.streamUrl.startsWith("http://") || ch.streamUrl.startsWith("https://")

                    if (existingDoc != null) {
                        if (preserveExistingRecords) {
                            skippedExistingCount++
                            if (existingKeptIds.size < 300) existingKeptIds += docId
                            processedSoFar++
                            if (sampleDuplicates.size < 10) sampleDuplicates += "${ch.name} (existing preserved)"
                            return@forEach
                        }
                        val existingSource = existingDoc.getString("source").orEmpty()
                        if (existingSource == "manual") {
                            skippedDuplicates++
                            skippedExistingCount++
                            if (existingKeptIds.size < 300) existingKeptIds += docId
                            processedSoFar++
                            if (sampleDuplicates.size < 10) sampleDuplicates += "${ch.name} (manual kept)"
                            return@forEach
                        }
                        val existingUrl = existingDoc.getString("streamUrl").orEmpty()
                        val existingHealth = existingDoc.getString("healthStatus").orEmpty()
                        val existingWebsite = existingDoc.getString("officialWebsite").orEmpty()
                        val existingDesc = existingDoc.getString("description").orEmpty()
                        val existingVerified = existingDoc.getBoolean("streamVerified") == true
                        val existingYtChannel = existingDoc.getString("youtubeChannelId").orEmpty()
                        val existingYtVideo = existingDoc.getString("youtubeVideoId").orEmpty()
                        val existingMethod = existingDoc.getString("playbackMethod").orEmpty()
                        val existingHasValidUrl = existingUrl.startsWith("http://") || existingUrl.startsWith("https://")
                        val incomingYtUpgrade = ch.playbackMethod == "YOUTUBE_EMBED" &&
                            existingMethod != "YOUTUBE_EMBED" &&
                            existingHealth != "healthy"

                        val existingStatus = existingDoc.getString("status").orEmpty()
                        val incomingIsUnverified = !ch.streamVerified &&
                            ch.healthStatus in setOf("unknown", "metadata_only", "")
                        val existingIsAudited = existingHealth in setOf(
                            "healthy", "http_404", "http_403", "auth_required",
                            "broken", "invalid_url", "video_offline", "region_restricted"
                        ) || existingStatus in setOf("broken", "auth_required", "invalid_url")
                        val keepExistingStream = !overwriteExistingStreams &&
                            !incomingYtUpgrade &&
                            (existingIsAudited && incomingIsUnverified ||
                                (existingHasValidUrl && (!incomingHasValidUrl || existingHealth == "healthy")))
                        val finalUrl = if (keepExistingStream) existingUrl else ch.streamUrl
                        val finalFormat = if (keepExistingStream) {
                            safeFormat(existingDoc.getString("streamFormat") ?: ch.streamFormat)
                        } else {
                            ch.streamFormat
                        }
                        val finalMethod = if (keepExistingStream && existingMethod.isNotBlank()) {
                            safePlaybackMethod(existingMethod)
                        } else {
                            ch.playbackMethod
                        }
                        val finalYtChannel = ch.youtubeChannelId.ifBlank { existingYtChannel }.take(64)
                        val finalYtVideo = ch.youtubeVideoId.ifBlank { existingYtVideo }.take(32)
                        val finalStatus = if (keepExistingStream) {
                            existingDoc.getString("status") ?: ch.status
                        } else {
                            ch.status
                        }
                        val finalHealth = if (keepExistingStream) {
                            safeHealthStatus(existingHealth)
                        } else {
                            ch.healthStatus
                        }
                        val finalHealthError = if (keepExistingStream) {
                            existingDoc.getString("healthError").orEmpty()
                        } else {
                            ch.healthError
                        }
                        val finalVerified = if (keepExistingStream) {
                            existingVerified && finalStatus == ChannelStatus.ACTIVE.value
                        } else {
                            ch.streamVerified && finalStatus == ChannelStatus.ACTIVE.value
                        }

                        if (finalStatus == ChannelStatus.ACTIVE.value) batchVerified++ else batchUnverified++

                        val existingName = existingDoc.getString("name").orEmpty()
                        val existingLogo = existingDoc.getString("logoUrl").orEmpty()
                        val existingCountryCode = existingDoc.getString("countryCode").orEmpty()
                        val existingCountryName = existingDoc.getString("countryName").orEmpty()
                        val existingCountryFlag = existingDoc.getString("countryFlag").orEmpty()
                        val existingCategory = existingDoc.getString("category").orEmpty()
                        val existingLanguage = existingDoc.getString("language").orEmpty()
                        val existingNetworkType = existingDoc.getString("networkType").orEmpty()
                        val safeIncomingLogo = ch.logoUrl.trim().takeIf { BulkCatalogParser.isSafeHttpUrl(it) }.orEmpty()
                        val safeExistingLogo = existingLogo.trim().takeIf { BulkCatalogParser.isSafeHttpUrl(it) }.orEmpty()
                        val finalName = ch.name.trim().ifBlank { existingName }
                        val finalLogo = safeIncomingLogo.ifBlank { safeExistingLogo }
                        val finalCountryCode = ch.countryCode.trim().ifBlank { existingCountryCode }
                        val finalCountryName = ch.countryName.trim().ifBlank { existingCountryName }
                        val finalCountryFlag = ch.countryFlag.trim().ifBlank { existingCountryFlag }
                        val finalCategory = ch.category.trim().ifBlank { existingCategory }
                        val finalLanguage = ch.language.trim().ifBlank { existingLanguage }
                        val finalNetworkType = ch.networkType.trim().ifBlank { existingNetworkType }

                        batch.update(
                            docRef,
                            mapOf(
                                "name" to finalName,
                                "logoUrl" to finalLogo,
                                "countryCode" to finalCountryCode,
                                "countryName" to finalCountryName,
                                "countryFlag" to finalCountryFlag,
                                "category" to finalCategory,
                                "language" to finalLanguage,
                                "networkType" to finalNetworkType,
                                "description" to ch.description.ifBlank { existingDesc }.take(600),
                                "officialWebsite" to ch.officialWebsite.ifBlank { existingWebsite }.take(300),
                                "streamUrl" to finalUrl,
                                "streamFormat" to finalFormat,
                                "playbackMethod" to finalMethod,
                                "youtubeChannelId" to finalYtChannel,
                                "youtubeVideoId" to finalYtVideo,
                                "status" to finalStatus,
                                "healthStatus" to finalHealth,
                                "healthError" to finalHealthError,
                                "isPermanentError" to (ch.isPermanentError && finalStatus != ChannelStatus.ACTIVE.value),
                                "source" to ch.source,
                                "nameLower" to finalName.lowercase().take(120),
                                "duplicateKey" to ch.duplicateKey,
                                "streamVerified" to finalVerified,
                                "accessType" to ch.accessType.trim().take(40).ifBlank { "Free" },
                                "playbackType" to ch.playbackType.trim().take(40).ifBlank { "Live Stream" },
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                        batchUpdated++
                    } else {
                        if (ch.status == ChannelStatus.ACTIVE.value) batchVerified++ else batchUnverified++
                        batch.set(
                            docRef,
                            mapOf(
                                "name" to ch.name,
                                "logoUrl" to ch.logoUrl,
                                "countryCode" to ch.countryCode,
                                "countryName" to ch.countryName,
                                "countryFlag" to ch.countryFlag,
                                "category" to ch.category,
                                "language" to ch.language,
                                "networkType" to ch.networkType,
                                "description" to ch.description,
                                "officialWebsite" to ch.officialWebsite,
                                "streamUrl" to ch.streamUrl,
                                "streamFormat" to ch.streamFormat,
                                "playbackMethod" to ch.playbackMethod,
                                "youtubeChannelId" to ch.youtubeChannelId,
                                "youtubeVideoId" to ch.youtubeVideoId,
                                "status" to ch.status,
                                "healthStatus" to ch.healthStatus,
                                "healthError" to ch.healthError,
                                "isPermanentError" to ch.isPermanentError,
                                "source" to ch.source,
                                "nameLower" to ch.nameLower,
                                "duplicateKey" to ch.duplicateKey,
                                "streamVerified" to ch.streamVerified,
                                "accessType" to ch.accessType.trim().take(40).ifBlank { "Free" },
                                "playbackType" to ch.playbackType.trim().take(40).ifBlank { "Live Stream" },
                                "featured" to ch.featured,
                                "popular" to ch.popular,
                                "trending" to ch.trending,
                                "viewCount" to ch.viewCount.coerceAtLeast(0L),
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                        batchImported++
                        batchNewIds += docId
                    }
                    opsInBatch++
                    batchChannelIds += docId
                }
                if (opsInBatch > 0) {
                    var committed = false
                    var lastErr: Exception? = null
                    for (attempt in 0..1) {
                        try {
                            batch.commit().await()
                            committed = true
                            break
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            lastErr = e
                            if (attempt == 0) {
                                kotlinx.coroutines.delay(900L)
                            }
                        }
                    }
                    if (committed) {
                        importedCount += batchImported
                        updatedCount += batchUpdated
                        verifiedLiveCount += batchVerified
                        unverifiedCount += batchUnverified
                        batchNewIds.forEach { nid ->
                            if (importedIds.size < 300) importedIds += nid
                        }
                    } else {
                        val err = lastErr
                        val isQuota = (err as? FirebaseFirestoreException)?.code == FirebaseFirestoreException.Code.RESOURCE_EXHAUSTED ||
                            err?.message?.contains("RESOURCE_EXHAUSTED", ignoreCase = true) == true
                        if (isQuota) {
                            return Result.failure(err)
                        }
                        failedImportsCount += opsInBatch
                        failedIds.addAll(batchChannelIds)
                        Log.w("IptvRepository", "Batch import failed for $opsInBatch docs", lastErr)
                    }
                    processedSoFar += opsInBatch
                    onProgress(processedSoFar, totalToProcess)
                    // Polite pause between batches to respect Firestore write burst limits
                    if (chunks.size > 4) {
                        kotlinx.coroutines.delay(60L)
                    }
                } else {
                    onProgress(processedSoFar, totalToProcess)
                }
            }

            val summary = buildString {
                append("$importedCount added")
                if (updatedCount > 0) append(", $updatedCount updated")
                if (skippedExistingCount > 0) append(", $skippedExistingCount existing preserved")
                if (skippedDuplicates > 0) append(", $skippedDuplicates duplicates skipped")
                if (invalidRows > 0) append(", $invalidRows invalid")
                if (failedImportsCount > 0) append(", $failedImportsCount failed")
                append(" ($verifiedLiveCount live, $unverifiedCount pending/metadata).")
            }
            Result.success(
                BulkImportReport(
                    totalParsed = channels.size,
                    imported = importedCount,
                    updated = updatedCount,
                    skippedDuplicates = skippedDuplicates,
                    skippedExisting = skippedExistingCount,
                    invalidRows = invalidRows,
                    failedImports = failedImportsCount,
                    verifiedLiveCount = verifiedLiveCount,
                    unverifiedCount = unverifiedCount,
                    sampleDuplicates = sampleDuplicates,
                    importedIds = importedIds,
                    existingKeptIds = existingKeptIds,
                    failedIds = failedIds,
                    summaryMessage = summary
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "channels_batch_import")
            Result.failure(e)
        }
    }

    suspend fun findDuplicateChannels(sampleLimit: Long = 500L): Result<List<DuplicateGroup>> = try {
        requireUserId()
        if (FirestoreQuotaGuard.isPaused()) {
            return Result.failure(FirestoreQuotaPausedException())
        }
        val snap = db.collection("channels")
            .limit(sampleLimit.coerceIn(100L, 5000L))
            .get()
            .await()
        val list = snap.toObjects(Channel::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        Result.success(BulkCatalogParser.findDuplicateGroups(list))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.LIST, "channels_duplicates")
        Result.failure(e)
    }

    suspend fun deleteChannelsByIds(ids: List<String>): Result<Int> = try {
        requireUserId()
        val cleanIds = ids.map { sanitizeId(it) }.distinct()
        var deleted = 0
        cleanIds.chunked(BATCH_CHUNK_SIZE).forEach { chunk ->
            val batch = db.batch()
            chunk.forEach { id ->
                batch.delete(db.collection("channels").document(id))
                deleted++
            }
            batch.commit().await()
        }
        if (deleted > 0) {
            recordActivity(
                action = ActivityAction.ADMIN_CHANNEL_DELETE,
                targetName = "$deleted duplicate channels",
                details = "Removed duplicate channel records",
                actorIsAdmin = true
            )
        }
        Result.success(deleted)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.DELETE, "channels_bulk_delete")
        Result.failure(e)
    }

    suspend fun applyHealthCheckResults(
        results: List<StreamHealthCheckResult>,
        autoFlagBroken: Boolean = true
    ): Result<Unit> {
        return try {
            requireUserId()
            results.chunked(BATCH_CHUNK_SIZE).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { res ->
                    val docRef = db.collection("channels").document(sanitizeId(res.channelId))
                    val targetHealth = when {
                        res.isHealthy -> "healthy"
                        res.statusCategory == "http_404" -> "http_404"
                        res.statusCategory == "http_403" -> "http_403"
                        res.statusCategory == "auth_required" -> "auth_required"
                        res.statusCategory == "invalid_url" -> "invalid_url"
                        else -> "broken"
                    }
                    val updateMap = mutableMapOf<String, Any>(
                        "healthStatus" to targetHealth,
                        "healthError" to if (res.isHealthy) "" else res.errorMessage.take(300),
                        "isPermanentError" to (!res.isHealthy && res.isPermanent),
                        "streamVerified" to res.isHealthy,
                        "lastCheckedAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    if (!res.isHealthy && autoFlagBroken) {
                        updateMap["status"] = when (res.statusCategory) {
                            "http_403", "auth_required" -> ChannelStatus.AUTH_REQUIRED.value
                            "invalid_url" -> ChannelStatus.INVALID_URL.value
                            else -> ChannelStatus.BROKEN.value
                        }
                    } else if (res.isHealthy) {
                        updateMap["status"] = ChannelStatus.ACTIVE.value
                    }
                    batch.update(docRef, updateMap)
                }
                batch.commit().await()
            }
            val healthy = results.count { it.isHealthy }
            val authReq = results.count { !it.isHealthy && (it.statusCategory == "auth_required" || it.statusCategory == "http_403") }
            val invalidCount = results.count { !it.isHealthy && it.statusCategory == "invalid_url" }
            val broken = results.size - healthy - authReq - invalidCount
            recordActivity(
                action = ActivityAction.ADMIN_HEALTH_CHECK,
                targetName = "${results.size} streams checked",
                details = "$healthy working, $broken unavailable/404, $authReq auth/403 required, $invalidCount invalid URL",
                actorIsAdmin = true
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "channels_health_update")
            Result.failure(e)
        }
    }

    suspend fun applyOfficialDiscoveryOutcomes(
        outcomes: List<com.example.data.network.ChannelDiscoveryOutcome>,
        summary: String
    ): Result<Unit> {
        return try {
            requireUserId()
            outcomes.chunked(BATCH_CHUNK_SIZE).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { out ->
                    val docRef = db.collection("channels").document(sanitizeId(out.channelId))
                    val updateMap = mutableMapOf<String, Any>(
                        "status" to out.updatedStatusValue,
                        "healthStatus" to safeHealthStatus(out.updatedHealthStatus),
                        "healthError" to if (out.status == com.example.data.network.DiscoveredStatus.WORKING) "" else out.reason.take(300),
                        "isPermanentError" to (out.status == com.example.data.network.DiscoveredStatus.HTTP_404),
                        "streamVerified" to (out.status == com.example.data.network.DiscoveredStatus.WORKING),
                        "lastCheckedAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    if (BulkCatalogParser.isSafeHttpUrl(out.discoveredUrl)) {
                        updateMap["streamUrl"] = out.discoveredUrl.take(1000)
                        updateMap["streamFormat"] = safeFormat(out.discoveredFormat)
                        if (out.discoveredSource.isNotBlank() && out.discoveredSource != "existing") {
                            updateMap["source"] = out.discoveredSource.take(40)
                        }
                    }
                    if (out.discoveredPlaybackMethod.isNotBlank()) {
                        updateMap["playbackMethod"] = safePlaybackMethod(out.discoveredPlaybackMethod)
                    }
                    if (out.discoveredYoutubeChannelId.isNotBlank()) {
                        updateMap["youtubeChannelId"] = out.discoveredYoutubeChannelId.take(64)
                    }
                    if (out.discoveredYoutubeVideoId.isNotBlank()) {
                        updateMap["youtubeVideoId"] = out.discoveredYoutubeVideoId.take(32)
                    }
                    batch.update(docRef, updateMap)
                }
                batch.commit().await()
            }
            recordActivity(
                action = ActivityAction.ADMIN_SYNC,
                targetName = "Official BD Discovery",
                details = summary.take(280),
                actorIsAdmin = true
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "channels_official_discovery")
            Result.failure(e)
        }
    }

    suspend fun applyRealPlaybackVerificationResult(
        channel: Channel,
        newStatus: String,
        newHealthStatus: String,
        newHealthError: String,
        verifiedWorking: Boolean,
        checkedAtMs: Long,
        lastSuccessfulPlaybackMs: Long?,
        isPermanentError: Boolean,
        logDetails: String
    ): Result<Unit> {
        val docId = sanitizeId(channel.id)
        val path = "channels/$docId"
        return try {
            requireUserId()
            val cleanUrl = channel.streamUrl.trim().ifBlank { channel.bestYouTubeWatchUrl() }
            val safeStatus = normalizeChannelStatus(newStatus, cleanUrl)
            val safeHealth = safeHealthStatus(newHealthStatus)
            val safeVerified = verifiedWorking &&
                safeStatus == ChannelStatus.ACTIVE.value &&
                BulkCatalogParser.isSafeHttpUrl(cleanUrl)

            val payload = mutableMapOf<String, Any>(
                "status" to safeStatus,
                "healthStatus" to safeHealth,
                "healthError" to if (safeVerified) "" else newHealthError.take(300),
                "isPermanentError" to (!safeVerified && isPermanentError),
                "streamVerified" to safeVerified,
                "lastCheckedAt" to FieldValue.serverTimestamp(),
                "lastCheckedMs" to checkedAtMs.coerceAtLeast(0L),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (lastSuccessfulPlaybackMs != null && lastSuccessfulPlaybackMs > 0L) {
                payload["lastSuccessfulPlaybackMs"] = lastSuccessfulPlaybackMs
            }

            db.collection("channels").document(docId).update(payload).await()
            recordActivity(
                action = ActivityAction.ADMIN_HEALTH_CHECK,
                targetName = channel.name.take(160),
                details = logDetails.take(300),
                actorIsAdmin = true
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun saveChannel(channel: Channel, isEdit: Boolean): Result<Unit> {
        val docId = if (isEdit && channel.id.isNotBlank()) sanitizeId(channel.id)
        else sanitizeId("ch_${System.currentTimeMillis()}")
        val path = "channels/$docId"
        return try {
            requireUserId()
            val cleanName = channel.name.trim().take(120)
            val safeMethod = safePlaybackMethod(channel.playbackMethod)
            val cleanYtChannel = channel.youtubeChannelId.trim().take(64)
            val cleanYtVideo = channel.youtubeVideoId.trim().take(32)
            val derivedYtUrl = channel.bestYouTubeWatchUrl()
            val cleanUrl = channel.streamUrl.trim().ifBlank {
                if (safeMethod == "YOUTUBE_EMBED") derivedYtUrl else ""
            }.take(1000)
            require(cleanName.isNotEmpty()) { "Channel name is required" }

            val safeStatus = normalizeChannelStatus(channel.status, cleanUrl)
            if (safeStatus == ChannelStatus.ACTIVE.value) {
                require(BulkCatalogParser.isSafeHttpUrl(cleanUrl)) {
                    "Active live channels must have a valid public http:// or https:// stream URL or YouTube Live ID."
                }
            } else if (cleanUrl.isNotEmpty()) {
                require(BulkCatalogParser.isSafeHttpUrl(cleanUrl)) {
                    "Stream URL must be a valid public http:// or https:// URL or empty."
                }
            }

            val flag = channel.countryFlag.ifBlank { WorldCountriesCatalog.isoToFlagEmoji(channel.countryCode) }
            val normalizedCountry = BulkCatalogParser.normalizeCountryCode(channel.countryCode).take(10).ifBlank { "INT" }
            val dupKey = BulkCatalogParser.computeDuplicateKey(normalizedCountry, cleanName, cleanUrl)
            if (!isEdit) {
                val dupSnap = db.collection("channels")
                    .whereEqualTo("duplicateKey", dupKey)
                    .limit(2)
                    .get()
                    .await()
                if (!dupSnap.isEmpty) {
                    return Result.failure(
                        IllegalStateException("A duplicate channel \"$cleanName\" already exists for $normalizedCountry.")
                    )
                }
            }
            val cleanWebsite = channel.officialWebsite.trim()
                .takeIf { BulkCatalogParser.isSafeHttpUrl(it) }
                ?.take(300).orEmpty()
            val cleanDesc = channel.description.trim().take(600)
            val cleanCategory = CatalogSeeder.normalizeCategoryName(channel.category).take(60)
            val effectiveFormat = if (safeMethod == "YOUTUBE_EMBED") "YOUTUBE" else safeFormat(channel.streamFormat)
            val docRef = db.collection("channels").document(docId)
            if (isEdit) {
                docRef.update(
                    mapOf(
                        "name" to cleanName,
                        "logoUrl" to channel.logoUrl.trim().take(100000),
                        "countryCode" to normalizedCountry,
                        "countryName" to channel.countryName.trim().take(80).ifBlank { "International" },
                        "countryFlag" to flag.take(16),
                        "category" to cleanCategory,
                        "language" to channel.language.trim().take(60).ifBlank { "English" },
                        "networkType" to channel.networkType.trim().take(40).ifBlank { "Public" },
                        "description" to cleanDesc,
                        "officialWebsite" to cleanWebsite,
                        "streamUrl" to cleanUrl,
                        "streamFormat" to effectiveFormat,
                        "playbackMethod" to safeMethod,
                        "youtubeChannelId" to cleanYtChannel,
                        "youtubeVideoId" to cleanYtVideo,
                        "status" to safeStatus,
                        "healthStatus" to if (safeStatus == ChannelStatus.ACTIVE.value) "unknown" else safeHealthStatus(channel.healthStatus),
                        "healthError" to if (safeStatus == ChannelStatus.ACTIVE.value) "" else channel.healthError.take(300),
                        "isPermanentError" to (safeStatus != ChannelStatus.ACTIVE.value && channel.isPermanentError),
                        "nameLower" to cleanName.lowercase().take(120),
                        "duplicateKey" to dupKey,
                        "streamVerified" to false,
                        "accessType" to channel.accessType.trim().take(40).ifBlank { "Free" },
                        "playbackType" to channel.playbackType.trim().take(40).ifBlank { "Live Stream" },
                        "featured" to channel.featured,
                        "popular" to channel.popular,
                        "trending" to channel.trending,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "name" to cleanName,
                        "logoUrl" to channel.logoUrl.trim().take(100000),
                        "countryCode" to normalizedCountry,
                        "countryName" to channel.countryName.trim().take(80).ifBlank { "International" },
                        "countryFlag" to flag.take(16),
                        "category" to cleanCategory,
                        "language" to channel.language.trim().take(60).ifBlank { "English" },
                        "networkType" to channel.networkType.trim().take(40).ifBlank { "Public" },
                        "description" to cleanDesc,
                        "officialWebsite" to cleanWebsite,
                        "streamUrl" to cleanUrl,
                        "streamFormat" to effectiveFormat,
                        "playbackMethod" to safeMethod,
                        "youtubeChannelId" to cleanYtChannel,
                        "youtubeVideoId" to cleanYtVideo,
                        "status" to safeStatus,
                        "healthStatus" to "unknown",
                        "healthError" to "",
                        "isPermanentError" to false,
                        "source" to channel.source.take(40).ifBlank { "manual" },
                        "nameLower" to cleanName.lowercase().take(120),
                        "duplicateKey" to dupKey,
                        "streamVerified" to false,
                        "accessType" to channel.accessType.trim().take(40).ifBlank { "Free" },
                        "playbackType" to channel.playbackType.trim().take(40).ifBlank { "Live Stream" },
                        "featured" to channel.featured,
                        "popular" to channel.popular,
                        "trending" to channel.trending,
                        "viewCount" to 0L,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            recordActivity(
                action = ActivityAction.ADMIN_CHANNEL_SAVE,
                targetName = cleanName,
                details = "${if (isEdit) "Updated" else "Added"} • $normalizedCountry • $safeStatus",
                actorIsAdmin = true
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (isEdit) OperationType.UPDATE else OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleChannelStatus(channel: Channel, active: Boolean): Result<Unit> {
        val docId = sanitizeId(channel.id)
        val path = "channels/$docId"
        return try {
            requireUserId()
            val effectiveUrl = channel.streamUrl.trim().ifBlank { channel.bestYouTubeWatchUrl() }
            val targetStatus = if (active) {
                if (BulkCatalogParser.isSafeHttpUrl(effectiveUrl)) {
                    ChannelStatus.ACTIVE.value
                } else {
                    ChannelStatus.PENDING_STREAM.value
                }
            } else {
                ChannelStatus.DISABLED.value
            }
            val updateFields = mutableMapOf<String, Any>(
                "status" to targetStatus,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (active) {
                updateFields["healthStatus"] = "unknown"
                updateFields["healthError"] = ""
                updateFields["streamVerified"] = false
            } else {
                updateFields["streamVerified"] = false
            }
            db.collection("channels").document(docId).update(updateFields).await()
            recordActivity(
                action = ActivityAction.ADMIN_CHANNEL_TOGGLE,
                targetName = channel.name,
                details = "Status set to $targetStatus",
                actorIsAdmin = true
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteChannel(channelId: String): Result<Unit> {
        val docId = sanitizeId(channelId)
        val path = "channels/$docId"
        return try {
            requireUserId()
            db.collection("channels").document(docId).delete().await()
            recordActivity(
                action = ActivityAction.ADMIN_CHANNEL_DELETE,
                targetName = docId,
                details = "Removed channel from catalog",
                actorIsAdmin = true
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun saveCategory(category: Category, isEdit: Boolean): Result<Unit> {
        val docId = if (isEdit && category.id.isNotBlank()) sanitizeId(category.id)
        else sanitizeId(category.name.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').ifBlank { "cat_${System.currentTimeMillis()}" })
        val path = "categories/$docId"
        return try {
            requireUserId()
            val cleanName = category.name.trim().take(60)
            require(cleanName.isNotEmpty()) { "Category name is required" }
            val docRef = db.collection("categories").document(docId)
            if (isEdit) {
                docRef.update(
                    mapOf(
                        "name" to cleanName,
                        "bengaliName" to category.bengaliName.trim().take(60),
                        "iconKey" to category.iconKey.trim().take(40).ifBlank { "tv" },
                        "accentHex" to category.accentHex.trim().take(12).ifBlank { "#1E88FF" },
                        "status" to if (category.status == "disabled") "disabled" else "active",
                        "displayOrder" to category.displayOrder.coerceAtLeast(0L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "name" to cleanName,
                        "bengaliName" to category.bengaliName.trim().take(60),
                        "iconKey" to category.iconKey.trim().take(40).ifBlank { "tv" },
                        "accentHex" to category.accentHex.trim().take(12).ifBlank { "#1E88FF" },
                        "status" to if (category.status == "disabled") "disabled" else "active",
                        "displayOrder" to category.displayOrder.coerceAtLeast(0L),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            recordActivity(
                action = ActivityAction.ADMIN_CATEGORY_SAVE,
                targetName = cleanName,
                details = "${if (isEdit) "Updated" else "Added"} category",
                actorIsAdmin = true
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (isEdit) OperationType.UPDATE else OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteCategory(categoryId: String): Result<Unit> {
        val docId = sanitizeId(categoryId)
        val path = "categories/$docId"
        return try {
            requireUserId()
            db.collection("categories").document(docId).delete().await()
            recordActivity(
                action = ActivityAction.ADMIN_CATEGORY_DELETE,
                targetName = docId,
                details = "Deleted category",
                actorIsAdmin = true
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun saveCountry(country: Country, isEdit: Boolean): Result<Unit> {
        val cleanCode = country.code.trim().uppercase().take(10)
        val docId = if (isEdit && country.id.isNotBlank()) sanitizeId(country.id)
        else sanitizeId(cleanCode.ifBlank { "ct_${System.currentTimeMillis()}" })
        val path = "countries/$docId"
        return try {
            requireUserId()
            val cleanName = country.name.trim().take(80)
            require(cleanCode.length >= 2 && cleanName.isNotEmpty()) {
                "Country code and name are required"
            }
            val docRef = db.collection("countries").document(docId)
            if (isEdit) {
                docRef.update(
                    mapOf(
                        "code" to cleanCode,
                        "name" to cleanName,
                        "nativeName" to country.nativeName.trim().take(80),
                        "flagEmoji" to country.flagEmoji.trim().take(16).ifBlank { "🏳️" },
                        "region" to country.region.trim().take(60).ifBlank { "International" },
                        "popular" to country.popular,
                        "specialSection" to country.specialSection,
                        "status" to if (country.status == "disabled") "disabled" else "active",
                        "displayOrder" to country.displayOrder.coerceAtLeast(0L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "code" to cleanCode,
                        "name" to cleanName,
                        "nativeName" to country.nativeName.trim().take(80),
                        "flagEmoji" to country.flagEmoji.trim().take(16).ifBlank { "🏳️" },
                        "region" to country.region.trim().take(60).ifBlank { "International" },
                        "popular" to country.popular,
                        "specialSection" to country.specialSection,
                        "status" to if (country.status == "disabled") "disabled" else "active",
                        "displayOrder" to country.displayOrder.coerceAtLeast(0L),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            recordActivity(
                action = ActivityAction.ADMIN_COUNTRY_SAVE,
                targetName = "$cleanName ($cleanCode)",
                details = "${if (isEdit) "Updated" else "Added"} country entry",
                actorIsAdmin = true
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (isEdit) OperationType.UPDATE else OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteCountry(countryId: String): Result<Unit> {
        val docId = sanitizeId(countryId)
        val path = "countries/$docId"
        return try {
            requireUserId()
            db.collection("countries").document(docId).delete().await()
            recordActivity(
                action = ActivityAction.ADMIN_COUNTRY_DELETE,
                targetName = docId,
                details = "Deleted country entry",
                actorIsAdmin = true
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun setUserAdminRole(targetUser: UserProfile, makeAdmin: Boolean): Result<Unit> {
        val uid = sanitizeId(targetUser.userId)
        return try {
            val actorUid = requireUserId()
            val adminRef = db.collection("admins").document(uid)
            val userRef = db.collection("users").document(uid)
            if (makeAdmin) {
                adminRef.set(
                    mapOf(
                        "uid" to uid,
                        "email" to targetUser.email.take(160),
                        "displayName" to targetUser.displayName.take(80).ifBlank { "Admin" },
                        "grantedBy" to actorUid,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                userRef.update(
                    mapOf(
                        "role" to "admin",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                adminRef.delete().await()
                userRef.update(
                    mapOf(
                        "role" to "user",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            recordActivity(
                action = ActivityAction.ADMIN_USER_ROLE,
                targetName = targetUser.email.ifBlank { uid },
                details = if (makeAdmin) "Granted Admin access" else "Revoked Admin access",
                actorIsAdmin = true
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$uid")
            Result.failure(e)
        }
    }

    suspend fun setUserStatus(targetUid: String, active: Boolean, userEmail: String = ""): Result<Unit> {
        val uid = sanitizeId(targetUid)
        return try {
            val actorUid = requireUserId()
            db.collection("users").document(uid).update(
                mapOf(
                    "status" to if (active) "active" else "suspended",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            val cleanEmail = normalizeEmailLower(userEmail)
            if (isValidEmailFormat(cleanEmail) && cleanEmail != BOOTSTRAP_ADMIN_EMAIL.lowercase()) {
                val blockDocId = blockedEmailDocId(cleanEmail)
                val blockRef = db.collection("blockedEmails").document(blockDocId)
                if (active) {
                    runCatching { blockRef.delete().await() }
                } else {
                    val blocker = auth.currentUser?.email?.ifBlank { actorUid } ?: actorUid
                    runCatching {
                        blockRef.set(
                            mapOf(
                                "emailLower" to cleanEmail,
                                "reason" to "Blocked by Admin",
                                "blockedBy" to blocker.take(160),
                                "createdAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                    }
                }
            }
            recordActivity(
                action = ActivityAction.ADMIN_USER_STATUS,
                targetName = cleanEmail.ifBlank { uid },
                details = if (active) "Activated & unblocked user account" else "Blocked user account & Gmail",
                actorIsAdmin = true
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$uid")
            Result.failure(e)
        }
    }

    fun observeBlockedEmailStatus(email: String): Flow<BlockedEmailRecord?> = flow {
        val uid = auth.currentUser?.uid
        val clean = normalizeEmailLower(email)
        if (uid == null || !isValidEmailFormat(clean) || clean == BOOTSTRAP_ADMIN_EMAIL.lowercase()) {
            emit(null)
            return@flow
        }
        val docId = blockedEmailDocId(clean)
        emitAll(
            db.collection("blockedEmails")
                .document(docId)
                .snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(BlockedEmailRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else {
                        null
                    }
                }
                .catch { error ->
                    if (error is CancellationException) throw error
                    emit(null)
                }
        )
    }

    fun observeBlockedEmailsAdmin(): Flow<List<BlockedEmailRecord>> = flow {
        val uid = requireUserId()
        if (FirestoreQuotaGuard.isPaused()) {
            emit(emptyList())
            return@flow
        }
        emitAll(
            db.collection("blockedEmails")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(100L)
                .snapshots()
                .map { snap ->
                    snap.toObjects(BlockedEmailRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    logFlowError(error, OperationType.LIST, "blockedEmails", uid)
                    emit(emptyList())
                }
        )
    }

    suspend fun blockGmail(rawEmail: String, reason: String = "Blocked by Admin"): Result<Unit> {
        val cleanEmail = normalizeEmailLower(rawEmail)
        if (!isValidEmailFormat(cleanEmail)) {
            return Result.failure(IllegalArgumentException("Enter a valid Gmail / email address to block."))
        }
        if (cleanEmail == BOOTSTRAP_ADMIN_EMAIL.lowercase()) {
            return Result.failure(IllegalArgumentException("Primary owner admin Gmail cannot be blocked."))
        }
        val docId = blockedEmailDocId(cleanEmail)
        val path = "blockedEmails/$docId"
        return try {
            val actorUid = requireUserId()
            val myEmail = normalizeEmailLower(auth.currentUser?.email.orEmpty())
            if (myEmail == cleanEmail) {
                return Result.failure(IllegalArgumentException("You cannot block your own currently signed-in Gmail."))
            }
            val cleanReason = reason.trim().ifBlank { "Blocked by Admin" }.take(300)
            val blocker = myEmail.ifBlank { actorUid }.take(160)
            db.collection("blockedEmails").document(docId).set(
                mapOf(
                    "emailLower" to cleanEmail,
                    "reason" to cleanReason,
                    "blockedBy" to blocker,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()

            // Best-effort sync to matching user profile docs if user already exists
            runCatching {
                val matchingUsers = db.collection("users")
                    .whereEqualTo("email", cleanEmail)
                    .limit(5)
                    .get()
                    .await()
                matchingUsers.documents.forEach { userDoc ->
                    userDoc.reference.update(
                        mapOf(
                            "status" to "suspended",
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }

            recordActivity(
                action = ActivityAction.ADMIN_USER_STATUS,
                targetName = cleanEmail,
                details = "Added Gmail to permanent Block List ($cleanReason)".take(280),
                actorIsAdmin = true
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun unblockGmail(rawEmail: String): Result<Unit> {
        val cleanEmail = normalizeEmailLower(rawEmail)
        if (!isValidEmailFormat(cleanEmail)) {
            return Result.failure(IllegalArgumentException("Invalid Gmail address."))
        }
        val docId = blockedEmailDocId(cleanEmail)
        val path = "blockedEmails/$docId"
        return try {
            requireUserId()
            db.collection("blockedEmails").document(docId).delete().await()
            runCatching {
                val matchingUsers = db.collection("users")
                    .whereEqualTo("email", cleanEmail)
                    .limit(5)
                    .get()
                    .await()
                matchingUsers.documents.forEach { userDoc ->
                    userDoc.reference.update(
                        mapOf(
                            "status" to "active",
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }
            recordActivity(
                action = ActivityAction.ADMIN_USER_STATUS,
                targetName = cleanEmail,
                details = "Removed Gmail from Block List (Unblocked)",
                actorIsAdmin = true
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    private fun normalizeChannelStatus(rawStatus: String, cleanUrl: String): String {
        val validUrl = cleanUrl.startsWith("http://") || cleanUrl.startsWith("https://")
        return when (rawStatus.lowercase()) {
            ChannelStatus.ACTIVE.value -> if (validUrl) ChannelStatus.ACTIVE.value else ChannelStatus.PENDING_STREAM.value
            ChannelStatus.PENDING_STREAM.value -> ChannelStatus.PENDING_STREAM.value
            ChannelStatus.BROKEN.value -> ChannelStatus.BROKEN.value
            ChannelStatus.AUTH_REQUIRED.value -> ChannelStatus.AUTH_REQUIRED.value
            ChannelStatus.INVALID_URL.value -> ChannelStatus.INVALID_URL.value
            ChannelStatus.DISABLED.value -> ChannelStatus.DISABLED.value
            else -> if (validUrl) ChannelStatus.ACTIVE.value else ChannelStatus.PENDING_STREAM.value
        }
    }

    private fun safeHealthStatus(raw: String): String =
        if (raw.lowercase() in listOf(
                "unknown", "healthy", "broken", "http_404", "http_403",
                "auth_required", "invalid_url", "metadata_only", "region_restricted",
                "vod_offline", "embed_disabled", "unsupported_format", "decoder_error"
            )
        ) {
            raw.lowercase()
        } else {
            "unknown"
        }

    private fun safeFormat(raw: String): String =
        if (raw.uppercase() in listOf("HLS", "DASH", "MP4", "RTSP", "YOUTUBE", "OTHER")) raw.uppercase() else "HLS"

    private fun safePlaybackMethod(raw: String): String =
        if (raw.uppercase() in listOf("DIRECT_HLS", "YOUTUBE_EMBED", "OFFICIAL_PORTAL")) raw.uppercase() else "DIRECT_HLS"

    private fun sanitizeId(raw: String): String =
        raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(128).ifBlank { "id_${System.currentTimeMillis()}" }

    private fun logFlowError(
        error: Throwable,
        operationType: OperationType,
        path: String,
        expectedUid: String
    ) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == expectedUid) {
            handleFirestoreError(exceptionToLog, operationType, path)
        }
    }
}
