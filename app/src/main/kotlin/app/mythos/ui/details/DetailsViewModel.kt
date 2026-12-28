package app.mythos.ui.details

import android.app.DownloadManager
import android.content.Context
import androidx.core.net.toUri
import android.os.Environment
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.mythos.core.database.LibraryDao
import app.mythos.core.database.LibraryItemEntity
import app.mythos.core.database.SourceDao
import app.mythos.core.database.WatchProgressDao
import app.mythos.core.database.WatchProgressEntity
import app.mythos.core.model.ArtworkPolicy
import app.mythos.core.model.CatalogOrganizer
import app.mythos.core.model.DeviceCapabilities
import app.mythos.core.model.EpisodeSortOrder
import app.mythos.core.model.HdrFormat
import app.mythos.core.model.NuvioBehaviorPolicies
import app.mythos.core.model.MediaItem
import app.mythos.core.model.MediaKind
import app.mythos.core.model.NextEpisodeInfo
import app.mythos.core.model.RankedStream
import app.mythos.core.model.StreamCandidate
import app.mythos.core.model.StreamFilter
import app.mythos.core.model.StreamSortMode
import app.mythos.core.model.VideoCodec
import app.mythos.core.model.VideoResolution
import app.mythos.core.player.ExternalSubtitleInput
import app.mythos.core.preferences.MythosAppPreferences
import app.mythos.core.sources.plugin.PluginManager
import app.mythos.core.sources.ranking.DeviceCapabilityProbe
import app.mythos.core.sources.ranking.SmartStreamRanker
import app.mythos.core.sources.remote.AddonExternalLink
import app.mythos.core.sources.remote.AddonSubtitleDto
import app.mythos.core.sources.remote.MetaMerger
import app.mythos.core.sources.remote.TmdbClient
import app.mythos.core.sources.remote.TmdbEnrichment
import app.mythos.data.ActivePlaybackSession
import app.mythos.data.FallbackStreamCandidate
import app.mythos.data.InstalledAddonRepository
import app.mythos.data.PlaybackSessionStore
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Collections
import javax.inject.Inject

data class CachedStreamBundle(
    val directPlayable: List<StreamCandidate>,
    val externalLinks: List<AddonExternalLink>,
    val skippedP2pCount: Int,
    val addonErrors: List<String>,
    val fetchedAtEpochMs: Long,
    val queriedAddonCount: Int = 0,
    val enabledStreamAddonCount: Int = 0,
    val queriedAddons: List<Pair<String, String>> = emptyList(),
    val loadingAddonIds: Set<String> = emptySet(),
)

data class DetailsUiState(
    val loading: Boolean = true,
    val metaFinalized: Boolean = false,
    val metaError: String? = null,
    val metaAddonErrors: List<String> = emptyList(),
    val streamsLoading: Boolean = false,
    val activeStreamId: String? = null,
    val isStreamsFromCache: Boolean = false,
    val streamsFetchedAtEpochMs: Long? = null,
    val addonStreamErrors: List<String> = emptyList(),
    val queriedStreamAddonCount: Int = 0,
    val enabledStreamAddonCount: Int = 0,
    val queriedAddons: List<Pair<String, String>> = emptyList(),
    val loadingAddonIds: Set<String> = emptySet(),
    val addonLogos: Map<String, String> = emptyMap(),
    val item: MediaItem? = null,
    val recommendations: List<MediaItem> = emptyList(),
    val collectionTitle: String = "",
    val collectionItems: List<MediaItem> = emptyList(),
    val isSaved: Boolean = false,
    val userRating: Int = 0,
    val legalLinks: List<AddonExternalLink> = emptyList(),
    val subtitles: List<AddonSubtitleDto> = emptyList(),
    val allRawStreams: List<StreamCandidate> = emptyList(),
    val rankedStreams: List<RankedStream> = emptyList(),
    val totalAvailableStreamCount: Int = 0,
    val deviceCaps: DeviceCapabilities = DeviceCapabilities(),
    val pinnedSourceIds: Set<String> = emptySet(),
    val streamQuery: String = "",
    val selectedResolution: VideoResolution? = null,
    val selectedHdr: HdrFormat? = null,
    val selectedCodec: VideoCodec? = null,
    val instantOnly: Boolean = false,
    val hideLowQuality: Boolean = true,
    val selectedProviderId: String? = null,
    val sortMode: StreamSortMode = StreamSortMode.PROVIDER_ORDER,
    val episodeQuery: String = "",
    val episodeSort: EpisodeSortOrder = EpisodeSortOrder.EPISODE_ASC,
    val lastStreamUrl: String? = null,
    val lastEpisodeKey: String? = null,
    val resumePositionMs: Long = 0L,
    val watchedEpisodeKeys: Set<String> = emptySet(),
    val episodeProgressMap: Map<String, Float> = emptyMap(),
    val episodePositionMsMap: Map<String, Long> = emptyMap(),
    val episodeLastStreamUrlMap: Map<String, String> = emptyMap(),
    val externalRatings: List<app.mythos.core.sources.remote.ExternalRatingBadge> = emptyList(),
    val studios: List<String> = emptyList(),
    val networks: List<String> = emptyList(),
    val studioBadges: List<app.mythos.core.sources.remote.TmdbCompanyBadge> = emptyList(),
    val networkBadges: List<app.mythos.core.sources.remote.TmdbCompanyBadge> = emptyList(),
    val artworkUrls: List<String> = emptyList(),
    val seasonPosters: List<Pair<Int, String>> = emptyList(),
    val tmdbId: Long = 0L,
    val reviews: List<Pair<String, String>> = emptyList(),
    val skippedP2pCount: Int = 0,
    val streamsError: String? = null,
    val downloadNotice: String? = null,
    val smartAutoPlayTriggered: Boolean = false,
)

@HiltViewModel
class DetailsViewModel @Inject constructor(
    @param:ApplicationContext @field:ApplicationContext private val context: Context,
    private val addonRepo: InstalledAddonRepository,
    private val pluginManager: PluginManager,
    private val tmdbClient: TmdbClient,
    private val externalRatingsClient: app.mythos.core.sources.remote.ExternalRatingsClient,
    private val ranker: SmartStreamRanker,
    private val capabilityProbe: DeviceCapabilityProbe,
    private val libraryDao: LibraryDao,
    private val sourceDao: SourceDao,
    private val watchProgressDao: WatchProgressDao,
    private val sessionStore: PlaybackSessionStore,
) : ViewModel() {

    private val _state = MutableStateFlow(DetailsUiState())
    val state: StateFlow<DetailsUiState> = _state.asStateFlow()

    // In-memory stream cache per episode/movie so dismissing & reopening Sources NEVER re-fetches!
    // Users explicitly tap the Refresh button to force a new addon network fetch.
    private val streamCache = mutableMapOf<String, CachedStreamBundle>()
    private val episodeSubtitleCache = mutableMapOf<String, List<AddonSubtitleDto>>()
    private var rootSubtitles: List<AddonSubtitleDto> = emptyList()
    private var rootSubtitlesFetchedForId: String? = null
    private var loadedRootMediaId: String? = null
    private var loadedMediaType: String = "movie"
    private var loadedSourceAddonId: String = ""
    @Volatile private var tmdbEnrichmentItem: MediaItem? = null
    @Volatile private var lastFailedBackdropUrl: String? = null
    private data class DetailsDbSnapshot(
        val savedRow: LibraryItemEntity?,
        val lastUrl: String?,
        val pinned: Set<String>,
        val logos: Map<String, String>,
        val history: List<WatchProgressEntity>,
        val latest: WatchProgressEntity?,
        val progressMap: Map<String, Float>,
        val positionMsMap: Map<String, Long>,
        val lastUrlMap: Map<String, String>,
    )

    @Volatile private var loadedMediaKey: String? = null
    private var loadJob: Job? = null
    private var streamFetchJob: Job? = null
    private var inFlightStreamKey: String? = null

    fun load(
        mediaId: String,
        mediaType: String,
        prefs: MythosAppPreferences,
        forceRefresh: Boolean = false,
        sourceAddonId: String = "",
    ) {
        val profileId = prefs.activeProfileId.ifBlank { "default" }
        val cleanSourceAddon = sourceAddonId.trim()
        val mediaKey = "$mediaType::$mediaId::$cleanSourceAddon"
        val isSameMedia = loadedMediaKey == mediaKey
        loadedMediaKey = mediaKey
        loadedMediaType = mediaType
        loadedSourceAddonId = cleanSourceAddon
        loadJob?.cancel()
        if (!isSameMedia) {
            streamFetchJob?.cancel()
            streamFetchJob = null
            inFlightStreamKey = null
            streamCache.clear()
            episodeSubtitleCache.clear()
            rootSubtitles = emptyList()
            rootSubtitlesFetchedForId = null
            loadedRootMediaId = mediaId
            tmdbEnrichmentItem = null
            lastFailedBackdropUrl = null
        } else if (forceRefresh) {
            tmdbEnrichmentItem = null
            lastFailedBackdropUrl = null
        }

        loadJob = viewModelScope.launch {
            val prev = _state.value
            val fastReturnFromPlayer = !forceRefresh && isSameMedia && prev.item != null && !prev.loading
            _state.value = if (fastReturnFromPlayer) {
                // Preserve complete loaded metadata, fetched streams, filters, and cache state when returning from PlayerScreen!
                prev.copy(
                    metaFinalized = true,
                    hideLowQuality = prefs.hideLowQualityStreams,
                    sortMode = prefs.defaultStreamSortMode,
                )
            } else {
                // Wait strictly for addon /meta/ response before revealing the Details screen (app zero metadata).
                DetailsUiState(
                    loading = true,
                    metaFinalized = false,
                    item = null,
                    hideLowQuality = prefs.hideLowQualityStreams,
                    sortMode = prefs.defaultStreamSortMode,
                )
            }

            // Fast return: refresh local Room progress/saved status only — zero redundant addon network traffic!
            if (fastReturnFromPlayer) {
                val canonicalId = loadedRootMediaId?.takeIf { it.isNotBlank() } ?: mediaId
                val savedRow = suspendOrNull { libraryDao.getItem(profileId, canonicalId) ?: libraryDao.getItem(profileId, mediaId) }
                val lastUrl = suspendOrNull {
                    watchProgressDao.getLastStreamUrl(profileId, canonicalId)
                        ?: if (canonicalId != mediaId) watchProgressDao.getLastStreamUrl(profileId, mediaId) else null
                }
                val history = suspendOrNull {
                    watchProgressDao.observeHistory(profileId).first().filter { it.mediaId == canonicalId || it.mediaId == mediaId }
                }.orEmpty()
                val logos = suspendOrNull {
                    addonRepo.installedAddons.first()
                        .mapNotNull { addon -> addon.manifest.logo?.takeIf { it.isNotBlank() }?.let { addon.id to it } }
                        .toMap()
                }.orEmpty()
                val latest = history.maxByOrNull { it.updatedAtEpochMs }
                val progressMap = history.associate { rec ->
                    val pct = if (rec.isWatched) 1f else if (rec.durationMs > 0L) (rec.positionMs.toFloat() / rec.durationMs.toFloat()).coerceIn(0f, 1f) else 0f
                    rec.episodeKey to pct
                }
                val positionMsMap = history
                    .filter { !it.isWatched && it.positionMs > 15_000L }
                    .associate { it.episodeKey to it.positionMs }
                val lastUrlMap = history
                    .mapNotNull { rec -> rec.lastStreamUrl?.takeIf { it.isNotBlank() }?.let { rec.episodeKey to it } }
                    .toMap()
                _state.value = _state.value.copy(
                    isSaved = savedRow != null,
                    userRating = savedRow?.userRating ?: 0,
                    addonLogos = logos.ifEmpty { _state.value.addonLogos },
                    lastStreamUrl = lastUrl,
                    lastEpisodeKey = latest?.episodeKey,
                    resumePositionMs = if (latest?.isWatched == false) latest.positionMs else 0L,
                    watchedEpisodeKeys = history.filter { it.isWatched }.map { it.episodeKey }.toSet(),
                    episodeProgressMap = progressMap,
                    episodePositionMsMap = positionMsMap,
                    episodeLastStreamUrlMap = lastUrlMap,
                )
                return@launch
            }

            // Run local Room/DataStore reads in parallel with the hedged addon /meta/ request so opening Details
            // never waits on a serial DB waterfall before the network call even starts.
            val dbDeferred = async {
                val savedDeferred = async { suspendOrNull { libraryDao.getItem(profileId, mediaId) } }
                val lastUrlDeferred = async { suspendOrNull { watchProgressDao.getLastStreamUrl(profileId, mediaId) } }
                val pinnedDeferred = async {
                    suspendOrNull {
                        sourceDao.observeSources().first().filter { it.isPinned }.map { it.id }.toSet()
                    }.orEmpty()
                }
                val logosDeferred = async {
                    suspendOrNull {
                        addonRepo.installedAddons.first()
                            .mapNotNull { addon -> addon.manifest.logo?.takeIf { it.isNotBlank() }?.let { addon.id to it } }
                            .toMap()
                    }.orEmpty()
                }
                val historyDeferred = async {
                    suspendOrNull {
                        watchProgressDao.observeHistory(profileId).first().filter { it.mediaId == mediaId }
                    }.orEmpty()
                }
                val savedRowLocal = savedDeferred.await()
                val lastUrlLocal = lastUrlDeferred.await()
                val pinnedLocal = pinnedDeferred.await()
                val logosLocal = logosDeferred.await()
                val historyLocal = historyDeferred.await()
                val latestLocal = historyLocal.maxByOrNull { it.updatedAtEpochMs }
                val progressMapLocal = historyLocal.associate { rec ->
                    val pct = if (rec.isWatched) 1f else if (rec.durationMs > 0L) (rec.positionMs.toFloat() / rec.durationMs.toFloat()).coerceIn(0f, 1f) else 0f
                    rec.episodeKey to pct
                }
                val positionMsMapLocal = historyLocal
                    .filter { !it.isWatched && it.positionMs > 15_000L }
                    .associate { it.episodeKey to it.positionMs }
                val lastUrlMapLocal = historyLocal
                    .mapNotNull { rec -> rec.lastStreamUrl?.takeIf { it.isNotBlank() }?.let { rec.episodeKey to it } }
                    .toMap()
                if (loadedMediaKey == mediaKey) {
                    _state.update { cur ->
                        cur.copy(
                            isSaved = savedRowLocal != null,
                            userRating = savedRowLocal?.userRating ?: 0,
                            pinnedSourceIds = pinnedLocal,
                            addonLogos = logosLocal,
                            lastStreamUrl = lastUrlLocal,
                            lastEpisodeKey = latestLocal?.episodeKey,
                            resumePositionMs = if (latestLocal?.isWatched == false) latestLocal.positionMs else 0L,
                            watchedEpisodeKeys = historyLocal.filter { it.isWatched }.map { it.episodeKey }.toSet(),
                            episodeProgressMap = progressMapLocal,
                            episodePositionMsMap = positionMsMapLocal,
                            episodeLastStreamUrlMap = lastUrlMapLocal,
                        )
                    }
                }
                DetailsDbSnapshot(
                    savedRow = savedRowLocal,
                    lastUrl = lastUrlLocal,
                    pinned = pinnedLocal,
                    logos = logosLocal,
                    history = historyLocal,
                    latest = latestLocal,
                    progressMap = progressMapLocal,
                    positionMsMap = positionMsMapLocal,
                    lastUrlMap = lastUrlMapLocal,
                )
            }

            // Priority addon metadata + optional BYO-key TMDB enrichment (strict HTTPS, zero bundled keys):
            // - When no TMDB key is configured: ZERO TMDB API calls (strict addon-only).
            // - When user configured a TMDB v3/v4 key in Settings:
            //   1) Translates `tmdb:` -> `imdbId` when possible so IMDb-only addons stay primary.
            //   2) Fills missing backdrop, logo, cast photos, overview, credits, collections & recommendations
            //      non-destructively (`mergePreservePrimary`) — preserving addon seasons/episodes.
            //   3) Falls back directly to TMDB if the metadata addon fails (e.g. TLS/SSL error or 404).
            val tmdbKey = prefs.tmdbApiKey.trim()
            var preloadedTmdb: TmdbEnrichment? = null
            var lookupId = mediaId
            if (tmdbKey.isNotBlank() && mediaId.startsWith("tmdb:", ignoreCase = true)) {
                preloadedTmdb = tmdbClient.fetchEnrichment(
                    rawId = mediaId,
                    mediaType = mediaType,
                    title = "",
                    year = 0,
                    apiKey = tmdbKey,
                    preferredLanguage = prefs.extended.tmdbPreferredLanguage,
                    originalTitleLanguage = prefs.extended.tmdbOriginalTitleLanguage,
                )
                preloadedTmdb?.meta?.let { tmdbEnrichmentItem = it }
                preloadedTmdb?.imdbId?.takeIf { it.isNotBlank() }?.let { lookupId = it }
            }

            val metaAddonErrors = Collections.synchronizedList(mutableListOf<String>())
            var meta = addonRepo.fetchMetaProgressive(
                type = mediaType,
                id = lookupId,
                forceRefresh = forceRefresh,
                preferredAddonId = cleanSourceAddon.takeIf { it.isNotEmpty() },
                onErrors = { errs ->
                    synchronized(metaAddonErrors) {
                        metaAddonErrors.clear()
                        metaAddonErrors += errs
                    }
                },
            ) { partial ->
                if (loadedMediaKey == mediaKey) {
                    _state.update { cur ->
                        cur.copy(
                            loading = false,
                            metaError = null,
                            item = partial,
                        )
                    }
                }
            }

            // If `lookupId` was translated from `tmdb:` -> `tt...` and no addon served `tt...`, retry raw `mediaId`.
            if (meta == null && lookupId != mediaId) {
                meta = addonRepo.fetchMetaProgressive(
                    type = mediaType,
                    id = mediaId,
                    forceRefresh = forceRefresh,
                    preferredAddonId = cleanSourceAddon.takeIf { it.isNotEmpty() },
                    onErrors = { errs ->
                        synchronized(metaAddonErrors) {
                            metaAddonErrors.clear()
                            metaAddonErrors += errs
                        }
                    },
                ) { partial ->
                    if (loadedMediaKey == mediaKey) {
                        _state.update { cur ->
                            cur.copy(
                                loading = false,
                                metaError = null,
                                item = partial,
                            )
                        }
                    }
                }
            }

            if (meta == null && tmdbKey.isNotBlank()) {
                val fallbackTmdb = preloadedTmdb ?: tmdbClient.fetchEnrichment(
                    rawId = mediaId,
                    mediaType = mediaType,
                    title = "",
                    year = 0,
                    apiKey = tmdbKey,
                    preferredLanguage = prefs.extended.tmdbPreferredLanguage,
                    originalTitleLanguage = prefs.extended.tmdbOriginalTitleLanguage,
                )
                if (fallbackTmdb != null) {
                    preloadedTmdb = fallbackTmdb
                    tmdbEnrichmentItem = fallbackTmdb.meta
                    meta = fallbackTmdb.meta
                }
            }

            val dbSnapshot = dbDeferred.await()
            val savedRow = dbSnapshot.savedRow
            val lastUrl = dbSnapshot.lastUrl
            val pinned = dbSnapshot.pinned
            val logos = dbSnapshot.logos
            val history = dbSnapshot.history
            val latest = dbSnapshot.latest
            val progressMap = dbSnapshot.progressMap
            val positionMsMap = dbSnapshot.positionMsMap
            val lastUrlMap = dbSnapshot.lastUrlMap

            if (loadedMediaKey != mediaKey) return@launch
            if (meta == null) {
                val errorsSnapshot = synchronized(metaAddonErrors) { metaAddonErrors.toList() }
                val errText = when {
                    errorsSnapshot.isNotEmpty() -> errorsSnapshot.joinToString(" · ")
                    else -> "No installed metadata addon returned data for this title ($mediaType / $mediaId)."
                }
                _state.update { cur ->
                    cur.copy(
                        loading = false,
                        metaFinalized = true,
                        metaError = errText,
                        metaAddonErrors = errorsSnapshot,
                        item = null,
                        recommendations = emptyList(),
                        collectionTitle = "",
                        collectionItems = emptyList(),
                        isSaved = savedRow != null,
                        userRating = savedRow?.userRating ?: 0,
                        pinnedSourceIds = pinned,
                        addonLogos = logos,
                        lastStreamUrl = lastUrl,
                        lastEpisodeKey = latest?.episodeKey,
                        resumePositionMs = if (latest?.isWatched == false) latest.positionMs else 0L,
                        watchedEpisodeKeys = history.filter { it.isWatched }.map { it.episodeKey }.toSet(),
                        episodeProgressMap = progressMap,
                        episodePositionMsMap = positionMsMap,
                        episodeLastStreamUrlMap = lastUrlMap,
                    )
                }
                return@launch
            }

            val mergedBase = preloadedTmdb?.meta?.takeIf { meta !== it }?.let { tmdbMeta ->
                MetaMerger.mergePreservePrimary(meta, tmdbMeta)
            } ?: meta
            val resolvedMeta = if (mediaType.equals("anime", true) && mergedBase.kind == MediaKind.SERIES) {
                mergedBase.copy(kind = MediaKind.ANIME)
            } else {
                mergedBase
            }

            val currentBgMissing = !ArtworkPolicy.hasRealBackdrop(resolvedMeta.backdropUrl, resolvedMeta.posterUrl)
            val isSeriesLikeResolved = resolvedMeta.kind == MediaKind.SERIES || resolvedMeta.kind == MediaKind.ANIME ||
                mediaType.equals("series", true) || mediaType.equals("anime", true) || mediaType.equals("tv", true)
            val isTvWithDefaultVideo = (mediaType.equals("tv", true) || resolvedMeta.rawAddonType.equals("tv", true)) &&
                !resolvedMeta.defaultVideoId.isNullOrBlank()
            val currentEpisodesMissing = isSeriesLikeResolved && resolvedMeta.kind != MediaKind.MOVIE &&
                !isTvWithDefaultVideo && resolvedMeta.seasons.none { it.episodes.isNotEmpty() }
            val errorsSnapshot = synchronized(metaAddonErrors) { metaAddonErrors.toList() }
            _state.update { cur ->
                cur.copy(
                    loading = false,
                    metaFinalized = true,
                    metaError = null,
                    metaAddonErrors = if (currentBgMissing || currentEpisodesMissing) errorsSnapshot else emptyList(),
                    item = resolvedMeta,
                    recommendations = preloadedTmdb?.recommendations.orEmpty(),
                    collectionTitle = preloadedTmdb?.collectionTitle.orEmpty(),
                    collectionItems = preloadedTmdb?.collectionItems.orEmpty(),
                    studios = preloadedTmdb?.studios.orEmpty(),
                    networks = preloadedTmdb?.networks.orEmpty(),
                    studioBadges = preloadedTmdb?.studioBadges.orEmpty(),
                    networkBadges = preloadedTmdb?.networkBadges.orEmpty(),
                    artworkUrls = preloadedTmdb?.artworkUrls.orEmpty(),
                    seasonPosters = preloadedTmdb?.seasonPosters.orEmpty(),
                    tmdbId = preloadedTmdb?.tmdbId ?: 0L,
                    isSaved = savedRow != null,
                    userRating = savedRow?.userRating ?: 0,
                    subtitles = mergeAddonSubtitles(
                        episodeSubtitleCache[cur.activeStreamId].orEmpty(),
                        if (isSameMedia) rootSubtitles else emptyList(),
                    ),
                    pinnedSourceIds = pinned,
                    addonLogos = logos,
                    lastStreamUrl = lastUrl,
                    lastEpisodeKey = latest?.episodeKey,
                    resumePositionMs = if (latest?.isWatched == false) latest.positionMs else 0L,
                    watchedEpisodeKeys = history.filter { it.isWatched }.map { it.episodeKey }.toSet(),
                    episodeProgressMap = progressMap,
                    episodePositionMsMap = positionMsMap,
                    episodeLastStreamUrlMap = lastUrlMap,
                )
            }

            // Non-blocking external ratings (MDBList / OMDb BYO keys)
            val mdbKey = if (prefs.extended.mdbListEnabled) prefs.extended.mdbListApiKey.trim() else ""
            val omdbKey = prefs.extended.omdbApiKey.trim()
            val imdbForRatings = resolvedMeta.imdbId?.takeIf { it.startsWith("tt", true) }
                ?: mediaId.substringBefore(':').takeIf { it.startsWith("tt", true) }
            if (imdbForRatings != null && (mdbKey.isNotBlank() || omdbKey.isNotBlank())) {
                launch {
                    val mdb = if (mdbKey.isNotBlank()) externalRatingsClient.fetchMdbListRatings(imdbForRatings, mdbKey) else emptyList()
                    val omdb = if (omdbKey.isNotBlank()) externalRatingsClient.fetchOmdbRatings(imdbForRatings, omdbKey) else emptyList()
                    val combined = (mdb + omdb).distinctBy { it.source }
                    if (combined.isNotEmpty() && loadedMediaKey == mediaKey) {
                        _state.update { it.copy(externalRatings = combined) }
                    }
                }
            }

            // Non-blocking TMDB enrichment when user saved a key in Settings (for non-tmdb: IDs or delayed swap).
            if (preloadedTmdb == null && tmdbKey.isNotBlank()) {
                launch {
                    val enriched = tmdbClient.fetchEnrichment(
                        rawId = resolvedMeta.imdbId?.takeIf { it.isNotBlank() } ?: resolvedMeta.id,
                        mediaType = mediaType,
                        title = resolvedMeta.title,
                        year = resolvedMeta.year,
                        apiKey = tmdbKey,
                        preferredLanguage = prefs.extended.tmdbPreferredLanguage,
                        originalTitleLanguage = prefs.extended.tmdbOriginalTitleLanguage,
                    ) ?: return@launch
                    if (loadedMediaKey != mediaKey) return@launch
                    tmdbEnrichmentItem = enriched.meta
                    _state.update { cur ->
                        val curItem = cur.item
                        val baseMerged = if (curItem == null) {
                            enriched.meta
                        } else {
                            MetaMerger.mergePreservePrimary(curItem, enriched.meta)
                        }
                        val tmdbBg = enriched.meta.backdropUrl?.takeIf {
                            ArtworkPolicy.hasRealBackdrop(it, baseMerged.posterUrl)
                        }
                        val shouldSwapFailedBackdrop = tmdbBg != null &&
                            lastFailedBackdropUrl != null &&
                            baseMerged.backdropUrl == lastFailedBackdropUrl &&
                            tmdbBg != lastFailedBackdropUrl
                        val updatedItem = if (shouldSwapFailedBackdrop) {
                            tmdbEnrichmentItem = null
                            lastFailedBackdropUrl = null
                            baseMerged.copy(
                                backdropUrl = tmdbBg,
                                logoUrl = enriched.meta.logoUrl?.takeIf { it.isNotBlank() } ?: baseMerged.logoUrl,
                            )
                        } else {
                            baseMerged
                        }
                        val bgNowMissing = !ArtworkPolicy.hasRealBackdrop(updatedItem.backdropUrl, updatedItem.posterUrl)
                        val epsNowMissing = isSeriesLikeResolved && updatedItem.kind != MediaKind.MOVIE &&
                            updatedItem.seasons.none { it.episodes.isNotEmpty() }
                        cur.copy(
                            item = updatedItem,
                            metaAddonErrors = if (bgNowMissing || epsNowMissing) cur.metaAddonErrors else emptyList(),
                            recommendations = enriched.recommendations,
                            tmdbId = if (enriched.tmdbId > 0L) enriched.tmdbId else cur.tmdbId,
                            collectionTitle = enriched.collectionTitle,
                            collectionItems = enriched.collectionItems,
                            studios = enriched.studios,
                            networks = enriched.networks,
                            studioBadges = enriched.studioBadges,
                            networkBadges = enriched.networkBadges,
                            artworkUrls = enriched.artworkUrls,
                            seasonPosters = enriched.seasonPosters,
                        )
                    }
                }
            }

            // Non-blocking subtitle resolution STRICTLY for movie-like titles so episode 1 subs
            // never contaminate later episodes of a series/anime (episodes fetch their own subs in loadStreams).
            val isSeriesLike = when (resolvedMeta.kind) {
                MediaKind.MOVIE -> false
                MediaKind.SERIES -> true
                MediaKind.ANIME -> resolvedMeta.seasons.sumOf { it.episodes.size } > 1
                else -> mediaType.equals("series", true) || mediaType.equals("tv", true)
            }
            val effectiveSubType = if (resolvedMeta.kind == MediaKind.MOVIE && mediaType.equals("anime", true)) "movie" else mediaType
            if (!isSeriesLike) {
                val subLookupIds = listOfNotNull(
                    resolvedMeta.imdbId?.takeIf { it.isNotBlank() },
                    preloadedTmdb?.imdbId?.takeIf { it.isNotBlank() },
                    resolvedMeta.defaultVideoId?.takeIf { it.isNotBlank() },
                    mediaId.takeIf { it.isNotBlank() },
                ).distinct()
                if (subLookupIds.isNotEmpty() && (forceRefresh || rootSubtitlesFetchedForId != mediaId)) {
                    launch {
                        // Single query passing altIds so each subtitle addon is hit at most once
                        // with its best-supported ID prefix instead of looping 3x sequentially.
                        val finalSubs = suspendOrNull {
                            addonRepo.fetchSubtitles(
                                type = effectiveSubType,
                                id = subLookupIds.first(),
                                altIds = subLookupIds.drop(1),
                                forceRefresh = forceRefresh,
                            )
                        }.orEmpty()
                        if (loadedMediaKey != mediaKey) return@launch
                        rootSubtitlesFetchedForId = mediaId
                        if (finalSubs.isNotEmpty() || !isSameMedia) {
                            rootSubtitles = finalSubs
                            _state.update { cur ->
                                cur.copy(
                                    subtitles = mergeAddonSubtitles(
                                        episodeSubtitleCache[cur.activeStreamId].orEmpty(),
                                        rootSubtitles,
                                    ),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    private fun resolveEffectiveType(mediaType: String, item: MediaItem?): String = when {
        item?.rawAddonType?.equals("tv", true) == true || mediaType.equals("tv", true) -> "tv"
        item?.kind == MediaKind.MOVIE -> "movie"
        item?.kind == MediaKind.SERIES -> "series"
        else -> mediaType
    }

    fun hasCachedStreams(streamId: String, mediaType: String): Boolean {
        val effectiveType = resolveEffectiveType(mediaType, _state.value.item)
        return "$effectiveType::$streamId" in streamCache
    }

    /**
     * When the primary addon's backdrop URL fails to load in Coil (e.g., TLS/SSL error or 404)
     * and the user has TMDB enrichment enabled, swaps in the already-fetched TMDB backdrop & logo.
     * Records the failed URL so an in-flight TMDB response arriving moments later can still swap.
     */
    fun useTmdbArtworkFallback(): Boolean {
        val cur = _state.value.item ?: return false
        lastFailedBackdropUrl = cur.backdropUrl
        val fb = tmdbEnrichmentItem ?: return false
        val fbBg = fb.backdropUrl?.takeIf {
            ArtworkPolicy.hasRealBackdrop(it, cur.posterUrl) && it != cur.backdropUrl
        } ?: return false
        tmdbEnrichmentItem = null
        lastFailedBackdropUrl = null
        _state.update { state ->
            state.copy(
                item = cur.copy(
                    backdropUrl = fbBg,
                    logoUrl = fb.logoUrl?.takeIf { it.isNotBlank() } ?: cur.logoUrl,
                ),
            )
        }
        return true
    }

    fun cancelStreamFetch() {
        streamFetchJob?.cancel()
        streamFetchJob = null
        inFlightStreamKey = null
        _state.value = _state.value.copy(
            streamsLoading = false,
            streamsError = if (_state.value.allRawStreams.isEmpty() && _state.value.legalLinks.isEmpty()) {
                "Fetch cancelled. Tap Refresh to try again."
            } else {
                null
            },
        )
    }

    private fun buildAlternateStreamIds(streamId: String, item: MediaItem?): List<String> {
        val parts = streamId.split(":")
        val matchedEp = item?.seasons?.asSequence()
            ?.flatMap { it.episodes.asSequence() }
            ?.firstOrNull { ep ->
                ep.id == streamId ||
                    (parts.size >= 3 &&
                        ep.seasonNumber == parts[parts.size - 2].toIntOrNull() &&
                        ep.episodeNumber == parts[parts.size - 1].toIntOrNull() &&
                        streamId.startsWith("${item.id}:"))
            }
        val imdb = item?.imdbId?.takeIf { it.length > 2 && it.startsWith("tt", ignoreCase = true) }
        val isRootMoviePrefix = parts.size == 2 && (
            streamId.startsWith("tmdb:", ignoreCase = true) ||
                streamId.startsWith("kitsu:", ignoreCase = true) ||
                streamId.startsWith("mal:", ignoreCase = true) ||
                streamId.startsWith("anilist:", ignoreCase = true) ||
                streamId.startsWith("anidb:", ignoreCase = true)
            )
        val isMovieLike = item?.kind == MediaKind.MOVIE || !streamId.contains(":") || isRootMoviePrefix
        val epMappedImdb = matchedEp?.imdbId?.takeIf { it.length > 2 && it.startsWith("tt", ignoreCase = true) }?.let { epImdb ->
            if (isMovieLike) {
                epImdb
            } else {
                val s = matchedEp.imdbSeason ?: matchedEp.seasonNumber
                val e = matchedEp.imdbEpisode ?: matchedEp.episodeNumber
                if (e > 0) "$epImdb:$s:$e" else null
            }
        }
        // Series episode formatted as `tmdb:<id>:<season>:<episode>` -> also match `tt<id>:<season>:<episode>`
        if (streamId.startsWith("tmdb:", ignoreCase = true) && parts.size >= 4) {
            val s = parts[parts.size - 2].toIntOrNull()
            val e = parts[parts.size - 1].toIntOrNull()
            val tmdbToImdb = if (s != null && e != null && imdb != null) "$imdb:$s:$e" else null
            return listOfNotNull(epMappedImdb, tmdbToImdb).filter { it != streamId }.distinct()
        }
        // Episode IDs (e.g. `tt123:1:1` or `kitsu:7442:1`): ONLY add an addon-supplied `imdb_id` mapping (never invent one!)
        if (!isMovieLike) {
            return listOfNotNull(epMappedImdb).filter { it != streamId }.distinct()
        }
        return listOfNotNull(
            imdb,
            epMappedImdb,
            item?.defaultVideoId,
            item?.id,
            loadedRootMediaId?.takeIf { it.isNotBlank() },
        ).map { it.trim() }
            .filter { it.isNotEmpty() && it != streamId }
            .distinct()
    }

    /** Exact Nuvio `MetaDetails.findEmbeddedStreams(videoId)` matcher. */
    private fun findEmbeddedStreams(item: MediaItem?, videoId: String): List<StreamCandidate> {
        item ?: return emptyList()
        val withStreams = item.seasons.asSequence()
            .flatMap { it.episodes.asSequence() }
            .filter { it.embeddedStreams.isNotEmpty() }
            .toList()
        if (withStreams.isEmpty()) return emptyList()
        withStreams.firstOrNull { it.id == videoId }?.let { return it.embeddedStreams }
        val parts = videoId.split(":")
        if (parts.size >= 3) {
            val s = parts[parts.size - 2].toIntOrNull()
            val e = parts[parts.size - 1].toIntOrNull()
            if (s != null && e != null) {
                withStreams.firstOrNull { it.seasonNumber == s && it.episodeNumber == e }
                    ?.let { return it.embeddedStreams }
            }
        }
        withStreams.firstOrNull { it.id.startsWith("$videoId:") }?.let { return it.embeddedStreams }
        if (videoId == item.id || videoId == item.imdbId || videoId == item.defaultVideoId) {
            return if (withStreams.size == 1) withStreams.first().embeddedStreams
            else withStreams.flatMap { it.embeddedStreams }.distinctBy { it.url }
        }
        return emptyList()
    }

    fun loadStreams(
        streamId: String,
        mediaType: String,
        prefs: MythosAppPreferences,
        forceRefresh: Boolean = false,
    ) {
        val currentItem = _state.value.item
        // Exact Nuvio `MetaDetailsScreen` behavior: prefer resolved `meta.type` while keeping `anime`
        // (resolveAddonTargets checks `anime` first and falls back to `series` automatically).
        val effectiveType = resolveEffectiveType(mediaType, currentItem)
        val cacheKey = "$effectiveType::$streamId"
        val altIds = buildAlternateStreamIds(streamId, currentItem)
        val embeddedStreams = findEmbeddedStreams(currentItem, streamId)

        // 1. Instant cache hit (NEVER auto-refetch when sheet is reopened after results arrived!)
        if (!forceRefresh) {
            streamCache[cacheKey]?.let { hit ->
                applyStreamBundle(
                    streamId = streamId,
                    bundle = hit,
                    prefs = prefs,
                    fromCache = true,
                    stillLoading = false,
                )
                return
            }
            // 2. If this exact stream is ALREADY fetching in flight, reuse it instead of restarting!
            if (inFlightStreamKey == cacheKey && streamFetchJob?.isActive == true) {
                return
            }
        }

        // Cancel any previous episode's fetch so stale results never overwrite the new selection
        streamFetchJob?.cancel()
        inFlightStreamKey = cacheKey
        streamFetchJob = viewModelScope.launch {
            _state.value = _state.value.copy(
                activeStreamId = streamId,
                streamsLoading = true,
                isStreamsFromCache = false,
                streamsError = null,
                addonStreamErrors = emptyList(),
                downloadNotice = null,
                smartAutoPlayTriggered = false,
                    allRawStreams = if (forceRefresh || _state.value.activeStreamId != streamId) emptyList() else _state.value.allRawStreams,
                rankedStreams = if (forceRefresh || _state.value.activeStreamId != streamId) emptyList() else _state.value.rankedStreams,
                legalLinks = if (forceRefresh || _state.value.activeStreamId != streamId) emptyList() else _state.value.legalLinks,
                queriedAddons = if (forceRefresh || _state.value.activeStreamId != streamId) emptyList() else _state.value.queriedAddons,
                loadingAddonIds = if (forceRefresh || _state.value.activeStreamId != streamId) emptySet() else _state.value.loadingAddonIds,
                selectedProviderId = if (forceRefresh || _state.value.activeStreamId != streamId) null else _state.value.selectedProviderId,
            )
            try {
                if (embeddedStreams.isNotEmpty()) {
                    applyStreamBundle(
                        streamId = streamId,
                        bundle = CachedStreamBundle(
                            directPlayable = embeddedStreams,
                            externalLinks = emptyList(),
                            skippedP2pCount = 0,
                            addonErrors = emptyList(),
                            fetchedAtEpochMs = System.currentTimeMillis(),
                        ),
                        prefs = prefs,
                        fromCache = false,
                        stillLoading = true,
                    )
                }
                val alreadyCheckedMovieRootSubs = streamId == loadedRootMediaId && rootSubtitlesFetchedForId == loadedRootMediaId
                val needEpisodeSubs = streamId.isNotBlank() &&
                    (forceRefresh || (!alreadyCheckedMovieRootSubs &&
                        (streamId != loadedRootMediaId || rootSubtitles.isEmpty()) &&
                        streamId !in episodeSubtitleCache))
                val episodeSubsJob = if (needEpisodeSubs) {
                    async {
                        suspendOrNull {
                            addonRepo.fetchSubtitles(effectiveType, streamId, altIds, forceRefresh = forceRefresh)
                        }.orEmpty()
                    }
                } else {
                    null
                }
                val pluginStreams = Collections.synchronizedList(mutableListOf<StreamCandidate>())
                val pluginQueried = Collections.synchronizedList(mutableListOf<Pair<String, String>>())
                val pluginLoading = Collections.synchronizedSet(mutableSetOf<String>())
                val lastAddonResult = java.util.concurrent.atomic.AtomicReference<app.mythos.data.AddonStreamsFetchResult?>(null)
                val addonsDone = java.util.concurrent.atomic.AtomicBoolean(false)
                val pluginsDone = java.util.concurrent.atomic.AtomicBoolean(false)

                suspend fun publishMergedProgress() {
                    withContext(Dispatchers.Main.immediate) {
                        if (inFlightStreamKey != cacheKey) return@withContext
                        val addonPart = lastAddonResult.get()
                        val addonStreams = addonPart?.bundle?.directPlayable.orEmpty()
                        val pluginCopy = synchronized(pluginStreams) { pluginStreams.toList() }
                        val combined = (embeddedStreams + addonStreams + pluginCopy)
                            .distinctBy { it.providerId to it.url }
                        val addonQueried = addonPart?.queriedAddons.orEmpty()
                        val pQueriedCopy = synchronized(pluginQueried) { pluginQueried.toList() }
                        val allQueried = (addonQueried + pQueriedCopy).distinctBy { it.first }
                        val allLoading = addonPart?.loadingAddonIds.orEmpty() +
                            synchronized(pluginLoading) { pluginLoading.toSet() }
                        val stillLoading = !(addonsDone.get() && pluginsDone.get()) || allLoading.isNotEmpty()
                        val partialBundle = CachedStreamBundle(
                            directPlayable = combined,
                            externalLinks = addonPart?.bundle?.externalLinks.orEmpty(),
                            skippedP2pCount = addonPart?.bundle?.skippedP2pHashes?.size ?: 0,
                            addonErrors = addonPart?.errors.orEmpty(),
                            fetchedAtEpochMs = System.currentTimeMillis(),
                            queriedAddonCount = (addonPart?.queriedAddonCount ?: 0) + pQueriedCopy.size,
                            enabledStreamAddonCount = (addonPart?.enabledStreamAddonCount ?: 0) + pQueriedCopy.size,
                            queriedAddons = allQueried,
                            loadingAddonIds = if (stillLoading) allLoading else emptySet(),
                        )
                        applyStreamBundle(
                            streamId = streamId,
                            bundle = partialBundle,
                            prefs = prefs,
                            fromCache = false,
                            stillLoading = stillLoading,
                        )
                    }
                }

                val pluginJob = async {
                    try {
                        val matchingScrapers = suspendOrNull {
                            pluginManager.getMatchingEnabledScrapers(effectiveType)
                        }.orEmpty()
                        if (matchingScrapers.isEmpty()) return@async

                        val isSeriesLike = effectiveType.equals("series", true) ||
                            effectiveType.equals("tv", true) ||
                            effectiveType.equals("anime", true)
                        val streamParts = streamId.split(':')
                        val seasonNum = if (isSeriesLike && streamParts.size >= 3) {
                            streamParts[streamParts.size - 2].toIntOrNull()
                        } else null
                        val episodeNum = if (isSeriesLike && streamParts.size >= 3) {
                            streamParts[streamParts.size - 1].toIntOrNull()
                        } else null

                        val resolvedTmdbId = _state.value.tmdbId.takeIf { it > 0L }?.toString()
                            ?: sequenceOf(streamId, currentItem?.id.orEmpty())
                                .firstNotNullOfOrNull { candidate ->
                                    if (candidate.startsWith("tmdb:", ignoreCase = true)) {
                                        candidate.split(':').drop(1)
                                            .firstOrNull { it.isNotEmpty() && it.all(Char::isDigit) }
                                    } else null
                                }
                            ?: if (prefs.tmdbApiKey.isNotBlank()) {
                                val yearInt = currentItem?.year ?: 0
                                suspendOrNull {
                                    tmdbClient.resolveTmdbIdPublic(
                                        rawId = streamId.substringBefore(':'),
                                        isSeries = isSeriesLike,
                                        title = currentItem?.title.orEmpty(),
                                        year = yearInt,
                                        apiKey = prefs.tmdbApiKey,
                                    )?.toString()
                                }
                            } else null

                        if (resolvedTmdbId.isNullOrBlank()) return@async

                        val groupByRepo = pluginManager.groupStreamsByRepository.value
                        val repoNames = pluginManager.repositories.value.associate { it.id to it.name }
                        matchingScrapers.forEach { scraper ->
                            val pid = if (groupByRepo) "plugin-repo:${scraper.repositoryId}" else "plugin:${scraper.id}"
                            val pname = if (groupByRepo) repoNames[scraper.repositoryId] ?: scraper.name else scraper.name
                            synchronized(pluginQueried) {
                                if (pluginQueried.none { it.first == pid }) {
                                    pluginQueried.add(pid to pname)
                                }
                            }
                            pluginLoading.add(pid)
                        }
                        publishMergedProgress()

                        pluginManager.executeScrapersStreaming(
                            tmdbId = resolvedTmdbId,
                            mediaType = effectiveType,
                            season = seasonNum,
                            episode = episodeNum,
                            tmdbApiKey = prefs.tmdbApiKey.trim(),
                        ).collect { emission ->
                            val pid = if (emission.groupByRepository) {
                                "plugin-repo:${emission.scraper.repositoryId}"
                            } else {
                                "plugin:${emission.scraper.id}"
                            }
                            synchronized(pluginStreams) {
                                pluginStreams.addAll(emission.streams)
                            }
                            if (!emission.groupByRepository) {
                                pluginLoading.remove(pid)
                            }
                            publishMergedProgress()
                        }
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (_: Exception) {
                        // Never let a plugin failure disrupt addon stream fetching
                    } finally {
                        synchronized(pluginLoading) { pluginLoading.clear() }
                        pluginsDone.set(true)
                        publishMergedProgress()
                    }
                }

                val res = addonRepo.fetchStreamsProgressive(
                    type = effectiveType,
                    id = streamId,
                    altIds = altIds,
                    forceRefresh = forceRefresh,
                    profileId = prefs.activeProfileId,
                ) { partial ->
                    lastAddonResult.set(partial)
                    publishMergedProgress()
                }
                lastAddonResult.set(res)
                addonsDone.set(true)
                publishMergedProgress()

                suspendOrNull { pluginJob.await() }
                if (episodeSubsJob != null) {
                    val fetchedEpSubs = suspendOrNull { episodeSubsJob.await() }.orEmpty()
                    episodeSubtitleCache[streamId] = fetchedEpSubs
                }
                val finalPluginStreams = synchronized(pluginStreams) { pluginStreams.toList() }
                val finalPluginQueried = synchronized(pluginQueried) { pluginQueried.toList() }
                val cachedBundle = CachedStreamBundle(
                    directPlayable = (embeddedStreams + res.bundle.directPlayable + finalPluginStreams)
                        .distinctBy { it.providerId to it.url },
                    externalLinks = res.bundle.externalLinks,
                    skippedP2pCount = res.bundle.skippedP2pHashes.size,
                    addonErrors = res.errors,
                    fetchedAtEpochMs = System.currentTimeMillis(),
                    queriedAddonCount = res.queriedAddonCount + finalPluginQueried.size,
                    enabledStreamAddonCount = res.enabledStreamAddonCount + finalPluginQueried.size,
                    queriedAddons = (res.queriedAddons + finalPluginQueried).distinctBy { it.first },
                    loadingAddonIds = emptySet(),
                )
                // Never cache an empty result when ANY addon failed (transient timeout / HTTP error / rate limit).
                val hasContent = cachedBundle.directPlayable.isNotEmpty() || cachedBundle.externalLinks.isNotEmpty()
                val shouldCache = hasContent || (cachedBundle.addonErrors.isEmpty() && cachedBundle.queriedAddonCount > 0)
                if (shouldCache) {
                    streamCache[cacheKey] = cachedBundle
                }
                applyStreamBundle(
                    streamId = streamId,
                    bundle = cachedBundle,
                    prefs = prefs,
                    fromCache = false,
                    stillLoading = false,
                )
            } catch (_: CancellationException) {
                // Cancelled cleanly by user or episode switch — leave state intact
            } finally {
                if (inFlightStreamKey == cacheKey) {
                    inFlightStreamKey = null
                }
            }
        }
    }

    private fun resolveEpisodeKey(item: MediaItem?, streamId: String): String? {
        if (item == null) return null
        if (item.kind == MediaKind.MOVIE) return "main"
        val parts = streamId.split(":")
        val matched = item.seasons.asSequence()
            .flatMap { it.episodes.asSequence() }
            .firstOrNull { ep ->
                ep.id == streamId ||
                    (parts.size >= 3 &&
                        ep.seasonNumber == parts[parts.size - 2].toIntOrNull() &&
                        ep.episodeNumber == parts[parts.size - 1].toIntOrNull())
            }
        return matched?.let { "${item.title} S${it.seasonNumber}E${it.episodeNumber}" }
    }

    /** Lightweight Room-only refresh on StreamsScreen ON_RESUME so ResumeBanner and LAST highlight update cleanly. */
    fun refreshPlaybackProgress(profileId: String, mediaId: String, activeEpisodeKey: String? = null) {
        val pId = profileId.ifBlank { "default" }
        val canonicalId = loadedRootMediaId?.takeIf { it.isNotBlank() } ?: mediaId
        viewModelScope.launch {
            val lastUrl = suspendOrNull {
                watchProgressDao.getLastStreamUrl(pId, canonicalId)
                    ?: if (canonicalId != mediaId) watchProgressDao.getLastStreamUrl(pId, mediaId) else null
            }
            val history = suspendOrNull {
                watchProgressDao.observeHistory(pId).first().filter { it.mediaId == canonicalId || it.mediaId == mediaId }
            }.orEmpty()
            val latest = history.maxByOrNull { it.updatedAtEpochMs }
            val progressMap = history.associate { rec ->
                val pct = if (rec.isWatched) 1f else if (rec.durationMs > 0L) (rec.positionMs.toFloat() / rec.durationMs.toFloat()).coerceIn(0f, 1f) else 0f
                rec.episodeKey to pct
            }
            val positionMsMap = history
                .filter { !it.isWatched && it.positionMs > 15_000L }
                .associate { it.episodeKey to it.positionMs }
            val lastUrlMap = history
                .mapNotNull { rec -> rec.lastStreamUrl?.takeIf { it.isNotBlank() }?.let { rec.episodeKey to it } }
                .toMap()
            val cur = _state.value
            val epKey = activeEpisodeKey ?: resolveEpisodeKey(cur.item, cur.activeStreamId.orEmpty())
            val targetUrl = if (epKey == null || epKey == "main") lastUrl else lastUrlMap[epKey]
            _state.value = cur.copy(
                lastStreamUrl = lastUrl,
                lastEpisodeKey = latest?.episodeKey,
                resumePositionMs = if (latest?.isWatched == false) latest.positionMs else 0L,
                watchedEpisodeKeys = history.filter { it.isWatched }.map { it.episodeKey }.toSet(),
                episodeProgressMap = progressMap,
                episodePositionMsMap = positionMsMap,
                episodeLastStreamUrlMap = lastUrlMap,
                allRawStreams = cur.allRawStreams.map { it.copy(isLastUsed = !targetUrl.isNullOrBlank() && it.url == targetUrl) },
                rankedStreams = cur.rankedStreams.map { r ->
                    r.copy(candidate = r.candidate.copy(isLastUsed = !targetUrl.isNullOrBlank() && r.candidate.url == targetUrl))
                },
            )
        }
    }

    fun clearDownloadNotice() {
        _state.value = _state.value.copy(downloadNotice = null)
    }

    private fun applyStreamBundle(
        streamId: String,
        bundle: CachedStreamBundle,
        prefs: MythosAppPreferences,
        fromCache: Boolean,
        stillLoading: Boolean = false,
    ) {
        val curState = _state.value
        val epKey = resolveEpisodeKey(curState.item, streamId)
        val targetLastUrl = if (epKey == null || epKey == "main") curState.lastStreamUrl else curState.episodeLastStreamUrlMap[epKey]
        val marked = bundle.directPlayable.map { cand ->
            cand.copy(isLastUsed = !targetLastUrl.isNullOrBlank() && cand.url == targetLastUrl)
        }
        val validProviderIds = (bundle.queriedAddons.map { it.first } + marked.map { it.providerId }).toSet()
        val preservedProvider = _state.value.selectedProviderId?.takeIf { it in validProviderIds }
        _state.value = _state.value.copy(
            activeStreamId = streamId,
            streamsLoading = stillLoading,
            isStreamsFromCache = fromCache,
            streamsFetchedAtEpochMs = bundle.fetchedAtEpochMs,
            addonStreamErrors = bundle.addonErrors,
            queriedStreamAddonCount = bundle.queriedAddonCount,
            enabledStreamAddonCount = bundle.enabledStreamAddonCount,
            queriedAddons = bundle.queriedAddons,
            loadingAddonIds = if (stillLoading) bundle.loadingAddonIds else emptySet(),
            selectedProviderId = preservedProvider,
            allRawStreams = marked,
            legalLinks = bundle.externalLinks,
            skippedP2pCount = bundle.skippedP2pCount,
            subtitles = mergeAddonSubtitles(
                episodeSubtitleCache[streamId].orEmpty(),
                rootSubtitles,
            ),
            smartAutoPlayTriggered = fromCache, // Never ambush-autoplay when merely reopening cached results
        )
        reRank(prefs)
        val s = _state.value
        val err = if (stillLoading) {
            null
        } else {
            when {
                s.allRawStreams.isEmpty() && s.legalLinks.isEmpty() && s.skippedP2pCount > 0 ->
                    "Installed addons returned ${s.skippedP2pCount} P2P/torrent source(s) only. Direct HTTP/HLS playback is required (configure debrid in your addon)."
                s.allRawStreams.isEmpty() && s.legalLinks.isEmpty() && s.addonStreamErrors.isNotEmpty() ->
                    "Addon error: ${s.addonStreamErrors.first()}"
                s.allRawStreams.isEmpty() && s.legalLinks.isEmpty() && s.enabledStreamAddonCount == 0 ->
                    "No enabled stream addon installed. Add a stream addon in Addons."
                s.allRawStreams.isEmpty() && s.legalLinks.isEmpty() && s.queriedStreamAddonCount == 0 ->
                    "None of your enabled stream addons support this title ($streamId)."
                s.allRawStreams.isEmpty() && s.legalLinks.isEmpty() ->
                    "No streams returned by your installed addons for this title."
                else -> null
            }
        }
        _state.value = _state.value.copy(streamsError = err)
    }

    fun updateStreamQuery(q: String, prefs: MythosAppPreferences) {
        _state.value = _state.value.copy(streamQuery = q)
        reRank(prefs)
    }

    fun setResolutionFilter(res: VideoResolution?, prefs: MythosAppPreferences) {
        _state.value = _state.value.copy(selectedResolution = res)
        reRank(prefs)
    }

    fun setHdrFilter(hdr: HdrFormat?, prefs: MythosAppPreferences) {
        _state.value = _state.value.copy(selectedHdr = hdr)
        reRank(prefs)
    }

    fun setCodecFilter(codec: VideoCodec?, prefs: MythosAppPreferences) {
        _state.value = _state.value.copy(selectedCodec = codec)
        reRank(prefs)
    }

    fun toggleInstantOnly(prefs: MythosAppPreferences) {
        _state.value = _state.value.copy(instantOnly = !_state.value.instantOnly)
        reRank(prefs)
    }

    fun toggleHideLowQuality(prefs: MythosAppPreferences) {
        _state.value = _state.value.copy(hideLowQuality = !_state.value.hideLowQuality)
        reRank(prefs)
    }

    fun syncStreamPreferences(prefs: MythosAppPreferences) {
        val s = _state.value
        _state.value = s.copy(
            hideLowQuality = prefs.hideLowQualityStreams,
            sortMode = prefs.defaultStreamSortMode,
        )
        if (s.allRawStreams.isNotEmpty()) {
            reRank(prefs)
        }
    }

    fun setProviderFilter(providerId: String?, prefs: MythosAppPreferences) {
        _state.value = _state.value.copy(selectedProviderId = providerId)
        reRank(prefs)
    }

    fun clearStreamFilters(prefs: MythosAppPreferences) {
        _state.value = _state.value.copy(
            streamQuery = "",
            selectedResolution = null,
            selectedHdr = null,
            selectedCodec = null,
            instantOnly = false,
            hideLowQuality = false,
            selectedProviderId = null,
        )
        reRank(prefs)
    }

    fun setSortMode(mode: StreamSortMode, prefs: MythosAppPreferences) {
        _state.value = _state.value.copy(sortMode = mode)
        reRank(prefs)
    }

    fun togglePinSource(providerId: String, prefs: MythosAppPreferences) {
        val current = _state.value.pinnedSourceIds
        val pin = providerId !in current
        viewModelScope.launch {
            sourceDao.setPinned(providerId, pin)
            _state.value = _state.value.copy(
                pinnedSourceIds = if (pin) current + providerId else current - providerId,
            )
            reRank(prefs)
        }
    }

    fun setEpisodeQuery(q: String) {
        _state.value = _state.value.copy(episodeQuery = q)
    }

    fun cycleEpisodeSort() {
        val next = EpisodeSortOrder.entries[(_state.value.episodeSort.ordinal + 1) % EpisodeSortOrder.entries.size]
        _state.value = _state.value.copy(episodeSort = next)
    }

    fun markSmartAutoPlayDone() {
        _state.value = _state.value.copy(smartAutoPlayTriggered = true)
    }

    fun loadReviewsIfNeeded(apiKey: String, mediaType: String, tmdbId: Long) {
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty() || tmdbId <= 0L || _state.value.reviews.isNotEmpty()) return
        viewModelScope.launch {
            val found = runCatching { tmdbClient.fetchReviews(cleanKey, mediaType, tmdbId) }.getOrDefault(emptyList())
            if (found.isNotEmpty()) {
                _state.update { it.copy(reviews = found) }
            }
        }
    }

    fun pickBestDownloadStream(
        streams: List<RankedStream>,
        preferred: app.mythos.core.model.DownloadResolutionOption,
    ): StreamCandidate? {
        val direct = streams.map { it.candidate }.filter { c ->
            val clean = c.url.trim()
            val path = clean.substringBefore('?').substringBefore('#').lowercase()
            CatalogOrganizer.isHttpUrl(clean) && !path.endsWith(".m3u8") && !path.endsWith(".mpd")
        }
        if (direct.isEmpty()) return null
        val idx = app.mythos.core.model.NuvioBehaviorPolicies.pickBestDownloadIndex(
            heights = direct.map { it.resolution.heightPx },
            preferred = preferred,
        )
        return direct.getOrNull(idx)
    }

    fun consumePendingSmartDownloadIfAny(
        mediaId: String,
        episodeStreamId: String,
        episodeLabel: String,
        wifiOnly: Boolean,
        subfolder: String,
        preferredResolution: app.mythos.core.model.DownloadResolutionOption,
        backgroundMode: Boolean,
    ) {
        if (mediaId.isBlank() || episodeStreamId.isBlank()) return
        val prefs = context.getSharedPreferences("mythos_smart_dl_pending", Context.MODE_PRIVATE)
        val pendingKey = "next_${mediaId}_$episodeStreamId"
        if (!prefs.contains(pendingKey)) return
        if (wifiOnly) {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? android.net.ConnectivityManager
            if (runCatching { cm?.isActiveNetworkMetered == true }.getOrDefault(false)) return
        }
        val best = pickBestDownloadStream(_state.value.rankedStreams, preferredResolution) ?: return
        prefs.edit().remove(pendingKey).apply()
        enqueueDownload(
            title = episodeLabel.ifBlank { _state.value.item?.title ?: "episode" },
            stream = best,
            wifiOnly = wifiOnly,
            subfolder = subfolder,
            mediaId = mediaId,
            episodeKey = _state.value.lastEpisodeKey ?: episodeStreamId,
            backgroundMode = backgroundMode,
        )
    }

    fun enqueueDownload(
        title: String,
        stream: StreamCandidate,
        wifiOnly: Boolean,
        subfolder: String,
        mediaId: String = "",
        episodeKey: String = "main",
        backgroundMode: Boolean = true,
    ) {
        val cleanUrl = stream.url.trim()
        if (!CatalogOrganizer.isHttpUrl(cleanUrl)) {
            _state.value = _state.value.copy(downloadNotice = "Download requires a direct http(s) URL.")
            return
        }
        val pathNoQuery = cleanUrl.substringBefore('?').substringBefore('#').lowercase()
        if (pathNoQuery.endsWith(".m3u8") || pathNoQuery.endsWith(".mpd")) {
            _state.value = _state.value.copy(downloadNotice = "HLS/DASH playlists cannot be saved directly. Choose an MP4/MKV source.")
            return
        }
        val ext = when {
            pathNoQuery.endsWith(".mkv") -> "mkv"
            pathNoQuery.endsWith(".webm") -> "webm"
            pathNoQuery.endsWith(".avi") -> "avi"
            pathNoQuery.endsWith(".mov") -> "mov"
            else -> "mp4"
        }
        runCatching {
            val safeFolder = subfolder.trim().replace(SAFE_FILE_CHARS, "_").ifBlank { "MYTHOS" }
            val safeName = title.replace(SAFE_FILE_CHARS, "_").take(80).ifBlank { "video" }
            val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            val req = DownloadManager.Request(cleanUrl.toUri())
                .setTitle(title)
                .setDescription("${stream.providerName} · ${stream.resolution.label}")
                .setNotificationVisibility(
                    if (backgroundMode) {
                        DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED
                    } else {
                        DownloadManager.Request.VISIBILITY_VISIBLE
                    },
                )
                .setAllowedOverMetered(!wifiOnly)
                .setDestinationInExternalFilesDir(context, Environment.DIRECTORY_MOVIES, "$safeFolder/$safeName.$ext")
            stream.headers.forEach { (k, v) ->
                if (!k.equals("Host", true) && !k.equals("Content-Length", true) && !k.equals("Connection", true)) {
                    runCatching { req.addRequestHeader(k, v) }
                }
            }
            val enqueuedId = dm.enqueue(req)
            if (mediaId.isNotBlank() && enqueuedId > 0L) {
                app.mythos.core.downloads.MythosDownloadManager.recordSystemDownload(
                    context = context,
                    mediaId = mediaId,
                    episodeKey = episodeKey,
                    systemDownloadId = enqueuedId,
                )
            }
            enqueuedId
        }.fold(
            onSuccess = {
                val bgLabel = if (backgroundMode) "Background" else "Foreground"
                _state.value = _state.value.copy(
                    downloadNotice = "Queued: $title.$ext (${stream.resolution.label} · ${if (wifiOnly) "Wi-Fi only" else "Any network"} · $bgLabel)",
                )
            },
            onFailure = { err -> _state.value = _state.value.copy(downloadNotice = "Download failed: ${err.message}") },
        )
    }

    private fun reRank(prefs: MythosAppPreferences) {
        val s = _state.value
        val byProvider = if (s.selectedProviderId == null) s.allRawStreams else s.allRawStreams.filter { it.providerId == s.selectedProviderId }
        // Keep filtering/sorting strictly controlled by Settings (zero hidden/stale sheet filters).
        val filter = StreamFilter(
            hideLowQuality = s.hideLowQuality,
            pinnedProviderIds = s.pinnedSourceIds,
        )
        val effectiveSort = if (prefs.smartSortingEnabled) prefs.defaultStreamSortMode else StreamSortMode.PROVIDER_ORDER
        val langs = listOfNotNull(
            prefs.preferredAudioLanguage.takeIf { it.isNotBlank() },
            prefs.secondaryAudioLanguage.takeIf { it.isNotBlank() },
        )
        val caps = capabilityProbe.probe(
            preferredLanguages = langs,
            maxResolutionCap = prefs.maxResolutionCap.resolution,
            saveDataOnCellular = prefs.saveDataOnCellular,
        )
        val ranked = ranker.filterAndRank(
            candidates = byProvider,
            capabilities = caps,
            filter = filter,
            sortMode = effectiveSort,
        )
        val totalAvailable = if (s.selectedProviderId == null) {
            ranked.size
        } else {
            ranker.filterAndRank(
                candidates = s.allRawStreams,
                capabilities = caps,
                filter = filter,
                sortMode = effectiveSort,
            ).size
        }
        _state.value = s.copy(
            rankedStreams = ranked,
            totalAvailableStreamCount = totalAvailable,
            deviceCaps = caps,
        )
    }

    private fun mergeAddonSubtitles(
        primary: List<AddonSubtitleDto>,
        secondary: List<AddonSubtitleDto>,
    ): List<AddonSubtitleDto> = (primary + secondary)
        .filter { sub ->
            val u = sub.url.trim()
            u.startsWith("https://", ignoreCase = true) || u.startsWith("http://", ignoreCase = true)
        }
        .distinctBy { it.url.trim() }

    fun preparePlaybackSession(
        title: String,
        stream: StreamCandidate,
        mediaId: String,
        mediaType: String,
        episodeKey: String,
        forceStartFromBeginning: Boolean = false,
    ) {
        // Priority order: (1) per-stream embedded subs (Referer-matched to chosen server),
        // (2) episode-level addon subs (e.g. tt39325975:1:1), (3) series/movie root addon subs.
        val perStreamSubs = stream.subtitles.mapNotNull { sub ->
            val u = sub.url.trim()
            if (!u.startsWith("https://", ignoreCase = true) && !u.startsWith("http://", ignoreCase = true)) return@mapNotNull null
            ExternalSubtitleInput(
                url = u,
                language = sub.lang.ifBlank { "und" },
                label = sub.label.ifBlank { sub.lang.uppercase() },
            )
        }
        val activeEpKey = _state.value.activeStreamId
        val addonSubs = mergeAddonSubtitles(
            episodeSubtitleCache[activeEpKey].orEmpty(),
            rootSubtitles,
        ).map { sub ->
            val resolvedLang = sub.lang.trim()
                .takeIf { it.isNotEmpty() && !it.equals("und", ignoreCase = true) }
                ?: sub.language?.trim()?.takeIf { it.isNotEmpty() }
                ?: sub.languageCode?.trim()?.takeIf { it.isNotEmpty() }
                ?: sub.locale?.trim()?.takeIf { it.isNotEmpty() }
                ?: "und"
            val resolvedLabel = sub.subtitleFileName?.trim()?.takeIf { it.isNotEmpty() }
                ?: sub.label?.trim()?.takeIf { it.isNotEmpty() }
                ?: sub.language?.trim()?.takeIf { it.isNotEmpty() }
                ?: resolvedLang.uppercase()
            ExternalSubtitleInput(
                url = sub.url.trim(),
                language = resolvedLang,
                label = resolvedLabel,
            )
        }
        val extSubs = (perStreamSubs + addonSubs).distinctBy { it.url }
        val resumeMs = if (!forceStartFromBeginning) {
            // A finished episode keeps its near-end progress row, so it has to start over: the
            // per-episode position used to be consulted before the watched check, which dropped the
            // user into the credits when they tapped Play on an episode they had already seen.
            NuvioBehaviorPolicies.resolveResumePositionMs(
                isWatched = episodeKey in _state.value.watchedEpisodeKeys,
                episodePositionMs = _state.value.episodePositionMsMap[episodeKey],
                lastSessionPositionMs = _state.value.resumePositionMs,
                isLastEpisode = episodeKey == _state.value.lastEpisodeKey,
            )
        } else {
            0L
        }
        fun toFallbackCandidate(cand: StreamCandidate): FallbackStreamCandidate {
            val candSubs = cand.subtitles.mapNotNull { sub ->
                val u = sub.url.trim()
                if (!u.startsWith("https://", ignoreCase = true) && !u.startsWith("http://", ignoreCase = true)) return@mapNotNull null
                ExternalSubtitleInput(
                    url = u,
                    language = sub.lang.ifBlank { "und" },
                    label = sub.label.ifBlank { sub.lang.uppercase() },
                )
            }
            return FallbackStreamCandidate(
                url = cand.url,
                headers = cand.headers,
                providerName = cand.providerName,
                addonDisplayName = cand.addonDisplayName,
                streamLabel = cand.title,
                rawDescription = cand.rawDescription,
                bingeGroup = cand.bingeGroup,
                subtitles = (candSubs + addonSubs).distinctBy { it.url },
            )
        }
        val rankedUrls = _state.value.rankedStreams.asSequence().map { it.candidate }
        val allAvailable = (rankedUrls + _state.value.allRawStreams.asSequence())
            .filter { it.url.isNotBlank() }
            .distinctBy { it.url }
            .toList()
        val fallbackQueue = rankedUrls
            .filter { it.url.isNotBlank() && it.url != stream.url }
            .distinctBy { it.url }
            .take(8)
            .map(::toFallbackCandidate)
            .toList()
        val item = _state.value.item
        val parsedSeMatch = SE_REGEX.find(episodeKey)
            ?: ALT_SE_REGEX.find(episodeKey)
        val parsedSeason = parsedSeMatch?.groupValues?.getOrNull(1)?.toIntOrNull()
        val parsedEpisode = parsedSeMatch?.groupValues?.getOrNull(2)?.toIntOrNull()
        val sortedEpisodes = item?.seasons
            ?.asSequence()
            ?.flatMap { it.episodes.asSequence() }
            ?.sortedWith(compareBy({ if (it.seasonNumber == 0) Int.MAX_VALUE else it.seasonNumber }, { it.episodeNumber }))
            ?.toList()
            .orEmpty()
        val matchedIndex = sortedEpisodes.indexOfFirst { ep ->
            ep.id == episodeKey ||
                (parsedSeason != null && parsedEpisode != null && ep.seasonNumber == parsedSeason && ep.episodeNumber == parsedEpisode) ||
                episodeKey.endsWith(":${ep.seasonNumber}:${ep.episodeNumber}")
        }
        val matchedEpisode = sortedEpisodes.getOrNull(matchedIndex)
        val rawNextEp = if (matchedIndex >= 0) sortedEpisodes.getOrNull(matchedIndex + 1) else null
        val nextEp = rawNextEp?.takeIf { candidate ->
            // Do not auto-advance from a regular season finale into Season 0 Specials/Extras.
            matchedEpisode?.seasonNumber == 0 || candidate.seasonNumber != 0
        }
        val nextEpisodeInfo = nextEp?.let { ep ->
            NextEpisodeInfo(
                videoId = ep.id,
                seasonNumber = ep.seasonNumber,
                episodeNumber = ep.episodeNumber,
                title = ep.title.ifBlank { "Episode ${ep.episodeNumber}" },
                stillUrl = ep.stillUrl?.takeIf { ArtworkPolicy.hasRealBackdrop(it, item?.posterUrl) }
                    ?: item?.backdropUrl?.takeIf { ArtworkPolicy.hasRealBackdrop(it, item.posterUrl) }
                    ?: item?.posterUrl,
                overview = ep.overview,
                airDate = ep.airDate,
            )
        }
        val seasonNum = matchedEpisode?.seasonNumber ?: parsedSeason
        val episodeNum = matchedEpisode?.episodeNumber ?: parsedEpisode
        val releaseLine = buildList {
            if (item != null && item.year > 0) add(item.year.toString())
            val runtime = matchedEpisode?.runtimeMinutes?.takeIf { it > 0 } ?: item?.runtimeMinutes?.takeIf { it > 0 }
            if (runtime != null) add("${runtime}m")
            item?.ageRating?.takeIf { it.isNotBlank() }?.let { add(it) }
            if (stream.providerName.isNotBlank()) add(stream.providerName)
        }.joinToString(" · ")
        val allSourceCandidates = buildList {
            add(
                FallbackStreamCandidate(
                    url = stream.url,
                    headers = stream.headers,
                    providerName = stream.providerName,
                    addonDisplayName = stream.addonDisplayName,
                    streamLabel = stream.title,
                    rawDescription = stream.rawDescription,
                    bingeGroup = stream.bingeGroup,
                    subtitles = extSubs,
                ),
            )
            allAvailable.forEach { cand ->
                if (cand.url != stream.url) {
                    add(toFallbackCandidate(cand))
                }
            }
        }.distinctBy { it.url }
        val canonicalMediaId = loadedRootMediaId?.takeIf { it.isNotBlank() } ?: mediaId
        pluginManager.recordPluginProviderPlay(stream.bingeGroup)
        sessionStore.current = ActivePlaybackSession(
            title = title,
            streamUrl = stream.url,
            headers = stream.headers,
            subtitles = extSubs,
            mediaId = canonicalMediaId,
            mediaType = mediaType,
            episodeKey = episodeKey,
            sourceAddonId = loadedSourceAddonId,
            startPositionMs = resumeMs,
            providerName = stream.providerName,
            streamLabel = stream.title,
            bingeGroup = stream.bingeGroup,
            logoUrl = item?.logoUrl,
            backdropUrl = item?.backdropUrl?.takeIf { ArtworkPolicy.hasRealBackdrop(it, item.posterUrl) }
                ?: matchedEpisode?.stillUrl?.takeIf { ArtworkPolicy.hasRealBackdrop(it, item?.posterUrl) }
                ?: item?.posterUrl,
            posterUrl = item?.posterUrl,
            overview = matchedEpisode?.overview?.ifBlank { item?.overview.orEmpty() } ?: item?.overview.orEmpty(),
            releaseInfo = releaseLine,
            seasonNumber = seasonNum,
            episodeNumber = episodeNum,
            episodeTitle = matchedEpisode?.title?.takeIf { it.isNotBlank() },
            introStartSec = matchedEpisode?.introStartSec,
            introEndSec = matchedEpisode?.introEndSec,
            recapEndSec = matchedEpisode?.recapEndSec,
            outroStartSec = matchedEpisode?.outroStartSec,
            nextEpisode = nextEpisodeInfo,
            fallbackStreams = fallbackQueue,
            allSources = allSourceCandidates,
        )
    }

    fun toggleSave(profileId: String, item: MediaItem) {
        val currentlySaved = _state.value.isSaved
        val cleanProfile = profileId.ifBlank { "default" }
        val savedId = loadedRootMediaId?.takeIf { it.isNotBlank() } ?: item.id
        val savedKind = when {
            loadedMediaType.equals("anime", true) || item.kind == MediaKind.ANIME -> "anime"
            item.kind == MediaKind.SERIES || loadedMediaType.equals("series", true) || loadedMediaType.equals("tv", true) -> "series"
            else -> "movie"
        }
        viewModelScope.launch {
            if (currentlySaved) {
                libraryDao.remove(cleanProfile, savedId)
                if (item.id != savedId) libraryDao.remove(cleanProfile, item.id)
                _state.value = _state.value.copy(isSaved = false)
            } else {
                libraryDao.upsert(
                    LibraryItemEntity(
                        profileId = cleanProfile,
                        mediaId = savedId,
                        title = item.title,
                        kind = savedKind,
                        posterUrl = item.posterUrl ?: item.backdropUrl,
                        year = item.year,
                        rating = item.rating,
                        userRating = _state.value.userRating.takeIf { it > 0 },
                        addedAtEpochMs = System.currentTimeMillis(),
                    ),
                )
                _state.value = _state.value.copy(isSaved = true)
            }
        }
    }

    fun setRating(profileId: String, item: MediaItem, rating: Int) {
        val cleanProfile = profileId.ifBlank { "default" }
        val savedId = loadedRootMediaId?.takeIf { it.isNotBlank() } ?: item.id
        val savedKind = when {
            loadedMediaType.equals("anime", true) || item.kind == MediaKind.ANIME -> "anime"
            item.kind == MediaKind.SERIES || loadedMediaType.equals("series", true) || loadedMediaType.equals("tv", true) -> "series"
            else -> "movie"
        }
        viewModelScope.launch {
            libraryDao.upsert(
                LibraryItemEntity(
                    profileId = cleanProfile,
                    mediaId = savedId,
                    title = item.title,
                    kind = savedKind,
                    posterUrl = item.posterUrl ?: item.backdropUrl,
                    year = item.year,
                    rating = item.rating,
                    userRating = rating,
                    addedAtEpochMs = System.currentTimeMillis(),
                ),
            )
            _state.value = _state.value.copy(isSaved = true, userRating = rating)
        }
    }

    fun toggleWatched(profileId: String, item: MediaItem, mediaType: String, episodeKey: String) {
        val pId = profileId.ifBlank { "default" }
        val canonicalMediaId = loadedRootMediaId?.takeIf { it.isNotBlank() } ?: item.id
        val isWatched = episodeKey in _state.value.watchedEpisodeKeys
        viewModelScope.launch {
            if (isWatched) {
                watchProgressDao.deleteEntry(pId, canonicalMediaId, episodeKey)
                if (item.id != canonicalMediaId) {
                    watchProgressDao.deleteEntry(pId, item.id, episodeKey)
                }
                _state.value = _state.value.copy(
                    watchedEpisodeKeys = _state.value.watchedEpisodeKeys - episodeKey,
                    episodeProgressMap = _state.value.episodeProgressMap - episodeKey,
                    episodePositionMsMap = _state.value.episodePositionMsMap - episodeKey,
                    episodeLastStreamUrlMap = _state.value.episodeLastStreamUrlMap - episodeKey,
                    resumePositionMs = if (episodeKey == _state.value.lastEpisodeKey) 0L else _state.value.resumePositionMs,
                )
            } else {
                watchProgressDao.upsert(
                    WatchProgressEntity(
                        profileId = pId,
                        mediaId = canonicalMediaId,
                        episodeKey = episodeKey,
                        positionMs = 1L,
                        durationMs = 1L,
                        updatedAtEpochMs = System.currentTimeMillis(),
                        isWatched = true,
                        lastStreamUrl = _state.value.lastStreamUrl,
                        genreTag = mediaType,
                    ),
                )
                _state.value = _state.value.copy(
                    watchedEpisodeKeys = _state.value.watchedEpisodeKeys + episodeKey,
                    episodeProgressMap = _state.value.episodeProgressMap + (episodeKey to 1f),
                    episodePositionMsMap = _state.value.episodePositionMsMap - episodeKey,
                )
            }
        }
    }

    private suspend inline fun <T> suspendOrNull(crossinline block: suspend () -> T): T? = try {
        block()
    } catch (ce: CancellationException) {
        throw ce
    } catch (_: Throwable) {
        null
    }

    companion object {
        private val SAFE_FILE_CHARS = Regex("[^a-zA-Z0-9._-]")
        private val SE_REGEX = Regex("""(?i)S(\d{1,3})\s*E(\d{1,4})""")
        private val ALT_SE_REGEX = Regex("""(?i)\b(\d{1,2})x(\d{1,4})\b""")
    }
}
