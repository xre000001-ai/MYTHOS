package app.mythos.data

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
import app.mythos.core.sources.remote.AddonDiagnosticStep
import app.mythos.core.sources.remote.AddonHealthTracker
import app.mythos.core.sources.remote.AddonManifestClient
import app.mythos.core.sources.remote.HedgedMetaResolver
import app.mythos.core.sources.remote.TimedCache
import app.mythos.core.model.StreamCandidate
import app.mythos.core.sources.remote.AddonExternalLink
import app.mythos.core.sources.remote.AddonStreamBundle
import app.mythos.core.sources.remote.AddonSubtitleDto
import app.mythos.core.sources.remote.MetaMerger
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
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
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
    private val sourceDao: SourceDao,
    private val httpClient: HttpClient,
    private val json: Json,
) {
    private data class TimedEntry<T>(val value: T, val expiresAtNs: Long)

    private val itemCacheLock = Any()
    private val itemCache = object : LinkedHashMap<String, MediaItem>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, MediaItem>?): Boolean =
            size > MAX_CACHE_ITEMS
    }
    // Remembers the FIRST catalog addon that provided each mediaId (never overwritten by meta fallbacks
    // or unrelated concurrent rails) so Continue Watching / Library / Collection still respect origin priority.
    private val catalogOriginAddonIds = ConcurrentHashMap<String, String>()
    private val homeCache = TimedCache<String, HomeAddonResult>(maxEntries = 16)
    private val browseCache = TimedCache<String, AddonGroupedResult>(maxEntries = 32)
    private val singleCatalogCache = TimedCache<String, AddonSearchSection>(maxEntries = 32)
    private val searchCache = TimedCache<String, AddonGroupedResult>(maxEntries = 64)
    private val catalogItemCache = TimedCache<String, List<MediaItem>>(maxEntries = 160)
    private val metaCache = TimedCache<String, MediaItem>(maxEntries = 96)
    private val subtitleCache = TimedCache<String, List<AddonSubtitleDto>>(maxEntries = 96)
    private val healthTracker = AddonHealthTracker()

    private data class MetaFetchOutcome(val item: MediaItem?, val errors: List<String>)
    private val repoScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val inFlightMetaMutex = Mutex()
    private val inFlightMeta = mutableMapOf<String, CompletableDeferred<MetaFetchOutcome>>()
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
        val healthy = refs.filterNot { healthTracker.isInCooldown(it.addonId, nowMs) }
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
                            healthTracker.recordSuccess(addon.id)
                            items.forEach { cacheItem(it, fromCatalog = true) }
                            val ttl = when {
                                items.isEmpty() -> NEGATIVE_CACHE_TTL_NS
                                cleanSearch != null -> SEARCH_TTL_NS
                                else -> CATALOG_TTL_NS
                            }
                            catalogItemCache.put(key, items, ttl)
                        },
                        onFailure = { err ->
                            if (err is CancellationException) throw err
                            healthTracker.recordFailure(addon.id, err)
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
        val res = client.fetchCatalog(
            type = type,
            catalogId = catalogId,
            searchQuery = cleanSearch,
            genre = cleanGenre,
            skip = safeSkip,
            sourceId = addon.id,
            sourceName = addon.manifest.name,
            forceRefresh = true,
        )
        res.fold(
            onSuccess = { items ->
                healthTracker.recordSuccess(addon.id)
                items.forEach { cacheItem(it, fromCatalog = true) }
                val ttl = when {
                    items.isEmpty() -> NEGATIVE_CACHE_TTL_NS
                    cleanSearch != null -> SEARCH_TTL_NS
                    else -> CATALOG_TTL_NS
                }
                catalogItemCache.put(key, items, ttl)
            },
            onFailure = { err ->
                if (err is CancellationException) throw err
                healthTracker.recordFailure(addon.id, err)
            },
        )
        return res
    }

    fun clearResponseCaches() {
        homeCache.clear()
        browseCache.clear()
        singleCatalogCache.clear()
        searchCache.clear()
        catalogItemCache.clear()
        metaCache.clear()
        subtitleCache.clear()
        synchronized(streamSessions) { streamSessions.clear() }
        synchronized(itemCacheLock) { itemCache.clear() }
        catalogOriginAddonIds.clear()
        healthTracker.reset()
    }

    val installedAddons: Flow<List<InstalledAddon>> = sourceDao.observeSources().map { rows ->
        rows.filter { it.type == SourceProviderType.ADDON_MANIFEST.name }
            .mapNotNull { row ->
                val raw = row.authTokenRef ?: return@mapNotNull null
                runCatching {
                    val manifest = json.decodeFromString<AddonManifest>(raw)
                    InstalledAddon(
                        id = row.id,
                        manifestUrl = row.baseUrl,
                        enabled = row.enabled,
                        isPinned = row.isPinned,
                        manifest = manifest,
                    )
                }.getOrNull()
            }
    }

    fun cacheItem(item: MediaItem, fromCatalog: Boolean = false) {
        if (fromCatalog && item.sourceId.isNotBlank() && item.sourceId != "local") {
            catalogOriginAddonIds.putIfAbsent(item.id, item.sourceId)
        }
        synchronized(itemCacheLock) {
            val existing = itemCache[item.id]
            // Strict addon-only isolation: never blend items across different addons in memory!
            // Only upgrade the cached entry if the newer copy comes from the SAME addon and is richer,
            // or if nothing is cached yet.
            itemCache[item.id] = when {
                existing == null -> item
                existing.sourceId == item.sourceId && MetaMerger.scoreRichness(item) >= MetaMerger.scoreRichness(existing) -> item
                existing.sourceId != item.sourceId && !fromCatalog -> item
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

    suspend fun refreshAddon(addon: InstalledAddon): Result<InstalledAddon> =
        installAddon(addon.manifestUrl)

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
                )
            }
        }

    suspend fun fetchHomeRails(
        typeFilter: String? = null,
        catalogConfig: CatalogOrganizationConfig = CatalogOrganizationConfig(),
        forceRefresh: Boolean = false,
        onPartial: (suspend (HomeAddonResult) -> Unit)? = null,
    ): HomeAddonResult {
        val addons = installedAddons.first().filter { it.enabled }
        if (addons.isEmpty()) {
            return HomeAddonResult(installedCount = 0, rails = emptyList(), errors = emptyList())
        }
        val cacheKey = "${addonSignature(addons)}::${typeFilter.orEmpty()}::${catalogConfig.hashCode()}"
        if (!forceRefresh) {
            homeCache.get(cacheKey)?.let { return it }
        }
        val addonsById = addons.associateBy { it.id }
        val rawRefs = addons.flatMap { addon ->
            addon.manifest.catalogs
                .filter { !it.requiresExtra() }
                .filter { typeFilter == null || it.type.equals(typeFilter, true) }
                .map { cat ->
                    CatalogRef(
                        key = CatalogOrganizer.keyOf(addon.id, cat.type, cat.id),
                        addonId = addon.id,
                        addonName = addon.manifest.name,
                        catalogId = cat.id,
                        type = cat.type,
                        originalName = cat.name,
                        requiresExtra = false,
                        supportsSearch = cat.supportsSearch(),
                    )
                }
        }.distinctBy { it.key }
        val orderedRefs = CatalogOrganizer.sortAndFilter(rawRefs, catalogConfig, includeHidden = false)
        if (orderedRefs.isEmpty()) {
            return HomeAddonResult(installedCount = addons.size, rails = emptyList(), errors = emptyList())
        }
        val maxItems = CatalogOrganizer.clampMaxItems(catalogConfig.maxItemsPerRail)
        val errors = ConcurrentHashMap.newKeySet<String>()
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
                                    errors.add("${addon.manifest.name} (${ref.originalName}): ${err.message ?: "failed"}")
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
                                errors = errors.toList(),
                                railSources = railSources.toMap(),
                            ),
                        )
                    }
                }
            }
        }
        doneChannel.close()
        val result = HomeAddonResult(
            installedCount = addons.size,
            rails = railsByIndex.entries.sortedBy { it.key }.map { it.value },
            errors = errors.toList(),
            railSources = railSources.toMap(),
        )
        if (result.rails.isNotEmpty() || result.errors.isEmpty()) {
            homeCache.put(cacheKey, result, CATALOG_TTL_NS)
        }
        return result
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
                singleCatalogCache.put(cacheKey, sec, CATALOG_TTL_NS)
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
    ): AddonGroupedResult {
        val addons = installedAddons.first().filter { it.enabled }
        if (addons.isEmpty()) return AddonGroupedResult(emptyList(), emptyList())
        val cacheKey = "${addonSignature(addons)}::${typeFilter.orEmpty()}::${genre.orEmpty()}::${catalogConfig.hashCode()}"
        if (!forceRefresh) {
            browseCache.get(cacheKey)?.let { return it }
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
        val errors = ConcurrentHashMap.newKeySet<String>()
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
                                    errors.add("${addon.manifest.name} (${ref.originalName}): ${err.message ?: "failed"}")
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
                                errors = errors.toList(),
                            ),
                        )
                    }
                }
            }
        }
        doneChannel.close()
        val result = AddonGroupedResult(
            sections = sectionsByIndex.entries.sortedBy { it.key }.map { it.value },
            errors = errors.toList(),
        )
        val browseTtl = when {
            skippedCooldown -> SHORT_ERROR_CACHE_TTL_NS
            result.sections.isNotEmpty() -> CATALOG_TTL_NS
            result.errors.isEmpty() -> NEGATIVE_CACHE_TTL_NS
            else -> SHORT_ERROR_CACHE_TTL_NS
        }
        browseCache.put(cacheKey, result, browseTtl)
        return result
    }

    suspend fun fetchBrowseItems(typeFilter: String? = null, genre: String? = null): List<MediaItem> =
        fetchBrowseGrouped(typeFilter, genre).sections
            .flatMap { it.items }
            .distinctBy { "${it.kind}_${it.id}" }

    suspend fun searchGrouped(
        query: String,
        typeFilter: String? = null,
        catalogConfig: CatalogOrganizationConfig = CatalogOrganizationConfig(),
        forceRefresh: Boolean = false,
        onPartial: (suspend (AddonGroupedResult) -> Unit)? = null,
    ): AddonGroupedResult {
        val clean = query.trim()
        if (clean.isEmpty()) return AddonGroupedResult(emptyList(), emptyList())
        val addons = installedAddons.first().filter { it.enabled }
        if (addons.isEmpty()) return AddonGroupedResult(emptyList(), emptyList())
        val cacheKey = "${addonSignature(addons)}::${clean.lowercase(Locale.ROOT)}::${typeFilter.orEmpty()}::${catalogConfig.hashCode()}"
        if (!forceRefresh) {
            searchCache.get(cacheKey)?.let { return it }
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
        val errors = ConcurrentHashMap.newKeySet<String>()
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
                                    errors.add("${addon.manifest.name} (${ref.originalName}): ${err.message ?: "search failed"}")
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
                                errors = errors.toList(),
                            ),
                        )
                    }
                }
            }
        }
        doneChannel.close()
        val result = AddonGroupedResult(
            sections = sectionsByIndex.entries.sortedBy { it.key }.map { it.value },
            errors = errors.toList(),
        )
        val searchTtl = when {
            skippedCooldown -> SHORT_ERROR_CACHE_TTL_NS
            result.sections.isNotEmpty() -> SEARCH_TTL_NS
            result.errors.isEmpty() -> NEGATIVE_CACHE_TTL_NS
            else -> SHORT_ERROR_CACHE_TTL_NS
        }
        searchCache.put(cacheKey, result, searchTtl)
        return result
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
        forceRefresh: Boolean = false,
        preferredAddonId: String? = null,
        hedgeDelayMs: Long = HedgedMetaResolver.DEFAULT_HEDGE_DELAY_MS,
        onErrors: (List<String>) -> Unit = {},
        onPartial: suspend (MediaItem) -> Unit,
    ): MediaItem? {
        val addons = installedAddons.first().filter { it.enabled }
        val cached = getCachedItem(id)
        val effectivePreferredAddonId = preferredAddonId?.trim()?.takeIf { it.isNotEmpty() && it != "local" }
            ?: catalogOriginAddonIds[id]?.takeIf { it.isNotBlank() }
            ?: cached?.sourceId?.trim()?.takeIf { it.isNotEmpty() && it != "local" }
        val metaKey = "${addonSignature(addons)}::$type::$id::${effectivePreferredAddonId.orEmpty()}"
        if (!forceRefresh) {
            metaCache.get(metaKey)?.let { hit ->
                onPartial(hit)
                return hit
            }
        }

        // Build (addon, effectiveType) targets: match exact type first, AND for "anime"/"tv" items also match
        // installed addons that advertise `series` meta (e.g. Cinemeta/TMDB/AIOMetadata) like NuvioMobile-Enhanced.
        val normalizedSeriesType = if (type.equals("anime", true) || type.equals("tv", true)) "series" else null
        val directTargets = addons
            .filter { it.manifest.supportsResource("meta", type, id) }
            .map { Triple(it, type, true) }
        val directAddonIds = directTargets.mapTo(HashSet()) { it.first.id }
        val seriesFallbackTargets = if (normalizedSeriesType != null) {
            addons
                .filter { it.id !in directAddonIds && it.manifest.supportsResource("meta", normalizedSeriesType, id) }
                .map { Triple(it, normalizedSeriesType, false) }
        } else {
            emptyList()
        }
        val unsortedTargets = (directTargets + seriesFallbackTargets).ifEmpty {
            // Fallback for catalog addons that expose `meta` without declaring matching `idPrefixes`
            addons.filter { it.id == effectivePreferredAddonId && it.manifest.supportsResource("meta") }
                .map { addon ->
                    val fallbackType = when {
                        normalizedSeriesType != null && !addon.manifest.supportsResource("meta", type) && addon.manifest.supportsResource("meta", normalizedSeriesType) ->
                            normalizedSeriesType
                        else -> type
                    }
                    Triple(addon, fallbackType, fallbackType == type)
                }
        }
        // Strict addon metadata priority:
        // 0) Healthy addons ahead of addons currently in 429 / repeated-transient cooldown.
        // 1) The catalog addon the user actually selected (`effectivePreferredAddonId`).
        // 2) User-pinned addons (only when no catalog addon is known or it does not serve/failed meta).
        // 3) Explicit matching `idPrefixes` (e.g. Cinemeta `["tt"]`, TMDB `["tmdb:"]`) before catch-all
        //    addons with empty `idPrefixes` (e.g. Anime Kitsu, which 404s on non-anime `tt...`/`tmdb:...`).
        // 4) Direct resource type match before `anime`/`tv` -> `series` fallback.
        // 5) Alphabetical tiebreaker.
        val nowMs = System.currentTimeMillis()
        val targets = unsortedTargets.sortedWith(
            compareBy<Triple<InstalledAddon, String, Boolean>>(
                { if (healthTracker.isInCooldown(it.first.id, nowMs)) 1 else 0 },
                { if (effectivePreferredAddonId != null && it.first.id == effectivePreferredAddonId) 0 else 1 },
                { if (it.first.isPinned) 0 else 1 },
                { if (it.first.manifest.hasExplicitPrefixMatch("meta", it.second, id)) 0 else 1 },
                { if (it.third) 0 else 1 },
                { it.first.manifest.name.lowercase(Locale.ROOT) },
            ),
        )
        if (targets.isEmpty()) {
            onErrors(listOf("No enabled metadata addon supports $type / $id."))
            return null
        }

        if (!forceRefresh) {
            val created = CompletableDeferred<MetaFetchOutcome>()
            val (shared, isOwner) = inFlightMetaMutex.withLock {
                val existing = inFlightMeta[metaKey]
                if (existing != null && !existing.isCompleted) {
                    existing to false
                } else {
                    inFlightMeta[metaKey] = created
                    created to true
                }
            }
            if (!isOwner) {
                val outcome = shared.await()
                if (outcome.item == null && outcome.errors.isNotEmpty()) {
                    onErrors(outcome.errors)
                }
                if (outcome.item != null) {
                    onPartial(outcome.item)
                }
                return outcome.item
            }
            repoScope.launch {
                try {
                    val outcome = resolveMetaSequential(
                        type = type,
                        id = id,
                        metaKey = metaKey,
                        targets = targets,
                        forceRefresh = false,
                        hedgeDelayMs = hedgeDelayMs,
                        onPartial = onPartial,
                    )
                    created.complete(outcome)
                } catch (ce: CancellationException) {
                    created.complete(MetaFetchOutcome(null, emptyList()))
                    throw ce
                } catch (t: Throwable) {
                    created.complete(MetaFetchOutcome(null, listOf(t.message ?: "Metadata fetch failed")))
                } finally {
                    inFlightMetaMutex.withLock {
                        if (inFlightMeta[metaKey] === created) inFlightMeta.remove(metaKey)
                    }
                }
            }
            val outcome = created.await()
            if (outcome.item == null && outcome.errors.isNotEmpty()) {
                onErrors(outcome.errors)
            }
            return outcome.item
        }

        val outcome = resolveMetaSequential(
            type = type,
            id = id,
            metaKey = metaKey,
            targets = targets,
            forceRefresh = true,
            hedgeDelayMs = hedgeDelayMs,
            onPartial = onPartial,
        )
        if (outcome.item == null && outcome.errors.isNotEmpty()) {
            onErrors(outcome.errors)
        }
        return outcome.item
    }

    private suspend fun resolveMetaSequential(
        type: String,
        id: String,
        metaKey: String,
        targets: List<Triple<InstalledAddon, String, Boolean>>,
        forceRefresh: Boolean,
        hedgeDelayMs: Long,
        onPartial: suspend (MediaItem) -> Unit,
    ): MetaFetchOutcome {
        val isSeriesLike = type.equals("series", true) || type.equals("anime", true) || type.equals("tv", true)
        var emittedItem: MediaItem? = null

        val (resolvedWinner, metaErrors) = HedgedMetaResolver.resolve(
            targets = targets,
            hedgeDelayMs = hedgeDelayMs,
            enrichTimeoutMs = HedgedMetaResolver.DEFAULT_ENRICH_TIMEOUT_MS,
            maxActive = HedgedMetaResolver.DEFAULT_MAX_ACTIVE,
            maxEnrichFallbacks = MAX_META_ENRICH_FALLBACKS,
            isRich = { item ->
                val hasDistinctBg = ArtworkPolicy.hasRealBackdrop(item.backdropUrl, item.posterUrl)
                val hasEps = !isSeriesLike || item.kind == MediaKind.MOVIE || item.seasons.any { it.episodes.isNotEmpty() }
                hasDistinctBg && item.overview.isNotBlank() && !item.logoUrl.isNullOrBlank() && hasEps
            },
            hasEpisodes = { item ->
                !isSeriesLike || item.kind == MediaKind.MOVIE || item.seasons.any { it.episodes.isNotEmpty() }
            },
            mergeEnrich = { primary, secondary -> MetaMerger.mergePreservePrimary(primary, secondary) },
            mergeEpisodes = { primary, episodesSource -> MetaMerger.mergeSeriesFallbackLikeNuvio(primary, episodesSource) },
            onPartial = { sparse ->
                val partial = normalizeAnimeKind(type, sparse)
                cacheItem(partial)
                emittedItem = partial
                onPartial(partial)
            },
            fetch = { (addon, effectiveType, _) ->
                val client = AddonManifestClient(httpClient, addon.manifestUrl, json)
                client.fetchMeta(
                    type = effectiveType,
                    id = id,
                    sourceId = addon.id,
                    sourceName = addon.manifest.name,
                    forceRefresh = forceRefresh,
                ).fold(
                    onSuccess = {
                        healthTracker.recordSuccess(addon.id)
                        it to null
                    },
                    onFailure = { err ->
                        if (err is CancellationException) throw err
                        healthTracker.recordFailure(addon.id, err)
                        null to "${addon.manifest.name}: ${err.message ?: "failed"}"
                    },
                )
            },
        )

        val winner = resolvedWinner ?: return MetaFetchOutcome(null, metaErrors)
        val finalMeta = normalizeAnimeKind(type, winner)
        cacheItem(finalMeta)
        if (emittedItem == null || finalMeta != emittedItem) {
            onPartial(finalMeta)
        }
        val hasDistinctBg = ArtworkPolicy.hasRealBackdrop(finalMeta.backdropUrl, finalMeta.posterUrl)
        val hasEps = !isSeriesLike || finalMeta.kind == MediaKind.MOVIE || finalMeta.seasons.any { it.episodes.isNotEmpty() }
        val ttl = if (hasDistinctBg && finalMeta.overview.isNotBlank() && hasEps) META_TTL_NS else SPARSE_META_TTL_NS
        metaCache.put(metaKey, finalMeta, ttl)
        return MetaFetchOutcome(finalMeta, metaErrors)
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
        val seriesFallback = if (type.equals("anime", true) || type.equals("tv", true)) "series" else null
        val seenAddonIds = HashSet<String>()
        val targets = mutableListOf<AddonQueryTarget>()
        for (candidateId in cleanIds) {
            for (addon in addons) {
                if (addon.id in seenAddonIds) continue
                if (addon.manifest.supportsResource(resourceName, type, candidateId)) {
                    seenAddonIds += addon.id
                    targets += AddonQueryTarget(addon, type, candidateId)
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
    ): AddonStreamsFetchResult {
        val addons = installedAddons.first().filter { it.enabled }
        val enabledStreamAddons = addons.count { it.manifest.supportsResource("stream") }
        val targets = resolveAddonTargets(addons, "stream", type, listOf(id) + altIds)
        if (targets.isEmpty()) {
            return AddonStreamsFetchResult(
                bundle = AddonStreamBundle(),
                errors = emptyList(),
                queriedAddonCount = 0,
                enabledStreamAddonCount = enabledStreamAddons,
            )
        }
        val sessionKey = StreamSessionKey(
            profileId = profileId.ifBlank { "default" },
            type = type,
            videoId = id,
            altIdsKey = altIds.map { it.trim() }.filter { it.isNotEmpty() }.distinct().joinToString(","),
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
                return cached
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
                            healthTracker.recordSuccess(target.addon.id)
                            it to null
                        },
                        onFailure = { err ->
                            if (err is CancellationException) throw err
                            healthTracker.recordFailure(target.addon.id, err)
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
        return finalResult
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
    ): List<AddonSubtitleDto> {
        val addons = installedAddons.first().filter { it.enabled }
        if (addons.isEmpty()) return emptyList()
        val allIds = (listOf(id) + altIds).map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        val subKey = "${addonSignature(addons)}::$type::${allIds.joinToString(",")}"
        if (!forceRefresh) {
            subtitleCache.get(subKey)?.let { return it }
        }

        val targets = resolveAddonTargets(addons, "subtitles", type, allIds)
        if (targets.isEmpty()) return emptyList()
        val hadFailure = AtomicBoolean(false)
        val subs = coroutineScope {
            targets.map { target ->
                async {
                    val client = AddonManifestClient(httpClient, target.addon.manifestUrl, json)
                    client.fetchSubtitles(target.effectiveType, target.effectiveId, forceRefresh = forceRefresh).fold(
                        onSuccess = {
                            healthTracker.recordSuccess(target.addon.id)
                            it
                        },
                        onFailure = { err ->
                            if (err is CancellationException) throw err
                            healthTracker.recordFailure(target.addon.id, err)
                            hadFailure.set(true)
                            emptyList()
                        },
                    )
                }
            }.awaitAll().flatten()
        }
        if (subs.isNotEmpty()) {
            subtitleCache.put(subKey, subs, CATALOG_TTL_NS)
        } else if (!hadFailure.get()) {
            subtitleCache.put(subKey, emptyList(), NEGATIVE_CACHE_TTL_NS)
        }
        return subs
    }

    private fun normalizeManifestUrl(input: String): String =
        AddonManifestClient.normalizeManifestUrl(input)

    companion object {
        private const val MAX_CACHE_ITEMS = 400
        private const val MAX_STREAM_SESSIONS = 12
        private const val STREAM_SESSION_TTL_NS = 15L * 60L * 1_000_000_000L
        private const val HOME_CATALOG_CONCURRENCY = 8
        private const val DISCOVER_CATALOG_CONCURRENCY = 8
        private const val PROGRESSIVE_EMIT_INTERVAL_NS = 180_000_000L
        private const val MAX_META_ENRICH_FALLBACKS = 1
        private const val CATALOG_TTL_NS = 15L * 60L * 1_000_000_000L
        private const val SEARCH_TTL_NS = 10L * 60L * 1_000_000_000L
        private const val META_TTL_NS = 30L * 60L * 1_000_000_000L
        private const val SPARSE_META_TTL_NS = 5L * 60L * 1_000_000_000L
        private const val NEGATIVE_CACHE_TTL_NS = 5L * 60L * 1_000_000_000L
        private const val SHORT_ERROR_CACHE_TTL_NS = 60L * 1_000_000_000L
    }
}
