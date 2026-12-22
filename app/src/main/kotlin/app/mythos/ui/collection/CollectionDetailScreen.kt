package app.mythos.ui.collection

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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
import app.mythos.core.model.CollectionFolder
import app.mythos.core.model.CollectionOrganizer
import app.mythos.core.model.CollectionSourceKind
import app.mythos.core.model.MediaItem
import app.mythos.core.model.MediaKind
import app.mythos.core.preferences.MythosAppPreferences
import app.mythos.core.sources.remote.TmdbClient
import app.mythos.data.InstalledAddonRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

data class CollectionDetailUiState(
    val loading: Boolean = true,
    val items: List<MediaItem> = emptyList(),
    val errors: List<String> = emptyList(),
)

@HiltViewModel
class CollectionDetailViewModel @Inject constructor(
    private val addonRepo: InstalledAddonRepository,
    private val tmdbClient: TmdbClient,
) : ViewModel() {

    private val _state = MutableStateFlow(CollectionDetailUiState())
    val state: StateFlow<CollectionDetailUiState> = _state.asStateFlow()

    private var lastLoadedKey: String? = null

    fun load(
        folder: CollectionFolder,
        tmdbApiKey: String,
        forceRefresh: Boolean = false,
    ) {
        val cleanKeyHash = tmdbApiKey.trim().hashCode()
        val key = "${folder.id}::${folder.sources.hashCode()}::$cleanKeyHash"
        val isSameKey = lastLoadedKey == key
        if (!forceRefresh && isSameKey && _state.value.items.isNotEmpty()) return
        lastLoadedKey = key
        viewModelScope.launch {
            _state.value = CollectionDetailUiState(
                loading = true,
                items = if (isSameKey) _state.value.items else emptyList(),
            )
            val errs = mutableListOf<String>()
            val merged = LinkedHashMap<String, MediaItem>()
            try {
                val results = coroutineScope {
                    folder.sources.map { src ->
                        async {
                            when (src.kind) {
                                CollectionSourceKind.ADDON_CATALOG -> {
                                    addonRepo.fetchAddonCatalogByRef(
                                        addonId = src.addonId,
                                        type = src.type,
                                        catalogId = src.catalogId,
                                        genre = src.genre,
                                        forceRefresh = forceRefresh,
                                    ).fold(
                                        onSuccess = { it },
                                        onFailure = { err ->
                                            if (err is CancellationException) throw err
                                            synchronized(errs) {
                                                errs += "${src.label.ifBlank { src.catalogId }}: ${err.message ?: "failed"}"
                                            }
                                            emptyList()
                                        },
                                    )
                                }
                                else -> {
                                    val spec = CollectionOrganizer.toCustomCatalogSpec(src, folder.title)
                                    if (spec == null || tmdbApiKey.isBlank()) {
                                        if (tmdbApiKey.isBlank()) {
                                            synchronized(errs) {
                                                errs += "Add a TMDB API key in Settings → Integrations for ${src.kind.label}"
                                            }
                                        }
                                        emptyList()
                                    } else {
                                        runCatching { tmdbClient.fetchCustomCatalog(spec, tmdbApiKey) }
                                            .getOrElse { err ->
                                                if (err is CancellationException) throw err
                                                synchronized(errs) {
                                                    errs += "${spec.name}: ${err.message ?: "failed"}"
                                                }
                                                emptyList()
                                            }
                                    }
                                }
                            }
                        }
                    }.awaitAll()
                }
                results.forEach { batch ->
                    batch.forEach { item ->
                        if (item.id.isNotBlank() && !merged.containsKey(item.id)) {
                            merged[item.id] = item
                        }
                    }
                }
                _state.value = CollectionDetailUiState(
                    loading = false,
                    items = merged.values.toList(),
                    errors = errs.toList(),
                )
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                _state.value = CollectionDetailUiState(
                    loading = false,
                    items = emptyList(),
                    errors = listOf(t.message ?: "Could not load collection"),
                )
            }
        }
    }
}

@Composable
fun CollectionDetailScreen(
    collectionId: String,
    folderId: String,
    prefs: MythosAppPreferences,
    onBack: () -> Unit,
    onOpenDetails: (type: String, id: String, sourceAddonId: String) -> Unit,
    viewModel: CollectionDetailViewModel = hiltViewModel(),
) {
    val tokens = LocalMythosTokens.current
    val layout = LocalMythosLayout.current
    val ui by viewModel.state.collectAsStateWithLifecycle()

    val found = remember(prefs.homeCollections, collectionId, folderId) {
        CollectionOrganizer.findFolder(prefs.homeCollections, collectionId, folderId)
    }

    LaunchedEffect(found?.second?.id, found?.second?.sources, prefs.tmdbApiKey) {
        found?.second?.let { folder ->
            viewModel.load(folder, prefs.tmdbApiKey)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(tokens.canvasColor)
            .statusBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = layout.edgePadding, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(tokens.surfaceColor)
                    .border(0.75.dp, MythosColors.HairlineSubtle, CircleShape)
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
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = found?.first?.title?.uppercase() ?: "COLLECTION",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = tokens.accent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = found?.second?.title ?: "Folder not found",
                    style = MaterialTheme.typography.headlineSmall,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (found != null) {
                val folder = found.second
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(tokens.surfaceColor)
                        .border(0.75.dp, MythosColors.HairlineSubtle, CircleShape)
                        .clickable { viewModel.load(folder, prefs.tmdbApiKey, forceRefresh = true) },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Rounded.Refresh,
                        contentDescription = "Refresh",
                        tint = Color.White,
                        modifier = Modifier.size(19.dp),
                    )
                }
            }
        }

        if (found == null) {
            Box(modifier = Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(Icons.Rounded.CollectionsBookmark, contentDescription = null, tint = MythosColors.TextMuted, modifier = Modifier.size(42.dp))
                    Text("This collection folder was removed.", style = MaterialTheme.typography.titleMedium, color = Color.White)
                    Button(
                        onClick = onBack,
                        colors = ButtonDefaults.buttonColors(containerColor = tokens.accent, contentColor = Color.White),
                    ) {
                        Text("Go Back")
                    }
                }
            }
            return@Column
        }

        val folder = found.second
        Text(
            text = "${folder.sources.size} source${if (folder.sources.size == 1) "" else "s"} · ${ui.items.size} title${if (ui.items.size == 1) "" else "s"}",
            style = MaterialTheme.typography.labelSmall,
            color = MythosColors.TextMuted,
            modifier = Modifier.padding(horizontal = layout.edgePadding).padding(bottom = 10.dp),
        )

        if (ui.errors.isNotEmpty() && ui.items.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = layout.edgePadding, vertical = 6.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(tokens.surfaceColor)
                    .border(0.75.dp, MythosColors.HairlineSubtle, RoundedCornerShape(10.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    ui.errors.first(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MythosColors.TextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        when {
            ui.loading && ui.items.isEmpty() -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = tokens.accent)
                }
            }
            ui.items.isEmpty() -> {
                Box(modifier = Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(Icons.Rounded.CollectionsBookmark, contentDescription = null, tint = tokens.accent, modifier = Modifier.size(40.dp))
                        Text("No titles returned", style = MaterialTheme.typography.titleMedium, color = Color.White)
                        Text(
                            ui.errors.firstOrNull() ?: "Check that the linked addon catalogs are enabled or refresh.",
                            style = MaterialTheme.typography.labelMedium,
                            color = MythosColors.TextMuted,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(4.dp))
                        Button(
                            onClick = { viewModel.load(folder, prefs.tmdbApiKey, forceRefresh = true) },
                            colors = ButtonDefaults.buttonColors(containerColor = tokens.accent, contentColor = Color.White),
                            shape = RoundedCornerShape(8.dp),
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Retry")
                        }
                    }
                }
            }
            else -> {
                val cols = if (layout.isExpanded) 5 else 3
                LazyVerticalGrid(
                    columns = GridCells.Fixed(cols),
                    contentPadding = PaddingValues(horizontal = layout.edgePadding, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(ui.items, key = { it.id }) { item ->
                        MythosPosterCard(
                            title = item.title,
                            imageUrl = item.posterUrl ?: item.backdropUrl,
                            landscape = false,
                            rating = item.rating,
                            onClick = {
                                val t = when (item.kind) {
                                    MediaKind.ANIME -> "anime"
                                    MediaKind.SERIES -> "series"
                                    else -> "movie"
                                }
                                onOpenDetails(t, item.id, item.sourceId)
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
    }
}
