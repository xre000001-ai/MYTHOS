package app.mythos.ui.details

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Sort
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import app.mythos.core.designsystem.components.HairlineProgressBar
import app.mythos.core.designsystem.components.HeroAtmosphericScrim
import app.mythos.core.designsystem.surface.GlassSurface
import app.mythos.core.designsystem.theme.LocalMythosTokens
import app.mythos.core.designsystem.theme.MythosColors
import app.mythos.core.model.EpisodeSortOrder
import app.mythos.core.model.HdrFormat
import app.mythos.core.model.StreamSortMode
import app.mythos.core.model.VideoCodec
import app.mythos.core.model.VideoResolution
import app.mythos.core.preferences.MythosAppPreferences
import coil3.compose.AsyncImage

@kotlin.OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun DetailsScreen(
    mediaId: String,
    mediaType: String,
    autoOpenSources: Boolean,
    prefs: MythosAppPreferences,
    onBack: () -> Unit,
    onOpenPlayer: () -> Unit,
    viewModel: DetailsViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val tokens = LocalMythosTokens.current
    val ui by viewModel.state.collectAsState()

    var showSourcesSheet by remember { mutableStateOf(false) }
    var showDeviceCapsDialog by remember { mutableStateOf(false) }
    var activeStreamLabel by remember { mutableStateOf("") }
    var forceRestart by remember { mutableStateOf(false) }
    var selectedSeason by remember { mutableIntStateOf(-1) }

    var autoSourcesRequested by remember { mutableStateOf(false) }

    LaunchedEffect(mediaId, mediaType, prefs.activeProfileId) {
        viewModel.load(mediaId, mediaType, prefs)
        if (autoOpenSources && !mediaType.equals("series", true)) {
            autoSourcesRequested = true
            showSourcesSheet = true
            viewModel.loadStreams(mediaId, mediaType, prefs)
        }
    }

    // Initialize season to first available & for series auto-open sources using the REAL episode ID!
    LaunchedEffect(ui.item?.seasons, autoOpenSources, mediaType, ui.lastEpisodeKey) {
        val it = ui.item ?: return@LaunchedEffect
        val seasons = it.seasons
        if (seasons.isNotEmpty() && seasons.none { s -> s.number == selectedSeason }) {
            selectedSeason = seasons.first().number
        }
        if (autoOpenSources && mediaType.equals("series", true) && !autoSourcesRequested && !ui.loading) {
            val allEps = seasons.flatMap { s -> s.episodes }
            val targetEp = allEps.firstOrNull { ep -> "${it.title} S${ep.seasonNumber}E${ep.episodeNumber}" == ui.lastEpisodeKey }
                ?: allEps.firstOrNull()
            autoSourcesRequested = true
            if (targetEp != null) {
                activeStreamLabel = "${it.title} S${targetEp.seasonNumber}E${targetEp.episodeNumber}"
                showSourcesSheet = true
                viewModel.loadStreams(targetEp.id, mediaType, prefs)
            } else {
                showSourcesSheet = true
                viewModel.loadStreams(mediaId, mediaType, prefs)
            }
        }
    }

    // Smart Auto-Play when enabled and streams arrive
    LaunchedEffect(ui.streamsLoading, ui.rankedStreams, autoOpenSources, prefs.smartAutoPlay) {
        if (autoOpenSources && prefs.smartAutoPlay && !ui.streamsLoading && ui.rankedStreams.isNotEmpty() && !ui.smartAutoPlayTriggered && ui.item != null) {
            val best = ui.rankedStreams.first()
            viewModel.markSmartAutoPlayDone()
            showSourcesSheet = false
            viewModel.preparePlaybackSession(
                title = activeStreamLabel.ifBlank { ui.item!!.title },
                stream = best.candidate,
                mediaId = ui.item!!.id,
                mediaType = mediaType,
                episodeKey = activeStreamLabel.ifBlank { "main" },
                forceStartFromBeginning = forceRestart,
            )
            onOpenPlayer()
        }
    }

    val item = ui.item
    if (ui.loading || item == null) {
        Box(Modifier.fillMaxSize().background(MythosColors.Void), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = tokens.accent)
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

    fun openSourcesFor(streamId: String, label: String, restart: Boolean = false) {
        activeStreamLabel = label
        forceRestart = restart
        showSourcesSheet = true
        viewModel.loadStreams(streamId, mediaType, prefs)
    }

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
        LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 48.dp)) {
            item {
                Box(modifier = Modifier.fillMaxWidth().height(340.dp).background(MythosColors.Abyss)) {
                    AsyncImage(
                        model = item.backdropUrl ?: item.posterUrl,
                        contentDescription = item.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                    HeroAtmosphericScrim(ambientTint = tokens.accent.copy(alpha = 0.2f))

                    GlassSurface(
                        shape = CircleShape,
                        modifier = Modifier.statusBarsPadding().padding(16.dp).size(40.dp).clickable(onClick = onBack),
                    ) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.ArrowBack, contentDescription = "Back", tint = Color.White)
                        }
                    }
                }
            }

            item {
                Column(modifier = Modifier.padding(horizontal = 18.dp)) {
                    Text(item.title, style = MaterialTheme.typography.displaySmall)
                    val metaText = buildList {
                        if (item.year > 0) add(item.year.toString())
                        item.runtimeMinutes?.let { add("${it}m") }
                        if (item.rating > 0f) add("★ ${"%.1f".format(item.rating)}")
                        addAll(item.genres.take(3))
                    }.joinToString("  ·  ")
                    if (metaText.isNotEmpty()) {
                        Spacer(Modifier.height(6.dp))
                        Text(metaText, style = MaterialTheme.typography.labelMedium, color = MythosColors.TextSecondary)
                    }
                    item.originalTitle?.takeIf { it.isNotBlank() && it != item.title }?.let { orig ->
                        Text("Original: $orig", style = MaterialTheme.typography.labelSmall, color = MythosColors.TextMuted)
                    }
                    Spacer(Modifier.height(16.dp))

                    val allEpisodes = item.seasons.flatMap { it.episodes }
                    val defaultEp = allEpisodes.firstOrNull { ep -> "${item.title} S${ep.seasonNumber}E${ep.episodeNumber}" == ui.lastEpisodeKey }
                        ?: currentEpisodes.firstOrNull()
                    val defaultStreamId = defaultEp?.id ?: item.id
                    val defaultLabel = defaultEp?.let { "${item.title} S${it.seasonNumber}E${it.episodeNumber}" } ?: item.title
                    val playLabel = when {
                        ui.resumePositionMs > 15_000L && defaultEp != null -> "Resume S${defaultEp.seasonNumber}E${defaultEp.episodeNumber}"
                        ui.resumePositionMs > 15_000L -> "Resume"
                        defaultEp != null -> "Play S${defaultEp.seasonNumber}E${defaultEp.episodeNumber}"
                        else -> "Play"
                    }
                    val isDefaultWatched = defaultLabel in ui.watchedEpisodeKeys || "main" in ui.watchedEpisodeKeys

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color.White)
                            .clickable { openSourcesFor(defaultStreamId, defaultLabel, restart = false) }
                            .padding(vertical = 12.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Color.Black)
                        Text(playLabel, style = MaterialTheme.typography.titleMedium, color = Color.Black)
                    }

                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(0xFF262629))
                            .clickable { openSourcesFor(defaultStreamId, defaultLabel, restart = false) }
                            .padding(vertical = 11.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.Layers, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Sources & Watch Options", style = MaterialTheme.typography.titleMedium, color = Color.White)
                    }

                    if (prefs.iconActionRow) {
                        Spacer(Modifier.height(16.dp))
                        LazyRow(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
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
                        }
                    }

                    if (item.overview.isNotBlank()) {
                        Spacer(Modifier.height(14.dp))
                        Text(item.overview, style = MaterialTheme.typography.bodyMedium)
                    }

                    if (item.cast.isNotEmpty()) {
                        Spacer(Modifier.height(12.dp))
                        Text("Cast", style = MaterialTheme.typography.labelSmall, color = MythosColors.TextMuted)
                        Spacer(Modifier.height(6.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(item.cast.take(10)) { member ->
                                Text(
                                    member.name,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MythosColors.TextSecondary,
                                    modifier = Modifier.clip(RoundedCornerShape(50)).background(MythosColors.Abyss).padding(horizontal = 12.dp, vertical = 6.dp),
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Rate:", style = MaterialTheme.typography.labelSmall, color = MythosColors.TextMuted)
                        Spacer(Modifier.width(4.dp))
                        for (s in 1..10) {
                            Icon(
                                Icons.Rounded.Star,
                                contentDescription = "Rate $s",
                                tint = if (s <= ui.userRating) tokens.accent else Color.White.copy(alpha = 0.16f),
                                modifier = Modifier.size(20.dp).clickable {
                                    viewModel.setRating(prefs.activeProfileId, item, s)
                                },
                            )
                        }
                    }

                    if (item.seasons.isNotEmpty()) {
                        Spacer(Modifier.height(22.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("Episodes", style = MaterialTheme.typography.headlineSmall)
                            Row(
                                modifier = Modifier.clip(RoundedCornerShape(50)).background(MythosColors.Mist).clickable { viewModel.cycleEpisodeSort() }.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(Icons.Rounded.Sort, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                                Text(ui.episodeSort.name.replace("_", " "), style = MaterialTheme.typography.labelSmall, color = Color.White)
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        OutlinedTextField(
                            value = ui.episodeQuery,
                            onValueChange = { viewModel.setEpisodeQuery(it) },
                            placeholder = { Text("Search episodes...") },
                            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(12.dp))
                    }
                }
            }

            if (item.seasons.isNotEmpty()) {
                item {
                    LazyRow(contentPadding = PaddingValues(horizontal = 18.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(item.seasons, key = { it.number }) { season ->
                            val sel = season.number == selectedSeason
                            Text(
                                text = season.title,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (sel) Color.Black else Color.White,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(if (sel) Color.White else MythosColors.Mist)
                                    .clickable { selectedSeason = season.number }
                                    .padding(horizontal = 14.dp, vertical = 6.dp),
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                }

                itemsIndexed(currentEpisodes, key = { i, it -> "${it.seasonNumber}_${it.episodeNumber}_${it.id}_$i" }) { _, ep ->
                    val epKey = "${item.title} S${ep.seasonNumber}E${ep.episodeNumber}"
                    val isWatched = epKey in ui.watchedEpisodeKeys
                    val progress = ui.episodeProgressMap[epKey] ?: ep.watchedProgress
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .combinedClickable(
                                onClick = { openSourcesFor(ep.id, epKey) },
                                onLongClick = { viewModel.toggleWatched(prefs.activeProfileId, item, mediaType, epKey) },
                            )
                            .padding(horizontal = 18.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier.width(132.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(6.dp)).background(MythosColors.Mist),
                        ) {
                            AsyncImage(
                                model = ep.stillUrl ?: item.backdropUrl ?: item.posterUrl,
                                contentDescription = ep.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                            if (progress > 0f) {
                                HairlineProgressBar(progress = progress, modifier = Modifier.align(Alignment.BottomCenter))
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${ep.episodeNumber}. ${ep.title}", style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (ep.airDate.isNotBlank() || isWatched) {
                                Text(
                                    listOfNotNull(ep.airDate.takeIf { it.isNotBlank() }, if (isWatched) "Watched" else null).joinToString(" · "),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isWatched) tokens.accent else MythosColors.TextMuted,
                                )
                            }
                            if (ep.overview.isNotBlank()) {
                                Text(ep.overview, style = MaterialTheme.typography.labelMedium, color = MythosColors.TextSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }

        // === SMART STREAMS SHEET ===
        if (showSourcesSheet) {
            ModalBottomSheet(
                onDismissRequest = { showSourcesSheet = false },
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                containerColor = MythosColors.Abyss,
            ) {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp),
                    contentPadding = PaddingValues(top = 6.dp, bottom = 32.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    item {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(activeStreamLabel.ifBlank { "Smart Streams" }, style = MaterialTheme.typography.headlineSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                            Icon(Icons.Rounded.Info, contentDescription = "Device capabilities", tint = tokens.accent, modifier = Modifier.size(22.dp).clickable { showDeviceCapsDialog = true })
                        }
                        ui.downloadNotice?.let {
                            Spacer(Modifier.height(4.dp))
                            Text(it, style = MaterialTheme.typography.labelSmall, color = tokens.accent)
                        }
                    }

                    if (ui.streamsLoading) {
                        item {
                            Box(Modifier.fillMaxWidth().padding(vertical = 28.dp), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(color = tokens.accent)
                            }
                        }
                    } else {
                        if (ui.allRawStreams.isNotEmpty()) {
                            item {
                                ui.rankedStreams.firstOrNull()?.let { best ->
                                    Button(
                                        onClick = {
                                            showSourcesSheet = false
                                            viewModel.preparePlaybackSession(activeStreamLabel.ifBlank { item.title }, best.candidate, item.id, mediaType, activeStreamLabel.ifBlank { "main" }, forceRestart)
                                            onOpenPlayer()
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = tokens.accent, contentColor = Color.White),
                                        shape = RoundedCornerShape(50),
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Icon(Icons.Rounded.Bolt, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Play Best for This Device (${best.candidate.resolution.label})")
                                    }
                                    Spacer(Modifier.height(8.dp))
                                }

                                if (prefs.showStreamSearchBar) {
                                    OutlinedTextField(
                                        value = ui.streamQuery,
                                        onValueChange = { viewModel.updateStreamQuery(it, prefs) },
                                        placeholder = { Text("Filter (1080 hevc dv eng...)") },
                                        singleLine = true,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                    Spacer(Modifier.height(8.dp))
                                }

                                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    item { FilterChipPill("All", ui.selectedResolution == null, tokens.accent) { viewModel.setResolutionFilter(null, prefs) } }
                                    items(listOf(VideoResolution.UHD_4K, VideoResolution.FHD_1080, VideoResolution.HD_720, VideoResolution.SD_480)) { r ->
                                        FilterChipPill(r.label, ui.selectedResolution == r, tokens.accent) { viewModel.setResolutionFilter(r, prefs) }
                                    }
                                }
                                Spacer(Modifier.height(6.dp))

                                // HDR, Codec, Instant, CAM/TS Filter Row
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    item { FilterChipPill("Instant Only", ui.instantOnly, tokens.accent) { viewModel.toggleInstantOnly(prefs) } }
                                    item { FilterChipPill(if (ui.hideLowQuality) "CAM/TS Hidden" else "CAM/TS Shown", ui.hideLowQuality, tokens.accent) { viewModel.toggleHideLowQuality(prefs) } }
                                    items(listOf(HdrFormat.DOLBY_VISION, HdrFormat.HDR10)) { hdr ->
                                        FilterChipPill(hdr.label, ui.selectedHdr == hdr, tokens.accent) {
                                            viewModel.setHdrFilter(if (ui.selectedHdr == hdr) null else hdr, prefs)
                                        }
                                    }
                                    items(listOf(VideoCodec.HEVC, VideoCodec.AV1, VideoCodec.H264)) { codec ->
                                        FilterChipPill(codec.label, ui.selectedCodec == codec, tokens.accent) {
                                            viewModel.setCodecFilter(if (ui.selectedCodec == codec) null else codec, prefs)
                                        }
                                    }
                                }
                                Spacer(Modifier.height(6.dp))

                                if (distinctProviders.size > 1) {
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        item { FilterChipPill("All Addons", ui.selectedProviderId == null, tokens.accent) { viewModel.setProviderFilter(null, prefs) } }
                                        items(distinctProviders) { (pId, pName) ->
                                            FilterChipPill(pName, ui.selectedProviderId == pId, tokens.accent) { viewModel.setProviderFilter(pId, prefs) }
                                        }
                                    }
                                    Spacer(Modifier.height(6.dp))
                                }

                                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    items(StreamSortMode.entries) { mode ->
                                        FilterChipPill(mode.name.replace("_", " "), ui.sortMode == mode, Color.White) { viewModel.setSortMode(mode, prefs) }
                                    }
                                }
                            }
                        }

                        if (ui.streamsError != null) {
                            item { Text(ui.streamsError.orEmpty(), style = MaterialTheme.typography.bodyMedium, color = MythosColors.TextSecondary, modifier = Modifier.padding(vertical = 10.dp)) }
                        }

                        itemsIndexed(ui.rankedStreams, key = { i, it -> "${it.candidate.providerId}_${i}_${it.candidate.id}" }) { _, ranked ->
                            val s = ranked.candidate
                            val sizeLabel = s.fileSizeBytes?.let { "${"%.1f".format(it / (1024f * 1024f * 1024f))} GB" }
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MythosColors.Mist)
                                    .combinedClickable(
                                        onClick = {
                                            showSourcesSheet = false
                                            viewModel.preparePlaybackSession(activeStreamLabel.ifBlank { item.title }, s, item.id, mediaType, activeStreamLabel.ifBlank { "main" }, forceRestart)
                                            onOpenPlayer()
                                        },
                                        onLongClick = { showDeviceCapsDialog = true },
                                    )
                                    .padding(14.dp),
                            ) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = buildList {
                                            if (ranked.isPinned) add("PINNED")
                                            if (s.isLastUsed) add("LAST USED")
                                            add(s.providerName)
                                            add(s.resolution.label)
                                            if (s.hdr != HdrFormat.SDR) add(s.hdr.label)
                                            if (s.codec != VideoCodec.UNKNOWN) add(s.codec.label)
                                            add(s.releaseType.label)
                                            sizeLabel?.let { add(it) }
                                            if (prefs.smartSortingEnabled) add("Score ${ranked.totalScore}")
                                        }.joinToString(" · "),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (ranked.isPinned || s.isLastUsed) tokens.accent else MythosColors.TextSecondary,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Icon(
                                            Icons.Rounded.PushPin,
                                            contentDescription = "Pin addon",
                                            tint = if (ranked.isPinned) tokens.accent else MythosColors.TextMuted,
                                            modifier = Modifier.size(18.dp).clickable { viewModel.togglePinSource(s.providerId, prefs) },
                                        )
                                        Icon(
                                            Icons.Rounded.Download,
                                            contentDescription = "Download",
                                            tint = MythosColors.TextSecondary,
                                            modifier = Modifier.size(18.dp).clickable {
                                                viewModel.enqueueDownload(activeStreamLabel.ifBlank { item.title }, s, prefs.wifiOnlyDownloads, prefs.downloadSubfolder)
                                            },
                                        )
                                    }
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(s.title, style = MaterialTheme.typography.titleMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
                                if (prefs.smartSortingEnabled && ranked.factors.isNotEmpty()) {
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        ranked.factors.take(4).joinToString(" · ") { "${it.label} ${if (it.delta >= 0) "+" else ""}${it.delta}" },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MythosColors.TextMuted,
                                    )
                                }
                            }
                        }

                        if (ui.legalLinks.isNotEmpty()) {
                            item { Text("External Links", style = MaterialTheme.typography.labelSmall, color = MythosColors.TextMuted) }
                            items(ui.legalLinks) { link ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(MythosColors.Mist)
                                        .clickable { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link.externalUrl))) } }
                                        .padding(14.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text("${link.name} · ${link.label}", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                                    Icon(Icons.Rounded.OpenInNew, contentDescription = null, tint = tokens.accent, modifier = Modifier.size(18.dp))
                                }
                            }
                        }

                        if (ui.skippedP2pCount > 0) {
                            item {
                                Text("${ui.skippedP2pCount} P2P/infoHash source(s) skipped (HTTP/HLS only).", style = MaterialTheme.typography.labelSmall, color = MythosColors.TextMuted)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FilterChipPill(label: String, selected: Boolean, activeBg: Color, onClick: () -> Unit) {
    Text(
        text = label,
        style = MaterialTheme.typography.labelSmall.copy(fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal),
        color = if (selected) Color.Black else Color.White,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(if (selected) activeBg else MythosColors.Mist).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 6.dp),
    )
}

@Composable
private fun ActionIcon(icon: ImageVector, label: String, tint: Color = Color.White, onClick: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(22.dp))
        Spacer(Modifier.height(4.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = MythosColors.TextSecondary)
    }
}
