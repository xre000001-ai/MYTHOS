package app.mythos.ui.home

import androidx.compose.animation.animateColorAsState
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
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.mythos.core.designsystem.components.HairlineProgressBar
import app.mythos.core.designsystem.components.HeroAtmosphericScrim
import app.mythos.core.designsystem.surface.GlassSurface
import app.mythos.core.designsystem.theme.LocalMythosTokens
import app.mythos.core.designsystem.theme.MythosColors
import app.mythos.core.model.CatalogRail
import app.mythos.core.model.HeroStyle
import app.mythos.core.model.MediaItem
import app.mythos.core.model.RailStyle
import app.mythos.core.preferences.MythosAppPreferences
import coil3.compose.AsyncImage

/**
 * MYTHOS Home Screen — zero-box, full-bleed OLED cinematic canvas.
 * No bordered cards, no opaque containers: artwork flows directly into #060608 void.
 */
@Composable
fun HomeScreen(
    prefs: MythosAppPreferences,
    onOpenDetails: (String) -> Unit,
    onPlay: (String) -> Unit,
) {
    val heroes = ShowcaseCatalog.heroes
    val pagerState = rememberPagerState(pageCount = { heroes.size })
    val activeHero = heroes[pagerState.currentPage]
    val tokens = LocalMythosTokens.current

    val ambientColor by animateColorAsState(
        targetValue = runCatching {
            Color(android.graphics.Color.parseColor(activeHero.dominantHex))
        }.getOrDefault(tokens.accent),
        label = "heroAmbient",
    )

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MythosColors.Void),
        contentPadding = PaddingValues(bottom = 112.dp),
    ) {
        item(key = "hero") {
            val isRounded = prefs.heroStyle == HeroStyle.ROUNDED_CARD
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(560.dp)
                    .then(
                        if (isRounded) {
                            Modifier
                                .statusBarsPadding()
                                .padding(horizontal = 16.dp, vertical = 10.dp)
                                .clip(RoundedCornerShape(24.dp))
                        } else {
                            Modifier
                        },
                    ),
            ) {
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxSize(),
                ) { index ->
                    val item = heroes[index]
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.linearGradient(
                                    listOf(
                                        ambientColor.copy(alpha = 0.5f),
                                        MythosColors.Abyss,
                                        MythosColors.Void,
                                    ),
                                ),
                            ),
                    ) {
                        if (item.backdropUrl != null) {
                            AsyncImage(
                                model = item.backdropUrl,
                                contentDescription = item.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                }

                HeroAtmosphericScrim(ambientTint = ambientColor)

                // Floating minimal brand mark
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "MYTHOS",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Black,
                            letterSpacing = 4.5.sp,
                        ),
                        color = MythosColors.TextPrimary,
                    )
                    Text(
                        text = activeHero.hdrTags.joinToString(" · ").ifEmpty { "CINEMA" },
                        style = MaterialTheme.typography.labelSmall,
                        color = MythosColors.TextSecondary,
                    )
                }

                // Bottom hero typography & frameless action bar
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .padding(horizontal = 22.dp, vertical = 22.dp),
                ) {
                    Text(
                        text = activeHero.genres.joinToString("  •  ").uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.accent.copy(alpha = 0.92f),
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = activeHero.title,
                        style = MaterialTheme.typography.displaySmall,
                        maxLines = 2,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = activeHero.tagline.ifBlank { activeHero.overview },
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(18.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(Color.White)
                                .clickable { onPlay(activeHero.id) }
                                .padding(horizontal = 24.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = "Play",
                                tint = MythosColors.Void,
                                modifier = Modifier.size(20.dp),
                            )
                            Text(
                                text = "Play",
                                style = MaterialTheme.typography.titleMedium,
                                color = MythosColors.Void,
                            )
                        }

                        GlassSurface(
                            shape = RoundedCornerShape(50),
                            modifier = Modifier.clickable { onOpenDetails(activeHero.id) },
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 20.dp, vertical = 11.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Info,
                                    contentDescription = "Details",
                                    tint = MythosColors.TextPrimary,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    text = "Details",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MythosColors.TextPrimary,
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        repeat(heroes.size) { i ->
                            val selected = i == pagerState.currentPage
                            Box(
                                modifier = Modifier
                                    .height(2.5.dp)
                                    .width(if (selected) 24.dp else 8.dp)
                                    .clip(CircleShape)
                                    .background(if (selected) tokens.accent else Color.White.copy(alpha = 0.25f)),
                            )
                        }
                    }
                }
            }
        }

        items(ShowcaseCatalog.rails, key = { it.id }) { rail ->
            Spacer(Modifier.height(26.dp))
            CatalogRailSection(
                rail = rail,
                showAccentUnderline = prefs.catalogAccentUnderline,
                cwShowTitle = prefs.cwShowTitle,
                cwShowBadge = prefs.cwShowBadge,
                onItemClick = onOpenDetails,
            )
        }
    }
}

@Composable
private fun CatalogRailSection(
    rail: CatalogRail,
    showAccentUnderline: Boolean,
    cwShowTitle: Boolean,
    cwShowBadge: Boolean,
    onItemClick: (String) -> Unit,
) {
    val tokens = LocalMythosTokens.current
    Column(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(horizontal = tokens.screenEdgePadding)) {
            Text(
                text = rail.title,
                style = MaterialTheme.typography.headlineSmall,
            )
            if (showAccentUnderline) {
                Spacer(Modifier.height(5.dp))
                Box(
                    modifier = Modifier
                        .width(34.dp)
                        .height(2.5.dp)
                        .clip(CircleShape)
                        .background(tokens.accent),
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        LazyRow(
            contentPadding = PaddingValues(horizontal = tokens.screenEdgePadding),
            horizontalArrangement = Arrangement.spacedBy(tokens.railItemGap),
        ) {
            items(rail.items, key = { "${rail.id}_${it.id}" }) { item ->
                if (rail.style == RailStyle.CONTINUE_WATCHING) {
                    ContinueWatchingTile(
                        item = item,
                        showTitle = cwShowTitle,
                        showBadge = cwShowBadge,
                        onClick = { onItemClick(item.id) },
                    )
                } else {
                    BorderlessPosterTile(
                        item = item,
                        onClick = { onItemClick(item.id) },
                    )
                }
            }
        }
    }
}

@Composable
private fun ContinueWatchingTile(
    item: MediaItem,
    showTitle: Boolean,
    showBadge: Boolean,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .width(248.dp)
            .clickable(onClick = onClick),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(10.dp))
                .background(MythosColors.Mist),
        ) {
            if (item.backdropUrl != null) {
                AsyncImage(
                    model = item.backdropUrl,
                    contentDescription = item.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            if (showBadge) {
                val badge = item.nextUpLabel ?: "${(item.resumeProgress * 100).toInt()}%"
                GlassSurface(
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp),
                ) {
                    Text(
                        text = badge,
                        style = MaterialTheme.typography.labelSmall,
                        color = MythosColors.TextPrimary,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                    )
                }
            }
            HairlineProgressBar(
                progress = item.resumeProgress,
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
        if (showTitle) {
            Spacer(Modifier.height(7.dp))
            Text(
                text = item.title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun BorderlessPosterTile(
    item: MediaItem,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .width(126.dp)
            .aspectRatio(2f / 3f)
            .clip(RoundedCornerShape(10.dp))
            .background(
                Brush.verticalGradient(
                    listOf(MythosColors.Mist, MythosColors.Abyss),
                ),
            )
            .clickable(onClick = onClick),
    ) {
        if (item.posterUrl != null) {
            AsyncImage(
                model = item.posterUrl,
                contentDescription = item.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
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
    }
}
