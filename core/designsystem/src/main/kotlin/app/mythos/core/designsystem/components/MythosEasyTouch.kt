package app.mythos.core.designsystem.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.mythos.core.designsystem.theme.LocalMythosTokens
import kotlin.math.roundToInt

/** Which surface the bubble is showing. */
private enum class EasyTouchPanel { CLOSED, ACTIONS, SEARCH }

/**
 * Easy-Touch style floating navigation handle.
 *
 * - Drag it up/down, or drag sideways to flip it to the other screen edge; it stays a small circle
 *   hugging the edge so it never covers content.
 * - **Tap** opens the quick-action panel: every bottom-dock destination, the user's own pinned
 *   shortcuts, and an inline editor to add/remove those shortcuts.
 * - **Long-press** opens the same panel already in search mode: the field is focused, the keyboard is
 *   up, and typing filters the actions. A trailing row hands the query to the app's search screen.
 *
 * Purely in-app: no overlay permission required, and the caller decides when it is shown.
 */
@Composable
fun MythosEasyTouch(
    destinations: List<DockDestination>,
    currentRoute: String,
    onSelect: (String) -> Unit,
    extraDestinations: List<DockDestination> = emptyList(),
    addableDestinations: List<DockDestination> = emptyList(),
    onToggleExtra: (DockDestination) -> Unit = {},
    onSearchInApp: (String) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val tokens = LocalMythosTokens.current
    val accent = tokens.accent
    val haptics = LocalHapticFeedback.current
    val keyboard = LocalSoftwareKeyboardController.current

    val bubbleSize = 50.dp
    val panelWidth = 250.dp

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val bubblePx = with(density) { bubbleSize.toPx() }
        val edgePx = with(density) { 6.dp.toPx() }
        val panelWidthPx = with(density) { panelWidth.toPx() }
        val maxWidthPx = constraints.maxWidth.toFloat()
        val maxHeightPx = constraints.maxHeight.toFloat()

        var rightSide by remember { mutableStateOf(true) }
        var offsetY by remember { mutableFloatStateOf(maxHeightPx * 0.55f) }
        var panel by remember { mutableStateOf(EasyTouchPanel.CLOSED) }
        var query by remember { mutableStateOf("") }
        var addingShortcuts by remember { mutableStateOf(false) }
        val focusRequester = remember { FocusRequester() }

        fun clampY(value: Float): Float =
            value.coerceIn(edgePx, (maxHeightPx - bubblePx - edgePx).coerceAtLeast(edgePx))

        fun closePanel() {
            panel = EasyTouchPanel.CLOSED
            query = ""
            addingShortcuts = false
            keyboard?.hide()
        }

        offsetY = clampY(offsetY)
        val bubbleX = if (rightSide) maxWidthPx - bubblePx - edgePx else edgePx

        val bubbleScale by animateFloatAsState(
            targetValue = if (panel == EasyTouchPanel.CLOSED) 1f else 0.86f,
            animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
            label = "easyTouchBubbleScale",
        )

        val allItems = remember(destinations, extraDestinations) {
            (destinations + extraDestinations).distinctBy { it.route }
        }
        val filtered = remember(allItems, query) {
            val q = query.trim()
            if (q.isEmpty()) allItems else allItems.filter { it.label.contains(q, ignoreCase = true) }
        }

        if (panel != EasyTouchPanel.CLOSED) {
            // Dismiss on outside tap; only present while the panel is open.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) { detectTapGestures { closePanel() } },
            )

            val panelHeightPx = with(density) { 420.dp.toPx() }
            val panelY = (offsetY + bubblePx / 2f - panelHeightPx / 2f)
                .coerceIn(edgePx, (maxHeightPx - panelHeightPx - edgePx).coerceAtLeast(edgePx))
            val panelX = if (rightSide) maxWidthPx - panelWidthPx - edgePx else edgePx

            AnimatedVisibility(
                visible = true,
                enter = fadeIn() + scaleIn(initialScale = 0.92f),
                exit = fadeOut() + scaleOut(targetScale = 0.92f),
                modifier = Modifier.offset { IntOffset(panelX.roundToInt(), panelY.roundToInt()) },
            ) {
                Column(
                    modifier = Modifier
                        .width(panelWidth)
                        .shadow(20.dp, RoundedCornerShape(22.dp))
                        .clip(RoundedCornerShape(22.dp))
                        .background(tokens.surfaceColor.copy(alpha = 0.97f))
                        .border(1.dp, accent.copy(alpha = 0.32f), RoundedCornerShape(22.dp))
                        .heightIn(max = 420.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 10.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    if (panel == EasyTouchPanel.SEARCH) {
                        TextField(
                            value = query,
                            onValueChange = { query = it },
                            singleLine = true,
                            placeholder = { Text("Search actions", fontSize = 13.sp) },
                            textStyle = TextStyle(fontSize = 13.sp),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(
                                onSearch = {
                                    val typed = query.trim()
                                    if (typed.isNotEmpty()) {
                                        closePanel()
                                        onSearchInApp(typed)
                                    }
                                },
                            ),
                            colors = TextFieldDefaults.colors(
                                focusedContainerColor = tokens.elevatedColor.copy(alpha = 0.6f),
                                unfocusedContainerColor = tokens.elevatedColor.copy(alpha = 0.6f),
                                focusedIndicatorColor = Color.Transparent,
                                unfocusedIndicatorColor = Color.Transparent,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(focusRequester),
                        )
                        LaunchedEffect(Unit) {
                            focusRequester.requestFocus()
                            keyboard?.show()
                        }
                    }

                    filtered.forEach { destination ->
                        val pinned = extraDestinations.any { it.route == destination.route }
                        EasyTouchRow(
                            destination = destination,
                            selected = destination.route == currentRoute,
                            accent = accent,
                            foreground = tokens.canvasColor,
                            muted = tokens.mistColor,
                            trailing = when {
                                pinned -> "×"
                                else -> null
                            },
                            onClick = {
                                closePanel()
                                onSelect(destination.route)
                            },
                            onTrailingClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                onToggleExtra(destination)
                            },
                        )
                    }

                    if (panel == EasyTouchPanel.SEARCH && query.trim().isNotEmpty()) {
                        val typed = query.trim()
                        EasyTouchRow(
                            destination = DockDestination("__search__", "Search “$typed” in MYTHOS", Icons.Rounded.Search),
                            selected = false,
                            accent = accent,
                            foreground = tokens.canvasColor,
                            muted = tokens.mistColor,
                            trailing = null,
                            onClick = {
                                closePanel()
                                onSearchInApp(typed)
                            },
                            onTrailingClick = {},
                        )
                    }

                    if (panel == EasyTouchPanel.ACTIONS && addableDestinations.isNotEmpty()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { addingShortcuts = !addingShortcuts }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                        ) {
                            Text(
                                text = if (addingShortcuts) "Done adding" else "Add shortcuts",
                                color = accent,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        if (addingShortcuts) {
                            addableDestinations.forEach { candidate ->
                                val pinned = extraDestinations.any { it.route == candidate.route }
                                EasyTouchRow(
                                    destination = candidate,
                                    selected = pinned,
                                    accent = accent,
                                    foreground = tokens.canvasColor,
                                    muted = tokens.mistColor,
                                    trailing = if (pinned) "×" else "+",
                                    onClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        onToggleExtra(candidate)
                                    },
                                    onTrailingClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        onToggleExtra(candidate)
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }

        // The bubble handle: tap = actions, long-press = search, drag = move / flip side.
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .offset { IntOffset(bubbleX.roundToInt(), offsetY.roundToInt()) }
                .scale(bubbleScale)
                .size(bubbleSize)
                .shadow(10.dp, CircleShape)
                .clip(CircleShape)
                .background(tokens.surfaceColor.copy(alpha = 0.95f))
                .border(1.5.dp, accent.copy(alpha = 0.55f), CircleShape)
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = {
                            addingShortcuts = false
                            panel = if (panel == EasyTouchPanel.ACTIONS) {
                                keyboard?.hide()
                                EasyTouchPanel.CLOSED
                            } else {
                                EasyTouchPanel.ACTIONS
                            }
                        },
                        onLongPress = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            addingShortcuts = false
                            panel = EasyTouchPanel.SEARCH
                        },
                    )
                }
                .pointerInput(maxWidthPx, maxHeightPx) {
                    detectDragGestures(
                        onDragStart = { closePanel() },
                    ) { change, dragAmount ->
                        change.consume()
                        if (dragAmount.x > 0f) rightSide = true
                        if (dragAmount.x < 0f) rightSide = false
                        offsetY = clampY(offsetY + dragAmount.y)
                    }
                },
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                repeat(3) {
                    Box(
                        modifier = Modifier
                            .size(4.dp)
                            .clip(CircleShape)
                            .background(accent.copy(alpha = 0.9f)),
                    )
                }
            }
        }
    }
}

@Composable
private fun EasyTouchRow(
    destination: DockDestination,
    selected: Boolean,
    accent: Color,
    foreground: Color,
    muted: Color,
    trailing: String?,
    onClick: () -> Unit,
    onTrailingClick: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (selected) accent.copy(alpha = 0.16f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 9.dp),
    ) {
        Icon(
            imageVector = destination.icon,
            contentDescription = destination.label,
            tint = if (selected) accent else muted,
            modifier = Modifier.size(19.dp),
        )
        Spacer(modifier = Modifier.width(11.dp))
        Text(
            text = destination.label,
            color = if (selected) accent else foreground.copy(alpha = 0.92f),
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            modifier = Modifier.weight(1f),
        )
        if (trailing != null) {
            Text(
                text = trailing,
                color = accent,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(onClick = onTrailingClick)
                    .padding(horizontal = 8.dp),
            )
        }
    }
}
