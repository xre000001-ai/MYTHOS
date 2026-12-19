package app.mythos.ui.discover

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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.unit.dp
import app.mythos.core.designsystem.surface.GlassSurface
import app.mythos.core.designsystem.theme.LocalMythosTokens
import app.mythos.core.designsystem.theme.MythosColors
import app.mythos.ui.home.ShowcaseCatalog

@Composable
fun DiscoverScreen(
    onOpenDetails: (String) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var activeGenre by remember { mutableStateOf("All") }
    val genres = listOf("All", "Sci-Fi", "Noir", "Thriller", "Documentary", "Anime", "Drama")
    val tokens = LocalMythosTokens.current

    val filtered = remember(query, activeGenre) {
        (ShowcaseCatalog.heroes + listOf(ShowcaseCatalog.aether, ShowcaseCatalog.drift))
            .distinctBy { it.id }
            .filter { item ->
                val matchesGenre = activeGenre == "All" || activeGenre in item.genres
                val matchesQuery = query.isBlank() || item.title.contains(query, ignoreCase = true)
                matchesGenre && matchesQuery
            }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MythosColors.Void)
            .statusBarsPadding()
            .padding(top = 12.dp),
    ) {
        Text(
            text = "Discover",
            style = MaterialTheme.typography.displaySmall,
            modifier = Modifier.padding(horizontal = tokens.screenEdgePadding),
        )
        Spacer(Modifier.height(14.dp))

        // Borderless translucent search pill
        GlassSurface(
            shape = RoundedCornerShape(50),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = tokens.screenEdgePadding),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 13.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(Icons.Rounded.Search, contentDescription = null, tint = MythosColors.TextMuted)
                Box(modifier = Modifier.weight(1f)) {
                    if (query.isEmpty()) {
                        Text("Search titles, genres, or local files", color = MythosColors.TextMuted, style = MaterialTheme.typography.bodyMedium)
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = MythosColors.TextPrimary),
                        cursorBrush = SolidColor(tokens.accent),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        Spacer(Modifier.height(14.dp))
        LazyRow(
            contentPadding = PaddingValues(horizontal = tokens.screenEdgePadding),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(genres) { genre ->
                val selected = genre == activeGenre
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(if (selected) tokens.accent else Color.White.copy(alpha = 0.07f))
                        .clickable { activeGenre = genre }
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    Text(
                        text = genre,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (selected) Color.White else MythosColors.TextSecondary,
                    )
                }
            }
        }

        Spacer(Modifier.height(18.dp))
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 112.dp),
            contentPadding = PaddingValues(horizontal = tokens.screenEdgePadding, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            items(filtered, key = { it.id }) { item ->
                Column(modifier = Modifier.clickable { onOpenDetails(item.id) }) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(2f / 3f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(MythosColors.Mist),
                    ) {
                        Text(
                            text = item.title,
                            style = MaterialTheme.typography.labelMedium,
                            color = MythosColors.TextSecondary,
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(10.dp),
                            maxLines = 2,
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "${item.year}  ·  ${"%.1f".format(item.rating)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MythosColors.TextMuted,
                    )
                }
            }
        }
    }
}
