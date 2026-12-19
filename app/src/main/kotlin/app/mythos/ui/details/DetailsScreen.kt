package app.mythos.ui.details

import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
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
import app.mythos.core.designsystem.components.HeroAtmosphericScrim
import app.mythos.core.designsystem.surface.GlassSurface
import app.mythos.core.designsystem.theme.LocalMythosTokens
import app.mythos.core.designsystem.theme.MythosColors
import coil3.compose.AsyncImage

/**
 * 100% Addon-Driven Show/Movie Details Screen.
 * - Zero demo streams, zero hardcoded catalogs.
 * - Streams are fetched strictly on demand inside the Sources ModalBottomSheet.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DetailsScreen(
    mediaId: String,
    mediaType: String,
    autoOpenSources: Boolean,
    onBack: () -> Unit,
    onOpenPlayer: () -> Unit,
    viewModel: DetailsViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val tokens = LocalMythosTokens.current
    val ui by viewModel.state.collectAsState()

    var showSourcesSheet by remember { mutableStateOf(false) }
    var activeStreamLabel by remember { mutableStateOf("") }
    var selectedSeason by remember { mutableIntStateOf(1) }
    var saved by remember { mutableStateOf(false) }
    var userRating by remember { mutableIntStateOf(0) }

    LaunchedEffect(mediaId, mediaType) {
        viewModel.load(mediaId, mediaType)
        if (autoOpenSources) {
            showSourcesSheet = true
            viewModel.loadStreams(mediaId, mediaType)
        }
    }

    val item = ui.item

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MythosColors.Void),
    ) {
        if (ui.loading || item == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = tokens.accent)
            }
            return@Box
        }

        val currentEpisodes = remember(item.seasons, selectedSeason) {
            item.seasons.firstOrNull { it.number == selectedSeason }?.episodes
                ?: item.seasons.flatMap { it.episodes }
        }

        fun openSourcesFor(streamId: String, label: String) {
            activeStreamLabel = label
            showSourcesSheet = true
            viewModel.loadStreams(streamId, mediaType)
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 48.dp),
        ) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(340.dp)
                        .background(MythosColors.Abyss),
                ) {
                    AsyncImage(
                        model = item.backdropUrl ?: item.posterUrl,
                        contentDescription = item.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                    HeroAtmosphericScrim(ambientTint = tokens.accent.copy(alpha = 0.2f))

                    GlassSurface(
                        shape = CircleShape,
                        modifier = Modifier
                            .statusBarsPadding()
                            .padding(16.dp)
                            .size(40.dp)
                            .clickable(onClick = onBack),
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
                    Spacer(Modifier.height(16.dp))

                    val defaultStreamId = currentEpisodes.firstOrNull()?.id ?: item.id
                    val defaultLabel = currentEpisodes.firstOrNull()?.let { "${item.title} S${it.seasonNumber}E${it.episodeNumber}" } ?: item.title

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color.White)
                            .clickable { openSourcesFor(defaultStreamId, defaultLabel) }
                            .padding(vertical = 12.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Color.Black)
                        Text("Play", style = MaterialTheme.typography.titleMedium, color = Color.Black)
                    }

                    Spacer(Modifier.height(10.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(0xFF262629))
                            .clickable { openSourcesFor(defaultStreamId, defaultLabel) }
                            .padding(vertical = 11.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.Layers, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Sources & Watch Options", style = MaterialTheme.typography.titleMedium, color = Color.White)
                    }

                    if (item.overview.isNotBlank()) {
                        Spacer(Modifier.height(14.dp))
                        Text(item.overview, style = MaterialTheme.typography.bodyMedium)
                    }

                    if (item.cast.isNotEmpty()) {
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = "Cast: ${item.cast.take(6).joinToString(", ") { it.name }}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MythosColors.TextMuted,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    Spacer(Modifier.height(18.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                    ) {
                        ActionIcon(if (saved) Icons.Rounded.Check else Icons.Rounded.Add, if (saved) "In List" else "My List") {
                            viewModel.toggleSave(item, saved)
                            saved = !saved
                        }
                        ActionIcon(Icons.Rounded.Subtitles, "${ui.subtitles.size} Subs") {
                            openSourcesFor(defaultStreamId, defaultLabel)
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
                                tint = if (s <= userRating) tokens.accent else Color.White.copy(alpha = 0.16f),
                                modifier = Modifier
                                    .size(20.dp)
                                    .clickable {
                                        userRating = s
                                        saved = true
                                        viewModel.setRating(item, s)
                                    },
                            )
                        }
                    }

                    if (item.seasons.isNotEmpty()) {
                        Spacer(Modifier.height(22.dp))
                        Text(
                            text = "Episodes",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        )
                        Spacer(Modifier.height(4.dp))
                        Box(modifier = Modifier.width(48.dp).height(3.dp).background(tokens.accent))
                        Spacer(Modifier.height(12.dp))
                    }
                }
            }

            if (item.seasons.isNotEmpty()) {
                item {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 18.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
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

                items(currentEpisodes, key = { it.id }) { ep ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                openSourcesFor(ep.id, "${item.title} S${ep.seasonNumber}E${ep.episodeNumber}")
                            }
                            .padding(horizontal = 18.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .width(130.dp)
                                .aspectRatio(16f / 9f)
                                .clip(RoundedCornerShape(6.dp))
                                .background(MythosColors.Mist),
                        ) {
                            AsyncImage(
                                model = ep.stillUrl ?: item.backdropUrl ?: item.posterUrl,
                                contentDescription = ep.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${ep.episodeNumber}. ${ep.title}",
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (ep.airDate.isNotBlank()) {
                                Text(ep.airDate, style = MaterialTheme.typography.labelSmall, color = MythosColors.TextMuted)
                            }
                            if (ep.overview.isNotBlank()) {
                                Text(
                                    text = ep.overview,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MythosColors.TextSecondary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }

        if (showSourcesSheet) {
            ModalBottomSheet(
                onDismissRequest = { showSourcesSheet = false },
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                containerColor = MythosColors.Abyss,
            ) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                    contentPadding = PaddingValues(top = 8.dp, bottom = 32.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    item {
                        Text(
                            text = activeStreamLabel.ifBlank { "Sources & Watch Options" },
                            style = MaterialTheme.typography.headlineSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    if (ui.streamsLoading) {
                        item {
                            Box(Modifier.fillMaxWidth().padding(vertical = 28.dp), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(color = tokens.accent)
                            }
                        }
                    } else {
                        if (ui.streamsError != null) {
                            item {
                                Text(
                                    text = ui.streamsError.orEmpty(),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MythosColors.TextSecondary,
                                    modifier = Modifier.padding(vertical = 12.dp),
                                )
                            }
                        }

                        items(ui.rankedStreams, key = { it.candidate.id }) { ranked ->
                            val s = ranked.candidate
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MythosColors.Mist)
                                    .clickable {
                                        showSourcesSheet = false
                                        viewModel.preparePlaybackSession(
                                            title = activeStreamLabel.ifBlank { item.title },
                                            stream = s,
                                            mediaId = item.id,
                                            mediaType = mediaType,
                                            episodeKey = activeStreamLabel.ifBlank { "main" },
                                        )
                                        onOpenPlayer()
                                    }
                                    .padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${s.providerName} · ${s.resolution.label} · ${s.releaseType.label}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = tokens.accent,
                                    )
                                    Text(
                                        text = s.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Icon(Icons.Rounded.PlayArrow, contentDescription = "Play", tint = Color.White)
                            }
                        }

                        if (ui.legalLinks.isNotEmpty()) {
                            item {
                                Spacer(Modifier.height(4.dp))
                                Text("External Links", style = MaterialTheme.typography.labelSmall, color = MythosColors.TextMuted)
                            }
                            items(ui.legalLinks) { link ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(MythosColors.Mist)
                                        .clickable {
                                            runCatching {
                                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link.externalUrl)))
                                            }
                                        }
                                        .padding(14.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text("${link.name} · ${link.label}", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                                    Icon(Icons.Rounded.OpenInNew, contentDescription = null, tint = tokens.accent, modifier = Modifier.size(18.dp))
                                }
                            }
                        }

                        if (ui.skippedP2pCount > 0 && ui.rankedStreams.isNotEmpty()) {
                            item {
                                Text(
                                    "${ui.skippedP2pCount} P2P/infoHash source(s) skipped (HTTP/HLS only).",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MythosColors.TextMuted,
                                )
                            }
                        }

                        if (ui.subtitles.isNotEmpty()) {
                            item {
                                Text(
                                    "Subtitles: ${ui.subtitles.take(6).joinToString(", ") { it.lang.uppercase() }}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MythosColors.TextSecondary,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ActionIcon(icon: ImageVector, label: String, onClick: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Icon(icon, contentDescription = label, tint = Color.White, modifier = Modifier.size(22.dp))
        Spacer(Modifier.height(4.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = MythosColors.TextSecondary)
    }
}
