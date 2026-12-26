package app.mythos.core.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.Path

/** One destination rendered in the navigation dock (and passed around by the nav host). */
data class DockDestination(
    val route: String,
    val label: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val badgeDot: Boolean = false,
)

/**
 * Floating pill dock — the reference layout (Trackza-style):
 *
 * A single 64dp-tall black row that is **cut into two pills** with a 52dp gap in the middle. A 64dp
 * glossy azure orb sits in that gap, raised 17dp above the pill so roughly a third of it pokes out.
 * Each pill holds two destinations (20dp icon over a 9sp caption, pure white when active).
 *
 * Tapping the orb fires [onCenterAction] (the nav host routes it to the Addons screen).
 *
 * [transparent] renders the pills as translucent glass instead of solid black.
 */
@Composable
fun MythosPillDock(
    destinations: List<DockDestination>,
    currentRoute: String,
    onSelect: (String) -> Unit,
    onCenterAction: () -> Unit,
    modifier: Modifier = Modifier,
    transparent: Boolean = false,
) {
    val haptics = LocalHapticFeedback.current

    // Up to five tabs, split either side of the orb (3/2 when Live TV is enabled).
    val shown = destinations.take(5)
    val leftTabs = shown.take((shown.size + 1) / 2)
    val rightTabs = shown.drop(leftTabs.size)

    val pillHeight = 64.dp
    val orbSize = 64.dp
    val orbLift = 17.dp
    val gap = 52.dp
    val sideMargin = 15.dp

    Box(
        modifier = modifier
            .fillMaxWidth()
            // Clamped so the pill never stretches across a tablet or a foldable's inner screen.
            .widthIn(max = 520.dp)
            .padding(horizontal = sideMargin, vertical = 10.dp),
    ) {
        Box(modifier = Modifier.padding(top = orbLift)) {
            Row(modifier = Modifier.fillMaxWidth()) {
                DockPill(
                    modifier = Modifier.weight(1f),
                    height = pillHeight,
                    radiusLeft = true,
                    transparent = transparent,
                    tabs = leftTabs,
                    currentRoute = currentRoute,
                    onSelect = onSelect,
                )
                Spacer(modifier = Modifier.width(gap))
                DockPill(
                    modifier = Modifier.weight(1f),
                    height = pillHeight,
                    radiusLeft = false,
                    transparent = transparent,
                    tabs = rightTabs,
                    currentRoute = currentRoute,
                    onSelect = onSelect,
                )
            }
        }

        // Raised centre orb, drawn over the gap.
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .offset(y = (-11).dp) // ring padding 11dp − orbLift 17dp → ball sits 17dp above the pill
                .size(orbSize + 22.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    enabled = true,
                    onClickLabel = "Open addons",
                    role = Role.Button,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        onCenterAction()
                    },
                )
                .drawBehind { drawDockOrb(orbSize.toPx()) },
        )
    }
}

@Composable
private fun DockPill(
    modifier: Modifier,
    height: Dp,
    radiusLeft: Boolean,
    transparent: Boolean,
    tabs: List<DockDestination>,
    currentRoute: String,
    onSelect: (String) -> Unit,
) {
    val shape = if (radiusLeft) {
        RoundedCornerShape(topStart = 999.dp, bottomStart = 999.dp, topEnd = 15.dp, bottomEnd = 15.dp)
    } else {
        RoundedCornerShape(topStart = 15.dp, bottomStart = 15.dp, topEnd = 999.dp, bottomEnd = 999.dp)
    }
    Row(
        modifier = modifier
            .height(height)
            .shadow(elevation = if (transparent) 8.dp else 14.dp, shape = shape, clip = false)
            .clip(shape)
            .background(if (transparent) Color.Black.copy(alpha = 0.42f) else Color.Black)
            .then(
                if (transparent) {
                    Modifier.border(0.7.dp, Color.White.copy(alpha = 0.16f), shape)
                } else {
                    Modifier
                },
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceEvenly,
    ) {
        tabs.forEach { destination ->
            PillTab(
                destination = destination,
                selected = destination.route == currentRoute,
                onClick = { onSelect(destination.route) },
            )
        }
    }
}

@Composable
private fun PillTab(
    destination: DockDestination,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val tint = if (selected) Color.White else Color.White.copy(alpha = 0.62f)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier
            .clip(RoundedCornerShape(18.dp))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Tab,
            ) {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                onClick()
            }
            .padding(horizontal = 10.dp, vertical = 5.dp),
    ) {
        Icon(
            imageVector = destination.icon,
            contentDescription = destination.label,
            tint = tint,
            modifier = Modifier.size(20.dp),
        )
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = destination.label,
            color = tint,
            fontSize = 9.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

/**
 * The reference orb: azure glass with a white 2.5dp rim, a satin swirl highlight sweeping from the
 * upper centre to the lower left, a navy crescent on the right and a soft drop shadow.
 */
private fun DrawScope.drawDockOrb(ballSize: Float) {
    val center = Offset(size.width / 2f, size.height / 2f)
    val r = ballSize / 2f

    // Drop shadow under the whole orb.
    drawCircle(
        brush = Brush.radialGradient(
            0.72f to Color.Black.copy(alpha = 0.55f),
            1.00f to Color.Transparent,
            center = center + Offset(0f, r * 0.22f),
            radius = r * 1.30f,
        ),
        radius = r * 1.30f,
        center = center + Offset(0f, r * 0.22f),
    )

    // White rim + faint outer glow ring.
    drawCircle(
        color = Color.White.copy(alpha = 0.14f),
        radius = r + 6.dp.toPx(),
        center = center,
    )
    drawCircle(
        color = Color.White.copy(alpha = 0.92f),
        radius = r + 1.25.dp.toPx(),
        center = center,
    )

    val ballPath = Path().apply {
        addOval(
            androidx.compose.ui.geometry.Rect(
                left = center.x - r,
                top = center.y - r,
                right = center.x + r,
                bottom = center.y + r,
            ),
        )
    }
    clipPath(ballPath) {
        // Base sphere.
        drawCircle(
            brush = Brush.radialGradient(
                0.00f to Color(0xFF7CC2FF),
                0.22f to Color(0xFF3BA0FC),
                0.44f to Color(0xFF0F86F9),
                0.62f to Color(0xFF0A63D8),
                0.85f to Color(0xFF05307F),
                1.00f to Color(0xFF01102E),
                center = Offset(center.x - r * 0.36f, center.y - r * 0.60f),
                radius = r * 1.55f,
            ),
            radius = r * 1.55f,
            center = center,
        )
        // Satin swirl: bright ellipse sweeping down-left.
        rotate(degrees = 16f, pivot = center) {
            drawOval(
                brush = Brush.radialGradient(
                    0.00f to Color.White.copy(alpha = 0.95f),
                    0.46f to Color(0xFFBEE6FF).copy(alpha = 0.45f),
                    0.74f to Color.Transparent,
                    center = Offset(center.x - r * 0.10f, center.y + r * 0.30f),
                    radius = r * 0.95f,
                ),
                topLeft = Offset(center.x - r * 0.42f, center.y + r * 0.06f),
                size = Size(r * 0.84f, r * 1.24f),
            )
        }
        // Small specular dot, upper left.
        drawCircle(
            brush = Brush.radialGradient(
                0.00f to Color.White.copy(alpha = 0.85f),
                1.00f to Color.Transparent,
                center = Offset(center.x - r * 0.45f, center.y - r * 0.55f),
                radius = r * 0.42f,
            ),
            radius = r * 0.42f,
            center = Offset(center.x - r * 0.45f, center.y - r * 0.55f),
        )
        // Navy crescent, lower right.
        drawCircle(
            brush = Brush.radialGradient(
                0.00f to Color(0xFF020A2C).copy(alpha = 0.90f),
                1.00f to Color.Transparent,
                center = Offset(center.x + r * 0.80f, center.y + r * 0.30f),
                radius = r * 0.95f,
            ),
            radius = r * 0.95f,
            center = Offset(center.x + r * 0.80f, center.y + r * 0.30f),
        )
        // Inner shading: bottom depth + top-left sheen.
        drawCircle(
            brush = Brush.radialGradient(
                0.00f to Color.Transparent,
                0.70f to Color.Transparent,
                1.00f to Color(0xFF000C2C).copy(alpha = 0.55f),
                center = center,
                radius = r,
            ),
            radius = r,
            center = center,
            style = Stroke(width = r * 0.30f),
        )
    }
}
