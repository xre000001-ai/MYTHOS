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
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
    floating: Boolean = true,
    cornerRadiusDp: Int = 36,
    blurRadiusDp: Int = 24,
    tintOpacity: Float = 0.90f,
    edgeHighlight: Boolean = true,
    glowEnabled: Boolean = false,
    liquidGlass: Boolean = true,
) {
    val accent = LocalMythosTokens.current.accent
    val compact = destinations.size > 5
    val clampedBlur = blurRadiusDp.coerceIn(0, 36)
    val frostFactor = clampedBlur / 36f
    val dockShape = if (floating) RoundedCornerShape(cornerRadiusDp.coerceIn(0, 40).dp) else RoundedCornerShape(0.dp)
    val effectiveAlpha = if (liquidGlass) {
        (tintOpacity.coerceIn(0.30f, 0.96f) * (1f - 0.14f * frostFactor)).coerceIn(0.30f, 0.96f)
    } else {
        0.96f
    }
    val dockBrush = if (liquidGlass) {
        Brush.verticalGradient(
            listOf(
                Color(0xFF20202C).copy(alpha = (effectiveAlpha + 0.08f * frostFactor).coerceAtMost(0.98f)),
                Color(0xFF0E0E14).copy(alpha = effectiveAlpha),
            ),
        )
    } else {
        Brush.verticalGradient(
            listOf(Color(0xFF0E0E13).copy(alpha = effectiveAlpha), Color(0xFF0E0E13).copy(alpha = effectiveAlpha)),
        )
    }
    val borderBrush = when {
        glowEnabled -> Brush.verticalGradient(
            listOf(
                accent.copy(alpha = 0.72f),
                Color.White.copy(alpha = if (edgeHighlight) 0.28f else 0.10f),
                accent.copy(alpha = 0.45f),
            ),
        )
        edgeHighlight -> Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = 0.26f + 0.14f * frostFactor),
                Color.White.copy(alpha = 0.08f),
            ),
        )
        else -> Brush.verticalGradient(
            listOf(Color.White.copy(alpha = 0.04f), Color.White.copy(alpha = 0.02f)),
        )
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (floating) {
                    Modifier.padding(horizontal = if (compact) 10.dp else 18.dp, vertical = 12.dp)
                } else {
                    Modifier
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = (if (floating) Modifier.widthIn(max = 500.dp) else Modifier.fillMaxWidth())
                .then(
                    if (floating && (glowEnabled || clampedBlur > 0)) {
                        Modifier.shadow(
                            elevation = if (glowEnabled) 18.dp else (4 + (frostFactor * 10)).dp,
                            shape = dockShape,
                            ambientColor = if (glowEnabled) accent else Color.Black,
                            spotColor = if (glowEnabled) accent else Color.Black,
                        )
                    } else {
                        Modifier
                    },
                )
                .clip(dockShape)
                .background(dockBrush)
                .border(if (glowEnabled) 1.25.dp else if (edgeHighlight) 0.9.dp else 0.5.dp, borderBrush, dockShape),
        ) {
            Row(
                modifier = (if (floating) Modifier else Modifier.fillMaxWidth())
                    .padding(horizontal = if (compact) 6.dp else 10.dp, vertical = 6.dp),
                horizontalArrangement = if (floating) {
                    Arrangement.spacedBy(if (compact) 2.dp else 4.dp)
                } else {
                    Arrangement.SpaceEvenly
                },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                destinations.forEach { dest ->
                    val selected = dest.route == currentRoute
                    val iconTint by animateColorAsState(
                        targetValue = if (selected) MythosColors.TextPrimary else MythosColors.TextMuted,
                        label = "dockTint",
                    )
                    val indicatorWidth by animateDpAsState(
                        targetValue = if (selected) 16.dp else 0.dp,
                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                        label = "dockIndicator",
                    )
                    val interaction = remember { MutableInteractionSource() }

                    Column(
                        modifier = Modifier
                            .sizeIn(minWidth = 48.dp, minHeight = 46.dp)
                            .clip(RoundedCornerShape(24.dp))
                            .clickable(
                                interactionSource = interaction,
                                indication = ripple(bounded = true, color = Color.White.copy(alpha = 0.16f)),
                                role = Role.Tab,
                                onClick = { onSelect(dest.route) },
                            )
                            .padding(horizontal = if (compact) 11.dp else 15.dp, vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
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
    val tokens = LocalMythosTokens.current
    val accent = tokens.accent
    val compactVertical = LocalMythosLayout.current.isShortLandscape

    Row(modifier = modifier.fillMaxHeight()) {
        Column(
            modifier = Modifier
                .width(if (compactVertical) 70.dp else 80.dp)
                .fillMaxHeight()
                .background(tokens.surfaceColor.copy(alpha = 0.94f))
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

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .sizeIn(minHeight = 48.dp)
                            .padding(horizontal = 4.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(
                                interactionSource = interaction,
                                indication = ripple(bounded = true, color = Color.White.copy(alpha = 0.14f)),
                                role = Role.Tab,
                                onClick = { onSelect(dest.route) },
                            )
                            .padding(vertical = if (compactVertical) 6.dp else 9.dp),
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
