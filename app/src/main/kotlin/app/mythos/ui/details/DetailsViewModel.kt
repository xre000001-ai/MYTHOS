package app.mythos.ui.details

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Environment
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.mythos.core.database.LibraryDao
import app.mythos.core.database.LibraryItemEntity
import app.mythos.core.database.SourceDao
import app.mythos.core.database.WatchProgressDao
import app.mythos.core.model.EpisodeSortOrder
import app.mythos.core.model.MediaItem
import app.mythos.core.model.MediaKind
import app.mythos.core.model.RankedStream
import app.mythos.core.model.StreamCandidate
import app.mythos.core.model.StreamFilter
import app.mythos.core.model.StreamSortMode
import app.mythos.core.model.VideoResolution
import app.mythos.core.player.ExternalSubtitleInput
import app.mythos.core.sources.ranking.DeviceCapabilityProbe
import app.mythos.core.sources.ranking.SmartStreamRanker
import app.mythos.core.sources.remote.AddonExternalLink
import app.mythos.core.sources.remote.AddonSubtitleDto
import app.mythos.data.ActivePlaybackSession
import app.mythos.data.InstalledAddonRepository
import app.mythos.data.PlaybackSessionStore
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

data class DetailsUiState(
    val loading: Boolean = true,
    val streamsLoading: Boolean = false,
    val item: MediaItem? = null,
    val legalLinks: List<AddonExternalLink> = emptyList(),
    val subtitles: List<AddonSubtitleDto> = emptyList(),
    val allRawStreams: List<StreamCandidate> = emptyList(),
    val rankedStreams: List<RankedStream> = emptyList(),
    val pinnedSourceIds: Set<String> = emptySet(),
    val streamQuery: String = "",
    val selectedResolution: VideoResolution? = null,
    val selectedProviderId: String? = null,
    val sortMode: StreamSortMode = StreamSortMode.BEST_MATCH,
    val episodeQuery: String = "",
    val episodeSort: EpisodeSortOrder = EpisodeSortOrder.EPISODE_ASC,
    val lastStreamUrl: String? = null,
    val resumePositionMs: Long = 0L,
    val watchedEpisodeKeys: Set<String> = emptySet(),
    val skippedP2pCount: Int = 0,
    val streamsError: String? = null,
    val downloadNotice: String? = null,
)

@HiltViewModel
class DetailsViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val addonRepo: InstalledAddonRepository,
    private val ranker: SmartStreamRanker,
    private val capabilityProbe: DeviceCapabilityProbe,
    private val libraryDao: LibraryDao,
    private val sourceDao: SourceDao,
    private val watchProgressDao: WatchProgressDao,
    private val sessionStore: PlaybackSessionStore,
) : ViewModel() {

    private val _state = MutableStateFlow(DetailsUiState())
    val state: StateFlow<DetailsUiState> = _state.asStateFlow()

    fun load(mediaId: String, mediaType: String) {
        viewModelScope.launch {
            val cached = addonRepo.getCachedItem(mediaId)
            _state.value = DetailsUiState(loading = cached == null, item = cached)

            val metaJob = async { addonRepo.fetchMeta(mediaType, mediaId) }
            val subsJob = async { addonRepo.fetchSubtitles(mediaType, mediaId) }
            val lastUrl = runCatching { watchProgressDao.getLastStreamUrl("default", mediaId) }.getOrNull()
            val pinned = runCatching {
                sourceDao.observeSources().first().filter { it.isPinned }.map { it.id }.toSet()
            }.getOrDefault(emptySet())
            val history = runCatching {
                watchProgressDao.observeHistory("default").first().filter { it.mediaId == mediaId }
            }.getOrDefault(emptyList())
            val latest = history.maxByOrNull { it.updatedAtEpochMs }

            val meta = metaJob.await() ?: cached ?: MediaItem(
                id = mediaId,
                title = mediaId,
                kind = if (mediaType.equals("series", true)) MediaKind.SERIES else MediaKind.MOVIE,
            )
            val subs = subsJob.await()

            _state.value = _state.value.copy(
                loading = false,
                item = meta,
                subtitles = subs,
                pinnedSourceIds = pinned,
                lastStreamUrl = lastUrl,
                resumePositionMs = latest?.positionMs ?: 0L,
                watchedEpisodeKeys = history.filter { it.isWatched }.map { it.episodeKey }.toSet(),
            )
        }
    }

    fun loadStreams(streamId: String, mediaType: String, preferredAudioLang: String = "en", smartSort: Boolean = true) {
        viewModelScope.launch {
            _state.value = _state.value.copy(streamsLoading = true, streamsError = null, downloadNotice = null)
            val bundle = addonRepo.fetchStreams(mediaType, streamId)
            val marked = bundle.directPlayable.map { cand ->
                cand.copy(isLastUsed = cand.url == _state.value.lastStreamUrl)
            }
            _state.value = _state.value.copy(
                streamsLoading = false,
                allRawStreams = marked,
                legalLinks = bundle.externalLinks,
                skippedP2pCount = bundle.skippedP2pHashes.size,
            )
            reRank(preferredAudioLang, smartSort)
            val s = _state.value
            val err = when {
                s.rankedStreams.isEmpty() && s.legalLinks.isEmpty() && s.skippedP2pCount > 0 ->
                    "Installed addons returned ${s.skippedP2pCount} P2P/torrent source(s) only. Direct HTTP/HLS playback is required."
                s.allRawStreams.isEmpty() && s.legalLinks.isEmpty() ->
                    "No streams returned by your installed addons for this title."
                else -> null
            }
            _state.value = _state.value.copy(streamsError = err)
        }
    }

    fun updateStreamQuery(q: String, preferredAudioLang: String, smartSort: Boolean) {
        _state.value = _state.value.copy(streamQuery = q)
        reRank(preferredAudioLang, smartSort)
    }

    fun setResolutionFilter(res: VideoResolution?, preferredAudioLang: String, smartSort: Boolean) {
        _state.value = _state.value.copy(selectedResolution = res)
        reRank(preferredAudioLang, smartSort)
    }

    fun setProviderFilter(providerId: String?, preferredAudioLang: String, smartSort: Boolean) {
        _state.value = _state.value.copy(selectedProviderId = providerId)
        reRank(preferredAudioLang, smartSort)
    }

    fun setSortMode(mode: StreamSortMode, preferredAudioLang: String, smartSort: Boolean) {
        _state.value = _state.value.copy(sortMode = mode)
        reRank(preferredAudioLang, smartSort)
    }

    fun togglePinSource(providerId: String, preferredAudioLang: String, smartSort: Boolean) {
        val current = _state.value.pinnedSourceIds
        val pin = providerId !in current
        viewModelScope.launch {
            sourceDao.setPinned(providerId, pin)
            _state.value = _state.value.copy(
                pinnedSourceIds = if (pin) current + providerId else current - providerId,
            )
            reRank(preferredAudioLang, smartSort)
        }
    }

    fun setEpisodeQuery(q: String) {
        _state.value = _state.value.copy(episodeQuery = q)
    }

    fun cycleEpisodeSort() {
        val next = EpisodeSortOrder.entries[(_state.value.episodeSort.ordinal + 1) % EpisodeSortOrder.entries.size]
        _state.value = _state.value.copy(episodeSort = next)
    }

    fun enqueueDownload(title: String, stream: StreamCandidate, wifiOnly: Boolean) {
        runCatching {
            val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            val req = DownloadManager.Request(Uri.parse(stream.url))
                .setTitle(title)
                .setDescription("${stream.providerName} · ${stream.resolution.label}")
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setAllowedOverMetered(!wifiOnly)
                .setDestinationInExternalFilesDir(context, Environment.DIRECTORY_MOVIES, "MYTHOS_${title.replace(Regex("[^a-zA-Z0-9._-]"), "_")}.mp4")
            stream.headers.forEach { (k, v) -> req.addRequestHeader(k, v) }
            dm.enqueue(req)
        }.fold(
            onSuccess = { _state.value = _state.value.copy(downloadNotice = "Queued download: $title (${if (wifiOnly) "Wi-Fi only" else "Any network"})") },
            onFailure = { err -> _state.value = _state.value.copy(downloadNotice = "Download failed: ${err.message}") },
        )
    }

    private fun reRank(preferredAudioLang: String, smartSort: Boolean) {
        val s = _state.value
        val byProvider = if (s.selectedProviderId == null) s.allRawStreams else s.allRawStreams.filter { it.providerId == s.selectedProviderId }
        val filter = StreamFilter(
            resolutions = if (s.selectedResolution != null) setOf(s.selectedResolution) else emptySet(),
            hideLowQuality = false,
            query = s.streamQuery,
            pinnedProviderIds = s.pinnedSourceIds,
        )
        val effectiveSort = if (smartSort) s.sortMode else StreamSortMode.PROVIDER_ORDER
        val caps = capabilityProbe.probe(preferredLanguages = listOf(preferredAudioLang))
        val ranked = ranker.filterAndRank(
            candidates = byProvider,
            capabilities = caps,
            filter = filter,
            sortMode = effectiveSort,
        )
        _state.value = s.copy(rankedStreams = ranked)
    }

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
        val resumeMs = if (stream.url == _state.value.lastStreamUrl) _state.value.resumePositionMs else 0L
        sessionStore.current = ActivePlaybackSession(
            title = title,
            streamUrl = stream.url,
            headers = stream.headers,
            subtitles = extSubs,
            mediaId = mediaId,
            mediaType = mediaType,
            episodeKey = episodeKey,
            startPositionMs = resumeMs,
        )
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
