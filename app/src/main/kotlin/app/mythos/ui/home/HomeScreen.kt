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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.hilt.navigation.compose.hiltViewModel
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.size.Precision
import app.mythos.core.designsystem.components.HairlineProgressBar
import app.mythos.core.designsystem.components.HeroAtmosphericScrim
import app.mythos.core.designsystem.components.HomeLoadingSkeleton
import app.mythos.core.designsystem.components.MythosHeroArtwork
import app.mythos.core.designsystem.components.MythosMonogram
import app.mythos.core.designsystem.components.MythosPosterCard
import app.mythos.core.designsystem.components.MythosTitleLogo
import app.mythos.core.designsystem.components.NetflixBadge
import app.mythos.core.designsystem.components.PortraitSafeLandscapeArtwork
import app.mythos.core.designsystem.components.SmartHeroFraming
import app.mythos.core.designsystem.components.TopTenRankNumeral
import app.mythos.core.designsystem.components.netflixPress
import app.mythos.core.designsystem.theme.LocalMythosLayout
import app.mythos.core.designsystem.theme.LocalMythosTokens
import app.mythos.core.designsystem.theme.MythosColors
import app.mythos.core.model.ArtworkPolicy
import app.mythos.core.model.CatalogRail
import app.mythos.core.model.CollectionFolder
import app.mythos.core.model.HeroStyle
import app.mythos.core.model.HomeCollection
import app.mythos.core.model.MediaItem
import app.mythos.core.model.MediaKind
import app.mythos.core.model.PosterShape
import app.mythos.core.model.RailStyle
import app.mythos.core.preferences.MythosAppPreferences
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * Cinema-grade Netflix Home Screen — adaptive across phone portrait, phone landscape,
 * and rotated tablets (left-aligned widescreen billboard on tablet, centered poster
 * card/full-bleed hero on phone, clean borderless poster wall, curated Top catalog).
 * Loads strictly from user-installed enabled addons (ZERO default addons, ZERO demo content).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(
    prefs: MythosAppPreferences,
    homeReselectTick: Int = 0,
    onOpenDetails: (type: String, id: String, autoOpenSources: Boolean, sourceAddonId: String) -> Unit,
    onOpenCollectionFolder: (collectionId: String, folderId: String) -> Unit = { _, _ -> },
    onOpenAddons: () -> Unit,
    onOpenSearch: () -> Unit,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val ui by viewModel.state.collectAsStateWithLifecycle()
    val cwItems by viewModel.continueWatching.collectAsStateWithLifecycle()
    val libraryMap by viewModel.libraryByMediaId.collectAsStateWithLifecycle()
    val loadingMoreRails by viewModel.loadingMoreRails.collectAsStateWithLifecycle()
    val exhaustedRails by viewModel.exhaustedRails.collectAsStateWithLifecycle()
    val tokens = LocalMythosTokens.current
    val layout = LocalMythosLayout.current
    val heroScope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val pinnedCollections = remember(prefs.homeCollections) {
        prefs.homeCollections.filter { it.pinToTop && it.folders.isNotEmpty() }
    }
    val regularCollections = remember(prefs.homeCollections) {
        prefs.homeCollections.filter { !it.pinToTop && it.folders.isNotEmpty() }
    }

    LaunchedEffect(prefs.activeProfileId) {
        viewModel.setProfile(prefs.activeProfileId)
    }

    LaunchedEffect(prefs.catalogConfig) {
        viewModel.setCatalogConfig(prefs.catalogConfig)
    }

    LaunchedEffect(prefs.tmdbApiKey, prefs.customCatalogs) {
        viewModel.setTmdbCatalogOptions(
            apiKey = prefs.tmdbApiKey,
            customSpecs = prefs.customCatalogs,
        )
    }

    LaunchedEffect(homeReselectTick) {
        if (viewModel.consumeReselectTick(homeReselectTick) && listState.layoutInfo.totalItemsCount > 0) {
            listState.animateScrollToItem(0)
        }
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
                    "Install your own Stremio v3 addon manifest (HTTP or HTTPS) to populate Home, Search, Details, and playback. Nothing is pre-installed and metadata comes strictly from your addons.",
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
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = layout.bottomContentPadding),
        ) {
            if (ui.heroes.isNotEmpty()) {
                item(key = "hero") {
                    val pagerState = rememberPagerState(pageCount = { ui.heroes.size })
                    val active = ui.heroes[pagerState.currentPage.coerceIn(ui.heroes.indices)]
                    val activeType = when (active.kind) {
                        MediaKind.ANIME -> "anime"
                        MediaKind.SERIES -> "series"
                        else -> "movie"
                    }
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

                    val heroVisible by remember(listState) {
                        androidx.compose.runtime.derivedStateOf { listState.firstVisibleItemIndex == 0 }
                    }

                    LaunchedEffect(prefs.heroAutoAdvance, ui.heroes.size, heroVisible, pagerState.isScrollInProgress) {
                        if (prefs.heroAutoAdvance && ui.heroes.size > 1 && heroVisible && !pagerState.isScrollInProgress) {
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
                                        .padding(horizontal = layout.edgePadding)
                                        .padding(top = 10.dp, bottom = 6.dp)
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
                                alignmentBiasX = if (isWide) biasX else 0f,
                                alignmentBiasY = biasY,
                                mediaId = item.id,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }

                        HeroAtmosphericScrim(
                            ambientTint = tokens.accent.copy(alpha = 0.24f),
                            isWideBillboard = isWide,
                        )

                        // Billboard Content — Left-aligned on rotated tablet/landscape, centered on portrait phone
                        if (isWide) {
                            Column(
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .widthIn(max = 520.dp)
                                    .padding(
                                        start = layout.edgePadding,
                                        end = layout.edgePadding,
                                        bottom = if (layout.isShortLandscape) 20.dp else 32.dp,
                                    ),
                                horizontalAlignment = Alignment.Start,
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    NetflixBadge(
                                        label = when (active.kind) {
                                            MediaKind.ANIME -> "ANIME"
                                            MediaKind.SERIES -> "SERIES"
                                            else -> "FILM"
                                        },
                                        backgroundColor = tokens.accent.copy(alpha = 0.9f),
                                        borderColor = Color.Transparent,
                                    )
                                    if (active.year > 0) {
                                        NetflixBadge(label = active.year.toString())
                                    }
                                    if (active.rating > 0f) {
                                        NetflixBadge(
                                            label = "★ ${String.format(Locale.US, "%.1f", active.rating)}",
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
                                    maxLogoHeight = if (layout.isShortLandscape) 56.dp else 94.dp,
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
                                        onClick = { onOpenDetails(activeType, active.id, true, active.sourceId) },
                                        modifier = Modifier.widthIn(min = 136.dp),
                                    )
                                    HeroSecondaryButton(
                                        label = "More Info",
                                        icon = Icons.Rounded.Info,
                                        onClick = { onOpenDetails(activeType, active.id, false, active.sourceId) },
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
                                    .padding(horizontal = 20.dp)
                                    .padding(top = 12.dp, bottom = 20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    NetflixBadge(
                                        label = when (active.kind) {
                                            MediaKind.ANIME -> "ANIME"
                                            MediaKind.SERIES -> "SERIES"
                                            else -> "FILM"
                                        },
                                        backgroundColor = tokens.accent.copy(alpha = 0.9f),
                                        borderColor = Color.Transparent,
                                    )
                                    if (active.year > 0) {
                                        NetflixBadge(label = active.year.toString())
                                    }
                                    if (active.rating > 0f) {
                                        NetflixBadge(
                                            label = "★ ${String.format(Locale.US, "%.1f", active.rating)}",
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
                                        textAlign = TextAlign.Center,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                if (active.overview.isNotBlank()) {
                                    Spacer(Modifier.height(8.dp))
                                    Text(
                                        text = active.overview,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MythosColors.TextSecondary,
                                        textAlign = TextAlign.Center,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 6.dp),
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
                                        onClick = { onOpenDetails(activeType, active.id, true, active.sourceId) },
                                        modifier = Modifier.weight(1f),
                                    )
                                    HeroSecondaryButton(
                                        label = "More Info",
                                        icon = Icons.Rounded.Info,
                                        onClick = { onOpenDetails(activeType, active.id, false, active.sourceId) },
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
                            .statusBarsPadding()
                            .padding(horizontal = layout.edgePadding, vertical = 72.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            if (ui.allCatalogsHidden) "All catalogs are hidden" else "No catalogs returned",
                            style = MaterialTheme.typography.headlineSmall,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            when {
                                ui.allCatalogsHidden -> "Re-enable one or more catalogs in Settings → Home & Catalogs."
                                else -> ui.errorMessage ?: "Your installed addons did not return browseable catalogs yet."
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = MythosColors.TextMuted,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(16.dp))
                        Button(
                            onClick = { viewModel.refresh(forceRefresh = true) },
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

            if (ui.errorMessage != null && ui.rails.isNotEmpty()) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = layout.edgePadding, vertical = 10.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(MythosColors.Mist)
                            .border(0.75.dp, MythosColors.HairlineSubtle, RoundedCornerShape(10.dp))
                            .clickable { viewModel.refresh(forceRefresh = true) }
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
                                val cachedMeta = viewModel.resolveCachedItem(rec.mediaId, libraryMap)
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
                                        .netflixPress { onOpenDetails(rec.genreTag.ifBlank { "movie" }, rec.mediaId, false, "") }
                                        .clip(cwShape)
                                        .background(tokens.surfaceColor)
                                        .border(0.75.dp, MythosColors.HairlineSubtle, cwShape),
                                ) {
                                    cachedMeta?.let { m ->
                                        PortraitSafeLandscapeArtwork(
                                            landscapeUrl = m.backdropUrl?.takeIf { ArtworkPolicy.hasRealBackdrop(it, m.posterUrl) },
                                            fallbackBackdropUrl = null,
                                            fallbackPosterUrl = m.posterUrl,
                                            contentDescription = m.title,
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                    }
                                    Box(
                                        Modifier.fillMaxSize().background(
                                            Brush.verticalGradient(
                                                0f to Color.Black.copy(alpha = 0.10f),
                                                0.55f to Color.Black.copy(alpha = 0.08f),
                                                1f to Color.Black.copy(alpha = 0.70f),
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

            items(pinnedCollections, key = { "col_top_${it.id}" }) { collection ->
                Spacer(Modifier.height(24.dp))
                CollectionVaultRow(
                    collection = collection,
                    onFolderClick = { folderId -> onOpenCollectionFolder(collection.id, folderId) },
                )
            }

            items(ui.rails, key = { it.id }) { rail ->
                Spacer(Modifier.height(26.dp))
                AddonCatalogRail(
                    rail = rail,
                    showAccentUnderline = prefs.catalogAccentUnderline,
                    landscape = prefs.landscapeGrid,
                    isLoadingMore = rail.id in loadingMoreRails,
                    canLoadMore = prefs.catalogConfig.maxItemsPerRail == 0 &&
                        rail.style != RailStyle.TOP_RANKED &&
                        rail.id !in exhaustedRails &&
                        rail.items.size >= 10,
                    onLoadMore = { viewModel.loadMoreForRail(rail.id) },
                    onItemClick = { item ->
                        val t = when (item.kind) {
                            MediaKind.ANIME -> "anime"
                            MediaKind.SERIES -> "series"
                            else -> "movie"
                        }
                        onOpenDetails(t, item.id, false, item.sourceId)
                    },
                )
            }

            items(regularCollections, key = { "col_reg_${it.id}" }) { collection ->
                Spacer(Modifier.height(26.dp))
                CollectionVaultRow(
                    collection = collection,
                    onFolderClick = { folderId -> onOpenCollectionFolder(collection.id, folderId) },
                )
            }
        }
    }
}

@Composable
private fun CollectionVaultRow(
    collection: HomeCollection,
    onFolderClick: (folderId: String) -> Unit,
) {
    val tokens = LocalMythosTokens.current
    val layout = LocalMythosLayout.current
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(horizontal = layout.edgePadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            NetflixBadge(
                label = "VAULT",
                backgroundColor = tokens.accent.copy(alpha = 0.20f),
                borderColor = tokens.accent.copy(alpha = 0.45f),
                contentColor = tokens.accent,
            )
            Text(
                text = collection.title,
                style = MaterialTheme.typography.headlineSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.height(12.dp))
        LazyRow(
            contentPadding = PaddingValues(horizontal = layout.edgePadding),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(collection.folders, key = { "col_${collection.id}_fld_${it.id}" }) { folder ->
                CollectionFolderTile(
                    folder = folder,
                    onClick = { onFolderClick(folder.id) },
                )
            }
        }
    }
}

@Composable
private fun CollectionFolderTile(
    folder: CollectionFolder,
    onClick: () -> Unit,
) {
    val tokens = LocalMythosTokens.current
    val layout = LocalMythosLayout.current
    val context = LocalContext.current
    val (tileWidth, aspectRatio) = when (folder.tileShape) {
        PosterShape.LANDSCAPE -> layout.landscapeCardWidth to (16f / 9f)
        PosterShape.POSTER -> layout.posterWidth to (2f / 3f)
        PosterShape.SQUARE -> (layout.posterWidth * 1.10f) to 1f
    }
    val shape = RoundedCornerShape(14.dp)
    val coverReq = remember(folder.coverImageUrl) {
        folder.coverImageUrl?.takeIf { it.isNotBlank() }?.let { url ->
            ImageRequest.Builder(context).data(url).size(640, 640).precision(Precision.INEXACT).build()
        }
    }
    val monogram = remember(folder.title) {
        folder.title.trim().split(" ").take(2).mapNotNull { it.firstOrNull()?.uppercaseChar() }.joinToString("").ifBlank { "V" }
    }

    Column(
        modifier = Modifier.width(tileWidth),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(aspectRatio)
                .netflixPress(onClick = onClick)
                .clip(shape)
                .background(tokens.surfaceColor)
                .border(0.75.dp, MythosColors.HairlineStrong, shape),
            contentAlignment = Alignment.Center,
        ) {
            if (coverReq != null) {
                AsyncImage(
                    model = coverReq,
                    contentDescription = folder.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0f to Color.Transparent,
                                1f to Color.Black.copy(alpha = 0.45f),
                            ),
                        ),
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    tokens.accent.copy(alpha = 0.28f),
                                    tokens.surfaceColor,
                                    tokens.mistColor,
                                ),
                            ),
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = folder.coverEmoji?.takeIf { it.isNotBlank() } ?: monogram,
                        style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Bold),
                        color = if (folder.coverEmoji.isNullOrBlank()) tokens.accent else Color.White,
                    )
                }
            }
            if (folder.sources.size > 1) {
                Text(
                    text = "${folder.sources.size}",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                    color = Color.White,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(7.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.68f))
                        .border(0.6.dp, Color.White.copy(alpha = 0.22f), CircleShape)
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
        }
        if (!folder.hideTitle) {
            Text(
                text = folder.title,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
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
        Text(
            label,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = Color.Black,
            maxLines = 1,
            softWrap = false,
        )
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
            .padding(horizontal = 16.dp, vertical = 11.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(6.dp))
        Text(
            label,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            color = Color.White,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
private fun AddonCatalogRail(
    rail: CatalogRail,
    showAccentUnderline: Boolean,
    landscape: Boolean,
    isLoadingMore: Boolean = false,
    canLoadMore: Boolean = false,
    onLoadMore: () -> Unit = {},
    onItemClick: (MediaItem) -> Unit,
) {
    val tokens = LocalMythosTokens.current
    val layout = LocalMythosLayout.current
    val rowState = rememberLazyListState()
    LaunchedEffect(rowState, canLoadMore, rail.items.size) {
        if (!canLoadMore) return@LaunchedEffect
        snapshotFlow {
            val info = rowState.layoutInfo
            val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: -1
            lastVisible to info.totalItemsCount
        }.collect { (lastVisible, total) ->
            if (total > 0 && lastVisible >= total - 5) {
                onLoadMore()
            }
        }
    }
    val isTopRanked = rail.style == RailStyle.TOP_RANKED
    val isWideShowcase = rail.style == RailStyle.WIDE_SHOWCASE
    val isNativeLandscape = rail.posterShape == PosterShape.LANDSCAPE
    val isNativeSquare = rail.posterShape == PosterShape.SQUARE
    val effectiveLandscape = !isTopRanked && (isWideShowcase || isNativeLandscape || (landscape && !isNativeSquare))
    val effectiveSquare = !isTopRanked && isNativeSquare && !effectiveLandscape
    val cardWidth = when {
        effectiveLandscape -> layout.landscapeCardWidth
        effectiveSquare -> (layout.posterWidth * 1.12f)
        else -> layout.posterWidth
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(horizontal = layout.edgePadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (isTopRanked) {
                NetflixBadge(
                    label = "TOP",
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
                rail.subtitle?.takeIf { it.isNotBlank() }?.let { sub ->
                    Text(
                        text = sub,
                        style = MaterialTheme.typography.labelSmall,
                        color = MythosColors.TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (showAccentUnderline) {
                    Spacer(Modifier.height(4.dp))
                    Box(modifier = Modifier.width(34.dp).height(2.dp).background(tokens.accent))
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        LazyRow(
            state = rowState,
            contentPadding = PaddingValues(horizontal = layout.edgePadding),
            horizontalArrangement = Arrangement.spacedBy(if (isTopRanked) 18.dp else 10.dp),
        ) {
            itemsIndexed(rail.items, key = { i, it -> "${rail.id}_${it.id}_$i" }) { index, item ->
                val itemIsLandscape = effectiveLandscape ||
                    (!isTopRanked && (item.posterShape == PosterShape.LANDSCAPE || (item.posterUrl.isNullOrBlank() && ArtworkPolicy.hasRealBackdrop(item.backdropUrl, item.posterUrl))))
                val itemIsSquare = !isTopRanked && !itemIsLandscape && (effectiveSquare || item.posterShape == PosterShape.SQUARE)
                val img = if (itemIsLandscape) {
                    item.backdropUrl?.takeIf { ArtworkPolicy.hasRealBackdrop(it, item.posterUrl) }
                        ?: item.posterUrl
                } else {
                    item.posterUrl ?: item.backdropUrl
                }
                if (isTopRanked) {
                    Box(contentAlignment = Alignment.BottomStart) {
                        TopTenRankNumeral(
                            rank = index + 1,
                            fontSize = if (layout.isExpanded) 110.sp else 88.sp,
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
                            topEndOverlay = if (item.rating > 0f) {
                                {
                                    Text(
                                        text = "★ ${String.format(Locale.US, "%.1f", item.rating)}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                                        color = MythosColors.GoldRating,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(Color.Black.copy(alpha = 0.72f))
                                            .border(0.6.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(6.dp))
                                            .padding(horizontal = 5.dp, vertical = 2.dp),
                                    )
                                }
                            } else null,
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
                        landscape = itemIsLandscape,
                        aspectRatioOverride = if (itemIsSquare) 1f else null,
                        rating = item.rating,
                        onClick = { onItemClick(item) },
                        modifier = Modifier.width(if (itemIsLandscape) layout.landscapeCardWidth else cardWidth),
                    )
                }
            }
            if (isLoadingMore) {
                item(key = "${rail.id}_loading_more") {
                    Box(
                        modifier = Modifier
                            .width(64.dp)
                            .height(if (effectiveLandscape) (layout.landscapeCardWidth * 9f / 16f) else (cardWidth * 1.5f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(
                            color = tokens.accent,
                            strokeWidth = 2.5.dp,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }
            }
        }
    }
}
