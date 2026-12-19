package app.mythos.ui.discover

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.mythos.core.designsystem.theme.LocalMythosTokens
import app.mythos.core.designsystem.theme.MythosColors
import app.mythos.core.model.MediaItem
import app.mythos.core.model.MediaKind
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
    val searchAddonCount: StateFlow<Int> = addonRepo.installedAddons
        .map { list -> list.count { it.enabled && it.manifest.catalogs.any { c -> c.supportsSearch() } } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    private val _results = MutableStateFlow<List<MediaItem>>(emptyList())
    val results: StateFlow<List<MediaItem>> = _results.asStateFlow()

    private val _loading = MutableStateFlow(false)
    val loading: StateFlow<Boolean> = _loading.asStateFlow()

    fun search(query: String) {
        viewModelScope.launch {
            if (query.isBlank()) {
                _results.value = emptyList()
                return@launch
            }
            _loading.value = true
            _results.value = addonRepo.search(query)
            _loading.value = false
        }
    }
}

@Composable
fun DiscoverScreen(
    onOpenDetails: (type: String, id: String) -> Unit,
    onOpenAddons: () -> Unit,
    viewModel: DiscoverViewModel = hiltViewModel(),
) {
    val tokens = LocalMythosTokens.current
    var query by remember { mutableStateOf("") }
    val results by viewModel.results.collectAsState()
    val loading by viewModel.loading.collectAsState()
    val searchAddonCount by viewModel.searchAddonCount.collectAsState()

    LaunchedEffect(query) {
        delay(350)
        viewModel.search(query)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MythosColors.Void)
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
        Spacer(Modifier.height(14.dp))

        when {
            searchAddonCount == 0 -> {
                Box(Modifier.fillMaxSize().padding(bottom = 112.dp), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("No searchable addons installed", style = MaterialTheme.typography.titleMedium)
                        Text("Install an addon with search-enabled catalogs to search here.", style = MaterialTheme.typography.labelMedium, color = MythosColors.TextMuted)
                        Button(
                            onClick = onOpenAddons,
                            colors = ButtonDefaults.buttonColors(containerColor = tokens.accent, contentColor = Color.White),
                            shape = RoundedCornerShape(50),
                        ) {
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
            query.isBlank() -> {
                Box(Modifier.fillMaxSize().padding(bottom = 112.dp), contentAlignment = Alignment.Center) {
                    Text("Type to search across $searchAddonCount active addon(s)", style = MaterialTheme.typography.labelMedium, color = MythosColors.TextMuted)
                }
            }
            results.isEmpty() -> {
                Box(Modifier.fillMaxSize().padding(bottom = 112.dp), contentAlignment = Alignment.Center) {
                    Text("No results found for \"$query\"", style = MaterialTheme.typography.labelMedium, color = MythosColors.TextMuted)
                }
            }
            else -> {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    contentPadding = PaddingValues(bottom = 112.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(results, key = { "${it.kind}_${it.id}" }) { item ->
                        val type = if (item.kind == MediaKind.SERIES) "series" else "movie"
                        Column(modifier = Modifier.clickable { onOpenDetails(type, item.id) }) {
                            AsyncImage(
                                model = item.posterUrl ?: item.backdropUrl,
                                contentDescription = item.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(2f / 3f)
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
