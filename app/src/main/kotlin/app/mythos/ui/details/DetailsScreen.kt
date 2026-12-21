package app.mythos.ui.details

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.core.net.toUri
import kotlin.math.roundToInt
import androidx.hilt.navigation.compose.hiltViewModel
import app.mythos.core.designsystem.components.HairlineProgressBar
import app.mythos.core.designsystem.components.ImageUrlUpgrader
import app.mythos.core.designsystem.components.DetailsLoadingSkeleton
import app.mythos.core.designsystem.components.HeroAtmosphericScrim
import app.mythos.core.designsystem.components.MythosHeroArtwork
import app.mythos.core.designsystem.components.MythosInputField
import app.mythos.core.designsystem.components.MythosPosterCard
import app.mythos.core.designsystem.components.MythosTitleLogo
import app.mythos.core.designsystem.components.NetflixBadge
import app.mythos.core.designsystem.components.PortraitSafeLandscapeArtwork
import app.mythos.core.designsystem.components.netflixPress
import app.mythos.core.designsystem.surface.StreamGlassSearchField
import app.mythos.core.designsystem.surface.StreamGlassSheetContainer
import app.mythos.core.designsystem.surface.StreamGlassTokens
import app.mythos.core.designsystem.surface.nuvioStreamGlass
import app.mythos.core.designsystem.theme.LocalMythosLayout
import app.mythos.core.designsystem.theme.LocalMythosTokens
import app.mythos.core.designsystem.theme.MythosColors
import app.mythos.core.model.ArtworkPolicy
import app.mythos.core.model.Episode
import app.mythos.core.model.EpisodeSortOrder
import app.mythos.core.model.HdrFormat
import app.mythos.core.model.MediaItem
import app.mythos.core.model.MediaKind
import app.mythos.core.model.SourceReleaseType
import app.mythos.core.model.StreamCandidate
import app.mythos.core.model.StreamSortMode
import app.mythos.core.model.VideoCodec
import app.mythos.core.model.VideoResolution
import app.mythos.core.preferences.MythosAppPreferences
import androidx.compose.ui.text.font.FontStyle
import java.util.Locale
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.size.Precision

@kotlin.OptIn(
    ExperimentalFoundationApi::class,
)
@Composable
fun DetailsScreen(
    mediaId: String,
    mediaType: String,
    autoOpenSources: Boolean,
    autoEpisodeId: String = "",
    prefs: MythosAppPreferences,
    onBack: () -> Unit,
    onOpenPlayer: () -> Unit,
    onOpenDetails: (type: String, id: String) -> Unit = { _, _ -> },
    viewModel: DetailsViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val tokens = LocalMythosTokens.current
    val layout = LocalMythosLayout.current
    val ui by viewModel.state.collectAsStateWithLifecycle()
    val isWide = layout.isWideBillboard

    var showSourcesSheet by remember { mutableStateOf(false) }
    var showDeviceCapsDialog by remember { mutableStateOf(false) }
    var activeStreamLabel by rememberSaveable { mutableStateOf("") }
    var activeStreamId by rememberSaveable { mutableStateOf("") }
    var forceRestart by rememberSaveable { mutableStateOf(false) }
    var selectedSeason by rememberSaveable { mutableIntStateOf(-1) }
    // rememberSaveable prevents returning from PlayerScreen from re-opening Sources & re-fetching addons!
    var autoSourcesRequested by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(mediaId, mediaType, prefs.activeProfileId) {
        viewModel.load(mediaId, mediaType, prefs)
    }

    LaunchedEffect(ui.item, ui.loading, ui.metaFinalized, autoOpenSources, autoEpisodeId, mediaType, ui.lastEpisodeKey) {
        val it = ui.item ?: return@LaunchedEffect
        val seasons = it.seasons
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
                    selectedSeason = targetEp.seasonNumber
                    activeStreamLabel = "${it.title} S${targetEp.seasonNumber}E${targetEp.episodeNumber}"
                    activeStreamId = targetEp.id
                    showSourcesSheet = true
                    viewModel.loadStreams(targetEp.id, mediaType, prefs, forceRefresh = false)
                } else {
                    val movieStreamId = it.defaultVideoId?.takeIf { s -> s.isNotBlank() }
                        ?: it.imdbId?.takeIf { s -> s.isNotBlank() }
                        ?: mediaId
                    activeStreamId = movieStreamId
                    showSourcesSheet = true
                    viewModel.loadStreams(movieStreamId, mediaType, prefs, forceRefresh = false)
                }
            } else {
                val movieStreamId = it.defaultVideoId?.takeIf { s -> s.isNotBlank() }
                    ?: it.imdbId?.takeIf { s -> s.isNotBlank() }
                    ?: mediaId
                activeStreamId = movieStreamId
                showSourcesSheet = true
                viewModel.loadStreams(movieStreamId, mediaType, prefs, forceRefresh = false)
            }
        }
    }

    // Guarded with showSourcesSheet: dismissing the sheet mid-fetch NEVER ambush-launches the Player!
    LaunchedEffect(showSourcesSheet, ui.streamsLoading, ui.rankedStreams, autoOpenSources, prefs.smartAutoPlay) {
        val currentItem = ui.item
        if (showSourcesSheet && autoOpenSources && prefs.smartAutoPlay && !ui.streamsLoading && ui.rankedStreams.isNotEmpty() && !ui.smartAutoPlayTriggered && currentItem != null) {
            val best = ui.rankedStreams.first()
            val isSeriesEp = currentItem.kind != MediaKind.MOVIE && (mediaType.equals("series", true) || mediaType.equals("anime", true) || mediaType.equals("tv", true) || currentItem.kind == MediaKind.SERIES || currentItem.kind == MediaKind.ANIME)
            val epKey = if (isSeriesEp && activeStreamLabel.isNotBlank()) activeStreamLabel else "main"
            viewModel.markSmartAutoPlayDone()
            showSourcesSheet = false
            viewModel.preparePlaybackSession(
                title = activeStreamLabel.ifBlank { currentItem.title },
                stream = best.candidate,
                mediaId = currentItem.id,
                mediaType = mediaType,
                episodeKey = epKey,
                forceStartFromBeginning = forceRestart,
            )
            onOpenPlayer()
        }
    }

    val item = ui.item
    if (ui.loading) {
        Box(Modifier.fillMaxSize().background(MythosColors.Void)) {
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
        Box(Modifier.fillMaxSize().background(MythosColors.Void)) {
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
                    .widthIn(max = 420.dp)
                    .padding(horizontal = layout.edgePadding),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    "No metadata returned",
                    style = MaterialTheme.typography.headlineSmall,
                    color = Color.White,
                    textAlign = TextAlign.Center,
                )
                Text(
                    ui.metaError ?: "Metadata is strictly provided by your installed addons. No installed addon returned details for this title.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MythosColors.TextSecondary,
                    textAlign = TextAlign.Center,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = { viewModel.load(mediaId, mediaType, prefs, forceRefresh = true) },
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
        restart: Boolean = false,
        forceRefresh: Boolean = false,
    ) {
        activeStreamId = streamId
        activeStreamLabel = label
        forceRestart = restart
        showSourcesSheet = true
        // Uses cached results instantaneously; only the explicit Refresh button re-fetches from addons!
        viewModel.loadStreams(streamId, mediaType, prefs, forceRefresh = forceRefresh)
    }

    val isMovieItem = item.kind == MediaKind.MOVIE
    val allEpisodes = item.seasons.flatMap { it.episodes }
    val defaultEp = if (isMovieItem) null else {
        allEpisodes.firstOrNull { ep -> "${item.title} S${ep.seasonNumber}E${ep.episodeNumber}" == ui.lastEpisodeKey }
            ?: currentEpisodes.firstOrNull()
    }
    val defaultStreamId = defaultEp?.id
        ?: item.defaultVideoId?.takeIf { it.isNotBlank() }
        ?: item.imdbId?.takeIf { it.isNotBlank() }
        ?: item.id
    val defaultLabel = defaultEp?.let { "${item.title} S${it.seasonNumber}E${it.episodeNumber}" } ?: item.title
    val playLabel = when {
        ui.resumePositionMs > 15_000L && defaultEp != null -> "Resume S${defaultEp.seasonNumber}E${defaultEp.episodeNumber}"
        ui.resumePositionMs > 15_000L -> "Resume"
        defaultEp != null -> "Play S${defaultEp.seasonNumber}E${defaultEp.episodeNumber}"
        else -> "Play"
    }
    val isDefaultWatched = defaultLabel in ui.watchedEpisodeKeys || "main" in ui.watchedEpisodeKeys

    val distinctProviders = remember(ui.allRawStreams) {
        ui.allRawStreams.map { it.providerId to it.providerName }.distinctBy { it.first }
    }

    if (showDeviceCapsDialog) {
        val c = ui.deviceCaps
        val top = ui.rankedStreams.firstOrNull()
        AlertDialog(
            onDismissRequest = { showDeviceCapsDialog = false },
            containerColor = MythosColors.Abyss,
            title = { Text("Device Capability & Best Match") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Screen: ${c.screenWidthPx}×${c.screenHeightPx} · Cap: ${c.maxResolutionCap.label}", style = MaterialTheme.typography.labelMedium)
                    Text("RAM: ${c.totalRamMb} MB · Network: ${c.networkType.name}", style = MaterialTheme.typography.labelMedium)
                    Text("HW HEVC: ${if (c.supportsHevcMain10) "Yes" else "No"} · HW AV1: ${if (c.supportsAv1Hardware) "Yes" else "No"}", style = MaterialTheme.typography.labelMedium)
                    Text("HDR: ${c.supportedHdrFormats.joinToString(", ").ifBlank { "SDR only" }}", style = MaterialTheme.typography.labelMedium)
                    Text("Preferred Audio: ${c.preferredAudioLanguages.joinToString(", ").uppercase()}", style = MaterialTheme.typography.labelMedium)
                    top?.let { r ->
                        Spacer(Modifier.height(6.dp))
                        Text("Top Score (${r.totalScore}) — ${r.candidate.title}", style = MaterialTheme.typography.titleMedium, color = tokens.accent)
                        r.factors.forEach { f ->
                            Text("• ${f.label}: ${if (f.delta >= 0) "+" else ""}${f.delta} (${f.reason})", style = MaterialTheme.typography.labelSmall, color = MythosColors.TextSecondary)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showDeviceCapsDialog = false }) { Text("Close") } },
        )
    }

    Box(modifier = Modifier.fillMaxSize().background(MythosColors.Void)) {
        LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 52.dp)) {
            item(key = "details_hero") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(layout.detailsHeroHeight)
                        .background(MythosColors.Abyss),
                ) {
                    MythosHeroArtwork(
                        backdropUrl = item.backdropUrl,
                        posterUrl = item.posterUrl,
                        contentDescription = item.title,
                        isWideViewport = isWide,
                        alignmentBiasX = 0f,
                        alignmentBiasY = if (isWide) -0.74f else -0.78f,
                        mediaId = item.id,
                        modifier = Modifier.fillMaxSize(),
                    )
                    HeroAtmosphericScrim(
                        ambientTint = tokens.accent.copy(alpha = 0.22f),
                        isWideBillboard = isWide,
                    )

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
                            DetailsMetaBadges(item = item)
                            if (item.tagline.isNotBlank() && !layout.isShortLandscape) {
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
                                        .netflixPress(pressedScale = 0.96f) { openSourcesFor(defaultStreamId, defaultLabel, false) }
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
                                Row(
                                    modifier = Modifier
                                        .widthIn(min = 170.dp)
                                        .netflixPress(pressedScale = 0.96f) { openSourcesFor(defaultStreamId, defaultLabel, false) }
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(Color(0xFF282830).copy(alpha = 0.82f))
                                        .border(0.75.dp, Color.White.copy(alpha = 0.24f), RoundedCornerShape(6.dp))
                                        .padding(horizontal = 22.dp, vertical = 12.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(Icons.Rounded.Layers, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("Sources", style = MaterialTheme.typography.titleMedium, color = Color.White)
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
                        DetailsMetaBadges(item = item)
                        if (item.tagline.isNotBlank()) {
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
                                .netflixPress(pressedScale = 0.97f) { openSourcesFor(defaultStreamId, defaultLabel, restart = false) }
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
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .netflixPress(pressedScale = 0.97f) { openSourcesFor(defaultStreamId, defaultLabel, restart = false) }
                                .clip(RoundedCornerShape(6.dp))
                                .background(MythosColors.Mist)
                                .border(0.75.dp, MythosColors.HairlineStrong, RoundedCornerShape(6.dp))
                                .padding(vertical = 11.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Rounded.Layers, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Sources & Watch Options", style = MaterialTheme.typography.titleMedium, color = Color.White)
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
                            if (prefs.showDownloadButton) {
                                item {
                                    ActionIcon(Icons.Rounded.Download, "Download") { openSourcesFor(defaultStreamId, defaultLabel) }
                                }
                            }
                            if (ui.resumePositionMs > 15_000L) {
                                item {
                                    ActionIcon(Icons.Rounded.Replay, "Start Over") { openSourcesFor(defaultStreamId, defaultLabel, restart = true) }
                                }
                            }
                            if (currentEpisodes.size > 1) {
                                item {
                                    ActionIcon(Icons.Rounded.Shuffle, "Random") {
                                        val pick = currentEpisodes.random()
                                        openSourcesFor(pick.id, "${item.title} S${pick.seasonNumber}E${pick.episodeNumber}")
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
                                ActionIcon(Icons.Rounded.Subtitles, "${ui.subtitles.size} Subs") { openSourcesFor(defaultStreamId, defaultLabel) }
                            }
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

                    if (item.overview.isNotBlank() && (!isWide || layout.isShortLandscape)) {
                        Spacer(Modifier.height(14.dp))
                        Text(
                            item.overview,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MythosColors.TextSecondary,
                            modifier = Modifier.widthIn(max = 760.dp),
                        )
                    }

                    if (item.cast.isNotEmpty()) {
                        Spacer(Modifier.height(18.dp))
                        Text("Cast", style = MaterialTheme.typography.titleMedium, color = Color.White)
                        Spacer(Modifier.height(10.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            itemsIndexed(item.cast.take(16), key = { idx, m -> "cast_${idx}_${m.name}" }) { _, member ->
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier.width(74.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(56.dp)
                                            .clip(CircleShape)
                                            .background(MythosColors.Mist)
                                            .border(
                                                1.dp,
                                                MythosColors.HairlineStrong,
                                                CircleShape,
                                            ),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        val castAvatarReq = remember(member.avatarUrl) {
                                            ImageUrlUpgrader.upgrade(member.avatarUrl)?.let {
                                                ImageRequest.Builder(context).data(it).size(320, 320).precision(Precision.INEXACT).build()
                                            }
                                        }
                                        if (castAvatarReq != null) {
                                            AsyncImage(
                                                model = castAvatarReq,
                                                contentDescription = member.name,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize().clip(CircleShape),
                                            )
                                        } else {
                                            Text(
                                                text = member.name.split(" ").take(2).mapNotNull { it.firstOrNull()?.uppercaseChar() }.joinToString(""),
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

                    // Organized Metadata & Credits Card (pure matte obsidian — only shows non-empty fields from addons)
                    val totalEps = item.seasons.sumOf { it.episodes.size }
                    val detailRows = buildList {
                        if (item.directors.isNotEmpty()) add("Director" to item.directors.joinToString(", "))
                        if (item.writers.isNotEmpty()) add("Writers" to item.writers.joinToString(", "))
                        if (item.status.isNotBlank()) add("Status" to item.status)
                        if (item.ageRating.isNotBlank()) add("Rated" to item.ageRating)
                        if (item.country.isNotBlank()) add("Country" to item.country)
                        if (item.language.isNotBlank()) add("Language" to item.language.uppercase())
                        if (item.awards.isNotBlank()) add("Awards" to item.awards)
                        if (totalEps > 0) add("Episodes" to "${item.seasons.size} season(s) · $totalEps episode(s)")
                        if (item.sourceName.isNotBlank()) add("Metadata" to item.sourceName)
                    }
                    if (detailRows.isNotEmpty()) {
                        Spacer(Modifier.height(20.dp))
                        Column(modifier = Modifier.fillMaxWidth().widthIn(max = 760.dp)) {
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

                    if (item.kind != MediaKind.MOVIE && item.seasons.isNotEmpty()) {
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
                                    .background(MythosColors.Mist)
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
            }

            if (item.kind != MediaKind.MOVIE && item.seasons.isNotEmpty()) {
                item(key = "season_tabs") {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = layout.edgePadding),
                        horizontalArrangement = Arrangement.spacedBy(18.dp),
                    ) {
                        items(item.seasons, key = { it.number }) { season ->
                            val sel = season.number == selectedSeason
                            Column(
                                modifier = Modifier.clickable { selectedSeason = season.number }.padding(vertical = 4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text(
                                    text = season.title,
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
                    Spacer(Modifier.height(12.dp))
                }

                // 2-column episode cards on rotated tablet / wide screens, crisp single list on phone
                if (isWide) {
                    val rows = currentEpisodes.chunked(2)
                    itemsIndexed(rows, key = { rIdx, pair -> "ep_row_${selectedSeason}_${rIdx}_${pair.first().id}" }) { _, pair ->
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
                                    progress = ui.episodeProgressMap[epKey] ?: ep.watchedProgress,
                                    accent = tokens.accent,
                                    compactWide = true,
                                    onClick = { openSourcesFor(ep.id, epKey) },
                                    onLongClick = { viewModel.toggleWatched(prefs.activeProfileId, item, mediaType, epKey) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            if (pair.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                } else {
                    itemsIndexed(currentEpisodes, key = { i, it -> "${it.seasonNumber}_${it.episodeNumber}_${it.id}_$i" }) { _, ep ->
                        val epKey = "${item.title} S${ep.seasonNumber}E${ep.episodeNumber}"
                        EpisodeCardItem(
                            item = item,
                            ep = ep,
                            isWatched = epKey in ui.watchedEpisodeKeys,
                            progress = ui.episodeProgressMap[epKey] ?: ep.watchedProgress,
                            accent = tokens.accent,
                            compactWide = false,
                            onClick = { openSourcesFor(ep.id, epKey) },
                            onLongClick = { viewModel.toggleWatched(prefs.activeProfileId, item, mediaType, epKey) },
                            modifier = Modifier.padding(horizontal = layout.edgePadding, vertical = 6.dp),
                        )
                    }
                }
            }

            // Franchise Collection rail (strictly addon-provided only)
            if (ui.collectionItems.isNotEmpty()) {
                item(key = "addon_collection_rail") {
                    DetailsPosterRail(
                        title = ui.collectionTitle.ifBlank { "Collection" },
                        items = ui.collectionItems,
                        onItemClick = { rec ->
                            val nextType = when (rec.kind) {
                                MediaKind.ANIME -> "anime"
                                MediaKind.SERIES -> "series"
                                else -> "movie"
                            }
                            onOpenDetails(nextType, rec.id)
                        },
                    )
                }
            }

            // "More Like This" recommendations rail (strictly addon-provided only)
            if (ui.recommendations.isNotEmpty()) {
                item(key = "addon_recommendations_rail") {
                    DetailsPosterRail(
                        title = "More Like This",
                        items = ui.recommendations,
                        onItemClick = { rec ->
                            val nextType = when (rec.kind) {
                                MediaKind.ANIME -> "anime"
                                MediaKind.SERIES -> "series"
                                else -> "movie"
                            }
                            onOpenDetails(nextType, rec.id)
                        },
                    )
                }
            }
        }

        // === SMART STREAMS IN-WINDOW SHEET (NO ModalBottomSheet nested-scroll fighting, NO Dialog window switch!) ===
        val dismissSourcesSheet = {
            showSourcesSheet = false
            // Keep cached results intact; only cancel smartAutoPlay ambush if dismissed mid-fetch
            if (ui.streamsLoading) viewModel.markSmartAutoPlayDone()
        }
        BackHandler(enabled = showSourcesSheet) {
            dismissSourcesSheet()
        }

        val targetIdForRefresh = activeStreamId.ifBlank { defaultStreamId }
        // Always keep the main title's real widescreen backdrop behind the Stream Glass sheet.
        // Never treat a vertical portrait poster as the sharp sheet backdrop (`StreamGlassSheetContainer`
        // handles missing backdrops gracefully via a deeply-blurred atmospheric wash using `fallbackPosterUrl`).
        val sheetArtworkUrl = remember(item.id, item.backdropUrl, item.posterUrl) {
            item.backdropUrl?.takeIf { ArtworkPolicy.hasRealBackdrop(it, item.posterUrl) }
        }
        val streamsListState = rememberLazyListState()
        val glassTextShadow = remember {
            Shadow(
                color = Color.Black.copy(alpha = 0.62f),
                offset = Offset(0f, 1.5f),
                blurRadius = 6f,
            )
        }
        val keyedStreams = remember(ui.rankedStreams) {
            val seen = mutableMapOf<String, Int>()
            ui.rankedStreams.map { ranked ->
                val base = "${ranked.candidate.providerId}|${ranked.candidate.id}|${ranked.candidate.url.hashCode()}"
                val count = seen.getOrDefault(base, 0)
                seen[base] = count + 1
                val key = if (count == 0) base else "$base#$count"
                key to ranked
            }
        }
        val hasActiveFilters = ui.streamQuery.isNotBlank() ||
            ui.selectedResolution != null ||
            ui.selectedHdr != null ||
            ui.selectedCodec != null ||
            ui.instantOnly ||
            ui.selectedProviderId != null

        AnimatedVisibility(
            visible = showSourcesSheet,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(150)),
            modifier = Modifier.fillMaxSize().zIndex(40f),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.44f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = dismissSourcesSheet,
                    ),
            )
        }

        AnimatedVisibility(
            visible = showSourcesSheet,
            enter = slideInVertically(tween(240)) { it },
            exit = slideOutVertically(tween(190)) { it },
            modifier = Modifier.align(Alignment.BottomCenter).zIndex(41f),
        ) {
            var sheetDragY by remember { mutableFloatStateOf(0f) }
            LaunchedEffect(showSourcesSheet) {
                if (showSourcesSheet) sheetDragY = 0f
            }
            val headerDragState = rememberDraggableState { delta ->
                sheetDragY = (sheetDragY + delta).coerceAtLeast(0f)
            }
            val headerDragModifier = Modifier.draggable(
                state = headerDragState,
                orientation = Orientation.Vertical,
                onDragStopped = { velocity ->
                    if (sheetDragY > 220f || velocity > 900f) {
                        dismissSourcesSheet()
                    }
                    sheetDragY = 0f
                },
            )

            StreamGlassSheetContainer(
                artworkUrl = sheetArtworkUrl,
                accent = tokens.accent,
                mediaId = item.id,
                fallbackPosterUrl = null,
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(if (layout.isShortLandscape) 0.94f else 0.86f)
                    .offset { IntOffset(0, sheetDragY.roundToInt()) }
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    )
                    .navigationBarsPadding()
                    .imePadding(),
            ) {
                // Pinned header + search/filter controls (drag-to-dismiss ONLY on this header — NEVER intercepts LazyColumn!)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(headerDragModifier)
                        .padding(horizontal = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                                Text(
                                    activeStreamLabel.ifBlank { "Smart Streams" },
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                StreamSheetStatusSubtitle(
                                    streamsLoading = ui.streamsLoading,
                                    isFromCache = ui.isStreamsFromCache,
                                    fetchedAtEpochMs = ui.streamsFetchedAtEpochMs,
                                    rankedCount = ui.rankedStreams.size,
                                    rawCount = ui.allRawStreams.size,
                                    accent = tokens.accent,
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .nuvioStreamGlass(
                                            shape = CircleShape,
                                            isHighlighted = !ui.streamsLoading,
                                            accent = tokens.accent,
                                        )
                                        .clickable(enabled = !ui.streamsLoading) {
                                            viewModel.loadStreams(targetIdForRefresh, mediaType, prefs, forceRefresh = true)
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        Icons.Rounded.Refresh,
                                        contentDescription = "Refresh streams",
                                        tint = if (ui.streamsLoading) MythosColors.TextMuted else tokens.accent,
                                        modifier = Modifier.size(19.dp),
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .nuvioStreamGlass(shape = CircleShape)
                                        .clickable { showDeviceCapsDialog = true },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(Icons.Rounded.Info, contentDescription = "Device capabilities", tint = Color.White.copy(alpha = 0.85f), modifier = Modifier.size(19.dp))
                                }
                            }
                        }

                        if (ui.addonStreamErrors.isNotEmpty()) {
                            Text(
                                "Some addon(s) failed: ${ui.addonStreamErrors.joinToString(" · ")}",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFFFF8A8A),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        ui.downloadNotice?.let {
                            Text(
                                it,
                                style = MaterialTheme.typography.labelSmall,
                                color = tokens.accent,
                            )
                        }

                        if (!ui.streamsLoading && ui.allRawStreams.isNotEmpty()) {
                            if (prefs.showStreamSearchBar) {
                                StreamGlassSearchField(
                                    value = ui.streamQuery,
                                    onValueChange = { viewModel.updateStreamQuery(it, prefs) },
                                    placeholder = "Filter (1080 hevc dv eng...)",
                                    accent = tokens.accent,
                                )
                            }

                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                item { FilterChipPill("All", ui.selectedResolution == null, tokens.accent, glassPill = true) { viewModel.setResolutionFilter(null, prefs) } }
                                items(listOf(VideoResolution.UHD_4K, VideoResolution.FHD_1080, VideoResolution.HD_720, VideoResolution.SD_480), key = { "res_${it.name}" }) { r ->
                                    FilterChipPill(r.label, ui.selectedResolution == r, tokens.accent, glassPill = true) { viewModel.setResolutionFilter(r, prefs) }
                                }
                                item(key = "instant_only") { FilterChipPill("Instant Only", ui.instantOnly, tokens.accent, glassPill = true) { viewModel.toggleInstantOnly(prefs) } }
                                item(key = "hide_low_q") { FilterChipPill(if (ui.hideLowQuality) "CAM/TS Hidden" else "CAM/TS Shown", ui.hideLowQuality, tokens.accent, glassPill = true) { viewModel.toggleHideLowQuality(prefs) } }
                                items(listOf(HdrFormat.DOLBY_VISION, HdrFormat.HDR10), key = { "hdr_${it.name}" }) { hdr ->
                                    FilterChipPill(hdr.label, ui.selectedHdr == hdr, tokens.accent, glassPill = true) {
                                        viewModel.setHdrFilter(if (ui.selectedHdr == hdr) null else hdr, prefs)
                                    }
                                }
                                items(listOf(VideoCodec.HEVC, VideoCodec.AV1, VideoCodec.H264), key = { "codec_${it.name}" }) { codec ->
                                    FilterChipPill(codec.label, ui.selectedCodec == codec, tokens.accent, glassPill = true) {
                                        viewModel.setCodecFilter(if (ui.selectedCodec == codec) null else codec, prefs)
                                    }
                                }
                            }

                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (distinctProviders.size > 1) {
                                    item(key = "all_addons") { FilterChipPill("All Addons", ui.selectedProviderId == null, tokens.accent, glassPill = true) { viewModel.setProviderFilter(null, prefs) } }
                                    items(distinctProviders, key = { "prov_${it.first}" }) { (pId, pName) ->
                                        FilterChipPill(pName, ui.selectedProviderId == pId, tokens.accent, glassPill = true) { viewModel.setProviderFilter(pId, prefs) }
                                    }
                                }
                                items(StreamSortMode.entries, key = { "sort_${it.name}" }) { mode ->
                                    FilterChipPill(mode.name.replace("_", " "), ui.sortMode == mode, Color.White, glassPill = true) { viewModel.setSortMode(mode, prefs) }
                                }
                            }
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(0.5.dp)
                                .background(Color.White.copy(alpha = 0.14f)),
                        )
                    }

                    // Smooth independent scrolling area — fixed parent height stops resize flicker & drag conflict!
                    LazyColumn(
                        state = streamsListState,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp),
                        contentPadding = PaddingValues(top = 10.dp, bottom = 28.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (ui.streamsLoading) {
                            item(key = "streams_loading") {
                                Column(
                                    Modifier.fillMaxWidth().padding(vertical = 48.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    CircularProgressIndicator(color = tokens.accent)
                                    Text("Querying installed addons...", style = MaterialTheme.typography.labelMedium, color = MythosColors.TextSecondary)
                                    TextButton(onClick = { viewModel.cancelStreamFetch() }) {
                                        Text("Cancel Fetch", color = MythosColors.TextSecondary)
                                    }
                                }
                            }
                        } else {
                            ui.rankedStreams.firstOrNull()?.let { best ->
                                item(key = "best_match_cta") {
                                    val bestSize = best.candidate.fileSizeBytes?.let { "${String.format(Locale.US, "%.1f", it / (1024f * 1024f * 1024f))} GB" }
                                    val bestDetail = listOfNotNull(
                                        best.candidate.resolution.label,
                                        best.candidate.codec.label.takeIf { best.candidate.codec != VideoCodec.UNKNOWN },
                                        bestSize,
                                    ).joinToString(" · ")
                                    Button(
                                        onClick = {
                                            showSourcesSheet = false
                                            val isSeriesEp = item.kind != MediaKind.MOVIE && (mediaType.equals("series", true) || mediaType.equals("anime", true) || mediaType.equals("tv", true) || item.kind == MediaKind.SERIES || item.kind == MediaKind.ANIME)
                                            val epKey = if (isSeriesEp && activeStreamLabel.isNotBlank()) activeStreamLabel else "main"
                                            viewModel.preparePlaybackSession(activeStreamLabel.ifBlank { item.title }, best.candidate, item.id, mediaType, epKey, forceRestart)
                                            onOpenPlayer()
                                        },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = Color.White.copy(alpha = 0.90f),
                                            contentColor = Color.Black,
                                        ),
                                        shape = RoundedCornerShape(14.dp),
                                        contentPadding = PaddingValues(vertical = 12.dp, horizontal = 16.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .border(
                                                0.75.dp,
                                                Color.White.copy(alpha = 0.65f),
                                                RoundedCornerShape(14.dp),
                                            ),
                                    ) {
                                        Icon(Icons.Rounded.Bolt, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Play Best Match · $bestDetail", fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }

                            if (ui.streamsError != null) {
                                item(key = "streams_error") {
                                    Column(
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 28.dp),
                                    ) {
                                        Text(
                                            ui.streamsError.orEmpty(),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MythosColors.TextSecondary,
                                            textAlign = TextAlign.Center,
                                        )
                                        Button(
                                            onClick = { viewModel.loadStreams(targetIdForRefresh, mediaType, prefs, forceRefresh = true) },
                                            colors = ButtonDefaults.buttonColors(containerColor = tokens.accent, contentColor = Color.White),
                                            shape = RoundedCornerShape(8.dp),
                                        ) {
                                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Refresh Streams")
                                        }
                                    }
                                }
                            } else if (ui.allRawStreams.isNotEmpty() && ui.rankedStreams.isEmpty()) {
                                item(key = "streams_filtered_empty") {
                                    Column(
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 28.dp),
                                    ) {
                                        Text(
                                            "No streams match your current filters.",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MythosColors.TextSecondary,
                                            textAlign = TextAlign.Center,
                                        )
                                        if (hasActiveFilters || ui.hideLowQuality) {
                                            Button(
                                                onClick = { viewModel.clearStreamFilters(prefs) },
                                                colors = ButtonDefaults.buttonColors(containerColor = tokens.accent, contentColor = Color.White),
                                                shape = RoundedCornerShape(8.dp),
                                            ) {
                                                Text("Clear Filters")
                                            }
                                        }
                                    }
                                }
                            }

                            items(
                                items = keyedStreams,
                                key = { it.first },
                                contentType = { "stream_card" },
                            ) { (_, ranked) ->
                                val s = ranked.candidate
                                val isBest = ui.rankedStreams.size > 1 && ui.rankedStreams.firstOrNull() === ranked
                                StreamGlassCardItem(
                                    stream = s,
                                    header = s.addonDisplayName.ifBlank { s.providerName },
                                    body = s.rawDescription.ifBlank { s.title },
                                    providerName = s.providerName,
                                    subtitlesCount = s.subtitles.size,
                                    totalScore = ranked.totalScore,
                                    smartSortingEnabled = prefs.smartSortingEnabled,
                                    isBest = isBest,
                                    isPinned = ranked.isPinned,
                                    isLastUsed = s.isLastUsed,
                                    accent = tokens.accent,
                                    textShadow = glassTextShadow,
                                    onClick = {
                                        showSourcesSheet = false
                                        val isSeriesEp = item.kind != MediaKind.MOVIE && (mediaType.equals("series", true) || mediaType.equals("anime", true) || mediaType.equals("tv", true) || item.kind == MediaKind.SERIES || item.kind == MediaKind.ANIME)
                                        val epKey = if (isSeriesEp && activeStreamLabel.isNotBlank()) activeStreamLabel else "main"
                                        viewModel.preparePlaybackSession(activeStreamLabel.ifBlank { item.title }, s, item.id, mediaType, epKey, forceRestart)
                                        onOpenPlayer()
                                    },
                                    onLongClick = { showDeviceCapsDialog = true },
                                    onPinClick = { viewModel.togglePinSource(s.providerId, prefs) },
                                    onDownloadClick = {
                                        viewModel.enqueueDownload(activeStreamLabel.ifBlank { item.title }, s, prefs.wifiOnlyDownloads, prefs.downloadSubfolder)
                                    },
                                )
                            }

                            if (ui.legalLinks.isNotEmpty()) {
                                item(key = "external_links_hdr") {
                                    Text(
                                        "External Links",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White.copy(alpha = 0.68f),
                                        modifier = Modifier.padding(top = 6.dp),
                                    )
                                }
                                items(ui.legalLinks.distinctBy { it.externalUrl }, key = { "ext_${it.externalUrl}" }) { link ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .nuvioStreamGlass(shape = StreamGlassTokens.CardShape)
                                            .clickable { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, link.externalUrl.toUri())) } }
                                            .padding(14.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            "${link.name} · ${link.label}",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = Color.White,
                                            modifier = Modifier.weight(1f),
                                        )
                                        Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, tint = tokens.accent, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }

                            if (ui.skippedP2pCount > 0) {
                                item(key = "p2p_note") {
                                    Text(
                                        "${ui.skippedP2pCount} P2P/infoHash source(s) skipped (HTTP/HLS only).",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White.copy(alpha = 0.56f),
                                    )
                                }
                            }
                        }
                    }
            }
        }
    }
}

@kotlin.OptIn(ExperimentalFoundationApi::class)
@Composable
private fun StreamGlassCardItem(
    stream: StreamCandidate,
    header: String,
    body: String,
    providerName: String,
    subtitlesCount: Int,
    totalScore: Int,
    smartSortingEnabled: Boolean,
    isBest: Boolean,
    isPinned: Boolean,
    isLastUsed: Boolean,
    accent: Color,
    textShadow: Shadow,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onPinClick: () -> Unit,
    onDownloadClick: () -> Unit,
) {
    val isHighlighted = isBest || isPinned || isLastUsed
    val sizeBadge = remember(stream.fileSizeBytes) {
        val bytes = stream.fileSizeBytes ?: 0L
        if (bytes <= 0L) null
        else {
            val gb = bytes / (1024.0 * 1024.0 * 1024.0)
            if (gb >= 1.0) String.format(Locale.US, "%.1f GB", gb)
            else String.format(Locale.US, "%.0f MB", bytes / (1024.0 * 1024.0))
        }
    }
    val addonMonogram = remember(providerName, header) {
        val src = (providerName.ifBlank { header }).trim()
        val parts = src.split(Regex("[\\s._\\-/]+")).filter { it.isNotBlank() }
        when {
            parts.size >= 2 -> "${parts[0].first()}${parts[1].first()}".uppercase(Locale.US)
            src.length >= 2 -> src.take(2).uppercase(Locale.US)
            src.isNotEmpty() -> src.uppercase(Locale.US)
            else -> "ST"
        }
    }
    val metaFooter = remember(providerName, subtitlesCount, smartSortingEnabled, totalScore) {
        buildList {
            if (providerName.isNotBlank()) add(providerName)
            if (subtitlesCount > 0) add("$subtitlesCount subs")
            if (smartSortingEnabled) add("Score $totalScore")
        }.joinToString(" · ")
    }
    val badgesScroll = rememberScrollState()
    val iceBlue = Color(0xFFBCE2FF)
    val lastGold = Color(0xFFF5C84C)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .nuvioStreamGlass(
                shape = StreamGlassTokens.CardShape,
                isHighlighted = isHighlighted,
                accent = if (isLastUsed && !isBest && !isPinned) lastGold else accent,
            )
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
            )
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Row 1: Crisp Nuvio-style icy frosted micro-badges (resolution, HDR, codec, release, size, status)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(badgesScroll),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (isBest) {
                IcyStreamBadge(label = "BEST", tint = accent, filled = true)
            }
            if (isLastUsed) {
                IcyStreamBadge(label = "LAST", tint = lastGold, filled = true)
            }
            if (isPinned) {
                IcyStreamBadge(label = "PINNED", tint = iceBlue, filled = false)
            }
            if (stream.resolution != VideoResolution.UNKNOWN) {
                val resTint = when (stream.resolution) {
                    VideoResolution.UHD_4K -> Color(0xFFF4D37E)
                    VideoResolution.FHD_1080 -> Color(0xFF9AD4FF)
                    else -> Color.White.copy(alpha = 0.85f)
                }
                IcyStreamBadge(
                    label = stream.resolution.label,
                    tint = resTint,
                    filled = stream.resolution == VideoResolution.UHD_4K,
                )
            }
            if (stream.hdr != HdrFormat.SDR) {
                val hdrTint = if (stream.hdr == HdrFormat.DOLBY_VISION) Color(0xFFD5B6FF) else Color(0xFF9BE7FF)
                IcyStreamBadge(label = stream.hdr.label, tint = hdrTint, filled = false)
            }
            if (stream.codec != VideoCodec.UNKNOWN) {
                IcyStreamBadge(label = stream.codec.label, tint = Color.White.copy(alpha = 0.88f), filled = false)
            }
            if (stream.releaseType != SourceReleaseType.LOCAL && stream.releaseType != SourceReleaseType.UNKNOWN) {
                IcyStreamBadge(
                    label = stream.releaseType.label.uppercase(Locale.US),
                    tint = if (stream.releaseType.isLowQuality) Color(0xFFFF8E8E) else iceBlue,
                    filled = false,
                )
            }
            if (sizeBadge != null) {
                IcyStreamBadge(label = sizeBadge, tint = Color.White.copy(alpha = 0.90f), filled = false)
            }
            if (stream.audioLayout.isNotBlank()) {
                IcyStreamBadge(label = stream.audioLayout.uppercase(Locale.US), tint = Color(0xFFB5DCFF), filled = false)
            }
            if (stream.isInstantPlay) {
                IcyStreamBadge(label = "INSTANT", tint = Color(0xFF8FF0C4), filled = false)
            }
        }

        // Row 2: Crisp stream title + verbatim addon details on left, icy monogram & action pills on right
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = header,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.Bold,
                        lineHeight = 18.sp,
                        shadow = textShadow,
                    ),
                    color = when {
                        isBest -> Color.White
                        isLastUsed -> lastGold
                        else -> Color.White
                    },
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (body.isNotBlank() && !body.equals(header, ignoreCase = true)) {
                    Text(
                        text = body,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontSize = 12.5.sp,
                            lineHeight = 18.sp,
                            shadow = textShadow,
                        ),
                        color = Color.White.copy(alpha = 0.90f),
                        maxLines = 10,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (metaFooter.isNotBlank()) {
                    Text(
                        text = metaFooter,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.5.sp,
                            shadow = textShadow,
                        ),
                        color = Color.White.copy(alpha = 0.68f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .nuvioStreamGlass(
                            shape = RoundedCornerShape(10.dp),
                            isHighlighted = isBest || isPinned,
                            accent = accent,
                            isPill = true,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = addonMonogram,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 10.5.sp,
                            shadow = textShadow,
                        ),
                        color = Color.White,
                        maxLines = 1,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .nuvioStreamGlass(
                                shape = CircleShape,
                                isHighlighted = isPinned,
                                accent = accent,
                                isPill = true,
                            )
                            .clickable(onClick = onPinClick),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Rounded.PushPin,
                            contentDescription = "Pin addon",
                            tint = if (isPinned) accent else Color.White.copy(alpha = 0.88f),
                            modifier = Modifier.size(14.dp),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .nuvioStreamGlass(shape = CircleShape, isPill = true)
                            .clickable(onClick = onDownloadClick),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Rounded.Download,
                            contentDescription = "Download",
                            tint = Color.White.copy(alpha = 0.92f),
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun IcyStreamBadge(
    label: String,
    tint: Color,
    filled: Boolean,
) {
    val shape = RoundedCornerShape(6.dp)
    Text(
        text = label,
        style = MaterialTheme.typography.labelSmall.copy(
            fontSize = 9.5.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.35.sp,
        ),
        color = if (filled) Color(0xFF0A0F1A) else tint,
        maxLines = 1,
        modifier = Modifier
            .clip(shape)
            .background(
                if (filled) tint.copy(alpha = 0.92f)
                else Color.White.copy(alpha = 0.12f),
            )
            .border(
                width = 0.75.dp,
                color = if (filled) Color.White.copy(alpha = 0.55f) else tint.copy(alpha = 0.42f),
                shape = shape,
            )
            .padding(horizontal = 6.dp, vertical = 2.5.dp),
    )
}

@Composable
private fun DetailsPosterRail(
    title: String,
    items: List<MediaItem>,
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
        LazyRow(
            contentPadding = PaddingValues(horizontal = layout.edgePadding),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(items, key = { "${title}_${it.id}" }) { rec ->
                MythosPosterCard(
                    title = rec.title,
                    imageUrl = rec.posterUrl ?: rec.backdropUrl,
                    landscape = false,
                    rating = rec.rating,
                    onClick = { onItemClick(rec) },
                    modifier = Modifier.width(if (layout.isWideBillboard) 142.dp else 116.dp),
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
private fun DetailsMetaBadges(item: MediaItem) {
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
            if (item.rating > 0f) add("★ ${String.format(Locale.US, "%.1f", item.rating)}")
            if (item.year > 0) add(item.year.toString())
            item.runtimeMinutes?.takeIf { it > 0 }?.let { add(formatRuntimeMinutes(it)) }
            if (item.status.isNotBlank()) add(item.status)
            else if (item.kind != MediaKind.MOVIE && item.seasons.isNotEmpty()) add("${item.seasons.size} ${if (item.seasons.size == 1) "Season" else "Seasons"}")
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
    progress: Float,
    accent: Color,
    compactWide: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(10.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (compactWide) MythosColors.Abyss else Color.Transparent)
            .then(if (compactWide) Modifier.border(0.75.dp, MythosColors.HairlineSubtle, shape) else Modifier)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .then(if (compactWide) Modifier.padding(10.dp) else Modifier.padding(vertical = 4.dp)),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .width(if (compactWide) 148.dp else 138.dp)
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(8.dp))
                .background(MythosColors.Mist)
                .border(0.75.dp, MythosColors.HairlineSubtle, RoundedCornerShape(8.dp)),
        ) {
            // Strictly display the episode's own addon thumbnail (`ep.stillUrl`) — never copy the series poster!
            PortraitSafeLandscapeArtwork(
                landscapeUrl = ep.stillUrl?.takeIf { ArtworkPolicy.hasRealBackdrop(it, item.posterUrl) },
                fallbackBackdropUrl = null,
                fallbackPosterUrl = null,
                contentDescription = ep.title,
                modifier = Modifier.fillMaxSize(),
            )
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
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                "${ep.episodeNumber}. ${ep.title}",
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val metaParts = remember(ep.airDate, ep.rating, isWatched) {
                buildList {
                    if (ep.airDate.isNotBlank()) add(ep.airDate)
                    if (ep.rating > 0f) add("★ ${String.format(Locale.US, "%.1f", ep.rating)}")
                    if (isWatched) add("Watched")
                }
            }
            if (metaParts.isNotEmpty()) {
                Text(
                    metaParts.joinToString(" · "),
                    style = MaterialTheme.typography.labelSmall,
                    color = when {
                        isWatched -> accent
                        ep.rating >= 8f -> MythosColors.GoldRating
                        else -> MythosColors.TextMuted
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (ep.overview.isNotBlank()) {
                Text(
                    ep.overview,
                    style = MaterialTheme.typography.labelMedium.copy(lineHeight = 16.sp),
                    color = MythosColors.TextSecondary,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun FilterChipPill(
    label: String,
    selected: Boolean,
    activeBg: Color,
    glassPill: Boolean = false,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(50)
    val baseModifier = if (glassPill) {
        if (selected) {
            Modifier
                .clip(shape)
                .background(activeBg.copy(alpha = if (activeBg == Color.White) 0.88f else 0.30f))
                .border(
                    0.9.dp,
                    activeBg.copy(alpha = if (activeBg == Color.White) 0.95f else 0.82f),
                    shape,
                )
        } else {
            Modifier.nuvioStreamGlass(shape = shape, isPill = true)
        }
    } else {
        Modifier
            .clip(shape)
            .background(if (selected) activeBg else MythosColors.Mist)
            .border(0.75.dp, if (selected) activeBg else MythosColors.HairlineSubtle, shape)
    }
    val textColor = when {
        glassPill && selected && activeBg == Color.White -> Color.Black
        glassPill && selected -> Color.White
        selected -> Color.Black
        else -> Color.White.copy(alpha = if (glassPill) 0.90f else 1f)
    }
    Text(
        text = label,
        style = MaterialTheme.typography.labelSmall.copy(
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
        ),
        color = textColor,
        maxLines = 1,
        softWrap = false,
        modifier = baseModifier
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    )
}

@Composable
private fun StreamSheetStatusSubtitle(
    streamsLoading: Boolean,
    isFromCache: Boolean,
    fetchedAtEpochMs: Long?,
    rankedCount: Int,
    rawCount: Int,
    accent: Color,
) {
    val nowMs by produceState(initialValue = System.currentTimeMillis(), fetchedAtEpochMs, isFromCache) {
        while (isFromCache && fetchedAtEpochMs != null) {
            delay(15_000L)
            value = System.currentTimeMillis()
        }
    }
    val statusLine = when {
        streamsLoading -> "Fetching streams from addons..."
        isFromCache && fetchedAtEpochMs != null -> {
            val ageSec = ((nowMs - fetchedAtEpochMs) / 1000L).coerceAtLeast(0L)
            val ageText = if (ageSec < 60L) "${ageSec}s ago" else "${ageSec / 60L}m ago"
            "Cached ($ageText) · $rankedCount of $rawCount ready"
        }
        rawCount > 0 -> "$rankedCount of $rawCount stream(s) ready"
        else -> ""
    }
    if (statusLine.isNotBlank()) {
        Text(
            statusLine,
            style = MaterialTheme.typography.labelSmall,
            color = if (isFromCache) accent else MythosColors.TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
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
