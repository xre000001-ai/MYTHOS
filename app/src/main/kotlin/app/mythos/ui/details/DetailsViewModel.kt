package app.mythos.ui.details

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.mythos.core.database.LibraryDao
import app.mythos.core.database.LibraryItemEntity
import app.mythos.core.model.MediaItem
import app.mythos.core.model.MediaKind
import app.mythos.core.model.RankedStream
import app.mythos.core.model.SourceReleaseType
import app.mythos.core.model.StreamCandidate
import app.mythos.core.model.StreamFilter
import app.mythos.core.model.StreamSortMode
import app.mythos.core.model.VideoResolution
import app.mythos.core.sources.ranking.DeviceCapabilityProbe
import app.mythos.core.sources.ranking.SmartStreamRanker
import app.mythos.core.sources.remote.AddonExternalLink
import app.mythos.core.sources.remote.AddonSubtitleDto
import app.mythos.core.sources.remote.CinemetaRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

data class DetailsUiState(
    val loading: Boolean = true,
    val item: MediaItem? = null,
    val legalLinks: List<AddonExternalLink> = emptyList(),
    val subtitles: List<AddonSubtitleDto> = emptyList(),
    val rankedStreams: List<RankedStream> = emptyList(),
    val moreLikeThis: List<MediaItem> = emptyList(),
    val error: String? = null,
)

@HiltViewModel
class DetailsViewModel @Inject constructor(
    private val cinemeta: CinemetaRepository,
    private val ranker: SmartStreamRanker,
    private val capabilityProbe: DeviceCapabilityProbe,
    private val libraryDao: LibraryDao,
) : ViewModel() {

    private val _state = MutableStateFlow(DetailsUiState())
    val state: StateFlow<DetailsUiState> = _state.asStateFlow()

    fun toggleSave(item: MediaItem, currentlySaved: Boolean) {
        viewModelScope.launch {
            if (currentlySaved) {
                libraryDao.remove("default", item.id)
            } else {
                libraryDao.upsert(
                    LibraryItemEntity(
                        profileId = "default",
                        mediaId = item.id,
                        title = item.title,
                        kind = if (item.kind == MediaKind.SERIES) "series" else "movie",
                        posterUrl = item.posterUrl ?: item.backdropUrl,
                        year = item.year,
                        rating = item.rating,
                        userRating = null,
                        addedAtEpochMs = System.currentTimeMillis(),
                    ),
                )
            }
        }
    }

    fun setRating(item: MediaItem, rating: Int) {
        viewModelScope.launch {
            libraryDao.upsert(
                LibraryItemEntity(
                    profileId = "default",
                    mediaId = item.id,
                    title = item.title,
                    kind = if (item.kind == MediaKind.SERIES) "series" else "movie",
                    posterUrl = item.posterUrl ?: item.backdropUrl,
                    year = item.year,
                    rating = item.rating,
                    userRating = rating.coerceIn(1, 10),
                    addedAtEpochMs = System.currentTimeMillis(),
                ),
            )
        }
    }

    /**
     * watchHubEnabled defaults to false to respect WatchHub's API authorization notice.
     * Users can explicitly opt in from Addons.
     */
    fun load(mediaId: String, mediaType: String, watchHubEnabled: Boolean = false) {
        viewModelScope.launch {
            _state.value = DetailsUiState(loading = true)
            val metaJob = async { cinemeta.fetchMeta(mediaType, mediaId) }
            val linksJob = async {
                if (watchHubEnabled) cinemeta.fetchLegalWatchLinks(mediaType, mediaId) else Result.success(emptyList())
            }
            val subsJob = async { cinemeta.fetchSubtitles(mediaType, mediaId) }
            val relatedJob = async {
                if (mediaType.equals("series", true)) cinemeta.fetchPopularSeries() else cinemeta.fetchPopularMovies()
            }

            val meta = metaJob.await().getOrNull()
            val links = linksJob.await().getOrDefault(emptyList())
            val subs = subsJob.await().getOrDefault(emptyList())
            val related = relatedJob.await().getOrDefault(emptyList()).filter { it.id != mediaId }.take(10)

            // Open public HLS/MP4 test streams so ExoPlayer works out of the box alongside BYO sources
            val demoDirectStreams = listOf(
                StreamCandidate(
                    id = "mux-hls",
                    url = "https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8",
                    title = "1080p Adaptive HLS · Public Demo Stream",
                    providerId = "open-hls",
                    providerName = "Open Test HLS",
                    resolution = VideoResolution.FHD_1080,
                    releaseType = SourceReleaseType.HLS_ADAPTIVE,
                ),
                StreamCandidate(
                    id = "bbb-mp4",
                    url = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/BigBuckBunny.mp4",
                    title = "1080p MP4 · Blender Open Movie",
                    providerId = "open-mp4",
                    providerName = "Blender Mirror",
                    resolution = VideoResolution.FHD_1080,
                    releaseType = SourceReleaseType.WEB_DL,
                ),
            )

            val ranked = ranker.filterAndRank(
                candidates = demoDirectStreams,
                capabilities = capabilityProbe.probe(),
                filter = StreamFilter(),
                sortMode = StreamSortMode.BEST_MATCH,
            )

            _state.value = DetailsUiState(
                loading = false,
                item = meta ?: MediaItem(
                    id = mediaId,
                    title = mediaId,
                    kind = if (mediaType.equals("series", true)) MediaKind.SERIES else MediaKind.MOVIE,
                ),
                legalLinks = links,
                subtitles = subs,
                rankedStreams = ranked,
                moreLikeThis = related,
                error = if (meta == null) "Could not load full metadata online." else null,
            )
        }
    }
}
