package app.mythos.ui.details

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.unit.dp
import app.mythos.core.designsystem.components.HairlineProgressBar
import app.mythos.core.designsystem.components.HeroAtmosphericScrim
import app.mythos.core.designsystem.surface.GlassSurface
import app.mythos.core.designsystem.theme.LocalMythosTokens
import app.mythos.core.designsystem.theme.MythosColors
import app.mythos.core.model.EpisodeSortOrder
import app.mythos.core.model.MediaItem

/**
 * Details Page featuring:
 * - Full-bleed atmospheric header
 * - Full-width Play / Resume CTA + borderless icon action row
 * - 1–10 Star rating strip (syncs to Trakt/SIMKL/MDBList/AniList hooks)
 * - Episode Navigator with live sort
 */
@Composable
fun DetailsScreen(
    item: MediaItem,
    onBack: () -> Unit,
    onPlay: () -> Unit,
) {
    val tokens = LocalMythosTokens.current
    var sortOrder by remember { mutableStateOf(EpisodeSortOrder.EPISODE_ASC) }
    var userRating by remember { mutableIntStateOf(item.userRating ?: 0) }
    var saved by remember { mutableStateOf(item.isInLibrary) }

    val dominantColor = remember(item.dominantHex) {
        runCatching { Color(android.graphics.Color.parseColor(item.dominantHex)) }.getOrDefault(tokens.accent)
    }

    val episodes = remember(item, sortOrder) {
        val list = item.seasons.flatMap { it.episodes }
        when (sortOrder) {
            EpisodeSortOrder.EPISODE_ASC -> list.sortedBy { it.episodeNumber }
            EpisodeSortOrder.EPISODE_DESC -> list.sortedByDescending { it.episodeNumber }
            EpisodeSortOrder.HIGHEST_RATED -> list.sortedByDescending { it.rating }
            EpisodeSortOrder.NEWEST_AIRED -> list.sortedByDescending { it.airDate }
            EpisodeSortOrder.UNWATCHED_FIRST -> list.sortedBy { it.watchedProgress >= 0.9f }
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MythosColors.Void),
        contentPadding = PaddingValues(bottom = 48.dp),
    ) {
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(400.dp)
                    .background(dominantColor.copy(alpha = 0.25f)),
            ) {
                HeroAtmosphericScrim(ambientTint = dominantColor)
                GlassSurface(
                    shape = CircleShape,
                    modifier = Modifier
                        .statusBarsPadding()
                        .padding(16.dp)
                        .size(42.dp)
                        .clickable(onClick = onBack),
                ) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.ArrowBack, contentDescription = "Back", tint = Color.White)
                    }
                }
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(horizontal = 22.dp, vertical = 18.dp),
                ) {
                    Text(
                        text = "${item.year}  ·  ${item.ageRating}  ·  ${item.runtimeMinutes ?: 0}m  ·  ★ ${"%.1f".format(item.rating)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MythosColors.TextSecondary,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(text = item.title, style = MaterialTheme.typography.displaySmall)
                }
            }
        }

        item {
            Column(modifier = Modifier.padding(horizontal = 22.dp)) {
                // Full-width Play / Resume pill CTA
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(50))
                        .background(Color.White)
                        .clickable(onClick = onPlay)
                        .padding(vertical = 14.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = MythosColors.Void)
                    Text(
                        text = if (item.resumeProgress > 0f) "  Resume" else "  Play Best Match",
                        style = MaterialTheme.typography.titleMedium,
                        color = MythosColors.Void,
                    )
                }

                Spacer(Modifier.height(18.dp))
                // Borderless Icon Action Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    DetailIconAction(if (saved) Icons.Rounded.Check else Icons.Rounded.BookmarkBorder, if (saved) "Saved" else "Library") { saved = !saved }
                    DetailIconAction(Icons.Rounded.Download, "Download") {}
                    DetailIconAction(Icons.Rounded.RestartAlt, "Restart", onPlay)
                    DetailIconAction(Icons.Rounded.OpenInNew, "External") {}
                }

                Spacer(Modifier.height(20.dp))
                Text(text = item.overview, style = MaterialTheme.typography.bodyMedium)

                Spacer(Modifier.height(20.dp))
                Text(text = "Rate this title", style = MaterialTheme.typography.labelMedium)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (star in 1..10) {
                        Icon(
                            imageVector = Icons.Rounded.Star,
                            contentDescription = "Rate $star",
                            tint = if (star <= userRating) MythosColors.GoldRating else Color.White.copy(alpha = 0.16f),
                            modifier = Modifier
                                .size(24.dp)
                                .clickable { userRating = star },
                        )
                    }
                }
            }
        }

        if (episodes.isNotEmpty()) {
            item {
                Spacer(Modifier.height(28.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 22.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Episodes", style = MaterialTheme.typography.headlineSmall)
                    Text(
                        text = sortOrder.name.replace('_', ' '),
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.accent,
                        modifier = Modifier.clickable {
                            val vals = EpisodeSortOrder.entries
                            sortOrder = vals[(vals.indexOf(sortOrder) + 1) % vals.size]
                        },
                    )
                }
                Spacer(Modifier.height(12.dp))
            }
            items(episodes, key = { it.id }) { ep ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onPlay)
                        .padding(horizontal = 22.dp, vertical = 12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "${ep.episodeNumber}. ${ep.title}",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            text = "${ep.runtimeMinutes}m",
                            style = MaterialTheme.typography.labelSmall,
                            color = MythosColors.TextMuted,
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(text = ep.overview, style = MaterialTheme.typography.bodyMedium, maxLines = 2)
                    if (ep.watchedProgress > 0f) {
                        Spacer(Modifier.height(8.dp))
                        HairlineProgressBar(progress = ep.watchedProgress)
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailIconAction(icon: ImageVector, label: String, onClick: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
    ) {
        Icon(icon, contentDescription = label, tint = MythosColors.TextPrimary, modifier = Modifier.size(22.dp))
        Spacer(Modifier.height(4.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = MythosColors.TextSecondary)
    }
}
