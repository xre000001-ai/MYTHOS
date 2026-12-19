package app.mythos.ui.details

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.mythos.core.database.LibraryDao
import app.mythos.core.database.LibraryItemEntity
import app.mythos.core.model.MediaItem
import app.mythos.core.model.MediaKind
import app.mythos.core.model.RankedStream
import app.mythos.core.model.StreamCandidate
import app.mythos.core.model.StreamFilter
import app.mythos.core.model.StreamSortMode
import app.mythos.core.player.ExternalSubtitleInput
import app.mythos.core.sources.ranking.DeviceCapabilityProbe
import app.mythos.core.sources.ranking.SmartStreamRanker
import app.mythos.core.sources.remote.AddonExternalLink
import app.mythos.core.sources.remote.AddonSubtitleDto
import app.mythos.data.ActivePlaybackSession
import app.mythos.data.InstalledAddonRepository
import app.mythos.data.PlaybackSessionStore
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

data class DetailsUiState(
    val loading: Boolean = true,
    val streamsLoading: Boolean = false,
    val item: MediaItem? = null,
    val legalLinks: List<AddonExternalLink> = emptyList(),
    val subtitles: List<AddonSubtitleDto> = emptyList(),
    val rankedStreams: List<RankedStream> = emptyList(),
    val skippedP2pCount: Int = 0,
    val streamsError: String? = null,
    val moreLikeThis: List<MediaItem> = emptyList(),
)

@HiltViewModel
class DetailsViewModel @Inject constructor(
    private val addonRepo: InstalledAddonRepository,
    private val ranker: SmartStreamRanker,
    private val capabilityProbe: DeviceCapabilityProbe,
    private val libraryDao: LibraryDao,
    private val sessionStore: PlaybackSessionStore,
) : ViewModel() {

    fun preparePlaybackSession(
        title: String,
        stream: StreamCandidate,
        mediaId: String,
        mediaType: String,
        episodeKey: String,
    ) {
        val extSubs = _state.value.subtitles.map { sub ->
            ExternalSubtitleInput(
                url = sub.url,
                language = sub.lang,
                label = sub.subtitleFileName ?: sub.lang.uppercase(),
            )
        }
        sessionStore.current = ActivePlaybackSession(
            title = title,
            streamUrl = stream.url,
            headers = stream.headers,
            subtitles = extSubs,
            mediaId = mediaId,
            mediaType = mediaType,
            episodeKey = episodeKey,
        )
    }

    private val _state = MutableStateFlow(DetailsUiState())
    val state: StateFlow<DetailsUiState> = _state.asStateFlow()

    fun load(mediaId: String, mediaType: String) {
        viewModelScope.launch {
            val cached = addonRepo.getCachedItem(mediaId)
            _state.value = DetailsUiState(loading = cached == null, item = cached)

            val metaJob = async { addonRepo.fetchMeta(mediaType, mediaId) }
            val subsJob = async { addonRepo.fetchSubtitles(mediaType, mediaId) }

            val meta = metaJob.await() ?: cached ?: MediaItem(
                id = mediaId,
                title = mediaId,
                kind = if (mediaType.equals("series", true)) MediaKind.SERIES else MediaKind.MOVIE,
            )
            val subs = subsJob.await()

            _state.value = DetailsUiState(
                loading = false,
                item = meta,
                subtitles = subs,
            )
        }
    }

    fun loadStreams(streamId: String, mediaType: String) {
        viewModelScope.launch {
            _state.value = _state.value.copy(streamsLoading = true, streamsError = null)
            val bundle = addonRepo.fetchStreams(mediaType, streamId)
            val ranked = ranker.filterAndRank(
                candidates = bundle.directPlayable,
                capabilities = capabilityProbe.probe(),
                filter = StreamFilter(hideLowQuality = false),
                sortMode = StreamSortMode.BEST_MATCH,
            )
            val error = when {
                ranked.isEmpty() && bundle.externalLinks.isEmpty() && bundle.skippedP2pHashes.isNotEmpty() ->
                    "Installed addons returned ${bundle.skippedP2pHashes.size} P2P/torrent source(s) only. Direct HTTP/HLS playback is required."
                ranked.isEmpty() && bundle.externalLinks.isEmpty() ->
                    "No streams returned by your installed addons for this title."
                else -> null
            }
            _state.value = _state.value.copy(
                streamsLoading = false,
                rankedStreams = ranked,
                legalLinks = bundle.externalLinks,
                skippedP2pCount = bundle.skippedP2pHashes.size,
                streamsError = error,
            )
        }
    }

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
}
