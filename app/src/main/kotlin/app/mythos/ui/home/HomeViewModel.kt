package app.mythos.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.mythos.core.database.LibraryDao
import app.mythos.core.database.LibraryItemEntity
import app.mythos.core.database.WatchProgressDao
import app.mythos.core.database.WatchProgressEntity
import app.mythos.core.model.ArtworkPolicy
import app.mythos.core.model.CatalogOrganizationConfig
import app.mythos.core.model.CatalogRail
import app.mythos.core.model.CatalogRef
import app.mythos.core.model.MediaItem
import app.mythos.core.model.MediaKind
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
    ANIME("Anime", "anime"),
}

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
@HiltViewModel
class HomeViewModel @Inject constructor(
    private val addonRepo: InstalledAddonRepository,
    private val watchProgressDao: WatchProgressDao,
    private val libraryDao: LibraryDao,
) : ViewModel() {

    private val _state = MutableStateFlow(HomeUiState())
    val state: StateFlow<HomeUiState> = _state.asStateFlow()

    private val _activeProfileId = MutableStateFlow("default")
    private val _catalogConfig = MutableStateFlow(CatalogOrganizationConfig())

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

    private val _cwMetaOverrides = MutableStateFlow<Map<String, MediaItem>>(emptyMap())
    val cwMetaOverrides: StateFlow<Map<String, MediaItem>> = _cwMetaOverrides.asStateFlow()
    private val cwHydratedIds = mutableSetOf<String>()
    private var cwMetaJob: Job? = null

    fun resolveCachedItem(
        mediaId: String,
        libraryMap: Map<String, LibraryItemEntity> = libraryByMediaId.value,
        overrides: Map<String, MediaItem> = _cwMetaOverrides.value,
    ): MediaItem? {
        overrides[mediaId]?.let { return it }
        addonRepo.getCachedItem(mediaId)?.let { return it }
        val lib = libraryMap[mediaId] ?: return null
        return MediaItem(
            id = lib.mediaId,
            title = lib.title,
            kind = when {
                lib.kind.equals("anime", true) -> MediaKind.ANIME
                lib.kind.equals("series", true) || lib.kind.equals("tv", true) -> MediaKind.SERIES
                else -> MediaKind.MOVIE
            },
            year = lib.year,
            rating = lib.rating,
            posterUrl = lib.posterUrl,
            backdropUrl = lib.backdropUrl?.takeIf { ArtworkPolicy.hasRealBackdrop(it, lib.posterUrl) },
        )
    }

    /**
     * Background hydration for Continue Watching cards whose real widescreen backdrop is missing
     * after an app restart (e.g., unsaved titles or items saved before DB v2).
     */
    fun hydrateContinueWatching(
        records: List<WatchProgressEntity>,
        libraryMap: Map<String, LibraryItemEntity>,
    ) {
        val pending = records
            .distinctBy { it.mediaId }
            .filter { rec ->
                if (rec.mediaId in cwHydratedIds) return@filter false
                val existing = resolveCachedItem(rec.mediaId, libraryMap)
                existing == null || !ArtworkPolicy.hasRealBackdrop(existing.backdropUrl, existing.posterUrl)
            }
            .take(8)
        if (pending.isEmpty()) return
        pending.forEach { cwHydratedIds.add(it.mediaId) }
        cwMetaJob?.cancel()
        cwMetaJob = viewModelScope.launch {
            val permits = Semaphore(2)
            pending.forEach { rec ->
                launch {
                    permits.withPermit {
                        val type = rec.genreTag.ifBlank { "movie" }
                        val meta = addonRepo.fetchMetaProgressive(type, rec.mediaId) {} ?: return@withPermit
                        _cwMetaOverrides.value = _cwMetaOverrides.value + (rec.mediaId to meta)
                    }
                }
            }
        }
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
            // Strict addon-only Home (APP ZERO): rails come 100% from user-installed addon catalogs.
            // Zero app-curated "Top" rail and zero TMDB metadata injection.
            val styledRails = result.rails
            val heroSourceItems = result.rails.flatMap { it.items }
                .distinctBy { it.id }
                .distinctBy {
                    (it.backdropUrl?.takeIf { u -> ArtworkPolicy.hasRealBackdrop(u, it.posterUrl) } ?: it.posterUrl)
                        ?.takeIf { u -> u.isNotBlank() } ?: it.id
                }
            val backdropItems = heroSourceItems.filter { item ->
                ArtworkPolicy.hasRealBackdrop(item.backdropUrl, item.posterUrl)
            }
            // Prefer real widescreen backdrops from installed addon catalogs for the Hero billboard.
            val heroPool = if (backdropItems.isNotEmpty()) backdropItems else heroSourceItems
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

            _state.value = HomeUiState(
                loading = false,
                installedAddonCount = result.installedCount,
                allCatalogsHidden = result.installedCount > 0 && styledRails.isEmpty() && cfg.hiddenKeys.isNotEmpty() && result.errors.isEmpty(),
                filter = f,
                heroes = heroes,
                rails = styledRails,
                errorMessage = result.errors.firstOrNull(),
            )

            // Non-blocking background `/meta/` refresh strictly from user-installed addons
            // so Hero items receive full addon metadata without app-side merging or TMDB calls.
            val needsHeroMeta = heroes.filter { hero ->
                !ArtworkPolicy.hasRealBackdrop(hero.backdropUrl, hero.posterUrl) ||
                    hero.logoUrl.isNullOrBlank() ||
                    hero.overview.isBlank() ||
                    hero.rating <= 0f ||
                    hero.year <= 0 ||
                    hero.runtimeMinutes == null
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
                                val addonMeta = addonRepo.fetchMetaProgressive(heroType, hero.id) {} ?: return@withPermit
                                if (gen != refreshGeneration) return@withPermit
                                val cur = _state.value
                                val idx = cur.heroes.indexOfFirst { it.id == hero.id }
                                if (idx < 0) return@withPermit
                                val existing = cur.heroes[idx]
                                // Pure Stremio/Nuvio router: use the addon's /meta/ response verbatim (keep anime route tag only).
                                val updatedHero = if (existing.kind == MediaKind.ANIME && addonMeta.kind == MediaKind.SERIES) {
                                    addonMeta.copy(kind = MediaKind.ANIME)
                                } else {
                                    addonMeta
                                }
                                val updated = cur.heroes.toMutableList()
                                updated[idx] = updatedHero
                                _state.value = cur.copy(heroes = updated)
                            }
                        }
                    }
                }
            }
        }
    }
}
