package app.mythos.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.mythos.core.database.LibraryDao
import app.mythos.core.database.LibraryItemEntity
import app.mythos.core.database.WatchProgressDao
import app.mythos.core.database.WatchProgressEntity
import app.mythos.core.model.CatalogRail
import app.mythos.core.model.MediaItem
import app.mythos.core.model.MediaKind
import app.mythos.data.InstalledAddonRepository
import dagger.hilt.android.lifecycle.HiltViewModel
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

    val continueWatching: StateFlow<List<WatchProgressEntity>> = _activeProfileId
        .flatMapLatest { pid -> watchProgressDao.observeContinueWatching(pid, 15) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val libraryByMediaId: StateFlow<Map<String, LibraryItemEntity>> = _activeProfileId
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

    fun resolveCachedItem(mediaId: String): MediaItem? {
        addonRepo.getCachedItem(mediaId)?.let { return it }
        val lib = libraryByMediaId.value[mediaId] ?: return null
        return MediaItem(
            id = lib.mediaId,
            title = lib.title,
            kind = if (lib.kind.equals("series", true)) MediaKind.SERIES else MediaKind.MOVIE,
            year = lib.year,
            rating = lib.rating,
            posterUrl = lib.posterUrl,
            backdropUrl = lib.posterUrl,
        )
    }

    fun removeFromContinueWatching(rec: WatchProgressEntity) {
        viewModelScope.launch {
            watchProgressDao.deleteEntry(rec.profileId, rec.mediaId, rec.episodeKey)
        }
    }

    fun setFilter(filter: HomeFilter) {
        _state.value = _state.value.copy(filter = filter)
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            val f = _state.value.filter
            _state.value = _state.value.copy(loading = true, errorMessage = null)
            val result = addonRepo.fetchHomeRails(typeFilter = f.typeArg)
            val heroes = result.rails.flatMap { it.items }.distinctBy { it.id }.take(5)
            _state.value = HomeUiState(
                loading = false,
                installedAddonCount = result.installedCount,
                filter = f,
                heroes = heroes,
                rails = result.rails,
                errorMessage = result.errors.firstOrNull(),
            )
        }
    }
}
