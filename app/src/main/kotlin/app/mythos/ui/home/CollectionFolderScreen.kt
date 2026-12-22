package app.mythos.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.mythos.core.designsystem.components.MythosPosterCard
import app.mythos.core.designsystem.theme.LocalMythosLayout
import app.mythos.core.designsystem.theme.LocalMythosTokens
import app.mythos.core.designsystem.theme.MythosColors
import app.mythos.core.model.CatalogRef
import app.mythos.core.model.CollectionTmdbSourceType
import app.mythos.core.model.CollectionViewMode
import app.mythos.core.model.MediaItem
import app.mythos.core.model.MythosAppPreferences
import app.mythos.core.model.MythosCollectionAddonSource
import app.mythos.core.model.MythosCollectionFolder
import app.mythos.core.model.MythosCollectionSpec
import app.mythos.core.model.MythosCollectionTmdbSource
import app.mythos.core.model.NuvioCollectionCodec
import app.mythos.core.model.NuvioCollectionCodec.toNuvioName
import app.mythos.core.preferences.MythosPreferences
import app.mythos.core.sources.remote.TmdbClient
import app.mythos.data.InstalledAddonRepository
import app.mythos.data.LibraryRepository
import coil.compose.AsyncImage
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Calendar
import javax.inject.Inject

private const val ALL_TAB_KEY = "__all__"

sealed interface FolderSourceDescriptor {
    val tabKey: String
    val label: String

    data class Addon(
        override val tabKey: String,
        override val label: String,
        val ref: CatalogRef,
        val genre: String?,
    ) : FolderSourceDescriptor

    data class Tmdb(
        override val tabKey: String,
        override val label: String,
        val source: MythosCollectionTmdbSource,
    ) : FolderSourceDescriptor
}

data class FolderSourceSection(
    val key: String,
    val title: String,
    val items: List<MediaItem> = emptyList(),
    val isLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
    val errorMessage: String? = null,
    val nextPage: Int? = null,
    val nextSkip: Int? = null,
    val descriptor: FolderSourceDescriptor? = null,
) {
    val canLoadMore: Boolean get() = nextPage != null || nextSkip != null
}

data class CollectionFolderUiState(
    val collection: MythosCollectionSpec? = null,
    val folder: MythosCollectionFolder? = null,
    val sections: List<FolderSourceSection> = emptyList(),
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
)

@HiltViewModel
class CollectionFolderViewModel @Inject constructor(
    private val prefs: MythosPreferences,
    private val addonRepo: InstalledAddonRepository,
    private val tmdbClient: TmdbClient,
    libraryRepo: LibraryRepository,
) : ViewModel() {

    val preferences: StateFlow<MythosAppPreferences> = prefs.preferences
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MythosAppPreferences())

    val libraryIds: StateFlow<Set<String>> = libraryRepo.library
        .map { entries -> entries.map { it.mediaId }.toSet() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    private val _uiState = MutableStateFlow(CollectionFolderUiState())
    val uiState: StateFlow<CollectionFolderUiState> = _uiState.asStateFlow()

    private var loadedPair: Pair<String, String>? = null

    fun load(collectionId: String, folderId: String, force: Boolean = false) {
        if (!force && loadedPair == (collectionId to folderId) && !_uiState.value.isLoading) return
        loadedPair = collectionId to folderId
        viewModelScope.launch {
            val currentPrefs = prefs.preferences.first()
            val col = currentPrefs.extended.collections.firstOrNull { it.id == collectionId }
            val folder = col?.folders?.firstOrNull { it.id == folderId }
            if (col == null || folder == null) {
                _uiState.value = CollectionFolderUiState(
                    collection = col,
                    folder = null,
                    isLoading = false,
                    errorMessage = "This collection folder no longer exists.",
                )
                return@launch
            }

            _uiState.value = CollectionFolderUiState(collection = col, folder = folder, isLoading = true)
            val allRefs = runCatching { addonRepo.getAllCatalogRefs() }.getOrDefault(emptyList())
            val apiKey = currentPrefs.tmdbApiKey.trim()
            val hideUnreleased = currentPrefs.extended.hideUnreleasedContent
            val currentYear = Calendar.getInstance().get(Calendar.YEAR)

            val addonSources = folder.resolvedAddonSources()
            val tmdbSources = folder.tmdbSources

            if (addonSources.isEmpty() && tmdbSources.isEmpty()) {
                _uiState.value = CollectionFolderUiState(
                    collection = col,
                    folder = folder,
                    sections = emptyList(),
                    isLoading = false,
                    errorMessage = "No sources added to this folder yet. Edit the folder in Settings > Collections.",
                )
                return@launch
            }

            val loadedSections = coroutineScope {
                val addonJobs = addonSources.mapIndexed { idx, src ->
                    async {
                        loadAddonSection(idx, src, allRefs, currentPrefs.extended.showCatalogType, hideUnreleased, currentYear)
                    }
                }
                val tmdbJobs = tmdbSources.mapIndexed { idx, src ->
                    async {
                        loadTmdbSection(idx, src, apiKey, hideUnreleased)
                    }
                }
                addonJobs.awaitAll() + tmdbJobs.awaitAll()
            }

            _uiState.value = CollectionFolderUiState(
                collection = col,
                folder = folder,
                sections = loadedSections,
                isLoading = false,
            )
        }
    }

    fun loadMore(sectionKey: String) {
        val current = _uiState.value
        val target = current.sections.firstOrNull { it.key == sectionKey } ?: return
        if (target.isLoadingMore || !target.canLoadMore) return
        val descriptor = target.descriptor ?: return

        _uiState.value = current.copy(
            sections = current.sections.map {
                if (it.key == sectionKey) it.copy(isLoadingMore = true) else it
            },
        )

        viewModelScope.launch {
            val currentPrefs = prefs.preferences.first()
            val hideUnreleased = currentPrefs.extended.hideUnreleasedContent
            val currentYear = Calendar.getInstance().get(Calendar.YEAR)
            val updated: FolderSourceSection = when (descriptor) {
                is FolderSourceDescriptor.Addon -> {
                    val skip = target.nextSkip ?: return@launch
                    val res = addonRepo.fetchCatalogPage(
                        addonId = descriptor.ref.addonId,
                        type = descriptor.ref.type,
                        catalogId = descriptor.ref.catalogId,
                        skip = skip,
                        genre = descriptor.genre,
                    )
                    val newItems = res.getOrDefault(emptyList()).filter { item ->
                        !hideUnreleased || item.year <= 0 || item.year <= currentYear
                    }
                    val merged = (target.items + newItems).distinctBy { "${it.kind.name}:${it.id}" }
                    target.copy(
                        items = merged,
                        isLoadingMore = false,
                        nextSkip = if (newItems.size >= 15) skip + newItems.size else null,
                        errorMessage = res.exceptionOrNull()?.message,
                    )
                }

                is FolderSourceDescriptor.Tmdb -> {
                    val page = target.nextPage ?: return@launch
                    val res = tmdbClient.fetchCollectionSourcePage(
                        source = descriptor.source,
                        apiKey = currentPrefs.tmdbApiKey.trim(),
                        page = page,
                        hideUnreleased = hideUnreleased,
                    )
                    val merged = (target.items + res.items).distinctBy { "${it.kind.name}:${it.id}" }
                    target.copy(
                        items = merged,
                        isLoadingMore = false,
                        nextPage = res.nextPage,
                        errorMessage = res.errorMessage,
                    )
                }
            }
            _uiState.value = _uiState.value.copy(
                sections = _uiState.value.sections.map { if (it.key == sectionKey) updated else it },
            )
        }
    }

    private suspend fun loadAddonSection(
        index: Int,
        source: MythosCollectionAddonSource,
        allRefs: List<CatalogRef>,
        showCatalogType: Boolean,
        hideUnreleased: Boolean,
        currentYear: Int,
    ): FolderSourceSection {
        val key = "addon_${index}_${source.key}"
        val ref = NuvioCollectionCodec.matchCatalogRef(source, allRefs)
        if (ref == null) {
            val label = source.catalogId.ifBlank { "Catalog ${index + 1}" }
            return FolderSourceSection(
                key = key,
                title = label,
                errorMessage = "Addon catalog \"${source.addonId} / ${source.catalogId}\" is not installed or enabled.",
            )
        }
        val effectiveGenre = source.genre?.takeIf { it.isNotBlank() } ?: ref.defaultGenre
        val typeSuffix = if (showCatalogType && ref.type.isNotBlank()) " · ${ref.type.replaceFirstChar { it.uppercase() }}" else ""
        val genreSuffix = if (!effectiveGenre.isNullOrBlank()) " · $effectiveGenre" else ""
        val title = "${ref.originalName.ifBlank { ref.catalogId }}$genreSuffix$typeSuffix"
        val res = try {
            addonRepo.fetchCatalogPage(
                addonId = ref.addonId,
                type = ref.type,
                catalogId = ref.catalogId,
                skip = 0,
                genre = effectiveGenre,
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Result.failure(t)
        }
        val items = res.getOrDefault(emptyList()).filter { item ->
            !hideUnreleased || item.year <= 0 || item.year <= currentYear
        }
        return FolderSourceSection(
            key = key,
            title = title,
            items = items,
            errorMessage = res.exceptionOrNull()?.message ?: if (items.isEmpty()) "No items returned by ${ref.addonName}." else null,
            nextSkip = if (items.size >= 15) items.size else null,
            descriptor = FolderSourceDescriptor.Addon(key, title, ref, effectiveGenre),
        )
    }

    private suspend fun loadTmdbSection(
        index: Int,
        source: MythosCollectionTmdbSource,
        apiKey: String,
        hideUnreleased: Boolean,
    ): FolderSourceSection {
        val key = "tmdb_${index}_${source.id}"
        val fallbackTitle = source.title.ifBlank {
            val suffix = source.value.takeIf { it.isNotBlank() }?.let { " #$it" } ?: ""
            "${source.type.label}$suffix"
        }
        val page = try {
            tmdbClient.fetchCollectionSourcePage(
                source = source,
                apiKey = apiKey,
                page = 1,
                hideUnreleased = hideUnreleased,
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            TmdbClient.TmdbCollectionSourcePage(errorMessage = t.message ?: "TMDB error (${source.type.toNuvioName()})")
        }
        val resolvedTitle = source.title.ifBlank { page.resolvedTitle.orEmpty() }.ifBlank { fallbackTitle }
        return FolderSourceSection(
            key = key,
            title = resolvedTitle,
            items = page.items,
            nextPage = page.nextPage,
            errorMessage = page.errorMessage ?: if (page.items.isEmpty() && source.type != CollectionTmdbSourceType.CUSTOM) "No items returned." else null,
            descriptor = FolderSourceDescriptor.Tmdb(key, resolvedTitle, source),
        )
    }
}

@Composable
fun CollectionFolderScreen(
    collectionId: String,
    folderId: String,
    onBack: () -> Unit,
    onOpenMedia: (MediaItem) -> Unit,
    viewModel: CollectionFolderViewModel = hiltViewModel(),
) {
    val ui by viewModel.uiState.collectAsStateWithLifecycle()
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val libraryIds by viewModel.libraryIds.collectAsStateWithLifecycle()
    val tokens = LocalMythosTokens.current
    val layout = LocalMythosLayout.current
    val ext = prefs.extended
    val accent = tokens.accent

    LaunchedEffect(collectionId, folderId) {
        viewModel.load(collectionId, folderId)
    }

    val col = ui.collection
    val folder = ui.folder
    val viewMode = col?.viewMode ?: CollectionViewMode.TABS
    val showAllTab = (col?.showAllTab ?: true) && ui.sections.size > 1
    var selectedTab by remember(collectionId, folderId) { mutableIntStateOf(0) }
    val useLandscape = when (viewMode) {
        CollectionViewMode.FOLLOW_LAYOUT -> prefs.landscapeGrid || ext.posterLandscapeEnabled
        else -> ext.posterLandscapeEnabled
    }

    val heroUrl = folder?.heroBackdropUrl?.takeIf { it.isNotBlank() }
        ?: folder?.coverImageUrl?.takeIf { it.isNotBlank() }
        ?: col?.backdropImageUrl?.takeIf { it.isNotBlank() }
        ?: ui.sections.firstNotNullOfOrNull { s -> s.items.firstOrNull()?.backdropUrl?.takeIf { it.isNotBlank() } }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(tokens.baseColor),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Nuvio-style header banner
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (!heroUrl.isNullOrBlank()) 176.dp else 104.dp)
                    .background(tokens.surfaceColor),
            ) {
                if (!heroUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = heroUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        Color.Black.copy(alpha = 0.45f),
                                        Color.Black.copy(alpha = 0.35f),
                                        tokens.baseColor,
                                    ),
                                ),
                            ),
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.42f)),
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = Color.White)
                    }
                    Spacer(Modifier.weight(1f))
                    IconButton(
                        onClick = { viewModel.load(collectionId, folderId, force = true) },
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.42f)),
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Refresh", tint = Color.White)
                    }
                }

                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(horizontal = layout.edgePadding, vertical = 12.dp),
                ) {
                    val colTitle = col?.name.orEmpty()
                    if (colTitle.isNotBlank()) {
                        Text(
                            text = colTitle.uppercase(),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = accent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    val emojiPrefix = folder?.coverEmoji?.takeIf { it.isNotBlank() }?.let { "$it " }.orEmpty()
                    Text(
                        text = "$emojiPrefix${folder?.name.orEmpty().ifBlank { "Folder" }}",
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            when {
                ui.isLoading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = accent)
                    }
                }

                ui.errorMessage != null && ui.sections.isEmpty() -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(layout.edgePadding),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = MythosColors.TextMuted, modifier = Modifier.size(36.dp))
                            Text(ui.errorMessage.orEmpty(), style = MaterialTheme.typography.bodyMedium, color = MythosColors.TextSecondary)
                        }
                    }
                }

                viewMode == CollectionViewMode.ROWS && ui.sections.size > 1 -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize().navigationBarsPadding(),
                        contentPadding = PaddingValues(vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(18.dp),
                    ) {
                        items(ui.sections, key = { it.key }) { section ->
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = layout.edgePadding),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = section.title,
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Text(
                                        text = "${section.items.size}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MythosColors.TextMuted,
                                    )
                                }
                                if (section.items.isEmpty()) {
                                    Text(
                                        text = section.errorMessage ?: "Empty source.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MythosColors.TextMuted,
                                        modifier = Modifier.padding(horizontal = layout.edgePadding),
                                    )
                                } else {
                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = layout.edgePadding),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        items(section.items, key = { "${section.key}_${it.kind.name}_${it.id}" }) { item ->
                                            val cardImg = if (useLandscape) item.backdropUrl ?: item.posterUrl else item.posterUrl ?: item.backdropUrl
                                            MythosPosterCard(
                                                title = item.title,
                                                imageUrl = cardImg,
                                                landscape = useLandscape,
                                                rating = item.rating,
                                                onClick = { onOpenMedia(item) },
                                                modifier = Modifier.width(if (useLandscape) (ext.posterWidthDp * 1.45f).dp else ext.posterWidthDp.dp),
                                                cornerRadiusDp = ext.posterCornerRadiusDp,
                                                cardDepthEnabled = ext.cardDepthEnabled,
                                                cardDepthEdge = ext.cardDepthEdge,
                                                cardDepthSheen = ext.cardDepthSheen,
                                                cardDepthCoverage = ext.cardDepthCoverage,
                                                inLibraryBadge = ext.posterShowInLibraryBadge && item.id in libraryIds,
                                                hideLabel = ext.posterHideLabels,
                                            )
                                        }
                                        if (section.canLoadMore) {
                                            item(key = "${section.key}_more") {
                                                Box(
                                                    modifier = Modifier
                                                        .width(108.dp)
                                                        .aspectRatio(if (useLandscape) 16f / 9f else 2f / 3f)
                                                        .clip(RoundedCornerShape(ext.posterCornerRadiusDp.dp))
                                                        .background(tokens.surfaceColor)
                                                        .clickable(enabled = !section.isLoadingMore) { viewModel.loadMore(section.key) },
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    if (section.isLoadingMore) {
                                                        CircularProgressIndicator(modifier = Modifier.size(22.dp), color = accent, strokeWidth = 2.dp)
                                                    } else {
                                                        Text("Load More", style = MaterialTheme.typography.labelMedium, color = accent)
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

                else -> {
                    val tabList = buildList {
                        if (showAllTab) {
                            add(ALL_TAB_KEY to "All")
                        }
                        ui.sections.forEach { add(it.key to it.title) }
                    }
                    val safeTab = selectedTab.coerceIn(0, (tabList.size - 1).coerceAtLeast(0))

                    if (tabList.size > 1) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = layout.edgePadding, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            tabList.forEachIndexed { idx, (_, title) ->
                                val active = idx == safeTab
                                val onAccent = if ((0.299f * accent.red + 0.587f * accent.green + 0.114f * accent.blue) > 0.6f) Color.Black else Color.White
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(if (active) accent else tokens.surfaceColor)
                                        .clickable { selectedTab = idx }
                                        .padding(horizontal = 14.dp, vertical = 8.dp),
                                ) {
                                    Text(
                                        text = title,
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium),
                                        color = if (active) onAccent else MythosColors.TextSecondary,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }

                    val activeKey = tabList.getOrNull(safeTab)?.first ?: ALL_TAB_KEY
                    val activeSection = ui.sections.firstOrNull { it.key == activeKey }
                    val displayItems = remember(ui.sections, activeKey) {
                        if (activeKey == ALL_TAB_KEY) {
                            ui.sections.flatMap { it.items }.distinctBy { "${it.kind.name}:${it.id}" }
                        } else {
                            activeSection?.items.orEmpty()
                        }
                    }
                    val loadMoreSection = if (activeKey == ALL_TAB_KEY) {
                        ui.sections.firstOrNull { it.canLoadMore }
                    } else {
                        activeSection?.takeIf { it.canLoadMore }
                    }

                    if (displayItems.isEmpty()) {
                        val msg = activeSection?.errorMessage
                            ?: ui.sections.firstNotNullOfOrNull { it.errorMessage }
                            ?: "No titles found for this tab."
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(layout.edgePadding),
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = MythosColors.TextMuted, modifier = Modifier.size(34.dp))
                                Text(msg, style = MaterialTheme.typography.bodyMedium, color = MythosColors.TextSecondary)
                            }
                        }
                    } else {
                        val columns = if (useLandscape) 2 else if (layout.isTablet) 5 else 3
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(columns),
                            modifier = Modifier.fillMaxSize().navigationBarsPadding(),
                            contentPadding = PaddingValues(horizontal = layout.edgePadding, vertical = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            items(displayItems, key = { "${activeKey}_${it.kind.name}_${it.id}" }) { item ->
                                val cardImg = if (useLandscape) item.backdropUrl ?: item.posterUrl else item.posterUrl ?: item.backdropUrl
                                MythosPosterCard(
                                    title = item.title,
                                    imageUrl = cardImg,
                                    landscape = useLandscape,
                                    rating = item.rating,
                                    onClick = { onOpenMedia(item) },
                                    cornerRadiusDp = ext.posterCornerRadiusDp,
                                    cardDepthEnabled = ext.cardDepthEnabled,
                                    cardDepthEdge = ext.cardDepthEdge,
                                    cardDepthSheen = ext.cardDepthSheen,
                                    cardDepthCoverage = ext.cardDepthCoverage,
                                    inLibraryBadge = ext.posterShowInLibraryBadge && item.id in libraryIds,
                                    hideLabel = ext.posterHideLabels,
                                )
                            }
                            if (loadMoreSection != null) {
                                item(span = { GridItemSpan(maxLineSpan) }) {
                                    Box(
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Button(
                                            enabled = !loadMoreSection.isLoadingMore,
                                            onClick = { viewModel.loadMore(loadMoreSection.key) },
                                            colors = ButtonDefaults.buttonColors(containerColor = tokens.surfaceColor, contentColor = accent),
                                        ) {
                                            if (loadMoreSection.isLoadingMore) {
                                                CircularProgressIndicator(modifier = Modifier.size(16.dp), color = accent, strokeWidth = 2.dp)
                                                Spacer(Modifier.width(8.dp))
                                                Text("Loading...")
                                            } else {
                                                Text("Load More (${loadMoreSection.title})")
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
}
