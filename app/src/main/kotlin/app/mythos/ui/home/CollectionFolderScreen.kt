package app.mythos.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CollectionsBookmark
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.mythos.core.database.LibraryDao
import app.mythos.core.database.LibraryItemEntity
import app.mythos.core.designsystem.components.MythosPosterCard
import app.mythos.core.designsystem.theme.LocalMythosLayout
import app.mythos.core.designsystem.theme.LocalMythosTokens
import app.mythos.core.designsystem.theme.MythosColors
import app.mythos.core.model.ArtworkPolicy
import app.mythos.core.model.CatalogRef
import app.mythos.core.model.CollectionTileShape
import app.mythos.core.model.CollectionViewMode
import app.mythos.core.model.MediaItem
import app.mythos.core.model.MediaKind
import app.mythos.core.model.MythosCollectionFolder
import app.mythos.core.model.MythosCollectionSpec
import app.mythos.core.preferences.MythosAppPreferences
import app.mythos.core.sources.remote.TmdbClient
import app.mythos.data.InstalledAddonRepository
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.size.Precision
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class FolderResolvedSection(
    val key: String,
    val title: String,
    val subtitle: String,
    val items: List<MediaItem>,
    val error: String? = null,
)

data class CollectionFolderUiState(
    val loading: Boolean = true,
    val sections: List<FolderResolvedSection> = emptyList(),
    val warnings: List<String> = emptyList(),
)

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
@HiltViewModel
class CollectionFolderViewModel @Inject constructor(
    private val addonRepo: InstalledAddonRepository,
    private val tmdbClient: TmdbClient,
    private val libraryDao: LibraryDao,
) : ViewModel() {

    private val _state = MutableStateFlow(CollectionFolderUiState())
    val state: StateFlow<CollectionFolderUiState> = _state.asStateFlow()

    private val _profileId = MutableStateFlow("default")
    val libraryByMediaId: StateFlow<Map<String, LibraryItemEntity>> = _profileId
        .flatMapLatest { pid -> libraryDao.observeLibrary(pid) }
        .map { list -> list.associateBy { it.mediaId } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    private var lastSignature: String = ""

    fun setProfile(profileId: String) {
        _profileId.value = profileId.ifBlank { "default" }
    }

    fun load(
        folder: MythosCollectionFolder,
        tmdbApiKey: String,
        hideUnreleased: Boolean,
        force: Boolean = false,
    ) {
        val sig = "${folder.id}|${folder.catalogKeys.joinToString(",")}|${folder.tmdbSources.joinToString(",") { "${it.type}:${it.value}" }}|${tmdbApiKey.isNotBlank()}|$hideUnreleased"
        if (!force && sig == lastSignature && !_state.value.loading) return
        lastSignature = sig
        viewModelScope.launch {
            _state.value = CollectionFolderUiState(loading = true)
            val allRefs = runCatching { addonRepo.getAllCatalogRefs() }.getOrDefault(emptyList())
            val warnings = mutableListOf<String>()
            val currentYear = java.util.Calendar.getInstance().get(java.util.Calendar.YEAR)

            val resolved = coroutineScope {
                val addonJobs = folder.catalogKeys.map { rawKey ->
                    async {
                        val ref = matchCatalogRef(rawKey, allRefs)
                        if (ref == null) {
                            FolderResolvedSection(
                                key = "addon_$rawKey",
                                title = rawKey.substringAfterLast(':').ifBlank { rawKey },
                                subtitle = "Addon catalog not found",
                                items = emptyList(),
                                error = "Catalog '$rawKey' doesn't match an installed enabled addon.",
                            )
                        } else {
                            val res = addonRepo.fetchCatalogPage(
                                addonId = ref.addonId,
                                type = ref.type,
                                catalogId = ref.catalogId,
                                skip = 0,
                                genre = ref.defaultGenre,
                            )
                            res.fold(
                                onSuccess = { list ->
                                    val filtered = if (hideUnreleased) {
                                        list.filter { it.year <= 0 || it.year <= currentYear }
                                    } else list
                                    FolderResolvedSection(
                                        key = "addon_${ref.key}",
                                        title = ref.originalName,
                                        subtitle = "${ref.addonName} · ${ref.type.uppercase()}",
                                        items = filtered,
                                    )
                                },
                                onFailure = { err ->
                                    FolderResolvedSection(
                                        key = "addon_${ref.key}",
                                        title = ref.originalName,
                                        subtitle = ref.addonName,
                                        items = emptyList(),
                                        error = err.message ?: "Failed to load catalog",
                                    )
                                },
                            )
                        }
                    }
                }
                val tmdbJobs = folder.tmdbSources.map { src ->
                    async {
                        if (tmdbApiKey.isBlank()) {
                            FolderResolvedSection(
                                key = "tmdb_${src.id}",
                                title = src.title.ifBlank { "${src.type.label}: ${src.value}" },
                                subtitle = "TMDB key required",
                                items = emptyList(),
                                error = "Add your TMDB API key in Settings → Integrations → TMDB to load TMDB lists.",
                            )
                        } else {
                            val list = runCatching { tmdbClient.fetchCollectionSource(src, tmdbApiKey) }
                                .getOrDefault(emptyList())
                            val filtered = if (hideUnreleased) {
                                list.filter { it.year <= 0 || it.year <= currentYear }
                            } else list
                            FolderResolvedSection(
                                key = "tmdb_${src.id}",
                                title = src.title.ifBlank { "${src.type.label}: ${src.value}" },
                                subtitle = "TMDB · ${src.type.label}",
                                items = filtered,
                                error = if (filtered.isEmpty()) "No titles returned from TMDB for '${src.value}'." else null,
                            )
                        }
                    }
                }
                (addonJobs + tmdbJobs).awaitAll()
            }

            resolved.forEach { sec -> sec.error?.let { warnings += it } }
            _state.value = CollectionFolderUiState(
                loading = false,
                sections = resolved,
                warnings = warnings.distinct(),
            )
        }
    }

    private fun matchCatalogRef(rawKey: String, refs: List<CatalogRef>): CatalogRef? {
        val clean = rawKey.trim()
        refs.firstOrNull { it.key.equals(clean, ignoreCase = true) }?.let { return it }
        // Support NuvioMobile-Enhanced / loose formats (`addonId:type:catalogId` or `addonId::type::catalogId` or `catalogId`)
        val normalized = clean.replace("::", ":")
        val parts = normalized.split(":")
        if (parts.size >= 3) {
            val addonPart = parts[0]
            val typePart = parts[1]
            val catPart = parts.drop(2).joinToString(":")
            refs.firstOrNull {
                it.addonId.equals(addonPart, true) &&
                    it.type.equals(typePart, true) &&
                    it.catalogId.equals(catPart, true)
            }?.let { return it }
            refs.firstOrNull {
                it.type.equals(typePart, true) && it.catalogId.equals(catPart, true)
            }?.let { return it }
        }
        return refs.firstOrNull { it.catalogId.equals(clean, ignoreCase = true) }
    }
}

@Composable
fun CollectionFolderScreen(
    collectionId: String,
    folderId: String,
    prefs: MythosAppPreferences,
    onBack: () -> Unit,
    onOpenDetails: (type: String, id: String, sourceAddonId: String) -> Unit,
    viewModel: CollectionFolderViewModel = hiltViewModel(),
) {
    val tokens = LocalMythosTokens.current
    val layout = LocalMythosLayout.current
    val context = LocalContext.current
    val ext = prefs.extended

    val collection: MythosCollectionSpec? = remember(ext.collections, collectionId) {
        ext.collections.firstOrNull { it.id == collectionId }
    }
    val folder: MythosCollectionFolder? = remember(collection, folderId) {
        collection?.folders?.firstOrNull { it.id == folderId }
    }

    val ui by viewModel.state.collectAsStateWithLifecycle()
    val libraryMap by viewModel.libraryByMediaId.collectAsStateWithLifecycle()

    LaunchedEffect(prefs.activeProfileId) { viewModel.setProfile(prefs.activeProfileId) }
    LaunchedEffect(folder, prefs.tmdbApiKey, ext.hideUnreleasedContent) {
        if (folder != null) {
            viewModel.load(
                folder = folder,
                tmdbApiKey = prefs.tmdbApiKey,
                hideUnreleased = ext.hideUnreleasedContent,
            )
        }
    }

    val accentLum = tokens.accent.red * 0.299f + tokens.accent.green * 0.587f + tokens.accent.blue * 0.114f
    val onAccent = if (accentLum > 0.6f) Color.Black else Color.White

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(tokens.canvasColor),
    ) {
        if (collection == null || folder == null) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .padding(horizontal = layout.edgePadding),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(
                    Icons.Rounded.CollectionsBookmark,
                    contentDescription = null,
                    tint = MythosColors.TextMuted,
                    modifier = Modifier.size(44.dp),
                )
                Spacer(Modifier.height(12.dp))
                Text("Collection folder not found", style = MaterialTheme.typography.headlineSmall)
                Spacer(Modifier.height(6.dp))
                Text(
                    "It may have been removed or edited in Settings → Collections.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MythosColors.TextMuted,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(18.dp))
                Button(
                    onClick = onBack,
                    colors = ButtonDefaults.buttonColors(containerColor = tokens.accent, contentColor = onAccent),
                    shape = RoundedCornerShape(10.dp),
                ) { Text("Back") }
            }
            return@Box
        }

        val effectiveShape = if (ext.posterLandscapeEnabled) CollectionTileShape.WIDE else folder.tileShape
        val isLandscape = effectiveShape == CollectionTileShape.WIDE
        val isSquare = effectiveShape == CollectionTileShape.SQUARE
        val useTabs = collection.viewMode == CollectionViewMode.TABS
        val nonEmptySections = remember(ui.sections) { ui.sections.filter { it.items.isNotEmpty() } }
        var selectedTab by remember(folder.id, nonEmptySections.size) { mutableIntStateOf(0) }

        Column(modifier = Modifier.fillMaxSize().navigationBarsPadding()) {
            // Hero / Cover header
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (folder.coverImageUrl.isNotBlank()) Modifier.height(190.dp) else Modifier.statusBarsPadding(),
                    ),
            ) {
                if (folder.coverImageUrl.isNotBlank()) {
                    val req = remember(folder.coverImageUrl) {
                        ImageRequest.Builder(context)
                            .data(folder.coverImageUrl)
                            .size(1080, 540)
                            .precision(Precision.INEXACT)
                            .build()
                    }
                    AsyncImage(
                        model = req,
                        contentDescription = folder.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    0f to Color.Black.copy(alpha = 0.50f),
                                    0.55f to Color.Black.copy(alpha = 0.35f),
                                    1f to tokens.canvasColor,
                                ),
                            ),
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = layout.edgePadding, vertical = 12.dp)
                        .align(Alignment.BottomStart),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.55f))
                            .border(0.75.dp, Color.White.copy(alpha = 0.14f), CircleShape)
                            .clickable(onClick = onBack),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = collection.name,
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.accent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = buildString {
                                if (folder.coverEmoji.isNotBlank()) append("${folder.coverEmoji} ")
                                append(folder.name)
                            },
                            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.45f))
                            .clickable {
                                viewModel.load(folder, prefs.tmdbApiKey, ext.hideUnreleasedContent, force = true)
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Refresh", tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                }
            }

            if (ui.loading) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = tokens.accent, strokeWidth = 2.5.dp)
                }
                return@Box
            }

            if (nonEmptySections.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = layout.edgePadding, vertical = 32.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        if (folder.catalogKeys.isEmpty() && folder.tmdbSources.isEmpty()) {
                            "No sources in this folder yet"
                        } else {
                            "No titles returned"
                        },
                        style = MaterialTheme.typography.titleLarge,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        if (ui.warnings.isNotEmpty()) {
                            ui.warnings.joinToString("\n")
                        } else {
                            "Open Settings → Collections → edit \"${folder.name}\" and attach one or more addon catalogs or TMDB sources."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MythosColors.TextMuted,
                        textAlign = TextAlign.Center,
                    )
                }
                return@Box
            }

            if (useTabs) {
                val tabTitles = buildList {
                    if (collection.showAllTab && nonEmptySections.size > 1) add("All")
                    nonEmptySections.forEach { add(it.title) }
                }
                val safeTab = selectedTab.coerceIn(0, (tabTitles.size - 1).coerceAtLeast(0))
                if (tabTitles.size > 1) {
                    ScrollableTabRow(
                        selectedTabIndex = safeTab,
                        containerColor = Color.Transparent,
                        contentColor = Color.White,
                        edgePadding = layout.edgePadding,
                        divider = {},
                    ) {
                        tabTitles.forEachIndexed { idx, label ->
                            Tab(
                                selected = idx == safeTab,
                                onClick = { selectedTab = idx },
                                text = {
                                    Text(
                                        label,
                                        maxLines = 1,
                                        color = if (idx == safeTab) tokens.accent else MythosColors.TextSecondary,
                                        fontWeight = if (idx == safeTab) FontWeight.Bold else FontWeight.Medium,
                                    )
                                },
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }
                val shownItems = remember(safeTab, nonEmptySections, collection.showAllTab) {
                    if (collection.showAllTab && nonEmptySections.size > 1 && safeTab == 0) {
                        nonEmptySections.flatMap { it.items }.distinctBy { "${it.kind}_${it.id}" }
                    } else {
                        val idx = if (collection.showAllTab && nonEmptySections.size > 1) safeTab - 1 else safeTab
                        nonEmptySections.getOrNull(idx)?.items.orEmpty()
                    }
                }
                val minColDp = when {
                    isLandscape -> 170.dp
                    isSquare -> 124.dp
                    else -> ext.posterWidthDp.coerceIn(96, 172).dp
                }
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minColDp),
                    contentPadding = PaddingValues(horizontal = layout.edgePadding, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    itemsIndexed(shownItems, key = { i, it -> "${it.id}_$i" }) { _, item ->
                        FolderMediaCard(
                            item = item,
                            isLandscape = isLandscape,
                            isSquare = isSquare,
                            ext = ext,
                            inLibrary = ext.posterShowInLibraryBadge && item.id in libraryMap,
                            onClick = { onOpenDetails(kindRoute(item.kind), item.id, item.sourceId) },
                        )
                    }
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(bottom = 40.dp, top = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(22.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(nonEmptySections, key = { it.key }) { sec ->
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(horizontal = layout.edgePadding)) {
                                Text(sec.title, style = MaterialTheme.typography.headlineSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(sec.subtitle, style = MaterialTheme.typography.labelSmall, color = MythosColors.TextMuted)
                            }
                            Spacer(Modifier.height(10.dp))
                            val cardW = when {
                                isLandscape -> (ext.posterWidthDp * 1.65f).coerceIn(190f, 300f).dp
                                isSquare -> (ext.posterWidthDp * 1.08f).coerceIn(112f, 180f).dp
                                else -> ext.posterWidthDp.coerceIn(96, 180).dp
                            }
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = layout.edgePadding),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                itemsIndexed(sec.items, key = { i, it -> "${sec.key}_${it.id}_$i" }) { _, item ->
                                    FolderMediaCard(
                                        item = item,
                                        isLandscape = isLandscape,
                                        isSquare = isSquare,
                                        ext = ext,
                                        inLibrary = ext.posterShowInLibraryBadge && item.id in libraryMap,
                                        onClick = { onOpenDetails(kindRoute(item.kind), item.id, item.sourceId) },
                                        modifier = Modifier.width(cardW),
                                    )
                                }
                            }
                        }
                    }
                    if (ui.warnings.isNotEmpty()) {
                        item(key = "warnings") {
                            Text(
                                text = ui.warnings.joinToString("\n"),
                                style = MaterialTheme.typography.labelSmall,
                                color = MythosColors.TextMuted,
                                modifier = Modifier.padding(horizontal = layout.edgePadding),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FolderMediaCard(
    item: MediaItem,
    isLandscape: Boolean,
    isSquare: Boolean,
    ext: app.mythos.core.model.NuvioExtendedSettings,
    inLibrary: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val img = if (isLandscape) {
        item.backdropUrl?.takeIf { ArtworkPolicy.hasRealBackdrop(it, item.posterUrl) } ?: item.posterUrl
    } else {
        item.posterUrl ?: item.backdropUrl
    }
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(5.dp)) {
        MythosPosterCard(
            title = item.title,
            imageUrl = img,
            landscape = isLandscape,
            aspectRatioOverride = if (isSquare) 1f else null,
            rating = item.rating,
            cornerRadiusDp = ext.posterCornerRadiusDp,
            cardDepthEnabled = ext.cardDepthEnabled,
            cardDepthEdge = ext.cardDepthEdge,
            cardDepthSheen = ext.cardDepthSheen,
            cardDepthCoverage = ext.cardDepthCoverage,
            inLibraryBadge = inLibrary,
            hideLabel = ext.posterHideLabels,
            onClick = onClick,
            modifier = Modifier.fillMaxWidth(),
        )
        if (!ext.posterHideLabels && !isLandscape) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.labelSmall,
                color = MythosColors.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private fun kindRoute(kind: MediaKind): String = when (kind) {
    MediaKind.ANIME -> "anime"
    MediaKind.SERIES -> "series"
    else -> "movie"
}
