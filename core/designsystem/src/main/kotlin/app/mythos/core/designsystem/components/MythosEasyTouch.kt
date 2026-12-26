package app.mythos.core.designsystem.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * iOS AssistiveTouch–style floating navigation handle.
 *
 * Modelled on the real system control rather than on app theming, so the palette is hard-coded:
 *
 * - 52dp translucent graphite ball with a white ring and centre dot, flush against the edge.
 * - Idle opacity: after ~3s without use the ball fades to 40% and slides into the edge
 *   (iOS "Idle Opacity" default is 40%, adjustable 15–100% in Settings).
 * - Tap opens a dark translucent panel of icon tiles (glyph + caption), max 8 like iOS.
 * - Tap outside the panel closes it; a second tap on the ball closes it too.
 * - Long-press jumps to the app's real Search tab with the keypad up.
 * - Drag moves the ball vertically and flips it to the opposite edge on a horizontal drag.
 */
@Composable
fun MythosEasyTouch(
    destinations: List<DockDestination>,
    currentRoute: String,
    onSelect: (String) -> Unit,
    extraDestinations: List<DockDestination> = emptyList(),
    addableDestinations: List<DockDestination> = emptyList(),
    onToggleExtra: (DockDestination) -> Unit = {},
    onOpenSearch: () -> Unit = {},
    openPanelTick: Int = 0,
    showHandle: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current

    val ballSize = 52.dp
    val tileWidth = 74.dp
    val panelWidth = tileWidth * 3 + 12.dp

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val ballPx = with(density) { ballSize.toPx() }
        val edgePx = with(density) { 1.dp.toPx() }
        val panelWidthPx = with(density) { panelWidth.toPx() }
        val maxWidthPx = constraints.maxWidth.toFloat()
        val maxHeightPx = constraints.maxHeight.toFloat()

        // The ball is freely draggable on both axes; it only settles back onto an edge, never the middle.
        var offsetX by remember { mutableFloatStateOf((maxWidthPx - ballPx - edgePx).coerceAtLeast(edgePx)) }
        var offsetY by remember { mutableFloatStateOf(maxHeightPx * 0.6f) }
        val scope = rememberCoroutineScope()
        var open by remember { mutableStateOf(false) }
        var editing by remember { mutableStateOf(false) }
        var idleTick by remember { mutableIntStateOf(0) }
        var idle by remember { mutableStateOf(false) }

        fun clampX(value: Float): Float =
            value.coerceIn(edgePx, (maxWidthPx - ballPx - edgePx).coerceAtLeast(edgePx))

        fun clampY(value: Float): Float =
            value.coerceIn(edgePx, (maxHeightPx - ballPx - edgePx).coerceAtLeast(edgePx))

        /** Nearest edge the ball will settle on when the finger lifts. */
        fun restingX(forX: Float): Float {
            val centre = forX + ballPx / 2f
            return if (centre >= maxWidthPx / 2f) (maxWidthPx - ballPx - edgePx).coerceAtLeast(edgePx) else edgePx
        }

        fun close(remember: Boolean = true) {
            open = false
            editing = false
            if (remember) idleTick++
        }

        offsetY = clampY(offsetY)
        offsetX = clampX(offsetX)

        // The pill dock's centre orb can pop the same panel without a second floating handle.
        LaunchedEffect(openPanelTick) {
            if (openPanelTick > 0) {
                idleTick++
                editing = false
                open = true
            }
        }

        // iOS idle opacity: dim + tuck after a few idle seconds, snap back on any touch.
        LaunchedEffect(idleTick, open) {
            if (open) {
                idle = false
            } else {
                idle = false
                delay(3000L)
                idle = true
            }
        }

        val tuck by animateFloatAsState(
            targetValue = if (idle) 1f else 0f,
            animationSpec = spring(stiffness = Spring.StiffnessLow),
            label = "easyTouchTuck",
        )
        val ballAlpha by animateFloatAsState(
            targetValue = if (idle) 0.55f else 1f,
            animationSpec = spring(stiffness = Spring.StiffnessLow),
            label = "easyTouchIdleAlpha",
        )
        val openness by animateFloatAsState(
            targetValue = if (open) 1f else 0f,
            animationSpec = spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMedium),
            label = "easyTouchOpen",
        )

        // Idle tuck follows whichever edge the ball is currently resting against.
        val onRightEdge = offsetX + ballPx / 2f >= maxWidthPx / 2f
        val tuckShift = tuck * ballPx * 0.45f * (if (onRightEdge) 1f else -1f)
        val ballX = offsetX + tuckShift

        val items = remember(destinations, extraDestinations) {
            (destinations + extraDestinations).distinctBy { it.route }
        }
        val gridItems = if (editing) addableDestinations else items

        if (open) {
            // Invisible catcher: iOS closes the menu on any tap outside it.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) { detectTapGestures { close() } },
            )

            val panelHeightPx = with(density) { 320.dp.toPx() }
            val dockClearancePx = with(density) { 112.dp.toPx() }
            val panelY = if (showHandle) {
                (offsetY + ballPx / 2f - panelHeightPx / 2f)
                    .coerceIn(edgePx, (maxHeightPx - panelHeightPx - edgePx).coerceAtLeast(edgePx))
            } else {
                // Opens straight above the dock's centre orb.
                (maxHeightPx - panelHeightPx - dockClearancePx).coerceAtLeast(edgePx)
            }
            val panelX = when {
                !showHandle -> ((maxWidthPx - panelWidthPx) / 2f).coerceAtLeast(edgePx)
                onRightEdge -> maxWidthPx - panelWidthPx - edgePx
                else -> edgePx
            }

            Column(
                modifier = Modifier
                    .offset { IntOffset(panelX.roundToInt(), panelY.roundToInt()) }
                    .alpha(openness)
                    .scale(0.88f + 0.12f * openness)
                    .width(panelWidth)
                    .shadow(26.dp, RoundedCornerShape(30.dp))
                    .clip(RoundedCornerShape(30.dp))
                    .background(IosPanel)
                    .background(IosPanelScrim)
                    .border(0.5.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(30.dp))
                    .heightIn(max = 320.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 6.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                gridItems.chunked(3).forEach { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        rowItems.forEach { destination ->
                            IosTile(
                                destination = destination,
                                current = destination.route == currentRoute,
                                width = tileWidth,
                                badge = when {
                                    !editing -> null
                                    extraDestinations.any { it.route == destination.route } -> "✕"
                                    else -> "+"
                                },
                                onClick = {
                                    idleTick++
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    if (editing) {
                                        onToggleExtra(destination)
                                    } else {
                                        close(remember = false)
                                        onSelect(destination.route)
                                    }
                                },
                            )
                        }
                    }
                }

                if (editing || addableDestinations.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Box(
                        modifier = Modifier
                            .height(1.dp)
                            .fillMaxWidth(0.82f)
                            .background(Color.White.copy(alpha = 0.08f)),
                    )
                    IosPanelAction(
                        label = if (editing) "Done" else "+ Add shortcut",
                        onClick = {
                            idleTick++
                            editing = !editing
                        },
                    )
                }
            }
        }

        // The ball (skipped when the dock's centre orb is the trigger instead).
        if (showHandle) Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .offset { IntOffset(ballX.roundToInt(), offsetY.roundToInt()) }
                .alpha(ballAlpha)
                .size(ballSize)
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = {
                            idleTick++
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            editing = false
                            open = !open
                        },
                        onLongPress = {
                            idleTick++
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            close(remember = false)
                            onOpenSearch()
                        },
                    )
                }
                .pointerInput(maxWidthPx, maxHeightPx) {
                    detectDragGestures(
                        onDragStart = {
                            close()
                        },
                        onDragEnd = {
                            // Free drag anywhere, but the middle is not a resting place: glide back
                            // to the nearest edge when the finger lifts.
                            val target = restingX(offsetX)
                            if (kotlin.math.abs(target - offsetX) > 1f) {
                                scope.launch {
                                    animate(
                                        initialValue = offsetX,
                                        targetValue = target,
                                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                    ) { value, _ -> offsetX = clampX(value) }
                                }
                            }
                        },
                    ) { change, dragAmount ->
                        change.consume()
                        offsetX = clampX(offsetX + dragAmount.x)
                        offsetY = clampY(offsetY + dragAmount.y)
                    }
                },
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(ballSize)
                    .shadow(12.dp, CircleShape)
                    .clip(CircleShape)
                    .background(Color.Black)
                    // Layered orb: dark rim melting inwards through concentric rings to a white core.
                    // Three layers only: a soft graphite body (no pure black), one white ring and a
                    // white core. Reads instantly at 52dp and stays visible when half tucked away.
                    .drawBehind {
                        val radius = size.minDimension / 2f
                        val centre = Offset(size.width / 2f, size.height / 2f)
                        drawCircle(
                            brush = Brush.radialGradient(
                                0.00f to Color(0xFF484A50),
                                0.60f to Color(0xFF2E3035),
                                1.00f to Color(0xFF1A1B1E),
                                center = centre,
                                radius = radius,
                            ),
                            radius = radius,
                            center = centre,
                        )
                        drawCircle(
                            color = Color.White.copy(alpha = 0.94f),
                            radius = radius * 0.62f,
                            center = centre,
                            style = Stroke(width = radius * 0.13f),
                        )
                        drawCircle(
                            color = Color.White.copy(alpha = 0.96f),
                            radius = radius * 0.19f,
                            center = centre,
                        )
                    }
                    .border(0.5.dp, Color.White.copy(alpha = if (idle) 0.42f else 0.18f), CircleShape),
            ) {}
        }
    }
}

/** iOS system surfaces — hard-coded on purpose so the control never inherits app theming. */
private val IosPanel = Color(0xE61C1C1E)
private val IosPanelScrim = Color(0x0AFFFFFF)
private val IosGlyph = Color(0xFFFFFFFF)
private val IosCaption = Color(0xD9FFFFFF)
private val IosCurrentTile = Color(0x1FFFFFFF)
private val IosSystemBlue = Color(0xFF0A84FF)

@Composable
private fun IosTile(
    destination: DockDestination,
    current: Boolean,
    width: Dp,
    badge: String?,
    onClick: () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(width)
            .clip(RoundedCornerShape(16.dp))
            .background(if (current) IosCurrentTile else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(vertical = 9.dp, horizontal = 2.dp),
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(32.dp)) {
            Icon(
                imageVector = destination.icon,
                contentDescription = destination.label,
                tint = IosGlyph,
                modifier = Modifier.size(25.dp),
            )
            if (badge != null) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = 4.dp, y = (-3).dp)
                        .size(16.dp)
                        .clip(CircleShape)
                        .background(if (badge == "✕") Color(0xFF8E8E93) else IosSystemBlue),
                ) {
                    Text(
                        text = badge,
                        color = Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = destination.label,
            color = IosCaption,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun IosPanelAction(label: String, onClick: () -> Unit) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
    ) {
        Text(
            text = label,
            color = IosSystemBlue,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Medium,
        )
    }
}
