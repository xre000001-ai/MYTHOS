package app.mythos.ui.library

import android.app.DownloadManager
import android.content.Context
import android.database.Cursor
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.mythos.core.database.LibraryDao
import app.mythos.core.database.LibraryItemEntity
import app.mythos.core.database.WatchProgressDao
import app.mythos.core.database.WatchProgressEntity
import app.mythos.core.designsystem.components.HairlineProgressBar
import app.mythos.core.designsystem.components.MythosPosterCard
import app.mythos.core.designsystem.components.mythosCardDepth
import app.mythos.core.designsystem.theme.LocalMythosLayout
import app.mythos.core.designsystem.theme.LocalMythosTokens
import app.mythos.core.designsystem.theme.MythosColors
import app.mythos.core.model.CardDepthCoverage
import app.mythos.core.model.CardDepthEdge
import app.mythos.core.model.CardDepthSheen
import app.mythos.core.model.CatalogOrganizer
import app.mythos.core.model.CollectionTileShape
import app.mythos.core.model.MediaKind
import app.mythos.core.model.NuvioCollectionCodec
import app.mythos.core.model.StreamCandidate
import app.mythos.core.preferences.MythosAppPreferences
import app.mythos.core.preferences.MythosPreferencesRepository
import app.mythos.core.sources.remote.JellyfinClient
import app.mythos.core.sources.remote.WebDavClient
import app.mythos.data.InstalledAddonRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import io.ktor.client.HttpClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import javax.inject.Inject

private data class DownloadEntry(
    val id: Long,
    val title: String,
    val statusLabel: String,
    val progress: Float,
)

private enum class LibraryTab(val label: String) {
    LIST("My List"),
    CONTINUE("Continue"),
    HISTORY("History"),
    CLOUD("Cloud"),
    DOWNLOADS("Downloads"),
}

@kotlin.OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class LibraryViewModel @Inject constructor(
    private val libraryDao: LibraryDao,
    private val watchProgressDao: WatchProgressDao,
    private val addonRepo: InstalledAddonRepository,
    private val prefsRepo: MythosPreferencesRepository,
    private val okHttpClient: OkHttpClient,
    private val httpClient: HttpClient,
) : ViewModel() {
    private val _profileId = MutableStateFlow("default")

    val items: StateFlow<List<LibraryItemEntity>> = _profileId
        .flatMapLatest { libraryDao.observeLibrary(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val continueWatching: StateFlow<List<WatchProgressEntity>> = _profileId
        .flatMapLatest { watchProgressDao.observeContinueWatching(it, 40) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val history: StateFlow<List<WatchProgressEntity>> = _profileId
        .flatMapLatest { watchProgressDao.observeHistory(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _cloudStreams = MutableStateFlow<List<StreamCandidate>>(emptyList())
    val cloudStreams: StateFlow<List<StreamCandidate>> = _cloudStreams.asStateFlow()

    private val _cloudLoading = MutableStateFlow(false)
    val cloudLoading: StateFlow<Boolean> = _cloudLoading.asStateFlow()

    private val _cloudMessage = MutableStateFlow<String?>(null)
    val cloudMessage: StateFlow<String?> = _cloudMessage.asStateFlow()

    fun setProfile(profileId: String) {
        val clean = profileId.ifBlank { "default" }
        if (_profileId.value != clean) _profileId.value = clean
    }

    fun resolveCachedTitle(
        mediaId: String,
        libraryItems: List<LibraryItemEntity> = items.value,
    ): String =
        addonRepo.getCachedItem(mediaId)?.title
            ?: libraryItems.firstOrNull { it.mediaId == mediaId }?.title
            ?: mediaId

    fun removeFromList(mediaId: String) {
        viewModelScope.launch { libraryDao.remove(_profileId.value, mediaId) }
    }

    fun removeProgress(rec: WatchProgressEntity) {
        viewModelScope.launch { watchProgressDao.deleteEntry(rec.profileId, rec.mediaId, rec.episodeKey) }
    }

    fun clearHistory() {
        viewModelScope.launch { watchProgressDao.clearHistory(_profileId.value) }
    }

    fun setWifiOnlyDownloads(wifiOnly: Boolean) {
        viewModelScope.launch { prefsRepo.setWifiOnlyDownloads(wifiOnly) }
    }

    fun loadCloud(prefs: MythosAppPreferences) {
        viewModelScope.launch {
            val found = mutableListOf<StreamCandidate>()
            val notes = mutableListOf<String>()
            _cloudLoading.value = true
            _cloudMessage.value = null
            try {
                if (CatalogOrganizer.isHttpUrl(prefs.webDavUrl)) {
                    val dav = WebDavClient(okHttpClient, "webdav", prefs.webDavUrl, prefs.webDavUsername, prefs.webDavPassword)
                    dav.listVideoFiles().fold(
                        onSuccess = { found += it },
                        onFailure = { notes += "WebDAV: ${it.message}" },
                    )
                }
                if (CatalogOrganizer.isHttpUrl(prefs.jellyfinUrl) && prefs.jellyfinUserId.isNotBlank() && prefs.jellyfinAccessToken.isNotBlank()) {
                    val jf = JellyfinClient(httpClient, "jellyfin", prefs.jellyfinUrl, prefs.jellyfinUserId, prefs.jellyfinAccessToken)
                    jf.fetchLibrary().fold(
                        onSuccess = { list -> found += list.map { jf.directStreamCandidate(it.id, it.title) } },
                        onFailure = { notes += "Jellyfin: ${it.message}" },
                    )
                }

                _cloudStreams.value = found
                _cloudMessage.value = notes.joinToString(" | ").ifBlank {
                    if (found.isEmpty() && !CatalogOrganizer.isHttpUrl(prefs.webDavUrl) && !CatalogOrganizer.isHttpUrl(prefs.jellyfinUrl)) {
                        "Configure WebDAV or Jellyfin in Settings → Self-Hosted Cloud."
                    } else if (found.isEmpty()) {
                        "No playable media files found."
                    } else null
                }
            } finally {
                _cloudLoading.value = false
            }
        }
    }
}

@Composable
fun LibraryScreen(
    prefs: MythosAppPreferences,
    onOpenDetails: (type: String, id: String) -> Unit,
    onPlayDirect: (title: String, url: String, headers: Map<String, String>) -> Unit,
    viewModel: LibraryViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val tokens = LocalMythosTokens.current
    val layout = LocalMythosLayout.current
    val items by viewModel.items.collectAsStateWithLifecycle()
    val cw by viewModel.continueWatching.collectAsStateWithLifecycle()
    val history by viewModel.history.collectAsStateWithLifecycle()
    val cloudStreams by viewModel.cloudStreams.collectAsStateWithLifecycle()
    val cloudLoading by viewModel.cloudLoading.collectAsStateWithLifecycle()
    val cloudMsg by viewModel.cloudMessage.collectAsStateWithLifecycle()

    val ioScope = rememberCoroutineScope()
    var activeTab by remember { mutableStateOf(LibraryTab.LIST) }
    var downloads by remember { mutableStateOf<List<DownloadEntry>>(emptyList()) }
    var confirmClearHistory by remember { mutableStateOf(false) }

    LaunchedEffect(prefs.activeProfileId) {
        viewModel.setProfile(prefs.activeProfileId)
    }

    fun refreshDownloads() {
        ioScope.launch {
            downloads = withContext(Dispatchers.IO) { querySystemDownloads(context) }
        }
    }

    LaunchedEffect(activeTab) {
        when (activeTab) {
            LibraryTab.DOWNLOADS -> refreshDownloads()
            LibraryTab.CLOUD -> viewModel.loadCloud(prefs)
            else -> Unit
        }
    }

    if (confirmClearHistory) {
        AlertDialog(
            onDismissRequest = { confirmClearHistory = false },
            containerColor = MythosColors.Abyss,
            title = { Text("Clear Watch History?") },
            text = { Text("Removes all resume points and watched flags for this profile.") },
            confirmButton = {
                TextButton(onClick = { viewModel.clearHistory(); confirmClearHistory = false }) {
                    Text("Clear", color = Color(0xFFFF6B6B))
                }
            },
            dismissButton = { TextButton(onClick = { confirmClearHistory = false }) { Text("Cancel") } },
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent)
            .statusBarsPadding()
            .padding(horizontal = layout.edgePadding),
    ) {
        Spacer(Modifier.height(14.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column {
                Text("Library", style = MaterialTheme.typography.displaySmall)
                if (prefs.extended.trackingLibrarySource != app.mythos.core.model.TrackingSourceOption.LOCAL) {
                    Text(
                        text = "${prefs.extended.trackingLibrarySource.label} selected · showing local cache",
                        style = MaterialTheme.typography.labelSmall,
                        color = MythosColors.TextMuted,
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                if (activeTab == LibraryTab.HISTORY && history.isNotEmpty()) {
                    Text("Clear", style = MaterialTheme.typography.labelMedium, color = Color(0xFFFF6B6B), modifier = Modifier.clickable { confirmClearHistory = true })
                }
                if (activeTab == LibraryTab.DOWNLOADS || activeTab == LibraryTab.CLOUD) {
                    Icon(
                        Icons.Rounded.Refresh,
                        contentDescription = "Refresh",
                        tint = tokens.accent,
                        modifier = Modifier.clickable {
                            if (activeTab == LibraryTab.DOWNLOADS) refreshDownloads() else viewModel.loadCloud(prefs)
                        },
                    )
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LibraryTab.entries.forEach { tab ->
                val sel = activeTab == tab
                Text(
                    text = tab.label,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium),
                    color = if (sel) Color.Black else Color.White,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(if (sel) Color.White else MythosColors.Mist)
                        .border(0.75.dp, if (sel) Color.White else MythosColors.HairlineSubtle, RoundedCornerShape(50))
                        .clickable { activeTab = tab }
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                )
            }
        }
        Spacer(Modifier.height(16.dp))

        when (activeTab) {
            LibraryTab.LIST -> {
                if (items.isEmpty()) {
                    EmptyBlock("Your list is empty", "Tap + My List on any title to save it here.")
                } else {
                    val libShape = prefs.extended.effectivePosterShape(prefs.landscapeGrid)
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(
                            minSize = when (libShape) {
                                CollectionTileShape.WIDE -> layout.landscapeGridMinSize
                                CollectionTileShape.SQUARE -> layout.posterGridMinSize
                                CollectionTileShape.POSTER -> layout.posterGridMinSize
                            },
                        ),
                        contentPadding = PaddingValues(bottom = layout.bottomContentPadding),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(items, key = { it.mediaId }) { entry ->
                            val isLand = libShape == CollectionTileShape.WIDE
                            val isSq = libShape == CollectionTileShape.SQUARE
                            val customImg = if (prefs.extended.customPosterOnLibrary && prefs.extended.customPosterSourceUrl.isNotBlank()) {
                                NuvioCollectionCodec.resolveCustomPosterUrl(
                                    template = prefs.extended.customPosterSourceUrl,
                                    mediaId = entry.mediaId,
                                    kind = if (entry.kind.equals("series", true)) MediaKind.SERIES else MediaKind.MOVIE,
                                    isLandscape = isLand,
                                    isSquare = isSq,
                                )
                            } else null
                            MythosPosterCard(
                                title = entry.title,
                                imageUrl = customImg ?: if (isLand) {
                                    entry.backdropUrl?.takeIf { it.isNotBlank() } ?: entry.posterUrl
                                } else {
                                    entry.posterUrl ?: entry.backdropUrl
                                },
                                landscape = isLand,
                                aspectRatioOverride = if (isSq) 1f else null,
                                rating = entry.userRating?.toFloat() ?: entry.rating,
                                cornerRadiusDp = prefs.extended.posterCornerRadiusDp,
                                cardDepthEnabled = prefs.extended.cardDepthEnabled,
                                cardDepthEdge = prefs.extended.cardDepthEdge,
                                cardDepthSheen = prefs.extended.cardDepthSheen,
                                cardDepthCoverage = prefs.extended.cardDepthCoverage,
                                hideLabel = prefs.extended.posterHideLabels,
                                onClick = { onOpenDetails(entry.kind, entry.mediaId) },
                                topEndOverlay = {
                                    Box(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(Color.Black.copy(alpha = 0.72f))
                                            .border(0.5.dp, Color.White.copy(alpha = 0.2f), CircleShape)
                                            .clickable { viewModel.removeFromList(entry.mediaId) }
                                            .padding(5.dp),
                                    ) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove", tint = Color.White, modifier = Modifier.size(14.dp))
                                    }
                                },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            }
            LibraryTab.CONTINUE -> {
                if (cw.isEmpty()) EmptyBlock("Nothing to resume", "Titles you start watching appear here automatically.")
                else ProgressGrid(
                    records = cw,
                    twoCol = layout.isMediumOrWider,
                    bottomPad = layout.bottomContentPadding,
                    cornerRadiusDp = prefs.extended.posterCornerRadiusDp,
                    cardDepthEnabled = prefs.extended.cardDepthEnabled,
                    cardDepthEdge = prefs.extended.cardDepthEdge,
                    cardDepthSheen = prefs.extended.cardDepthSheen,
                    cardDepthCoverage = prefs.extended.cardDepthCoverage,
                    resolveTitle = { mediaId -> viewModel.resolveCachedTitle(mediaId, items) },
                    onOpenDetails = onOpenDetails,
                    onRemove = viewModel::removeProgress,
                )
            }
            LibraryTab.HISTORY -> {
                if (prefs.extended.trackingProgressSource != app.mythos.core.model.TrackingSourceOption.LOCAL) {
                    Text(
                        text = "Progress source: ${prefs.extended.trackingProgressSource.label} · syncing local history",
                        style = MaterialTheme.typography.labelSmall,
                        color = MythosColors.TextMuted,
                        modifier = Modifier.padding(bottom = 8.dp),
                    )
                }
                if (history.isEmpty()) EmptyBlock("No watch history", "Private Viewing mode keeps playback out of history.")
                else ProgressGrid(
                    records = history,
                    twoCol = layout.isMediumOrWider,
                    bottomPad = layout.bottomContentPadding,
                    cornerRadiusDp = prefs.extended.posterCornerRadiusDp,
                    cardDepthEnabled = prefs.extended.cardDepthEnabled,
                    cardDepthEdge = prefs.extended.cardDepthEdge,
                    cardDepthSheen = prefs.extended.cardDepthSheen,
                    cardDepthCoverage = prefs.extended.cardDepthCoverage,
                    resolveTitle = { mediaId -> viewModel.resolveCachedTitle(mediaId, items) },
                    onOpenDetails = onOpenDetails,
                    onRemove = viewModel::removeProgress,
                )
            }
            LibraryTab.CLOUD -> {
                when {
                    cloudLoading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = tokens.accent) }
                    cloudStreams.isEmpty() -> EmptyBlock("Cloud Library", cloudMsg ?: "Connect WebDAV or Jellyfin in Settings → Self-Hosted Cloud.", icon = Icons.Rounded.Cloud)
                    else -> {
                        val cols = if (layout.isMediumOrWider) GridCells.Fixed(2) else GridCells.Fixed(1)
                        LazyVerticalGrid(
                            columns = cols,
                            contentPadding = PaddingValues(bottom = layout.bottomContentPadding),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            items(cloudStreams, key = { it.id }) { stream ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(MythosColors.Abyss)
                                        .border(0.75.dp, MythosColors.HairlineSubtle, RoundedCornerShape(12.dp))
                                        .clickable { onPlayDirect(stream.title, stream.url, stream.headers) }
                                        .padding(14.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(stream.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text("${stream.providerName} · ${stream.resolution.label}", style = MaterialTheme.typography.labelSmall, color = tokens.accent)
                                    }
                                    Icon(Icons.Rounded.PlayArrow, contentDescription = "Play", tint = Color.White)
                                }
                            }
                        }
                    }
                }
            }
            LibraryTab.DOWNLOADS -> {
                Row(
                    modifier = Modifier
                        .widthIn(max = 680.dp)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(MythosColors.Abyss)
                        .border(0.75.dp, MythosColors.HairlineSubtle, RoundedCornerShape(14.dp))
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Allow Mobile Data", style = MaterialTheme.typography.titleMedium)
                        Text("Folder: Movies/${prefs.downloadSubfolder}", style = MaterialTheme.typography.labelSmall, color = MythosColors.TextMuted)
                    }
                    Switch(checked = !prefs.wifiOnlyDownloads, onCheckedChange = { allow -> viewModel.setWifiOnlyDownloads(!allow) })
                }
                Spacer(Modifier.height(12.dp))
                if (downloads.isEmpty()) {
                    EmptyBlock("No downloads queued", "Tap the download icon inside any title's Sources sheet.")
                } else {
                    LazyColumn(
                        modifier = Modifier.widthIn(max = 760.dp),
                        contentPadding = PaddingValues(bottom = layout.bottomContentPadding),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(downloads, key = { it.id }) { dl ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MythosColors.Abyss)
                                    .border(0.75.dp, MythosColors.HairlineSubtle, RoundedCornerShape(12.dp))
                                    .padding(14.dp),
                            ) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(dl.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(dl.statusLabel, style = MaterialTheme.typography.labelSmall, color = tokens.accent)
                                    }
                                    Icon(
                                        Icons.Rounded.DeleteOutline,
                                        contentDescription = "Remove download",
                                        tint = Color(0xFFFF6B6B),
                                        modifier = Modifier.size(20.dp).clickable {
                                            runCatching {
                                                val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
                                                dm.remove(dl.id)
                                            }
                                            refreshDownloads()
                                        },
                                    )
                                }
                                Spacer(Modifier.height(8.dp))
                                HairlineProgressBar(progress = dl.progress, height = 3.dp)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProgressGrid(
    records: List<WatchProgressEntity>,
    twoCol: Boolean,
    bottomPad: androidx.compose.ui.unit.Dp,
    cornerRadiusDp: Int = 12,
    cardDepthEnabled: Boolean = true,
    cardDepthEdge: CardDepthEdge = CardDepthEdge.SUBTLE,
    cardDepthSheen: CardDepthSheen = CardDepthSheen.OFF,
    cardDepthCoverage: CardDepthCoverage = CardDepthCoverage.TOP,
    resolveTitle: (String) -> String,
    onOpenDetails: (String, String) -> Unit,
    onRemove: (WatchProgressEntity) -> Unit,
) {
    val cardShape = RoundedCornerShape(cornerRadiusDp.coerceIn(0, 28).dp)
    LazyVerticalGrid(
        columns = GridCells.Fixed(if (twoCol) 2 else 1),
        contentPadding = PaddingValues(bottom = bottomPad),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(records, key = { "${it.mediaId}_${it.episodeKey}" }) { rec ->
            val pct = if (rec.durationMs > 0L) (rec.positionMs.toFloat() / rec.durationMs.toFloat()).coerceIn(0f, 1f) else 0f
            val baseTitle = resolveTitle(rec.mediaId)
            val epSuffix = rec.episodeKey.takeIf { it.isNotBlank() && it != "main" }?.let { raw ->
                val parts = raw.split(":")
                if (parts.size >= 3 && parts[parts.lastIndex].toIntOrNull() != null && parts[parts.lastIndex - 1].toIntOrNull() != null) {
                    "S${parts[parts.lastIndex - 1]}E${parts[parts.lastIndex]}"
                } else raw
            }
            // A row the metadata lookup could not name shows a placeholder, never the raw id.
            val named = baseTitle != rec.mediaId && baseTitle.isNotBlank()
            val label = when {
                epSuffix != null && named -> "$baseTitle · $epSuffix"
                epSuffix != null -> epSuffix
                named -> baseTitle
                else -> "Unknown title"
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(cardShape)
                    .background(MythosColors.Abyss)
                    .mythosCardDepth(
                        shape = cardShape,
                        enabled = cardDepthEnabled,
                        edge = cardDepthEdge,
                        sheen = cardDepthSheen,
                        coverage = cardDepthCoverage,
                    )
                    .clickable { onOpenDetails(rec.genreTag.ifBlank { "movie" }, rec.mediaId) }
                    .padding(14.dp),
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(label, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(if (rec.isWatched) "Watched" else "${(pct * 100).toInt()}% watched", style = MaterialTheme.typography.labelSmall, color = MythosColors.TextMuted)
                    }
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove", tint = MythosColors.TextMuted, modifier = Modifier.size(18.dp).clickable { onRemove(rec) })
                }
                Spacer(Modifier.height(10.dp))
                HairlineProgressBar(progress = if (rec.isWatched) 1f else pct, height = 3.dp)
            }
        }
    }
}

@Composable
private fun EmptyBlock(title: String, subtitle: String, icon: androidx.compose.ui.graphics.vector.ImageVector = Icons.Rounded.BookmarkBorder) {
    val layout = LocalMythosLayout.current
    Box(Modifier.fillMaxSize().padding(bottom = layout.bottomContentPadding), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(icon, contentDescription = null, tint = MythosColors.TextMuted, modifier = Modifier.size(40.dp))
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(subtitle, style = MaterialTheme.typography.labelMedium, color = MythosColors.TextMuted)
        }
    }
}

private fun querySystemDownloads(context: Context): List<DownloadEntry> = runCatching {
    val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
    val list = mutableListOf<DownloadEntry>()
    val cursor: Cursor = dm.query(DownloadManager.Query()) ?: return emptyList()
    cursor.use { c ->
        val idIdx = c.getColumnIndex(DownloadManager.COLUMN_ID)
        val titleIdx = c.getColumnIndex(DownloadManager.COLUMN_TITLE)
        val statusIdx = c.getColumnIndex(DownloadManager.COLUMN_STATUS)
        val dlIdx = c.getColumnIndex(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)
        val totalIdx = c.getColumnIndex(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)
        if (idIdx < 0 || titleIdx < 0 || statusIdx < 0 || dlIdx < 0 || totalIdx < 0) return emptyList()
        while (c.moveToNext()) {
            val status = c.getInt(statusIdx)
            val downloaded = c.getLong(dlIdx).coerceAtLeast(0L)
            val total = c.getLong(totalIdx)
            val progress = if (total > 0L) (downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
            val label = when (status) {
                DownloadManager.STATUS_SUCCESSFUL -> "Completed"
                DownloadManager.STATUS_RUNNING -> "Downloading ${(progress * 100).toInt()}%"
                DownloadManager.STATUS_PENDING -> "Pending"
                DownloadManager.STATUS_PAUSED -> "Paused"
                DownloadManager.STATUS_FAILED -> "Failed"
                else -> "Queued"
            }
            list += DownloadEntry(
                id = c.getLong(idIdx),
                title = c.getString(titleIdx) ?: "Download",
                statusLabel = label,
                progress = if (status == DownloadManager.STATUS_SUCCESSFUL) 1f else progress,
            )
        }
    }
    list
}.getOrDefault(emptyList())
