package app.mythos.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.mythos.core.database.LibraryDao
import app.mythos.core.database.LibraryItemEntity
import app.mythos.core.database.WatchProgressDao
import app.mythos.core.database.WatchProgressEntity
import app.mythos.core.model.CatalogOrganizationConfig
import app.mythos.core.model.CatalogRail
import app.mythos.core.model.MediaItem
import app.mythos.core.model.MediaKind
import app.mythos.core.model.RailStyle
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

    fun setFilter(filter: HomeFilter) {
        if (filter == _state.value.filter) return
        _state.value = _state.value.copy(filter = filter)
        refresh(forceRefresh = false)
    }

    fun refresh(forceRefresh: Boolean = false) {
        refreshJob?.cancel()
        refreshJob = viewModelScope.launch {
            val f = _state.value.filter
            val cfg = _catalogConfig.value
            _state.value = _state.value.copy(loading = true, errorMessage = null)
            val result = addonRepo.fetchHomeRails(
                typeFilter = f.typeArg,
                catalogConfig = cfg,
                forceRefresh = forceRefresh,
            )
            val distinctItems = result.rails.flatMap { it.items }
                .distinctBy { it.id }
                .distinctBy { (it.backdropUrl ?: it.posterUrl)?.takeIf { u -> u.isNotBlank() } ?: it.id }
            val backdropItems = distinctItems.filter { item ->
                val bg = item.backdropUrl.orEmpty()
                bg.isNotBlank() && bg != item.posterUrl && "/poster/" !in bg.lowercase()
            }
            val heroPool = if (cfg.heroBackdropsOnly && backdropItems.isNotEmpty()) backdropItems else distinctItems
            // Prefer real widescreen backdrops & title logos for crisp billboards on tablet + phone
            val heroes = heroPool
                .sortedByDescending { item ->
                    var score = 0
                    val bg = item.backdropUrl.orEmpty()
                    if (bg.isNotBlank() && bg != item.posterUrl && "/poster/" !in bg.lowercase()) score += 4
                    if (!item.logoUrl.isNullOrBlank()) score += 2
                    if (item.overview.isNotBlank()) score += 1
                    if (item.tagline.isNotBlank()) score += 1
                    if (item.genres.isNotEmpty()) score += 1
                    score
                }
                .take(6)

            // Promote first rich catalog (>= 5 items) to Netflix Top 10 overlapping rank styling when enabled
            var topAssigned = !cfg.showTopTenRail
            val styledRails = result.rails.map { rail ->
                if (!topAssigned && rail.items.size >= 5) {
                    topAssigned = true
                    rail.copy(
                        style = RailStyle.TOP_RANKED,
                        items = rail.items.take(10),
                    )
                } else {
                    rail
                }
            }
            _state.value = HomeUiState(
                loading = false,
                installedAddonCount = result.installedCount,
                allCatalogsHidden = result.installedCount > 0 && result.rails.isEmpty() && cfg.hiddenKeys.isNotEmpty() && result.errors.isEmpty(),
                filter = f,
                heroes = heroes,
                rails = styledRails,
                errorMessage = result.errors.firstOrNull(),
            )
        }
    }
}
