package app.mythos.ui.library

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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import app.mythos.core.designsystem.components.HairlineProgressBar
import app.mythos.core.designsystem.theme.LocalMythosTokens
import app.mythos.core.designsystem.theme.MythosColors
import app.mythos.ui.home.ShowcaseCatalog

/**
 * Library & Profile Insights (Taste DNA) — completely borderless typographic layout.
 */
@Composable
fun LibraryScreen(
    onOpenDetails: (String) -> Unit,
) {
    val tokens = LocalMythosTokens.current
    val tasteSlices = listOf(
        "Sci-Fi" to 0.88f,
        "Noir & Thriller" to 0.72f,
        "Documentary" to 0.54f,
        "Anime" to 0.46f,
    )

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MythosColors.Void)
            .statusBarsPadding(),
        contentPadding = PaddingValues(start = tokens.screenEdgePadding, end = tokens.screenEdgePadding, top = 12.dp, bottom = 112.dp),
    ) {
        item {
            Text("Library", style = MaterialTheme.typography.displaySmall)
            Spacer(Modifier.height(20.dp))
            Text("TASTE DNA · ACTIVE PROFILE", style = MaterialTheme.typography.labelSmall, color = tokens.accent)
            Spacer(Modifier.height(12.dp))
            tasteSlices.forEach { (genre, score) ->
                Column(modifier = Modifier.padding(vertical = 6.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(genre, style = MaterialTheme.typography.bodyMedium, color = MythosColors.TextPrimary)
                        Text("${(score * 100).toInt()}%", style = MaterialTheme.typography.labelSmall)
                    }
                    Spacer(Modifier.height(5.dp))
                    HairlineProgressBar(progress = score, height = 3.dp)
                }
            }
            Spacer(Modifier.height(28.dp))
            Text("Saved Titles", style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(12.dp))
        }

        items(ShowcaseCatalog.heroes, key = { it.id }) { item ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { onOpenDetails(item.id) }
                    .padding(vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(item.title, style = MaterialTheme.typography.titleMedium)
                    Text("${item.year} · ${item.genres.joinToString(", ")}", style = MaterialTheme.typography.labelSmall)
                }
                Box(modifier = Modifier.padding(start = 12.dp)) {
                    Text("★ ${"%.1f".format(item.rating)}", style = MaterialTheme.typography.labelMedium, color = MythosColors.GoldRating)
                }
            }
        }
    }
}
