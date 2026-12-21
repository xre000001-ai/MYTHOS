package app.mythos.data

import android.content.Context
import android.util.Log
import app.mythos.core.database.SourceDao
import app.mythos.core.database.SourceProviderEntity
import app.mythos.core.model.AddonManifest
import app.mythos.core.model.ArtworkPolicy
import app.mythos.core.model.CatalogOrganizationConfig
import app.mythos.core.model.CatalogOrganizer
import app.mythos.core.model.CatalogRail
import app.mythos.core.model.CatalogRef
import app.mythos.core.model.MediaItem
import app.mythos.core.model.MediaKind
import app.mythos.core.model.PosterShape
import app.mythos.core.model.SourceProviderType
import app.mythos.core.network.DynamicDohResolver
import app.mythos.core.network.MythosConnectionPools
import app.mythos.core.sources.remote.AddonDiagnosticStep
import app.mythos.core.sources.remote.AddonHealthTracker
import app.mythos.core.sources.remote.AddonHttpException
import app.mythos.core.sources.remote.AddonManifestClient
import app.mythos.core.sources.remote.HedgedMetaResolver
import app.mythos.core.sources.remote.TimedCache
import app.mythos.core.model.StreamCandidate
import app.mythos.core.sources.remote.AddonExternalLink
import app.mythos.core.sources.remote.AddonStreamBundle
import app.mythos.core.sources.remote.AddonSubtitleDto
import app.mythos.core.sources.remote.MetaCachePolicy
import app.mythos.core.sources.remote.MetaMerger
import dagger.hilt.android.qualifiers.ApplicationContext
import io.ktor.client.HttpClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import okhttp3.OkHttpClient
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

data class InstalledAddon(
    val id: String,
    val manifestUrl: String,
    val enabled: Boolean,
    val isPinned: Boolean = false,
    val manifest: AddonManifest,
)

data class HomeAddonResult(
    val installedCount: Int,
    val rails: List<CatalogRail>,
    val errors: List<String>,
    val railSources: Map<String, CatalogRef> = emptyMap(),
)

data class AddonSearchSection(
    val id: String,
    val addonId: String,
    val addonName: String,
    val catalogId: String,
    val catalogName: String,
    val mediaType: String,
    val items: List<MediaItem>,
    val posterShape: PosterShape = PosterShape.POSTER,
)

fun dominantPosterShapeOf(items: List<MediaItem>): PosterShape {
    if (items.isEmpty()) return PosterShape.POSTER
    val landscapeCount = items.count {
        it.posterShape == PosterShape.LANDSCAPE ||
            (it.posterUrl.isNullOrBlank() && ArtworkPolicy.hasRealBackdrop(it.backdropUrl, it.posterUrl))
    }
    val squareCount = items.count { it.posterShape == PosterShape.SQUARE }
    val threshold = (items.size * 0.55f)
    return when {
        landscapeCount >= threshold -> PosterShape.LANDSCAPE
        squareCount >= threshold -> PosterShape.SQUARE
        else -> PosterShape.POSTER
    }
}

data class AddonGroupedResult(
    val sections: List<AddonSearchSection>,
    val errors: List<String>,
)

data class AddonStreamsFetchResult(
    val bundle: AddonStreamBundle,
    val errors: List<String>,
    val queriedAddonCount: Int,
    val enabledStreamAddonCount: Int = 0,
    val queriedAddons: List<Pair<String, String>> = emptyList(),
    val loadingAddonIds: Set<String> = emptySet(),
)

/**
 * 100% user-driven Stremio v3 Addon Repository backed by Room (SourceDao).
 * - Ships with ZERO default/pre-installed addons.
 * - Ships with ZERO demo movies, series, or fallback streams.
 * - Persists every installed manifest in SQLite across app restarts.
 */
@Singleton
class InstalledAddonRepository @Inject constructor(
    @param:ApplicationContext @field:ApplicationContext private val context: Context,
    private val sourceDao: SourceDao,
    private val httpClient: HttpClient,
    private val okHttpClient: OkHttpClient,
    private val json: Json,
) {
    private data class TimedEntry<T>(val value: T, val expiresAtNs: Long)

    @Serializable
    private data class PersistedHomeSnapshot(
        val cacheKey: String,
        val savedAtEpochMs: Long,
        val installedCount: Int,
        val rails: List<CatalogRail>,
        val railSources: Map<String, CatalogRef>,
        val schemaVersion: Int = 1,
        val isPartial: Boolean = false,
    )

    private val snapshotMutex = Mutex()
    private val snapshotVersion = AtomicLong(0L)
    private val cacheEpoch = AtomicLong(0L)
    private val lastNetworkResetNs = AtomicLong(0L)
    private val _cacheRevision = MutableStateFlow(0L)
    val cacheRevision: StateFlow<Long> = _cacheRevision.asStateFlow()

    private fun snapshotFileFor(typeFilter: String?): File {
        val suffix = typeFilter?.trim()?.lowercase(Locale.ROOT)
            ?.replace(Regex("[^a-z0-9_-]"), "_")
            ?.takeIf { it.isNotEmpty() }
            ?: "all"
        return File(context.cacheDir, "mythos_home_snapshot_$suffix.json")
    }

    private val manifestJsonCache = ConcurrentHashMap<String, AddonManifest>()

    private val itemCacheLock = Any()
    private val itemCache = object : LinkedHashMap<String, MediaItem>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, MediaItem>?): Boolean =
            size > MAX_CACHE_ITEMS
    }
    // Remembers the FIRST catalog addon that provided each mediaId (never overwritten by meta fallbacks
    // or unrelated concurrent rails) so Continue Watching / Library / Collection still respect origin priority,
    // even across full app restarts (persisted asynchronously to `mythos_origin_addons.json`).
    private val catalogOriginAddonIds = ConcurrentHashMap<String, String>()
    private val originAddonsLoaded = AtomicBoolean(false)
    private val originPersistScheduled = AtomicBoolean(false)
    private val originAddonsMutex = Mutex()
    private val originAddonsFile: File by lazy { File(context.filesDir, "mythos_origin_addons.json") }

    private suspend fun ensureOriginAddonsLoaded() {
        if (originAddonsLoaded.get()) return
        originAddonsMutex.withLock {
            if (originAddonsLoaded.get()) return
            val startVersion = snapshotVersion.get()
            val loaded = runCatching {
                if (originAddonsFile.exists()) {
                    json.decodeFromString<Map<String, String>>(originAddonsFile.readText())
                } else {
                    emptyMap()
                }
            }.getOrDefault(emptyMap())
            if (snapshotVersion.get() == startVersion) {
                loaded.forEach { (id, addonId) ->
                    val cleanId = id.trim()
                    val cleanAddon = addonId.trim()
                    if (cleanId.isNotEmpty() && cleanAddon.isNotEmpty() && cleanAddon != "local") {
                        catalogOriginAddonIds.putIfAbsent(cleanId, cleanAddon)
                    }
                }
                originAddonsLoaded.set(true)
            }
        }
    }

    private fun scheduleOriginAddonsPersist() {
        if (!originPersistScheduled.compareAndSet(false, true)) return
        val version = snapshotVersion.get()
        repoScope.launch {
            try {
                delay(ORIGIN_PERSIST_DEBOUNCE_MS)
                originAddonsMutex.withLock {
                    if (snapshotVersion.get() != version) return@withLock
                    val snapshot: Map<String, String> = LinkedHashMap<String, String>().apply {
                        for ((k, v) in catalogOriginAddonIds) {
                            if (size >= MAX_CACHE_ITEMS) break
                            put(k, v)
                        }
                    }
                    runCatching {
                        val encoded = json.encodeToString(snapshot)
                        val tmp = File(context.filesDir, "${originAddonsFile.name}.tmp")
                        tmp.writeText(encoded)
                        if (!tmp.renameTo(originAddonsFile)) {
                            originAddonsFile.writeText(encoded)
                            tmp.delete()
                        }
                    }
                }
            } finally {
                originPersistScheduled.set(false)
            }
        }
    }
    private val homeCache = TimedCache<String, HomeAddonResult>(maxEntries = 16)
    private val browseCache = TimedCache<String, AddonGroupedResult>(maxEntries = 32)
    private val singleCatalogCache = TimedCache<String, AddonSearchSection>(maxEntries = 32)
    private val searchCache = TimedCache<String, AddonGroupedResult>(maxEntries = 64)
    private val catalogItemCache = TimedCache<String, List<MediaItem>>(maxEntries = 160)
    private val metaCache = TimedCache<String, MetaFetchOutcome>(maxEntries = 96)
    private val subtitleCache = TimedCache<String, List<AddonSubtitleDto>>(maxEntries = 96)
    private val healthTracker = AddonHealthTracker()

    private data class MetaFetchOutcome(val item: MediaItem?, val errors: List<String>)

    private class InFlightMetaCall(
        val deferred: CompletableDeferred<MetaFetchOutcome> = CompletableDeferred(),
        val listeners: CopyOnWriteArrayList<suspend (MediaItem) -> Unit> = CopyOnWriteArrayList(),
        @Volatile var lastPartial: MediaItem? = null,
    )

    private fun isMetaIncomplete(type: String, item: MediaItem): Boolean =
        MetaCachePolicy.isIncomplete(type, item)
    private val repoScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val inFlightMetaMutex = Mutex()
    private val inFlightMeta = mutableMapOf<String, InFlightMetaCall>()
    private val inFlightCatalogMutex = Mutex()
    private val inFlightCatalog = mutableMapOf<String, CompletableDeferred<Result<List<MediaItem>>>>()

    // Exact Nuvio `StreamSearchSessions` memory cache (15 min TTL, max 12 sessions):
    // keeps finished stream results alive across Details <-> Search/Home/Player so reopening
    // an episode never redundantly re-queries addons unless the user taps Refresh.
    private data class StreamSessionKey(
        val profileId: String,
        val type: String,
        val videoId: String,
        val altIdsKey: String,
        val sourceConfig: String,
    )
    private val streamSessionsMutex = Mutex()
    private val streamSessions = object : LinkedHashMap<StreamSessionKey, TimedEntry<AddonStreamsFetchResult>>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<StreamSessionKey, TimedEntry<AddonStreamsFetchResult>>?): Boolean =
            size > MAX_STREAM_SESSIONS
    }

    private fun addonSignature(addons: List<InstalledAddon>): String =
        addons.joinToString("|") { "${it.id}@${it.manifestUrl}" }

    private fun filterOutCooldownRefs(refs: List<CatalogRef>, forceRefresh: Boolean): List<CatalogRef> {
        if (forceRefresh || refs.size <= 1) return refs
        val nowMs = System.currentTimeMillis()
        val healthy = refs.filterNot {
            healthTracker.isInCooldown(it.addonId, nowMs, AddonHealthTracker.RESOURCE_CATALOG)
        }
        return healthy.ifEmpty { refs }
    }

    /**
     * Shared per-catalog cache + in-flight deduplication across Home, Browse, Search,
     * single-catalog pills, and pagination so switching tabs or reordering/renaming catalogs
     * never re-fetches identical catalog URLs from user addons.
     */
    private suspend fun fetchCatalogShared(
        addon: InstalledAddon,
        client: AddonManifestClient,
        type: String,
        catalogId: String,
        searchQuery: String? = null,
        genre: String? = null,
        skip: Int = 0,
        forceRefresh: Boolean = false,
    ): Result<List<MediaItem>> {
        val cleanSearch = searchQuery?.trim()?.takeIf { it.isNotEmpty() }
        val cleanGenre = genre?.trim()?.takeIf { it.isNotEmpty() }
        val safeSkip = skip.coerceAtLeast(0)
        val key = "${addon.manifestUrl}|${type.lowercase(Locale.ROOT)}|$catalogId|${cleanGenre.orEmpty()}|${cleanSearch.orEmpty().lowercase(Locale.ROOT)}|$safeSkip"
        if (!forceRefresh) {
            catalogItemCache.get(key)?.let { return Result.success(it) }
            val created = CompletableDeferred<Result<List<MediaItem>>>()
            val (shared, isOwner) = inFlightCatalogMutex.withLock {
                val existing = inFlightCatalog[key]
                if (existing != null && !existing.isCompleted) {
                    existing to false
                } else {
                    inFlightCatalog[key] = created
                    created to true
                }
            }
            if (!isOwner) return shared.await()
            val startEpoch = cacheEpoch.get()
            repoScope.launch {
                try {
                    val res = client.fetchCatalog(
                        type = type,
                        catalogId = catalogId,
                        searchQuery = cleanSearch,
                        genre = cleanGenre,
                        skip = safeSkip,
                        sourceId = addon.id,
                        sourceName = addon.manifest.name,
                        forceRefresh = false,
                    )
                    res.fold(
                        onSuccess = { items ->
                            healthTracker.recordSuccess(addon.id, AddonHealthTracker.RESOURCE_CATALOG)
                            items.forEach { cacheItem(it, fromCatalog = true) }
                            val ttl = when {
                                items.isEmpty() -> NEGATIVE_CACHE_TTL_NS
                                cleanSearch != null -> SEARCH_TTL_NS
                                else -> CATALOG_TTL_NS
                            }
                            if (cacheEpoch.get() == startEpoch) {
                                catalogItemCache.put(key, items, ttl)
                            }
                        },
                        onFailure = { err ->
                            if (err is CancellationException) throw err
                            healthTracker.recordFailure(addon.id, err, resource = AddonHealthTracker.RESOURCE_CATALOG)
                        },
                    )
                    created.complete(res)
                } catch (ce: CancellationException) {
                    created.complete(Result.failure(ce))
                    throw ce
                } catch (t: Throwable) {
                    created.complete(Result.failure(t))
                } finally {
                    inFlightCatalogMutex.withLock {
                        if (inFlightCatalog[key] === created) inFlightCatalog.remove(key)
                    }
                }
            }
            return created.await()
        }
        val startEpoch = cacheEpoch.get()
        val res = withContext(Dispatchers.IO) {
            client.fetchCatalog(
                type = type,
                catalogId = catalogId,
                searchQuery = cleanSearch,
                genre = cleanGenre,
                skip = safeSkip,
                sourceId = addon.id,
                sourceName = addon.manifest.name,
                forceRefresh = true,
            )
        }
        res.fold(
            onSuccess = { items ->
                healthTracker.recordSuccess(addon.id, AddonHealthTracker.RESOURCE_CATALOG)
                items.forEach { cacheItem(it, fromCatalog = true) }
                val ttl = when {
                    items.isEmpty() -> NEGATIVE_CACHE_TTL_NS
                    cleanSearch != null -> SEARCH_TTL_NS
                    else -> CATALOG_TTL_NS
                }
                if (cacheEpoch.get() == startEpoch) {
                    catalogItemCache.put(key, items, ttl)
                }
            },
            onFailure = { err ->
                if (err is CancellationException) throw err
                healthTracker.recordFailure(addon.id, err, resource = AddonHealthTracker.RESOURCE_CATALOG)
            },
        )
        return res
    }

    /**
     * Evicts idle/half-open pooled sockets (API + Coil image pools) and clears DNS cache
     * (including any 60s DoH bypass) so manual refresh / addon refresh recovers cleanly
     * without requiring an app restart. Throttled unless [force] is true.
     */
    fun resetNetworkConnections(force: Boolean = false) {
        val nowNs = System.nanoTime()
        val prev = lastNetworkResetNs.get()
        if (!force && prev != 0L && nowNs - prev < NETWORK_RESET_MIN_INTERVAL_NS) return
        lastNetworkResetNs.set(nowNs)
        runCatching { okHttpClient.connectionPool.evictAll() }
        runCatching { MythosConnectionPools.evictAll(force = force) }
        runCatching { DynamicDohResolver.clearCache() }
    }

    fun clearResponseCaches() {
        val nextEpoch = cacheEpoch.incrementAndGet()
        snapshotVersion.incrementAndGet()
        homeCache.clear()
        browseCache.clear()
        singleCatalogCache.clear()
        searchCache.clear()
        catalogItemCache.clear()
        metaCache.clear()
        subtitleCache.clear()
        manifestJsonCache.clear()
        synchronized(streamSessions) { streamSessions.clear() }
        synchronized(itemCacheLock) { itemCache.clear() }
        catalogOriginAddonIds.clear()
        originAddonsLoaded.set(true)
        healthTracker.reset()
        runCatching { okHttpClient.cache?.evictAll() }
        resetNetworkConnections(force = true)
        _cacheRevision.value = nextEpoch
        repoScope.launch {
            snapshotMutex.withLock {
                runCatching {
                    context.cacheDir.listFiles { file ->
                        file.name.startsWith("mythos_home_snapshot") &&
                            (file.name.endsWith(".json") || file.name.endsWith(".json.tmp"))
                    }?.forEach { it.delete() }
                }
            }
            originAddonsMutex.withLock {
                runCatching {
                    originAddonsFile.delete()
                    File(context.filesDir, "${originAddonsFile.name}.tmp").delete()
                }
            }
        }
    }

    val installedAddons: Flow<List<InstalledAddon>> = sourceDao.observeSources()
        .map { rows ->
            rows.filter { it.type == SourceProviderType.ADDON_MANIFEST.name }
                .mapNotNull { row ->
                    val raw = row.authTokenRef ?: return@mapNotNull null
                    val manifest = manifestJsonCache[raw] ?: runCatching {
                        json.decodeFromString<AddonManifest>(raw)
                    }.getOrNull()?.also { decoded ->
                        if (manifestJsonCache.size > MAX_MANIFEST_CACHE_ENTRIES) {
                            manifestJsonCache.clear()
                        }
                        manifestJsonCache[raw] = decoded
                    } ?: return@mapNotNull null
                    InstalledAddon(
                        id = row.id,
                        manifestUrl = row.baseUrl,
                        enabled = row.enabled,
                        isPinned = row.isPinned,
                        manifest = manifest,
                    )
                }
        }
        .flowOn(Dispatchers.Default)

    fun cacheItem(item: MediaItem, fromCatalog: Boolean = false) {
        if (MetaCachePolicy.isEmptyStub(item)) return
        if (fromCatalog && item.sourceId.isNotBlank() && item.sourceId != "local") {
            val prevOrigin = catalogOriginAddonIds.putIfAbsent(item.id, item.sourceId)
            if (prevOrigin == null) {
                scheduleOriginAddonsPersist()
            }
        }
        synchronized(itemCacheLock) {
            val existing = itemCache[item.id]
            // Strict addon-only isolation: never blend items across different addons in memory!
            // Only upgrade the cached entry if the newer copy is richer (or nothing is cached yet).
            itemCache[item.id] = when {
                existing == null -> item
                existing.sourceId == item.sourceId && MetaMerger.scoreRichness(item) >= MetaMerger.scoreRichness(existing) -> item
                existing.sourceId != item.sourceId && !fromCatalog && MetaMerger.scoreRichness(item) >= MetaMerger.scoreRichness(existing) -> item
                else -> existing
            }
        }
    }

    fun getCachedItem(id: String): MediaItem? = synchronized(itemCacheLock) { itemCache[id] }

    suspend fun installAddon(inputUrl: String): Result<InstalledAddon> = try {
        val cleanUrl = normalizeManifestUrl(inputUrl)
        require(AddonManifestClient.isSupportedAddonScheme(cleanUrl)) {
            "Manifest URL must start with http:// or https://"
        }
        val client = AddonManifestClient(httpClient, cleanUrl, json)
        val manifest = client.fetchManifest(forceRefresh = true).getOrThrow()
        val encodedManifest = json.encodeToString(manifest)
        val allExisting = try {
            sourceDao.observeSources().first()
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            emptyList()
        }
        val existingByUrl = allExisting.associate { it.baseUrl to it.id }
        val takenIds = allExisting.mapTo(HashSet()) { it.id }
        val instanceId = AddonManifestClient.resolveAddonInstanceId(
            manifestId = manifest.id,
            manifestUrl = cleanUrl,
            existingIdByUrl = existingByUrl,
            takenIds = takenIds,
        )
        val existingRow = allExisting.firstOrNull { it.id == instanceId }
        val entity = SourceProviderEntity(
            id = instanceId,
            type = SourceProviderType.ADDON_MANIFEST.name,
            name = manifest.name,
            baseUrl = cleanUrl,
            username = manifest.version,
            authTokenRef = encodedManifest,
            isPinned = existingRow?.isPinned ?: false,
            enabled = existingRow?.enabled ?: true,
        )
        sourceDao.upsert(entity)
        clearResponseCaches()
        Result.success(
            InstalledAddon(
                id = instanceId,
                manifestUrl = cleanUrl,
                enabled = entity.enabled,
                isPinned = entity.isPinned,
                manifest = manifest,
            ),
        )
    } catch (ce: CancellationException) {
        throw ce
    } catch (t: Throwable) {
        Result.failure(t)
    }

    suspend fun refreshAddon(addon: InstalledAddon): Result<InstalledAddon> {
        resetNetworkConnections(force = true)
        return installAddon(addon.manifestUrl)
    }

    suspend fun setPinned(addon: InstalledAddon, pinned: Boolean) {
        sourceDao.setPinned(addon.id, pinned)
        clearResponseCaches()
    }

    suspend fun setEnabled(addon: InstalledAddon, enabled: Boolean) {
        val encodedManifest = json.encodeToString(addon.manifest)
        val isPinned = try {
            sourceDao.observeSources().first().firstOrNull { it.id == addon.id }?.isPinned ?: false
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            false
        }
        sourceDao.upsert(
            SourceProviderEntity(
                id = addon.id,
                type = SourceProviderType.ADDON_MANIFEST.name,
                name = addon.manifest.name,
                baseUrl = addon.manifestUrl,
                username = addon.manifest.version,
                authTokenRef = encodedManifest,
                isPinned = isPinned,
                enabled = enabled,
            ),
        )
        clearResponseCaches()
    }

    suspend fun removeAddon(id: String) {
        sourceDao.delete(id)
        clearResponseCaches()
    }

    suspend fun runDiagnostics(manifestUrl: String): List<AddonDiagnosticStep> {
        val client = AddonManifestClient(httpClient, normalizeManifestUrl(manifestUrl), json)
        return client.runDiagnostics()
    }

    suspend fun getAllCatalogRefs(): List<CatalogRef> =
        installedAddons.first().filter { it.enabled }.flatMap { addon ->
            addon.manifest.catalogs.map { cat ->
                CatalogRef(
                    key = CatalogOrganizer.keyOf(addon.id, cat.type, cat.id),
                    addonId = addon.id,
                    addonName = addon.manifest.name,
                    catalogId = cat.id,
                    type = cat.type,
                    originalName = cat.name,
                    requiresExtra = cat.requiresExtra(),
                    supportsSearch = cat.supportsSearch(),
                    supportsGenre = cat.supportsGenre(),
                    requiresGenreOnly = cat.requiresGenreOnly(),
                    genres = cat.genreOptions(),
                    defaultGenre = cat.requiredGenreDefault(),
                )
            }
        }

    suspend fun loadHomeSnapshot(
        typeFilter: String? = null,
        catalogConfig: CatalogOrganizationConfig = CatalogOrganizationConfig(),
    ): Pair<HomeAddonResult, Boolean>? = withContext(Dispatchers.IO) {
        ensureOriginAddonsLoaded()
        val startEpoch = cacheEpoch.get()
        val addons = installedAddons.first().filter { it.enabled }
        if (addons.isEmpty()) return@withContext null
        val expectedKey = "${addonSignature(addons)}::${typeFilter.orEmpty()}::${catalogConfig.hashCode()}"
        val file = snapshotFileFor(typeFilter)
        val snap = snapshotMutex.withLock {
            if (!file.exists()) return@withLock null
            runCatching {
                json.decodeFromString<PersistedHomeSnapshot>(file.readText())
            }.getOrNull()
        } ?: return@withContext null
        if (snap.schemaVersion < HOME_SNAPSHOT_SCHEMA_VERSION || snap.cacheKey != expectedKey || snap.rails.isEmpty()) {
            return@withContext null
        }
        snap.rails.forEach { rail -> rail.items.forEach { cacheItem(it, fromCatalog = true) } }
        val result = HomeAddonResult(
            installedCount = addons.size,
            rails = snap.rails,
            errors = emptyList(),
            railSources = snap.railSources,
        )
        val ageMs = System.currentTimeMillis() - snap.savedAtEpochMs
        val hasAllPopulatedRails = snap.rails.all { it.items.isNotEmpty() }
        val isFresh = !snap.isPartial && hasAllPopulatedRails && ageMs in 0L until HOME_SNAPSHOT_FRESH_MS
        if (isFresh && cacheEpoch.get() == startEpoch) {
            homeCache.put(expectedKey, result, HOME_SNAPSHOT_FRESH_MS * 1_000_000L)
        }
        result to isFresh
    }

    private fun saveHomeSnapshotAsync(
        cacheKey: String,
        typeFilter: String?,
        result: HomeAddonResult,
    ) {
        if (result.rails.isEmpty()) return
        val version = snapshotVersion.get()
        val isPartial = result.errors.isNotEmpty() || result.rails.size > HOME_SNAPSHOT_MAX_RAILS
        val cappedRails = result.rails.take(HOME_SNAPSHOT_MAX_RAILS).map { rail ->
            rail.copy(items = rail.items.take(HOME_SNAPSHOT_MAX_ITEMS_PER_RAIL))
        }
        val cappedIds = cappedRails.mapTo(HashSet()) { it.id }
        val snap = PersistedHomeSnapshot(
            cacheKey = cacheKey,
            savedAtEpochMs = System.currentTimeMillis(),
            installedCount = result.installedCount,
            rails = cappedRails,
            railSources = result.railSources.filterKeys { it in cappedIds },
            schemaVersion = HOME_SNAPSHOT_SCHEMA_VERSION,
            isPartial = isPartial,
        )
        val targetFile = snapshotFileFor(typeFilter)
        repoScope.launch {
            snapshotMutex.withLock {
                if (snapshotVersion.get() != version) return@withLock
                runCatching {
                    val encoded = json.encodeToString(snap)
                    val tmp = File(context.cacheDir, "${targetFile.name}.tmp")
                    tmp.writeText(encoded)
                    if (!tmp.renameTo(targetFile)) {
                        targetFile.writeText(encoded)
                        tmp.delete()
                    }
                }
            }
        }
    }

    suspend fun fetchHomeRails(
        typeFilter: String? = null,
        catalogConfig: CatalogOrganizationConfig = CatalogOrganizationConfig(),
        forceRefresh: Boolean = false,
        onPartial: (suspend (HomeAddonResult) -> Unit)? = null,
    ): HomeAddonResult = withContext(Dispatchers.IO) {
        if (forceRefresh) resetNetworkConnections()
        ensureOriginAddonsLoaded()
        val startEpoch = cacheEpoch.get()
        val addons = installedAddons.first().filter { it.enabled }
        if (addons.isEmpty()) {
            return@withContext HomeAddonResult(installedCount = 0, rails = emptyList(), errors = emptyList())
        }
        val cacheKey = "${addonSignature(addons)}::${typeFilter.orEmpty()}::${catalogConfig.hashCode()}"
        if (!forceRefresh) {
            homeCache.get(cacheKey)?.let { return@withContext it }
        }
        val addonsById = addons.associateBy { it.id }
        val rawRefs = addons.flatMap { addon ->
            addon.manifest.catalogs
                .filter { it.canShowInHome() }
                .filter { typeFilter == null || it.type.equals(typeFilter, true) }
                .map { cat ->
                    val defGenre = cat.requiredGenreDefault()
                    CatalogRef(
                        key = CatalogOrganizer.keyOf(addon.id, cat.type, cat.id),
                        addonId = addon.id,
                        addonName = addon.manifest.name,
                        catalogId = cat.id,
                        type = cat.type,
                        originalName = cat.name,
                        requiresExtra = cat.requiresExtra(),
                        supportsSearch = cat.supportsSearch(),
                        supportsGenre = cat.supportsGenre(),
                        requiresGenreOnly = cat.requiresGenreOnly(),
                        genres = cat.genreOptions(),
                        defaultGenre = defGenre,
                    )
                }
        }.distinctBy { it.key }
        val orderedRefs = CatalogOrganizer.sortAndFilter(rawRefs, catalogConfig, includeHidden = false)
        if (orderedRefs.isEmpty()) {
            return@withContext HomeAddonResult(installedCount = addons.size, rails = emptyList(), errors = emptyList())
        }
        val maxItems = CatalogOrganizer.clampMaxItems(catalogConfig.maxItemsPerRail)
        val errorsByIndex = ConcurrentHashMap<Int, String>()
        val failedRefs = ConcurrentHashMap<Int, CatalogRef>()
        val railSources = ConcurrentHashMap<String, CatalogRef>()
        val railsByIndex = ConcurrentHashMap<Int, CatalogRail>()
        val clientsByAddon = addons.associate { it.id to AddonManifestClient(httpClient, it.manifestUrl, json) }
        val railPermits = Semaphore(HOME_CATALOG_CONCURRENCY)
        val doneChannel = Channel<Int>(capacity = orderedRefs.size)
        var emittedFirst = false
        var lastEmitNs = 0L

        coroutineScope {
            orderedRefs.forEachIndexed { idx, ref ->
                launch {
                    railPermits.withPermit {
                        val addon = addonsById[ref.addonId]
                        val client = clientsByAddon[ref.addonId]
                        if (addon != null && client != null) {
                            fetchCatalogShared(
                                addon = addon,
                                client = client,
                                type = ref.type,
                                catalogId = ref.catalogId,
                                genre = ref.defaultGenre,
                                forceRefresh = forceRefresh,
                            ).fold(
                                onSuccess = { items ->
                                    val trimmed = if (maxItems > 0) items.take(maxItems) else items
                                    if (trimmed.isNotEmpty()) {
                                        val displayTitle = CatalogOrganizer.resolveTitle(ref, catalogConfig)
                                        val railId = "${addon.id}_${ref.type}_${ref.catalogId}"
                                        railSources[railId] = ref
                                        railsByIndex[idx] = CatalogRail(
                                            id = railId,
                                            title = displayTitle,
                                            subtitle = "${addon.manifest.name} · ${ref.type.uppercase(Locale.ROOT)}",
                                            posterShape = dominantPosterShapeOf(trimmed),
                                            items = trimmed,
                                        )
                                    }
                                },
                                onFailure = { err ->
                                    if (err is CancellationException) throw err
                                    failedRefs[idx] = ref
                                    errorsByIndex[idx] = "${addon.manifest.name} (${ref.originalName}): ${err.message ?: "failed"}"
                                },
                            )
                        }
                    }
                    doneChannel.trySend(idx)
                }
            }
            repeat(orderedRefs.size) { completed ->
                doneChannel.receive()
                if (onPartial != null && railsByIndex.isNotEmpty() && completed < orderedRefs.size - 1) {
                    val now = System.nanoTime()
                    if (!emittedFirst || now - lastEmitNs >= PROGRESSIVE_EMIT_INTERVAL_NS) {
                        emittedFirst = true
                        lastEmitNs = now
                        onPartial(
                            HomeAddonResult(
                                installedCount = addons.size,
                                rails = railsByIndex.entries.sortedBy { it.key }.map { it.value },
                                errors = errorsByIndex.entries.sortedBy { it.key }.map { it.value },
                                railSources = railSources.toMap(),
                            ),
                        )
                    }
                }
            }
        }
        doneChannel.close()

        // Two quiet automatic recovery passes for catalogs that hiccupped during the cold-start burst.
        // Pass 1 waits 700ms with concurrency 2; Pass 2 waits 1.5s with concurrency 1.
        var remainingFailed = failedRefs.toMap()
        for (passIdx in RECOVERY_PASS_DELAYS_MS.indices) {
            if (remainingFailed.isEmpty() || cacheEpoch.get() != startEpoch) break
            delay(RECOVERY_PASS_DELAYS_MS[passIdx])
            if (cacheEpoch.get() != startEpoch) break
            val recoveryPermits = Semaphore(RECOVERY_PASS_CONCURRENCY[passIdx])
            val nextFailed = ConcurrentHashMap<Int, CatalogRef>()
            val recoveredAny = AtomicBoolean(false)
            coroutineScope {
                remainingFailed.entries.forEach { (idx, ref) ->
                    launch {
                        recoveryPermits.withPermit {
                            val addon = addonsById[ref.addonId] ?: return@withPermit
                            val client = clientsByAddon[ref.addonId] ?: return@withPermit
                            fetchCatalogShared(
                                addon = addon,
                                client = client,
                                type = ref.type,
                                catalogId = ref.catalogId,
                                genre = ref.defaultGenre,
                                forceRefresh = false,
                            ).fold(
                                onSuccess = { items ->
                                    errorsByIndex.remove(idx)
                                    val trimmed = if (maxItems > 0) items.take(maxItems) else items
                                    if (trimmed.isNotEmpty()) {
                                        recoveredAny.set(true)
                                        val displayTitle = CatalogOrganizer.resolveTitle(ref, catalogConfig)
                                        val railId = "${addon.id}_${ref.type}_${ref.catalogId}"
                                        railSources[railId] = ref
                                        railsByIndex[idx] = CatalogRail(
                                            id = railId,
                                            title = displayTitle,
                                            subtitle = "${addon.manifest.name} · ${ref.type.uppercase(Locale.ROOT)}",
                                            posterShape = dominantPosterShapeOf(trimmed),
                                            items = trimmed,
                                        )
                                    }
                                },
                                onFailure = { err ->
                                    if (err is CancellationException) throw err
                                    nextFailed[idx] = ref
                                    errorsByIndex[idx] = "${addon.manifest.name} (${ref.originalName}): ${err.message ?: "failed"}"
                                },
                            )
                        }
                    }
                }
            }
            remainingFailed = nextFailed.toMap()
            if (onPartial != null && recoveredAny.get() && railsByIndex.isNotEmpty()) {
                onPartial(
                    HomeAddonResult(
                        installedCount = addons.size,
                        rails = railsByIndex.entries.sortedBy { it.key }.map { it.value },
                        errors = errorsByIndex.entries.sortedBy { it.key }.map { it.value },
                        railSources = railSources.toMap(),
                    ),
                )
            }
        }

        val result = HomeAddonResult(
            installedCount = addons.size,
            rails = railsByIndex.entries.sortedBy { it.key }.map { it.value },
            errors = errorsByIndex.entries.sortedBy { it.key }.map { it.value },
            railSources = railSources.toMap(),
        )
        if ((result.rails.isNotEmpty() || result.errors.isEmpty()) && cacheEpoch.get() == startEpoch) {
            val ttl = if (result.errors.isEmpty()) CATALOG_TTL_NS else SHORT_HOME_ERROR_TTL_NS
            homeCache.put(cacheKey, result, ttl)
            if (result.rails.isNotEmpty()) saveHomeSnapshotAsync(cacheKey, typeFilter, result)
        }
        result
    }

    /**
     * Fetches the next page of any Stremio catalog using `skip=N` pagination.
     * Caches every item so tapping paginated cards opens Details instantly.
     */
    suspend fun fetchCatalogPage(
        addonId: String,
        type: String,
        catalogId: String,
        skip: Int,
        genre: String? = null,
        searchQuery: String? = null,
    ): Result<List<MediaItem>> = try {
        val addons = installedAddons.first().filter { it.enabled }
        val addon = addons.firstOrNull { it.id == addonId }
            ?: return Result.success(emptyList())
        val spec = addon.manifest.catalogs.firstOrNull {
            it.id == catalogId && it.type.equals(type, true)
        }
        val opts = spec?.genreOptions().orEmpty()
        val effectiveGenre = when {
            !searchQuery.isNullOrBlank() -> null
            spec == null || !spec.supportsGenre() -> null
            !genre.isNullOrBlank() -> opts.firstOrNull { it.equals(genre.trim(), ignoreCase = true) }
                ?: if (opts.isEmpty()) genre.trim() else null
            spec.requiresGenreOnly() -> opts.firstOrNull()
            else -> null
        }
        val client = AddonManifestClient(httpClient, addon.manifestUrl, json)
        fetchCatalogShared(
            addon = addon,
            client = client,
            type = type,
            catalogId = catalogId,
            searchQuery = searchQuery?.trim()?.takeIf { it.isNotEmpty() },
            genre = effectiveGenre,
            skip = skip.coerceAtLeast(0),
        )
    } catch (ce: CancellationException) {
        throw ce
    } catch (t: Throwable) {
        Result.failure(t)
    }

    suspend fun getAvailableGenres(
        typeFilter: String? = null,
        selectedCatalogRef: CatalogRef? = null,
    ): List<String> {
        val addons = installedAddons.first().filter { it.enabled }
        val cats = if (selectedCatalogRef != null) {
            addons.firstOrNull { it.id == selectedCatalogRef.addonId }
                ?.manifest?.catalogs
                ?.filter { it.id == selectedCatalogRef.catalogId && it.type.equals(selectedCatalogRef.type, true) }
                .orEmpty()
        } else {
            addons.flatMap { addon ->
                addon.manifest.catalogs
                    .filter { typeFilter == null || it.type.equals(typeFilter, true) }
                    .filter { !it.requiresNonGenreExtra() }
            }
        }
        return cats
            .flatMap { it.genreOptions() }
            .distinctBy { it.lowercase(Locale.ROOT) }
            .sortedWith(String.CASE_INSENSITIVE_ORDER)
    }

    suspend fun fetchSingleCatalog(
        ref: CatalogRef,
        genre: String? = null,
        catalogConfig: CatalogOrganizationConfig = CatalogOrganizationConfig(),
        forceRefresh: Boolean = false,
    ): Result<AddonSearchSection?> = try {
        val addons = installedAddons.first().filter { it.enabled }
        val addon = addons.firstOrNull { it.id == ref.addonId }
            ?: return Result.success(null)
        val spec = addon.manifest.catalogs.firstOrNull {
            it.id == ref.catalogId && it.type.equals(ref.type, true)
        }
        val opts = spec?.genreOptions().orEmpty()
        val effectiveGenre = when {
            spec == null || !spec.supportsGenre() -> null
            !genre.isNullOrBlank() -> opts.firstOrNull { it.equals(genre.trim(), ignoreCase = true) }
                ?: if (opts.isEmpty()) genre.trim() else null
            spec.requiresGenreOnly() -> opts.firstOrNull()
            else -> null
        }
        val startEpoch = cacheEpoch.get()
        if (forceRefresh) resetNetworkConnections()
        val cacheKey = "${addonSignature(addons)}::${ref.key}::${effectiveGenre.orEmpty()}::${catalogConfig.hashCode()}"
        if (!forceRefresh) {
            singleCatalogCache.get(cacheKey)?.let { return Result.success(it) }
        }
        val client = AddonManifestClient(httpClient, addon.manifestUrl, json)
        fetchCatalogShared(
            addon = addon,
            client = client,
            type = ref.type,
            catalogId = ref.catalogId,
            genre = effectiveGenre,
            forceRefresh = forceRefresh,
        ).map { rawItems ->
            val unique = rawItems.distinctBy { "${it.kind}_${it.id}" }
            if (unique.isEmpty()) null
            else {
                val sec = AddonSearchSection(
                    id = ref.key,
                    addonId = addon.id,
                    addonName = addon.manifest.name,
                    catalogId = ref.catalogId,
                    catalogName = CatalogOrganizer.resolveTitle(ref, catalogConfig),
                    mediaType = ref.type,
                    items = unique,
                    posterShape = dominantPosterShapeOf(unique),
                )
                if (cacheEpoch.get() == startEpoch) {
                    singleCatalogCache.put(cacheKey, sec, CATALOG_TTL_NS)
                }
                sec
            }
        }
    } catch (ce: CancellationException) {
        throw ce
    } catch (t: Throwable) {
        Result.failure(t)
    }

    suspend fun fetchBrowseGrouped(
        typeFilter: String? = null,
        genre: String? = null,
        catalogConfig: CatalogOrganizationConfig = CatalogOrganizationConfig(),
        forceRefresh: Boolean = false,
        onPartial: (suspend (AddonGroupedResult) -> Unit)? = null,
    ): AddonGroupedResult = withContext(Dispatchers.IO) {
        if (forceRefresh) resetNetworkConnections()
        val startEpoch = cacheEpoch.get()
        val addons = installedAddons.first().filter { it.enabled }
        if (addons.isEmpty()) return@withContext AddonGroupedResult(emptyList(), emptyList())
        val cacheKey = "${addonSignature(addons)}::${typeFilter.orEmpty()}::${genre.orEmpty()}::${catalogConfig.hashCode()}"
        if (!forceRefresh) {
            browseCache.get(cacheKey)?.let { return@withContext it }
        }
        val addonsById = addons.associateBy { it.id }
        val clientsByAddon = addons.associate { it.id to AddonManifestClient(httpClient, it.manifestUrl, json) }
        val cleanGenre = genre?.trim()?.takeIf { it.isNotEmpty() }
        val explicitMatches = mutableListOf<Pair<CatalogRef, String?>>()
        val openMatches = mutableListOf<Pair<CatalogRef, String?>>()
        addons.forEach { addon ->
            addon.manifest.catalogs
                .filter { typeFilter == null || it.type.equals(typeFilter, true) }
                .forEach { cat ->
                    val ref = CatalogRef(
                        key = CatalogOrganizer.keyOf(addon.id, cat.type, cat.id),
                        addonId = addon.id,
                        addonName = addon.manifest.name,
                        catalogId = cat.id,
                        type = cat.type,
                        originalName = cat.name,
                        requiresExtra = cat.requiresExtra(),
                        supportsSearch = cat.supportsSearch(),
                        supportsGenre = cat.supportsGenre(),
                        requiresGenreOnly = cat.requiresGenreOnly(),
                        genres = cat.genreOptions(),
                    )
                    if (cleanGenre == null) {
                        if (!cat.requiresExtra()) explicitMatches += ref to null
                    } else if (!cat.requiresNonGenreExtra() && cat.supportsGenre()) {
                        val opts = cat.genreOptions()
                        val exact = opts.firstOrNull { it.equals(cleanGenre, ignoreCase = true) }
                        if (exact != null) {
                            explicitMatches += ref to exact
                        } else if (opts.isEmpty()) {
                            openMatches += ref to cleanGenre
                        }
                    }
                }
        }
        // Only query catalogs that explicitly declare the selected genre (never pollute results with unrelated catalogs!)
        val matchedPairs = (if (explicitMatches.isNotEmpty()) explicitMatches else openMatches)
            .distinctBy { it.first.key }
        val exactGenreByKey = matchedPairs.associate { it.first.key to it.second }
        val allOrderedRefs = CatalogOrganizer.sortAndFilter(matchedPairs.map { it.first }, catalogConfig, includeHidden = false).take(60)
        val orderedRefs = filterOutCooldownRefs(allOrderedRefs, forceRefresh = forceRefresh)
        val skippedCooldown = orderedRefs.size < allOrderedRefs.size
        val errorsByIndex = ConcurrentHashMap<Int, String>()
        val failedRefs = ConcurrentHashMap<Int, CatalogRef>()
        val sectionsByIndex = ConcurrentHashMap<Int, AddonSearchSection>()
        val browsePermits = Semaphore(DISCOVER_CATALOG_CONCURRENCY)
        val doneChannel = Channel<Int>(capacity = orderedRefs.size.coerceAtLeast(1))
        var emittedFirst = false
        var lastEmitNs = 0L

        coroutineScope {
            orderedRefs.forEachIndexed { idx, ref ->
                launch {
                    browsePermits.withPermit {
                        val addon = addonsById[ref.addonId]
                        val client = clientsByAddon[ref.addonId]
                        if (addon != null && client != null) {
                            fetchCatalogShared(
                                addon = addon,
                                client = client,
                                type = ref.type,
                                catalogId = ref.catalogId,
                                genre = exactGenreByKey[ref.key],
                                forceRefresh = forceRefresh,
                            ).fold(
                                onSuccess = { rawItems ->
                                    val unique = rawItems.distinctBy { "${it.kind}_${it.id}" }
                                    if (unique.isNotEmpty()) {
                                        sectionsByIndex[idx] = AddonSearchSection(
                                            id = ref.key,
                                            addonId = addon.id,
                                            addonName = addon.manifest.name,
                                            catalogId = ref.catalogId,
                                            catalogName = CatalogOrganizer.resolveTitle(ref, catalogConfig),
                                            mediaType = ref.type,
                                            items = unique,
                                            posterShape = dominantPosterShapeOf(unique),
                                        )
                                    }
                                },
                                onFailure = { err ->
                                    if (err is CancellationException) throw err
                                    failedRefs[idx] = ref
                                    errorsByIndex[idx] = "${addon.manifest.name} (${ref.originalName}): ${err.message ?: "failed"}"
                                },
                            )
                        }
                    }
                    doneChannel.trySend(idx)
                }
            }
            repeat(orderedRefs.size) { completed ->
                doneChannel.receive()
                if (onPartial != null && sectionsByIndex.isNotEmpty() && completed < orderedRefs.size - 1) {
                    val now = System.nanoTime()
                    if (!emittedFirst || now - lastEmitNs >= PROGRESSIVE_EMIT_INTERVAL_NS) {
                        emittedFirst = true
                        lastEmitNs = now
                        onPartial(
                            AddonGroupedResult(
                                sections = sectionsByIndex.entries.sortedBy { it.key }.map { it.value },
                                errors = errorsByIndex.entries.sortedBy { it.key }.map { it.value },
                            ),
                        )
                    }
                }
            }
        }
        doneChannel.close()
        retryFailedGroupedCatalogs(
            initialFailed = failedRefs,
            startEpoch = startEpoch,
            addonsById = addonsById,
            clientsByAddon = clientsByAddon,
            catalogConfig = catalogConfig,
            searchQuery = null,
            genreLookup = { ref -> exactGenreByKey[ref.key] },
            errorSuffix = "failed",
            sectionsByIndex = sectionsByIndex,
            errorsByIndex = errorsByIndex,
            onPartial = onPartial,
        )
        val result = AddonGroupedResult(
            sections = sectionsByIndex.entries.sortedBy { it.key }.map { it.value },
            errors = errorsByIndex.entries.sortedBy { it.key }.map { it.value },
        )
        val browseTtl = when {
            skippedCooldown -> SHORT_ERROR_CACHE_TTL_NS
            result.sections.isNotEmpty() && result.errors.isEmpty() -> CATALOG_TTL_NS
            result.errors.isEmpty() -> NEGATIVE_CACHE_TTL_NS
            else -> SHORT_ERROR_CACHE_TTL_NS
        }
        if (cacheEpoch.get() == startEpoch) {
            browseCache.put(cacheKey, result, browseTtl)
        }
        result
    }

    suspend fun fetchBrowseItems(typeFilter: String? = null, genre: String? = null): List<MediaItem> =
        fetchBrowseGrouped(typeFilter, genre).sections
            .flatMap { it.items }
            .distinctBy { "${it.kind}_${it.id}" }

    private suspend fun retryFailedGroupedCatalogs(
        initialFailed: Map<Int, CatalogRef>,
        startEpoch: Long,
        addonsById: Map<String, InstalledAddon>,
        clientsByAddon: Map<String, AddonManifestClient>,
        catalogConfig: CatalogOrganizationConfig,
        searchQuery: String?,
        genreLookup: (CatalogRef) -> String?,
        errorSuffix: String,
        sectionsByIndex: ConcurrentHashMap<Int, AddonSearchSection>,
        errorsByIndex: ConcurrentHashMap<Int, String>,
        onPartial: (suspend (AddonGroupedResult) -> Unit)?,
    ) {
        var remainingFailed = initialFailed
        for (passIdx in RECOVERY_PASS_DELAYS_MS.indices) {
            if (remainingFailed.isEmpty() || cacheEpoch.get() != startEpoch) break
            delay(RECOVERY_PASS_DELAYS_MS[passIdx])
            if (cacheEpoch.get() != startEpoch) break
            val recoveryPermits = Semaphore(RECOVERY_PASS_CONCURRENCY[passIdx])
            val nextFailed = ConcurrentHashMap<Int, CatalogRef>()
            val recoveredAny = AtomicBoolean(false)
            coroutineScope {
                remainingFailed.entries.forEach { (idx, ref) ->
                    launch {
                        recoveryPermits.withPermit {
                            val addon = addonsById[ref.addonId] ?: return@withPermit
                            val client = clientsByAddon[ref.addonId] ?: return@withPermit
                            fetchCatalogShared(
                                addon = addon,
                                client = client,
                                type = ref.type,
                                catalogId = ref.catalogId,
                                searchQuery = searchQuery,
                                genre = genreLookup(ref),
                                forceRefresh = false,
                            ).fold(
                                onSuccess = { rawItems ->
                                    errorsByIndex.remove(idx)
                                    val unique = rawItems.distinctBy { "${it.kind}_${it.id}" }
                                    if (unique.isNotEmpty()) {
                                        recoveredAny.set(true)
                                        sectionsByIndex[idx] = AddonSearchSection(
                                            id = ref.key,
                                            addonId = addon.id,
                                            addonName = addon.manifest.name,
                                            catalogId = ref.catalogId,
                                            catalogName = CatalogOrganizer.resolveTitle(ref, catalogConfig),
                                            mediaType = ref.type,
                                            items = unique,
                                            posterShape = dominantPosterShapeOf(unique),
                                        )
                                    }
                                },
                                onFailure = { err ->
                                    if (err is CancellationException) throw err
                                    nextFailed[idx] = ref
                                    errorsByIndex[idx] = "${addon.manifest.name} (${ref.originalName}): ${err.message ?: errorSuffix}"
                                },
                            )
                        }
                    }
                }
            }
            remainingFailed = nextFailed.toMap()
            if (onPartial != null && recoveredAny.get() && sectionsByIndex.isNotEmpty()) {
                onPartial(
                    AddonGroupedResult(
                        sections = sectionsByIndex.entries.sortedBy { it.key }.map { it.value },
                        errors = errorsByIndex.entries.sortedBy { it.key }.map { it.value },
                    ),
                )
            }
        }
    }

    suspend fun searchGrouped(
        query: String,
        typeFilter: String? = null,
        catalogConfig: CatalogOrganizationConfig = CatalogOrganizationConfig(),
        forceRefresh: Boolean = false,
        onPartial: (suspend (AddonGroupedResult) -> Unit)? = null,
    ): AddonGroupedResult = withContext(Dispatchers.IO) {
        if (forceRefresh) resetNetworkConnections()
        val startEpoch = cacheEpoch.get()
        val clean = query.trim()
        if (clean.isEmpty()) return@withContext AddonGroupedResult(emptyList(), emptyList())
        val addons = installedAddons.first().filter { it.enabled }
        if (addons.isEmpty()) return@withContext AddonGroupedResult(emptyList(), emptyList())
        val cacheKey = "${addonSignature(addons)}::${clean.lowercase(Locale.ROOT)}::${typeFilter.orEmpty()}::${catalogConfig.hashCode()}"
        if (!forceRefresh) {
            searchCache.get(cacheKey)?.let { return@withContext it }
        }
        val addonsById = addons.associateBy { it.id }
        val clientsByAddon = addons.associate { it.id to AddonManifestClient(httpClient, it.manifestUrl, json) }
        val rawRefs = addons.flatMap { addon ->
            addon.manifest.catalogs
                .filter { it.supportsSearch() }
                .filter { typeFilter == null || it.type.equals(typeFilter, true) }
                .map { cat ->
                    CatalogRef(
                        key = CatalogOrganizer.keyOf(addon.id, cat.type, cat.id),
                        addonId = addon.id,
                        addonName = addon.manifest.name,
                        catalogId = cat.id,
                        type = cat.type,
                        originalName = cat.name,
                        requiresExtra = cat.requiresExtra(),
                        supportsSearch = true,
                    )
                }
        }
        // Sort & rename search catalogs, but never silently drop search results for catalogs hidden on Home.
        val allOrderedRefs = CatalogOrganizer.sortAndFilter(rawRefs, catalogConfig, includeHidden = true)
        val orderedRefs = filterOutCooldownRefs(allOrderedRefs, forceRefresh = forceRefresh)
        val skippedCooldown = orderedRefs.size < allOrderedRefs.size
        val errorsByIndex = ConcurrentHashMap<Int, String>()
        val failedRefs = ConcurrentHashMap<Int, CatalogRef>()
        val sectionsByIndex = ConcurrentHashMap<Int, AddonSearchSection>()
        val searchPermits = Semaphore(DISCOVER_CATALOG_CONCURRENCY)
        val doneChannel = Channel<Int>(capacity = orderedRefs.size.coerceAtLeast(1))
        var emittedFirst = false
        var lastEmitNs = 0L

        coroutineScope {
            orderedRefs.forEachIndexed { idx, ref ->
                launch {
                    searchPermits.withPermit {
                        val addon = addonsById[ref.addonId]
                        val client = clientsByAddon[ref.addonId]
                        if (addon != null && client != null) {
                            fetchCatalogShared(
                                addon = addon,
                                client = client,
                                type = ref.type,
                                catalogId = ref.catalogId,
                                searchQuery = clean,
                                forceRefresh = forceRefresh,
                            ).fold(
                                onSuccess = { rawItems ->
                                    val unique = rawItems.distinctBy { "${it.kind}_${it.id}" }
                                    if (unique.isNotEmpty()) {
                                        sectionsByIndex[idx] = AddonSearchSection(
                                            id = ref.key,
                                            addonId = addon.id,
                                            addonName = addon.manifest.name,
                                            catalogId = ref.catalogId,
                                            catalogName = CatalogOrganizer.resolveTitle(ref, catalogConfig),
                                            mediaType = ref.type,
                                            items = unique,
                                            posterShape = dominantPosterShapeOf(unique),
                                        )
                                    }
                                },
                                onFailure = { err ->
                                    if (err is CancellationException) throw err
                                    failedRefs[idx] = ref
                                    errorsByIndex[idx] = "${addon.manifest.name} (${ref.originalName}): ${err.message ?: "search failed"}"
                                },
                            )
                        }
                    }
                    doneChannel.trySend(idx)
                }
            }
            repeat(orderedRefs.size) { completed ->
                doneChannel.receive()
                if (onPartial != null && sectionsByIndex.isNotEmpty() && completed < orderedRefs.size - 1) {
                    val now = System.nanoTime()
                    if (!emittedFirst || now - lastEmitNs >= PROGRESSIVE_EMIT_INTERVAL_NS) {
                        emittedFirst = true
                        lastEmitNs = now
                        onPartial(
                            AddonGroupedResult(
                                sections = sectionsByIndex.entries.sortedBy { it.key }.map { it.value },
                                errors = errorsByIndex.entries.sortedBy { it.key }.map { it.value },
                            ),
                        )
                    }
                }
            }
        }
        doneChannel.close()
        retryFailedGroupedCatalogs(
            initialFailed = failedRefs,
            startEpoch = startEpoch,
            addonsById = addonsById,
            clientsByAddon = clientsByAddon,
            catalogConfig = catalogConfig,
            searchQuery = clean,
            genreLookup = { null },
            errorSuffix = "search failed",
            sectionsByIndex = sectionsByIndex,
            errorsByIndex = errorsByIndex,
            onPartial = onPartial,
        )
        val result = AddonGroupedResult(
            sections = sectionsByIndex.entries.sortedBy { it.key }.map { it.value },
            errors = errorsByIndex.entries.sortedBy { it.key }.map { it.value },
        )
        val searchTtl = when {
            skippedCooldown -> SHORT_ERROR_CACHE_TTL_NS
            result.sections.isNotEmpty() && result.errors.isEmpty() -> SEARCH_TTL_NS
            result.errors.isEmpty() -> NEGATIVE_CACHE_TTL_NS
            else -> SHORT_ERROR_CACHE_TTL_NS
        }
        if (cacheEpoch.get() == startEpoch) {
            searchCache.put(cacheKey, result, searchTtl)
        }
        result
    }

    suspend fun search(query: String, typeFilter: String? = null): List<MediaItem> =
        searchGrouped(query, typeFilter).sections
            .flatMap { it.items }
            .distinctBy { "${it.kind}_${it.id}" }

    suspend fun fetchMeta(type: String, id: String, preferredAddonId: String? = null): MediaItem? =
        fetchMetaProgressive(type = type, id = id, preferredAddonId = preferredAddonId, onPartial = {})

    /**
     * Strict addon-only metadata resolution across movies, series, and anime:
     * - App supplies ZERO metadata (never falls back to catalog stubs or TMDB).
     * - Healthy addons sort ahead of addons currently in HTTP 429 / transient-outage cooldown.
     * - Priority #0 is the addon whose catalog the item came from ([preferredAddonId]),
     *   followed by pinned addons, explicit `idPrefixes` matches, and direct type matches.
     * - Sequential quota-safe resolution: stops immediately on a rich `/meta/` response (saving 2x-4x
     *   addon quota vs firing every metadata addon in parallel). On sparse meta, emits partial data
     *   immediately and checks at most 1 fallback addon (plus additional addons if a series has 0 episodes).
     * - Deduplicates concurrent in-flight lookups for the same key across Home Hero and Details.
     */
    suspend fun fetchMetaProgressive(
        type: String,
        id: String,
        altIds: List<String> = emptyList(),
        forceRefresh: Boolean = false,
        preferredAddonId: String? = null,
        hedgeDelayMs: Long = HedgedMetaResolver.DEFAULT_HEDGE_DELAY_MS,
        onErrors: (List<String>) -> Unit = {},
        onPartial: suspend (MediaItem) -> Unit,
    ): MediaItem? = withContext(Dispatchers.IO) {
        if (forceRefresh) resetNetworkConnections()
        ensureOriginAddonsLoaded()
        val cleanId = id.trim()
        val cleanType = MetaCachePolicy.normalizeRouteMediaType(type, cleanId)
        val addons = installedAddons.first().filter { it.enabled }
        val cached = getCachedItem(cleanId)
        val effectivePreferredAddonId = preferredAddonId?.trim()?.takeIf { it.isNotEmpty() && it != "local" }
            ?: catalogOriginAddonIds[cleanId]?.takeIf { it.isNotBlank() }
            ?: cached?.sourceId?.trim()?.takeIf { it.isNotEmpty() && it != "local" }
        val cleanAltIds = (altIds + listOfNotNull(cached?.imdbId))
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.equals(cleanId, ignoreCase = true) }
            .distinct()
        val metaKey = "${addonSignature(addons)}::$cleanType::$cleanId::${effectivePreferredAddonId.orEmpty()}"
        if (!forceRefresh) {
            metaCache.get(metaKey)?.let { hit ->
                val hitItem = hit.item
                if (hitItem != null && MetaCachePolicy.shouldServeCached(cleanType, hitItem, hit.errors.size)) {
                    if (isMetaIncomplete(cleanType, hitItem) && hit.errors.isNotEmpty()) {
                        onErrors(hit.errors)
                    }
                    onPartial(hitItem)
                    return@withContext hitItem
                } else {
                    metaCache.remove(metaKey)
                }
            }
        }

        val targets = buildMetaTargets(
            addons = addons,
            type = cleanType,
            queryId = cleanId,
            effectivePreferredAddonId = effectivePreferredAddonId,
        )
        if (targets.isEmpty() && cleanAltIds.isEmpty()) {
            val msg = "No enabled metadata addon supports $cleanType / $cleanId."
            Log.w("MythosMeta", msg)
            onErrors(listOf(msg))
            return@withContext null
        }

        if (!forceRefresh) {
            val created = InFlightMetaCall().apply { listeners += onPartial }
            val (shared, isOwner, priorPartial) = inFlightMetaMutex.withLock {
                val existing = inFlightMeta[metaKey]
                if (existing != null && !existing.deferred.isCompleted) {
                    existing.listeners += onPartial
                    Triple(existing, false, existing.lastPartial)
                } else {
                    inFlightMeta[metaKey] = created
                    Triple(created, true, null)
                }
            }
            if (!isOwner) {
                if (priorPartial != null) {
                    onPartial(priorPartial)
                }
                val outcome = try {
                    shared.deferred.await()
                } finally {
                    shared.listeners.remove(onPartial)
                }
                val incomplete = outcome.item != null && isMetaIncomplete(cleanType, outcome.item)
                if ((outcome.item == null || incomplete) && outcome.errors.isNotEmpty()) {
                    onErrors(outcome.errors)
                }
                if (outcome.item != null && outcome.item != priorPartial) {
                    onPartial(outcome.item)
                }
                return@withContext outcome.item
            }
            repoScope.launch {
                try {
                    val outcome = resolveMetaSequential(
                        addons = addons,
                        type = cleanType,
                        id = cleanId,
                        altIds = cleanAltIds,
                        metaKey = metaKey,
                        targets = targets,
                        forceRefresh = false,
                        hedgeDelayMs = hedgeDelayMs,
                        onPartial = { partial ->
                            created.lastPartial = partial
                            created.listeners.forEach { listener ->
                                try {
                                    listener(partial)
                                } catch (ce: CancellationException) {
                                    // A single departing UI listener must not abort shared metadata resolution.
                                } catch (_: Throwable) {
                                }
                            }
                        },
                    )
                    created.deferred.complete(outcome)
                } catch (ce: CancellationException) {
                    created.deferred.complete(MetaFetchOutcome(null, emptyList()))
                    throw ce
                } catch (t: Throwable) {
                    created.deferred.complete(MetaFetchOutcome(null, listOf(t.message ?: "Metadata fetch failed")))
                } finally {
                    inFlightMetaMutex.withLock {
                        if (inFlightMeta[metaKey] === created) inFlightMeta.remove(metaKey)
                    }
                }
            }
            val outcome = try {
                created.deferred.await()
            } finally {
                created.listeners.remove(onPartial)
            }
            val incomplete = outcome.item != null && isMetaIncomplete(cleanType, outcome.item)
            if ((outcome.item == null || incomplete) && outcome.errors.isNotEmpty()) {
                onErrors(outcome.errors)
            }
            return@withContext outcome.item
        }

        val outcome = resolveMetaSequential(
            addons = addons,
            type = cleanType,
            id = cleanId,
            altIds = cleanAltIds,
            metaKey = metaKey,
            targets = targets,
            forceRefresh = true,
            hedgeDelayMs = hedgeDelayMs,
            onPartial = onPartial,
        )
        val incomplete = outcome.item != null && isMetaIncomplete(cleanType, outcome.item)
        if ((outcome.item == null || incomplete) && outcome.errors.isNotEmpty()) {
            onErrors(outcome.errors)
        }
        outcome.item
    }

    private fun buildMetaTargets(
        addons: List<InstalledAddon>,
        type: String,
        queryId: String,
        effectivePreferredAddonId: String?,
    ): List<Triple<InstalledAddon, String, Boolean>> {
        val cleanType = MetaCachePolicy.normalizeRouteMediaType(type, queryId)
        val normalizedSeriesType = if (cleanType == "anime" || cleanType == "tv") "series" else null
        val directTargets = addons
            .filter { it.manifest.supportsResource("meta", cleanType, queryId) }
            .map { Triple(it, cleanType, true) }
        val directAddonIds = directTargets.mapTo(HashSet()) { it.first.id }
        val seriesFallbackTargets = if (normalizedSeriesType != null) {
            addons
                .filter { it.id !in directAddonIds && it.manifest.supportsResource("meta", normalizedSeriesType, queryId) }
                .map { Triple(it, normalizedSeriesType, false) }
        } else {
            emptyList()
        }
        val combined = directTargets + seriesFallbackTargets
        val combinedIds = combined.mapTo(HashSet()) { it.first.id }
        // Always retain the item's own origin catalog addon when it exposes `meta` even if its
        // manifest omitted or narrowed `idPrefixes` for its own custom catalog IDs.
        val originAddonFallback = if (effectivePreferredAddonId != null && effectivePreferredAddonId !in combinedIds) {
            addons.filter { it.id == effectivePreferredAddonId && it.manifest.supportsResource("meta") }
                .map { addon ->
                    val fallbackType = when {
                        addon.manifest.supportsResource("meta", cleanType) -> cleanType
                        normalizedSeriesType != null && addon.manifest.supportsResource("meta", normalizedSeriesType) -> normalizedSeriesType
                        else -> cleanType
                    }
                    Triple(addon, fallbackType, fallbackType == cleanType)
                }
        } else {
            emptyList()
        }
        val unsortedTargets = combined + originAddonFallback
        // Strict addon metadata priority:
        // 0) Healthy addons ahead of addons currently in 429 / repeated-transient cooldown.
        // 1) The catalog addon the user actually selected (`effectivePreferredAddonId`).
        // 2) User-pinned addons.
        // 3) Explicit matching `idPrefixes` (e.g. Cinemeta `["tt"]`, TMDB `["tmdb:"]`) before catch-all
        //    addons with empty `idPrefixes` (e.g. Anime Kitsu, which 404s on non-anime `tt...`/`tmdb:...`).
        // 4) Direct resource type match before `anime`/`tv` -> `series` fallback.
        // 5) Alphabetical tiebreaker.
        val nowMs = System.currentTimeMillis()
        return unsortedTargets.sortedWith(
            compareBy<Triple<InstalledAddon, String, Boolean>>(
                { if (healthTracker.isInCooldown(it.first.id, nowMs, AddonHealthTracker.RESOURCE_META)) 1 else 0 },
                { if (effectivePreferredAddonId != null && it.first.id == effectivePreferredAddonId) 0 else 1 },
                { if (it.first.isPinned) 0 else 1 },
                { if (it.first.manifest.hasExplicitPrefixMatch("meta", it.second, queryId)) 0 else 1 },
                { if (it.third) 0 else 1 },
                { it.first.manifest.name.lowercase(Locale.ROOT) },
            ),
        )
    }

    private suspend fun fetchMetaWithAnimeSeriesFallback(
        addon: InstalledAddon,
        effectiveType: String,
        queryId: String,
        forceRefresh: Boolean,
    ): Pair<MediaItem?, String?> {
        val client = AddonManifestClient(httpClient, addon.manifestUrl, json)
        val primaryRes = client.fetchMeta(
            type = effectiveType,
            id = queryId,
            sourceId = addon.id,
            sourceName = addon.manifest.name,
            forceRefresh = forceRefresh,
        )
        primaryRes.onSuccess {
            healthTracker.recordSuccess(addon.id, AddonHealthTracker.RESOURCE_META)
            return it to null
        }
        val err = primaryRes.exceptionOrNull()
        if (err is CancellationException) throw err
        // Common Stremio addon quirk: addon serves `series` instead of `anime` and returns 404 or 400 ("bad params" on Xperience).
        val isAnimeNotFound = (effectiveType.equals("anime", true) || effectiveType.equals("tv", true)) &&
            ((err is AddonHttpException && (err.statusCode == 404 || err.statusCode == 400)) || err?.message?.startsWith("No metadata returned") == true) &&
            addon.manifest.supportsResource("meta", "series", queryId)
        if (isAnimeNotFound) {
            val retryRes = client.fetchMeta(
                type = "series",
                id = queryId,
                sourceId = addon.id,
                sourceName = addon.manifest.name,
                forceRefresh = forceRefresh,
            )
            retryRes.fold(
                onSuccess = {
                    healthTracker.recordSuccess(addon.id, AddonHealthTracker.RESOURCE_META)
                    return it to null
                },
                onFailure = { retryErr ->
                    if (retryErr is CancellationException) throw retryErr
                    healthTracker.recordFailure(addon.id, retryErr, resource = AddonHealthTracker.RESOURCE_META)
                    return null to "${addon.manifest.name}: ${retryErr.message ?: "failed"}"
                },
            )
        }
        if (err != null) healthTracker.recordFailure(addon.id, err, resource = AddonHealthTracker.RESOURCE_META)
        return null to "${addon.manifest.name}: ${err?.message ?: "failed"}"
    }

    private suspend fun resolveMetaSequential(
        addons: List<InstalledAddon>,
        type: String,
        id: String,
        altIds: List<String>,
        metaKey: String,
        targets: List<Triple<InstalledAddon, String, Boolean>>,
        forceRefresh: Boolean,
        hedgeDelayMs: Long,
        onPartial: suspend (MediaItem) -> Unit,
    ): MetaFetchOutcome {
        val startEpoch = cacheEpoch.get()
        var emittedItem: MediaItem? = null
        val allErrors = mutableListOf<String>()

        fun isMetaRich(item: MediaItem): Boolean = MetaCachePolicy.isRich(type, item)

        fun hasRequiredEpisodes(item: MediaItem): Boolean = MetaCachePolicy.hasRequiredEpisodes(type, item)

        val (pass1Winner, pass1Errors) = HedgedMetaResolver.resolve(
            targets = targets,
            hedgeDelayMs = hedgeDelayMs,
            enrichTimeoutMs = HedgedMetaResolver.DEFAULT_ENRICH_TIMEOUT_MS,
            maxActive = HedgedMetaResolver.DEFAULT_MAX_ACTIVE,
            maxEnrichFallbacks = MAX_META_ENRICH_FALLBACKS,
            isRich = ::isMetaRich,
            hasEpisodes = ::hasRequiredEpisodes,
            mergeEnrich = { primary, secondary -> MetaMerger.mergePreservePrimary(primary, secondary) },
            mergeEpisodes = { primary, episodesSource -> MetaMerger.mergeSeriesFallbackLikeNuvio(primary, episodesSource) },
            onPartial = { sparse ->
                val partial = normalizeAnimeKind(type, sparse)
                cacheItem(partial)
                emittedItem = partial
                onPartial(partial)
            },
            fetch = { (addon, effectiveType, _) ->
                fetchMetaWithAnimeSeriesFallback(addon, effectiveType, id, forceRefresh)
            },
        )
        allErrors += pass1Errors

        var bestWinner = pass1Winner

        // Nuvio-faithful altId / IMDb pivot: if Pass 1 failed or returned sparse meta (e.g. missing real backdrop
        // from a `tmdb:` / `kitsu:` addon) and we know an IMDb id (either from catalog or discovered inside Pass 1),
        // run Pass 2 against IMDb-capable addons (e.g. Cinemeta / AIOMetadata) and fill ONLY missing fields.
        if (bestWinner == null || !isMetaRich(bestWinner)) {
            val pivotIds = (listOfNotNull(bestWinner?.imdbId) + altIds)
                .map { it.trim() }
                .filter { it.isNotEmpty() && !it.equals(id, ignoreCase = true) }
                .distinct()
            val queriedPairs = targets.mapTo(HashSet()) { Triple(it.first.id, it.second, id) }
            for (pivotId in pivotIds) {
                val currentBase = bestWinner
                if (currentBase != null && isMetaRich(currentBase)) break
                val pivotTargets = buildMetaTargets(
                    addons = addons,
                    type = type,
                    queryId = pivotId,
                    effectivePreferredAddonId = null,
                ).filter { (addon, effectiveType, _) ->
                    Triple(addon.id, effectiveType, pivotId) !in queriedPairs
                }
                if (pivotTargets.isEmpty()) continue
                pivotTargets.forEach { (addon, effectiveType, _) ->
                    queriedPairs += Triple(addon.id, effectiveType, pivotId)
                }
                val (pass2Winner, pass2Errors) = HedgedMetaResolver.resolve(
                    targets = pivotTargets,
                    hedgeDelayMs = hedgeDelayMs,
                    enrichTimeoutMs = HedgedMetaResolver.DEFAULT_ENRICH_TIMEOUT_MS,
                    maxActive = HedgedMetaResolver.DEFAULT_MAX_ACTIVE,
                    maxEnrichFallbacks = MAX_META_ENRICH_FALLBACKS,
                    isRich = ::isMetaRich,
                    hasEpisodes = ::hasRequiredEpisodes,
                    mergeEnrich = { primary, secondary -> MetaMerger.mergePreservePrimary(primary, secondary) },
                    mergeEpisodes = { primary, episodesSource -> MetaMerger.mergeSeriesFallbackLikeNuvio(primary, episodesSource) },
                    onPartial = { sparse ->
                        val merged = if (currentBase != null) {
                            MetaMerger.mergePreservePrimary(currentBase, sparse)
                        } else {
                            sparse
                        }
                        val partial = normalizeAnimeKind(type, merged)
                        cacheItem(partial)
                        emittedItem = partial
                        onPartial(partial)
                    },
                    fetch = { (addon, effectiveType, _) ->
                        fetchMetaWithAnimeSeriesFallback(addon, effectiveType, pivotId, forceRefresh)
                    },
                )
                allErrors += pass2Errors
                if (pass2Winner != null) {
                    bestWinner = if (currentBase == null) {
                        pass2Winner
                    } else if (!hasRequiredEpisodes(currentBase) && hasRequiredEpisodes(pass2Winner)) {
                        MetaMerger.mergeSeriesFallbackLikeNuvio(currentBase, pass2Winner)
                    } else {
                        MetaMerger.mergePreservePrimary(currentBase, pass2Winner)
                    }
                }
            }
        }

        val winner = bestWinner ?: run {
            if (allErrors.isEmpty()) {
                val altSuffix = if (altIds.isNotEmpty()) " (or ${altIds.joinToString(", ")})" else ""
                allErrors += "No enabled metadata addon supports $type / $id$altSuffix."
            }
            Log.w("MythosMeta", "Meta FAILED for $type/$id: ${allErrors.joinToString(" | ")}")
            return MetaFetchOutcome(null, allErrors.toList())
        }
        val finalMeta = normalizeAnimeKind(type, winner)
        cacheItem(finalMeta)
        if (emittedItem == null || finalMeta != emittedItem) {
            onPartial(finalMeta)
        }
        val hasDistinctBg = ArtworkPolicy.hasRealBackdrop(finalMeta.backdropUrl, finalMeta.posterUrl)
        val hasEps = hasRequiredEpisodes(finalMeta)
        if ((!hasDistinctBg || !hasEps) && allErrors.isNotEmpty()) {
            Log.w(
                "MythosMeta",
                "Meta INCOMPLETE for $type/$id (hasBg=$hasDistinctBg, hasEps=$hasEps): ${allErrors.joinToString(" | ")}",
            )
        }
        val outcome = MetaFetchOutcome(finalMeta, allErrors.toList())
        val ttl = MetaCachePolicy.classifyCacheTtlNs(type, finalMeta, allErrors.size)
        if (ttl != null && cacheEpoch.get() == startEpoch) {
            metaCache.put(metaKey, outcome, ttl)
        }
        return outcome
    }

    private fun normalizeAnimeKind(type: String, item: MediaItem): MediaItem =
        if (type.equals("anime", true) && item.kind == MediaKind.SERIES) item.copy(kind = MediaKind.ANIME) else item

    private data class AddonQueryTarget(
        val addon: InstalledAddon,
        val effectiveType: String,
        val effectiveId: String,
    )

    /**
     * Exact Nuvio-faithful target matcher for `meta`, `stream`, and `subtitles`:
     * - Checks exact `type` first, AND maps `anime`/`tv` -> `series` fallback so movie/series addons
     *   (Torrentio, Comet, MediaFusion, WebStreamr, AIOStreams, OpenSubtitles, Cinemeta) still work on anime!
     * - Checks primary `id` first, then any `altIds` (e.g., `tmdb:` <-> `imdbId`) ONLY for addons that
     *   didn't already match an earlier ID, so every addon is queried at most once with its supported prefix.
     */
    private fun resolveAddonTargets(
        addons: List<InstalledAddon>,
        resourceName: String,
        type: String,
        ids: List<String>,
    ): List<AddonQueryTarget> {
        val cleanIds = ids.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (cleanIds.isEmpty()) return emptyList()
        val cleanType = AddonManifestClient.normalizeAddonType(type, cleanIds.first())
        val seriesFallback = if (cleanType == "anime" || cleanType == "tv") "series" else null
        val seenAddonIds = HashSet<String>()
        val targets = mutableListOf<AddonQueryTarget>()
        for (candidateId in cleanIds) {
            for (addon in addons) {
                if (addon.id in seenAddonIds) continue
                if (addon.manifest.supportsResource(resourceName, cleanType, candidateId)) {
                    seenAddonIds += addon.id
                    targets += AddonQueryTarget(addon, cleanType, candidateId)
                }
            }
            if (seriesFallback != null) {
                for (addon in addons) {
                    if (addon.id in seenAddonIds) continue
                    if (addon.manifest.supportsResource(resourceName, seriesFallback, candidateId)) {
                        seenAddonIds += addon.id
                        targets += AddonQueryTarget(addon, seriesFallback, candidateId)
                    }
                }
            }
        }
        return targets
    }

    /**
     * Exact Nuvio `StreamsRepository` + `StreamSearchSessions` progressive stream fetching:
     * - Reuses completed sessions within 15 min TTL (max 12) unless [forceRefresh] is true.
     * - Launches all compatible stream addons concurrently and emits snapshots via [onPartial]
     *   the instant each addon responds, so fast addons appear immediately without waiting for slow ones.
     */
    suspend fun fetchStreamsProgressive(
        type: String,
        id: String,
        altIds: List<String> = emptyList(),
        forceRefresh: Boolean = false,
        profileId: String = "default",
        onPartial: suspend (AddonStreamsFetchResult) -> Unit,
    ): AddonStreamsFetchResult = withContext(Dispatchers.IO) {
        if (forceRefresh) resetNetworkConnections()
        val cleanId = id.trim()
        val cleanType = AddonManifestClient.normalizeAddonType(type, cleanId)
        val cleanAltIds = altIds.map { it.trim() }.filter { it.isNotEmpty() && it != cleanId }.distinct()
        val addons = installedAddons.first().filter { it.enabled }
        val enabledStreamAddons = addons.count { it.manifest.supportsResource("stream") }
        val targets = resolveAddonTargets(addons, "stream", cleanType, listOf(cleanId) + cleanAltIds)
        if (targets.isEmpty()) {
            return@withContext AddonStreamsFetchResult(
                bundle = AddonStreamBundle(),
                errors = emptyList(),
                queriedAddonCount = 0,
                enabledStreamAddonCount = enabledStreamAddons,
            )
        }
        val sessionKey = StreamSessionKey(
            profileId = profileId.ifBlank { "default" },
            type = cleanType,
            videoId = cleanId,
            altIdsKey = cleanAltIds.joinToString(","),
            sourceConfig = targets.joinToString("|") { "${it.addon.id}@${it.addon.manifestUrl}:${it.effectiveType}:${it.effectiveId}" },
        )
        if (forceRefresh) {
            streamSessionsMutex.withLock {
                synchronized(streamSessions) { streamSessions.remove(sessionKey) }
            }
        } else {
            val cached = streamSessionsMutex.withLock {
                synchronized(streamSessions) {
                    val now = System.nanoTime()
                    streamSessions.entries.removeAll { it.value.expiresAtNs <= now }
                    streamSessions[sessionKey]?.value
                }
            }
            if (cached != null) {
                onPartial(cached)
                return@withContext cached
            }
        }
        val queriedAddons = targets.map { it.addon.id to it.addon.manifest.name }
        val remainingAddonIds = targets.mapTo(linkedSetOf()) { it.addon.id }
        val channel = Channel<Triple<String, AddonStreamBundle, String?>>(capacity = targets.size)
        val accumulatedPlayable = mutableListOf<StreamCandidate>()
        val accumulatedExternal = mutableListOf<AddonExternalLink>()
        val accumulatedSkipped = mutableListOf<String>()
        val accumulatedErrors = mutableListOf<String>()

        // Emit initial roster immediately so addon filter tabs appear while addons are still loading (Nuvio StreamsRepository parity).
        onPartial(
            AddonStreamsFetchResult(
                bundle = AddonStreamBundle(),
                errors = emptyList(),
                queriedAddonCount = targets.size,
                enabledStreamAddonCount = enabledStreamAddons,
                queriedAddons = queriedAddons,
                loadingAddonIds = remainingAddonIds.toSet(),
            ),
        )

        coroutineScope {
            targets.forEach { target ->
                launch {
                    val client = AddonManifestClient(httpClient, target.addon.manifestUrl, json)
                    val pair = client.fetchStreamBundle(
                        type = target.effectiveType,
                        id = target.effectiveId,
                        addonName = target.addon.manifest.name,
                        providerId = target.addon.id,
                        forceRefresh = forceRefresh,
                    ).fold(
                        onSuccess = {
                            healthTracker.recordSuccess(target.addon.id, AddonHealthTracker.RESOURCE_STREAM)
                            it to null
                        },
                        onFailure = { err ->
                            if (err is CancellationException) throw err
                            healthTracker.recordFailure(target.addon.id, err, resource = AddonHealthTracker.RESOURCE_STREAM)
                            AddonStreamBundle() to "${target.addon.manifest.name}: ${err.message ?: "failed"}"
                        },
                    )
                    channel.send(Triple(target.addon.id, pair.first, pair.second))
                }
            }
            repeat(targets.size) {
                val (addonId, bundle, error) = channel.receive()
                remainingAddonIds.remove(addonId)
                accumulatedPlayable += bundle.directPlayable
                accumulatedExternal += bundle.externalLinks
                accumulatedSkipped += bundle.skippedP2pHashes
                if (error != null) accumulatedErrors += error
                onPartial(
                    AddonStreamsFetchResult(
                        bundle = AddonStreamBundle(
                            directPlayable = accumulatedPlayable.toList(),
                            externalLinks = accumulatedExternal.toList(),
                            skippedP2pHashes = accumulatedSkipped.toList(),
                        ),
                        errors = accumulatedErrors.toList(),
                        queriedAddonCount = targets.size,
                        enabledStreamAddonCount = enabledStreamAddons,
                        queriedAddons = queriedAddons,
                        loadingAddonIds = remainingAddonIds.toSet(),
                    ),
                )
            }
        }
        channel.close()
        val finalResult = AddonStreamsFetchResult(
            bundle = AddonStreamBundle(
                directPlayable = accumulatedPlayable.toList(),
                externalLinks = accumulatedExternal.toList(),
                skippedP2pHashes = accumulatedSkipped.toList(),
            ),
            errors = accumulatedErrors.toList(),
            queriedAddonCount = targets.size,
            enabledStreamAddonCount = enabledStreamAddons,
            queriedAddons = queriedAddons,
            loadingAddonIds = emptySet(),
        )
        // Cache stream results for 15m; cache clean 0-result responses (no errors) for 60s
        // so immediately reopening an obscure title doesn't re-scrape every stream addon.
        val hasResults = finalResult.bundle.directPlayable.isNotEmpty() || finalResult.bundle.externalLinks.isNotEmpty()
        val sessionTtlNs = when {
            hasResults -> STREAM_SESSION_TTL_NS
            finalResult.errors.isEmpty() -> SHORT_ERROR_CACHE_TTL_NS
            else -> 0L
        }
        if (sessionTtlNs > 0L) {
            streamSessionsMutex.withLock {
                synchronized(streamSessions) {
                    streamSessions[sessionKey] = TimedEntry(finalResult, System.nanoTime() + sessionTtlNs)
                }
            }
        }
        finalResult
    }

    suspend fun fetchStreamsWithErrors(
        type: String,
        id: String,
        altIds: List<String> = emptyList(),
    ): AddonStreamsFetchResult = fetchStreamsProgressive(type, id, altIds) {}

    suspend fun fetchStreams(type: String, id: String, altIds: List<String> = emptyList()): AddonStreamBundle =
        fetchStreamsWithErrors(type, id, altIds).bundle

    suspend fun fetchSubtitles(
        type: String,
        id: String,
        altIds: List<String> = emptyList(),
        forceRefresh: Boolean = false,
    ): List<AddonSubtitleDto> = withContext(Dispatchers.IO) {
        val startEpoch = cacheEpoch.get()
        val addons = installedAddons.first().filter { it.enabled }
        if (addons.isEmpty()) return@withContext emptyList()
        val allIds = (listOf(id) + altIds).map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (allIds.isEmpty()) return@withContext emptyList()
        val cleanType = AddonManifestClient.normalizeAddonType(type, allIds.first())
        val subKey = "${addonSignature(addons)}::$cleanType::${allIds.joinToString(",")}"
        if (!forceRefresh) {
            subtitleCache.get(subKey)?.let { return@withContext it }
        }

        val targets = resolveAddonTargets(addons, "subtitles", cleanType, allIds)
        if (targets.isEmpty()) return@withContext emptyList()
        val hadFailure = AtomicBoolean(false)
        val subs = coroutineScope {
            targets.map { target ->
                async {
                    val client = AddonManifestClient(httpClient, target.addon.manifestUrl, json)
                    client.fetchSubtitles(target.effectiveType, target.effectiveId, forceRefresh = forceRefresh).fold(
                        onSuccess = {
                            healthTracker.recordSuccess(target.addon.id, AddonHealthTracker.RESOURCE_SUBTITLES)
                            it
                        },
                        onFailure = { err ->
                            if (err is CancellationException) throw err
                            healthTracker.recordFailure(target.addon.id, err, resource = AddonHealthTracker.RESOURCE_SUBTITLES)
                            hadFailure.set(true)
                            emptyList()
                        },
                    )
                }
            }.awaitAll().flatten()
        }
        if (cacheEpoch.get() == startEpoch) {
            if (subs.isNotEmpty()) {
                subtitleCache.put(subKey, subs, CATALOG_TTL_NS)
            } else if (!hadFailure.get()) {
                subtitleCache.put(subKey, emptyList(), SHORT_ERROR_CACHE_TTL_NS)
            }
        }
        subs
    }

    private fun normalizeManifestUrl(input: String): String =
        AddonManifestClient.normalizeManifestUrl(input)

    companion object {
        private const val MAX_CACHE_ITEMS = 400
        private const val MAX_MANIFEST_CACHE_ENTRIES = 64
        private const val MAX_STREAM_SESSIONS = 12
        private const val HOME_SNAPSHOT_SCHEMA_VERSION = 2
        private const val HOME_SNAPSHOT_MAX_RAILS = 32
        private const val HOME_SNAPSHOT_MAX_ITEMS_PER_RAIL = 18
        private const val STREAM_SESSION_TTL_NS = 15L * 60L * 1_000_000_000L
        private const val NETWORK_RESET_MIN_INTERVAL_NS = 2L * 1_000_000_000L
        private const val HOME_CATALOG_CONCURRENCY = 5
        private const val HOME_SNAPSHOT_FRESH_MS = 3L * 60L * 1_000L
        private const val ORIGIN_PERSIST_DEBOUNCE_MS = 2_000L
        private val RECOVERY_PASS_DELAYS_MS = longArrayOf(1_000L, 2_200L, 3_500L)
        private val RECOVERY_PASS_CONCURRENCY = intArrayOf(2, 1, 1)
        private const val DISCOVER_CATALOG_CONCURRENCY = 5
        private const val PROGRESSIVE_EMIT_INTERVAL_NS = 180_000_000L
        private const val MAX_META_ENRICH_FALLBACKS = HedgedMetaResolver.DEFAULT_MAX_ENRICH_FALLBACKS
        private const val CATALOG_TTL_NS = 15L * 60L * 1_000_000_000L
        private const val SEARCH_TTL_NS = 10L * 60L * 1_000_000_000L
        private const val NEGATIVE_CACHE_TTL_NS = 5L * 60L * 1_000_000_000L
        private const val SHORT_ERROR_CACHE_TTL_NS = 60L * 1_000_000_000L
        private const val SHORT_HOME_ERROR_TTL_NS = 20L * 1_000_000_000L
    }
}
