package app.mythos.ui.discover

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.ViewCarousel
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.mythos.data.EasyTouchSearchBridge
import app.mythos.core.designsystem.components.DiscoverLoadingSkeleton
import app.mythos.core.designsystem.components.MythosInputField
import app.mythos.core.designsystem.components.MythosPosterCard
import app.mythos.core.designsystem.components.NetflixBadge
import app.mythos.core.designsystem.components.PortraitSafeLandscapeArtwork
import app.mythos.core.designsystem.components.netflixPress
import app.mythos.core.designsystem.theme.LocalMythosLayout
import app.mythos.core.designsystem.theme.LocalMythosTokens
import app.mythos.core.designsystem.theme.MythosColors
import app.mythos.core.model.ArtworkPolicy
import app.mythos.core.model.CatalogOrganizationConfig
import app.mythos.core.model.CatalogOrganizer
import app.mythos.core.model.CatalogRef
import app.mythos.core.model.CollectionTileShape
import app.mythos.core.model.DiscoverLayoutMode
import app.mythos.core.model.MediaItem
import app.mythos.core.model.NuvioCollectionCodec
import app.mythos.core.model.NuvioExtendedSettings
import app.mythos.core.model.MediaKind
import app.mythos.core.model.routeMediaType
import app.mythos.core.model.PosterShape
import app.mythos.core.model.SearchGroupingMode
import app.mythos.core.preferences.MythosAppPreferences
import app.mythos.core.preferences.MythosPreferencesRepository
import app.mythos.data.AddonSearchSection
import app.mythos.data.InstalledAddonRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import javax.inject.Inject

data class AddonChipOption(
    val id: String,
    val name: String,
)

enum class ExpandedGroup {
    NONE,
    MOVIES,
    SERIES,
    ANIME,
    SECTION,
    ALL_GRID,
}

data class DiscoverFilterState(
    val query: String = "",
    val selectedType: String? = null,
    val selectedGenre: String? = null,
    val selectedAddonId: String? = null,
    val selectedCatalogKey: String? = null,
    val expandedGroup: ExpandedGroup = ExpandedGroup.NONE,
    val expandedSectionId: String? = null,
    val forcedShortQuery: String? = null,
)

@HiltViewModel
class DiscoverViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    private val addonRepo: InstalledAddonRepository,
    private val prefsRepo: MythosPreferencesRepository,
) : ViewModel() {
    // Persistent UI filter/search/expansion state scoped to the Search NavBackStackEntry + SavedStateHandle
    // so opening Details/Player (and even background process death) NEVER resets query, tabs, filters, or scroll!
    private val _filterState = MutableStateFlow(
        DiscoverFilterState(
            query = savedStateHandle.get<String>(KEY_QUERY).orEmpty(),
            selectedType = savedStateHandle.get<String>(KEY_TYPE),
            selectedGenre = savedStateHandle.get<String>(KEY_GENRE),
            selectedAddonId = savedStateHandle.get<String>(KEY_ADDON_ID),
            selectedCatalogKey = savedStateHandle.get<String>(KEY_CATALOG_KEY),
            expandedGroup = runCatching {
                ExpandedGroup.valueOf(savedStateHandle.get<String>(KEY_EXPANDED_GROUP) ?: ExpandedGroup.NONE.name)
            }.getOrDefault(ExpandedGroup.NONE),
            expandedSectionId = savedStateHandle.get<String>(KEY_EXPANDED_SECTION_ID),
            forcedShortQuery = savedStateHandle.get<String>(KEY_FORCED_SHORT_QUERY),
        ),
    )
    val filterState: StateFlow<DiscoverFilterState> = _filterState.asStateFlow()

    private fun updateFilterState(transform: (DiscoverFilterState) -> DiscoverFilterState) {
        val next = transform(_filterState.value)
        _filterState.value = next
        savedStateHandle[KEY_QUERY] = next.query
        savedStateHandle[KEY_TYPE] = next.selectedType
        savedStateHandle[KEY_GENRE] = next.selectedGenre
        savedStateHandle[KEY_ADDON_ID] = next.selectedAddonId
        savedStateHandle[KEY_CATALOG_KEY] = next.selectedCatalogKey
        savedStateHandle[KEY_EXPANDED_GROUP] = next.expandedGroup.name
        savedStateHandle[KEY_EXPANDED_SECTION_ID] = next.expandedSectionId
        savedStateHandle[KEY_FORCED_SHORT_QUERY] = next.forcedShortQuery
    }

    private var lastHandledReselectTick: Int = 0
    fun consumeReselectTick(tick: Int): Boolean {
        if (tick <= 0 || tick == lastHandledReselectTick) return false
        lastHandledReselectTick = tick
        return true
    }

    var browseScrollIndex: Int = 0
    var browseScrollOffset: Int = 0
    var unifiedScrollIndex: Int = 0
    var unifiedScrollOffset: Int = 0
    var gridScrollIndex: Int = 0
    var gridScrollOffset: Int = 0
    private val rowScrollPositions = mutableMapOf<String, Pair<Int, Int>>()

    fun getRowScroll(sectionId: String): Pair<Int, Int> = rowScrollPositions[sectionId] ?: (0 to 0)
    fun saveRowScroll(sectionId: String, index: Int, offset: Int) {
        rowScrollPositions[sectionId] = index to offset
    }

    private fun resetScrollPositions() {
        browseScrollIndex = 0
        browseScrollOffset = 0
        unifiedScrollIndex = 0
        unifiedScrollOffset = 0
        gridScrollIndex = 0
        gridScrollOffset = 0
        rowScrollPositions.clear()
    }

    fun updateQuery(next: String) {
        val nextTrim = next.trim()
        val changedTrim = nextTrim != _filterState.value.query.trim()
        updateFilterState { cur ->
            cur.copy(
                query = next,
                selectedGenre = if (nextTrim.isNotEmpty()) null else cur.selectedGenre,
                selectedCatalogKey = if (nextTrim.isNotEmpty()) null else cur.selectedCatalogKey,
                forcedShortQuery = if (nextTrim != cur.forcedShortQuery) null else cur.forcedShortQuery,
                expandedGroup = if (changedTrim) ExpandedGroup.NONE else cur.expandedGroup,
                expandedSectionId = if (changedTrim) null else cur.expandedSectionId,
            )
        }
        if (changedTrim) resetScrollPositions()
    }

    fun clearQuery() {
        updateFilterState { cur ->
            cur.copy(
                query = "",
                forcedShortQuery = null,
                expandedGroup = ExpandedGroup.NONE,
                expandedSectionId = null,
            )
        }
        resetScrollPositions()
    }

    fun selectRecentSearch(recent: String) {
        updateFilterState { cur ->
            cur.copy(
                query = recent,
                selectedGenre = null,
                selectedCatalogKey = null,
                forcedShortQuery = null,
                expandedGroup = ExpandedGroup.NONE,
                expandedSectionId = null,
            )
        }
        resetScrollPositions()
    }

    fun setSelectedType(type: String?) {
        if (_filterState.value.selectedType == type) return
        updateFilterState { cur ->
            cur.copy(
                selectedType = type,
                selectedCatalogKey = null,
                expandedGroup = ExpandedGroup.NONE,
                expandedSectionId = null,
            )
        }
        resetScrollPositions()
    }

    fun setSelectedCatalogKey(key: String?, autoAdjust: Boolean = false) {
        if (_filterState.value.selectedCatalogKey == key) return
        updateFilterState { cur ->
            cur.copy(
                selectedCatalogKey = key,
                expandedGroup = if (autoAdjust) cur.expandedGroup else ExpandedGroup.NONE,
                expandedSectionId = if (autoAdjust) cur.expandedSectionId else null,
            )
        }
        if (!autoAdjust) {
            gridScrollIndex = 0
            gridScrollOffset = 0
        }
    }

    fun setSelectedGenre(genre: String?, autoAdjust: Boolean = false) {
        if (_filterState.value.selectedGenre == genre) return
        updateFilterState { cur ->
            cur.copy(
                selectedGenre = genre,
                expandedGroup = if (autoAdjust) cur.expandedGroup else ExpandedGroup.NONE,
                expandedSectionId = if (autoAdjust) cur.expandedSectionId else null,
            )
        }
        if (!autoAdjust) resetScrollPositions()
    }

    fun setSelectedAddonId(addonId: String?, autoAdjust: Boolean = false) {
        if (_filterState.value.selectedAddonId == addonId) return
        updateFilterState { cur ->
            cur.copy(
                selectedAddonId = addonId,
                expandedSectionId = if (autoAdjust) cur.expandedSectionId else null,
                selectedCatalogKey = if (autoAdjust) cur.selectedCatalogKey else null,
                expandedGroup = if (autoAdjust) cur.expandedGroup else ExpandedGroup.NONE,
            )
        }
        if (!autoAdjust) resetScrollPositions()
    }

    fun setExpanded(group: ExpandedGroup, sectionId: String? = null) {
        val cur = _filterState.value
        if (cur.expandedGroup != group || cur.expandedSectionId != sectionId) {
            gridScrollIndex = 0
            gridScrollOffset = 0
        }
        updateFilterState { it.copy(expandedGroup = group, expandedSectionId = sectionId) }
    }

    fun collapseExpanded() {
        updateFilterState { cur ->
            cur.copy(
                expandedGroup = ExpandedGroup.NONE,
                expandedSectionId = null,
            )
        }
    }

    fun setForcedShortQuery(q: String?) {
        updateFilterState { it.copy(forcedShortQuery = q) }
    }

    fun clearAllFilters() {
        updateFilterState { cur ->
            cur.copy(
                selectedType = null,
                selectedGenre = null,
                selectedAddonId = null,
                selectedCatalogKey = null,
                expandedGroup = ExpandedGroup.NONE,
                expandedSectionId = null,
            )
        }
        resetScrollPositions()
    }

    private companion object {
        const val KEY_QUERY = "discover_query"
        const val KEY_TYPE = "discover_type"
        const val KEY_GENRE = "discover_genre"
        const val KEY_ADDON_ID = "discover_addon_id"
        const val KEY_CATALOG_KEY = "discover_catalog_key"
        const val KEY_EXPANDED_GROUP = "discover_expanded_group"
        const val KEY_EXPANDED_SECTION_ID = "discover_expanded_section_id"
        const val KEY_FORCED_SHORT_QUERY = "discover_forced_short_query"
    }

    val activeAddons: StateFlow<List<AddonChipOption>> = addonRepo.installedAddons
        .map { list -> list.filter { it.enabled }.map { AddonChipOption(it.id, it.manifest.name) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val catalogRefs: StateFlow<List<CatalogRef>> = addonRepo.installedAddons
        .map { addons ->
            addons.filter { it.enabled }.flatMap { addon ->
                addon.manifest.catalogs.map { cat ->
                    CatalogRef(
                        key = CatalogOrganizer.keyOf(addon.id, cat.type, cat.id),
                        addonId = addon.id,
                        addonName = addon.manifest.name,
                        catalogId = cat.id,
                        type = cat.type,
                        originalName = cat.name,
                        requiresExtra = cat.requiresExtra(),
                        supportsSearch = cat.supportsSearch(),
                        supportsGenre = cat.supportsGenre(),
                        requiresGenreOnly = cat.requiresGenreOnly(),
                        genres = cat.genreOptions(),
                    )
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _sections = MutableStateFlow<List<AddonSearchSection>>(emptyList())
    val sections: StateFlow<List<AddonSearchSection>> = _sections.asStateFlow()

    private val _errors = MutableStateFlow<List<String>>(emptyList())
    val errors: StateFlow<List<String>> = _errors.asStateFlow()

    private val _genres = MutableStateFlow<List<String>>(emptyList())
    val genres: StateFlow<List<String>> = _genres.asStateFlow()

    private val _loading = MutableStateFlow(false)
    val loading: StateFlow<Boolean> = _loading.asStateFlow()

    private val _hasLoadedOnce = MutableStateFlow(false)
    val hasLoadedOnce: StateFlow<Boolean> = _hasLoadedOnce.asStateFlow()

    private var loadJob: Job? = null
    private var genreJob: Job? = null
    private var loadGeneration: Int = 0
    private var lastRequestSignature: String? = null
    private var activeQueryForPaging: String? = null
    private var activeGenreForPaging: String? = null
    private val rawSectionOffsets = mutableMapOf<String, Int>()

    private val _loadingMoreSectionIds = MutableStateFlow<Set<String>>(emptySet())
    val loadingMoreSectionIds: StateFlow<Set<String>> = _loadingMoreSectionIds.asStateFlow()

    private val _exhaustedSectionIds = MutableStateFlow<Set<String>>(emptySet())
    val exhaustedSectionIds: StateFlow<Set<String>> = _exhaustedSectionIds.asStateFlow()

    fun refreshGenres(typeFilter: String? = null, selectedCatalogRef: CatalogRef? = null) {
        genreJob?.cancel()
        genreJob = viewModelScope.launch {
            _genres.value = addonRepo.getAvailableGenres(typeFilter, selectedCatalogRef)
        }
    }

    fun clear() {
        loadJob?.cancel()
        loadGeneration++
        lastRequestSignature = null
        rawSectionOffsets.clear()
        _loadingMoreSectionIds.value = emptySet()
        _exhaustedSectionIds.value = emptySet()
        _sections.value = emptyList()
        _errors.value = emptyList()
        _loading.value = false
        _hasLoadedOnce.value = false
    }

    fun loadMoreSection(section: AddonSearchSection) {
        val id = section.id
        if (id in _loadingMoreSectionIds.value || id in _exhaustedSectionIds.value) return
        val curOffset = rawSectionOffsets[id] ?: section.items.size
        if (curOffset <= 0 || curOffset >= 5_000) {
            _exhaustedSectionIds.value = _exhaustedSectionIds.value + id
            return
        }
        val gen = loadGeneration
        val querySnap = activeQueryForPaging
        val genreSnap = activeGenreForPaging
        _loadingMoreSectionIds.value = _loadingMoreSectionIds.value + id
        viewModelScope.launch {
            try {
                val res = addonRepo.fetchCatalogPage(
                    addonId = section.addonId,
                    type = section.mediaType,
                    catalogId = section.catalogId,
                    skip = curOffset,
                    genre = if (querySnap.isNullOrBlank()) genreSnap else null,
                    searchQuery = querySnap,
                )
                if (gen != loadGeneration) return@launch
                res.fold(
                    onSuccess = { page ->
                        if (page.isEmpty()) {
                            _exhaustedSectionIds.value = _exhaustedSectionIds.value + id
                        } else {
                            val currentList = _sections.value
                            val idx = currentList.indexOfFirst { it.id == id }
                            if (idx >= 0) {
                                val existing = currentList[idx]
                                val merged = (existing.items + page).distinctBy { "${it.kind}_${it.id}" }
                                if (merged.size <= existing.items.size) {
                                    _exhaustedSectionIds.value = _exhaustedSectionIds.value + id
                                } else {
                                    rawSectionOffsets[id] = curOffset + page.size
                                    val updated = currentList.toMutableList()
                                    updated[idx] = existing.copy(items = merged)
                                    _sections.value = updated
                                }
                            }
                        }
                    },
                    onFailure = { err ->
                        if (err is kotlinx.coroutines.CancellationException) throw err
                        _exhaustedSectionIds.value = _exhaustedSectionIds.value + id
                    },
                )
            } finally {
                if (gen == loadGeneration) {
                    _loadingMoreSectionIds.value = _loadingMoreSectionIds.value - id
                }
            }
        }
    }

    fun load(
        query: String,
        typeFilter: String?,
        genre: String?,
        catalogConfig: CatalogOrganizationConfig = CatalogOrganizationConfig(),
        selectedCatalogRef: CatalogRef? = null,
        addonSignature: String = "",
        forceRefresh: Boolean = false,
    ) {
        val cleanQuery = query.trim()
        val cleanGenre = genre?.trim()?.takeIf { it.isNotEmpty() }
        val signature = "${cleanQuery}|${typeFilter.orEmpty()}|${cleanGenre.orEmpty()}|${selectedCatalogRef?.key.orEmpty()}|$addonSignature|${catalogConfig.hashCode()}"
        // Returning from Details/Player with identical query/filters MUST preserve existing sections,
        // pagination pages, expanded "See All" view, and scroll offsets instead of re-fetching!
        if (!forceRefresh && lastRequestSignature == signature && (_hasLoadedOnce.value || _loading.value)) {
            return
        }
        // Cancel any in-flight request so slower earlier responses never overwrite newer results.
        loadJob?.cancel()
        lastRequestSignature = signature
        val gen = ++loadGeneration
        rawSectionOffsets.clear()
        _loadingMoreSectionIds.value = emptySet()
        _exhaustedSectionIds.value = emptySet()
        activeQueryForPaging = cleanQuery.takeIf { it.isNotEmpty() }
        activeGenreForPaging = cleanGenre
        loadJob = viewModelScope.launch {
            _loading.value = true
            _errors.value = emptyList()
            when {
                cleanQuery.isNotEmpty() -> {
                    val grouped = addonRepo.searchGrouped(
                        query = cleanQuery,
                        typeFilter = typeFilter,
                        catalogConfig = catalogConfig,
                        forceRefresh = forceRefresh,
                        onPartial = { partial ->
                            withContext(Dispatchers.Main.immediate) {
                                if (gen == loadGeneration) {
                                    partial.sections.forEach { rawSectionOffsets[it.id] = it.items.size }
                                    _sections.value = partial.sections
                                    _loading.value = false
                                    _hasLoadedOnce.value = true
                                }
                            }
                        },
                    )
                    if (gen != loadGeneration) return@launch
                    grouped.sections.forEach { rawSectionOffsets[it.id] = it.items.size }
                    _sections.value = grouped.sections
                    _errors.value = grouped.errors
                }
                selectedCatalogRef != null -> {
                    addonRepo.fetchSingleCatalog(
                        ref = selectedCatalogRef,
                        genre = genre,
                        catalogConfig = catalogConfig,
                        forceRefresh = forceRefresh,
                    ).fold(
                        onSuccess = { sec ->
                            if (gen != loadGeneration) return@fold
                            sec?.let { rawSectionOffsets[it.id] = it.items.size }
                            _sections.value = listOfNotNull(sec)
                            _errors.value = emptyList()
                        },
                        onFailure = { err ->
                            if (gen != loadGeneration) return@fold
                            _sections.value = emptyList()
                            _errors.value = listOf("${selectedCatalogRef.addonName} (${selectedCatalogRef.originalName}): ${err.message ?: "failed"}")
                        },
                    )
                }
                else -> {
                    val grouped = addonRepo.fetchBrowseGrouped(
                        typeFilter = typeFilter,
                        genre = genre,
                        catalogConfig = catalogConfig,
                        forceRefresh = forceRefresh,
                        onPartial = { partial ->
                            withContext(Dispatchers.Main.immediate) {
                                if (gen == loadGeneration) {
                                    partial.sections.forEach { rawSectionOffsets[it.id] = it.items.size }
                                    _sections.value = partial.sections
                                    _loading.value = false
                                    _hasLoadedOnce.value = true
                                }
                            }
                        },
                    )
                    if (gen != loadGeneration) return@launch
                    grouped.sections.forEach { rawSectionOffsets[it.id] = it.items.size }
                    _sections.value = grouped.sections
                    _errors.value = grouped.errors
                }
            }
            if (gen == loadGeneration) {
                _loading.value = false
                _hasLoadedOnce.value = true
            }
        }
    }

    fun recordRecentSearch(query: String) {
        if (query.trim().length < 2) return
        viewModelScope.launch { prefsRepo.recordRecentSearch(query) }
    }

    fun removeRecentSearch(query: String) {
        viewModelScope.launch { prefsRepo.removeRecentSearch(query) }
    }

    fun clearRecentSearches() {
        viewModelScope.launch { prefsRepo.clearRecentSearches() }
    }

    fun setSearchGroupingMode(mode: SearchGroupingMode) {
        viewModelScope.launch { prefsRepo.setSearchGroupingMode(mode) }
    }

    fun setDiscoverLayoutMode(mode: DiscoverLayoutMode) {
        viewModelScope.launch { prefsRepo.setDiscoverLayoutMode(mode) }
    }
}

/**
 * Full NuvioMobile-Enhanced Search & Discover experience:
 * - Instant keyboard Search submit + 2-character auto-search guard (no wasted addon requests)
 * - Persistent Recent Searches (saved only when a result is opened, removable individually or all)
 * - Unified search layout: cinematic Top Result hero banner + merged Movies & Series carousels
 *   with See All grid expansion, plus optional Per-Addon strict grouping toggle
 * - Rich Browse mode: Type counts, Catalog Picker pills, Addon chips, toggleable Type-aware
 *   Genre pills, Rows/Grid toggle, one-tap Clear Filters, and Retry banner on addon errors
 */
@Composable
fun DiscoverScreen(
    prefs: MythosAppPreferences,
    searchReselectTick: Int = 0,
    onOpenDetails: (type: String, id: String, sourceAddonId: String) -> Unit,
    onOpenAddons: () -> Unit,
    viewModel: DiscoverViewModel = hiltViewModel(),
) {
    val tokens = LocalMythosTokens.current
    val layout = LocalMythosLayout.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val searchFocusRequester = remember { FocusRequester() }

    LaunchedEffect(searchReselectTick) {
        // A query handed over from the Easy Touch panel lands in the search field first.
        EasyTouchSearchBridge.consume()?.let { pending ->
            viewModel.updateQuery(pending)
            runCatching { searchFocusRequester.requestFocus() }
            keyboardController?.show()
        }
        if (viewModel.consumeReselectTick(searchReselectTick)) {
            delay(60L)
            runCatching { searchFocusRequester.requestFocus() }
            keyboardController?.show()
        }
    }

    val filterState by viewModel.filterState.collectAsStateWithLifecycle()
    val query = filterState.query
    val selectedType = filterState.selectedType
    val selectedGenre = filterState.selectedGenre
    val selectedAddonId = filterState.selectedAddonId
    val selectedCatalogKey = filterState.selectedCatalogKey
    val expandedGroup = filterState.expandedGroup
    val expandedSectionId = filterState.expandedSectionId
    val forcedShortQuery = filterState.forcedShortQuery
    var retryTick by remember { mutableIntStateOf(0) }
    var handledRetryTick by remember { mutableIntStateOf(0) }

    val sections by viewModel.sections.collectAsStateWithLifecycle()
    val errors by viewModel.errors.collectAsStateWithLifecycle()
    val genres by viewModel.genres.collectAsStateWithLifecycle()
    val loading by viewModel.loading.collectAsStateWithLifecycle()
    val hasLoadedOnce by viewModel.hasLoadedOnce.collectAsStateWithLifecycle()
    val loadingMoreSectionIds by viewModel.loadingMoreSectionIds.collectAsStateWithLifecycle()
    val exhaustedSectionIds by viewModel.exhaustedSectionIds.collectAsStateWithLifecycle()
    val activeAddons by viewModel.activeAddons.collectAsStateWithLifecycle()
    val allCatalogRefs by viewModel.catalogRefs.collectAsStateWithLifecycle()
    val activeAddonCount = activeAddons.size
    val activeAddonSignature = remember(activeAddons) { activeAddons.joinToString(",") { it.id } }
    val hasAnimeCatalog = remember(allCatalogRefs) { allCatalogRefs.any { it.type.equals("anime", true) } }

    val trimmedQuery = query.trim()
    val isSearchMode = trimmedQuery.isNotEmpty()
    val isWaitingForMoreChars = isSearchMode && trimmedQuery.length == 1 && forcedShortQuery != trimmedQuery

    // Ordered catalog dropdown items for Browse mode (includes genre-required catalogs too, respects Settings!)
    val browseCatalogPills = remember(allCatalogRefs, prefs.catalogConfig, selectedType, selectedAddonId) {
        val eligible = allCatalogRefs.filter { ref ->
            (!ref.requiresExtra || ref.requiresGenreOnly) &&
                (selectedType == null || ref.type.equals(selectedType, true)) &&
                (selectedAddonId == null || ref.addonId == selectedAddonId)
        }
        CatalogOrganizer.sortAndFilter(eligible, prefs.catalogConfig, includeHidden = false)
    }
    val selectedCatalogRef = remember(browseCatalogPills, selectedCatalogKey, isSearchMode) {
        if (isSearchMode || selectedCatalogKey == null) null
        else browseCatalogPills.firstOrNull { it.key == selectedCatalogKey }
    }

    BackHandler(enabled = expandedGroup != ExpandedGroup.NONE || selectedCatalogRef != null) {
        if (expandedGroup != ExpandedGroup.NONE) {
            viewModel.collapseExpanded()
        } else if (selectedCatalogRef != null) {
            viewModel.setSelectedCatalogKey(null)
        }
    }

    // Keep filters valid & scope Genre dropdown accurately (guard against transient empty lists on return!)
    LaunchedEffect(activeAddons, selectedType, selectedCatalogRef) {
        if (activeAddons.isNotEmpty()) {
            if (selectedAddonId != null && activeAddons.none { it.id == selectedAddonId }) {
                viewModel.setSelectedAddonId(null, autoAdjust = true)
            }
            viewModel.refreshGenres(selectedType, selectedCatalogRef)
        }
    }
    LaunchedEffect(selectedCatalogRef) {
        if (selectedCatalogRef != null && selectedCatalogRef.requiresGenreOnly && selectedGenre == null) {
            selectedCatalogRef.genres.firstOrNull()?.let { viewModel.setSelectedGenre(it, autoAdjust = true) }
        }
    }
    LaunchedEffect(genres, selectedGenre, selectedCatalogRef) {
        if (selectedGenre != null && genres.isNotEmpty() && genres.none { it.equals(selectedGenre, ignoreCase = true) }) {
            val fallback = if (selectedCatalogRef?.requiresGenreOnly == true) genres.firstOrNull() else null
            viewModel.setSelectedGenre(fallback, autoAdjust = true)
        } else if (selectedGenre != null && selectedCatalogRef != null && !selectedCatalogRef.supportsGenre) {
            viewModel.setSelectedGenre(null, autoAdjust = true)
        }
    }
    LaunchedEffect(selectedCatalogKey, browseCatalogPills, allCatalogRefs) {
        if (allCatalogRefs.isNotEmpty() && selectedCatalogKey != null && browseCatalogPills.none { it.key == selectedCatalogKey }) {
            viewModel.setSelectedCatalogKey(null, autoAdjust = true)
        }
    }

    // Main fetch effect with 2-char guard + debounce for typing.
    // ViewModel deduplicates identical request signatures so returning from Details keeps results,
    // expanded "See All" grids, paginated rows, and scroll positions 100% intact!
    LaunchedEffect(
        trimmedQuery,
        selectedType,
        selectedGenre,
        selectedCatalogKey,
        activeAddonSignature,
        prefs.catalogConfig,
        retryTick,
        forcedShortQuery,
    ) {
        if (activeAddonCount <= 0) {
            if (hasLoadedOnce) viewModel.clear()
            return@LaunchedEffect
        }
        if (trimmedQuery.length == 1 && forcedShortQuery != trimmedQuery) {
            return@LaunchedEffect
        }
        val forceRefresh = retryTick != handledRetryTick
        handledRetryTick = retryTick
        if (!forceRefresh && trimmedQuery.isNotEmpty() && forcedShortQuery != trimmedQuery) {
            delay(220L)
        }
        viewModel.load(
            query = trimmedQuery,
            typeFilter = selectedType,
            genre = if (trimmedQuery.isEmpty()) selectedGenre else null,
            catalogConfig = prefs.catalogConfig,
            selectedCatalogRef = if (trimmedQuery.isEmpty()) selectedCatalogRef else null,
            addonSignature = activeAddonSignature,
            forceRefresh = forceRefresh,
        )
    }

    val openResult: (MediaItem) -> Unit = { item ->
        if (isSearchMode && prefs.recentSearchesEnabled) {
            viewModel.recordRecentSearch(trimmedQuery)
        }
        val type = item.routeMediaType()
        onOpenDetails(type, item.id, item.sourceId)
    }

    val visibleSections = remember(sections, selectedAddonId, expandedSectionId) {
        when {
            expandedSectionId != null -> sections.filter { it.id == expandedSectionId }
            selectedAddonId != null -> sections.filter { it.addonId == selectedAddonId }
            else -> sections
        }
    }

    val allUniqueItems = remember(visibleSections) {
        visibleSections.flatMap { it.items }.distinctBy { "${it.kind}_${it.id}" }
    }
    val allItemsAcrossAddons = remember(sections) {
        sections.flatMap { it.items }.distinctBy { "${it.kind}_${it.id}" }
    }

    val unifiedMovies = remember(allUniqueItems) {
        allUniqueItems.filter { it.kind == MediaKind.MOVIE }
    }
    val unifiedSeries = remember(allUniqueItems) {
        allUniqueItems.filter { it.kind == MediaKind.SERIES }
    }
    val unifiedAnime = remember(allUniqueItems) {
        allUniqueItems.filter { it.kind == MediaKind.ANIME }
    }
    val topResult = remember(allUniqueItems, trimmedQuery, isSearchMode) {
        if (!isSearchMode || allUniqueItems.isEmpty()) null
        else pickTopSearchResult(allUniqueItems, trimmedQuery)
    }

    val hasActiveFilters = selectedType != null || selectedGenre != null || selectedAddonId != null || selectedCatalogKey != null

    val clearFilters: () -> Unit = {
        viewModel.clearAllFilters()
    }

    val effectiveGridMode = when {
        expandedGroup != ExpandedGroup.NONE -> true
        selectedCatalogRef != null -> true
        !isSearchMode && prefs.discoverDefaultLayout == DiscoverLayoutMode.GRID -> true
        !isSearchMode && visibleSections.size == 1 -> true
        else -> false
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent)
            .statusBarsPadding()
            .padding(horizontal = layout.edgePadding),
    ) {
        Spacer(Modifier.height(14.dp))

        // === TOP HEADER (Title + Nuvio Mode Toggle) ===
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isSearchMode) "Search" else "Discover",
                    style = MaterialTheme.typography.displaySmall,
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (activeAddonCount > 0) {
                    if (isSearchMode) {
                        val isUnified = prefs.searchGroupingMode == SearchGroupingMode.UNIFIED
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(MythosColors.Mist)
                                .border(0.75.dp, MythosColors.HairlineSubtle, RoundedCornerShape(50))
                                .padding(3.dp),
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            SearchModePill(
                                label = "Unified",
                                selected = isUnified,
                                accent = tokens.accent,
                                onClick = {
                                    viewModel.collapseExpanded()
                                    viewModel.setSearchGroupingMode(SearchGroupingMode.UNIFIED)
                                },
                            )
                            SearchModePill(
                                label = "Addons",
                                selected = !isUnified,
                                accent = tokens.accent,
                                onClick = {
                                    viewModel.collapseExpanded()
                                    viewModel.setSearchGroupingMode(SearchGroupingMode.PER_ADDON)
                                },
                            )
                        }
                    } else {
                        val isGrid = prefs.discoverDefaultLayout == DiscoverLayoutMode.GRID
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(if (isGrid) tokens.accent.copy(alpha = 0.2f) else MythosColors.Mist)
                                .border(
                                    0.75.dp,
                                    if (isGrid) tokens.accent.copy(alpha = 0.55f) else MythosColors.HairlineSubtle,
                                    CircleShape,
                                )
                                .clickable {
                                    viewModel.collapseExpanded()
                                    viewModel.setDiscoverLayoutMode(
                                        if (isGrid) DiscoverLayoutMode.ROWS else DiscoverLayoutMode.GRID,
                                    )
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = if (isGrid) Icons.Rounded.ViewCarousel else Icons.Rounded.Layers,
                                contentDescription = if (isGrid) "Switch to Rows" else "Switch to Grid",
                                tint = if (isGrid) tokens.accent else Color.White,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        // === NUVIO SEARCH BAR (ImeAction.Search + Clear + Accent Glow) ===
        val searchBoxModifier = (if (layout.isMediumOrWider) Modifier.widthIn(max = 600.dp) else Modifier.fillMaxWidth())
            .focusRequester(searchFocusRequester)
            .then(
                if (isSearchMode) {
                    Modifier.border(1.dp, tokens.accent.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                } else {
                    Modifier
                },
            )
        MythosInputField(
            value = query,
            onValueChange = { next -> viewModel.updateQuery(next) },
            placeholder = "Search movies, series, anime across your addons…",
            shape = RoundedCornerShape(14.dp),
            leadingIcon = {
                Icon(
                    Icons.Rounded.Search,
                    contentDescription = null,
                    tint = if (isSearchMode) tokens.accent else MythosColors.TextMuted,
                    modifier = Modifier.size(20.dp),
                )
            },
            trailingIcon = if (query.isNotEmpty()) {
                {
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = "Clear search",
                        tint = MythosColors.TextSecondary,
                        modifier = Modifier
                            .size(19.dp)
                            .clip(CircleShape)
                            .clickable { viewModel.clearQuery() },
                    )
                }
            } else null,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(
                onSearch = {
                    keyboardController?.hide()
                    if (trimmedQuery.isNotEmpty() && forcedShortQuery != trimmedQuery) {
                        viewModel.setForcedShortQuery(trimmedQuery)
                    }
                },
            ),
            modifier = searchBoxModifier,
        )

        Spacer(Modifier.height(10.dp))

        // === RECENT SEARCHES (Nuvio behavior: shown when query blank & history non-empty) ===
        AnimatedVisibility(
            visible = !isSearchMode && prefs.recentSearchesEnabled && prefs.recentSearches.isNotEmpty() && activeAddonCount > 0,
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(Icons.Rounded.Timer, contentDescription = null, tint = MythosColors.TextMuted, modifier = Modifier.size(14.dp))
                        Text(
                            "RECENT SEARCHES",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp),
                            color = MythosColors.TextMuted,
                        )
                    }
                    Text(
                        "Clear",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = tokens.accent,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable { viewModel.clearRecentSearches() }
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
                val uniqueRecents = remember(prefs.recentSearches) { prefs.recentSearches.distinct() }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    items(uniqueRecents, key = { "recent_$it" }) { recent ->
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(MythosColors.Abyss)
                                .border(0.75.dp, MythosColors.HairlineSubtle, RoundedCornerShape(50))
                                .clickable {
                                    viewModel.selectRecentSearch(recent)
                                }
                                .padding(start = 11.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = recent,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Icon(
                                Icons.Rounded.Close,
                                contentDescription = "Remove $recent",
                                tint = MythosColors.TextMuted,
                                modifier = Modifier
                                    .size(14.dp)
                                    .clip(CircleShape)
                                    .clickable { viewModel.removeRecentSearch(recent) },
                            )
                        }
                    }
                }
            }
        }

        // === CLEAN NUVIO ENHANCED DROPDOWN SELECTORS (Select Type · Select Catalog · Select Genre) ===
        if (activeAddonCount > 0) {
            var showTypeMenu by remember { mutableStateOf(false) }
            var showCatalogMenu by remember { mutableStateOf(false) }
            var showGenreMenu by remember { mutableStateOf(false) }
            var showAddonMenu by remember { mutableStateOf(false) }

            val activeTypeLabel = when (selectedType) {
                "movie" -> "Movies"
                "series" -> "Series"
                "anime" -> "Anime"
                else -> "Type: All"
            }
            val activeCatalogLabel = selectedCatalogRef?.let {
                CatalogOrganizer.resolveTitle(it, prefs.catalogConfig)
            } ?: "Catalog: All"
            val activeGenreLabel = selectedGenre ?: "Genre: All"
            val activeAddonLabel = selectedAddonId?.let { id ->
                activeAddons.firstOrNull { it.id == id }?.name
            } ?: "Addon: All"

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // 1. Select Type
                item(key = "sel_type") {
                    Box {
                        DiscoverSelectDropdownPill(
                            label = activeTypeLabel,
                            active = selectedType != null,
                            accent = tokens.accent,
                            onClick = { showTypeMenu = true },
                        )
                        DropdownMenu(
                            expanded = showTypeMenu,
                            onDismissRequest = { showTypeMenu = false },
                            modifier = Modifier.background(Color(0xFF141824)),
                        ) {
                            buildList<Pair<String?, String>> {
                                add(null to "All Types")
                                add("movie" to "Movies")
                                add("series" to "Series")
                                if (hasAnimeCatalog || selectedType == "anime") add("anime" to "Anime")
                            }.forEach { (id, lbl) ->
                                val sel = selectedType == id
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            lbl,
                                            color = if (sel) tokens.accent else Color.White,
                                            fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal,
                                        )
                                    },
                                    trailingIcon = if (sel) {
                                        { Icon(Icons.Rounded.Check, contentDescription = null, tint = tokens.accent, modifier = Modifier.size(16.dp)) }
                                    } else null,
                                    onClick = {
                                        viewModel.setSelectedType(id)
                                        showTypeMenu = false
                                    },
                                )
                            }
                        }
                    }
                }

                // 2. Browse mode -> Select Catalog (Nuvio Enhanced!)
                if (!isSearchMode && browseCatalogPills.isNotEmpty()) {
                    item(key = "sel_catalog") {
                        Box {
                            DiscoverSelectDropdownPill(
                                label = activeCatalogLabel,
                                active = selectedCatalogKey != null,
                                accent = tokens.accent,
                                onClick = { showCatalogMenu = true },
                            )
                            DropdownMenu(
                                expanded = showCatalogMenu,
                                onDismissRequest = { showCatalogMenu = false },
                                modifier = Modifier.background(Color(0xFF141824)).widthIn(min = 210.dp, max = 300.dp),
                            ) {
                                val allSel = selectedCatalogKey == null
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            "All Catalogs",
                                            color = if (allSel) tokens.accent else Color.White,
                                            fontWeight = if (allSel) FontWeight.Bold else FontWeight.Normal,
                                        )
                                    },
                                    trailingIcon = if (allSel) {
                                        { Icon(Icons.Rounded.Check, contentDescription = null, tint = tokens.accent, modifier = Modifier.size(16.dp)) }
                                    } else null,
                                    onClick = {
                                        viewModel.setSelectedCatalogKey(null)
                                        showCatalogMenu = false
                                    },
                                )
                                browseCatalogPills.forEach { ref ->
                                    val sel = selectedCatalogKey == ref.key
                                    val title = CatalogOrganizer.resolveTitle(ref, prefs.catalogConfig)
                                    DropdownMenuItem(
                                        text = {
                                            Column {
                                                Text(
                                                    title,
                                                    color = if (sel) tokens.accent else Color.White,
                                                    fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                Text(
                                                    "${ref.addonName} · ${ref.type.uppercase()}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MythosColors.TextMuted,
                                                    maxLines = 1,
                                                )
                                            }
                                        },
                                        trailingIcon = if (sel) {
                                            { Icon(Icons.Rounded.Check, contentDescription = null, tint = tokens.accent, modifier = Modifier.size(16.dp)) }
                                        } else null,
                                        onClick = {
                                            viewModel.setSelectedCatalogKey(ref.key)
                                            showCatalogMenu = false
                                        },
                                    )
                                }
                            }
                        }
                    }
                }

                // 3. Browse mode -> Select Genre (Nuvio Enhanced!)
                if (!isSearchMode && genres.isNotEmpty()) {
                    item(key = "sel_genre") {
                        Box {
                            DiscoverSelectDropdownPill(
                                label = activeGenreLabel,
                                active = selectedGenre != null,
                                accent = tokens.accent,
                                onClick = { showGenreMenu = true },
                            )
                            DropdownMenu(
                                expanded = showGenreMenu,
                                onDismissRequest = { showGenreMenu = false },
                                modifier = Modifier.background(Color(0xFF141824)).widthIn(min = 180.dp, max = 260.dp),
                            ) {
                                val allSel = selectedGenre == null
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            "All Genres",
                                            color = if (allSel) tokens.accent else Color.White,
                                            fontWeight = if (allSel) FontWeight.Bold else FontWeight.Normal,
                                        )
                                    },
                                    trailingIcon = if (allSel) {
                                        { Icon(Icons.Rounded.Check, contentDescription = null, tint = tokens.accent, modifier = Modifier.size(16.dp)) }
                                    } else null,
                                    onClick = {
                                        viewModel.setSelectedGenre(null)
                                        showGenreMenu = false
                                    },
                                )
                                genres.forEach { g ->
                                    val sel = selectedGenre == g
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                g,
                                                color = if (sel) tokens.accent else Color.White,
                                                fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        },
                                        trailingIcon = if (sel) {
                                            { Icon(Icons.Rounded.Check, contentDescription = null, tint = tokens.accent, modifier = Modifier.size(16.dp)) }
                                        } else null,
                                        onClick = {
                                            viewModel.setSelectedGenre(g)
                                            showGenreMenu = false
                                        },
                                    )
                                }
                            }
                        }
                    }
                }

                // 4. Search mode -> Select Addon (keeps Search uncluttered!)
                if (isSearchMode && activeAddons.size > 1) {
                    item(key = "sel_addon") {
                        Box {
                            DiscoverSelectDropdownPill(
                                label = activeAddonLabel,
                                active = selectedAddonId != null,
                                accent = tokens.accent,
                                onClick = { showAddonMenu = true },
                            )
                            DropdownMenu(
                                expanded = showAddonMenu,
                                onDismissRequest = { showAddonMenu = false },
                                modifier = Modifier.background(Color(0xFF141824)).widthIn(min = 190.dp, max = 280.dp),
                            ) {
                                val allSel = selectedAddonId == null
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            "All Addons",
                                            color = if (allSel) tokens.accent else Color.White,
                                            fontWeight = if (allSel) FontWeight.Bold else FontWeight.Normal,
                                        )
                                    },
                                    trailingIcon = if (allSel) {
                                        { Icon(Icons.Rounded.Check, contentDescription = null, tint = tokens.accent, modifier = Modifier.size(16.dp)) }
                                    } else null,
                                    onClick = {
                                        viewModel.setSelectedAddonId(null)
                                        showAddonMenu = false
                                    },
                                )
                                activeAddons.forEach { addon ->
                                    val sel = selectedAddonId == addon.id
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                addon.name,
                                                color = if (sel) tokens.accent else Color.White,
                                                fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        },
                                        trailingIcon = if (sel) {
                                            { Icon(Icons.Rounded.Check, contentDescription = null, tint = tokens.accent, modifier = Modifier.size(16.dp)) }
                                        } else null,
                                        onClick = {
                                            viewModel.setSelectedAddonId(addon.id)
                                            showAddonMenu = false
                                        },
                                    )
                                }
                            }
                        }
                    }
                }

                if (hasActiveFilters) {
                    item(key = "clear_filters") {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(tokens.accent.copy(alpha = 0.14f))
                                .border(0.75.dp, tokens.accent.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                                .clickable(onClick = clearFilters)
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = null, tint = tokens.accent, modifier = Modifier.size(14.dp))
                            Text(
                                "Reset",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = tokens.accent,
                            )
                        }
                    }
                }
            }

            // Resilient error banner with count + Retry
            if (errors.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF341215).copy(alpha = 0.85f))
                        .border(0.75.dp, Color(0xFFFF6B6B).copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = Color(0xFFFF8A8A), modifier = Modifier.size(16.dp))
                    val moreSuffix = if (errors.size > 1) " (+${errors.size - 1} more)" else ""
                    Text(
                        text = "${errors.first()}$moreSuffix",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFFFFC2C2),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color.White.copy(alpha = 0.12f))
                            .clickable { retryTick++ }
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Retry", tint = Color.White, modifier = Modifier.size(12.dp))
                        Text("Retry", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold), color = Color.White)
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
        }

        // === CONTENT BODY ===
        when {
            activeAddonCount == 0 -> {
                Box(
                    Modifier.fillMaxSize().padding(bottom = layout.bottomContentPadding),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(CircleShape)
                                .background(MythosColors.Mist)
                                .border(0.75.dp, MythosColors.HairlineSubtle, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Rounded.Extension, contentDescription = null, tint = tokens.accent, modifier = Modifier.size(26.dp))
                        }
                        Text("No addons installed", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Install a Stremio addon with catalogs or search to discover movies and series here.",
                            style = MaterialTheme.typography.labelMedium,
                            color = MythosColors.TextMuted,
                        )
                        Button(
                            onClick = onOpenAddons,
                            colors = ButtonDefaults.buttonColors(containerColor = tokens.accent, contentColor = Color.White),
                            shape = RoundedCornerShape(10.dp),
                        ) {
                            Text("Open Addons")
                        }
                    }
                }
            }

            isWaitingForMoreChars -> {
                Box(
                    Modifier.fillMaxSize().padding(bottom = layout.bottomContentPadding),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    Column(
                        modifier = Modifier.padding(top = 48.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Rounded.Search, contentDescription = null, tint = MythosColors.TextMuted, modifier = Modifier.size(28.dp))
                        Text(
                            "Type at least 2 characters to auto-search",
                            style = MaterialTheme.typography.titleMedium,
                            color = MythosColors.TextSecondary,
                        )
                        Text(
                            "Or tap Search on your keyboard to search \"$trimmedQuery\" now.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MythosColors.TextMuted,
                        )
                        Button(
                            onClick = {
                                keyboardController?.hide()
                                viewModel.setForcedShortQuery(trimmedQuery)
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = MythosColors.Mist, contentColor = Color.White),
                            shape = RoundedCornerShape(8.dp),
                        ) {
                            Text("Search \"$trimmedQuery\"")
                        }
                    }
                }
            }

            loading -> {
                DiscoverLoadingSkeleton(modifier = Modifier.fillMaxSize())
            }

            visibleSections.isEmpty() -> {
                Box(
                    Modifier.fillMaxSize().padding(bottom = layout.bottomContentPadding),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        val addonMatchedElsewhere = selectedAddonId != null && allItemsAcrossAddons.isNotEmpty()
                        Text(
                            text = when {
                                addonMatchedElsewhere -> "No matches in selected addon"
                                isSearchMode -> "No results for \"$trimmedQuery\""
                                selectedCatalogRef != null -> "No items in ${CatalogOrganizer.resolveTitle(selectedCatalogRef, prefs.catalogConfig)}"
                                else -> "No catalog items match this filter"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                        )
                        Text(
                            text = when {
                                addonMatchedElsewhere -> "${allItemsAcrossAddons.size} titles matched in other installed addons."
                                isSearchMode -> "Try a shorter keyword, switch type to All, or check your installed search addons."
                                else -> "Try clearing the active genre, addon, or type filter."
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MythosColors.TextMuted,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (addonMatchedElsewhere) {
                                Button(
                                    onClick = { viewModel.setSelectedAddonId(null) },
                                    colors = ButtonDefaults.buttonColors(containerColor = tokens.accent, contentColor = Color.White),
                                    shape = RoundedCornerShape(8.dp),
                                ) {
                                    Text("Show all ${allItemsAcrossAddons.size} results")
                                }
                            } else if (hasActiveFilters) {
                                Button(
                                    onClick = clearFilters,
                                    colors = ButtonDefaults.buttonColors(containerColor = MythosColors.Mist, contentColor = Color.White),
                                    shape = RoundedCornerShape(8.dp),
                                ) {
                                    Text("Clear Filters")
                                }
                            }
                            if (errors.isNotEmpty()) {
                                Button(
                                    onClick = { retryTick++ },
                                    colors = ButtonDefaults.buttonColors(containerColor = tokens.accent, contentColor = Color.White),
                                    shape = RoundedCornerShape(8.dp),
                                ) {
                                    Text("Retry")
                                }
                            }
                        }
                    }
                }
            }

            // === GRID VIEW (Single Catalog / Expanded Section / See All / Grid Layout) ===
            effectiveGridMode -> {
                val gridItems = when (expandedGroup) {
                    ExpandedGroup.MOVIES -> unifiedMovies
                    ExpandedGroup.SERIES -> unifiedSeries
                    ExpandedGroup.ANIME -> unifiedAnime
                    ExpandedGroup.SECTION -> visibleSections.firstOrNull()?.items.orEmpty()
                    else -> allUniqueItems
                }
                val headerLabel = when {
                    expandedGroup == ExpandedGroup.MOVIES -> "Movies"
                    expandedGroup == ExpandedGroup.SERIES -> "Series"
                    expandedGroup == ExpandedGroup.ANIME -> "Anime"
                    expandedGroup == ExpandedGroup.SECTION -> visibleSections.firstOrNull()?.let { "${it.addonName} · ${it.catalogName}" } ?: "Catalog"
                    selectedCatalogRef != null -> CatalogOrganizer.resolveTitle(selectedCatalogRef, prefs.catalogConfig)
                    visibleSections.size == 1 -> "${visibleSections.first().addonName} · ${visibleSections.first().catalogName}"
                    else -> "All Titles"
                }
                val canGoBack = expandedGroup != ExpandedGroup.NONE || selectedCatalogRef != null
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (canGoBack) {
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(MythosColors.Mist)
                                    .border(0.75.dp, MythosColors.HairlineSubtle, CircleShape)
                                    .clickable {
                                        viewModel.collapseExpanded()
                                        if (selectedCatalogRef != null) viewModel.setSelectedCatalogKey(null)
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = Color.White, modifier = Modifier.size(16.dp))
                            }
                        }
                        Text(
                            text = headerLabel,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    val globalShape = prefs.extended.effectiveGlobalPosterShape(prefs.landscapeGrid)
                    val singleSectionShape = if (visibleSections.size == 1) visibleSections.first().posterShape else PosterShape.POSTER
                    val extShapeGlobal = prefs.extended.resolveCardShape(
                        declaredShape = singleSectionShape,
                        legacyLandscapeGrid = prefs.landscapeGrid,
                    )
                    val gridIsLandscape = extShapeGlobal == CollectionTileShape.WIDE
                    val gridIsSquare = extShapeGlobal == CollectionTileShape.SQUARE
                    val gridState = rememberLazyGridState(
                        initialFirstVisibleItemIndex = viewModel.gridScrollIndex,
                        initialFirstVisibleItemScrollOffset = viewModel.gridScrollOffset,
                    )
                    DisposableEffect(gridState) {
                        onDispose {
                            viewModel.gridScrollIndex = gridState.firstVisibleItemIndex
                            viewModel.gridScrollOffset = gridState.firstVisibleItemScrollOffset
                        }
                    }
                    val singlePagingSection = remember(expandedGroup, visibleSections) {
                        when {
                            expandedGroup == ExpandedGroup.SECTION || visibleSections.size == 1 -> visibleSections.firstOrNull()
                            else -> null
                        }
                    }
                    val gridIsLoadingMore = singlePagingSection != null && singlePagingSection.id in loadingMoreSectionIds
                    val gridCanLoadMore = singlePagingSection != null &&
                        singlePagingSection.id !in exhaustedSectionIds &&
                        singlePagingSection.items.size >= 10

                    LaunchedEffect(gridState, singlePagingSection?.id, gridCanLoadMore, gridItems.size) {
                        val sec = singlePagingSection ?: return@LaunchedEffect
                        if (!gridCanLoadMore) return@LaunchedEffect
                        snapshotFlow {
                            val info = gridState.layoutInfo
                            val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: -1
                            lastVisible to info.totalItemsCount
                        }.collect { (lastVisible, total) ->
                            if (total > 0 && lastVisible >= total - 8) {
                                viewModel.loadMoreSection(sec)
                            }
                        }
                    }

                    LazyVerticalGrid(
                        state = gridState,
                        columns = GridCells.Adaptive(
                            minSize = when {
                                gridIsLandscape -> layout.landscapeGridMinSize
                                gridIsSquare -> layout.posterGridMinSize
                                else -> layout.posterGridMinSize
                            },
                        ),
                        contentPadding = PaddingValues(bottom = layout.bottomContentPadding),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        itemsIndexed(gridItems, key = { idx, it -> "grid_${it.sourceId}_${it.kind}_${it.id}_$idx" }) { _, item ->
                            val resolvedItemShape = when (globalShape) {
                                app.mythos.core.model.GlobalPosterShapeMode.POSTER -> CollectionTileShape.POSTER
                                app.mythos.core.model.GlobalPosterShapeMode.SQUARE -> CollectionTileShape.SQUARE
                                app.mythos.core.model.GlobalPosterShapeMode.WIDE -> CollectionTileShape.WIDE
                                app.mythos.core.model.GlobalPosterShapeMode.AUTO -> when (item.posterShape) {
                                    PosterShape.LANDSCAPE -> CollectionTileShape.WIDE
                                    PosterShape.SQUARE -> CollectionTileShape.SQUARE
                                    PosterShape.POSTER -> if (gridIsLandscape) CollectionTileShape.WIDE else if (gridIsSquare) CollectionTileShape.SQUARE else CollectionTileShape.POSTER
                                }
                            }
                            val itemLandscape = resolvedItemShape == CollectionTileShape.WIDE
                            val itemSquare = resolvedItemShape == CollectionTileShape.SQUARE
                            val customImg = if (prefs.extended.customPosterOnSearch && prefs.extended.customPosterSourceUrl.isNotBlank()) {
                                NuvioCollectionCodec.resolveCustomPosterUrl(
                                    template = prefs.extended.customPosterSourceUrl,
                                    mediaId = item.id,
                                    imdbId = item.imdbId,
                                    kind = item.kind,
                                    isLandscape = itemLandscape,
                                    isSquare = itemSquare,
                                )
                            } else null
                            MythosPosterCard(
                                title = item.title,
                                imageUrl = customImg ?: if (itemLandscape) {
                                    item.backdropUrl?.takeIf { ArtworkPolicy.hasRealBackdrop(it, item.posterUrl) }
                                        ?: item.posterUrl
                                } else {
                                    item.posterUrl ?: item.backdropUrl
                                },
                                landscape = itemLandscape,
                                aspectRatioOverride = if (itemSquare) 1f else null,
                                rating = item.rating,
                                cornerRadiusDp = prefs.extended.posterCornerRadiusDp,
                                cardDepthEnabled = prefs.extended.cardDepthEnabled,
                                cardDepthEdge = prefs.extended.cardDepthEdge,
                                cardDepthSheen = prefs.extended.cardDepthSheen,
                                cardDepthCoverage = prefs.extended.cardDepthCoverage,
                                hideLabel = prefs.extended.posterHideLabels,
                                logoUrl = item.logoUrl,
                                showLogoOverlay = prefs.extended.landscapeBackdropWithLogo,
                                onClick = { openResult(item) },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        if (gridIsLoadingMore) {
                            item(
                                key = "grid_loading_more",
                                span = { GridItemSpan(maxLineSpan) },
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 18.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    CircularProgressIndicator(
                                        color = tokens.accent,
                                        strokeWidth = 2.5.dp,
                                        modifier = Modifier.size(20.dp),
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Text(
                                        "Loading more titles...",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MythosColors.TextSecondary,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // === NUVIO UNIFIED SEARCH VIEW (Top Result Hero + Movies Row + Series Row) ===
            isSearchMode && prefs.searchGroupingMode == SearchGroupingMode.UNIFIED -> {
                val unifiedShape = prefs.extended.effectivePosterShape(prefs.landscapeGrid)
                val unifiedIsLand = unifiedShape == CollectionTileShape.WIDE
                val cardWidth = when (unifiedShape) {
                    CollectionTileShape.WIDE -> layout.landscapeCardWidth
                    CollectionTileShape.SQUARE -> layout.posterWidth * 1.12f
                    CollectionTileShape.POSTER -> layout.posterWidth
                }
                val unifiedListState = rememberLazyListState(
                    initialFirstVisibleItemIndex = viewModel.unifiedScrollIndex,
                    initialFirstVisibleItemScrollOffset = viewModel.unifiedScrollOffset,
                )
                DisposableEffect(unifiedListState) {
                    onDispose {
                        viewModel.unifiedScrollIndex = unifiedListState.firstVisibleItemIndex
                        viewModel.unifiedScrollOffset = unifiedListState.firstVisibleItemScrollOffset
                    }
                }
                LazyColumn(
                    state = unifiedListState,
                    contentPadding = PaddingValues(bottom = layout.bottomContentPadding),
                    verticalArrangement = Arrangement.spacedBy(22.dp),
                ) {
                    topResult?.let { hero ->
                        item(key = "top_result_${hero.id}") {
                            TopResultHeroCard(
                                item = hero,
                                accent = tokens.accent,
                                onClick = { openResult(hero) },
                                modifier = if (layout.isMediumOrWider) Modifier.widthIn(max = 680.dp) else Modifier.fillMaxWidth(),
                            )
                        }
                    }
                    if (unifiedMovies.isNotEmpty()) {
                        item(key = "unified_movies_row") {
                            UnifiedMediaRow(
                                rowKey = "unified_movies",
                                title = "Movies",
                                items = unifiedMovies,
                                landscape = unifiedIsLand,
                                legacyLandscapeGrid = prefs.landscapeGrid,
                                cardWidth = cardWidth,
                                accent = tokens.accent,
                                ext = prefs.extended,
                                viewModel = viewModel,
                                onSeeAll = { viewModel.setExpanded(ExpandedGroup.MOVIES) },
                                onOpenItem = openResult,
                            )
                        }
                    }
                    if (unifiedSeries.isNotEmpty()) {
                        item(key = "unified_series_row") {
                            UnifiedMediaRow(
                                rowKey = "unified_series",
                                title = "Series",
                                items = unifiedSeries,
                                landscape = unifiedIsLand,
                                legacyLandscapeGrid = prefs.landscapeGrid,
                                cardWidth = cardWidth,
                                accent = tokens.accent,
                                ext = prefs.extended,
                                viewModel = viewModel,
                                onSeeAll = { viewModel.setExpanded(ExpandedGroup.SERIES) },
                                onOpenItem = openResult,
                            )
                        }
                    }
                    if (unifiedAnime.isNotEmpty()) {
                        item(key = "unified_anime_row") {
                            UnifiedMediaRow(
                                rowKey = "unified_anime",
                                title = "Anime",
                                items = unifiedAnime,
                                landscape = unifiedIsLand,
                                legacyLandscapeGrid = prefs.landscapeGrid,
                                cardWidth = cardWidth,
                                accent = tokens.accent,
                                ext = prefs.extended,
                                viewModel = viewModel,
                                onSeeAll = { viewModel.setExpanded(ExpandedGroup.ANIME) },
                                onOpenItem = openResult,
                            )
                        }
                    }
                }
            }

            // === PER-ADDON / BROWSE ROWS VIEW (Strictly grouped per Addon + Catalog) ===
            else -> {
                val browseShape = prefs.extended.effectivePosterShape(prefs.landscapeGrid)
                val cardWidth = when (browseShape) {
                    CollectionTileShape.WIDE -> layout.landscapeCardWidth
                    CollectionTileShape.SQUARE -> layout.posterWidth * 1.12f
                    CollectionTileShape.POSTER -> layout.posterWidth
                }
                val browseListState = rememberLazyListState(
                    initialFirstVisibleItemIndex = viewModel.browseScrollIndex,
                    initialFirstVisibleItemScrollOffset = viewModel.browseScrollOffset,
                )
                DisposableEffect(browseListState) {
                    onDispose {
                        viewModel.browseScrollIndex = browseListState.firstVisibleItemIndex
                        viewModel.browseScrollOffset = browseListState.firstVisibleItemScrollOffset
                    }
                }
                LazyColumn(
                    state = browseListState,
                    contentPadding = PaddingValues(bottom = layout.bottomContentPadding),
                    verticalArrangement = Arrangement.spacedBy(22.dp),
                ) {
                    itemsIndexed(visibleSections, key = { sIdx, s -> "sec_${s.id}_$sIdx" }) { _, section ->
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    NetflixBadge(
                                        label = section.addonName,
                                        backgroundColor = tokens.accent.copy(alpha = 0.20f),
                                        borderColor = tokens.accent.copy(alpha = 0.45f),
                                    )
                                    Text(
                                        text = section.catalogName,
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = section.mediaType.uppercase(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MythosColors.TextMuted,
                                    )
                                }
                                Text(
                                    text = "See All",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = tokens.accent,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .clickable {
                                            viewModel.setExpanded(ExpandedGroup.SECTION, section.id)
                                        }
                                        .padding(horizontal = 8.dp, vertical = 4.dp),
                                )
                            }
                            Spacer(Modifier.height(10.dp))
                            val savedRowScroll = remember(section.id) { viewModel.getRowScroll(section.id) }
                            val rowState = rememberLazyListState(
                                initialFirstVisibleItemIndex = savedRowScroll.first,
                                initialFirstVisibleItemScrollOffset = savedRowScroll.second,
                            )
                            DisposableEffect(rowState, section.id) {
                                onDispose {
                                    viewModel.saveRowScroll(
                                        section.id,
                                        rowState.firstVisibleItemIndex,
                                        rowState.firstVisibleItemScrollOffset,
                                    )
                                }
                            }
                            val rowLoadingMore = section.id in loadingMoreSectionIds
                            val rowCanLoadMore = section.id !in exhaustedSectionIds && section.items.size >= 10
                            LaunchedEffect(rowState, section.id, rowCanLoadMore, section.items.size) {
                                if (!rowCanLoadMore) return@LaunchedEffect
                                snapshotFlow {
                                    val info = rowState.layoutInfo
                                    val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: -1
                                    lastVisible to info.totalItemsCount
                                }.collect { (lastVisible, total) ->
                                    if (total > 0 && lastVisible >= total - 5) {
                                        viewModel.loadMoreSection(section)
                                    }
                                }
                            }
                            LazyRow(
                                state = rowState,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                itemsIndexed(section.items, key = { idx, it -> "${section.id}_${it.id}_$idx" }) { _, item ->
                                    val secShape = prefs.extended.resolveCardShape(
                                        declaredShape = if (item.posterShape != PosterShape.POSTER) item.posterShape else section.posterShape,
                                        legacyLandscapeGrid = prefs.landscapeGrid,
                                    )
                                    val secLandscape = secShape == CollectionTileShape.WIDE
                                    val secSquare = secShape == CollectionTileShape.SQUARE
                                    val customImg = if (prefs.extended.customPosterOnSearch && prefs.extended.customPosterSourceUrl.isNotBlank()) {
                                        NuvioCollectionCodec.resolveCustomPosterUrl(
                                            template = prefs.extended.customPosterSourceUrl,
                                            mediaId = item.id,
                                            imdbId = item.imdbId,
                                            kind = item.kind,
                                            isLandscape = secLandscape,
                                            isSquare = secSquare,
                                        )
                                    } else null
                                    val itemWidth = when {
                                        secLandscape -> layout.landscapeCardWidth
                                        secSquare -> (layout.posterWidth * 1.12f)
                                        else -> layout.posterWidth
                                    }
                                    MythosPosterCard(
                                        title = item.title,
                                        imageUrl = customImg ?: if (secLandscape) {
                                            item.backdropUrl?.takeIf { ArtworkPolicy.hasRealBackdrop(it, item.posterUrl) }
                                                ?: item.posterUrl
                                        } else {
                                            item.posterUrl ?: item.backdropUrl
                                        },
                                        landscape = secLandscape,
                                        aspectRatioOverride = if (secSquare) 1f else null,
                                        rating = item.rating,
                                        cornerRadiusDp = prefs.extended.posterCornerRadiusDp,
                                        cardDepthEnabled = prefs.extended.cardDepthEnabled,
                                        cardDepthEdge = prefs.extended.cardDepthEdge,
                                        cardDepthSheen = prefs.extended.cardDepthSheen,
                                        cardDepthCoverage = prefs.extended.cardDepthCoverage,
                                        hideLabel = prefs.extended.posterHideLabels,
                                        logoUrl = item.logoUrl,
                                        showLogoOverlay = prefs.extended.landscapeBackdropWithLogo,
                                        onClick = { openResult(item) },
                                        modifier = Modifier.width(itemWidth),
                                    )
                                }
                                if (rowLoadingMore) {
                                    item(key = "${section.id}_loading_more") {
                                        val spinnerShape = prefs.extended.resolveCardShape(
                                            declaredShape = section.posterShape,
                                            legacyLandscapeGrid = prefs.landscapeGrid,
                                        )
                                        val rowIsLandscape = spinnerShape == CollectionTileShape.WIDE
                                        val rowIsSquare = spinnerShape == CollectionTileShape.SQUARE
                                        val spinnerHeight = when {
                                            rowIsLandscape -> layout.landscapeCardWidth * (9f / 16f)
                                            rowIsSquare -> layout.posterWidth * 1.12f
                                            else -> layout.posterWidth * 1.5f
                                        }
                                        Box(
                                            modifier = Modifier
                                                .width(64.dp)
                                                .height(spinnerHeight),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            CircularProgressIndicator(
                                                color = tokens.accent,
                                                strokeWidth = 2.5.dp,
                                                modifier = Modifier.size(22.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun pickTopSearchResult(items: List<MediaItem>, query: String): MediaItem {
    val q = query.trim().lowercase()
    return items.maxByOrNull { item ->
        val t = item.title.trim().lowercase()
        var score = 0f
        if (t == q) score += 100f
        else if (t.startsWith(q)) score += 60f
        else if (t.contains(q)) score += 30f
        if (ArtworkPolicy.hasRealBackdrop(item.backdropUrl, item.posterUrl)) score += 20f
        if (!item.posterUrl.isNullOrBlank()) score += 10f
        if (item.overview.isNotBlank()) score += 5f
        score += item.rating.coerceIn(0f, 10f) * 2f
        score
    } ?: items.first()
}

@Composable
private fun TopResultHeroCard(
    item: MediaItem,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(18.dp)
    val runtime = item.runtimeMinutes
    val metaLine = buildList {
        if (item.year > 1900) add(item.year.toString())
        add(
            when (item.kind) {
                MediaKind.ANIME -> "Anime"
                MediaKind.SERIES -> "Series"
                else -> "Movie"
            },
        )
        if (runtime != null && runtime > 0) add("${runtime}m")
        if (item.sourceName.isNotBlank()) add(item.sourceName)
    }.joinToString(" · ")

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = "TOP RESULT",
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp),
            color = accent,
        )
        Box(
            modifier = modifier
                .aspectRatio(16f / 9f)
                .netflixPress(onClick = onClick)
                .clip(shape)
                .background(MythosColors.Abyss)
                .border(0.75.dp, MythosColors.HairlineStrong, shape),
        ) {
            PortraitSafeLandscapeArtwork(
                landscapeUrl = item.backdropUrl?.takeIf { ArtworkPolicy.hasRealBackdrop(it, item.posterUrl) },
                fallbackBackdropUrl = null,
                fallbackPosterUrl = item.posterUrl,
                contentDescription = item.title,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.0f to Color.Transparent,
                            0.55f to Color.Black.copy(alpha = 0.16f),
                            1.0f to Color.Black.copy(alpha = 0.66f),
                        ),
                    ),
            )
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Black),
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (metaLine.isNotBlank()) {
                    Text(
                        text = metaLine,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                        color = MythosColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (item.overview.isNotBlank()) {
                    Text(
                        text = item.overview,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.80f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.height(3.dp))
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color.White)
                        .clickable(onClick = onClick)
                        .padding(horizontal = 14.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Color.Black, modifier = Modifier.size(17.dp))
                    Text(
                        text = "Open Details",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = Color.Black,
                    )
                }
            }
        }
    }
}

@Composable
private fun UnifiedMediaRow(
    rowKey: String,
    title: String,
    items: List<MediaItem>,
    landscape: Boolean,
    legacyLandscapeGrid: Boolean = false,
    cardWidth: androidx.compose.ui.unit.Dp,
    accent: Color,
    ext: NuvioExtendedSettings,
    viewModel: DiscoverViewModel,
    onSeeAll: () -> Unit,
    onOpenItem: (MediaItem) -> Unit,
) {
    val savedRowScroll = remember(rowKey) { viewModel.getRowScroll(rowKey) }
    val rowState = rememberLazyListState(
        initialFirstVisibleItemIndex = savedRowScroll.first,
        initialFirstVisibleItemScrollOffset = savedRowScroll.second,
    )
    DisposableEffect(rowState, rowKey) {
        onDispose {
            viewModel.saveRowScroll(
                rowKey,
                rowState.firstVisibleItemIndex,
                rowState.firstVisibleItemScrollOffset,
            )
        }
    }
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = Color.White,
            )
            Text(
                text = "See All",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = accent,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(onClick = onSeeAll)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
        Spacer(Modifier.height(10.dp))
        LazyRow(state = rowState, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            itemsIndexed(items, key = { idx, it -> "${title}_${it.id}_$idx" }) { _, item ->
                val itemShape = ext.resolveCardShape(
                    declaredShape = item.posterShape,
                    legacyLandscapeGrid = legacyLandscapeGrid,
                )
                val itemLandscape = landscape || itemShape == CollectionTileShape.WIDE
                val itemSquare = !itemLandscape && itemShape == CollectionTileShape.SQUARE
                val customImg = if (ext.customPosterOnSearch && ext.customPosterSourceUrl.isNotBlank()) {
                    NuvioCollectionCodec.resolveCustomPosterUrl(
                        template = ext.customPosterSourceUrl,
                        mediaId = item.id,
                        imdbId = item.imdbId,
                        kind = item.kind,
                        isLandscape = itemLandscape,
                        isSquare = itemSquare,
                    )
                } else null
                MythosPosterCard(
                    title = item.title,
                    imageUrl = customImg ?: if (itemLandscape) {
                        item.backdropUrl?.takeIf { ArtworkPolicy.hasRealBackdrop(it, item.posterUrl) }
                            ?: item.posterUrl
                    } else {
                        item.posterUrl ?: item.backdropUrl
                    },
                    landscape = itemLandscape,
                    aspectRatioOverride = if (itemSquare) 1f else null,
                    rating = item.rating,
                    onClick = { onOpenItem(item) },
                    modifier = Modifier.width(
                        when {
                            itemLandscape && !landscape -> cardWidth * 1.65f
                            itemSquare && !landscape -> cardWidth * 1.12f
                            else -> cardWidth
                        },
                    ),
                    cornerRadiusDp = ext.posterCornerRadiusDp,
                    cardDepthEnabled = ext.cardDepthEnabled,
                    cardDepthEdge = ext.cardDepthEdge,
                    cardDepthSheen = ext.cardDepthSheen,
                    cardDepthCoverage = ext.cardDepthCoverage,
                    hideLabel = ext.posterHideLabels,
                    logoUrl = item.logoUrl,
                    showLogoOverlay = ext.landscapeBackdropWithLogo,
                )
            }
        }
    }
}

@Composable
private fun DiscoverSelectDropdownPill(
    label: String,
    active: Boolean,
    accent: Color,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (active) accent.copy(alpha = 0.22f) else MythosColors.Mist)
            .border(
                width = 0.75.dp,
                color = if (active) accent.copy(alpha = 0.65f) else MythosColors.HairlineSubtle,
                shape = RoundedCornerShape(10.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold),
            color = if (active) Color.White else MythosColors.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 140.dp),
        )
        Icon(
            imageVector = Icons.Rounded.KeyboardArrowDown,
            contentDescription = null,
            tint = if (active) accent else MythosColors.TextSecondary,
            modifier = Modifier.size(16.dp),
        )
    }
}

@Composable
private fun SearchModePill(
    label: String,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit,
) {
    Text(
        text = label,
        style = MaterialTheme.typography.labelSmall.copy(fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium),
        color = if (selected) Color.White else MythosColors.TextSecondary,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) accent else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 4.dp),
    )
}
