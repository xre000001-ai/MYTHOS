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
import androidx.compose.material.icons.rounded.Download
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
import app.mythos.core.model.EpisodeSortOrder
import app.mythos.core.model.MediaKind
import coil3.compose.AsyncImage

/**
 * Pure Netflix-style Show/Movie Details Screen powered live by Cinemeta.
 * Clicking a poster opens full real metadata, Episodes, Cast, and More Like This.
 * Streams NEVER dump underneath — they open cleanly inside a ModalBottomSheet ONLY when tapping "Sources".
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DetailsScreen(
    mediaId: String,
    mediaType: String,
    onBack: () -> Unit,
    onPlayUrl: (title: String, url: String) -> Unit,
    onOpenRelated: (type: String, id: String) -> Unit,
    viewModel: DetailsViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val tokens = LocalMythosTokens.current
    val ui by viewModel.state.collectAsState()

    var showSourcesSheet by remember { mutableStateOf(false) }
    var activeTab by remember { mutableStateOf("overview") }
    var selectedSeason by remember { mutableIntStateOf(1) }
    var sortOrder by remember { mutableStateOf(EpisodeSortOrder.EPISODE_ASC) }
    var saved by remember { mutableStateOf(false) }
    var userRating by remember { mutableIntStateOf(0) }

    LaunchedEffect(mediaId, mediaType) {
        viewModel.load(mediaId, mediaType)
        activeTab = if (mediaType.equals("series", true)) "episodes" else "overview"
    }

    val item = ui.item
    val defaultUrl = ui.rankedStreams.firstOrNull()?.candidate?.url
        ?: "https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8"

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

        val currentEpisodes = remember(item.seasons, selectedSeason, sortOrder) {
            val eps = item.seasons.firstOrNull { it.number == selectedSeason }?.episodes
                ?: item.seasons.flatMap { it.episodes }
            when (sortOrder) {
                EpisodeSortOrder.EPISODE_ASC -> eps.sortedBy { it.episodeNumber }
                EpisodeSortOrder.EPISODE_DESC -> eps.sortedByDescending { it.episodeNumber }
                EpisodeSortOrder.HIGHEST_RATED -> eps.sortedByDescending { it.rating }
                EpisodeSortOrder.NEWEST_AIRED -> eps.sortedByDescending { it.airDate }
                EpisodeSortOrder.UNWATCHED_FIRST -> eps.sortedBy { it.watchedProgress >= 0.9f }
            }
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
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = buildList {
                            add(item.year.toString())
                            add(item.ageRating)
                            item.runtimeMinutes?.let { add("${it}m") }
                            if (item.rating > 0f) add("★ ${"%.1f".format(item.rating)}")
                        }.joinToString("  ·  "),
                        style = MaterialTheme.typography.labelMedium,
                        color = MythosColors.TextSecondary,
                    )
                    Spacer(Modifier.height(16.dp))

                    // Full-width Netflix white Play button
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color.White)
                            .clickable { onPlayUrl(item.title, defaultUrl) }
                            .padding(vertical = 12.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Color.Black)
                        Text("Play", style = MaterialTheme.typography.titleMedium, color = Color.Black)
                    }

                    Spacer(Modifier.height(10.dp))

                    // Secondary Sources Picker button (opens clean ModalBottomSheet!)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(0xFF262629))
                            .clickable { showSourcesSheet = true }
                            .padding(vertical = 11.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.Layers, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Sources & Watch Options", style = MaterialTheme.typography.titleMedium, color = Color.White)
                    }

                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = item.overview.ifBlank { "Metadata synced from Cinemeta." },
                        style = MaterialTheme.typography.bodyMedium,
                    )

                    if (item.cast.isNotEmpty()) {
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = "Cast: ${item.cast.take(5).joinToString(", ") { it.name }}",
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
                        ActionIcon(Icons.Rounded.Download, "Download") { showSourcesSheet = true }
                        ActionIcon(Icons.Rounded.Subtitles, "${ui.subtitles.size} Subs") { showSourcesSheet = true }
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

                    Spacer(Modifier.height(22.dp))
                    // Clean Netflix Section Tabs
                    Row(horizontalArrangement = Arrangement.spacedBy(22.dp)) {
                        if (item.seasons.isNotEmpty()) {
                            TabHeader("Episodes", activeTab == "episodes", tokens.accent) { activeTab = "episodes" }
                        }
                        TabHeader("More Like This", activeTab == "related" || (item.seasons.isEmpty() && activeTab == "overview"), tokens.accent) {
                            activeTab = "related"
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                }
            }

            if (activeTab == "episodes" && item.seasons.isNotEmpty()) {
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
                            .clickable { onPlayUrl("${item.title} S${ep.seasonNumber}E${ep.episodeNumber}", defaultUrl) }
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
                                model = ep.stillUrl ?: item.backdropUrl,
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
                            Text(
                                text = ep.airDate.ifBlank { "${ep.runtimeMinutes}m" },
                                style = MaterialTheme.typography.labelSmall,
                                color = MythosColors.TextMuted,
                            )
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
            } else {
                item {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 18.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(ui.moreLikeThis, key = { it.id }) { rel ->
                            val rType = if (rel.kind == MediaKind.SERIES) "series" else "movie"
                            AsyncImage(
                                model = rel.posterUrl ?: rel.backdropUrl,
                                contentDescription = rel.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .width(116.dp)
                                    .aspectRatio(2f / 3f)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(MythosColors.Mist)
                                    .clickable { onOpenRelated(rType, rel.id) },
                            )
                        }
                    }
                }
            }
        }

        // Clean Modal Bottom Sheet for Sources — NEVER dumped under the movie!
        if (showSourcesSheet) {
            ModalBottomSheet(
                onDismissRequest = { showSourcesSheet = false },
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                containerColor = MythosColors.Abyss,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text("Sources & Watch Options", style = MaterialTheme.typography.headlineSmall)
                    Text("Direct HTTP/HLS Streams", style = MaterialTheme.typography.labelSmall, color = MythosColors.TextMuted)
                    ui.rankedStreams.forEachIndexed { idx, ranked ->
                        val s = ranked.candidate
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(MythosColors.Mist)
                                .clickable {
                                    showSourcesSheet = false
                                    onPlayUrl(item.title, s.url)
                                }
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (idx == 0) "BEST MATCH · ${s.resolution.label}" else s.resolution.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = tokens.accent,
                                )
                                Text(s.title, style = MaterialTheme.typography.titleMedium)
                                Text("${s.providerName} · ${s.releaseType.label}", style = MaterialTheme.typography.labelSmall, color = MythosColors.TextMuted)
                            }
                            Icon(Icons.Rounded.PlayArrow, contentDescription = "Play", tint = Color.White)
                        }
                    }

                    if (ui.legalLinks.isNotEmpty()) {
                        Spacer(Modifier.height(6.dp))
                        Text("Official Services (WatchHub)", style = MaterialTheme.typography.labelSmall, color = MythosColors.TextMuted)
                        ui.legalLinks.forEach { link ->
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
                                Text("${link.name} · ${link.label}", style = MaterialTheme.typography.titleMedium)
                                Icon(Icons.Rounded.OpenInNew, contentDescription = null, tint = tokens.accent, modifier = Modifier.size(18.dp))
                            }
                        }
                    }

                    if (ui.subtitles.isNotEmpty()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "OpenSubtitles v3: ${ui.subtitles.take(5).joinToString(", ") { it.lang.uppercase() }} SRT ready",
                            style = MaterialTheme.typography.labelSmall,
                            color = MythosColors.TextSecondary,
                        )
                    }
                    Spacer(Modifier.height(24.dp))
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

@Composable
private fun TabHeader(label: String, selected: Boolean, accent: Color, onClick: () -> Unit) {
    Column(modifier = Modifier.clickable(onClick = onClick)) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium.copy(
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            ),
            color = if (selected) Color.White else MythosColors.TextMuted,
        )
        Spacer(Modifier.height(4.dp))
        Box(
            modifier = Modifier
                .width(if (selected) 48.dp else 0.dp)
                .height(3.dp)
                .background(accent),
        )
    }
}
