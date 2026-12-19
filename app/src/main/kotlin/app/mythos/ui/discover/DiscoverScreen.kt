package app.mythos.ui.discover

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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.mythos.core.designsystem.theme.LocalMythosTokens
import app.mythos.core.designsystem.theme.MythosColors
import app.mythos.core.model.MediaItem
import app.mythos.core.model.MediaKind
import app.mythos.core.preferences.MythosAppPreferences
import app.mythos.data.InstalledAddonRepository
import coil3.compose.AsyncImage
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class DiscoverViewModel @Inject constructor(
    private val addonRepo: InstalledAddonRepository,
) : ViewModel() {
    val activeAddonCount: StateFlow<Int> = addonRepo.installedAddons
        .map { list -> list.count { it.enabled } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    private val _results = MutableStateFlow<List<MediaItem>>(emptyList())
    val results: StateFlow<List<MediaItem>> = _results.asStateFlow()

    private val _genres = MutableStateFlow<List<String>>(emptyList())
    val genres: StateFlow<List<String>> = _genres.asStateFlow()

    private val _loading = MutableStateFlow(false)
    val loading: StateFlow<Boolean> = _loading.asStateFlow()

    init {
        viewModelScope.launch { _genres.value = addonRepo.getAvailableGenres() }
    }

    fun refreshGenres() {
        viewModelScope.launch { _genres.value = addonRepo.getAvailableGenres() }
    }

    fun load(query: String, typeFilter: String?, genre: String?) {
        viewModelScope.launch {
            _loading.value = true
            _results.value = if (query.isBlank()) {
                addonRepo.fetchBrowseItems(typeFilter = typeFilter, genre = genre)
            } else {
                addonRepo.search(query, typeFilter = typeFilter)
            }
            _loading.value = false
        }
    }
}

@Composable
fun DiscoverScreen(
    prefs: MythosAppPreferences,
    onOpenDetails: (type: String, id: String) -> Unit,
    onOpenAddons: () -> Unit,
    viewModel: DiscoverViewModel = hiltViewModel(),
) {
    val tokens = LocalMythosTokens.current
    var query by remember { mutableStateOf("") }
    var selectedType by remember { mutableStateOf<String?>(null) }
    var selectedGenre by remember { mutableStateOf<String?>(null) }
    val results by viewModel.results.collectAsState()
    val genres by viewModel.genres.collectAsState()
    val loading by viewModel.loading.collectAsState()
    val activeAddonCount by viewModel.activeAddonCount.collectAsState()

    LaunchedEffect(activeAddonCount) {
        if (activeAddonCount > 0) viewModel.refreshGenres()
    }

    LaunchedEffect(query, selectedType, selectedGenre, activeAddonCount) {
        if (activeAddonCount > 0) {
            if (query.isNotBlank()) delay(300)
            viewModel.load(query, selectedType, selectedGenre)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent)
            .statusBarsPadding()
            .padding(horizontal = 16.dp),
    ) {
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Search installed addons...") },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(10.dp))

        if (activeAddonCount > 0) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(null to "All", "movie" to "Movies", "series" to "Series").forEach { (id, lbl) ->
                    val sel = selectedType == id
                    Text(
                        lbl,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal),
                        color = if (sel) Color.Black else Color.White,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(if (sel) Color.White else MythosColors.Mist)
                            .clickable { selectedType = id }
                            .padding(horizontal = 13.dp, vertical = 6.dp),
                    )
                }
            }
            if (genres.isNotEmpty() && query.isBlank()) {
                Spacer(Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    item {
                        val sel = selectedGenre == null
                        Text(
                            "All Genres",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (sel) Color.Black else Color.White,
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(if (sel) tokens.accent else MythosColors.Mist)
                                .clickable { selectedGenre = null }
                                .padding(horizontal = 12.dp, vertical = 5.dp),
                        )
                    }
                    items(genres) { g ->
                        val sel = selectedGenre == g
                        Text(
                            g,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (sel) Color.Black else Color.White,
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(if (sel) tokens.accent else MythosColors.Mist)
                                .clickable { selectedGenre = g }
                                .padding(horizontal = 12.dp, vertical = 5.dp),
                        )
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }

        when {
            activeAddonCount == 0 -> {
                Box(Modifier.fillMaxSize().padding(bottom = 112.dp), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("No addons installed", style = MaterialTheme.typography.titleMedium)
                        Text("Install an addon with catalogs or search to discover titles here.", style = MaterialTheme.typography.labelMedium, color = MythosColors.TextMuted)
                        Button(onClick = onOpenAddons, colors = ButtonDefaults.buttonColors(containerColor = tokens.accent, contentColor = Color.White), shape = RoundedCornerShape(50)) {
                            Text("Open Addons")
                        }
                    }
                }
            }
            loading -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = tokens.accent)
                }
            }
            results.isEmpty() -> {
                Box(Modifier.fillMaxSize().padding(bottom = 112.dp), contentAlignment = Alignment.Center) {
                    Text(
                        if (query.isBlank()) "No catalog items match this filter." else "No results found for \"$query\"",
                        style = MaterialTheme.typography.labelMedium,
                        color = MythosColors.TextMuted,
                    )
                }
            }
            else -> {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(if (prefs.landscapeGrid) 2 else 3),
                    contentPadding = PaddingValues(bottom = 112.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(results, key = { "${it.kind}_${it.id}" }) { item ->
                        val type = if (item.kind == MediaKind.SERIES) "series" else "movie"
                        Column(modifier = Modifier.clickable { onOpenDetails(type, item.id) }) {
                            AsyncImage(
                                model = if (prefs.landscapeGrid) (item.backdropUrl ?: item.posterUrl) else (item.posterUrl ?: item.backdropUrl),
                                contentDescription = item.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(if (prefs.landscapeGrid) 16f / 9f else 2f / 3f)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(MythosColors.Mist),
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(item.title, style = MaterialTheme.typography.labelSmall, color = MythosColors.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}
