package app.mythos.ui.details

import android.content.Intent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import androidx.hilt.navigation.compose.hiltViewModel
import app.mythos.core.designsystem.components.HairlineProgressBar
import app.mythos.core.designsystem.components.DetailsLoadingSkeleton
import app.mythos.core.designsystem.components.ImageUrlUpgrader
import app.mythos.core.designsystem.components.CinematicBackdrop
import app.mythos.core.designsystem.components.featherArtwork
import app.mythos.core.designsystem.components.MythosHeroArtwork
import app.mythos.core.designsystem.components.dominantBackgroundColor
import app.mythos.core.designsystem.components.rememberArtworkBackdrop
import app.mythos.ui.ai.AiPromptSheet
import app.mythos.ui.ai.SparkOrb
import app.mythos.ui.ai.titlePrompts
import app.mythos.ui.components.HeroTrailerLayer
import app.mythos.ui.components.HeroTrailerMuteChip
import app.mythos.core.designsystem.components.MythosInputField
import app.mythos.core.designsystem.components.MythosPosterCard
import app.mythos.core.designsystem.components.MythosTitleLogo
import app.mythos.core.designsystem.components.NetflixBadge
import app.mythos.core.designsystem.components.PortraitSafeLandscapeArtwork
import app.mythos.core.designsystem.components.mythosCardDepth
import app.mythos.core.designsystem.components.netflixPress
import app.mythos.core.designsystem.theme.LocalMythosLayout
import app.mythos.core.designsystem.theme.LocalMythosTokens
import app.mythos.core.designsystem.theme.MythosColors
import app.mythos.core.model.ArtworkPolicy
import app.mythos.core.model.CardDepthCoverage
import app.mythos.core.model.CardDepthEdge
import app.mythos.core.model.CardDepthSheen
import app.mythos.core.model.CollectionTileShape
import app.mythos.core.model.GlobalPosterShapeMode
import app.mythos.core.model.PosterShape
import app.mythos.core.model.Episode
import app.mythos.core.model.EpisodeSortOrder
import app.mythos.core.model.MediaItem
import app.mythos.core.model.MediaKind
import app.mythos.core.model.routeMediaType
import app.mythos.core.model.MetaBackgroundMode
import app.mythos.core.model.NuvioCollectionCodec
import app.mythos.core.preferences.MythosAppPreferences
import app.mythos.core.sources.remote.TmdbCompanyBadge
import androidx.compose.ui.text.font.FontStyle
import java.util.Locale
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.size.Precision
import coil3.size.Scale

@kotlin.OptIn(
    ExperimentalFoundationApi::class,
)
@Composable
fun DetailsScreen(
    mediaId: String,
    mediaType: String,
    autoOpenSources: Boolean,
    autoEpisodeId: String = "",
    sourceAddonId: String = "",
    prefs: MythosAppPreferences,
    onBack: () -> Unit,
    onOpenStreams: (
        streamId: String,
        label: String,
        seasonNumber: Int,
        episodeNumber: Int,
        restart: Boolean,
        autoPlay: Boolean,
    ) -> Unit,
    onOpenDetails: (type: String, id: String) -> Unit = { _, _ -> },
    /** Sends a ready-made question about this title to the assistant. */
    onAskAi: (String) -> Unit = {},
    /** Held down on the orb: which provider and model answers. */
    onChooseModel: () -> Unit = {},
    viewModel: DetailsViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val tokens = LocalMythosTokens.current
    val layout = LocalMythosLayout.current
    val ui by viewModel.state.collectAsStateWithLifecycle()
    val isWide = layout.isWideBillboard

    var selectedSeason by rememberSaveable { mutableIntStateOf(-1) }
    // rememberSaveable prevents returning from StreamsScreen from immediately re-opening Streams!
    var autoSourcesRequested by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(mediaId, mediaType, prefs.activeProfileId, sourceAddonId) {
        viewModel.load(mediaId, mediaType, prefs, sourceAddonId = sourceAddonId)
    }

    LaunchedEffect(ui.item, ui.loading, ui.metaFinalized, autoOpenSources, autoEpisodeId, mediaType, ui.lastEpisodeKey) {
        val it = ui.item ?: return@LaunchedEffect
        val seasons = it.seasons.sortedBy { s -> if (s.number == 0) Int.MAX_VALUE else s.number }
        if (seasons.isNotEmpty() && seasons.none { s -> s.number == selectedSeason }) {
            selectedSeason = seasons.first().number
        }
        if (autoOpenSources && !autoSourcesRequested && !ui.loading && ui.metaFinalized) {
            autoSourcesRequested = true
            val isSeriesLike = it.kind != MediaKind.MOVIE && (
                mediaType.equals("series", true) ||
                    mediaType.equals("anime", true) ||
                    mediaType.equals("tv", true) ||
                    it.kind == MediaKind.SERIES ||
                    it.kind == MediaKind.ANIME
                )
            if (isSeriesLike) {
                val allEps = seasons.flatMap { s -> s.episodes }
                val targetEp = (if (autoEpisodeId.isNotBlank()) allEps.firstOrNull { ep -> ep.id == autoEpisodeId } else null)
                    ?: allEps.firstOrNull { ep -> "${it.title} S${ep.seasonNumber}E${ep.episodeNumber}" == ui.lastEpisodeKey }
                    ?: allEps.firstOrNull()
                if (targetEp != null) {
                    val targetStreamId = targetEp.id.takeIf { s -> s.isNotBlank() } ?: "${it.id}:${targetEp.seasonNumber}:${targetEp.episodeNumber}"
                    val epLabel = "${it.title} S${targetEp.seasonNumber}E${targetEp.episodeNumber}"
                    selectedSeason = targetEp.seasonNumber
                    viewModel.loadStreams(targetStreamId, mediaType, prefs, forceRefresh = false)
                    onOpenStreams(targetStreamId, epLabel, targetEp.seasonNumber, targetEp.episodeNumber, false, prefs.smartAutoPlay)
                } else {
                    val movieStreamId = it.defaultVideoId?.takeIf { s -> s.isNotBlank() }
                        ?: it.imdbId?.takeIf { s -> s.isNotBlank() }
                        ?: mediaId
                    viewModel.loadStreams(movieStreamId, mediaType, prefs, forceRefresh = false)
                    onOpenStreams(movieStreamId, it.title, -1, -1, false, prefs.smartAutoPlay)
                }
            } else {
                val movieStreamId = it.defaultVideoId?.takeIf { s -> s.isNotBlank() }
                    ?: it.imdbId?.takeIf { s -> s.isNotBlank() }
                    ?: mediaId
                viewModel.loadStreams(movieStreamId, mediaType, prefs, forceRefresh = false)
                onOpenStreams(movieStreamId, it.title, -1, -1, false, prefs.smartAutoPlay)
            }
        }
    }

    val item = ui.item
    if (ui.loading) {
        Box(Modifier.fillMaxSize().background(tokens.canvasColor)) {
            DetailsLoadingSkeleton()
            Box(
                modifier = Modifier
                    .statusBarsPadding()
                    .padding(horizontal = layout.edgePadding, vertical = 14.dp)
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.65f))
                    .clickable(onClick = onBack),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = Color.White, modifier = Modifier.size(20.dp))
            }
        }
        return
    }
    if (item == null) {
        Box(Modifier.fillMaxSize().background(tokens.canvasColor)) {
            Box(
                modifier = Modifier
                    .statusBarsPadding()
                    .padding(horizontal = layout.edgePadding, vertical = 14.dp)
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.65f))
                    .clickable(onClick = onBack),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = Color.White, modifier = Modifier.size(20.dp))
            }
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .widthIn(max = 460.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = layout.edgePadding, vertical = 64.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    "Could not load details",
                    style = MaterialTheme.typography.headlineSmall,
                    color = Color.White,
                    textAlign = TextAlign.Center,
                )
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(MythosColors.Elevated.copy(alpha = 0.85f))
                        .border(0.75.dp, MythosColors.HairlineSubtle, CircleShape)
                        .padding(horizontal = 12.dp, vertical = 5.dp),
                ) {
                    Text(
                        text = "$mediaType · $mediaId",
                        style = MaterialTheme.typography.labelSmall,
                        color = MythosColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                val errorLines = ui.metaAddonErrors.distinct().take(5)
                if (errorLines.isNotEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MythosColors.Elevated.copy(alpha = 0.72f))
                            .border(0.75.dp, MythosColors.HairlineSubtle, RoundedCornerShape(12.dp))
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        errorLines.forEach { err ->
                            val hint = friendlyMetaErrorHint(err)
                            Text(
                                text = "• $err" + if (hint != null) " ($hint)" else "",
                                style = MaterialTheme.typography.bodySmall,
                                color = MythosColors.TextSecondary,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                } else {
                    Text(
                        ui.metaError ?: "Metadata is strictly provided by your installed addons. No installed addon returned details for this title.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MythosColors.TextSecondary,
                        textAlign = TextAlign.Center,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = { viewModel.load(mediaId, mediaType, prefs, forceRefresh = true, sourceAddonId = sourceAddonId) },
                        colors = ButtonDefaults.buttonColors(containerColor = tokens.accent, contentColor = Color.White),
                        shape = RoundedCornerShape(10.dp),
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Retry")
                    }
                    TextButton(
                        onClick = onBack,
                        shape = RoundedCornerShape(10.dp),
                    ) {
                        Text("Back", color = Color.White)
                    }
                }
            }
        }
        return
    }

    val currentEpisodes = remember(item.seasons, selectedSeason, ui.episodeQuery, ui.episodeSort, ui.watchedEpisodeKeys) {
        val base = item.seasons.firstOrNull { it.number == selectedSeason }?.episodes
            ?: item.seasons.flatMap { it.episodes }
        val filtered = if (ui.episodeQuery.isBlank()) base else {
            val q = ui.episodeQuery.lowercase()
            base.filter { it.title.lowercase().contains(q) || it.overview.lowercase().contains(q) || it.episodeNumber.toString() == q }
        }
        when (ui.episodeSort) {
            EpisodeSortOrder.EPISODE_ASC -> filtered.sortedBy { it.episodeNumber }
            EpisodeSortOrder.EPISODE_DESC -> filtered.sortedByDescending { it.episodeNumber }
            EpisodeSortOrder.HIGHEST_RATED -> filtered.sortedByDescending { it.rating }
            EpisodeSortOrder.NEWEST_AIRED -> filtered.sortedByDescending { it.airDate }
            EpisodeSortOrder.UNWATCHED_FIRST -> filtered.sortedBy { "${item.title} S${it.seasonNumber}E${it.episodeNumber}" in ui.watchedEpisodeKeys }
        }
    }

    fun openSourcesFor(
        streamId: String,
        label: String,
        seasonNumber: Int = -1,
        episodeNumber: Int = -1,
        restart: Boolean = false,
        forceRefresh: Boolean = false,
    ) {
        viewModel.loadStreams(streamId, mediaType, prefs, forceRefresh = forceRefresh)
        onOpenStreams(streamId, label, seasonNumber, episodeNumber, restart, false)
    }

    val isMovieItem = item.kind == MediaKind.MOVIE
    val allEpisodes = remember(item.seasons) { item.seasons.flatMap { it.episodes } }
    val defaultEp = remember(isMovieItem, allEpisodes, ui.lastEpisodeKey, currentEpisodes, item.title) {
        if (isMovieItem) null else {
            allEpisodes.firstOrNull { ep -> "${item.title} S${ep.seasonNumber}E${ep.episodeNumber}" == ui.lastEpisodeKey }
                ?: currentEpisodes.firstOrNull()
        }
    }
    val defaultStreamId = remember(defaultEp, item.id, item.defaultVideoId, item.imdbId) {
        defaultEp?.let { ep ->
            ep.id.takeIf { it.isNotBlank() } ?: "${item.id}:${ep.seasonNumber}:${ep.episodeNumber}"
        }
            ?: item.defaultVideoId?.takeIf { it.isNotBlank() }
            ?: item.imdbId?.takeIf { it.isNotBlank() }
            ?: item.id
    }
    val defaultLabel = remember(defaultEp, item.title) {
        defaultEp?.let { "${item.title} S${it.seasonNumber}E${it.episodeNumber}" } ?: item.title
    }
    val playLabel = when {
        ui.resumePositionMs > 15_000L && defaultEp != null -> "Resume S${defaultEp.seasonNumber}E${defaultEp.episodeNumber}"
        ui.resumePositionMs > 15_000L -> "Resume"
        defaultEp != null -> "Play S${defaultEp.seasonNumber}E${defaultEp.episodeNumber}"
        else -> "Play"
    }
    val isDefaultWatched = defaultLabel in ui.watchedEpisodeKeys || "main" in ui.watchedEpisodeKeys

    val defaultSeasonNum = defaultEp?.seasonNumber ?: -1
    val defaultEpisodeNum = defaultEp?.episodeNumber ?: -1
    var backdropLoadError by remember(item.id, item.backdropUrl) { mutableStateOf<String?>(null) }

    val detailRows = remember(item, prefs.extended.tmdbModuleBasicInfo, prefs.extended.tmdbModuleDetails) {
        val totalEps = item.seasons.sumOf { it.episodes.size }
        buildList {
            if (prefs.extended.tmdbModuleDetails) {
                if (item.directors.isNotEmpty()) add("Director" to item.directors.joinToString(", "))
                if (item.writers.isNotEmpty()) add("Writers" to item.writers.joinToString(", "))
                if (item.awards.isNotBlank()) add("Awards" to item.awards)
            }
            if (prefs.extended.tmdbModuleBasicInfo) {
                if (item.status.isNotBlank()) add("Status" to item.status)
                if (item.ageRating.isNotBlank()) add("Rated" to item.ageRating)
                if (item.country.isNotBlank()) add("Country" to item.country)
                if (item.language.isNotBlank()) add("Language" to item.language.uppercase())
                if (totalEps > 0) {
                    val regSeasons = item.seasons.count { it.number > 0 }
                    val hasSpecials = item.seasons.any { it.number == 0 }
                    val seasonSummary = when {
                        regSeasons > 0 && hasSpecials -> "$regSeasons season(s) + Specials"
                        regSeasons > 0 -> "$regSeasons season(s)"
                        else -> "Specials"
                    }
                    add("Episodes" to "$seasonSummary · $totalEps episode(s)")
                }
                if (item.sourceName.isNotBlank()) add("Metadata" to item.sourceName)
            }
        }
    }
    val episodeRows = remember(currentEpisodes) { currentEpisodes.chunked(2) }
    var metaSelectedTab by remember(item.id) { mutableIntStateOf(0) }
    // The orb's questions, one sheet for this title.
    var askSheetOpen by remember(item.id) { mutableStateOf(false) }
    val showOverviewTab = !prefs.extended.metaTabLayout || metaSelectedTab == 0
    val showEpisodesTab = !prefs.extended.metaTabLayout || metaSelectedTab == 1
    val showCastTab = !prefs.extended.metaTabLayout || metaSelectedTab == 2
    val showSimilarTab = !prefs.extended.metaTabLayout || metaSelectedTab == 3
    var heroRevealed by remember(item.id, prefs.extended.metaPosterTransition) {
        mutableStateOf(!prefs.extended.metaPosterTransition)
    }
    LaunchedEffect(item.id, prefs.extended.metaPosterTransition) {
        if (prefs.extended.metaPosterTransition) heroRevealed = true
    }
    val heroRevealAlpha by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (heroRevealed) 1f else 0.35f,
        animationSpec = tween(durationMillis = if (prefs.extended.metaPosterTransition) 520 else 0),
        label = "metaPosterTransition",
    )

    // Background Mode, as Nuvio defines it: Normal leaves the page on the plain surface,
    // Cinematic puts the artwork behind the whole page as a blurred wash, Dominant Color paints
    // the page with the artwork's own colour. The artwork is fetched once at thumbnail size and
    // blurred off the main thread, so switching modes can never stutter the scroll.
    val backgroundMode = prefs.extended.metaBackgroundMode
    val artworkUrl = remember(item.id, item.backdropUrl, item.posterUrl) {
        item.backdropUrl?.trim()?.takeIf { it.isNotEmpty() }
            ?: item.posterUrl?.trim()?.takeIf { it.isNotEmpty() }
    }
    val pageArtwork = rememberArtworkBackdrop(
        url = artworkUrl,
        enabled = backgroundMode != MetaBackgroundMode.NORMAL,
    )
    val dominantPageColor by animateColorAsState(
        targetValue = dominantBackgroundColor(pageArtwork.dominant, tokens.canvasColor),
        animationSpec = tween(durationMillis = 320, easing = LinearOutSlowInEasing),
        label = "detailsDominantBackground",
    )

    Box(modifier = Modifier.fillMaxSize().background(tokens.canvasColor)) {
        when (backgroundMode) {
            MetaBackgroundMode.NORMAL -> Unit
            MetaBackgroundMode.CINEMATIC -> CinematicBackdrop(pageArtwork)
            MetaBackgroundMode.DOMINANT_COLOR -> Box(
                modifier = Modifier.fillMaxSize().background(dominantPageColor),
            )
        }
        LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 52.dp)) {
            item(key = "details_hero", contentType = "hero") {
                // Nuvio's hero is not a card: the artwork *is* the top of the page. In Cinematic
                // mode it has no surface behind it at all — the blurred page comes through where
                // the feather fades the picture out.
                val cinematic = backgroundMode == MetaBackgroundMode.CINEMATIC
                val heroGradientColor = if (backgroundMode == MetaBackgroundMode.DOMINANT_COLOR) {
                    dominantPageColor
                } else {
                    tokens.canvasColor
                }
                // Nuvio's hero height, not a banner: on a phone the artwork owns 1.33x the screen
                // width (clamped to 420–760.dp), on a tablet 0.42x (300–420.dp). The old 0.60x
                // banner was the single biggest reason the page did not look like Nuvio's.
                val heroWidthDp = LocalConfiguration.current.screenWidthDp.dp
                val heroHeight = remember(heroWidthDp, isWide) {
                    if (isWide) {
                        (heroWidthDp * 0.42f).coerceIn(300.dp, 420.dp)
                    } else {
                        (heroWidthDp * 1.33f).coerceIn(420.dp, 760.dp)
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(heroHeight)
                        .background(if (cinematic) Color.Transparent else tokens.surfaceColor),
                ) {
                    val customDetailsPoster = if (prefs.extended.customPosterOnDetails && prefs.extended.customPosterSourceUrl.isNotBlank()) {
                        NuvioCollectionCodec.resolveCustomPosterUrl(
                            template = prefs.extended.customPosterSourceUrl,
                            mediaId = item.id,
                            imdbId = item.imdbId,
                            kind = item.kind,
                            isLandscape = true,
                            isSquare = false,
                        )
                    } else null
                    var metaTrailerActive by remember(item.id) { mutableStateOf(false) }
                    var metaTrailerMuted by remember(item.id, prefs.extended.metaTrailerStartUnmuted) {
                        mutableStateOf(!prefs.extended.metaTrailerStartUnmuted)
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .then(if (cinematic) Modifier.featherArtwork() else Modifier),
                    ) {
                        MythosHeroArtwork(
                            backdropUrl = item.backdropUrl,
                            posterUrl = customDetailsPoster ?: item.posterUrl,
                            contentDescription = item.title,
                            isWideViewport = isWide,
                            alignmentBiasX = 0f,
                            alignmentBiasY = if (isWide) -0.74f else -0.78f,
                            mediaId = item.id,
                            onBackdropLoadError = { err ->
                                val swapped = if (err != null) viewModel.useTmdbArtworkFallback() else false
                                backdropLoadError = if (swapped) null else err
                            },
                            // 1.08 like Nuvio's hero: the crop zooms in slightly so no letterboxed
                            // edge of a backdrop is ever on screen.
                            modifier = Modifier.fillMaxSize().graphicsLayer {
                                alpha = heroRevealAlpha
                                scaleX = 1.08f
                                scaleY = 1.08f
                            },
                        )
                        HeroTrailerLayer(
                            trailerUrl = item.trailerUrl,
                            enabled = prefs.extended.metaHeroTrailerPlayback,
                            isVisible = true,
                            startUnmuted = prefs.extended.metaTrailerStartUnmuted,
                            startDelaySec = prefs.extended.metaTrailerStartDelaySec,
                            mutedOverride = metaTrailerMuted,
                            modifier = Modifier.fillMaxSize(),
                            onActiveChanged = { metaTrailerActive = it },
                        )
                    }
                    if (!cinematic) {
                        // Nuvio's bottom gradient, stops and all: the artwork fades into the page
                        // colour over the last 320.dp instead of being cut off by a surface edge.
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(320.dp)
                                .align(Alignment.BottomCenter)
                                .background(
                                    Brush.verticalGradient(
                                        colorStops = arrayOf(
                                            0.00f to Color.Transparent,
                                            0.16f to heroGradientColor.copy(alpha = 0.04f),
                                            0.32f to heroGradientColor.copy(alpha = 0.14f),
                                            0.50f to heroGradientColor.copy(alpha = 0.34f),
                                            0.68f to heroGradientColor.copy(alpha = 0.62f),
                                            0.84f to heroGradientColor.copy(alpha = 0.84f),
                                            1.00f to heroGradientColor,
                                        ),
                                    ),
                                ),
                        )
                    }
                    if (metaTrailerActive) {
                        HeroTrailerMuteChip(
                            muted = metaTrailerMuted,
                            onToggle = { metaTrailerMuted = !metaTrailerMuted },
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .statusBarsPadding()
                                .padding(horizontal = layout.edgePadding, vertical = 14.dp),
                        )
                    }

                    Box(
                        modifier = Modifier
                            .statusBarsPadding()
                            .padding(horizontal = layout.edgePadding, vertical = 14.dp)
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.52f))
                            .clickable(onClick = onBack),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = Color.White, modifier = Modifier.size(20.dp))
                    }

                    // Tablet / Landscape wide left-aligned hero info overlay (no 1100dp stretched planks or back-button overlap!)
                    if (isWide) {
                        Column(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .widthIn(max = 580.dp)
                                .padding(
                                    start = layout.edgePadding,
                                    end = layout.edgePadding,
                                    top = if (layout.isShortLandscape) 56.dp else 64.dp,
                                    bottom = if (layout.isShortLandscape) 18.dp else 22.dp,
                                ),
                        ) {
                            MythosTitleLogo(
                                title = item.title,
                                logoUrl = item.logoUrl,
                                alignment = Alignment.CenterStart,
                                textAlign = TextAlign.Start,
                                maxLogoHeight = if (layout.isShortLandscape) 56.dp else 90.dp,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Spacer(Modifier.height(10.dp))
                            DetailsMetaBadges(item = item, showOverallRatings = prefs.extended.showOverallRatings)
                            if (prefs.extended.mdbListUseOnHero && ui.externalRatings.isNotEmpty()) {
                                val heroBadge = ui.externalRatings.firstOrNull {
                                    it.source.contains("mdblist", true) || it.source.contains("imdb", true)
                                } ?: ui.externalRatings.first()
                                Spacer(Modifier.height(6.dp))
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(tokens.accent.copy(alpha = 0.22f))
                                        .border(0.75.dp, tokens.accent.copy(alpha = 0.45f), RoundedCornerShape(6.dp))
                                        .padding(horizontal = 8.dp, vertical = 3.dp),
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(heroBadge.label, style = MaterialTheme.typography.labelSmall, color = MythosColors.TextPrimary)
                                    Text(heroBadge.scoreText, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = Color.White)
                                }
                            }
                            if (item.tagline.isNotBlank() && prefs.extended.tmdbModuleDetails && !layout.isShortLandscape) {
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = item.tagline,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontStyle = FontStyle.Italic),
                                    color = MythosColors.TextPrimary.copy(alpha = 0.80f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (item.overview.isNotBlank() && !layout.isShortLandscape) {
                                Spacer(Modifier.height(10.dp))
                                Text(
                                    text = item.overview,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MythosColors.TextPrimary.copy(alpha = 0.86f),
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Spacer(Modifier.height(16.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Row(
                                    modifier = Modifier
                                        .widthIn(min = 160.dp)
                                        .netflixPress(pressedScale = 0.96f) { openSourcesFor(defaultStreamId, defaultLabel, defaultSeasonNum, defaultEpisodeNum, restart = false) }
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(Color.White)
                                        .padding(horizontal = 24.dp, vertical = 12.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Color.Black, modifier = Modifier.size(22.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(playLabel, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = Color.Black)
                                }
                            }
                        }
                    }
                }
            }

            item(key = "details_meta") {
                Column(modifier = Modifier.padding(horizontal = layout.edgePadding)) {
                    if (!isWide) {
                        MythosTitleLogo(
                            title = item.title,
                            logoUrl = item.logoUrl,
                            alignment = Alignment.CenterStart,
                            textAlign = TextAlign.Start,
                            maxLogoHeight = 72.dp,
                            modifier = Modifier.fillMaxWidth(0.86f),
                        )
                        Spacer(Modifier.height(10.dp))
                        DetailsMetaBadges(item = item, showOverallRatings = prefs.extended.showOverallRatings)
                        if (prefs.extended.mdbListUseOnHero && ui.externalRatings.isNotEmpty()) {
                            val heroBadge = ui.externalRatings.firstOrNull {
                                it.source.contains("mdblist", true) || it.source.contains("imdb", true)
                            } ?: ui.externalRatings.first()
                            Spacer(Modifier.height(6.dp))
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(tokens.accent.copy(alpha = 0.22f))
                                    .border(0.75.dp, tokens.accent.copy(alpha = 0.45f), RoundedCornerShape(6.dp))
                                    .padding(horizontal = 8.dp, vertical = 3.dp),
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(heroBadge.label, style = MaterialTheme.typography.labelSmall, color = MythosColors.TextPrimary)
                                Text(heroBadge.scoreText, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = Color.White)
                            }
                        }
                        if (prefs.extended.showRatingMap && ui.externalRatings.isNotEmpty()) {
                            Spacer(Modifier.height(6.dp))
                            val distinctRatings = remember(ui.externalRatings) { ui.externalRatings.distinctBy { it.source } }
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(distinctRatings, key = { it.source }) { badge ->
                                    Row(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(Color.White.copy(alpha = 0.08f))
                                            .border(0.5.dp, Color.White.copy(alpha = 0.12f), CircleShape)
                                            .padding(horizontal = 9.dp, vertical = 3.dp),
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(badge.label, style = MaterialTheme.typography.labelSmall, color = MythosColors.TextMuted)
                                        Text(badge.scoreText, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = Color.White)
                                    }
                                }
                            }
                        }
                        if (item.tagline.isNotBlank() && prefs.extended.tmdbModuleDetails) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = item.tagline,
                                style = MaterialTheme.typography.bodyMedium.copy(fontStyle = FontStyle.Italic),
                                color = MythosColors.TextSecondary.copy(alpha = 0.85f),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        item.originalTitle?.takeIf { it.isNotBlank() && it != item.title }?.let { orig ->
                            Spacer(Modifier.height(4.dp))
                            Text("Original: $orig", style = MaterialTheme.typography.labelSmall, color = MythosColors.TextMuted)
                        }
                        Spacer(Modifier.height(16.dp))

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .netflixPress(pressedScale = 0.97f) { openSourcesFor(defaultStreamId, defaultLabel, defaultSeasonNum, defaultEpisodeNum, restart = false) }
                                .clip(RoundedCornerShape(6.dp))
                                .background(Color.White)
                                .padding(vertical = 12.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Color.Black)
                            Spacer(Modifier.width(4.dp))
                            Text(playLabel, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = Color.Black)
                        }
                    }

                    if (prefs.iconActionRow) {
                        Spacer(Modifier.height(16.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            item {
                                ActionIcon(if (ui.isSaved) Icons.Rounded.Check else Icons.Rounded.Add, if (ui.isSaved) "In List" else "My List") {
                                    viewModel.toggleSave(prefs.activeProfileId, item)
                                }
                            }
                            // Where Download used to sit: the assistant, for this title. Downloads
                            // are still reached from the stream list, one tap further in.
                            // Tap asks about this title; hold decides which model answers it.
                            item {
                                ActionOrb(
                                    label = "Ask AI",
                                    onClick = { askSheetOpen = true },
                                    onLongClick = onChooseModel,
                                )
                            }
                            if (ui.resumePositionMs > 15_000L) {
                                item {
                                    ActionIcon(Icons.Rounded.Replay, "Start Over") { openSourcesFor(defaultStreamId, defaultLabel, defaultSeasonNum, defaultEpisodeNum, restart = true) }
                                }
                            }
                            if (prefs.extended.metaShowShuffle && currentEpisodes.size > 1) {
                                item {
                                    ActionIcon(Icons.Rounded.Shuffle, "Random") {
                                        val pick = currentEpisodes.random()
                                        val pickStreamId = pick.id.takeIf { it.isNotBlank() } ?: "${item.id}:${pick.seasonNumber}:${pick.episodeNumber}"
                                        openSourcesFor(pickStreamId, "${item.title} S${pick.seasonNumber}E${pick.episodeNumber}", pick.seasonNumber, pick.episodeNumber)
                                    }
                                }
                            }
                            item {
                                ActionIcon(
                                    if (isDefaultWatched) Icons.Rounded.CheckCircle else Icons.Rounded.Check,
                                    if (isDefaultWatched) "Watched" else "Mark Seen",
                                    tint = if (isDefaultWatched) tokens.accent else Color.White,
                                ) {
                                    viewModel.toggleWatched(prefs.activeProfileId, item, mediaType, if (defaultEp != null) defaultLabel else "main")
                                }
                            }
                            item {
                                ActionIcon(Icons.Rounded.Subtitles, "${ui.subtitles.size} Subs") { openSourcesFor(defaultStreamId, defaultLabel, defaultSeasonNum, defaultEpisodeNum) }
                            }
                            if (prefs.extended.tmdbEnabled && prefs.extended.tmdbModuleTrailers) {
                                item.trailerUrl?.takeIf { it.isNotBlank() }?.let { trailer ->
                                    item {
                                        ActionIcon(Icons.AutoMirrored.Rounded.OpenInNew, "Trailer") {
                                            runCatching {
                                                context.startActivity(Intent(Intent.ACTION_VIEW, trailer.toUri()))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    val missingBackdrop = !ArtworkPolicy.hasRealBackdrop(item.backdropUrl, item.posterUrl)
                    val isSeriesLikeItem = item.kind == MediaKind.SERIES || item.kind == MediaKind.ANIME ||
                        mediaType.equals("series", true) || mediaType.equals("anime", true)
                    val missingEpisodes = isSeriesLikeItem && item.kind != MediaKind.MOVIE &&
                        item.seasons.none { it.episodes.isNotEmpty() }
                    val backdropReason = when {
                        backdropLoadError != null -> "Backdrop failed: $backdropLoadError"
                        ui.metaAddonErrors.isNotEmpty() -> ui.metaAddonErrors.first()
                        missingBackdrop -> "No backdrop returned by ${item.sourceName.ifBlank { "addon" }}"
                        else -> null
                    }
                    if (ui.metaFinalized && backdropReason != null && (missingBackdrop || missingEpisodes || backdropLoadError != null)) {
                        val missingLabel = when {
                            backdropLoadError != null -> "Artwork load error"
                            missingBackdrop && missingEpisodes -> "Missing artwork & episodes"
                            missingEpisodes -> "Missing episodes"
                            else -> "Missing backdrop artwork"
                        }
                        val hint = friendlyMetaErrorHint(backdropReason)
                        Spacer(Modifier.height(12.dp))
                        Row(
                            modifier = Modifier
                                .widthIn(max = 760.dp)
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(MythosColors.Elevated.copy(alpha = 0.72f))
                                .border(0.75.dp, MythosColors.HairlineSubtle, RoundedCornerShape(10.dp))
                                .clickable {
                                    backdropLoadError = null
                                    viewModel.load(mediaId, mediaType, prefs, forceRefresh = true, sourceAddonId = sourceAddonId)
                                }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, tint = tokens.accent, modifier = Modifier.size(15.dp))
                            Text(
                                text = "$missingLabel · $backdropReason${if (hint != null) " ($hint)" else ""} · Tap to retry",
                                style = MaterialTheme.typography.labelSmall,
                                color = MythosColors.TextSecondary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }

                    if (item.overview.isNotBlank() && showOverviewTab && (!isWide || layout.isShortLandscape)) {
                        Spacer(Modifier.height(14.dp))
                        Text(
                            item.overview,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MythosColors.TextSecondary,
                            modifier = Modifier.widthIn(max = 760.dp),
                        )
                    }
                }
            }

            if (prefs.extended.metaTabLayout) {
                item(key = "details_meta_tabs") {
                    val tabs = listOf("Overview", "Episodes", "Cast", "Similar")
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = layout.edgePadding, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        itemsIndexed(tabs, key = { _, label -> label }) { idx, label ->
                            val selected = metaSelectedTab == idx
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(if (selected) tokens.accent else Color.White.copy(alpha = 0.08f))
                                    .clickable { metaSelectedTab = idx }
                                    .padding(horizontal = 14.dp, vertical = 7.dp),
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium),
                                    color = Color.White,
                                )
                            }
                        }
                    }
                }
            }

            if (showCastTab && item.cast.isNotEmpty() && prefs.extended.tmdbModuleCredits) {
                item(key = "details_cast", contentType = "cast") {
                    Column(modifier = Modifier.padding(horizontal = layout.edgePadding)) {
                        Spacer(Modifier.height(18.dp))
                        Text("Cast", style = MaterialTheme.typography.titleMedium, color = Color.White)
                        Spacer(Modifier.height(10.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            itemsIndexed(item.cast.take(16), key = { idx, m -> "cast_${idx}_${m.name}" }) { _, member ->
                                val initials = remember(member.name) {
                                    member.name.split(" ").take(2).mapNotNull { it.firstOrNull()?.uppercaseChar() }.joinToString("")
                                }
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier.width(74.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(56.dp)
                                            .clip(CircleShape)
                                            .background(tokens.mistColor)
                                            .border(1.dp, MythosColors.HairlineStrong, CircleShape),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        val rawAvatar = member.avatarUrl?.trim()?.takeIf { it.isNotEmpty() }
                                        var avatarFailed by remember(rawAvatar) { mutableStateOf(false) }
                                        // Crisp 256px max decode (zero upscaling, no w185->w780 bloat) with initials fallback.
                                        val castAvatarReq = remember(rawAvatar) {
                                            rawAvatar?.let {
                                                ImageRequest.Builder(context)
                                                    .data(it)
                                                    .size(256, 256)
                                                    .scale(Scale.FILL)
                                                    .precision(Precision.INEXACT)
                                                    .build()
                                            }
                                        }
                                        if (castAvatarReq != null && !avatarFailed) {
                                            AsyncImage(
                                                model = castAvatarReq,
                                                contentDescription = member.name,
                                                contentScale = ContentScale.Crop,
                                                onError = { avatarFailed = true },
                                                modifier = Modifier.fillMaxSize().clip(CircleShape),
                                            )
                                        } else {
                                            Text(
                                                text = initials,
                                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                                color = MythosColors.TextPrimary,
                                            )
                                        }
                                    }
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        member.name,
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                        color = MythosColors.TextPrimary,
                                        maxLines = 1,
                                        textAlign = TextAlign.Center,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (member.role.isNotBlank() && !member.role.equals("Cast", true)) {
                                        Text(
                                            member.role,
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                            color = MythosColors.TextMuted,
                                            maxLines = 1,
                                            textAlign = TextAlign.Center,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (showOverviewTab && prefs.extended.inAppRatingEnabled) {
                item(key = "details_user_rating", contentType = "user_rating") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = layout.edgePadding)
                            .padding(top = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = if (ui.userRating > 0) "Your Rating" else "Rate this title",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MythosColors.TextMuted,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            (1..5).forEach { star ->
                                val filled = star <= ui.userRating
                                Icon(
                                    imageVector = if (filled) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                                    contentDescription = "Rate $star stars",
                                    tint = if (filled) tokens.accent else MythosColors.TextMuted.copy(alpha = 0.65f),
                                    modifier = Modifier
                                        .size(26.dp)
                                        .clip(CircleShape)
                                        .clickable {
                                            val next = if (star == ui.userRating) 0 else star
                                            viewModel.setRating(prefs.activeProfileId, item, next)
                                        }
                                        .padding(2.dp),
                                )
                            }
                        }
                    }
                }
            }

            if (showOverviewTab && prefs.extended.tmdbEnabled &&
                ((prefs.extended.tmdbModuleProductions && (ui.studioBadges.isNotEmpty() || ui.studios.isNotEmpty())) ||
                    (prefs.extended.tmdbModuleNetworks && (ui.networkBadges.isNotEmpty() || ui.networks.isNotEmpty())))
            ) {
                item(key = "details_studios_networks", contentType = "company_logos") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        if (prefs.extended.tmdbModuleNetworks && (ui.networkBadges.isNotEmpty() || ui.networks.isNotEmpty())) {
                            val resolvedNetworks = remember(ui.networkBadges, ui.networks) {
                                (if (ui.networkBadges.isNotEmpty()) ui.networkBadges else ui.networks.map { TmdbCompanyBadge(name = it) })
                                    .distinctBy { it.name.lowercase(Locale.ROOT) }
                            }
                            Text(
                                "Networks",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MythosColors.TextMuted,
                                modifier = Modifier.padding(horizontal = layout.edgePadding),
                            )
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = layout.edgePadding),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                items(resolvedNetworks, key = { "net_${it.id}_${it.name}" }) { badge ->
                                    CompanyLogoBadgeCard(
                                        badge = badge,
                                        isNetwork = true,
                                        accent = tokens.accent,
                                    )
                                }
                            }
                        }
                        if (prefs.extended.tmdbModuleProductions && (ui.studioBadges.isNotEmpty() || ui.studios.isNotEmpty())) {
                            val resolvedStudios = remember(ui.studioBadges, ui.studios) {
                                (if (ui.studioBadges.isNotEmpty()) ui.studioBadges else ui.studios.map { TmdbCompanyBadge(name = it) })
                                    .distinctBy { it.name.lowercase(Locale.ROOT) }
                            }
                            Text(
                                "Productions",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MythosColors.TextMuted,
                                modifier = Modifier.padding(horizontal = layout.edgePadding),
                            )
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = layout.edgePadding),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                items(resolvedStudios, key = { "studio_${it.id}_${it.name}" }) { badge ->
                                    CompanyLogoBadgeCard(
                                        badge = badge,
                                        isNetwork = false,
                                        accent = tokens.accent,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (showOverviewTab && prefs.extended.tmdbEnabled && prefs.extended.tmdbModuleArtwork && ui.artworkUrls.isNotEmpty()) {
                item(key = "details_artwork", contentType = "artwork") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 20.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            "Artwork",
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = layout.edgePadding),
                        )
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = layout.edgePadding),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            itemsIndexed(ui.artworkUrls, key = { idx, url -> "art_${idx}_$url" }) { _, artUrl ->
                                val upgradedArtUrl = remember(artUrl) {
                                    ImageUrlUpgrader.upgrade(artUrl, preferHighResBackdrop = true) ?: artUrl
                                }
                                val artReq = remember(upgradedArtUrl) {
                                    ImageRequest.Builder(context)
                                        .data(upgradedArtUrl)
                                        .size(1280, 720)
                                        .scale(Scale.FILL)
                                        .precision(Precision.INEXACT)
                                        .build()
                                }
                                AsyncImage(
                                    model = artReq,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .width(210.dp)
                                        .aspectRatio(16f / 9f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(tokens.mistColor)
                                        .border(0.75.dp, MythosColors.HairlineSubtle, RoundedCornerShape(10.dp)),
                                )
                            }
                        }
                    }
                }
            }

            // Organized Metadata & Credits Card (memoized for smooth scrolling)
            if (showOverviewTab && detailRows.isNotEmpty()) {
                item(key = "details_credits", contentType = "credits") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = layout.edgePadding)
                            .widthIn(max = 760.dp),
                    ) {
                        Spacer(Modifier.height(20.dp))
                        detailRows.forEachIndexed { idx, (label, value) ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.Top,
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MythosColors.TextMuted,
                                    modifier = Modifier.width(82.dp),
                                )
                                Text(
                                    text = value,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MythosColors.TextPrimary,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            if (idx < detailRows.lastIndex) {
                                Box(
                                    Modifier
                                        .fillMaxWidth()
                                        .height(0.5.dp)
                                        .background(Color.White.copy(alpha = 0.08f)),
                                )
                            }
                        }
                    }
                }
            }

            if (showEpisodesTab && item.kind != MediaKind.MOVIE && item.seasons.isNotEmpty() && prefs.extended.tmdbModuleEpisodes) {
                item(key = "details_episodes_header", contentType = "ep_header") {
                    Column(modifier = Modifier.padding(horizontal = layout.edgePadding)) {
                        Spacer(Modifier.height(26.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Episodes", style = MaterialTheme.typography.headlineSmall)
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(tokens.mistColor)
                                    .border(0.75.dp, MythosColors.HairlineSubtle, RoundedCornerShape(8.dp))
                                    .clickable { viewModel.cycleEpisodeSort() }
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.Sort, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                                Text(ui.episodeSort.name.replace("_", " "), style = MaterialTheme.typography.labelSmall, color = Color.White)
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        MythosInputField(
                            value = ui.episodeQuery,
                            onValueChange = { viewModel.setEpisodeQuery(it) },
                            placeholder = "Search episodes...",
                            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = MythosColors.TextMuted, modifier = Modifier.size(18.dp)) },
                            modifier = Modifier.widthIn(max = if (isWide) 460.dp else 1000.dp),
                        )
                        Spacer(Modifier.height(12.dp))
                    }
                }

                item(key = "season_tabs", contentType = "season_tabs") {
                    val distinctSeasons = remember(item.seasons) {
                        item.seasons
                            .distinctBy { it.number }
                            .sortedBy { if (it.number == 0) Int.MAX_VALUE else it.number }
                    }
                    val showSeasonCards = prefs.extended.tmdbEnabled &&
                        prefs.extended.tmdbModuleSeasonPosters &&
                        ui.seasonPosters.isNotEmpty()
                    val seasonPosterMap = remember(ui.seasonPosters) { ui.seasonPosters.toMap() }
                    val seasonListState = rememberLazyListState()
                    LaunchedEffect(selectedSeason, distinctSeasons) {
                        val targetIdx = distinctSeasons.indexOfFirst { it.number == selectedSeason }
                        if (targetIdx >= 0) {
                            seasonListState.animateScrollToItem(targetIdx)
                        }
                    }
                    // Unified single LazyRow so every "Season N" / "Specials" header stays locked 1:1 above its card,
                    // Specials (Season 0) is never dropped, and missing TMDB season posters gracefully fall back.
                    if (showSeasonCards) {
                        LazyRow(
                            state = seasonListState,
                            contentPadding = PaddingValues(horizontal = layout.edgePadding),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            items(distinctSeasons, key = { "sc_${it.number}" }) { season ->
                                val sel = season.number == selectedSeason
                                val seasonLabel = if (season.number == 0) {
                                    "Specials"
                                } else {
                                    season.title.ifBlank { "Season ${season.number}" }
                                }
                                val shortTag = if (season.number == 0) "SP" else "S${season.number}"
                                val dedicatedPoster = seasonPosterMap[season.number]?.takeIf { it.isNotBlank() }
                                val rawPosterUrl = dedicatedPoster ?: item.posterUrl?.takeIf { it.isNotBlank() }
                                val upgradedPosterUrl = remember(rawPosterUrl) {
                                    rawPosterUrl?.let { ImageUrlUpgrader.upgrade(it, preferHighResBackdrop = false) ?: it }
                                }
                                var posterFailed by remember(upgradedPosterUrl) { mutableStateOf(false) }
                                val req = remember(upgradedPosterUrl) {
                                    upgradedPosterUrl?.let {
                                        ImageRequest.Builder(context)
                                            .data(it)
                                            .size(780, 1170)
                                            .scale(Scale.FILL)
                                            .precision(Precision.INEXACT)
                                            .build()
                                    }
                                }
                                Column(
                                    modifier = Modifier
                                        .width(88.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { selectedSeason = season.number }
                                        .padding(vertical = 4.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    Text(
                                        text = seasonLabel,
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                                            fontSize = 12.sp,
                                        ),
                                        color = if (sel) Color.White else MythosColors.TextMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Box(
                                        modifier = Modifier
                                            .width(if (sel) 36.dp else 0.dp)
                                            .height(2.5.dp)
                                            .clip(CircleShape)
                                            .background(tokens.accent),
                                    )
                                    Spacer(Modifier.height(6.dp))
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .aspectRatio(2f / 3f)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(tokens.mistColor)
                                            .border(
                                                if (sel) 1.5.dp else 0.75.dp,
                                                if (sel) tokens.accent else MythosColors.HairlineSubtle,
                                                RoundedCornerShape(10.dp),
                                            ),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        if (req != null && !posterFailed) {
                                            AsyncImage(
                                                model = req,
                                                contentDescription = seasonLabel,
                                                contentScale = ContentScale.Crop,
                                                alpha = if (sel) 1f else 0.74f,
                                                onError = { posterFailed = true },
                                                modifier = Modifier.fillMaxSize(),
                                            )
                                            if (dedicatedPoster == null) {
                                                // Using series poster fallback: show subtle scrim + tag so seasons stay distinguishable.
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxSize()
                                                        .background(
                                                            Brush.verticalGradient(
                                                                colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f)),
                                                            ),
                                                        ),
                                                )
                                                Text(
                                                    text = shortTag,
                                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                    color = Color.White,
                                                    modifier = Modifier
                                                        .align(Alignment.BottomCenter)
                                                        .padding(bottom = 8.dp)
                                                        .clip(RoundedCornerShape(6.dp))
                                                        .background(Color.Black.copy(alpha = 0.65f))
                                                        .border(0.5.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(6.dp))
                                                        .padding(horizontal = 8.dp, vertical = 2.dp),
                                                )
                                            }
                                        } else {
                                            Text(
                                                text = shortTag,
                                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                                color = if (sel) tokens.accent else MythosColors.TextPrimary,
                                            )
                                        }
                                    }
                                    Spacer(Modifier.height(4.dp))
                                    val epCount = season.episodes.size
                                    Text(
                                        text = "$epCount ${if (epCount == 1) "ep" else "eps"}",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 10.sp,
                                            fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal,
                                        ),
                                        color = if (sel) tokens.accent else MythosColors.TextMuted,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    } else {
                        LazyRow(
                            state = seasonListState,
                            contentPadding = PaddingValues(horizontal = layout.edgePadding),
                            horizontalArrangement = Arrangement.spacedBy(18.dp),
                        ) {
                            items(distinctSeasons, key = { it.number }) { season ->
                                val sel = season.number == selectedSeason
                                val seasonLabel = if (season.number == 0) {
                                    "Specials"
                                } else {
                                    season.title.ifBlank { "Season ${season.number}" }
                                }
                                Column(
                                    modifier = Modifier.clickable { selectedSeason = season.number }.padding(vertical = 4.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    Text(
                                        text = seasonLabel,
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                                        ),
                                        color = if (sel) Color.White else MythosColors.TextMuted,
                                    )
                                    Spacer(Modifier.height(5.dp))
                                    Box(
                                        modifier = Modifier
                                            .width(if (sel) 42.dp else 0.dp)
                                            .height(2.5.dp)
                                            .clip(CircleShape)
                                            .background(tokens.accent),
                                    )
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                }

                // 2-column episode cards on rotated tablet / wide screens, crisp single list on phone
                if (isWide) {
                    itemsIndexed(
                        episodeRows,
                        key = { rIdx, pair -> "ep_row_${selectedSeason}_${rIdx}_${pair.first().id}" },
                        contentType = { _, _ -> "episode_row" },
                    ) { _, pair ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = layout.edgePadding, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            pair.forEach { ep ->
                                val epKey = "${item.title} S${ep.seasonNumber}E${ep.episodeNumber}"
                                EpisodeCardItem(
                                    item = item,
                                    ep = ep,
                                    isWatched = epKey in ui.watchedEpisodeKeys,
                                    blurUnwatched = prefs.extended.metaBlurUnwatchedEpisodes && epKey !in ui.watchedEpisodeKeys,
                                    showRating = prefs.extended.tmdbModuleEpisodeRatings && prefs.extended.showEpisodeRatings,
                                    progress = ui.episodeProgressMap[epKey] ?: ep.watchedProgress,
                                    accent = tokens.accent,
                                    compactWide = true,
                                    cornerRadiusDp = prefs.extended.posterCornerRadiusDp,
                                    cardDepthEnabled = prefs.extended.cardDepthEnabled,
                                    cardDepthEdge = prefs.extended.cardDepthEdge,
                                    cardDepthSheen = prefs.extended.cardDepthSheen,
                                    cardDepthCoverage = prefs.extended.cardDepthCoverage,
                                    onClick = {
                                        val epStreamId = ep.id.takeIf { it.isNotBlank() } ?: "${item.id}:${ep.seasonNumber}:${ep.episodeNumber}"
                                        openSourcesFor(epStreamId, epKey, ep.seasonNumber, ep.episodeNumber)
                                    },
                                    onLongClick = { viewModel.toggleWatched(prefs.activeProfileId, item, mediaType, epKey) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            if (pair.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                } else {
                    itemsIndexed(
                        currentEpisodes,
                        key = { i, it -> "${it.seasonNumber}_${it.episodeNumber}_${it.id}_$i" },
                        contentType = { _, _ -> "episode" },
                    ) { _, ep ->
                        val epKey = "${item.title} S${ep.seasonNumber}E${ep.episodeNumber}"
                        EpisodeCardItem(
                            item = item,
                            ep = ep,
                            isWatched = epKey in ui.watchedEpisodeKeys,
                            blurUnwatched = prefs.extended.metaBlurUnwatchedEpisodes && epKey !in ui.watchedEpisodeKeys,
                            showRating = prefs.extended.tmdbModuleEpisodeRatings && prefs.extended.showEpisodeRatings,
                            progress = ui.episodeProgressMap[epKey] ?: ep.watchedProgress,
                            accent = tokens.accent,
                            compactWide = false,
                            cornerRadiusDp = prefs.extended.posterCornerRadiusDp,
                            cardDepthEnabled = prefs.extended.cardDepthEnabled,
                            cardDepthEdge = prefs.extended.cardDepthEdge,
                            cardDepthSheen = prefs.extended.cardDepthSheen,
                            cardDepthCoverage = prefs.extended.cardDepthCoverage,
                            onClick = {
                                val epStreamId = ep.id.takeIf { it.isNotBlank() } ?: "${item.id}:${ep.seasonNumber}:${ep.episodeNumber}"
                                openSourcesFor(epStreamId, epKey, ep.seasonNumber, ep.episodeNumber)
                            },
                            onLongClick = { viewModel.toggleWatched(prefs.activeProfileId, item, mediaType, epKey) },
                            modifier = Modifier.padding(horizontal = layout.edgePadding, vertical = 6.dp),
                        )
                    }
                }
            }

            // Franchise Collection rail (TMDB optional, clean matte obsidian styling)
            if (showSimilarTab && prefs.extended.tmdbEnabled && prefs.extended.tmdbModuleCollections && ui.collectionItems.isNotEmpty()) {
                item(key = "tmdb_collection_rail", contentType = "poster_rail") {
                    DetailsPosterRail(
                        title = ui.collectionTitle.ifBlank { "Collection" },
                        items = ui.collectionItems,
                        cornerRadiusDp = prefs.extended.posterCornerRadiusDp,
                        cardDepthEnabled = prefs.extended.cardDepthEnabled,
                        cardDepthEdge = prefs.extended.cardDepthEdge,
                        cardDepthSheen = prefs.extended.cardDepthSheen,
                        cardDepthCoverage = prefs.extended.cardDepthCoverage,
                        hideLabel = prefs.extended.posterHideLabels,
                        globalShapeMode = prefs.extended.effectiveGlobalPosterShape(prefs.landscapeGrid),
                        showLogoOverlay = prefs.extended.landscapeBackdropWithLogo,
                        customPosterTemplate = if (prefs.extended.customPosterOnHome) prefs.extended.customPosterSourceUrl else "",
                        onItemClick = { rec ->
                            onOpenDetails(rec.routeMediaType(), rec.id)
                        },
                    )
                }
            }

            // "More Like This" recommendations rail (TMDB optional, clean matte obsidian styling)
            if (showSimilarTab && prefs.extended.tmdbEnabled && prefs.extended.tmdbModuleMoreLikeThis && (item.kind != MediaKind.MOVIE || (prefs.player.movieRecommendations && prefs.extended.movieRecommendationsEnabled)) && ui.recommendations.isNotEmpty()) {
                item(key = "tmdb_recommendations_rail", contentType = "poster_rail") {
                    val recSourceLabel = if (prefs.extended.trackingRecommendationsSource != app.mythos.core.model.TrackingSourceOption.LOCAL) {
                        "More Like This · ${prefs.extended.trackingRecommendationsSource.label} fallback"
                    } else {
                        "More Like This"
                    }
                    DetailsPosterRail(
                        title = recSourceLabel,
                        items = ui.recommendations,
                        cornerRadiusDp = prefs.extended.posterCornerRadiusDp,
                        cardDepthEnabled = prefs.extended.cardDepthEnabled,
                        cardDepthEdge = prefs.extended.cardDepthEdge,
                        cardDepthSheen = prefs.extended.cardDepthSheen,
                        cardDepthCoverage = prefs.extended.cardDepthCoverage,
                        hideLabel = prefs.extended.posterHideLabels,
                        globalShapeMode = prefs.extended.effectiveGlobalPosterShape(prefs.landscapeGrid),
                        showLogoOverlay = prefs.extended.landscapeBackdropWithLogo,
                        customPosterTemplate = if (prefs.extended.customPosterOnHome) prefs.extended.customPosterSourceUrl else "",
                        onItemClick = { rec ->
                            onOpenDetails(rec.routeMediaType(), rec.id)
                        },
                    )
                }
            }

            // Optional Community Reviews section controlled by trackingShowComments
            if (prefs.extended.trackingShowComments) {
                item(key = "tracking_community_comments", contentType = "reviews") {
                    LaunchedEffect(item.id, ui.tmdbId, prefs.tmdbApiKey) {
                        if (ui.tmdbId > 0L && prefs.tmdbApiKey.isNotBlank()) {
                            viewModel.loadReviewsIfNeeded(prefs.tmdbApiKey, mediaType, ui.tmdbId)
                        }
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = layout.edgePadding, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "Comments & Reviews",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = Color.White,
                        )
                        if (ui.reviews.isEmpty()) {
                            Text(
                                text = if (prefs.tmdbApiKey.isBlank()) {
                                    "Add a TMDB API key in Settings → Integrations to load community reviews."
                                } else {
                                    "No community reviews available for this title yet."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MythosColors.TextMuted,
                            )
                        } else {
                            ui.reviews.forEach { (author, body) ->
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(Color.White.copy(alpha = 0.05f))
                                        .border(0.75.dp, MythosColors.HairlineSubtle, RoundedCornerShape(12.dp))
                                        .padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Text(
                                        text = author,
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = tokens.accent,
                                    )
                                    Text(
                                        text = body,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MythosColors.TextSecondary,
                                        maxLines = 4,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Outside the list on purpose: a sheet composed inside a lazy item is disposed the moment
        // the item scrolls off, which would close it under the person's finger.
        if (askSheetOpen) {
            AiPromptSheet(
                title = "Ask about ${item.title}",
                prompts = titlePrompts(item.title, item.year),
                accent = tokens.accent,
                placeholder = "Ask something else about ${item.title}…",
                customPrefix = "About ${item.title}${if (item.year > 0) " (${item.year})" else ""}:",
                onPick = { prompt ->
                    askSheetOpen = false
                    onAskAi(prompt.text)
                },
                onDismiss = { askSheetOpen = false },
            )
        }
    }
}

@Composable
private fun DetailsPosterRail(
    title: String,
    items: List<MediaItem>,
    cornerRadiusDp: Int? = null,
    cardDepthEnabled: Boolean = true,
    cardDepthEdge: CardDepthEdge = CardDepthEdge.SUBTLE,
    cardDepthSheen: CardDepthSheen = CardDepthSheen.OFF,
    cardDepthCoverage: CardDepthCoverage = CardDepthCoverage.TOP,
    hideLabel: Boolean = false,
    globalShapeMode: GlobalPosterShapeMode = GlobalPosterShapeMode.AUTO,
    showLogoOverlay: Boolean = false,
    customPosterTemplate: String = "",
    onItemClick: (MediaItem) -> Unit,
) {
    val layout = LocalMythosLayout.current
    Column(modifier = Modifier.fillMaxWidth().padding(top = 26.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall,
            color = Color.White,
            modifier = Modifier.padding(horizontal = layout.edgePadding),
        )
        Spacer(Modifier.height(12.dp))
        val distinctRecs = remember(items) { items.distinctBy { it.id } }
        LazyRow(
            contentPadding = PaddingValues(horizontal = layout.edgePadding),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(distinctRecs, key = { "${title}_${it.id}" }) { rec ->
                val itemShape = when (globalShapeMode) {
                    GlobalPosterShapeMode.POSTER -> CollectionTileShape.POSTER
                    GlobalPosterShapeMode.SQUARE -> CollectionTileShape.SQUARE
                    GlobalPosterShapeMode.WIDE -> CollectionTileShape.WIDE
                    GlobalPosterShapeMode.AUTO -> when (rec.posterShape) {
                        PosterShape.LANDSCAPE -> CollectionTileShape.WIDE
                        PosterShape.SQUARE -> CollectionTileShape.SQUARE
                        PosterShape.POSTER -> CollectionTileShape.POSTER
                    }
                }
                val isLand = itemShape == CollectionTileShape.WIDE
                val isSq = itemShape == CollectionTileShape.SQUARE
                val cardW = when {
                    isLand -> if (layout.isWideBillboard) 232.dp else 196.dp
                    isSq -> if (layout.isWideBillboard) 156.dp else 132.dp
                    else -> if (layout.isWideBillboard) 142.dp else 116.dp
                }
                val customImg = if (customPosterTemplate.isNotBlank()) {
                    NuvioCollectionCodec.resolveCustomPosterUrl(
                        template = customPosterTemplate,
                        mediaId = rec.id,
                        imdbId = rec.imdbId,
                        kind = rec.kind,
                        isLandscape = isLand,
                        isSquare = isSq,
                    )
                } else null
                MythosPosterCard(
                    title = rec.title,
                    imageUrl = customImg ?: if (isLand) (rec.backdropUrl?.takeIf { ArtworkPolicy.hasRealBackdrop(it, rec.posterUrl) } ?: rec.posterUrl) else (rec.posterUrl ?: rec.backdropUrl),
                    landscape = isLand,
                    aspectRatioOverride = if (isSq) 1f else null,
                    rating = rec.rating,
                    cornerRadiusDp = cornerRadiusDp,
                    cardDepthEnabled = cardDepthEnabled,
                    cardDepthEdge = cardDepthEdge,
                    cardDepthSheen = cardDepthSheen,
                    cardDepthCoverage = cardDepthCoverage,
                    hideLabel = hideLabel,
                    logoUrl = rec.logoUrl,
                    showLogoOverlay = showLogoOverlay,
                    onClick = { onItemClick(rec) },
                    modifier = Modifier.width(cardW),
                )
            }
        }
    }
}

private fun formatRuntimeMinutes(minutes: Int): String = when {
    minutes >= 60 && minutes % 60 == 0 -> "${minutes / 60}h"
    minutes >= 60 -> "${minutes / 60}h ${minutes % 60}m"
    else -> "${minutes}m"
}

@Composable
private fun DetailsMetaBadges(item: MediaItem, showOverallRatings: Boolean = true) {
    val tokens = LocalMythosTokens.current
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (item.ageRating.isNotBlank()) {
            NetflixBadge(
                label = item.ageRating,
                backgroundColor = Color.White.copy(alpha = 0.12f),
                borderColor = Color.White.copy(alpha = 0.22f),
            )
        }
        val facts = buildList {
            if (showOverallRatings && item.rating > 0f) add("★ ${String.format(Locale.US, "%.1f", item.rating)}")
            if (item.year > 0) add(item.year.toString())
            item.runtimeMinutes?.takeIf { it > 0 }?.let { add(formatRuntimeMinutes(it)) }
            if (item.status.isNotBlank()) add(item.status)
            else if (item.kind != MediaKind.MOVIE && item.seasons.isNotEmpty()) {
                val regularCount = item.seasons.count { it.number > 0 }.takeIf { it > 0 } ?: item.seasons.size
                add("$regularCount ${if (regularCount == 1) "Season" else "Seasons"}")
            }
        }
        if (facts.isNotEmpty()) {
            Text(
                facts.joinToString(" · "),
                style = MaterialTheme.typography.labelMedium,
                color = MythosColors.TextSecondary,
                maxLines = 1,
            )
        }
        if (item.genres.isNotEmpty()) {
            Text(
                item.genres.take(3).joinToString(" · "),
                style = MaterialTheme.typography.labelMedium,
                color = tokens.accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@kotlin.OptIn(ExperimentalFoundationApi::class)
@Composable
private fun EpisodeCardItem(
    item: MediaItem,
    ep: Episode,
    isWatched: Boolean,
    blurUnwatched: Boolean = false,
    showRating: Boolean = true,
    progress: Float,
    accent: Color,
    compactWide: Boolean,
    cornerRadiusDp: Int = 10,
    cardDepthEnabled: Boolean = true,
    cardDepthEdge: CardDepthEdge = CardDepthEdge.SUBTLE,
    cardDepthSheen: CardDepthSheen = CardDepthSheen.OFF,
    cardDepthCoverage: CardDepthCoverage = CardDepthCoverage.TOP,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalMythosTokens.current
    val outerRadius = cornerRadiusDp.coerceIn(0, 28).dp
    val thumbRadius = (cornerRadiusDp.coerceIn(0, 24) * 0.75f).dp
    val shape = RoundedCornerShape(outerRadius)
    val thumbShape = RoundedCornerShape(thumbRadius)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (compactWide) tokens.surfaceColor else Color.Transparent)
            .then(
                if (compactWide) Modifier.mythosCardDepth(
                    shape = shape,
                    enabled = cardDepthEnabled,
                    edge = cardDepthEdge,
                    sheen = cardDepthSheen,
                    coverage = cardDepthCoverage,
                ) else Modifier,
            )
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .then(if (compactWide) Modifier.padding(10.dp) else Modifier.padding(vertical = 4.dp)),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .width(if (compactWide) 148.dp else 138.dp)
                .aspectRatio(16f / 9f)
                .clip(thumbShape)
                .background(tokens.mistColor)
                .mythosCardDepth(
                    shape = thumbShape,
                    enabled = cardDepthEnabled,
                    edge = cardDepthEdge,
                    sheen = cardDepthSheen,
                    coverage = cardDepthCoverage,
                ),
        ) {
            PortraitSafeLandscapeArtwork(
                landscapeUrl = ep.stillUrl?.takeIf { it.isNotBlank() },
                fallbackBackdropUrl = item.backdropUrl?.takeIf { ArtworkPolicy.hasRealBackdrop(it, item.posterUrl) },
                fallbackPosterUrl = item.posterUrl,
                contentDescription = ep.title,
                decodeWidthPx = 960,
                decodeHeightPx = 540,
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (blurUnwatched) Modifier.blur(12.dp) else Modifier),
            )
            if (blurUnwatched) {
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.25f)))
            }
            Box(
                modifier = Modifier.align(Alignment.Center),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    tint = Color.Black.copy(alpha = 0.55f),
                    modifier = Modifier.offset(x = 0.dp, y = 1.dp).size(30.dp),
                )
                Icon(
                    Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(30.dp),
                )
            }
            if (ep.runtimeMinutes > 0) {
                Text(
                    formatRuntimeMinutes(ep.runtimeMinutes),
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                    color = Color.White,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(5.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color.Black.copy(alpha = 0.72f))
                        .padding(horizontal = 4.dp, vertical = 1.dp),
                )
            }
            if (progress > 0f) {
                HairlineProgressBar(progress = progress, modifier = Modifier.align(Alignment.BottomCenter))
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                "${ep.episodeNumber}. ${ep.title}",
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (ep.airDate.isNotBlank() || isWatched || (showRating && ep.rating > 0f)) {
                Text(
                    listOfNotNull(
                        if (showRating && ep.rating > 0f) "★ ${String.format(Locale.US, "%.1f", ep.rating)}" else null,
                        ep.airDate.takeIf { it.isNotBlank() },
                        if (isWatched) "Watched" else null,
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isWatched) accent else MythosColors.TextMuted,
                )
            }
            if (ep.overview.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    ep.overview,
                    style = MaterialTheme.typography.labelMedium,
                    color = MythosColors.TextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun CompanyLogoBadgeCard(
    badge: TmdbCompanyBadge,
    isNetwork: Boolean,
    accent: Color,
) {
    val context = LocalContext.current
    val logoUrl = badge.logoUrl?.trim()?.takeIf { it.isNotEmpty() }
    var logoFailed by remember(logoUrl) { mutableStateOf(false) }
    val showLogo = logoUrl != null && !logoFailed
    val shape = RoundedCornerShape(10.dp)
    val logoReq = remember(logoUrl) {
        logoUrl?.let {
            ImageRequest.Builder(context)
                .data(it)
                .size(500, 240)
                .scale(Scale.FIT)
                .precision(Precision.INEXACT)
                .build()
        }
    }
    Column(
        modifier = Modifier.width(108.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .clip(shape)
                // Soft light matte plate so dark/black transparent PNG logos (HBO, AMC, A24, BBC, Warner, Sony) stay crisp on OLED dark.
                .background(
                    when {
                        showLogo -> Color(0xFFEEF0F5)
                        isNetwork -> accent.copy(alpha = 0.14f)
                        else -> Color.White.copy(alpha = 0.07f)
                    },
                )
                .border(
                    width = 0.75.dp,
                    color = when {
                        isNetwork -> accent.copy(alpha = if (showLogo) 0.45f else 0.30f)
                        showLogo -> Color.White.copy(alpha = 0.22f)
                        else -> Color.White.copy(alpha = 0.12f)
                    },
                    shape = shape,
                )
                .padding(horizontal = 10.dp, vertical = 7.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (showLogo && logoReq != null) {
                AsyncImage(
                    model = logoReq,
                    contentDescription = badge.name,
                    contentScale = ContentScale.Fit,
                    onError = { logoFailed = true },
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Text(
                    text = badge.name,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 11.sp,
                        lineHeight = 13.sp,
                    ),
                    color = if (isNetwork) Color.White else MythosColors.TextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = if (showLogo) badge.name else "",
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = MythosColors.TextMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().height(14.dp),
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ActionOrb(label: String, onClick: () -> Unit, onLongClick: () -> Unit = {}) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        // The dock's own mark, at the size of an action icon: the same orb, so the two entry points
        // cannot look like two different assistants.
        SparkOrb(size = 22)
        Spacer(Modifier.height(4.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = MythosColors.TextSecondary)
    }
}

@Composable
private fun ActionIcon(icon: ImageVector, label: String, tint: Color = Color.White, onClick: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(22.dp))
        Spacer(Modifier.height(4.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = MythosColors.TextSecondary)
    }
}

private fun friendlyMetaErrorHint(raw: String): String? {
    val lower = raw.lowercase()
    return when {
        "connectexception" in lower || "failed to connect" in lower ->
            "ISP/network blocked image host — retrying via CDN fallback"
        "sslpeerunverified" in lower || "hostname" in lower || "ssl" in lower || "certificate" in lower ->
            "TLS cert mismatch — try Settings → DoH (Cloudflare/Google) or check device date/time"
        "429" in lower || "rate limit" in lower -> "rate limited — retry shortly"
        "timed out" in lower || "timeout" in lower -> "addon took too long to respond"
        "http 404" in lower || "not found" in lower -> "title not in this addon"
        "no enabled metadata addon" in lower -> "check Addons settings"
        "http 5" in lower -> "addon server error"
        else -> null
    }
}
