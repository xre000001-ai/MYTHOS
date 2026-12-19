package app.mythos.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.hilt.navigation.compose.hiltViewModel
import app.mythos.core.designsystem.components.HairlineProgressBar
import app.mythos.core.designsystem.components.HeroAtmosphericScrim
import app.mythos.core.designsystem.components.HomeLoadingSkeleton
import app.mythos.core.designsystem.components.ImageUrlUpgrader
import app.mythos.core.designsystem.components.MythosHeroArtwork
import app.mythos.core.designsystem.components.MythosMonogram
import app.mythos.core.designsystem.components.MythosPosterCard
import app.mythos.core.designsystem.components.MythosTitleLogo
import app.mythos.core.designsystem.components.NetflixBadge
import app.mythos.core.designsystem.components.SmartHeroFraming
import app.mythos.core.designsystem.components.TopTenRankNumeral
import app.mythos.core.designsystem.components.netflixPress
import app.mythos.core.designsystem.theme.LocalMythosLayout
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
import kotlinx.coroutines.launch

/**
 * Cinema-grade Netflix Home Screen — adaptive across phone portrait, phone landscape,
 * and rotated tablets (left-aligned widescreen billboard on tablet, centered poster
 * card/full-bleed hero on phone, clean borderless poster wall, real overlapping Top 10).
 * Loads strictly from user-installed enabled addons (ZERO default addons, ZERO demo content).
 */
@OptIn(ExperimentalLayoutApi::class)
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
    val layout = LocalMythosLayout.current
    val heroScope = rememberCoroutineScope()

    LaunchedEffect(prefs.activeProfileId) {
        viewModel.setProfile(prefs.activeProfileId)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent),
    ) {
        if (ui.loading && ui.rails.isEmpty()) {
            HomeLoadingSkeleton()
            return@Box
        }

        if (ui.installedAddonCount == 0) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .padding(horizontal = layout.edgePadding),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                MythosMonogram(size = 64.dp)
                Spacer(Modifier.height(20.dp))
                Text("No addons installed", style = MaterialTheme.typography.headlineSmall)
                Spacer(Modifier.height(8.dp))
                Text(
                    "Install your own Stremio v3 HTTPS addon manifest to populate Home, Search, Details, and playback. Nothing is pre-installed.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MythosColors.TextSecondary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.widthIn(max = 420.dp),
                )
                Spacer(Modifier.height(18.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.widthIn(max = 420.dp),
                ) {
                    listOf("4K HDR Direct", "FFmpeg SW+", "Stremio v3", "Zero Tracking").forEach { tag ->
                        NetflixBadge(
                            label = tag,
                            backgroundColor = MythosColors.Mist,
                            borderColor = MythosColors.HairlineSubtle,
                        )
                    }
                }
                Spacer(Modifier.height(24.dp))
                Button(
                    onClick = onOpenAddons,
                    colors = ButtonDefaults.buttonColors(containerColor = tokens.accent, contentColor = Color.White),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 28.dp, vertical = 12.dp),
                ) {
                    Icon(Icons.Rounded.Extension, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Open Addons", style = MaterialTheme.typography.titleMedium)
                }
            }
            return@Box
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = layout.bottomContentPadding),
        ) {
            if (ui.heroes.isNotEmpty()) {
                item(key = "hero") {
                    val pagerState = rememberPagerState(pageCount = { ui.heroes.size })
                    val active = ui.heroes[pagerState.currentPage.coerceIn(ui.heroes.indices)]
                    val activeType = if (active.kind == MediaKind.SERIES) "series" else "movie"
                    val isWide = layout.isWideBillboard
                    val roundedHero = !isWide && prefs.heroStyle == HeroStyle.ROUNDED_CARD
                    val heroHeight = if (roundedHero) layout.heroHeight * 0.90f else layout.heroHeight
                    val (biasX, biasY) = SmartHeroFraming.computeAlignmentBias(
                        aspectWidth = 16,
                        aspectHeight = 9,
                        isWideViewport = isWide,
                    )

                    LaunchedEffect(ui.filter, ui.heroes.size) {
                        if (pagerState.currentPage >= ui.heroes.size) {
                            pagerState.scrollToPage(0)
                        }
                    }

                    LaunchedEffect(prefs.heroAutoAdvance, ui.heroes.size) {
                        if (prefs.heroAutoAdvance && ui.heroes.size > 1) {
                            while (true) {
                                delay(7_500)
                                val next = (pagerState.currentPage + 1) % ui.heroes.size
                                pagerState.animateScrollToPage(next)
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(
                                if (roundedHero) {
                                    Modifier
                                        .statusBarsPadding()
                                        .padding(horizontal = layout.edgePadding, vertical = 8.dp)
                                        .clip(RoundedCornerShape(18.dp))
                                        .border(0.75.dp, MythosColors.HairlineStrong, RoundedCornerShape(18.dp))
                                } else {
                                    Modifier
                                },
                            )
                            .height(heroHeight),
                    ) {
                        HorizontalPager(
                            state = pagerState,
                            key = { idx -> ui.heroes.getOrNull(idx)?.id ?: "hero_$idx" },
                            modifier = Modifier.fillMaxSize(),
                        ) { idx ->
                            val item = ui.heroes[idx]
                            MythosHeroArtwork(
                                backdropUrl = item.backdropUrl,
                                posterUrl = item.posterUrl,
                                contentDescription = item.title,
                                isWideViewport = isWide,
                                alignmentBiasX = biasX,
                                alignmentBiasY = biasY,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }

                        HeroAtmosphericScrim(
                            ambientTint = tokens.accent.copy(alpha = 0.24f),
                            isWideBillboard = isWide,
                        )

                        // Soft top-edge gradient keeps floating filter pills & icons razor-legible over bright posters
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(104.dp)
                                .align(Alignment.TopCenter)
                                .background(
                                    Brush.verticalGradient(
                                        0f to Color.Black.copy(alpha = 0.68f),
                                        1f to Color.Transparent,
                                    ),
                                ),
                        )

                        // Floating Top Header Bar
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .statusBarsPadding()
                                .padding(horizontal = layout.edgePadding, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (!layout.useSideRail) {
                                    MythosMonogram(size = 30.dp)
                                }
                                HomeFilter.entries.forEach { f ->
                                    val selected = ui.filter == f
                                    Text(
                                        text = f.label,
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        ),
                                        color = if (selected) Color.Black else Color.White,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(50))
                                            .background(if (selected) Color.White else Color.Black.copy(alpha = 0.44f))
                                            .border(
                                                0.75.dp,
                                                if (selected) Color.White else Color.White.copy(alpha = 0.26f),
                                                RoundedCornerShape(50),
                                            )
                                            .clickable { viewModel.setFilter(f) }
                                            .padding(horizontal = 14.dp, vertical = 6.dp),
                                    )
                                }
                            }

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (!layout.useSideRail) {
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(CircleShape)
                                            .background(Color.Black.copy(alpha = 0.44f))
                                            .border(0.75.dp, Color.White.copy(alpha = 0.18f), CircleShape)
                                            .clickable(onClick = onOpenSearch),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(Icons.Rounded.Search, contentDescription = "Search", tint = Color.White, modifier = Modifier.size(19.dp))
                                    }
                                }
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(RoundedCornerShape(7.dp))
                                        .background(Brush.linearGradient(listOf(tokens.accent, tokens.accentDeep)))
                                        .border(0.75.dp, Color.White.copy(alpha = 0.24f), RoundedCornerShape(7.dp))
                                        .clickable(onClick = onOpenProfiles),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(Icons.Rounded.Person, contentDescription = "Profiles", tint = Color.White, modifier = Modifier.size(18.dp))
                                }
                            }
                        }

                        // Billboard Content — Left-aligned on rotated tablet/landscape, centered on portrait phone
                        if (isWide) {
                            Column(
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .widthIn(max = 520.dp)
                                    .padding(start = layout.edgePadding, end = layout.edgePadding, bottom = 32.dp),
                                horizontalAlignment = Alignment.Start,
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    NetflixBadge(
                                        label = if (active.kind == MediaKind.SERIES) "SERIES" else "FILM",
                                        backgroundColor = tokens.accent.copy(alpha = 0.9f),
                                        borderColor = Color.Transparent,
                                    )
                                    if (active.year > 0) {
                                        NetflixBadge(label = active.year.toString())
                                    }
                                    if (active.rating > 0f) {
                                        NetflixBadge(
                                            label = "★ ${"%.1f".format(active.rating)}",
                                            contentColor = MythosColors.GoldRating,
                                        )
                                    }
                                }
                                Spacer(Modifier.height(10.dp))
                                MythosTitleLogo(
                                    title = active.title,
                                    logoUrl = active.logoUrl,
                                    alignment = Alignment.CenterStart,
                                    textAlign = TextAlign.Start,
                                    maxLogoHeight = if (layout.isShortLandscape) 64.dp else 94.dp,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                if (active.genres.isNotEmpty()) {
                                    Spacer(Modifier.height(8.dp))
                                    Text(
                                        text = active.genres.take(3).joinToString("  •  "),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MythosColors.TextPrimary.copy(alpha = 0.85f),
                                    )
                                }
                                if (active.overview.isNotBlank() && !layout.isShortLandscape) {
                                    Spacer(Modifier.height(8.dp))
                                    Text(
                                        text = active.overview,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MythosColors.TextSecondary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Spacer(Modifier.height(18.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    HeroPrimaryButton(
                                        label = "Play",
                                        icon = Icons.Rounded.PlayArrow,
                                        onClick = { onOpenDetails(activeType, active.id, true) },
                                        modifier = Modifier.widthIn(min = 136.dp),
                                    )
                                    HeroSecondaryButton(
                                        label = "More Info",
                                        icon = Icons.Rounded.Info,
                                        onClick = { onOpenDetails(activeType, active.id, false) },
                                        modifier = Modifier.widthIn(min = 148.dp),
                                    )
                                }
                            }

                            // Subtle bottom-right pager dots on widescreen billboard
                            if (ui.heroes.size > 1) {
                                Row(
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(end = layout.edgePadding, bottom = 36.dp),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    repeat(ui.heroes.size) { i ->
                                        val activeDot = i == pagerState.currentPage
                                        Box(
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .clickable {
                                                    heroScope.launch { pagerState.animateScrollToPage(i) }
                                                }
                                                .padding(vertical = 6.dp, horizontal = 1.dp),
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .height(4.dp)
                                                    .width(if (activeDot) 22.dp else 6.dp)
                                                    .clip(CircleShape)
                                                    .background(if (activeDot) tokens.accent else Color.White.copy(alpha = 0.34f)),
                                            )
                                        }
                                    }
                                }
                            }
                        } else {
                            // Portrait Phone Centered Netflix Billboard
                            Column(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp, vertical = 18.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    NetflixBadge(
                                        label = if (active.kind == MediaKind.SERIES) "SERIES" else "FILM",
                                        backgroundColor = tokens.accent.copy(alpha = 0.9f),
                                        borderColor = Color.Transparent,
                                    )
                                    if (active.year > 0) {
                                        NetflixBadge(label = active.year.toString())
                                    }
                                    if (active.rating > 0f) {
                                        NetflixBadge(
                                            label = "★ ${"%.1f".format(active.rating)}",
                                            contentColor = MythosColors.GoldRating,
                                        )
                                    }
                                }
                                Spacer(Modifier.height(10.dp))
                                MythosTitleLogo(
                                    title = active.title,
                                    logoUrl = active.logoUrl,
                                    alignment = Alignment.Center,
                                    textAlign = TextAlign.Center,
                                    maxLogoHeight = 76.dp,
                                    modifier = Modifier.fillMaxWidth(0.84f),
                                )
                                if (active.genres.isNotEmpty()) {
                                    Spacer(Modifier.height(8.dp))
                                    Text(
                                        text = active.genres.take(3).joinToString("  •  "),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MythosColors.TextPrimary.copy(alpha = 0.86f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Spacer(Modifier.height(16.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth().widthIn(max = 420.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    HeroPrimaryButton(
                                        label = "Play",
                                        icon = Icons.Rounded.PlayArrow,
                                        onClick = { onOpenDetails(activeType, active.id, true) },
                                        modifier = Modifier.weight(1f),
                                    )
                                    HeroSecondaryButton(
                                        label = "More Info",
                                        icon = Icons.Rounded.Info,
                                        onClick = { onOpenDetails(activeType, active.id, false) },
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                if (ui.heroes.size > 1) {
                                    Spacer(Modifier.height(12.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                        repeat(ui.heroes.size) { i ->
                                            val activeDot = i == pagerState.currentPage
                                            Box(
                                                modifier = Modifier
                                                    .clip(CircleShape)
                                                    .clickable {
                                                        heroScope.launch { pagerState.animateScrollToPage(i) }
                                                    }
                                                    .padding(vertical = 4.dp, horizontal = 1.dp),
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .height(4.dp)
                                                        .width(if (activeDot) 20.dp else 5.dp)
                                                        .clip(CircleShape)
                                                        .background(if (activeDot) tokens.accent else Color.White.copy(alpha = 0.34f)),
                                                )
                                            }
                                        }
                                    }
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
                            .statusBarsPadding(),
                    ) {
                        // Keep filter pills + Search + Profiles reachable even when a filter returns 0 catalogs!
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = layout.edgePadding, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (!layout.useSideRail) {
                                    MythosMonogram(size = 30.dp)
                                }
                                HomeFilter.entries.forEach { f ->
                                    val selected = ui.filter == f
                                    Text(
                                        text = f.label,
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        ),
                                        color = if (selected) Color.Black else Color.White,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(50))
                                            .background(if (selected) Color.White else MythosColors.Mist)
                                            .border(
                                                0.75.dp,
                                                if (selected) Color.White else MythosColors.HairlineSubtle,
                                                RoundedCornerShape(50),
                                            )
                                            .clickable { viewModel.setFilter(f) }
                                            .padding(horizontal = 14.dp, vertical = 6.dp),
                                    )
                                }
                            }
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (!layout.useSideRail) {
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(CircleShape)
                                            .background(MythosColors.Mist)
                                            .border(0.75.dp, Color.White.copy(alpha = 0.18f), CircleShape)
                                            .clickable(onClick = onOpenSearch),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(Icons.Rounded.Search, contentDescription = "Search", tint = Color.White, modifier = Modifier.size(19.dp))
                                    }
                                }
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(RoundedCornerShape(7.dp))
                                        .background(Brush.linearGradient(listOf(tokens.accent, tokens.accentDeep)))
                                        .border(0.75.dp, Color.White.copy(alpha = 0.24f), RoundedCornerShape(7.dp))
                                        .clickable(onClick = onOpenProfiles),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(Icons.Rounded.Person, contentDescription = "Profiles", tint = Color.White, modifier = Modifier.size(18.dp))
                                }
                            }
                        }

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = layout.edgePadding, vertical = 56.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text("No catalogs returned", style = MaterialTheme.typography.headlineSmall)
                            Spacer(Modifier.height(6.dp))
                            Text(
                                ui.errorMessage ?: "Your installed addons did not return browseable catalogs for this filter.",
                                style = MaterialTheme.typography.labelMedium,
                                color = MythosColors.TextMuted,
                                textAlign = TextAlign.Center,
                            )
                            Spacer(Modifier.height(16.dp))
                            Button(
                                onClick = { viewModel.refresh() },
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
            }

            if (ui.errorMessage != null && ui.rails.isNotEmpty()) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = layout.edgePadding, vertical = 10.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(MythosColors.Mist)
                            .border(0.75.dp, MythosColors.HairlineSubtle, RoundedCornerShape(10.dp))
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
                    Spacer(Modifier.height(22.dp))
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "Continue Watching",
                            style = MaterialTheme.typography.headlineSmall,
                            modifier = Modifier.padding(horizontal = layout.edgePadding),
                        )
                        Spacer(Modifier.height(12.dp))
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = layout.edgePadding),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            items(cwItems, key = { "${it.mediaId}_${it.episodeKey}" }) { rec ->
                                val pct = if (rec.durationMs > 0L) (rec.positionMs.toFloat() / rec.durationMs.toFloat()).coerceIn(0f, 1f) else 0f
                                val cachedMeta = viewModel.resolveCachedItem(rec.mediaId)
                                val displayLabel = when {
                                    rec.episodeKey.isNotBlank() && rec.episodeKey != "main" -> rec.episodeKey
                                    cachedMeta != null -> cachedMeta.title
                                    else -> rec.mediaId
                                }
                                val cwShape = RoundedCornerShape(10.dp)
                                Box(
                                    modifier = Modifier
                                        .width(layout.cwCardWidth)
                                        .aspectRatio(16f / 9f)
                                        .netflixPress { onOpenDetails(rec.genreTag.ifBlank { "movie" }, rec.mediaId, false) }
                                        .clip(cwShape)
                                        .background(MythosColors.Abyss)
                                        .border(0.75.dp, MythosColors.HairlineSubtle, cwShape),
                                ) {
                                    cachedMeta?.let { m ->
                                        AsyncImage(
                                            model = ImageUrlUpgrader.upgrade(m.backdropUrl ?: m.posterUrl, preferHighResBackdrop = true),
                                            contentDescription = m.title,
                                            contentScale = ContentScale.Crop,
                                            alignment = BiasAlignment(0f, -0.55f),
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                    }
                                    Box(
                                        Modifier.fillMaxSize().background(
                                            Brush.verticalGradient(
                                                0f to Color.Black.copy(alpha = 0.22f),
                                                0.55f to Color.Black.copy(alpha = 0.14f),
                                                1f to Color.Black.copy(alpha = 0.90f),
                                            ),
                                        ),
                                    )
                                    // Authentic Netflix centered Play ring
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.Center)
                                            .offset(y = (-6).dp)
                                            .size(40.dp)
                                            .clip(CircleShape)
                                            .background(Color.Black.copy(alpha = 0.56f))
                                            .border(1.5.dp, Color.White.copy(alpha = 0.9f), CircleShape),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(Icons.Rounded.PlayArrow, contentDescription = "Resume", tint = Color.White, modifier = Modifier.size(22.dp))
                                    }
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(6.dp)
                                            .clip(CircleShape)
                                            .background(Color.Black.copy(alpha = 0.68f))
                                            .border(0.5.dp, Color.White.copy(alpha = 0.16f), CircleShape)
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
                                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                                                color = tokens.accent,
                                            )
                                        }
                                        if (prefs.cwShowTitle) {
                                            Text(
                                                text = displayLabel,
                                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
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
                Spacer(Modifier.height(26.dp))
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
private fun HeroPrimaryButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .netflixPress(pressedScale = 0.96f, onClick = onClick)
            .clip(RoundedCornerShape(6.dp))
            .background(Color.White)
            .padding(horizontal = 22.dp, vertical = 11.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = Color.Black, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(4.dp))
        Text(label, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = Color.Black)
    }
}

@Composable
private fun HeroSecondaryButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .netflixPress(pressedScale = 0.96f, onClick = onClick)
            .clip(RoundedCornerShape(6.dp))
            .background(Color(0xFF282830).copy(alpha = 0.78f))
            .border(0.75.dp, Color.White.copy(alpha = 0.24f), RoundedCornerShape(6.dp))
            .padding(horizontal = 20.dp, vertical = 11.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(6.dp))
        Text(label, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold), color = Color.White)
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
    val layout = LocalMythosLayout.current
    val isTopRanked = rail.style == RailStyle.TOP_RANKED && !landscape
    val cardWidth = if (landscape) layout.landscapeCardWidth else layout.posterWidth

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(horizontal = layout.edgePadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (isTopRanked) {
                NetflixBadge(
                    label = "TOP ${rail.items.size.coerceAtMost(10)}",
                    backgroundColor = tokens.accent,
                    borderColor = Color.Transparent,
                )
            }
            Column {
                Text(
                    text = rail.title,
                    style = MaterialTheme.typography.headlineSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (showAccentUnderline) {
                    Spacer(Modifier.height(4.dp))
                    Box(modifier = Modifier.width(34.dp).height(2.dp).background(tokens.accent))
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        LazyRow(
            contentPadding = PaddingValues(horizontal = layout.edgePadding),
            horizontalArrangement = Arrangement.spacedBy(if (isTopRanked) 18.dp else 10.dp),
        ) {
            itemsIndexed(rail.items, key = { i, it -> "${rail.id}_${it.id}_$i" }) { index, item ->
                val img = if (landscape) (item.backdropUrl ?: item.posterUrl) else (item.posterUrl ?: item.backdropUrl)
                if (isTopRanked) {
                    Box(contentAlignment = Alignment.BottomStart) {
                        TopTenRankNumeral(
                            rank = index + 1,
                            fontSize = if (layout.isExpanded) 108.sp else 86.sp,
                            modifier = Modifier
                                .offset(x = 0.dp, y = 10.dp)
                                .zIndex(0f),
                        )
                        MythosPosterCard(
                            title = item.title,
                            imageUrl = img,
                            landscape = false,
                            rating = item.rating,
                            onClick = { onItemClick(item) },
                            modifier = Modifier
                                .padding(start = if (index >= 9) 56.dp else 36.dp)
                                .width(cardWidth)
                                .zIndex(1f),
                        )
                    }
                } else {
                    MythosPosterCard(
                        title = item.title,
                        imageUrl = img,
                        landscape = landscape,
                        rating = item.rating,
                        onClick = { onItemClick(item) },
                        modifier = Modifier.width(cardWidth),
                    )
                }
            }
        }
    }
}
