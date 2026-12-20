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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.mythos.core.designsystem.components.DiscoverLoadingSkeleton
import app.mythos.core.designsystem.components.MythosInputField
import app.mythos.core.designsystem.components.MythosPosterCard
import app.mythos.core.designsystem.components.NetflixBadge
import app.mythos.core.designsystem.theme.LocalMythosLayout
import app.mythos.core.designsystem.theme.LocalMythosTokens
import app.mythos.core.designsystem.theme.MythosColors
import app.mythos.core.model.CatalogOrganizationConfig
import app.mythos.core.model.MediaKind
import app.mythos.core.preferences.MythosAppPreferences
import app.mythos.data.AddonSearchSection
import app.mythos.data.InstalledAddonRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class AddonChipOption(
    val id: String,
    val name: String,
)

@HiltViewModel
class DiscoverViewModel @Inject constructor(
    private val addonRepo: InstalledAddonRepository,
) : ViewModel() {
    val activeAddons: StateFlow<List<AddonChipOption>> = addonRepo.installedAddons
        .map { list -> list.filter { it.enabled }.map { AddonChipOption(it.id, it.manifest.name) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val activeAddonCount: StateFlow<Int> = activeAddons
        .map { it.size }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    private val _sections = MutableStateFlow<List<AddonSearchSection>>(emptyList())
    val sections: StateFlow<List<AddonSearchSection>> = _sections.asStateFlow()

    private val _errors = MutableStateFlow<List<String>>(emptyList())
    val errors: StateFlow<List<String>> = _errors.asStateFlow()

    private val _genres = MutableStateFlow<List<String>>(emptyList())
    val genres: StateFlow<List<String>> = _genres.asStateFlow()

    private val _loading = MutableStateFlow(false)
    val loading: StateFlow<Boolean> = _loading.asStateFlow()

    private var loadJob: Job? = null

    init {
        viewModelScope.launch { _genres.value = addonRepo.getAvailableGenres() }
    }

    fun refreshGenres() {
        viewModelScope.launch { _genres.value = addonRepo.getAvailableGenres() }
    }

    fun clear() {
        loadJob?.cancel()
        _sections.value = emptyList()
        _errors.value = emptyList()
        _loading.value = false
    }

    fun load(
        query: String,
        typeFilter: String?,
        genre: String?,
        catalogConfig: CatalogOrganizationConfig = CatalogOrganizationConfig(),
    ) {
        // Cancel any in-flight search so slow earlier queries never overwrite newer results!
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            _loading.value = true
            _errors.value = emptyList()
            val grouped = if (query.isBlank()) {
                addonRepo.fetchBrowseGrouped(typeFilter = typeFilter, genre = genre, catalogConfig = catalogConfig)
            } else {
                addonRepo.searchGrouped(query, typeFilter = typeFilter, catalogConfig = catalogConfig)
            }
            _sections.value = grouped.sections
            _errors.value = grouped.errors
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
    var selectedAddonId by remember { mutableStateOf<String?>(null) }

    val sections by viewModel.sections.collectAsStateWithLifecycle()
    val errors by viewModel.errors.collectAsStateWithLifecycle()
    val genres by viewModel.genres.collectAsStateWithLifecycle()
    val loading by viewModel.loading.collectAsStateWithLifecycle()
    val activeAddons by viewModel.activeAddons.collectAsStateWithLifecycle()
    val activeAddonCount = activeAddons.size

    // Reset addon filter cleanly if that addon was disabled or removed
    LaunchedEffect(activeAddons) {
        if (selectedAddonId != null && activeAddons.none { it.id == selectedAddonId }) {
            selectedAddonId = null
        }
        if (activeAddons.isNotEmpty()) viewModel.refreshGenres()
    }

    LaunchedEffect(query, selectedType, selectedGenre, activeAddonCount, prefs.catalogConfig) {
        if (activeAddonCount > 0) {
            if (query.isNotBlank()) delay(320)
            viewModel.load(query, selectedType, selectedGenre, prefs.catalogConfig)
        } else {
            viewModel.clear()
        }
    }

    val visibleSections = remember(sections, selectedAddonId) {
        if (selectedAddonId == null) sections else sections.filter { it.addonId == selectedAddonId }
    }

    val countByAddon = remember(sections) {
        sections.groupBy { it.addonId }.mapValues { (_, secs) ->
            secs.sumOf { it.items.size }
        }
    }

    val singleAddonGridItems = remember(visibleSections, selectedAddonId) {
        if (selectedAddonId == null) emptyList()
        else visibleSections.flatMap { it.items }.distinctBy { "${it.kind}_${it.id}" }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent)
            .statusBarsPadding()
            .padding(horizontal = layout.edgePadding),
    ) {
        Spacer(Modifier.height(14.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Search & Discover", style = MaterialTheme.typography.displaySmall)
            if (visibleSections.isNotEmpty() && !loading) {
                val totalTitles = visibleSections.sumOf { it.items.size }
                NetflixBadge(
                    label = "${visibleSections.size} ${if (visibleSections.size == 1) "addon" else "addons"} · $totalTitles",
                    backgroundColor = MythosColors.Mist,
                    borderColor = MythosColors.HairlineSubtle,
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        MythosInputField(
            value = query,
            onValueChange = { next ->
                query = next
                if (next.isNotBlank() && selectedGenre != null) {
                    selectedGenre = null
                }
            },
            placeholder = "Search movies, series (grouped per addon)...",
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

            // Per-Addon isolation chips — stops all addons from merging into one confusing list!
            if (activeAddons.size > 1) {
                Spacer(Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    item {
                        val sel = selectedAddonId == null
                        Text(
                            "All Addons (Grouped)",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal),
                            color = if (sel) Color.Black else Color.White,
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(if (sel) tokens.accent else MythosColors.Mist)
                                .border(0.75.dp, if (sel) tokens.accent else MythosColors.HairlineSubtle, RoundedCornerShape(50))
                                .clickable { selectedAddonId = null }
                                .padding(horizontal = 12.dp, vertical = 5.dp),
                        )
                    }
                    items(activeAddons, key = { it.id }) { addon ->
                        val sel = selectedAddonId == addon.id
                        val count = countByAddon[addon.id]
                        val chipLabel = if (count != null && count > 0) "${addon.name} ($count)" else addon.name
                        Text(
                            chipLabel,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal),
                            color = if (sel) Color.Black else Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(if (sel) tokens.accent else MythosColors.Mist)
                                .border(0.75.dp, if (sel) tokens.accent else MythosColors.HairlineSubtle, RoundedCornerShape(50))
                                .clickable { selectedAddonId = if (sel) null else addon.id }
                                .padding(horizontal = 12.dp, vertical = 5.dp),
                        )
                    }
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
                                .background(if (sel) Color.White else MythosColors.Mist)
                                .border(0.75.dp, if (sel) Color.White else MythosColors.HairlineSubtle, RoundedCornerShape(50))
                                .clickable { selectedGenre = null }
                                .padding(horizontal = 12.dp, vertical = 5.dp),
                        )
                    }
                    items(genres, key = { "genre_$it" }) { g ->
                        val sel = selectedGenre == g
                        Text(
                            g,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal),
                            color = if (sel) Color.Black else Color.White,
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(if (sel) Color.White else MythosColors.Mist)
                                .border(0.75.dp, if (sel) Color.White else MythosColors.HairlineSubtle, RoundedCornerShape(50))
                                .clickable { selectedGenre = g }
                                .padding(horizontal = 12.dp, vertical = 5.dp),
                        )
                    }
                }
            }

            if (errors.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = errors.first(),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFFFF8A8A),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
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
                DiscoverLoadingSkeleton(modifier = Modifier.fillMaxSize())
            }
            visibleSections.isEmpty() -> {
                Box(Modifier.fillMaxSize().padding(bottom = layout.bottomContentPadding), contentAlignment = Alignment.Center) {
                    Text(
                        when {
                            selectedAddonId != null && query.isBlank() -> "No items returned by this addon for the active filter."
                            query.isBlank() -> "No catalog items match this filter."
                            else -> "No results found for \"$query\""
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MythosColors.TextMuted,
                    )
                }
            }
            selectedAddonId != null || visibleSections.size == 1 -> {
                val gridItems = if (selectedAddonId != null) {
                    singleAddonGridItems
                } else {
                    visibleSections.first().items
                }
                val activeHeader = visibleSections.firstOrNull()
                Column(modifier = Modifier.fillMaxSize()) {
                    if (activeHeader != null && selectedAddonId == null) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            NetflixBadge(label = activeHeader.addonName, backgroundColor = tokens.accent.copy(alpha = 0.22f), borderColor = tokens.accent.copy(alpha = 0.45f))
                            Text(activeHeader.catalogName, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("(${gridItems.size})", style = MaterialTheme.typography.labelSmall, color = MythosColors.TextMuted)
                        }
                    }
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(
                            minSize = if (prefs.landscapeGrid) layout.landscapeGridMinSize else layout.posterGridMinSize,
                        ),
                        contentPadding = PaddingValues(bottom = layout.bottomContentPadding),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        itemsIndexed(gridItems, key = { idx, it -> "${it.sourceId}_${it.kind}_${it.id}_$idx" }) { _, item ->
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
            else -> {
                // Grouped strictly by Addon + Catalog so results from different addons never mix together!
                val cardWidth = if (prefs.landscapeGrid) layout.landscapeCardWidth else layout.posterWidth
                LazyColumn(
                    contentPadding = PaddingValues(bottom = layout.bottomContentPadding),
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                ) {
                    itemsIndexed(visibleSections, key = { sIdx, s -> "${s.id}_$sIdx" }) { _, section ->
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
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "${section.mediaType.uppercase()} · ${section.items.size}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MythosColors.TextMuted,
                                    )
                                }
                                Text(
                                    text = "View Grid",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = tokens.accent,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .clickable { selectedAddonId = section.addonId }
                                        .padding(horizontal = 8.dp, vertical = 4.dp),
                                )
                            }
                            Spacer(Modifier.height(10.dp))
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                itemsIndexed(section.items, key = { idx, it -> "${section.id}_${it.id}_$idx" }) { _, item ->
                                    val type = if (item.kind == MediaKind.SERIES) "series" else "movie"
                                    MythosPosterCard(
                                        title = item.title,
                                        imageUrl = if (prefs.landscapeGrid) (item.backdropUrl ?: item.posterUrl) else (item.posterUrl ?: item.backdropUrl),
                                        landscape = prefs.landscapeGrid,
                                        rating = item.rating,
                                        onClick = { onOpenDetails(type, item.id) },
                                        modifier = Modifier.width(cardWidth),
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
