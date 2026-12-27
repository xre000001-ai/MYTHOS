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
import androidx.compose.foundation.layout.requiredSize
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
import androidx.compose.ui.graphics.lerp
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

/**
 * The orb's colourway. The drawing is built from one base colour: the highlight is that colour
 * mixed towards white, the depth towards black, so a tone is a single value and the orb still
 * looks like a lit sphere rather than a flat disc.
 */
data class DockOrbTone(
    val label: String,
    val base: Long,
    /**
     * The six-stop ramp and the swirl tint, when a tone has to match a sphere that was drawn by
     * hand before this existed. Empty means "derive it from [base]": the highlight mixed towards
     * white, the depth towards black.
     */
    val ramp: List<Long> = emptyList(),
) {
    companion object {
        // The shipped blue, stopped for stop, so defaulting to Azure draws the same sphere it drew
        // before the colours were a setting.
        val AZURE = DockOrbTone(
            label = "Azure",
            base = 0xFF0F86F9,
            ramp = listOf(0xFF7CC2FF, 0xFF3BA0FC, 0xFF0F86F9, 0xFF0A63D8, 0xFF05307F, 0xFF01102E, 0xFFBEE6FF),
        )
        val ALL = listOf(
            AZURE,
            DockOrbTone("Violet", 0xFF7C5CFF),
            DockOrbTone("Emerald", 0xFF10B981),
            DockOrbTone("Amber", 0xFFF59E0B),
            DockOrbTone("Rose", 0xFFF43F5E),
            DockOrbTone("Cyan", 0xFF06B6D4),
            DockOrbTone("Graphite", 0xFF64748B),
            DockOrbTone("Mono", 0xFFE2E8F0),
        )

        /** Stored as an index in preferences; anything out of range falls back to the first tone. */
        fun byIndex(index: Int): DockOrbTone = ALL.getOrElse(index) { AZURE }
    }
}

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
 * Tapping the orb fires [onCenterAction] (the nav host opens the AI panel).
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
    // Everything below is tunable from Settings → Layout → Navigation Bar. The defaults are the dock
    // as it always was: nothing moves until someone moves a slider. cornerRadius 32 at a 64dp bar is
    // the semicircular end the bar always had; lowering it squares them off.
    pillHeight: Dp = 64.dp,
    orbSize: Dp = 64.dp,
    orbLift: Dp = 17.dp,
    gap: Dp = 52.dp,
    cornerRadius: Dp = 32.dp,
    /** How much of the available width the bar takes, 0.4f..1f, centred. */
    widthFraction: Float = 1f,
    maxWidth: Dp = 520.dp,
    /** Captions under the icons. Off = a slimmer bar with icons only. */
    labels: Boolean = true,
    orbTone: DockOrbTone = DockOrbTone.AZURE,
) {
    val haptics = LocalHapticFeedback.current

    // Up to five tabs, split either side of the orb (3/2 when Live TV is enabled).
    val shown = destinations.take(5)
    val leftTabs = shown.take((shown.size + 1) / 2)
    val rightTabs = shown.drop(leftTabs.size)

    val sideMargin = 15.dp
    // How far the pills are pushed down to make room for an orb that pokes out above them. A sunken
    // orb (negative lift) needs none of that, and the ball is placed from its own top edge instead.
    val liftPad = orbLift.coerceAtLeast(0.dp)
    val ring = DockRing
    // Tall enough for the pills, or for a large orb that hangs below them — whichever is more. The
    // ring is part of the ball's box, so it is part of the height: without it a 96dp orb was drawn
    // 11dp past the bottom of the dock, over the gesture bar and cut by anything that clips.
    val contentHeight = maxOf(liftPad + pillHeight, liftPad - orbLift + orbSize + ring)
    // The ball is wider than the gap at most settings, so it sits over the pills' inner edges. The
    // tabs are inset by that overlap, or a caption ends up under the orb the moment either is
    // pushed: at orb 78 over a 58 gap that was 10dp on each side.
    val orbOverlap = ((orbSize - gap) / 2).coerceAtLeast(0.dp)

    Box(
        modifier = modifier
            // widthIn FIRST, then fillMaxWidth. The other way round, fillMaxWidth had already
            // fixed the width to the parent's, so widthIn could not shrink it — which is why the
            // bar ran the full width of a phone in landscape and of a tablet.
            .widthIn(max = maxWidth)
            .fillMaxWidth()
            .padding(horizontal = sideMargin, vertical = 10.dp),
        contentAlignment = Alignment.TopCenter,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(widthFraction.coerceIn(0.4f, 1f))
                .height(contentHeight),
        ) {
            Row(modifier = Modifier.fillMaxWidth().padding(top = liftPad)) {
                DockPill(
                    modifier = Modifier.weight(1f),
                    height = pillHeight,
                    radius = cornerRadius,
                    innerInset = orbOverlap,
                    radiusLeft = true,
                    transparent = transparent,
                    tabs = leftTabs,
                    labels = labels,
                    currentRoute = currentRoute,
                    onSelect = onSelect,
                )
                Spacer(modifier = Modifier.width(gap))
                DockPill(
                    modifier = Modifier.weight(1f),
                    height = pillHeight,
                    radius = cornerRadius,
                    innerInset = orbOverlap,
                    radiusLeft = false,
                    transparent = transparent,
                    tabs = rightTabs,
                    labels = labels,
                    currentRoute = currentRoute,
                    onSelect = onSelect,
                )
            }

        // Raised centre orb, drawn over the gap.
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                // The ball's top edge sits `orbLift` above the pills; `ring` is padding around it.
                .offset(y = liftPad - orbLift - ring)
                // requiredSize, not size: a big orb is taller than the bar and must overflow it
                // rather than be squashed into it.
                .requiredSize(orbSize + ring * 2)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    enabled = true,
                    onClickLabel = "Open the assistant",
                    role = Role.Button,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        onCenterAction()
                    },
                )
                .drawBehind { drawDockOrb(orbSize.toPx(), orbTone) },
        )
        }
    }
}

@Composable
private fun DockPill(
    modifier: Modifier,
    height: Dp,
    radius: Dp,
    /** Space kept clear on the side the orb sits, so nothing is drawn under the ball. */
    innerInset: Dp,
    radiusLeft: Boolean,
    transparent: Boolean,
    tabs: List<DockDestination>,
    labels: Boolean,
    currentRoute: String,
    onSelect: (String) -> Unit,
) {
    // Every corner, not just the two beside the orb. Those two sit behind the ball, so a slider
    // that only moved them looked like a slider that did nothing: the visible ends of the bar never
    // changed. The radius is capped at half the bar's height, which is what "fully round" means —
    // so the top of the range is the shipped pill and the bottom of it is a square bar.
    val corner = radius.coerceIn(0.dp, height / 2)
    val shape = RoundedCornerShape(corner, corner, corner, corner)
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
            )
            .then(
                if (radiusLeft) Modifier.padding(end = innerInset) else Modifier.padding(start = innerInset),
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceEvenly,
    ) {
        tabs.forEach { destination ->
            PillTab(
                destination = destination,
                selected = destination.route == currentRoute,
                labels = labels,
                onClick = { onSelect(destination.route) },
            )
        }
    }
}

@Composable
private fun PillTab(
    destination: DockDestination,
    selected: Boolean,
    labels: Boolean,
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
        if (labels) {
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
}

/**
 * The reference orb: azure glass with a white 2.5dp rim, a satin swirl highlight sweeping from the
 * upper centre to the lower left, a navy crescent on the right and a soft drop shadow.
 */
private fun DrawScope.drawDockOrb(ballSize: Float, tone: DockOrbTone) {
    // One base colour, mixed towards white for the highlight and towards black for the depth, so a
    // tone keeps the sphere's shading instead of flattening it into a disc.
    val base = Color(tone.base)
    val ramp = tone.ramp
    fun stopAt(index: Int, derived: Color): Color =
        ramp.getOrNull(index)?.let { Color(it) } ?: derived
    val lit = stopAt(0, lerp(base, Color.White, 0.62f))
    val glow = stopAt(1, lerp(base, Color.White, 0.34f))
    val shade = stopAt(3, lerp(base, Color(0xFF03060F), 0.42f))
    val deep = stopAt(4, lerp(base, Color(0xFF03060F), 0.76f))
    val deepest = stopAt(5, lerp(base, Color(0xFF03060F), 0.94f))
    val swirl = stopAt(6, lerp(base, Color.White, 0.80f))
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
                0.00f to lit,
                0.22f to glow,
                0.44f to base,
                0.62f to shade,
                0.85f to deep,
                1.00f to deepest,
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
                    0.46f to swirl.copy(alpha = 0.45f),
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
                0.00f to deepest.copy(alpha = 0.90f),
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
                1.00f to deepest.copy(alpha = 0.55f),
                center = center,
                radius = r,
            ),
            radius = r,
            center = center,
            style = Stroke(width = r * 0.30f),
        )
    }
}

// ── geometry shared with the screens ─────────────────────────────────────────────────────────────

/** Padding the dock draws above and below itself (vertical = 10dp, both sides). */
private val DockOuterPadding = 10.dp

/** The halo around the orb. Part of its box, so part of the dock's height. */
private val DockRing = 11.dp

/**
 * How tall the dock really is, for screens that have to keep their last row clear of it.
 *
 * The same arithmetic as [MythosPillDock] — the pills with their lift, or the orb hanging below
 * them, whichever is taller — plus the dock's own padding and an allowance for the navigation bar.
 * The defaults come to 125dp, under the 132dp every screen already reserved, so nothing moves until
 * a slider moves it.
 */
fun mythosDockClearance(pillHeight: Dp = 64.dp, orbSize: Dp = 64.dp, orbLift: Dp = 17.dp): Dp {
    val liftPad = orbLift.coerceAtLeast(0.dp)
    val content = maxOf(liftPad + pillHeight, liftPad - orbLift + orbSize + DockRing)
    return content + DockOuterPadding * 2 + 24.dp
}
