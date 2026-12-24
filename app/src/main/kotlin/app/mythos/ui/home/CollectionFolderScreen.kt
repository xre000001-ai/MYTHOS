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
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem as ExoMediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import app.mythos.core.database.LibraryDao
import app.mythos.core.database.LibraryItemEntity
import app.mythos.core.designsystem.components.ImageUrlUpgrader
import app.mythos.core.designsystem.components.MythosPosterCard
import app.mythos.core.designsystem.theme.LocalMythosLayout
import app.mythos.core.designsystem.theme.LocalMythosTokens
import app.mythos.core.designsystem.theme.MythosColors
import app.mythos.core.model.ArtworkPolicy
import app.mythos.core.model.CatalogRef
import app.mythos.core.model.CollectionTileShape
import app.mythos.core.model.CollectionTmdbSourceType
import app.mythos.core.model.CollectionViewMode
import app.mythos.core.model.MediaItem
import app.mythos.core.model.MediaKind
import app.mythos.core.model.MythosCollectionAddonSource
import app.mythos.core.model.MythosCollectionFolder
import app.mythos.core.model.MythosCollectionSpec
import app.mythos.core.model.MythosCollectionTmdbSource
import app.mythos.core.model.NuvioCollectionCodec
import app.mythos.core.model.NuvioCollectionCodec.toNuvioName
import app.mythos.core.preferences.MythosAppPreferences
import app.mythos.core.sources.remote.TmdbClient
import app.mythos.data.InstalledAddonRepository
import coil3.compose.AsyncImage
import coil3.gif.repeatCount
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.size.Precision
import coil3.size.Scale
import coil3.size.Size
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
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

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class CollectionFolderViewModel @Inject constructor(
    private val addonRepo: InstalledAddonRepository,
    private val tmdbClient: TmdbClient,
    private val libraryDao: LibraryDao,
) : ViewModel() {

    private val _profileId = MutableStateFlow("default")
    val libraryByMediaId: StateFlow<Map<String, LibraryItemEntity>> = _profileId
        .flatMapLatest { pid -> libraryDao.observeLibrary(pid) }
        .map { list -> list.associateBy { it.mediaId } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    private val _uiState = MutableStateFlow(CollectionFolderUiState())
    val uiState: StateFlow<CollectionFolderUiState> = _uiState.asStateFlow()

    private var lastSignature: String = ""

    fun setProfile(profileId: String) {
        _profileId.value = profileId.ifBlank { "default" }
    }

    fun load(
        collectionId: String,
        folderId: String,
        prefs: MythosAppPreferences,
        force: Boolean = false,
    ) {
        val col = prefs.extended.collections.firstOrNull { it.id == collectionId }
        val folder = col?.folders?.firstOrNull { it.id == folderId }
        val sig = "$collectionId|$folderId|${folder.hashCode()}|${prefs.tmdbApiKey.isNotBlank()}|${prefs.extended.hideUnreleasedContent}|${prefs.extended.showCatalogType}"
        if (!force && sig == lastSignature && !_uiState.value.isLoading) return
        lastSignature = sig

        if (col == null || folder == null) {
            _uiState.value = CollectionFolderUiState(
                collection = col,
                folder = null,
                isLoading = false,
                errorMessage = "This collection folder no longer exists.",
            )
            return
        }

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
            return
        }

        _uiState.value = CollectionFolderUiState(collection = col, folder = folder, isLoading = true)
        val apiKey = prefs.tmdbApiKey.trim()
        val hideUnreleased = prefs.extended.hideUnreleasedContent
        val showCatalogType = prefs.extended.showCatalogType
        val currentYear = Calendar.getInstance().get(Calendar.YEAR)

        viewModelScope.launch {
            val allRefs = runCatching { addonRepo.getAllCatalogRefs() }.getOrDefault(emptyList())
            val loadedSections = coroutineScope {
                val addonJobs = addonSources.mapIndexed { idx, src ->
                    async {
                        loadAddonSection(idx, src, allRefs, showCatalogType, hideUnreleased, currentYear)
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

    fun loadMore(sectionKey: String, prefs: MythosAppPreferences) {
        val current = _uiState.value
        val target = current.sections.firstOrNull { it.key == sectionKey } ?: return
        if (target.isLoadingMore || !target.canLoadMore) return
        val descriptor = target.descriptor ?: return

        _uiState.value = current.copy(
            sections = current.sections.map {
                if (it.key == sectionKey) it.copy(isLoadingMore = true) else it
            },
        )

        val hideUnreleased = prefs.extended.hideUnreleasedContent
        val currentYear = Calendar.getInstance().get(Calendar.YEAR)
        val apiKey = prefs.tmdbApiKey.trim()

        viewModelScope.launch {
            val updated: FolderSourceSection = when (descriptor) {
                is FolderSourceDescriptor.Addon -> {
                    val skip = target.nextSkip ?: return@launch
                    val res = try {
                        addonRepo.fetchCatalogPage(
                            addonId = descriptor.ref.addonId,
                            type = descriptor.ref.type,
                            catalogId = descriptor.ref.catalogId,
                            skip = skip,
                            genre = descriptor.genre,
                        )
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (t: Throwable) {
                        Result.failure(t)
                    }
                    val rawItems = res.getOrDefault(emptyList())
                    val newItems = rawItems.filter { item ->
                        !hideUnreleased || item.year <= 0 || item.year <= currentYear
                    }
                    val merged = (target.items + newItems).distinctBy { "${it.kind.name}:${it.id}" }
                    val hasMore = res.isSuccess && rawItems.size >= 10 && merged.size > target.items.size
                    target.copy(
                        items = merged,
                        isLoadingMore = false,
                        nextSkip = if (hasMore) skip + rawItems.size else null,
                        errorMessage = res.exceptionOrNull()?.message,
                    )
                }

                is FolderSourceDescriptor.Tmdb -> {
                    val page = target.nextPage ?: return@launch
                    val res = try {
                        tmdbClient.fetchCollectionSourcePage(
                            source = descriptor.source,
                            apiKey = apiKey,
                            page = page,
                            hideUnreleased = hideUnreleased,
                        )
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (t: Throwable) {
                        TmdbClient.TmdbCollectionSourcePage(errorMessage = t.message ?: "TMDB error")
                    }
                    val merged = (target.items + res.items).distinctBy { "${it.kind.name}:${it.id}" }
                    val hasMore = res.nextPage != null && merged.size > target.items.size
                    target.copy(
                        items = merged,
                        isLoadingMore = false,
                        nextPage = if (hasMore) res.nextPage else null,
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
        val rawItems = res.getOrDefault(emptyList())
        val items = rawItems.filter { item ->
            !hideUnreleased || item.year <= 0 || item.year <= currentYear
        }
        return FolderSourceSection(
            key = key,
            title = title,
            items = items,
            errorMessage = res.exceptionOrNull()?.message ?: if (items.isEmpty()) "No items returned by ${ref.addonName}." else null,
            nextSkip = if (res.isSuccess && rawItems.size >= 10) rawItems.size else null,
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

private fun kindRoute(item: MediaItem): String = when {
    item.rawAddonType.equals("tv", ignoreCase = true) -> "tv"
    item.kind == MediaKind.SERIES || item.kind == MediaKind.ANIME -> "series"
    else -> "movie"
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
    val ui by viewModel.uiState.collectAsStateWithLifecycle()
    val libraryMap by viewModel.libraryByMediaId.collectAsStateWithLifecycle()
    val tokens = LocalMythosTokens.current
    val layout = LocalMythosLayout.current
    val context = LocalContext.current
    val ext = prefs.extended
    val accent = tokens.accent

    LaunchedEffect(prefs.activeProfileId) {
        viewModel.setProfile(prefs.activeProfileId)
    }
    LaunchedEffect(collectionId, folderId, prefs.extended.collections, prefs.tmdbApiKey, ext.hideUnreleasedContent, ext.showCatalogType) {
        viewModel.load(collectionId, folderId, prefs)
    }

    val col = ui.collection
    val folder = ui.folder
    val viewMode = col?.viewMode ?: CollectionViewMode.TABS
    val showAllTab = (col?.showAllTab ?: true) && ui.sections.size > 1
    var selectedTab by remember(collectionId, folderId) { mutableIntStateOf(0) }
    // When global Poster Shape is AUTO (default), respect each section's declared shape;
    // explicit Poster / Square / Landscape overrides every title inside the folder.
    val sectionDeclaredShape = ui.sections.firstOrNull()?.items?.firstOrNull()?.posterShape ?: app.mythos.core.model.PosterShape.POSTER
    val effectiveShape = ext.resolveCardShape(
        declaredShape = sectionDeclaredShape,
        legacyLandscapeGrid = prefs.landscapeGrid,
    )
    val useLandscape = effectiveShape == CollectionTileShape.WIDE
    val useSquare = effectiveShape == CollectionTileShape.SQUARE

    val heroMedia = remember(col, folder) {
        if (col != null && folder != null) {
            NuvioCollectionCodec.resolveFolderHeroMedia(col, folder)
        } else {
            null
        }
    }
    val fallbackSectionBackdrop = ui.sections.firstNotNullOfOrNull { s -> s.items.firstOrNull()?.backdropUrl?.takeIf { it.isNotBlank() } }
    val heroImageCandidate = heroMedia?.imageUrl ?: fallbackSectionBackdrop
    val heroFallbackCandidate = heroMedia?.fallbackUrl ?: fallbackSectionBackdrop
    var useHeroFallback by remember(heroImageCandidate, heroFallbackCandidate) { mutableStateOf(false) }
    var heroImgFailed by remember(heroImageCandidate, heroFallbackCandidate) { mutableStateOf(false) }
    var heroLogoFailed by remember(heroMedia?.titleLogoUrl) { mutableStateOf(false) }
    val activeHeroUrl = if (useHeroFallback) heroFallbackCandidate else heroImageCandidate
    val activeHeroAnimated = !useHeroFallback && (heroMedia?.isAnimated == true)
    val hasHeroVisual = !heroMedia?.videoUrl.isNullOrBlank() || (!activeHeroUrl.isNullOrBlank() && !heroImgFailed)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(tokens.canvasColor),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (hasHeroVisual) 196.dp else 104.dp)
                    .background(tokens.surfaceColor),
            ) {
                if (!activeHeroUrl.isNullOrBlank() && !heroImgFailed) {
                    val resolvedHeroUrl = remember(activeHeroUrl, activeHeroAnimated) {
                        if (activeHeroAnimated || ArtworkPolicy.isMetahubMediumBackdrop(activeHeroUrl)) {
                            activeHeroUrl
                        } else {
                            ImageUrlUpgrader.upgrade(
                                activeHeroUrl,
                                preferHighResBackdrop = true,
                                preferOriginalBackdrop = true,
                            ) ?: activeHeroUrl
                        }
                    }
                    val heroReq = remember(resolvedHeroUrl, activeHeroAnimated) {
                        ImageRequest.Builder(context)
                            .data(resolvedHeroUrl)
                            .apply {
                                if (activeHeroAnimated) {
                                    size(Size.ORIGINAL)
                                    allowHardware(false)
                                    repeatCount(-1)
                                } else {
                                    size(1920, 1080)
                                    scale(Scale.FILL)
                                    precision(Precision.INEXACT)
                                }
                            }
                            .build()
                    }
                    AsyncImage(
                        model = heroReq,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        onError = {
                            if (!useHeroFallback && !heroFallbackCandidate.isNullOrBlank() && heroFallbackCandidate != activeHeroUrl) {
                                useHeroFallback = true
                            } else {
                                heroImgFailed = true
                            }
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                val heroVideo = heroMedia?.videoUrl
                if (!heroVideo.isNullOrBlank()) {
                    LoopingHeroVideo(
                        videoUrl = heroVideo,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                if (hasHeroVisual) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        Color.Black.copy(alpha = 0.45f),
                                        Color.Black.copy(alpha = 0.30f),
                                        tokens.canvasColor,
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
                        onClick = { viewModel.load(collectionId, folderId, prefs, force = true) },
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
                    val titleLogo = heroMedia?.titleLogoUrl
                    if (!titleLogo.isNullOrBlank() && !heroLogoFailed) {
                        val upgradedTitleLogo = remember(titleLogo) {
                            ImageUrlUpgrader.upgradeLogo(titleLogo) ?: titleLogo
                        }
                        val logoReq = remember(upgradedTitleLogo) {
                            ImageRequest.Builder(context)
                                .data(upgradedTitleLogo)
                                .size(960, 320)
                                .precision(Precision.INEXACT)
                                .build()
                        }
                        AsyncImage(
                            model = logoReq,
                            contentDescription = folder?.name.orEmpty(),
                            contentScale = ContentScale.Fit,
                            alignment = Alignment.CenterStart,
                            onError = { heroLogoFailed = true },
                            modifier = Modifier
                                .height(46.dp)
                                .width(220.dp)
                                .padding(top = 4.dp),
                        )
                    } else {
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
                                }
                                if (section.items.isEmpty()) {
                                    Text(
                                        text = section.errorMessage ?: "Empty source.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MythosColors.TextMuted,
                                        modifier = Modifier.padding(horizontal = layout.edgePadding),
                                    )
                                } else {
                                    val rowState = rememberLazyListState()
                                    LaunchedEffect(rowState, section.key, section.canLoadMore, section.isLoadingMore, section.items.size) {
                                        if (!section.canLoadMore || section.isLoadingMore) return@LaunchedEffect
                                        snapshotFlow {
                                            val info = rowState.layoutInfo
                                            val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: -1
                                            lastVisible to info.totalItemsCount
                                        }.collect { (lastVisible, total) ->
                                            if (total > 0 && lastVisible >= total - 5) {
                                                viewModel.loadMore(section.key, prefs)
                                            }
                                        }
                                    }
                                    LazyRow(
                                        state = rowState,
                                        contentPadding = PaddingValues(horizontal = layout.edgePadding),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        val secDeclared = when {
                                            section.items.count { it.posterShape == app.mythos.core.model.PosterShape.LANDSCAPE } * 2 > section.items.size -> app.mythos.core.model.PosterShape.LANDSCAPE
                                            section.items.count { it.posterShape == app.mythos.core.model.PosterShape.SQUARE } * 2 > section.items.size -> app.mythos.core.model.PosterShape.SQUARE
                                            else -> app.mythos.core.model.PosterShape.POSTER
                                        }
                                        val secShape = ext.resolveCardShape(
                                            declaredShape = secDeclared,
                                            legacyLandscapeGrid = prefs.landscapeGrid,
                                        )
                                        val secLand = secShape == CollectionTileShape.WIDE
                                        val secSq = secShape == CollectionTileShape.SQUARE
                                        items(section.items, key = { "${section.key}_${it.kind.name}_${it.id}" }) { item ->
                                            val itemShape = if (ext.effectiveGlobalPosterShape(prefs.landscapeGrid) == app.mythos.core.model.GlobalPosterShapeMode.AUTO && item.posterShape != app.mythos.core.model.PosterShape.POSTER) {
                                                ext.resolveCardShape(item.posterShape, prefs.landscapeGrid)
                                            } else secShape
                                            val itemLand = itemShape == CollectionTileShape.WIDE
                                            val itemSq = itemShape == CollectionTileShape.SQUARE
                                            val customImg = if (ext.customPosterOnHome && ext.customPosterSourceUrl.isNotBlank()) {
                                                NuvioCollectionCodec.resolveCustomPosterUrl(
                                                    template = ext.customPosterSourceUrl,
                                                    mediaId = item.id,
                                                    imdbId = item.imdbId,
                                                    kind = item.kind,
                                                    isLandscape = itemLand,
                                                    isSquare = itemSq,
                                                )
                                            } else null
                                            val cardImg = customImg ?: if (itemLand) item.backdropUrl ?: item.posterUrl else item.posterUrl ?: item.backdropUrl
                                            MythosPosterCard(
                                                title = item.title,
                                                imageUrl = cardImg,
                                                landscape = itemLand,
                                                aspectRatioOverride = if (itemSq) 1f else null,
                                                rating = item.rating,
                                                onClick = { onOpenDetails(kindRoute(item), item.id, item.sourceId) },
                                                modifier = Modifier.width(if (itemLand) (ext.posterWidthDp * 1.45f).dp else if (itemSq) (ext.posterWidthDp * 1.10f).dp else ext.posterWidthDp.dp),
                                                cornerRadiusDp = ext.posterCornerRadiusDp,
                                                cardDepthEnabled = ext.cardDepthEnabled,
                                                cardDepthEdge = ext.cardDepthEdge,
                                                cardDepthSheen = ext.cardDepthSheen,
                                                cardDepthCoverage = ext.cardDepthCoverage,
                                                inLibraryBadge = ext.posterShowInLibraryBadge && item.id in libraryMap,
                                                hideLabel = ext.posterHideLabels,
                                                logoUrl = item.logoUrl,
                                                showLogoOverlay = ext.landscapeBackdropWithLogo,
                                            )
                                        }
                                        if (section.isLoadingMore) {
                                            item(key = "${section.key}_loading_more") {
                                                Box(
                                                    modifier = Modifier
                                                        .width(64.dp)
                                                        .aspectRatio(if (secLand) 16f / 9f else if (secSq) 1f else 2f / 3f),
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    CircularProgressIndicator(modifier = Modifier.size(22.dp), color = accent, strokeWidth = 2.dp)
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
                        key(activeKey) {
                            val gridState = rememberLazyGridState()
                            LaunchedEffect(gridState, loadMoreSection?.key, loadMoreSection?.canLoadMore, loadMoreSection?.isLoadingMore, displayItems.size) {
                                val sec = loadMoreSection ?: return@LaunchedEffect
                                if (!sec.canLoadMore || sec.isLoadingMore) return@LaunchedEffect
                                snapshotFlow {
                                    val info = gridState.layoutInfo
                                    val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: -1
                                    lastVisible to info.totalItemsCount
                                }.collect { (lastVisible, total) ->
                                    if (total > 0 && lastVisible >= total - 6) {
                                        viewModel.loadMore(sec.key, prefs)
                                    }
                                }
                            }
                            LazyVerticalGrid(
                                state = gridState,
                                columns = GridCells.Adaptive(
                                    minSize = if (useLandscape) layout.landscapeGridMinSize else layout.posterGridMinSize,
                                ),
                                modifier = Modifier.fillMaxSize().navigationBarsPadding(),
                                contentPadding = PaddingValues(horizontal = layout.edgePadding, vertical = 12.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                items(displayItems, key = { "${activeKey}_${it.kind.name}_${it.id}" }) { item ->
                                    val customImg = if (ext.customPosterOnHome && ext.customPosterSourceUrl.isNotBlank()) {
                                        NuvioCollectionCodec.resolveCustomPosterUrl(
                                            template = ext.customPosterSourceUrl,
                                            mediaId = item.id,
                                            imdbId = item.imdbId,
                                            kind = item.kind,
                                            isLandscape = useLandscape,
                                            isSquare = useSquare,
                                        )
                                    } else null
                                    val cardImg = customImg ?: if (useLandscape) item.backdropUrl ?: item.posterUrl else item.posterUrl ?: item.backdropUrl
                                    MythosPosterCard(
                                        title = item.title,
                                        imageUrl = cardImg,
                                        landscape = useLandscape,
                                        aspectRatioOverride = if (useSquare) 1f else null,
                                        rating = item.rating,
                                        onClick = { onOpenDetails(kindRoute(item), item.id, item.sourceId) },
                                        cornerRadiusDp = ext.posterCornerRadiusDp,
                                        cardDepthEnabled = ext.cardDepthEnabled,
                                        cardDepthEdge = ext.cardDepthEdge,
                                        cardDepthSheen = ext.cardDepthSheen,
                                        cardDepthCoverage = ext.cardDepthCoverage,
                                        inLibraryBadge = ext.posterShowInLibraryBadge && item.id in libraryMap,
                                        hideLabel = ext.posterHideLabels,
                                        logoUrl = item.logoUrl,
                                        showLogoOverlay = ext.landscapeBackdropWithLogo,
                                    )
                                }
                                if (loadMoreSection?.isLoadingMore == true) {
                                    item(key = "${activeKey}_loading_more", span = { GridItemSpan(maxLineSpan) }) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
                                            horizontalArrangement = Arrangement.Center,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            CircularProgressIndicator(modifier = Modifier.size(20.dp), color = accent, strokeWidth = 2.dp)
                                            Spacer(Modifier.width(10.dp))
                                            Text("Loading more titles...", style = MaterialTheme.typography.labelSmall, color = MythosColors.TextSecondary)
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

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
private fun LoopingHeroVideo(
    videoUrl: String,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    val player = remember(videoUrl) {
        runCatching {
            ExoPlayer.Builder(context.applicationContext).build().apply {
                repeatMode = Player.REPEAT_MODE_ALL
                volume = 0f
                setMediaItem(ExoMediaItem.fromUri(videoUrl))
                prepare()
                playWhenReady = true
            }
        }.getOrNull()
    }
    DisposableEffect(player, lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            when (event) {
                androidx.lifecycle.Lifecycle.Event.ON_PAUSE,
                androidx.lifecycle.Lifecycle.Event.ON_STOP,
                -> player?.pause()
                androidx.lifecycle.Lifecycle.Event.ON_RESUME -> player?.play()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            runCatching { player?.release() }
        }
    }
    if (player != null) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    this.player = player
                    useController = false
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                    setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                    setShutterBackgroundColor(android.graphics.Color.TRANSPARENT)
                }
            },
            update = { view ->
                if (view.player !== player) {
                    view.player = player
                }
            },
            modifier = modifier,
        )
    }
}
