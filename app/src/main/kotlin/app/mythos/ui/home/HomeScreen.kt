package app.mythos.ui.home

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import app.mythos.core.designsystem.components.HairlineProgressBar
import app.mythos.core.designsystem.components.HeroAtmosphericScrim
import app.mythos.core.designsystem.components.SmartHeroFraming
import app.mythos.core.designsystem.theme.LocalMythosTokens
import app.mythos.core.designsystem.theme.MythosColors
import app.mythos.core.model.CatalogRail
import app.mythos.core.model.HeroStyle
import app.mythos.core.model.MediaItem
import app.mythos.core.model.MediaKind
import app.mythos.core.model.RailStyle
import app.mythos.core.preferences.MythosAppPreferences
import coil3.compose.AsyncImage
import kotlinx.coroutines.delay

/**
 * 100% user-driven Netflix-style Home Screen.
 * Loads strictly from user-installed enabled addons (ZERO default addons, ZERO demo content).
 */
@Composable
fun HomeScreen(
    prefs: MythosAppPreferences,
    onOpenDetails: (type: String, id: String, autoOpenSources: Boolean) -> Unit,
    onOpenAddons: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenProfiles: () -> Unit,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val ui by viewModel.state.collectAsState()
    val cwItems by viewModel.continueWatching.collectAsState()
    val tokens = LocalMythosTokens.current

    LaunchedEffect(prefs.activeProfileId) {
        viewModel.setProfile(prefs.activeProfileId)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MythosColors.Void),
    ) {
        if (ui.loading && ui.rails.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = tokens.accent)
            }
            return@Box
        }

        if (ui.installedAddonCount == 0) {
            // Honest empty state — ZERO fake movies or pre-installed addons
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .padding(horizontal = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(MythosColors.Abyss),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Extension, contentDescription = null, tint = tokens.accent, modifier = Modifier.size(30.dp))
                }
                Spacer(Modifier.height(18.dp))
                Text("No addons installed", style = MaterialTheme.typography.headlineSmall)
                Spacer(Modifier.height(8.dp))
                Text(
                    "Install your own Stremio v3 HTTPS addon manifest to populate Home, Search, Details, and playback. Nothing is pre-installed.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MythosColors.TextSecondary,
                )
                Spacer(Modifier.height(22.dp))
                Button(
                    onClick = onOpenAddons,
                    colors = ButtonDefaults.buttonColors(containerColor = tokens.accent, contentColor = Color.White),
                    shape = RoundedCornerShape(50),
                ) {
                    Text("Open Addons")
                }
            }
            return@Box
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 112.dp),
        ) {
            if (ui.heroes.isNotEmpty()) {
                item(key = "hero") {
                    val pagerState = rememberPagerState(pageCount = { ui.heroes.size })
                    val active = ui.heroes[pagerState.currentPage.coerceIn(ui.heroes.indices)]
                    val activeType = if (active.kind == MediaKind.SERIES) "series" else "movie"
                    val roundedHero = prefs.heroStyle == HeroStyle.ROUNDED_CARD

                    LaunchedEffect(prefs.heroAutoAdvance, ui.heroes.size) {
                        if (prefs.heroAutoAdvance && ui.heroes.size > 1) {
                            while (true) {
                                delay(7_000)
                                val next = (pagerState.currentPage + 1) % ui.heroes.size
                                pagerState.animateScrollToPage(next)
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(if (roundedHero) Modifier.statusBarsPadding().padding(horizontal = 14.dp, vertical = 6.dp).clip(RoundedCornerShape(22.dp)) else Modifier)
                            .height(if (roundedHero) 450.dp else 520.dp),
                    ) {
                        HorizontalPager(state = pagerState, modifier = Modifier.fillMaxSize()) { idx ->
                            val item = ui.heroes[idx]
                            val bias = SmartHeroFraming.computeAlignmentBias(16, 9)
                            AsyncImage(
                                model = item.backdropUrl ?: item.posterUrl,
                                contentDescription = item.title,
                                contentScale = ContentScale.Crop,
                                alignment = BiasAlignment(bias, 0f),
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(MythosColors.Abyss),
                            )
                        }

                        HeroAtmosphericScrim(ambientTint = tokens.accent.copy(alpha = 0.25f))

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .statusBarsPadding()
                                .padding(horizontal = 18.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                HomeFilter.entries.forEach { f ->
                                    val selected = ui.filter == f
                                    Text(
                                        text = f.label,
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        ),
                                        color = if (selected) MythosColors.Void else Color.White,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(50))
                                            .background(if (selected) Color.White else Color.Black.copy(alpha = 0.42f))
                                            .clickable { viewModel.setFilter(f) }
                                            .padding(horizontal = 14.dp, vertical = 6.dp),
                                    )
                                }
                            }

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    Icons.Rounded.Search,
                                    contentDescription = "Search",
                                    tint = Color.White,
                                    modifier = Modifier
                                        .size(26.dp)
                                        .clickable(onClick = onOpenSearch),
                                )
                                Box(
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(tokens.accent)
                                        .clickable(onClick = onOpenProfiles),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(Icons.Rounded.Person, contentDescription = "Profiles", tint = Color.White, modifier = Modifier.size(18.dp))
                                }
                            }
                        }

                        Column(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = active.title,
                                style = MaterialTheme.typography.displaySmall,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            val metaLine = buildList {
                                if (active.year > 0) add(active.year.toString())
                                if (active.rating > 0f) add("★ ${"%.1f".format(active.rating)}")
                                addAll(active.genres.take(2))
                            }.joinToString("  •  ")
                            if (metaLine.isNotEmpty()) {
                                Spacer(Modifier.height(6.dp))
                                Text(metaLine, style = MaterialTheme.typography.labelMedium, color = MythosColors.TextSecondary)
                            }
                            Spacer(Modifier.height(16.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(Color.White)
                                        .clickable { onOpenDetails(activeType, active.id, true) }
                                        .padding(vertical = 11.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Color.Black, modifier = Modifier.size(22.dp))
                                    Text("Play", style = MaterialTheme.typography.titleMedium, color = Color.Black)
                                }
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(Color(0xFF262629).copy(alpha = 0.88f))
                                        .clickable { onOpenDetails(activeType, active.id, false) }
                                        .padding(vertical = 11.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(Icons.Rounded.Info, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("More Info", style = MaterialTheme.typography.titleMedium, color = Color.White)
                                }
                            }
                            Spacer(Modifier.height(12.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                repeat(ui.heroes.size) { i ->
                                    Box(
                                        modifier = Modifier
                                            .size(if (i == pagerState.currentPage) 7.dp else 5.dp)
                                            .clip(CircleShape)
                                            .background(if (i == pagerState.currentPage) Color.White else Color.White.copy(alpha = 0.35f)),
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(horizontal = 24.dp, vertical = 48.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text("No catalogs returned", style = MaterialTheme.typography.headlineSmall)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            ui.errorMessage ?: "Your installed addons did not return browseable catalogs for this filter.",
                            style = MaterialTheme.typography.labelMedium,
                            color = MythosColors.TextMuted,
                        )
                        Spacer(Modifier.height(14.dp))
                        Button(
                            onClick = { viewModel.refresh() },
                            colors = ButtonDefaults.buttonColors(containerColor = tokens.accent, contentColor = Color.White),
                            shape = RoundedCornerShape(50),
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Retry")
                        }
                    }
                }
            }

            if (ui.errorMessage != null && ui.rails.isNotEmpty()) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 10.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(MythosColors.Mist)
                            .clickable { viewModel.refresh() }
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(ui.errorMessage.orEmpty(), style = MaterialTheme.typography.labelSmall, color = MythosColors.TextSecondary, modifier = Modifier.weight(1f))
                        Icon(Icons.Rounded.Refresh, contentDescription = "Retry", tint = tokens.accent, modifier = Modifier.size(18.dp))
                    }
                }
            }

            if (cwItems.isNotEmpty()) {
                item(key = "continue_watching") {
                    Spacer(Modifier.height(18.dp))
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "Continue Watching",
                            style = MaterialTheme.typography.headlineSmall,
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )
                        Spacer(Modifier.height(10.dp))
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            items(cwItems, key = { "${it.mediaId}_${it.episodeKey}" }) { rec ->
                                val pct = if (rec.durationMs > 0L) (rec.positionMs.toFloat() / rec.durationMs.toFloat()).coerceIn(0f, 1f) else 0f
                                val cachedMeta = viewModel.resolveCachedItem(rec.mediaId)
                                val displayLabel = when {
                                    rec.episodeKey.isNotBlank() && rec.episodeKey != "main" -> rec.episodeKey
                                    cachedMeta != null -> cachedMeta.title
                                    else -> rec.mediaId
                                }
                                Box(
                                    modifier = Modifier
                                        .width(204.dp)
                                        .height(118.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(MythosColors.Abyss)
                                        .clickable { onOpenDetails(rec.genreTag.ifBlank { "movie" }, rec.mediaId, false) },
                                ) {
                                    cachedMeta?.let { m ->
                                        AsyncImage(
                                            model = m.backdropUrl ?: m.posterUrl,
                                            contentDescription = m.title,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                        Box(
                                            Modifier.fillMaxSize().background(
                                                Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.2f), 1f to Color.Black.copy(alpha = 0.86f)),
                                            ),
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(6.dp)
                                            .clip(CircleShape)
                                            .background(Color.Black.copy(alpha = 0.6f))
                                            .clickable { viewModel.removeFromContinueWatching(rec) }
                                            .padding(4.dp),
                                    ) {
                                        Icon(Icons.Rounded.Close, contentDescription = "Remove", tint = Color.White, modifier = Modifier.size(12.dp))
                                    }
                                    Column(
                                        modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(10.dp),
                                    ) {
                                        if (prefs.cwShowBadge) {
                                            Text(
                                                text = if (rec.episodeKey.isNotBlank() && rec.episodeKey != "main") "UP NEXT · ${(pct * 100).toInt()}%" else "RESUME · ${(pct * 100).toInt()}%",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = tokens.accent,
                                            )
                                        }
                                        if (prefs.cwShowTitle) {
                                            Text(
                                                text = displayLabel,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = Color.White,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Spacer(Modifier.height(6.dp))
                                        }
                                        HairlineProgressBar(progress = pct, height = 3.dp)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            items(ui.rails, key = { it.id }) { rail ->
                Spacer(Modifier.height(22.dp))
                AddonCatalogRail(
                    rail = rail,
                    showAccentUnderline = prefs.catalogAccentUnderline,
                    landscape = prefs.landscapeGrid,
                    onItemClick = { item ->
                        val t = if (item.kind == MediaKind.SERIES) "series" else "movie"
                        onOpenDetails(t, item.id, false)
                    },
                )
            }
        }
    }
}

@Composable
private fun AddonCatalogRail(
    rail: CatalogRail,
    showAccentUnderline: Boolean,
    landscape: Boolean,
    onItemClick: (MediaItem) -> Unit,
) {
    val tokens = LocalMythosTokens.current
    Column(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(horizontal = 16.dp)) {
            Text(text = rail.title, style = MaterialTheme.typography.headlineSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (showAccentUnderline) {
                Spacer(Modifier.height(4.dp))
                Box(modifier = Modifier.width(30.dp).height(2.dp).background(tokens.accent))
            }
        }
        Spacer(Modifier.height(10.dp))
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            itemsIndexed(rail.items, key = { i, it -> "${rail.id}_${it.id}_$i" }) { index, item ->
                if (rail.style == RailStyle.TOP_RANKED) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            text = "${index + 1}",
                            fontSize = 64.sp,
                            fontWeight = FontWeight.Black,
                            color = Color.White.copy(alpha = 0.22f),
                            lineHeight = 64.sp,
                        )
                        PosterTile(item = item, landscape = landscape, onClick = { onItemClick(item) })
                    }
                } else {
                    PosterTile(item = item, landscape = landscape, onClick = { onItemClick(item) })
                }
            }
        }
    }
}

@Composable
private fun PosterTile(item: MediaItem, landscape: Boolean, onClick: () -> Unit) {
    Column(modifier = Modifier.width(if (landscape) 210.dp else 120.dp).clickable(onClick = onClick)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(if (landscape) 16f / 9f else 2f / 3f)
                .clip(RoundedCornerShape(6.dp))
                .background(Brush.verticalGradient(listOf(MythosColors.Mist, MythosColors.Abyss))),
        ) {
            AsyncImage(
                model = if (landscape) (item.backdropUrl ?: item.posterUrl) else (item.posterUrl ?: item.backdropUrl),
                contentDescription = item.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(item.title, style = MaterialTheme.typography.labelSmall, color = MythosColors.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
