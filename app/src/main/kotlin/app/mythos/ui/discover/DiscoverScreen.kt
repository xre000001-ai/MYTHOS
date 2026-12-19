package app.mythos.ui.discover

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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.mythos.core.designsystem.components.MythosInputField
import app.mythos.core.designsystem.components.MythosPosterCard
import app.mythos.core.designsystem.theme.LocalMythosLayout
import app.mythos.core.designsystem.theme.LocalMythosTokens
import app.mythos.core.designsystem.theme.MythosColors
import app.mythos.core.model.MediaItem
import app.mythos.core.model.MediaKind
import app.mythos.core.preferences.MythosAppPreferences
import app.mythos.data.InstalledAddonRepository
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
    val layout = LocalMythosLayout.current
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
            .padding(horizontal = layout.edgePadding),
    ) {
        Spacer(Modifier.height(14.dp))
        Text("Search & Discover", style = MaterialTheme.typography.displaySmall)
        Spacer(Modifier.height(12.dp))
        MythosInputField(
            value = query,
            onValueChange = { query = it },
            placeholder = "Search movies, series, installed addons...",
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = MythosColors.TextMuted, modifier = Modifier.size(19.dp)) },
            trailingIcon = if (query.isNotEmpty()) {
                {
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = "Clear",
                        tint = MythosColors.TextMuted,
                        modifier = Modifier.size(18.dp).clickable { query = "" },
                    )
                }
            } else null,
            modifier = if (layout.isMediumOrWider) Modifier.widthIn(max = 560.dp) else Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(12.dp))

        if (activeAddonCount > 0) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(null to "All", "movie" to "Movies", "series" to "Series").forEach { (id, lbl) ->
                    val sel = selectedType == id
                    Text(
                        lbl,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium),
                        color = if (sel) Color.Black else Color.White,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(if (sel) Color.White else MythosColors.Mist)
                            .border(0.75.dp, if (sel) Color.White else MythosColors.HairlineSubtle, RoundedCornerShape(50))
                            .clickable { selectedType = id }
                            .padding(horizontal = 14.dp, vertical = 6.dp),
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
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal),
                            color = if (sel) Color.Black else Color.White,
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(if (sel) tokens.accent else MythosColors.Mist)
                                .border(0.75.dp, if (sel) tokens.accent else MythosColors.HairlineSubtle, RoundedCornerShape(50))
                                .clickable { selectedGenre = null }
                                .padding(horizontal = 12.dp, vertical = 5.dp),
                        )
                    }
                    items(genres) { g ->
                        val sel = selectedGenre == g
                        Text(
                            g,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal),
                            color = if (sel) Color.Black else Color.White,
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(if (sel) tokens.accent else MythosColors.Mist)
                                .border(0.75.dp, if (sel) tokens.accent else MythosColors.HairlineSubtle, RoundedCornerShape(50))
                                .clickable { selectedGenre = g }
                                .padding(horizontal = 12.dp, vertical = 5.dp),
                        )
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
        }

        when {
            activeAddonCount == 0 -> {
                Box(Modifier.fillMaxSize().padding(bottom = layout.bottomContentPadding), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("No addons installed", style = MaterialTheme.typography.titleMedium)
                        Text("Install an addon with catalogs or search to discover titles here.", style = MaterialTheme.typography.labelMedium, color = MythosColors.TextMuted)
                        Button(onClick = onOpenAddons, colors = ButtonDefaults.buttonColors(containerColor = tokens.accent, contentColor = Color.White), shape = RoundedCornerShape(8.dp)) {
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
                Box(Modifier.fillMaxSize().padding(bottom = layout.bottomContentPadding), contentAlignment = Alignment.Center) {
                    Text(
                        if (query.isBlank()) "No catalog items match this filter." else "No results found for \"$query\"",
                        style = MaterialTheme.typography.labelMedium,
                        color = MythosColors.TextMuted,
                    )
                }
            }
            else -> {
                // Adaptive grid scales gracefully from 3 cols (phone) to 5–7 cols (rotated tablet)!
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(
                        minSize = if (prefs.landscapeGrid) layout.landscapeGridMinSize else layout.posterGridMinSize,
                    ),
                    contentPadding = PaddingValues(bottom = layout.bottomContentPadding),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(results, key = { "${it.kind}_${it.id}" }) { item ->
                        val type = if (item.kind == MediaKind.SERIES) "series" else "movie"
                        MythosPosterCard(
                            title = item.title,
                            imageUrl = if (prefs.landscapeGrid) (item.backdropUrl ?: item.posterUrl) else (item.posterUrl ?: item.backdropUrl),
                            landscape = prefs.landscapeGrid,
                            rating = item.rating,
                            onClick = { onOpenDetails(type, item.id) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
    }
}
