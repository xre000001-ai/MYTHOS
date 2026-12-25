package app.mythos.ui.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CollectionsBookmark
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
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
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
import coil3.DrawableImage
import coil3.compose.AsyncImage
import coil3.gif.repeatCount
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.size.Precision
import coil3.size.Scale
import coil3.size.Size
import androidx.hilt.navigation.compose.hiltViewModel
import app.mythos.core.designsystem.components.HairlineProgressBar
import app.mythos.core.designsystem.components.HeroAtmosphericScrim
import app.mythos.core.designsystem.components.HomeLoadingSkeleton
import app.mythos.core.designsystem.components.ImageUrlUpgrader
import app.mythos.core.designsystem.components.MythosHeroArtwork
import app.mythos.core.designsystem.components.MythosMonogram
import app.mythos.core.designsystem.components.MythosPosterCard
import app.mythos.core.designsystem.components.MythosTitleLogo
import app.mythos.core.designsystem.components.PortraitSafeLandscapeArtwork
import app.mythos.core.designsystem.components.SmartHeroFraming
import app.mythos.core.designsystem.components.mythosCardDepth
import app.mythos.core.designsystem.components.netflixPress
import app.mythos.core.designsystem.components.rememberMythosShimmerBrush
import app.mythos.core.designsystem.theme.LocalMythosLayout
import app.mythos.core.designsystem.theme.LocalMythosTokens
import app.mythos.core.designsystem.theme.MythosColors
import app.mythos.core.model.ArtworkPolicy
import app.mythos.core.model.CatalogRail
import app.mythos.core.model.CollectionTileShape
import app.mythos.core.model.CwCardStyle
import app.mythos.core.model.CwClickAction
import app.mythos.core.model.CwSortMode
import app.mythos.core.model.GlobalPosterShapeMode
import app.mythos.core.model.NuvioBehaviorPolicies
import app.mythos.ui.components.HeroTrailerLayer
import app.mythos.ui.components.HeroTrailerMuteChip
import app.mythos.core.model.HeroStyle
import app.mythos.core.model.MediaItem
import app.mythos.core.model.MediaKind
import app.mythos.core.model.routeMediaType
import app.mythos.core.model.MythosCollectionFolder
import app.mythos.core.model.MythosCollectionSpec
import app.mythos.core.model.NuvioCollectionCodec
import app.mythos.core.model.NuvioExtendedSettings
import app.mythos.core.model.PosterShape
import app.mythos.core.model.RailStyle
import app.mythos.core.preferences.MythosAppPreferences
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.Locale

/**
 * Ultra-minimal modern cinema Home Screen — floating translucent top filter bar,
 * editorial hero billboard with whisper-clean metadata and pill actions, and a calm
 * borderless poster wall. Loads strictly from user-installed enabled addons.
 */
@Composable
fun HomeScreen(
    prefs: MythosAppPreferences,
    homeReselectTick: Int = 0,
    onOpenDetails: (type: String, id: String, autoOpenSources: Boolean, sourceAddonId: String) -> Unit,
    onOpenAddons: () -> Unit,
    onOpenCollectionFolder: (collectionId: String, folderId: String) -> Unit = { _, _ -> },
    onOpenSettings: () -> Unit = {},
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
    val ext = prefs.extended
    var resumeBannerDismissed by rememberSaveable { mutableStateOf(false) }
    val currentYear = remember { Calendar.getInstance().get(Calendar.YEAR) }
    val pinnedCollections = remember(ext.collections) {
        ext.collections.filter { it.pinAboveCatalogs }.distinctBy { it.id }
    }
    val standardCollections = remember(ext.collections) {
        ext.collections.filterNot { it.pinAboveCatalogs }.distinctBy { it.id }
    }
    val homeContext = LocalContext.current
    val sortedCwItems = remember(
        cwItems,
        libraryMap,
        ext.cwSortMode,
        ext.trackingCwWindowDays,
        ext.cwNextUpFromFurthest,
        ext.cwShowUnairedNextUp,
        ext.cwShowPremieres,
    ) {
        val nowMs = System.currentTimeMillis()
        val windowDays = ext.trackingCwWindowDays.coerceAtLeast(0)
        val windowed = if (windowDays > 0) {
            val cutoffMs = nowMs - (windowDays.toLong() * 86_400_000L)
            cwItems.filter { it.updatedAtEpochMs >= cutoffMs }
        } else {
            cwItems
        }
        // Group per series when cwNextUpFromFurthest is enabled (pick furthest S/E instead of latest timestamp)
        val deduped = if (ext.cwNextUpFromFurthest) {
            windowed.groupBy { it.mediaId }.values.map { entries ->
                entries.maxWithOrNull(
                    compareBy<app.mythos.core.database.WatchProgressEntity> {
                        val se = NuvioBehaviorPolicies.parseSeasonEpisode(it.episodeKey)
                        (se?.first ?: 0) * 10_000 + (se?.second ?: 0)
                    }.thenBy { it.updatedAtEpochMs },
                ) ?: entries.first()
            }
        } else {
            windowed
        }
        // Filter out unaired episodes when cwShowUnairedNextUp is false (exact NuvioTV PR #5391 check)
        val airedFiltered = if (!ext.cwShowUnairedNextUp) {
            deduped.filter { rec ->
                if (rec.episodeKey.isBlank() || rec.episodeKey == "main") return@filter true
                val ep = viewModel.resolveEpisodeMeta(rec.mediaId, rec.episodeKey) ?: return@filter true
                NuvioBehaviorPolicies.isEpisodeAired(ep.airDate, nowMs)
            }
        } else {
            deduped
        }
        // Optional never-watched S01E01 premieres within 7-day window (NuvioTV PR #5062)
        val withPremieres = if (ext.cwShowPremieres) {
            val existingIds = airedFiltered.map { it.mediaId }.toSet()
            val premiereRows = libraryMap.values
                .asSequence()
                .filter { it.mediaId !in existingIds && (it.kind.equals("series", true) || it.kind.equals("anime", true)) }
                .mapNotNull { lib ->
                    val cached = viewModel.resolveCachedItem(lib.mediaId, libraryMap) ?: return@mapNotNull null
                    val s1e1 = cached.seasons.firstOrNull { it.number == 1 }?.episodes?.firstOrNull { it.episodeNumber == 1 } ?: return@mapNotNull null
                    if (!NuvioBehaviorPolicies.isWithinPremiereWindow(s1e1.airDate, nowMs)) return@mapNotNull null
                    if (!ext.cwShowUnairedNextUp && !NuvioBehaviorPolicies.isEpisodeAired(s1e1.airDate, nowMs)) return@mapNotNull null
                    app.mythos.core.database.WatchProgressEntity(
                        profileId = lib.profileId,
                        mediaId = lib.mediaId,
                        episodeKey = "S01E01",
                        positionMs = 0L,
                        durationMs = 0L,
                        updatedAtEpochMs = lib.addedAtEpochMs,
                        isWatched = false,
                        lastStreamUrl = "",
                        genreTag = lib.kind.ifBlank { "series" },
                    )
                }
                .take(4)
                .toList()
            airedFiltered + premiereRows
        } else {
            airedFiltered
        }
        when (ext.cwSortMode) {
            CwSortMode.DEFAULT -> withPremieres
            CwSortMode.STREAMING -> withPremieres.sortedByDescending {
                if (it.durationMs > 0L) it.positionMs.toFloat() / it.durationMs.toFloat() else 0f
            }
            CwSortMode.SPLIT_UPCOMING -> withPremieres.sortedByDescending { it.episodeKey.isNotBlank() && it.episodeKey != "main" }
        }
    }
    LaunchedEffect(ext.episodeReleaseAlertsEnabled, sortedCwItems.size) {
        if (ext.episodeReleaseAlertsEnabled) {
            viewModel.checkEpisodeReleaseAlerts(homeContext, true, sortedCwItems)
        }
    }
    val visibleRails = remember(ui.rails, ext.hideUnreleasedContent, ext.followAddonsOrder, prefs.addonOrder, currentYear) {
        val base = if (ext.hideUnreleasedContent) {
            ui.rails.mapNotNull { rail ->
                val filtered = rail.items.filter { it.year <= 0 || it.year <= currentYear }
                if (filtered.isEmpty()) null else rail.copy(items = filtered)
            }
        } else {
            ui.rails
        }
        if (ext.followAddonsOrder && prefs.addonOrder.isNotEmpty()) {
            val rank = prefs.addonOrder.withIndex().associate { (i, id) -> id to i }
            base.sortedBy { rail ->
                val aid = rail.items.firstOrNull()?.sourceId.orEmpty()
                rank[aid] ?: Int.MAX_VALUE
            }
        } else {
            base
        }.distinctBy { it.id }
    }
    val heroItems = remember(ui.heroes, prefs.catalogConfig.heroBackdropsOnly) {
        if (prefs.catalogConfig.heroBackdropsOnly) {
            ui.heroes.filter { ArtworkPolicy.hasRealBackdrop(it.backdropUrl, it.posterUrl) }.ifEmpty { ui.heroes }
        } else {
            ui.heroes
        }
    }
    val heroAmbientColors = remember { mutableStateMapOf<String, Color>() }
    var activeHeroId by remember { mutableStateOf<String?>(null) }
    val targetAmbientColor = when {
        !prefs.dynamicBackground -> Color.Transparent
        else -> activeHeroId?.let { heroAmbientColors[it] } ?: tokens.accent
    }
    val animatedAmbientColor by animateColorAsState(
        targetValue = targetAmbientColor,
        animationSpec = tween(durationMillis = 550),
        label = "homeDynamicAmbient",
    )

    LaunchedEffect(prefs.activeProfileId) {
        viewModel.setProfile(prefs.activeProfileId)
    }

    LaunchedEffect(prefs.catalogConfig) {
        viewModel.setCatalogConfig(prefs.catalogConfig)
    }

    LaunchedEffect(prefs.tmdbApiKey, prefs.enabledUpgradedCatalogs, prefs.customCatalogs) {
        viewModel.setTmdbCatalogOptions(
            apiKey = prefs.tmdbApiKey,
            upgradedKeys = prefs.enabledUpgradedCatalogs,
            customSpecs = prefs.customCatalogs,
        )
    }

    LaunchedEffect(homeReselectTick, ext.keepHomeFocused) {
        if (viewModel.consumeReselectTick(homeReselectTick) && !ext.keepHomeFocused && listState.layoutInfo.totalItemsCount > 0) {
            listState.animateScrollToItem(0)
        }
    }

    // Keep the viewport pinned at index 0 when Hero (or Continue Watching) loads above locally cached Collections.
    val hasHeroSlot = ext.showHeroSection && (heroItems.isNotEmpty() || (ui.loading && !ui.allCatalogsHidden))
    var hadHeroBefore by remember(ui.filter) { mutableStateOf(ext.showHeroSection && heroItems.isNotEmpty()) }
    var userScrolledDown by remember(ui.filter) { mutableStateOf(false) }
    LaunchedEffect(listState.isScrollInProgress, listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset) {
        if (listState.isScrollInProgress && (listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0)) {
            userScrolledDown = true
        }
    }
    LaunchedEffect(ext.showHeroSection, heroItems.isNotEmpty()) {
        val hasHeroNow = ext.showHeroSection && heroItems.isNotEmpty()
        if (hasHeroNow && !hadHeroBefore && !userScrolledDown) {
            listState.scrollToItem(0)
        }
        hadHeroBefore = hasHeroNow
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent),
    ) {
        val hasRenderableCollections = pinnedCollections.isNotEmpty() || standardCollections.isNotEmpty()
        if (ui.loading && ui.rails.isEmpty() && !hasRenderableCollections) {
            HomeLoadingSkeleton()
            return@Box
        }

        if (ui.installedAddonCount == 0 && !hasRenderableCollections) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .padding(horizontal = layout.edgePadding),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                MythosMonogram(size = 52.dp)
                Spacer(Modifier.height(18.dp))
                Text(
                    "Ready to stream",
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = Color.White,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "Add a Stremio manifest to populate your catalog.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MythosColors.TextMuted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.widthIn(max = 320.dp),
                )
                Spacer(Modifier.height(22.dp))
                Button(
                    onClick = onOpenAddons,
                    colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color(0xFF0A0A0C)),
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 24.dp, vertical = 11.dp),
                ) {
                    Icon(Icons.Rounded.Extension, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(7.dp))
                    Text("Add Addons", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold))
                }
            }
            return@Box
        }

        if (prefs.dynamicBackground && ext.showHeroSection && heroItems.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(layout.heroHeight + 180.dp)
                    .background(
                        Brush.verticalGradient(
                            0f to animatedAmbientColor.copy(alpha = 0.42f),
                            0.52f to animatedAmbientColor.copy(alpha = 0.22f),
                            0.82f to animatedAmbientColor.copy(alpha = 0.08f),
                            1f to Color.Transparent,
                        ),
                    ),
            )
        }

        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = layout.bottomContentPadding),
        ) {
            if (!hasHeroSlot) {
                item(key = "no_hero_top_spacer") {
                    Spacer(Modifier.statusBarsPadding().height(54.dp))
                }
            }
            if (ext.showHeroSection && heroItems.isNotEmpty()) {
                item(key = "hero") {
                    val pagerState = rememberPagerState(pageCount = { heroItems.size })
                    val active = heroItems[pagerState.currentPage.coerceIn(heroItems.indices)]
                    LaunchedEffect(active.id) { activeHeroId = active.id }
                    val activeType = active.routeMediaType()
                    val isWide = layout.isWideBillboard
                    val roundedHero = !isWide && prefs.heroStyle == HeroStyle.ROUNDED_CARD
                    val heroHeight = if (roundedHero) layout.heroHeight * 0.90f else layout.heroHeight
                    val (biasX, biasY) = SmartHeroFraming.computeAlignmentBias(
                        aspectWidth = 16,
                        aspectHeight = 9,
                        isWideViewport = isWide,
                    )

                    LaunchedEffect(ui.filter, heroItems.size) {
                        if (pagerState.currentPage >= heroItems.size) {
                            pagerState.scrollToPage(0)
                        }
                    }

                    val heroVisible by remember(listState) {
                        androidx.compose.runtime.derivedStateOf { listState.firstVisibleItemIndex == 0 }
                    }
                    val isUserDraggingHero by pagerState.interactionSource.collectIsDraggedAsState()
                    val heroProgress = remember { Animatable(0f) }
                    var heroTrailerActive by remember(active.id) { mutableStateOf(false) }
                    var heroTrailerMuted by remember(active.id, ext.heroTrailerStartUnmuted) { mutableStateOf(!ext.heroTrailerStartUnmuted) }

                    LaunchedEffect(
                        prefs.heroAutoAdvance,
                        heroItems.size,
                        heroVisible,
                        isUserDraggingHero,
                        heroTrailerActive,
                        pagerState.settledPage,
                    ) {
                        heroProgress.snapTo(0f)
                        if (!prefs.heroAutoAdvance || heroItems.size <= 1 || !heroVisible || isUserDraggingHero || heroTrailerActive) {
                            return@LaunchedEffect
                        }
                        heroProgress.animateTo(
                            targetValue = 1f,
                            animationSpec = tween(durationMillis = 5_500, easing = LinearEasing),
                        )
                        val next = (pagerState.settledPage + 1) % heroItems.size
                        heroScope.launch {
                            pagerState.animateScrollToPage(next)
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
                                        .padding(top = 56.dp, bottom = 6.dp)
                                        .clip(RoundedCornerShape(18.dp))
                                        .border(0.5.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(18.dp))
                                } else {
                                    Modifier
                                },
                            )
                            .height(heroHeight),
                    ) {
                        HorizontalPager(
                            state = pagerState,
                            key = { idx -> heroItems.getOrNull(idx)?.id ?: "hero_$idx" },
                            modifier = Modifier.fillMaxSize(),
                        ) { idx ->
                            val item = heroItems[idx]
                            MythosHeroArtwork(
                                backdropUrl = item.backdropUrl,
                                posterUrl = item.posterUrl,
                                contentDescription = item.title,
                                isWideViewport = isWide,
                                alignmentBiasX = if (isWide) biasX else 0f,
                                alignmentBiasY = biasY,
                                mediaId = item.id,
                                extractAmbientColor = prefs.dynamicBackground,
                                onAmbientColor = { color -> heroAmbientColors[item.id] = color },
                                modifier = Modifier.fillMaxSize(),
                            )
                        }

                        HeroTrailerLayer(
                            trailerUrl = active.trailerUrl,
                            enabled = ext.heroTrailerPlayback,
                            isVisible = heroVisible && !isUserDraggingHero && !pagerState.isScrollInProgress,
                            startUnmuted = ext.heroTrailerStartUnmuted,
                            startDelaySec = ext.heroTrailerStartDelaySec,
                            mutedOverride = heroTrailerMuted,
                            modifier = Modifier.fillMaxSize(),
                            onActiveChanged = { heroTrailerActive = it },
                        )

                        HeroAtmosphericScrim(
                            ambientTint = if (prefs.dynamicBackground) animatedAmbientColor else Color.Transparent,
                            isWideBillboard = isWide,
                        )

                        if (heroTrailerActive) {
                            HeroTrailerMuteChip(
                                muted = heroTrailerMuted,
                                onToggle = { heroTrailerMuted = !heroTrailerMuted },
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .statusBarsPadding()
                                    .padding(top = 62.dp, end = layout.edgePadding),
                            )
                        }

                        // Minimized editorial metadata line (no noisy badge stacks)
                        val heroMetaLine = remember(active.id, active.kind, active.year, active.rating, active.genres, ext.showOverallRatings) {
                            buildList {
                                add(
                                    when (active.kind) {
                                        MediaKind.ANIME -> "Anime"
                                        MediaKind.SERIES -> "Series"
                                        else -> "Film"
                                    },
                                )
                                if (active.year > 0) add(active.year.toString())
                                if (ext.showOverallRatings && active.rating > 0f) {
                                    add("★ ${String.format(Locale.US, "%.1f", active.rating)}")
                                }
                                active.genres.take(2).forEach { add(it) }
                            }.joinToString("  ·  ")
                        }

                        // Billboard Content — Left-aligned on rotated tablet/landscape, centered on portrait phone
                        if (isWide) {
                            Column(
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .widthIn(max = 500.dp)
                                    .padding(
                                        start = layout.edgePadding,
                                        end = layout.edgePadding,
                                        bottom = if (layout.isShortLandscape) 20.dp else 32.dp,
                                    ),
                                horizontalAlignment = Alignment.Start,
                            ) {
                                MythosTitleLogo(
                                    title = active.title,
                                    logoUrl = active.logoUrl,
                                    alignment = Alignment.CenterStart,
                                    textAlign = TextAlign.Start,
                                    maxLogoHeight = if (layout.isShortLandscape) 52.dp else 86.dp,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = heroMetaLine,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = FontWeight.Medium,
                                        letterSpacing = 0.2.sp,
                                    ),
                                    color = Color.White.copy(alpha = 0.78f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (active.overview.isNotBlank() && !layout.isShortLandscape) {
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        text = active.overview,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color.White.copy(alpha = 0.56f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Spacer(Modifier.height(16.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    HeroPrimaryButton(
                                        label = "Play",
                                        icon = Icons.Rounded.PlayArrow,
                                        onClick = { onOpenDetails(activeType, active.id, true, active.sourceId) },
                                        modifier = Modifier.widthIn(min = 124.dp),
                                    )
                                    HeroSecondaryButton(
                                        label = "Details",
                                        icon = Icons.Rounded.Info,
                                        onClick = { onOpenDetails(activeType, active.id, false, active.sourceId) },
                                        modifier = Modifier.widthIn(min = 120.dp),
                                    )
                                }
                            }

                            // Ultra-thin bottom-right progress hairline indicators
                            if (heroItems.size > 1) {
                                Row(
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(end = layout.edgePadding, bottom = 36.dp),
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    repeat(heroItems.size) { i ->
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
                                                    .height(2.5.dp)
                                                    .width(if (activeDot) 24.dp else 5.dp)
                                                    .clip(CircleShape)
                                                    .background(Color.White.copy(alpha = if (activeDot) 0.24f else 0.28f)),
                                            ) {
                                                if (activeDot) {
                                                    Box(
                                                        modifier = Modifier
                                                            .fillMaxHeight()
                                                            .fillMaxWidth(if (prefs.heroAutoAdvance) heroProgress.value else 1f)
                                                            .clip(CircleShape)
                                                            .background(Color.White),
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        } else {
                            // Portrait Phone Centered Minimized Editorial Billboard
                            Column(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .fillMaxWidth()
                                    .padding(horizontal = 24.dp)
                                    .padding(top = 10.dp, bottom = 18.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                MythosTitleLogo(
                                    title = active.title,
                                    logoUrl = active.logoUrl,
                                    alignment = Alignment.Center,
                                    textAlign = TextAlign.Center,
                                    maxLogoHeight = 68.dp,
                                    modifier = Modifier.fillMaxWidth(0.82f),
                                )
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = heroMetaLine,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = FontWeight.Medium,
                                        letterSpacing = 0.2.sp,
                                    ),
                                    color = Color.White.copy(alpha = 0.76f),
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(Modifier.height(14.dp))
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    HeroPrimaryButton(
                                        label = "Play",
                                        icon = Icons.Rounded.PlayArrow,
                                        onClick = { onOpenDetails(activeType, active.id, true, active.sourceId) },
                                        modifier = Modifier.widthIn(min = 122.dp),
                                    )
                                    HeroSecondaryButton(
                                        label = "Details",
                                        icon = Icons.Rounded.Info,
                                        onClick = { onOpenDetails(activeType, active.id, false, active.sourceId) },
                                        modifier = Modifier.widthIn(min = 114.dp),
                                    )
                                }
                                if (heroItems.size > 1) {
                                    Spacer(Modifier.height(12.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                                        repeat(heroItems.size) { i ->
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
                                                        .height(2.5.dp)
                                                        .width(if (activeDot) 22.dp else 4.dp)
                                                        .clip(CircleShape)
                                                        .background(Color.White.copy(alpha = if (activeDot) 0.24f else 0.28f)),
                                                ) {
                                                    if (activeDot) {
                                                        Box(
                                                            modifier = Modifier
                                                                .fillMaxHeight()
                                                                .fillMaxWidth(if (prefs.heroAutoAdvance) heroProgress.value else 1f)
                                                                .clip(CircleShape)
                                                                .background(Color.White),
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
                }
            } else if (hasHeroSlot) {
                item(key = "hero") {
                    val isWide = layout.isWideBillboard
                    val roundedHero = !isWide && prefs.heroStyle == HeroStyle.ROUNDED_CARD
                    val heroHeight = if (roundedHero) layout.heroHeight * 0.90f else layout.heroHeight
                    val brush = rememberMythosShimmerBrush()
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(
                                if (roundedHero) {
                                    Modifier
                                        .statusBarsPadding()
                                        .padding(horizontal = layout.edgePadding)
                                        .padding(top = 56.dp, bottom = 6.dp)
                                        .clip(RoundedCornerShape(18.dp))
                                        .border(0.5.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(18.dp))
                                } else {
                                    Modifier
                                },
                            )
                            .height(heroHeight)
                            .background(brush),
                    )
                }
            } else if (ui.installedAddonCount > 0 && visibleRails.isEmpty() && ext.collections.isEmpty()) {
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

            if (ext.showContinueWatching && sortedCwItems.isNotEmpty()) {
                item(key = "continue_watching") {
                    Spacer(Modifier.height(if (!hasHeroSlot) 56.dp else 22.dp))
                    Column(modifier = Modifier.fillMaxWidth()) {
                        if (ext.cwResumePromptOnLaunch && !resumeBannerDismissed) {
                            val topRec = sortedCwItems.first()
                            val topMeta = viewModel.resolveCachedItem(topRec.mediaId, libraryMap)
                            val topTitle = topMeta?.title ?: topRec.episodeKey.takeIf { it.isNotBlank() && it != "main" } ?: topRec.mediaId
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = layout.edgePadding)
                                    .padding(bottom = 12.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(tokens.surfaceColor.copy(alpha = 0.92f))
                                    .border(0.75.dp, tokens.accent.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                                    .clickable {
                                        onOpenDetails(topRec.genreTag.ifBlank { "movie" }, topRec.mediaId, true, "")
                                    }
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = tokens.accent, modifier = Modifier.size(20.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Resume watching", style = MaterialTheme.typography.labelSmall, color = tokens.accent)
                                    Text(topTitle, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold), color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Icon(
                                    Icons.Rounded.Close,
                                    contentDescription = "Dismiss",
                                    tint = MythosColors.TextMuted,
                                    modifier = Modifier.size(18.dp).clickable { resumeBannerDismissed = true },
                                )
                            }
                        }
                        Text(
                            text = "Continue Watching",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = (-0.2).sp,
                            ),
                            color = Color.White.copy(alpha = 0.94f),
                            modifier = Modifier.padding(horizontal = layout.edgePadding),
                        )
                        Spacer(Modifier.height(10.dp))
                        val cwAspect = when (ext.cwCardStyle) {
                            CwCardStyle.POSTER -> 2f / 3f
                            CwCardStyle.WIDE -> 16f / 9f
                            CwCardStyle.CARD -> 16f / 9f
                        }
                        val cwWidth = when (ext.cwCardStyle) {
                            CwCardStyle.POSTER -> ext.posterWidthDp.coerceIn(96, 176).dp
                            CwCardStyle.WIDE -> layout.cwCardWidth * 1.15f
                            CwCardStyle.CARD -> layout.cwCardWidth
                        }
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = layout.edgePadding),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            items(sortedCwItems, key = { "${it.mediaId}_${it.episodeKey}" }) { rec ->
                                val pct = if (rec.durationMs > 0L) (rec.positionMs.toFloat() / rec.durationMs.toFloat()).coerceIn(0f, 1f) else 0f
                                val cachedMeta = viewModel.resolveCachedItem(rec.mediaId, libraryMap)
                                val displayLabel = when {
                                    rec.episodeKey.isNotBlank() && rec.episodeKey != "main" -> rec.episodeKey
                                    cachedMeta != null -> cachedMeta.title
                                    else -> rec.mediaId
                                }
                                val cwShape = RoundedCornerShape(ext.posterCornerRadiusDp.coerceIn(0, 28).dp)
                                val directStream = ext.cwClickAction == CwClickAction.OPEN_STREAM
                                val isEpisodeCard = rec.episodeKey.isNotBlank() && rec.episodeKey != "main"
                                val epMeta = if (isEpisodeCard) viewModel.resolveEpisodeMeta(rec.mediaId, rec.episodeKey) else null
                                val blurThumb = NuvioBehaviorPolicies.shouldBlurCwThumbnail(
                                    blurUnwatched = ext.cwBlurUnwatched,
                                    blurCalendar = ext.cwBlurCalendar,
                                    progressFraction = pct,
                                    isEpisodeCard = isEpisodeCard,
                                )
                                Box(
                                    modifier = Modifier
                                        .width(cwWidth)
                                        .aspectRatio(cwAspect)
                                        .netflixPress { onOpenDetails(rec.genreTag.ifBlank { "movie" }, rec.mediaId, directStream, "") }
                                        .clip(cwShape)
                                        .background(MythosColors.Abyss)
                                        .mythosCardDepth(
                                            shape = cwShape,
                                            enabled = ext.cardDepthEnabled,
                                            edge = ext.cardDepthEdge,
                                            sheen = ext.cardDepthSheen,
                                            coverage = ext.cardDepthCoverage,
                                        ),
                                ) {
                                    cachedMeta?.let { m ->
                                        val isCwPoster = ext.cwCardStyle == CwCardStyle.POSTER || (!ext.cwUseEpisodeThumbnails && !ext.cwUseEpisodeThumbnailsCalendar)
                                        val customCwPoster = if (ext.customPosterOnCw && ext.customPosterSourceUrl.isNotBlank()) {
                                            NuvioCollectionCodec.resolveCustomPosterUrl(
                                                template = ext.customPosterSourceUrl,
                                                mediaId = m.id,
                                                imdbId = m.imdbId,
                                                kind = m.kind,
                                                isLandscape = !isCwPoster,
                                                isSquare = false,
                                            )
                                        } else null
                                        val resolvedLandscape = if (isCwPoster) {
                                            null
                                        } else {
                                            customCwPoster ?: NuvioBehaviorPolicies.resolveCwImageUrl(
                                                useEpisodeThumbnail = ext.cwUseEpisodeThumbnails || (isEpisodeCard && ext.cwUseEpisodeThumbnailsCalendar),
                                                episodeStillUrl = epMeta?.stillUrl,
                                                backdropUrl = m.backdropUrl?.takeIf { ArtworkPolicy.hasRealBackdrop(it, m.posterUrl) },
                                                posterUrl = m.posterUrl,
                                            )
                                        }
                                        PortraitSafeLandscapeArtwork(
                                            landscapeUrl = resolvedLandscape,
                                            fallbackBackdropUrl = null,
                                            fallbackPosterUrl = if (isCwPoster) (customCwPoster ?: m.posterUrl) else m.posterUrl,
                                            contentDescription = m.title,
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .then(if (blurThumb) Modifier.blur(14.dp) else Modifier),
                                        )
                                    }
                                    if (blurThumb) {
                                        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.28f)))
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
                                    // Minimal translucent play ring
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.Center)
                                            .offset(y = (-6).dp)
                                            .size(34.dp)
                                            .clip(CircleShape)
                                            .background(Color.Black.copy(alpha = 0.48f))
                                            .border(0.85.dp, Color.White.copy(alpha = 0.72f), CircleShape),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(Icons.Rounded.PlayArrow, contentDescription = "Resume", tint = Color.White, modifier = Modifier.size(19.dp))
                                    }
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(6.dp)
                                            .clip(CircleShape)
                                            .background(Color.Black.copy(alpha = 0.52f))
                                            .border(0.5.dp, Color.White.copy(alpha = 0.14f), CircleShape)
                                            .clickable { viewModel.removeFromContinueWatching(rec) }
                                            .padding(4.dp),
                                    ) {
                                        Icon(Icons.Rounded.Close, contentDescription = "Remove", tint = Color.White.copy(alpha = 0.85f), modifier = Modifier.size(11.dp))
                                    }
                                    Column(
                                        modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(10.dp),
                                    ) {
                                        if (prefs.cwShowBadge) {
                                            Text(
                                                text = if (rec.episodeKey.isNotBlank() && rec.episodeKey != "main") "Up next" else "Resume",
                                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Medium),
                                                color = Color.White.copy(alpha = 0.68f),
                                            )
                                        }
                                        if (prefs.cwShowTitle) {
                                            Text(
                                                text = displayLabel,
                                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                                                color = Color.White,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Spacer(Modifier.height(5.dp))
                                        }
                                        HairlineProgressBar(progress = pct, height = 2.5.dp)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Pinned collections (pinAboveCatalogs == true) right above addon catalog rails
            items(pinnedCollections, key = { "col_pin_${it.id}" }) { collection ->
                Spacer(Modifier.height(if (!hasHeroSlot && sortedCwItems.isEmpty() && pinnedCollections.firstOrNull()?.id == collection.id) 64.dp else 22.dp))
                HomeCollectionRowSection(
                    collection = collection,
                    ext = ext,
                    showAccentUnderline = prefs.catalogAccentUnderline,
                    onFolderClick = { folder -> onOpenCollectionFolder(collection.id, folder.id) },
                    onConfigureClick = onOpenSettings,
                )
            }

            items(visibleRails, key = { it.id }) { rail ->
                Spacer(Modifier.height(22.dp))
                val resolvedRailShape = ext.resolveCardShape(
                    declaredShape = rail.posterShape,
                    legacyLandscapeGrid = prefs.landscapeGrid,
                )
                AddonCatalogRail(
                    rail = rail,
                    showAccentUnderline = prefs.catalogAccentUnderline,
                    landscape = resolvedRailShape == CollectionTileShape.WIDE,
                    forceSquare = resolvedRailShape == CollectionTileShape.SQUARE,
                    globalShapeMode = ext.effectiveGlobalPosterShape(prefs.landscapeGrid),
                    showCatalogType = ext.showCatalogType,
                    ext = ext,
                    libraryIds = libraryMap.keys,
                    isLoadingMore = rail.id in loadingMoreRails,
                    canLoadMore = prefs.catalogConfig.maxItemsPerRail == 0 &&
                        rail.style != RailStyle.TOP_RANKED &&
                        rail.id !in exhaustedRails &&
                        rail.items.size >= 10,
                    onLoadMore = { viewModel.loadMoreForRail(rail.id) },
                    onItemClick = { item ->
                        onOpenDetails(item.routeMediaType(), item.id, false, item.sourceId)
                    },
                )
            }

            // Standard collections below addon catalog rails (exact NuvioMobile-Enhanced placement)
            items(standardCollections, key = { "col_std_${it.id}" }) { collection ->
                Spacer(Modifier.height(if (!hasHeroSlot && sortedCwItems.isEmpty() && pinnedCollections.isEmpty() && visibleRails.isEmpty() && standardCollections.firstOrNull()?.id == collection.id) 64.dp else 22.dp))
                HomeCollectionRowSection(
                    collection = collection,
                    ext = ext,
                    showAccentUnderline = prefs.catalogAccentUnderline,
                    onFolderClick = { folder -> onOpenCollectionFolder(collection.id, folder.id) },
                    onConfigureClick = onOpenSettings,
                )
            }
        }

        // Ultra-minimal floating top bar — wordmark + whisper-clean media filter pills.
        // Fades out effortlessly as you scroll into the poster wall.
        val showFloatingTopBar by remember(listState) {
            derivedStateOf {
                listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset < 220
            }
        }
        AnimatedVisibility(
            visible = showFloatingTopBar,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(160)),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .zIndex(4f),
        ) {
            HomeMinimalTopBar(
                activeFilter = ui.filter,
                edgePadding = layout.edgePadding,
                onSelectFilter = viewModel::setFilter,
            )
        }
    }
}

@Composable
private fun HomeMinimalTopBar(
    activeFilter: HomeFilter,
    edgePadding: androidx.compose.ui.unit.Dp,
    onSelectFilter: (HomeFilter) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    0f to Color.Black.copy(alpha = 0.56f),
                    0.68f to Color.Black.copy(alpha = 0.18f),
                    1f to Color.Transparent,
                ),
            )
            .statusBarsPadding()
            .padding(horizontal = edgePadding, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "MYTHOS",
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 2.6.sp,
            ),
            color = Color.White.copy(alpha = 0.86f),
        )
        Row(
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .clip(CircleShape)
                .background(Color(0xFF101116).copy(alpha = 0.58f))
                .border(0.5.dp, Color.White.copy(alpha = 0.12f), CircleShape)
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            HomeFilter.entries.forEach { filter ->
                val selected = filter == activeFilter
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (selected) Color.White else Color.Transparent)
                        .clickable { onSelectFilter(filter) }
                        .padding(horizontal = 11.dp, vertical = 5.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = filter.label,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 11.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        ),
                        color = if (selected) Color(0xFF0A0A0C) else Color.White.copy(alpha = 0.72f),
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
    }
}

@Composable
private fun HomeCollectionRowSection(
    collection: MythosCollectionSpec,
    ext: NuvioExtendedSettings,
    showAccentUnderline: Boolean,
    onFolderClick: (MythosCollectionFolder) -> Unit,
    onConfigureClick: () -> Unit,
) {
    val tokens = LocalMythosTokens.current
    val layout = LocalMythosLayout.current
    val context = LocalContext.current

    Column(modifier = Modifier.fillMaxWidth()) {
        if (!collection.hideTitle) {
            Row(
                modifier = Modifier.padding(horizontal = layout.edgePadding),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (collection.coverEmoji.isNotBlank()) {
                    Text(collection.coverEmoji, fontSize = 18.sp)
                }
                Column {
                    Text(
                        text = collection.name,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = (-0.2).sp,
                        ),
                        color = Color.White.copy(alpha = 0.94f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (showAccentUnderline) {
                        Spacer(Modifier.height(4.dp))
                        Box(modifier = Modifier.width(24.dp).height(1.5.dp).background(tokens.accent))
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
        }

        if (collection.folders.isEmpty()) {
            // Never silently hide a newly added collection — give an actionable card!
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = layout.edgePadding)
                    .clip(RoundedCornerShape(14.dp))
                    .background(tokens.surfaceColor)
                    .border(0.75.dp, MythosColors.HairlineSubtle, RoundedCornerShape(14.dp))
                    .clickable(onClick = onConfigureClick)
                    .padding(horizontal = 14.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(Icons.Rounded.CollectionsBookmark, contentDescription = null, tint = tokens.accent, modifier = Modifier.size(22.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("No folders added to \"${collection.name}\" yet", style = MaterialTheme.typography.titleSmall)
                    Text("Tap to add folders and link addon catalogs or TMDB lists in Settings → Collections.", style = MaterialTheme.typography.labelSmall, color = MythosColors.TextMuted)
                }
            }
            return@Column
        }

        LazyRow(
            contentPadding = PaddingValues(horizontal = layout.edgePadding),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(collection.folders, key = { "col_${collection.id}_f_${it.id}" }) { folder ->
                // Respect the Collection / Folder's own Tile Shape directly so changing a folder
                // or collection shape in Settings -> Collections always takes immediate effect.
                val shapeKind = folder.tileShape
                val baseW = ext.posterWidthDp.coerceIn(96, 180)
                val (cardW, aspect) = when (shapeKind) {
                    CollectionTileShape.WIDE -> (baseW * 1.55f).dp to (16f / 9f)
                    CollectionTileShape.SQUARE -> baseW.dp to 1f
                    CollectionTileShape.POSTER -> baseW.dp to (2f / 3f)
                }
                val corner = RoundedCornerShape(ext.posterCornerRadiusDp.coerceIn(0, 28).dp)
                val decodeW = when (shapeKind) {
                    CollectionTileShape.WIDE -> 1280
                    CollectionTileShape.SQUARE -> 1000
                    CollectionTileShape.POSTER -> 1000
                }
                val decodeH = when (shapeKind) {
                    CollectionTileShape.WIDE -> 720
                    CollectionTileShape.SQUARE -> 1000
                    CollectionTileShape.POSTER -> 1500
                }
                val media = remember(collection.coverImageUrl, collection.coverGifUrl, collection.showGifWhenConfigured, collection.backdropImageUrl, folder) {
                    NuvioCollectionCodec.resolveFolderCardMedia(collection, folder)
                }
                var useFallback by remember(media.imageUrl, media.fallbackUrl) { mutableStateOf(false) }
                var imgFailed by remember(media.imageUrl, media.fallbackUrl) { mutableStateOf(false) }
                var logoFailed by remember(media.titleLogoUrl) { mutableStateOf(false) }
                val activeUrl = if (useFallback) media.fallbackUrl else media.imageUrl
                val activeIsAnimated = !useFallback && media.isAnimated
                val brandGradient = remember(folder.name) { collectionBrandGradient(folder.name, tokens.accent) }

                Column(
                    modifier = Modifier.width(cardW),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(aspect)
                            .then(
                                if (collection.focusGlowEnabled) {
                                    Modifier.shadow(
                                        elevation = 8.dp,
                                        shape = corner,
                                        ambientColor = tokens.accent.copy(alpha = 0.28f),
                                        spotColor = tokens.accent.copy(alpha = 0.42f),
                                    )
                                } else {
                                    Modifier
                                },
                            )
                            .netflixPress { onFolderClick(folder) }
                            .clip(corner)
                            .background(Brush.linearGradient(brandGradient))
                            .mythosCardDepth(
                                shape = corner,
                                enabled = ext.cardDepthEnabled,
                                edge = ext.cardDepthEdge,
                                sheen = ext.cardDepthSheen,
                                coverage = ext.cardDepthCoverage,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (!activeUrl.isNullOrBlank() && !imgFailed) {
                            val resolvedCardUrl = remember(activeUrl, activeIsAnimated, shapeKind) {
                                if (activeUrl.isNullOrBlank() || activeIsAnimated || ArtworkPolicy.isMetahubMediumBackdrop(activeUrl)) {
                                    activeUrl
                                } else {
                                    ImageUrlUpgrader.upgrade(
                                        activeUrl,
                                        preferHighResBackdrop = shapeKind == CollectionTileShape.WIDE,
                                    ) ?: activeUrl
                                }
                            }
                            val req = remember(resolvedCardUrl, activeIsAnimated, decodeW, decodeH) {
                                ImageRequest.Builder(context)
                                    .data(resolvedCardUrl)
                                    .apply {
                                        if (activeIsAnimated) {
                                            // Keep animated GIF/WebP at native dimensions (avoids upscaling
                                            // 41+ frames to 1280x720 in RAM) and disable hardware allocation
                                            // so Android API 28+ AnimatedImageDrawable always loops smoothly.
                                            size(Size.ORIGINAL)
                                            allowHardware(false)
                                            repeatCount(-1)
                                        } else {
                                            size(decodeW, decodeH)
                                            scale(Scale.FILL)
                                            precision(Precision.INEXACT)
                                        }
                                    }
                                    .build()
                            }
                            AsyncImage(
                                model = req,
                                contentDescription = folder.name,
                                contentScale = ContentScale.Crop,
                                onSuccess = { state ->
                                    if (activeIsAnimated) {
                                        val drawable = (state.result.image as? DrawableImage)?.drawable
                                        (drawable as? android.graphics.drawable.Animatable)?.start()
                                    }
                                },
                                onError = {
                                    if (!useFallback && !media.fallbackUrl.isNullOrBlank()) {
                                        useFallback = true
                                    } else {
                                        imgFailed = true
                                    }
                                },
                                modifier = Modifier.fillMaxSize(),
                            )
                            if (!media.titleLogoUrl.isNullOrBlank() && !logoFailed) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(
                                            Brush.verticalGradient(
                                                0f to Color.Transparent,
                                                0.45f to Color.Black.copy(alpha = 0.25f),
                                                1f to Color.Black.copy(alpha = 0.65f),
                                            ),
                                        ),
                                )
                            }
                        } else if (folder.coverEmoji.isNotBlank()) {
                            Text(folder.coverEmoji, fontSize = 36.sp)
                        } else if (media.titleLogoUrl.isNullOrBlank() || logoFailed) {
                            Column(
                                modifier = Modifier.padding(horizontal = 10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    text = folder.name.ifBlank { "Folder" },
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.Black,
                                        letterSpacing = (-0.3).sp,
                                    ),
                                    color = Color.White,
                                    textAlign = TextAlign.Center,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        if (!media.titleLogoUrl.isNullOrBlank() && !logoFailed) {
                            val upgradedFolderLogo = remember(media.titleLogoUrl) {
                                ImageUrlUpgrader.upgradeLogo(media.titleLogoUrl) ?: media.titleLogoUrl
                            }
                            val logoReq = remember(upgradedFolderLogo) {
                                ImageRequest.Builder(context)
                                    .data(upgradedFolderLogo)
                                    .size(768, 384)
                                    .precision(Precision.INEXACT)
                                    .build()
                            }
                            AsyncImage(
                                model = logoReq,
                                contentDescription = folder.name,
                                contentScale = ContentScale.Fit,
                                onError = { logoFailed = true },
                                modifier = Modifier
                                    .fillMaxWidth(0.76f)
                                    .padding(10.dp),
                            )
                        }
                        if (media.videoUrl != null) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(6.dp)
                                    .size(20.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.72f))
                                    .border(0.6.dp, Color.White.copy(alpha = 0.28f), CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    Icons.Rounded.PlayArrow,
                                    contentDescription = "Motion artwork",
                                    tint = Color.White,
                                    modifier = Modifier.size(13.dp),
                                )
                            }
                        }
                    }
                    if (!folder.hideTitle && !ext.posterHideLabels) {
                        Text(
                            text = folder.name,
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                            color = MythosColors.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

private fun collectionBrandGradient(name: String, fallbackAccent: Color): List<Color> {
    val n = name.trim().lowercase(Locale.ROOT)
    return when {
        "netflix" in n -> listOf(Color(0xFF4A0A0E), Color(0xFF140708))
        "hbo" in n || "max" == n -> listOf(Color(0xFF28194E), Color(0xFF0E0B18))
        "disney" in n -> listOf(Color(0xFF0F2D59), Color(0xFF071122))
        "pixar" in n -> listOf(Color(0xFF173D5C), Color(0xFF091620))
        "marvel" in n -> listOf(Color(0xFF5A1111), Color(0xFF160809))
        "star wars" in n || "lucasfilm" in n -> listOf(Color(0xFF2E2A17), Color(0xFF0F0E0A))
        "prime" in n -> listOf(Color(0xFF0B3F5E), Color(0xFF071521))
        "hulu" in n -> listOf(Color(0xFF0D442C), Color(0xFF071811))
        "apple" in n -> listOf(Color(0xFF2C2C32), Color(0xFF111115))
        "warner" in n || "wb" == n -> listOf(Color(0xFF1B2E4E), Color(0xFF0A111E))
        "a24" in n -> listOf(Color(0xFF2D2D2D), Color(0xFF101012))
        "anime" in n || "crunchyroll" in n -> listOf(Color(0xFF4F280B), Color(0xFF180D06))
        else -> listOf(fallbackAccent.copy(alpha = 0.28f), Color(0xFF101017))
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
            .clip(CircleShape)
            .background(Color.White)
            .padding(horizontal = 22.dp, vertical = 10.5.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = Color(0xFF0A0A0C), modifier = Modifier.size(19.dp))
        Spacer(Modifier.width(5.dp))
        Text(
            label,
            style = MaterialTheme.typography.labelLarge.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
            color = Color(0xFF0A0A0C),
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
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.13f))
            .border(0.6.dp, Color.White.copy(alpha = 0.20f), CircleShape)
            .padding(horizontal = 18.dp, vertical = 10.5.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = Color.White.copy(alpha = 0.92f), modifier = Modifier.size(17.dp))
        Spacer(Modifier.width(6.dp))
        Text(
            label,
            style = MaterialTheme.typography.labelLarge.copy(fontSize = 14.sp, fontWeight = FontWeight.Medium),
            color = Color.White.copy(alpha = 0.94f),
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
    forceSquare: Boolean = false,
    globalShapeMode: GlobalPosterShapeMode = GlobalPosterShapeMode.AUTO,
    showCatalogType: Boolean = false,
    ext: NuvioExtendedSettings = NuvioExtendedSettings(),
    libraryIds: Set<String> = emptySet(),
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
    // Global Poster Shape (Poster 2:3 / Square 1:1 / Landscape 16:9) ALWAYS wins across every Home rail
    // so changing the shape in Settings immediately updates every card without silent addon overrides.
    val effectiveLandscape = landscape
    val effectiveSquare = !effectiveLandscape && forceSquare
    val userPosterWidth = ext.posterWidthDp.coerceIn(96, 180).dp
    val cardWidth = when {
        effectiveLandscape -> (userPosterWidth * 1.65f)
        effectiveSquare -> (userPosterWidth * 1.10f)
        else -> userPosterWidth
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(horizontal = layout.edgePadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (isTopRanked) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(tokens.accent),
                )
            }
            Column(modifier = Modifier.weight(1f, fill = false)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = rail.title,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = (-0.2).sp,
                        ),
                        color = Color.White.copy(alpha = 0.94f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (showCatalogType) {
                        val kindTag = rail.items.firstOrNull()?.kind?.name
                            ?.lowercase(Locale.ROOT)
                            ?.replaceFirstChar(Char::uppercase)
                            .orEmpty()
                        if (kindTag.isNotBlank()) {
                            Text(
                                text = "· $kindTag",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp),
                                color = MythosColors.TextMuted,
                                maxLines = 1,
                            )
                        }
                    }
                }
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
                    Box(modifier = Modifier.width(24.dp).height(1.5.dp).background(tokens.accent))
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        LazyRow(
            state = rowState,
            contentPadding = PaddingValues(horizontal = layout.edgePadding),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            itemsIndexed(rail.items, key = { i, it -> "${rail.id}_${it.id}_$i" }) { _, item ->
                val itemShape = when (globalShapeMode) {
                    GlobalPosterShapeMode.POSTER -> CollectionTileShape.POSTER
                    GlobalPosterShapeMode.SQUARE -> CollectionTileShape.SQUARE
                    GlobalPosterShapeMode.WIDE -> CollectionTileShape.WIDE
                    GlobalPosterShapeMode.AUTO -> when {
                        item.posterShape == PosterShape.LANDSCAPE || effectiveLandscape -> CollectionTileShape.WIDE
                        item.posterShape == PosterShape.SQUARE || effectiveSquare -> CollectionTileShape.SQUARE
                        else -> CollectionTileShape.POSTER
                    }
                }
                val itemIsLandscape = itemShape == CollectionTileShape.WIDE
                val itemIsSquare = itemShape == CollectionTileShape.SQUARE
                val customImg = if (ext.customPosterOnHome && ext.customPosterSourceUrl.isNotBlank()) {
                    NuvioCollectionCodec.resolveCustomPosterUrl(
                        template = ext.customPosterSourceUrl,
                        mediaId = item.id,
                        imdbId = item.imdbId,
                        kind = item.kind,
                        isLandscape = itemIsLandscape,
                        isSquare = itemIsSquare,
                    )
                } else null
                val img = customImg ?: if (itemIsLandscape) {
                    item.backdropUrl?.takeIf { ArtworkPolicy.hasRealBackdrop(it, item.posterUrl) }
                        ?: item.posterUrl
                } else {
                    item.posterUrl ?: item.backdropUrl
                }
                val inLib = ext.posterShowInLibraryBadge && item.id in libraryIds
                MythosPosterCard(
                    title = item.title,
                    imageUrl = img,
                    landscape = itemIsLandscape,
                    aspectRatioOverride = if (itemIsSquare) 1f else null,
                    rating = item.rating,
                    cornerRadiusDp = ext.posterCornerRadiusDp,
                    cardDepthEnabled = ext.cardDepthEnabled,
                    cardDepthEdge = ext.cardDepthEdge,
                    cardDepthSheen = ext.cardDepthSheen,
                    cardDepthCoverage = ext.cardDepthCoverage,
                    inLibraryBadge = inLib,
                    hideLabel = ext.posterHideLabels,
                    logoUrl = item.logoUrl,
                    showLogoOverlay = ext.landscapeBackdropWithLogo,
                    onClick = { onItemClick(item) },
                    modifier = Modifier.width(
                        when {
                            itemIsLandscape -> (userPosterWidth * 1.65f)
                            itemIsSquare -> (userPosterWidth * 1.10f)
                            else -> userPosterWidth
                        },
                    ),
                )
            }
            if (isLoadingMore) {
                item(key = "${rail.id}_loading_more") {
                    Box(
                        modifier = Modifier
                            .width(64.dp)
                            .height(
                                when {
                                    effectiveLandscape -> cardWidth * (9f / 16f)
                                    effectiveSquare -> cardWidth
                                    else -> cardWidth * 1.5f
                                },
                            ),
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
