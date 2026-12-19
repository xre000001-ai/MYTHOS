package app.mythos.core.designsystem.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.mythos.core.designsystem.surface.GlassSurface
import app.mythos.core.designsystem.theme.LocalMythosLayout
import app.mythos.core.designsystem.theme.LocalMythosTokens
import app.mythos.core.designsystem.theme.MythosColors

data class DockDestination(
    val route: String,
    val label: String,
    val icon: ImageVector,
    val badgeDot: Boolean = false,
)

/**
 * Floating translucent pill navigation dock for phone & medium portrait widths.
 * Clamped to a tasteful max width so it never stretches across wider displays.
 */
@Composable
fun FloatingNavDock(
    destinations: List<DockDestination>,
    currentRoute: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = LocalMythosTokens.current.accent
    val compact = destinations.size > 5

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = if (compact) 10.dp else 18.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        GlassSurface(
            shape = RoundedCornerShape(36.dp),
            tint = Color(0xFF0E0E13),
            modifier = Modifier
                .widthIn(max = 500.dp)
                .border(
                    0.75.dp,
                    Brush.horizontalGradient(
                        listOf(
                            Color.White.copy(alpha = 0.06f),
                            Color.White.copy(alpha = 0.24f),
                            Color.White.copy(alpha = 0.06f),
                        ),
                    ),
                    RoundedCornerShape(36.dp),
                ),
        ) {
            Row(
                modifier = Modifier
                    .padding(horizontal = if (compact) 6.dp else 12.dp, vertical = 7.dp),
                horizontalArrangement = Arrangement.spacedBy(if (compact) 2.dp else 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                destinations.forEach { dest ->
                    val selected = dest.route == currentRoute
                    val iconTint by animateColorAsState(
                        targetValue = if (selected) MythosColors.TextPrimary else MythosColors.TextMuted,
                        label = "dockTint",
                    )
                    val pillBg by animateColorAsState(
                        targetValue = if (selected) accent.copy(alpha = 0.16f) else Color.Transparent,
                        label = "dockBg",
                    )
                    val indicatorWidth by animateDpAsState(
                        targetValue = if (selected) 16.dp else 0.dp,
                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                        label = "dockIndicator",
                    )
                    val interaction = remember { MutableInteractionSource() }

                    Column(
                        modifier = Modifier
                            .clip(RoundedCornerShape(24.dp))
                            .background(pillBg)
                            .clickable(
                                interactionSource = interaction,
                                indication = null,
                                onClick = { onSelect(dest.route) },
                            )
                            .padding(horizontal = if (compact) 9.dp else 13.dp, vertical = 5.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Box {
                            Icon(
                                imageVector = dest.icon,
                                contentDescription = dest.label,
                                tint = iconTint,
                                modifier = Modifier.size(22.dp),
                            )
                            if (dest.badgeDot) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .align(Alignment.TopEnd)
                                        .clip(CircleShape)
                                        .background(MythosColors.LivePulse),
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .height(2.5.dp)
                                .width(indicatorWidth)
                                .clip(CircleShape)
                                .background(accent),
                        )
                    }
                }
            }
        }
    }
}

/**
 * Sleek Netflix TV / Tablet vertical obsidian navigation rail used automatically
 * when rotated tablet or expanded viewport width is >= 840dp — freeing 100% of
 * vertical cinema real estate for hero billboards and poster rows.
 */
@Composable
fun MythosSideRail(
    destinations: List<DockDestination>,
    currentRoute: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = LocalMythosTokens.current.accent
    val compactVertical = LocalMythosLayout.current.isShortLandscape

    Row(modifier = modifier.fillMaxHeight()) {
        Column(
            modifier = Modifier
                .width(if (compactVertical) 70.dp else 80.dp)
                .fillMaxHeight()
                .background(Color(0xF007070A))
                .verticalScroll(rememberScrollState())
                .padding(vertical = if (compactVertical) 10.dp else 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = if (compactVertical) Arrangement.spacedBy(4.dp) else Arrangement.SpaceBetween,
        ) {
            MythosMonogram(size = if (compactVertical) 28.dp else 34.dp)
            if (compactVertical) Spacer(Modifier.height(4.dp))

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(if (compactVertical) 1.dp else 6.dp),
            ) {
                destinations.forEach { dest ->
                    val selected = dest.route == currentRoute
                    val tint by animateColorAsState(
                        targetValue = if (selected) Color.White else MythosColors.TextMuted,
                        label = "railTint",
                    )
                    val interaction = remember { MutableInteractionSource() }

                    val railBg by animateColorAsState(
                        targetValue = if (selected) accent.copy(alpha = 0.14f) else Color.Transparent,
                        label = "railBg",
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(railBg)
                            .clickable(
                                interactionSource = interaction,
                                indication = null,
                                onClick = { onSelect(dest.route) },
                            )
                            .padding(vertical = if (compactVertical) 5.dp else 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .width(3.dp)
                                .height(if (compactVertical) 20.dp else 26.dp)
                                .clip(RoundedCornerShape(topEnd = 4.dp, bottomEnd = 4.dp))
                                .background(if (selected) accent else Color.Transparent),
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(if (compactVertical) 1.dp else 3.dp),
                        ) {
                            Box {
                                Icon(
                                    imageVector = dest.icon,
                                    contentDescription = dest.label,
                                    tint = tint,
                                    modifier = Modifier.size(if (compactVertical) 20.dp else 23.dp),
                                )
                                if (dest.badgeDot) {
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .align(Alignment.TopEnd)
                                            .clip(CircleShape)
                                            .background(MythosColors.LivePulse),
                                    )
                                }
                            }
                            Text(
                                text = dest.label,
                                fontSize = if (compactVertical) 9.sp else 10.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = tint,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }

            if (!compactVertical) Spacer(Modifier.height(12.dp))
        }
        Box(
            modifier = Modifier
                .width(0.75.dp)
                .fillMaxHeight()
                .background(MythosColors.HairlineSubtle),
        )
    }
}
