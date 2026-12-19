package app.mythos.ui.library

import android.app.DownloadManager
import android.content.Context
import android.database.Cursor
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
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
import app.mythos.core.designsystem.theme.LocalMythosTokens
import app.mythos.core.designsystem.theme.MythosColors
import coil3.compose.AsyncImage
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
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
    DOWNLOADS("Downloads"),
}

@HiltViewModel
class LibraryViewModel @Inject constructor(
    private val libraryDao: LibraryDao,
    watchProgressDao: WatchProgressDao,
) : ViewModel() {
    val items: StateFlow<List<LibraryItemEntity>> = libraryDao
        .observeLibrary("default")
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val continueWatching: StateFlow<List<WatchProgressEntity>> = watchProgressDao
        .observeContinueWatching("default", 30)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val history: StateFlow<List<WatchProgressEntity>> = watchProgressDao
        .observeHistory("default")
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun remove(mediaId: String) {
        viewModelScope.launch { libraryDao.remove("default", mediaId) }
    }
}

/**
 * Full Nuvio-grade Library: My List, Continue Watching, History & Android DownloadManager Queue.
 * 100% real SQLite Room & system downloads — zero demo data.
 */
@Composable
fun LibraryScreen(
    onOpenDetails: (type: String, id: String) -> Unit,
    viewModel: LibraryViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val tokens = LocalMythosTokens.current
    val items by viewModel.items.collectAsState()
    val cw by viewModel.continueWatching.collectAsState()
    val history by viewModel.history.collectAsState()
    var activeTab by remember { mutableStateOf(LibraryTab.LIST) }
    var downloads by remember { mutableStateOf<List<DownloadEntry>>(emptyList()) }

    fun refreshDownloads() {
        downloads = querySystemDownloads(context)
    }

    LaunchedEffect(activeTab) {
        if (activeTab == LibraryTab.DOWNLOADS) refreshDownloads()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MythosColors.Void)
            .statusBarsPadding()
            .padding(horizontal = 16.dp),
    ) {
        Spacer(Modifier.height(14.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Library", style = MaterialTheme.typography.displaySmall)
            if (activeTab == LibraryTab.DOWNLOADS) {
                Icon(Icons.Rounded.Refresh, contentDescription = "Refresh", tint = tokens.accent, modifier = Modifier.clickable { refreshDownloads() })
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LibraryTab.entries.forEach { tab ->
                val sel = activeTab == tab
                Text(
                    text = tab.label,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal),
                    color = if (sel) Color.Black else Color.White,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(if (sel) Color.White else MythosColors.Mist)
                        .clickable { activeTab = tab }
                        .padding(horizontal = 13.dp, vertical = 6.dp),
                )
            }
        }
        Spacer(Modifier.height(16.dp))

        when (activeTab) {
            LibraryTab.LIST -> {
                if (items.isEmpty()) {
                    EmptyBlock("Your list is empty", "Tap + My List on any title to save it here.")
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(3),
                        contentPadding = PaddingValues(bottom = 112.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        items(items, key = { it.mediaId }) { entry ->
                            Column {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(2f / 3f)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(MythosColors.Mist)
                                        .clickable { onOpenDetails(entry.kind, entry.mediaId) },
                                ) {
                                    AsyncImage(model = entry.posterUrl, contentDescription = entry.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(4.dp)
                                            .clip(RoundedCornerShape(50))
                                            .background(Color.Black.copy(alpha = 0.6f))
                                            .clickable { viewModel.remove(entry.mediaId) }
                                            .padding(4.dp),
                                    ) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove", tint = Color.White, modifier = Modifier.size(14.dp))
                                    }
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(entry.title, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                entry.userRating?.let { r -> Text("Rated $r/10", style = MaterialTheme.typography.labelSmall, color = tokens.accent) }
                            }
                        }
                    }
                }
            }
            LibraryTab.CONTINUE -> {
                if (cw.isEmpty()) {
                    EmptyBlock("Nothing to resume", "Titles you start watching appear here automatically.")
                } else {
                    ProgressList(cw, onOpenDetails)
                }
            }
            LibraryTab.HISTORY -> {
                if (history.isEmpty()) {
                    EmptyBlock("No watch history", "Private Viewing mode keeps playback out of history.")
                } else {
                    ProgressList(history, onOpenDetails)
                }
            }
            LibraryTab.DOWNLOADS -> {
                if (downloads.isEmpty()) {
                    EmptyBlock("No downloads queued", "Tap the download icon inside any title's Sources sheet.")
                } else {
                    LazyColumn(contentPadding = PaddingValues(bottom = 112.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(downloads, key = { it.id }) { dl ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MythosColors.Abyss)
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
                                            val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
                                            dm.remove(dl.id)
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
private fun ProgressList(records: List<WatchProgressEntity>, onOpenDetails: (String, String) -> Unit) {
    LazyColumn(contentPadding = PaddingValues(bottom = 112.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items(records, key = { "${it.mediaId}_${it.episodeKey}" }) { rec ->
            val pct = if (rec.durationMs > 0L) (rec.positionMs.toFloat() / rec.durationMs.toFloat()).coerceIn(0f, 1f) else 0f
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(MythosColors.Abyss)
                    .clickable { onOpenDetails(rec.genreTag.ifBlank { "movie" }, rec.mediaId) }
                    .padding(14.dp),
            ) {
                Text(rec.episodeKey.ifBlank { rec.mediaId }, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    if (rec.isWatched) "Watched" else "${(pct * 100).toInt()}% watched",
                    style = MaterialTheme.typography.labelSmall,
                    color = MythosColors.TextMuted,
                )
                Spacer(Modifier.height(8.dp))
                HairlineProgressBar(progress = if (rec.isWatched) 1f else pct, height = 3.dp)
            }
        }
    }
}

@Composable
private fun EmptyBlock(title: String, subtitle: String) {
    Box(Modifier.fillMaxSize().padding(bottom = 112.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Rounded.BookmarkBorder, contentDescription = null, tint = MythosColors.TextMuted, modifier = Modifier.size(40.dp))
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
