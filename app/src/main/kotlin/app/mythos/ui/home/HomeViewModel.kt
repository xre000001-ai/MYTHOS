package app.mythos.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.mythos.core.model.CatalogRail
import app.mythos.core.model.MediaItem
import app.mythos.core.model.RailStyle
import app.mythos.core.sources.remote.CinemetaRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

data class HomeUiState(
    val loading: Boolean = true,
    val offlineFallback: Boolean = false,
    val filter: HomeFilter = HomeFilter.ALL,
    val heroes: List<MediaItem> = emptyList(),
    val rails: List<CatalogRail> = emptyList(),
    val errorMessage: String? = null,
)

enum class HomeFilter(val label: String) {
    ALL("All"),
    MOVIES("Movies"),
    SERIES("Series"),
}

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val cinemeta: CinemetaRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(HomeUiState())
    val state: StateFlow<HomeUiState> = _state.asStateFlow()

    private var cachedMovies: List<MediaItem> = emptyList()
    private var cachedSeries: List<MediaItem> = emptyList()
    private var cachedTopMovies: List<MediaItem> = emptyList()
    private var cachedTopSeries: List<MediaItem> = emptyList()

    init {
        refresh()
    }

    fun setFilter(filter: HomeFilter) {
        _state.value = _state.value.copy(filter = filter)
        publishRails(offline = _state.value.offlineFallback)
    }

    fun refresh() {
        viewModelScope.launch {
            _state.value = _state.value.copy(loading = true, errorMessage = null)
            val popMovies = async { cinemeta.fetchPopularMovies() }
            val popSeries = async { cinemeta.fetchPopularSeries() }
            val topMovies = async { cinemeta.fetchFeaturedMovies() }
            val topSeries = async { cinemeta.fetchFeaturedSeries() }

            val pm = popMovies.await().getOrDefault(emptyList())
            val ps = popSeries.await().getOrDefault(emptyList())
            val tm = topMovies.await().getOrDefault(emptyList())
            val ts = topSeries.await().getOrDefault(emptyList())

            if (pm.isNotEmpty() || ps.isNotEmpty()) {
                cachedMovies = pm
                cachedSeries = ps
                cachedTopMovies = tm
                cachedTopSeries = ts
                publishRails(offline = false)
            } else {
                // Graceful offline fallback ONLY when network is unavailable
                cachedMovies = ShowcaseCatalog.heroes
                cachedSeries = emptyList()
                publishRails(offline = true)
            }
        }
    }

    private fun publishRails(offline: Boolean) {
        val f = _state.value.filter
        val heroPool = when (f) {
            HomeFilter.MOVIES -> cachedMovies
            HomeFilter.SERIES -> cachedSeries.ifEmpty { cachedMovies }
            HomeFilter.ALL -> (cachedMovies.take(3) + cachedSeries.take(2)).ifEmpty { cachedMovies }
        }.take(5)

        val rails = buildList {
            if (f != HomeFilter.SERIES && cachedMovies.isNotEmpty()) {
                add(CatalogRail("top_movies", "Top 10 Movies Today", style = RailStyle.TOP_RANKED, items = cachedMovies.take(10)))
                add(CatalogRail("popular_movies", "Popular Movies", items = cachedMovies.drop(10).ifEmpty { cachedMovies }))
            }
            if (f != HomeFilter.MOVIES && cachedSeries.isNotEmpty()) {
                add(CatalogRail("top_series", "Top 10 Series Today", style = RailStyle.TOP_RANKED, items = cachedSeries.take(10)))
                add(CatalogRail("popular_series", "Popular Series", items = cachedSeries.drop(10).ifEmpty { cachedSeries }))
            }
            if (f != HomeFilter.SERIES && cachedTopMovies.isNotEmpty()) {
                add(CatalogRail("featured_movies", "Critically Acclaimed Films", items = cachedTopMovies.take(15)))
            }
            if (f != HomeFilter.MOVIES && cachedTopSeries.isNotEmpty()) {
                add(CatalogRail("featured_series", "Top Rated Series", items = cachedTopSeries.take(15)))
            }
            if (offline) {
                addAll(ShowcaseCatalog.rails)
            }
        }

        _state.value = HomeUiState(
            loading = false,
            offlineFallback = offline,
            filter = f,
            heroes = heroPool,
            rails = rails,
            errorMessage = if (offline) "Offline — showing cached placeholders. Pull or tap Retry when connected." else null,
        )
    }
}
