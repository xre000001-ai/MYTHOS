package app.mythos.ui.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.mythos.core.player.PlayerErrorPresenter
import kotlinx.coroutines.delay

/**
 * One button on the error card. [containerColor] is the button fill; [promoted] only affects order,
 * which the caller decides from [PlayerErrorPresenter.Advice.kind].
 */
data class PlayerErrorAction(
    val label: String,
    val icon: ImageVector,
    val containerColor: Color,
    val promoted: Boolean = false,
    val onClick: () -> Unit,
)

/**
 * The screen a user gets when a video will not play.
 *
 * It has three jobs: say what went wrong in words a person can read, keep every escape hatch within
 * reach, and stay out of the way. Concretely:
 *
 * - The card is capped to the available height and scrolls, so the buttons are reachable on a
 *   landscape phone instead of being clipped off the bottom.
 * - Buttons are disabled for a moment after a tap, so a double tap cannot fire two recoveries at
 *   once (two `prepare()` calls racing is how a player ends up with a stuck loading spinner).
 * - The raw technical text is one "Details" tap away and can be copied, because that text is what
 *   makes a bug report useful, but it must never be the headline.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlayerErrorCard(
    message: String,
    contextLine: String,
    advice: PlayerErrorPresenter.Advice,
    actions: List<PlayerErrorAction>,
    modifier: Modifier = Modifier,
    accent: Color = Color(0xFFFF6B6B),
    cardColor: Color = Color(0xF20B0B10),
) {
    var expanded by remember(message) { mutableStateOf(false) }
    var busy by remember(message) { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = tween(160),
        label = "errorCardChevron",
    )
    // Release the guard even if the chosen action never changes the error text.
    LaunchedEffect(busy) {
        if (busy) {
            delay(1_400L)
            busy = false
        }
    }

    val ordered = remember(actions, advice.kind) {
        if (actions.none { it.promoted }) actions
        else actions.sortedByDescending { it.promoted }
    }
    val shape = RoundedCornerShape(14.dp)

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Column(
            modifier = Modifier
                .widthIn(max = 460.dp)
                .clip(shape)
                .background(cardColor)
                .border(1.dp, accent.copy(alpha = 0.35f), shape)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.ErrorOutline,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = advice.title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = accent,
                    textAlign = TextAlign.Center,
                )
            }
            Text(
                text = advice.hint,
                style = MaterialTheme.typography.labelMedium,
                color = Color.White.copy(alpha = 0.86f),
                textAlign = TextAlign.Center,
            )
            if (contextLine.isNotBlank()) {
                Text(
                    text = contextLine,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.55f),
                    textAlign = TextAlign.Center,
                )
            }

            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .clickable { expanded = !expanded }
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (expanded) "Hide details" else "Details",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                    color = Color.White.copy(alpha = 0.72f),
                )
                Icon(
                    imageVector = Icons.Rounded.ExpandMore,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.72f),
                    modifier = Modifier
                        .size(16.dp)
                        .rotate(chevronRotation),
                )
            }
            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 160.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color.Black.copy(alpha = 0.45f))
                        .verticalScroll(rememberScrollState())
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = message,
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                        color = Color.White.copy(alpha = 0.80f),
                        maxLines = 12,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (contextLine.isNotBlank()) {
                        Text(
                            text = contextLine,
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                            color = Color.White.copy(alpha = 0.60f),
                        )
                    }
                }
            }
            if (expanded) {
                TextButton(
                    onClick = {
                        clipboard.setText(
                            AnnotatedString(
                                buildString {
                                    appendLine(advice.title)
                                    appendLine(advice.hint)
                                    if (contextLine.isNotBlank()) appendLine(contextLine)
                                    append(message)
                                },
                            ),
                        )
                    },
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ContentCopy,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.80f),
                        modifier = Modifier.size(15.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Copy details",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.80f),
                    )
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ordered.forEach { action ->
                    Button(
                        onClick = {
                            if (busy) return@Button
                            busy = true
                            action.onClick()
                        },
                        enabled = !busy,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = action.containerColor,
                            contentColor = Color.White,
                            disabledContainerColor = action.containerColor.copy(alpha = 0.40f),
                            disabledContentColor = Color.White.copy(alpha = 0.55f),
                        ),
                    ) {
                        Icon(action.icon, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(action.label, maxLines = 1)
                    }
                }
            }
        }
    }
}
