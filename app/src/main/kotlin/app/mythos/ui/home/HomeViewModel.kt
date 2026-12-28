package app.mythos.ui.home

import android.util.Log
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
import app.mythos.core.model.CustomCatalogSpec
import app.mythos.core.model.HeroSelection
import app.mythos.core.model.MediaItem
import app.mythos.core.model.MediaKind
import app.mythos.core.model.UpgradedCatalogPreset
import app.mythos.core.sources.remote.HedgedMetaResolver
import app.mythos.core.sources.remote.TmdbClient
import app.mythos.data.InstalledAddonRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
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
    private val tmdbClient: TmdbClient,
    private val watchProgressDao: WatchProgressDao,
    private val libraryDao: LibraryDao,
) : ViewModel() {

    private val _state = MutableStateFlow(HomeUiState())
    val state: StateFlow<HomeUiState> = _state.asStateFlow()

    private val _activeProfileId = MutableStateFlow("default")
    private val _catalogConfig = MutableStateFlow(CatalogOrganizationConfig())
    private var tmdbKey: String = ""
    private var enabledUpgradedCatalogs: Set<String> = emptySet()
    private var customCatalogs: List<CustomCatalogSpec> = emptyList()
    private var tmdbExtrasJob: Job? = null

    val continueWatching: StateFlow<List<WatchProgressEntity>> = _activeProfileId
        .flatMapLatest { pid -> watchProgressDao.observeContinueWatching(pid, 15) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val libraryByMediaId: StateFlow<Map<String, LibraryItemEntity>> = _activeProfileId
        .flatMapLatest { pid -> libraryDao.observeLibrary(pid) }
        .map { list -> list.associateBy { it.mediaId } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    /**
     * Artwork and titles recovered for Continue Watching rows whose catalog metadata is not in
     * memory any more (a cold start, or an item that was played straight from Streams and never
     * opened on Details). Without this the rail fell back to drawing the raw media id — "tt6464664"
     * — with a blank card, which is the "Continue Watching has lost its posters" report.
     */
    private val _continueWatchingMeta = MutableStateFlow<Map<String, MediaItem>>(emptyMap())
    val continueWatchingMeta: StateFlow<Map<String, MediaItem>> = _continueWatchingMeta.asStateFlow()
    private val cwHydrating = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

    private var catalogConfigInitialized = false
    private var latestEnabledAddonsSignature: List<String>? = null

    init {
        viewModelScope.launch {
            continueWatching.collect { rows -> hydrateContinueWatching(rows) }
        }
        viewModelScope.launch {
            addonRepo.installedAddons
                .map { list -> list.filter { it.enabled }.map { "${it.id}:${it.manifestUrl}" } }
                .distinctUntilChanged()
                .collect { sig ->
                    latestEnabledAddonsSignature = sig
                    if (catalogConfigInitialized) refresh()
                }
        }
    }

    fun setProfile(profileId: String) {
        val clean = profileId.ifBlank { "default" }
        if (_activeProfileId.value != clean) _activeProfileId.value = clean
    }

    fun setCatalogConfig(config: CatalogOrganizationConfig) {
        val wasInitialized = catalogConfigInitialized
        catalogConfigInitialized = true
        if (wasInitialized && _catalogConfig.value == config) return
        val previous = _catalogConfig.value
        _catalogConfig.value = config

        // Turning a heading off, renaming posters' labels, or moving the billboard to another catalog
        // are pure display choices: the rails already in memory are enough. Refetching every catalog
        // for them made the switch feel laggy and spent the network for nothing.
        if (wasInitialized && previous.differsOnlyInDisplay(config)) {
            val rails = _state.value.rails
            if (rails.isNotEmpty()) {
                viewModelScope.launch {
                    val heroes = withContext(Dispatchers.Default) { selectHeroes(rails, config) }
                    _state.value = _state.value.copy(heroes = heroes)
                }
                return
            }
        }
        if (latestEnabledAddonsSignature != null) refresh()
    }

    /** True when the two configs differ only where the UI reads the setting directly. */
    private fun CatalogOrganizationConfig.differsOnlyInDisplay(other: CatalogOrganizationConfig): Boolean =
        copy(
            hiddenTitleKeys = other.hiddenTitleKeys,
            hiddenLabelKeys = other.hiddenLabelKeys,
            heroSourceKeys = other.heroSourceKeys,
            heroItemLimit = other.heroItemLimit,
            heroAdvanceSeconds = other.heroAdvanceSeconds,
            heroBackdropsOnly = other.heroBackdropsOnly,
        ) == other

    fun setTmdbCatalogOptions(
        apiKey: String,
        upgradedKeys: Set<String>,
        customSpecs: List<CustomCatalogSpec>,
    ) {
        val cleanKey = apiKey.trim()
        val changed = cleanKey != tmdbKey ||
            upgradedKeys != enabledUpgradedCatalogs ||
            customSpecs != customCatalogs
        tmdbKey = cleanKey
        enabledUpgradedCatalogs = upgradedKeys
        customCatalogs = customSpecs
        if (changed && catalogConfigInitialized && latestEnabledAddonsSignature != null) {
            refresh()
        }
    }

    fun resolveCachedItem(
        mediaId: String,
        libraryMap: Map<String, LibraryItemEntity> = libraryByMediaId.value,
        hydrated: Map<String, MediaItem> = _continueWatchingMeta.value,
    ): MediaItem? {
        addonRepo.getCachedItem(mediaId)?.let { return it }
        hydrated[mediaId]?.let { return it }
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
            backdropUrl = null,
        )
    }

    /**
     * Looks up the metadata the rail needs for rows it cannot resolve on its own.
     *
     * Two at a time, eight rows a pass, and every id is remembered once tried so a network that
     * cannot answer does not turn into a lookup loop. Nothing is awaited by the UI: the rails draw
     * first and the artwork drops in when the addon answers.
     */
    private fun hydrateContinueWatching(rows: List<WatchProgressEntity>) {
        val known = _continueWatchingMeta.value
        val pending = rows
            .filter { it.mediaId.isNotBlank() }
            .filter { addonRepo.getCachedItem(it.mediaId) == null && it.mediaId !in known }
            .distinctBy { it.mediaId }
            .take(HYDRATE_CW_MAX)
            .filter { cwHydrating.add(it.mediaId) }
        if (pending.isEmpty()) return
        viewModelScope.launch {
            val concurrency = Semaphore(2)
            val resolved = java.util.concurrent.ConcurrentHashMap<String, MediaItem>()
            // coroutineScope, not a bare forEach: without it the update below ran before the
            // lookups it was waiting for had answered and the rail stayed blank.
            kotlinx.coroutines.coroutineScope {
                pending.forEach { rec ->
                    launch(Dispatchers.IO) {
                        concurrency.withPermit {
                            val type = rec.genreTag.trim().ifBlank { "movie" }
                            val item = runCatching { addonRepo.fetchMeta(type = type, id = rec.mediaId) }
                                .getOrNull()
                                ?: runCatching { addonRepo.fetchMeta(type = "series", id = rec.mediaId) }.getOrNull()
                            if (item != null && (item.title.isNotBlank() || item.posterUrl != null)) {
                                resolved[rec.mediaId] = item
                            }
                        }
                    }
                }
            }
            if (resolved.isNotEmpty()) {
                _continueWatchingMeta.update { it + resolved }
            }
            // An id that got no answer — addons not loaded yet on a cold start, no network — goes
            // back on the queue so the next emission can try again instead of being written off.
            // containsKey, not `in`: on a ConcurrentHashMap `in` resolves to containsValue and the
            // compiler refuses it (KT-18053) — which it did, on CI, before this build.
            cwHydrating.removeAll(pending.map { it.mediaId }.filter { !resolved.containsKey(it) }.toSet())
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
    private var lastHandledReselectTick: Int = 0
    private var railSources: Map<String, CatalogRef> = emptyMap()
    private val rawOffsets = mutableMapOf<String, Int>()

    fun consumeReselectTick(tick: Int): Boolean {
        if (tick <= 0 || tick == lastHandledReselectTick) return false
        lastHandledReselectTick = tick
        return true
    }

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
                genre = ref.defaultGenre,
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

    private fun selectHeroes(
        rails: List<CatalogRail>,
        config: CatalogOrganizationConfig = CatalogOrganizationConfig(),
    ): List<MediaItem> =
        // Which catalogs feed the billboard, and how their titles share it, lives in
        // [HeroSelection] so it can be unit-tested away from the view model.
        HeroSelection.pick(rails, config)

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
            var shownSnapshot = false
            if (!forceRefresh && _state.value.rails.isEmpty()) {
                val cached = addonRepo.loadHomeSnapshot(typeFilter = f.typeArg, catalogConfig = cfg)
                if (gen != refreshGeneration) return@launch
                if (cached != null) {
                    val (snap, isFresh) = cached
                    shownSnapshot = true
                    railSources = snap.railSources
                    snap.rails.forEach { rail -> rawOffsets[rail.id] = rail.items.size }
                    val snapHeroes = withContext(Dispatchers.Default) { selectHeroes(snap.rails, cfg) }
                    _state.value = HomeUiState(
                        loading = false,
                        installedAddonCount = snap.installedCount,
                        allCatalogsHidden = false,
                        filter = f,
                        heroes = snapHeroes,
                        rails = snap.rails,
                        errorMessage = null,
                    )
                    if (isFresh) {
                        scheduleHeroMetaRefresh(gen, snapHeroes)
                        scheduleTmdbCatalogExtras(gen, f)
                        return@launch
                    }
                }
            }
            if (!shownSnapshot) {
                _state.value = _state.value.copy(loading = true, errorMessage = null)
            }
            val result = addonRepo.fetchHomeRails(
                typeFilter = f.typeArg,
                catalogConfig = cfg,
                forceRefresh = forceRefresh,
                onPartial = { partial ->
                    withContext(Dispatchers.Main.immediate) {
                        if (gen == refreshGeneration) {
                            railSources = partial.railSources
                            partial.rails.forEach { rail -> rawOffsets[rail.id] = rail.items.size }
                            val nextHeroes = withContext(Dispatchers.Default) { selectHeroes(partial.rails, cfg) }
                            if (gen != refreshGeneration) return@withContext
                            val curHeroes = _state.value.heroes
                            val curHasBackdrop = curHeroes.any { ArtworkPolicy.hasRealBackdrop(it.backdropUrl, it.posterUrl) }
                            val nextHasBackdrop = nextHeroes.any { ArtworkPolicy.hasRealBackdrop(it.backdropUrl, it.posterUrl) }
                            // Prevent Hero billboard flicker/downgrade while partial rails stream in.
                            val stableHeroes = when {
                                curHeroes.isEmpty() -> nextHeroes
                                nextHasBackdrop -> nextHeroes
                                curHasBackdrop -> curHeroes
                                else -> curHeroes
                            }
                            _state.value = HomeUiState(
                                loading = false,
                                installedAddonCount = partial.installedCount,
                                allCatalogsHidden = false,
                                filter = f,
                                heroes = stableHeroes,
                                rails = partial.rails,
                                errorMessage = null,
                            )
                        }
                    }
                },
            )
            if (gen != refreshGeneration) return@launch
            railSources = result.railSources
            result.rails.forEach { rail -> rawOffsets[rail.id] = rail.items.size }
            if (cfg.maxItemsPerRail > 0) {
                _exhaustedRails.value = result.rails.map { it.id }.toSet()
            }
            // Strict addon-only Home by default: rails come 100% from user-installed addon catalogs
            // unless the user explicitly opted into separate TMDB upgraded/custom catalogs in Settings.
            val styledRails = result.rails
            val heroes = withContext(Dispatchers.Default) { selectHeroes(styledRails, cfg) }

            _state.value = HomeUiState(
                loading = false,
                installedAddonCount = result.installedCount,
                allCatalogsHidden = result.installedCount > 0 && styledRails.isEmpty() && cfg.hiddenKeys.isNotEmpty() && result.errors.isEmpty(),
                filter = f,
                heroes = heroes,
                rails = styledRails,
                errorMessage = result.errors.firstOrNull(),
            )
            scheduleHeroMetaRefresh(gen, heroes)
            scheduleTmdbCatalogExtras(gen, f)
        }
    }

    private fun scheduleTmdbCatalogExtras(gen: Int, filter: HomeFilter) {
        tmdbExtrasJob?.cancel()
        val apiKey = tmdbKey.trim()
        val upgraded = enabledUpgradedCatalogs
        val custom = customCatalogs
        if (apiKey.isBlank() || (upgraded.isEmpty() && custom.isEmpty())) return
        val scope = filter.typeArg
        val activePresets = UpgradedCatalogPreset.entries.filter { preset ->
            preset.key in upgraded && (scope == null || preset.typeScope == "all" || preset.typeScope == scope)
        }
        val activeCustom = custom.filter { spec ->
            when {
                scope == null -> true
                scope == "movie" -> spec.kind != app.mythos.core.model.CustomCatalogKind.GENRE_TV
                scope == "series" -> spec.kind != app.mythos.core.model.CustomCatalogKind.GENRE_MOVIE
                else -> false
            }
        }
        if (activePresets.isEmpty() && activeCustom.isEmpty()) return
        tmdbExtrasJob = viewModelScope.launch {
            val extraRails = mutableListOf<CatalogRail>()
            activePresets.forEach { preset ->
                if (gen != refreshGeneration) return@launch
                val items = runCatching { tmdbClient.fetchUpgradedCatalog(preset, apiKey) }.getOrDefault(emptyList())
                if (items.isNotEmpty()) {
                    extraRails += CatalogRail(
                        id = preset.key,
                        title = preset.title,
                        subtitle = preset.subtitle,
                        items = items,
                        sourceKey = preset.key,
                    )
                }
            }
            activeCustom.forEach { spec ->
                if (gen != refreshGeneration) return@launch
                val items = runCatching { tmdbClient.fetchCustomCatalog(spec, apiKey) }.getOrDefault(emptyList())
                if (items.isNotEmpty()) {
                    extraRails += CatalogRail(
                        id = spec.railKey,
                        title = spec.name,
                        subtitle = "Custom · ${spec.kind.label}",
                        items = items,
                        sourceKey = spec.railKey,
                    )
                }
            }
            if (gen != refreshGeneration || extraRails.isEmpty()) return@launch
            _state.update { cur ->
                val addonOnly = cur.rails.filterNot { it.id.startsWith("tmdb_up::") || it.id.startsWith("tmdb_custom::") }
                val merged = addonOnly + extraRails
                val nextHeroes = if (cur.heroes.isEmpty()) {
                    selectHeroes(merged, _catalogConfig.value)
                } else {
                    cur.heroes
                }
                cur.copy(rails = merged, heroes = nextHeroes)
            }
        }
    }

    private fun scheduleHeroMetaRefresh(gen: Int, heroes: List<MediaItem>) {
        // Prioritize heroes missing real widescreen backdrops first (fixing poster-as-backdrop),
        // then heroes missing logo/overview; debounce 400ms (NuvioMobile HomeHeroMetaRepository pattern)
        // so quick tab switches burn zero background /meta/ quota.
        val needsHeroMeta = heroes
            .filter { hero ->
                !ArtworkPolicy.hasRealBackdrop(hero.backdropUrl, hero.posterUrl) ||
                    hero.logoUrl.isNullOrBlank() ||
                    hero.overview.isBlank()
            }
            .sortedByDescending { hero ->
                if (!ArtworkPolicy.hasRealBackdrop(hero.backdropUrl, hero.posterUrl)) 1 else 0
            }
            .take(HERO_META_MAX_ITEMS)
        if (needsHeroMeta.isEmpty()) return
        heroMetaJob?.cancel()
        heroMetaJob = viewModelScope.launch {
            delay(HERO_META_DEBOUNCE_MS)
            if (gen != refreshGeneration) return@launch
            val permits = Semaphore(2)
            needsHeroMeta.forEach { hero ->
                launch {
                    permits.withPermit {
                        val heroType = when (hero.kind) {
                            MediaKind.SERIES -> "series"
                            MediaKind.ANIME -> "anime"
                            else -> "movie"
                        }
                        val addonMeta = addonRepo.fetchMetaProgressive(
                            type = heroType,
                            id = hero.id,
                            altIds = listOfNotNull(hero.imdbId),
                            preferredAddonId = hero.sourceId.takeIf { it.isNotBlank() && it != "local" },
                            hedgeDelayMs = HedgedMetaResolver.BACKGROUND_HEDGE_DELAY_MS,
                            onErrors = { errs ->
                                if (errs.isNotEmpty()) {
                                    Log.w("MythosHero", "Hero meta error for $heroType/${hero.id}: ${errs.joinToString(" | ")}")
                                }
                            },
                        ) {} ?: return@withPermit
                        if (gen != refreshGeneration) return@withPermit
                        _state.update { cur ->
                            val idx = cur.heroes.indexOfFirst { it.id == hero.id }
                            if (idx < 0) return@update cur
                            val existing = cur.heroes[idx]
                            // Exact NuvioMobile (`HomeHeroMetaRepository.withHeroMeta`) behavior:
                            // enrich hero metadata from /meta/ without wiping working catalog preview fields.
                            val validBackdrop = addonMeta.backdropUrl?.takeIf {
                                ArtworkPolicy.hasRealBackdrop(it, addonMeta.posterUrl) &&
                                    ArtworkPolicy.hasRealBackdrop(it, existing.posterUrl)
                            }
                            val updatedHero = existing.copy(
                                genres = addonMeta.genres.ifEmpty { existing.genres },
                                rating = if (addonMeta.rating > 0f) addonMeta.rating else existing.rating,
                                runtimeMinutes = addonMeta.runtimeMinutes?.takeIf { it > 0 } ?: existing.runtimeMinutes,
                                status = addonMeta.status.ifBlank { existing.status },
                                ageRating = addonMeta.ageRating.ifBlank { existing.ageRating },
                                language = addonMeta.language.ifBlank { existing.language },
                                backdropUrl = validBackdrop ?: existing.backdropUrl,
                                logoUrl = addonMeta.logoUrl?.takeIf { it.isNotBlank() } ?: existing.logoUrl,
                                trailerUrl = addonMeta.trailerUrl?.takeIf { it.isNotBlank() } ?: existing.trailerUrl,
                                overview = addonMeta.overview.ifBlank { existing.overview },
                                year = if (addonMeta.year > 0) addonMeta.year else existing.year,
                                posterUrl = existing.posterUrl ?: addonMeta.posterUrl,
                                imdbId = existing.imdbId ?: addonMeta.imdbId,
                            )
                            val updated = cur.heroes.toMutableList()
                            updated[idx] = updatedHero
                            cur.copy(heroes = updated)
                        }
                    }
                }
            }
        }
    }

    fun resolveEpisodeMeta(mediaId: String, episodeKey: String): app.mythos.core.model.Episode? {
        val item = addonRepo.getCachedItem(mediaId) ?: return null
        val parsed = app.mythos.core.model.NuvioBehaviorPolicies.parseSeasonEpisode(episodeKey) ?: return null
        return item.seasons
            .firstOrNull { it.number == parsed.first }
            ?.episodes
            ?.firstOrNull { it.episodeNumber == parsed.second }
    }

    fun checkEpisodeReleaseAlerts(
        context: android.content.Context,
        enabled: Boolean,
        cwItems: List<WatchProgressEntity>,
    ) {
        if (!enabled || cwItems.isEmpty()) return
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            val granted = androidx.core.content.ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.POST_NOTIFICATIONS,
            ) == android.content.pm.PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }
        val prefs = context.getSharedPreferences("mythos_alerted_episodes", android.content.Context.MODE_PRIVATE)
        val nm = context.getSystemService(android.content.Context.NOTIFICATION_SERVICE) as? android.app.NotificationManager ?: return
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            val ch = android.app.NotificationChannel(
                EPISODE_ALERT_CHANNEL_ID,
                "Episode Release Alerts",
                android.app.NotificationManager.IMPORTANCE_DEFAULT,
            )
            nm.createNotificationChannel(ch)
        }
        val nowMs = System.currentTimeMillis()
        cwItems.forEach { rec ->
            val key = "${rec.mediaId}::${rec.episodeKey}"
            if (rec.episodeKey.isBlank() || rec.episodeKey == "main" || prefs.getBoolean(key, false)) return@forEach
            val ep = resolveEpisodeMeta(rec.mediaId, rec.episodeKey) ?: return@forEach
            if (ep.airDate.isBlank()) return@forEach
            if (app.mythos.core.model.NuvioBehaviorPolicies.isEpisodeAired(ep.airDate, nowMs) &&
                app.mythos.core.model.NuvioBehaviorPolicies.isWithinPremiereWindow(ep.airDate, nowMs)
            ) {
                val showTitle = addonRepo.getCachedItem(rec.mediaId)?.title ?: rec.mediaId
                val notification = androidx.core.app.NotificationCompat.Builder(context, EPISODE_ALERT_CHANNEL_ID)
                    .setSmallIcon(android.R.drawable.stat_notify_more)
                    .setContentTitle("New Episode: $showTitle")
                    .setContentText("S${ep.seasonNumber}E${ep.episodeNumber} · ${ep.title.ifBlank { "Now available" }}")
                    .setAutoCancel(true)
                    .build()
                runCatching {
                    nm.notify(key.hashCode(), notification)
                    prefs.edit().putBoolean(key, true).apply()
                }
            }
        }
    }

    companion object {
        /** Rows hydrated per pass. The rail shows 15; eight lookups is already a generous start. */
        private const val HYDRATE_CW_MAX = 8
        private const val HERO_META_DEBOUNCE_MS = 400L
        private const val HERO_META_MAX_ITEMS = 4
        private const val EPISODE_ALERT_CHANNEL_ID = "mythos_episodes"
    }
}
