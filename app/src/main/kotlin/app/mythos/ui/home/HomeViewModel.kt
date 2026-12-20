package app.mythos.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.mythos.core.database.LibraryDao
import app.mythos.core.database.LibraryItemEntity
import app.mythos.core.database.WatchProgressDao
import app.mythos.core.database.WatchProgressEntity
import app.mythos.core.model.ArtworkPolicy
import app.mythos.core.model.CatalogOrganizationConfig
import app.mythos.core.model.CatalogOrganizer
import app.mythos.core.model.CatalogRail
import app.mythos.core.model.CatalogRef
import app.mythos.core.model.MediaItem
import app.mythos.core.model.MediaKind
import app.mythos.core.model.PosterShape
import app.mythos.core.model.RailStyle
import app.mythos.core.sources.remote.TmdbClient
import app.mythos.data.InstalledAddonRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import javax.inject.Inject

data class HomeUiState(
    val loading: Boolean = true,
    val installedAddonCount: Int = 0,
    val allCatalogsHidden: Boolean = false,
    val filter: HomeFilter = HomeFilter.ALL,
    val heroes: List<MediaItem> = emptyList(),
    val rails: List<CatalogRail> = emptyList(),
    val errorMessage: String? = null,
)

enum class HomeFilter(val label: String, val typeArg: String?) {
    ALL("All", null),
    MOVIES("Movies", "movie"),
    SERIES("Series", "series"),
}

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
@HiltViewModel
class HomeViewModel @Inject constructor(
    private val addonRepo: InstalledAddonRepository,
    private val watchProgressDao: WatchProgressDao,
    private val libraryDao: LibraryDao,
    private val tmdbClient: TmdbClient,
) : ViewModel() {

    private val _state = MutableStateFlow(HomeUiState())
    val state: StateFlow<HomeUiState> = _state.asStateFlow()

    private val _activeProfileId = MutableStateFlow("default")
    private val _catalogConfig = MutableStateFlow(CatalogOrganizationConfig())
    private val _tmdbApiKey = MutableStateFlow("")

    val continueWatching: StateFlow<List<WatchProgressEntity>> = _activeProfileId
        .flatMapLatest { pid -> watchProgressDao.observeContinueWatching(pid, 15) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val libraryByMediaId: StateFlow<Map<String, LibraryItemEntity>> = _activeProfileId
        .flatMapLatest { pid -> libraryDao.observeLibrary(pid) }
        .map { list -> list.associateBy { it.mediaId } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    init {
        viewModelScope.launch {
            addonRepo.installedAddons
                .map { list -> list.filter { it.enabled }.map { "${it.id}:${it.manifestUrl}" } }
                .distinctUntilChanged()
                .collect { refresh() }
        }
    }

    fun setProfile(profileId: String) {
        val clean = profileId.ifBlank { "default" }
        if (_activeProfileId.value != clean) _activeProfileId.value = clean
    }

    fun setCatalogConfig(config: CatalogOrganizationConfig) {
        if (_catalogConfig.value != config) {
            _catalogConfig.value = config
            refresh()
        }
    }

    fun setTmdbApiKey(apiKey: String) {
        val clean = apiKey.trim()
        if (_tmdbApiKey.value != clean) {
            _tmdbApiKey.value = clean
            refresh()
        }
    }

    fun resolveCachedItem(
        mediaId: String,
        libraryMap: Map<String, LibraryItemEntity> = libraryByMediaId.value,
    ): MediaItem? {
        addonRepo.getCachedItem(mediaId)?.let { return it }
        val lib = libraryMap[mediaId] ?: return null
        return MediaItem(
            id = lib.mediaId,
            title = lib.title,
            kind = if (lib.kind.equals("series", true)) MediaKind.SERIES else MediaKind.MOVIE,
            year = lib.year,
            rating = lib.rating,
            posterUrl = lib.posterUrl,
            backdropUrl = null,
        )
    }

    fun removeFromContinueWatching(rec: WatchProgressEntity) {
        viewModelScope.launch {
            watchProgressDao.deleteEntry(rec.profileId, rec.mediaId, rec.episodeKey)
        }
    }

    private var refreshJob: Job? = null
    private var heroMetaJob: Job? = null
    private var refreshGeneration: Int = 0
    private var railSources: Map<String, CatalogRef> = emptyMap()
    private val rawOffsets = mutableMapOf<String, Int>()

    private val _loadingMoreRails = MutableStateFlow<Set<String>>(emptySet())
    val loadingMoreRails: StateFlow<Set<String>> = _loadingMoreRails.asStateFlow()

    private val _exhaustedRails = MutableStateFlow<Set<String>>(emptySet())
    val exhaustedRails: StateFlow<Set<String>> = _exhaustedRails.asStateFlow()

    fun setFilter(filter: HomeFilter) {
        if (filter == _state.value.filter) return
        _state.value = _state.value.copy(filter = filter)
        refresh(forceRefresh = false)
    }

    fun loadMoreForRail(railId: String) {
        if (railId == CatalogOrganizer.MYTHOS_TOP_KEY) return
        if (_catalogConfig.value.maxItemsPerRail > 0) return
        val ref = railSources[railId] ?: return
        if (railId in _loadingMoreRails.value || railId in _exhaustedRails.value) return
        val curOffset = rawOffsets[railId] ?: return
        if (curOffset <= 0 || curOffset >= 5_000) {
            _exhaustedRails.value = _exhaustedRails.value + railId
            return
        }
        val gen = refreshGeneration
        _loadingMoreRails.value = _loadingMoreRails.value + railId
        viewModelScope.launch {
            val res = addonRepo.fetchCatalogPage(
                addonId = ref.addonId,
                type = ref.type,
                catalogId = ref.catalogId,
                skip = curOffset,
            )
            if (gen != refreshGeneration) return@launch
            res.fold(
                onSuccess = { page ->
                    if (page.isEmpty()) {
                        _exhaustedRails.value = _exhaustedRails.value + railId
                    } else {
                        val rails = _state.value.rails
                        val idx = rails.indexOfFirst { it.id == railId }
                        if (idx >= 0) {
                            val existing = rails[idx]
                            val merged = (existing.items + page).distinctBy { "${it.kind}_${it.id}" }
                            if (merged.size <= existing.items.size) {
                                _exhaustedRails.value = _exhaustedRails.value + railId
                            } else {
                                rawOffsets[railId] = curOffset + page.size
                                val updated = rails.toMutableList()
                                updated[idx] = existing.copy(items = merged)
                                _state.value = _state.value.copy(rails = updated)
                            }
                        }
                    }
                },
                onFailure = { err ->
                    if (err is kotlinx.coroutines.CancellationException) throw err
                    _exhaustedRails.value = _exhaustedRails.value + railId
                },
            )
            _loadingMoreRails.value = _loadingMoreRails.value - railId
        }
    }

    fun refresh(forceRefresh: Boolean = false) {
        refreshJob?.cancel()
        heroMetaJob?.cancel()
        val gen = ++refreshGeneration
        _loadingMoreRails.value = emptySet()
        _exhaustedRails.value = emptySet()
        rawOffsets.clear()
        refreshJob = viewModelScope.launch {
            val f = _state.value.filter
            val cfg = _catalogConfig.value
            val tmdbKey = _tmdbApiKey.value
            _state.value = _state.value.copy(loading = true, errorMessage = null)
            val result = addonRepo.fetchHomeRails(
                typeFilter = f.typeArg,
                catalogConfig = cfg,
                forceRefresh = forceRefresh,
            )
            if (gen != refreshGeneration) return@launch
            railSources = result.railSources
            result.rails.forEach { rail -> rawOffsets[rail.id] = rail.items.size }
            if (cfg.maxItemsPerRail > 0) {
                _exhaustedRails.value = result.rails.map { it.id }.toSet()
            }
            // Build MYTHOS curated "Top" catalog (default ON; user can hide/reorder from Catalog Settings!)
            val topEnabled = cfg.showTopTenRail && CatalogOrganizer.MYTHOS_TOP_KEY !in cfg.hiddenKeys
            val topItems: List<MediaItem> = if (topEnabled) {
                val tmdbTop = if (tmdbKey.isNotBlank()) {
                    tmdbClient.fetchTopCatalog(f.typeArg, tmdbKey)
                } else {
                    emptyList()
                }
                if (tmdbTop.isNotEmpty()) {
                    tmdbTop.forEach { addonRepo.cacheItem(it) }
                    tmdbTop.take(15)
                } else {
                    result.rails.flatMap { it.items }
                        .filter { !it.posterUrl.isNullOrBlank() && !ArtworkPolicy.isSameImage(it.posterUrl, it.backdropUrl) }
                        .distinctBy { it.id }
                        .distinctBy { it.title.trim().lowercase() }
                        .sortedByDescending { item ->
                            var score = item.rating * 12f
                            if (ArtworkPolicy.hasRealBackdrop(item.backdropUrl, item.posterUrl)) score += 20f
                            if (!item.logoUrl.isNullOrBlank()) score += 10f
                            if (item.overview.isNotBlank()) score += 5f
                            if (item.year >= 2022) score += 4f
                            score
                        }
                        .take(12)
                }
            } else {
                emptyList()
            }

            val topRail = if (topItems.isNotEmpty()) {
                CatalogRail(
                    id = CatalogOrganizer.MYTHOS_TOP_KEY,
                    title = CatalogOrganizer.resolveTitle(CatalogOrganizer.MYTHOS_TOP_KEY, "Top", cfg),
                    subtitle = if (tmdbKey.isNotBlank() && topItems.firstOrNull()?.sourceName == "TMDB") "MYTHOS · TRENDING & TOP RATED" else "MYTHOS · CURATED PICKS",
                    style = RailStyle.TOP_RANKED,
                    posterShape = PosterShape.POSTER,
                    items = topItems,
                )
            } else null

            val heroSourceItems = (topItems + result.rails.flatMap { it.items })
                .distinctBy { it.id }
                .distinctBy {
                    (it.backdropUrl?.takeIf { u -> ArtworkPolicy.hasRealBackdrop(u, it.posterUrl) } ?: it.posterUrl)
                        ?.takeIf { u -> u.isNotBlank() } ?: it.id
                }
            val backdropItems = heroSourceItems.filter { item ->
                ArtworkPolicy.hasRealBackdrop(item.backdropUrl, item.posterUrl)
            }
            // Always prefer real widescreen backdrops for the Hero billboard when available
            // so poster-only catalog items never displace titles that actually have backdrops.
            val heroPool = if (backdropItems.isNotEmpty()) backdropItems else heroSourceItems
            // Prefer real widescreen backdrops & title logos for crisp billboards on tablet + phone
            val heroes = heroPool
                .sortedByDescending { item ->
                    var score = 0
                    if (ArtworkPolicy.hasRealBackdrop(item.backdropUrl, item.posterUrl)) score += 6
                    if (!item.logoUrl.isNullOrBlank()) score += 2
                    if (item.overview.isNotBlank()) score += 1
                    if (item.tagline.isNotBlank()) score += 1
                    if (item.genres.isNotEmpty()) score += 1
                    score
                }
                .take(6)

            // Position the curated "Top" catalog at the user's configured order (default: right at the top!)
            val styledRails = if (topRail != null) {
                val explicitIdx = cfg.orderedKeys.indexOf(CatalogOrganizer.MYTHOS_TOP_KEY)
                if (explicitIdx < 0) {
                    listOf(topRail) + result.rails
                } else {
                    val visibleBeforeCount = cfg.orderedKeys
                        .take(explicitIdx)
                        .count { it !in cfg.hiddenKeys }
                    val combined = result.rails.toMutableList()
                    combined.add(visibleBeforeCount.coerceIn(0, combined.size), topRail)
                    combined
                }
            } else {
                result.rails
            }
            _state.value = HomeUiState(
                loading = false,
                installedAddonCount = result.installedCount,
                allCatalogsHidden = result.installedCount > 0 && styledRails.isEmpty() && cfg.hiddenKeys.isNotEmpty() && result.errors.isEmpty(),
                filter = f,
                heroes = heroes,
                rails = styledRails,
                errorMessage = result.errors.firstOrNull(),
            )

            // NuvioMobile-Enhanced `HomeHeroMetaRepository` pattern:
            // Non-blocking background `/meta/` enrichment for Hero items missing a real backdrop,
            // logo, or synopsis so catalog previews never leave a poster or blank text in the billboard!
            val needsHeroMeta = heroes.filter { hero ->
                !ArtworkPolicy.hasRealBackdrop(hero.backdropUrl, hero.posterUrl) ||
                    hero.logoUrl.isNullOrBlank() ||
                    hero.overview.isBlank()
            }
            if (needsHeroMeta.isNotEmpty()) {
                heroMetaJob = viewModelScope.launch {
                    val permits = Semaphore(3)
                    needsHeroMeta.forEach { hero ->
                        launch {
                            permits.withPermit {
                                val heroType = when (hero.kind) {
                                    MediaKind.SERIES -> "series"
                                    MediaKind.ANIME -> "anime"
                                    else -> "movie"
                                }
                                val enriched = addonRepo.fetchMetaProgressive(heroType, hero.id) {} ?: return@withPermit
                                if (gen != refreshGeneration) return@withPermit
                                val cur = _state.value
                                val idx = cur.heroes.indexOfFirst { it.id == hero.id }
                                if (idx < 0) return@withPermit
                                val existing = cur.heroes[idx]
                                val existingScore = app.mythos.core.sources.remote.MetaMerger.scoreRichness(existing)
                                val enrichedScore = app.mythos.core.sources.remote.MetaMerger.scoreRichness(enriched)
                                val merged = if (enrichedScore >= existingScore) {
                                    app.mythos.core.sources.remote.MetaMerger.merge(enriched, existing)
                                } else {
                                    app.mythos.core.sources.remote.MetaMerger.merge(existing, enriched)
                                }
                                val updated = cur.heroes.toMutableList()
                                updated[idx] = merged
                                _state.value = cur.copy(heroes = updated)
                            }
                        }
                    }
                }
            }
        }
    }
}
