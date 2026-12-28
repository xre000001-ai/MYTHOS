package app.mythos.ui.ai

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Done
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.mythos.ai.AiChatViewModel
import app.mythos.ai.AiMessage
import kotlinx.coroutines.launch
import app.mythos.ai.AiUiState
import app.mythos.ai.domain.AiProviderSpec

/**
 * The conversation: transcript, and one composer.
 *
 * The model selector sits where the user types — immediately left of the send button — because that
 * is the only moment the choice matters. Nothing else competes with the message field.
 */
@Composable
internal fun AiChatTab(
    state: AiUiState,
    viewModel: AiChatViewModel,
    compact: Boolean,
    onOpenModelMenu: () -> Unit,
    /**
     * Slot for the model list. It is drawn here, directly above the composer, because the chip that
     * opens it is here: the list used to appear under the header, half a screen from the tap.
     */
    modelMenu: @Composable () -> Unit = {},
) {
    // `remember` dropped the half-written message on every rotation, and the same draft followed the
    // user into a different conversation. Keyed on the chat and saveable on the way out.
    var draft by rememberSaveable(state.activeSessionId) { mutableStateOf("") }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    // The model list is drawn in the layout, above the composer, so the keyboard steals its room:
    // with the IME up only the first row or two survived, and a tap landed on the model that was
    // already selected. Opening the list closes the keyboard and gives the menu the whole panel.
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = LocalFocusManager.current

    // Opening an older chat kept the scroll position of the one before it, so a resumed
    // conversation could start in the middle of its own transcript.
    LaunchedEffect(state.activeSessionId) {
        if (state.messages.isNotEmpty()) listState.scrollToItem(0)
    }

    // Following the stream is a decision the reader makes, not a side effect of where they happen to
    // be: touching the transcript turns it off until they come back to the bottom. Index arithmetic
    // was not enough — one long answer is a single item, so being halfway up it still looked like
    // "at the bottom" and every token dragged the screen down again.
    var following by remember { mutableStateOf(true) }
    val dragged by listState.interactionSource.collectIsDraggedAsState()
    LaunchedEffect(dragged) { if (dragged) following = false }
    LaunchedEffect(listState) {
        snapshotFlow { listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset }
            .collect { (index, offset) -> if (index == 0 && offset == 0) following = true }
    }

    // Sending is an instruction to look at the answer, so a turn the reader typed always brings the
    // transcript back to the newest message — even when they had scrolled up to re-read something.
    // The length is what makes this fire on a resumed chat too, not only on a fresh send.
    val userTurns = state.messages.count { it.isUser }
    LaunchedEffect(userTurns) {
        if (userTurns == 0) return@LaunchedEffect
        // Asking a question is the one time the jump is not negotiable.
        following = true
        // The bubble is measured in the frame *after* this effect starts; jumping before that lands
        // short by the height of the new message, which is why the newest answer sat below the fold.
        withFrameNanos { }
        listState.scrollToItem(0)
    }

    LaunchedEffect(state.messages.size, state.messages.lastOrNull()?.text?.length) {
        // reverseLayout, so item 0 is the newest.
        if (state.messages.isNotEmpty() && following) {
            withFrameNanos { }
            listState.scrollToItem(0)
        }
    }

    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f)) {
            if (state.messages.isEmpty()) {
                EmptyChat()
            } else {
                LazyColumn(
                    state = listState,
                    reverseLayout = true,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = if (compact) 16.dp else 26.dp,
                        end = if (compact) 16.dp else 26.dp,
                        // More air than a list: the first question should not touch the header and
                        // the last answer should not touch the composer.
                        top = 10.dp,
                        bottom = 12.dp,
                    ),
                    // 6dp stacked a long answer into the next question. A turn is a paragraph, not
                    // a list row: 12dp between turns, and the bubbles keep their own padding.
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    // Reverse layout draws the list bottom-up, so index 0 is the newest turn. Reading
                    // it back to front is done here instead of through `messages.reversed()`, which
                    // copied the whole transcript on every streamed token — an allocation and a walk
                    // of every message, 16 times a second, for as long as the answer ran.
                    val last = state.messages.lastIndex
                    items(count = state.messages.size, key = { index -> state.messages[last - index].id }) { index ->
                        // Only the newest turn can be asked again: regenerating a message from ten
                        // turns ago would silently delete everything after it.
                        Bubble(
                            message = state.messages[last - index],
                            isNewest = index == 0,
                            busy = state.sending,
                            onRegenerate = { viewModel.regenerate() },
                        )
                    }
                }
            }

            // Reading further up must not mean missing the answer. It is also the only way back to
            // the bottom short of scrolling, once following has been turned off by a drag.
            if (!following && state.messages.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 8.dp)
                        .clip(RoundedCornerShape(50))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.95f))
                        .border(
                            0.75.dp,
                            AiAzure.copy(alpha = 0.35f),
                            RoundedCornerShape(50),
                        )
                        .clickable {
                            following = true
                            scope.launch { listState.animateScrollToItem(0) }
                        }
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Rounded.ArrowDownward,
                        contentDescription = null,
                        tint = AiAzure,
                        modifier = Modifier.size(15.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        if (state.sending) "New text below" else "Jump to newest",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }

        modelMenu()

        // Composer: the message field gets the whole width, and the controls sit under it. Three
        // chips beside the field left it 160dp wide on a phone, so a two-word question wrapped and
        // the panel felt like a toolbar with a text box in the corner.
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 12.dp, bottom = 8.dp),
        ) {
            OutlinedTextField(
                value = draft,
                onValueChange = { draft = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("Message MYTHOS…", fontSize = 13.5.sp) },
                maxLines = 6,
                shape = RoundedCornerShape(22.dp),
            )
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
            // The switch sits where the question is typed, not three screens away in settings: a
            // question that needs the live web is decided at the keyboard.
            WebResearchChip(
                enabled = state.webResearch,
                busy = state.researching,
                onClick = { viewModel.toggleWebResearch() },
            )
            Spacer(Modifier.width(6.dp))

            ModelChip(
                // A narrow chip cannot show "qwen/qwen3.8-27b"; the provider's own name fits.
                label = state.infoFor(state.model)?.label?.takeIf { it.isNotBlank() }
                    ?: state.model.ifBlank { "model" },
                spec = state.provider,
                onClick = {
                    keyboard?.hide()
                    focus.clearFocus()
                    onOpenModelMenu()
                },
            )
            Spacer(Modifier.weight(1f))

            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(
                        brush = if (state.sending) {
                            SolidColor(MaterialTheme.colorScheme.error)
                        } else {
                            AiAccentBrush
                        },
                    )
                    .alpha(if (state.sending || state.keyed.isNotEmpty()) 1f else 0.4f)
                    .clickable(enabled = state.sending || state.keyed.isNotEmpty()) {
                        if (state.sending) {
                            viewModel.stop()
                        } else if (viewModel.send(draft)) {
                            // Only clear the draft when the message really went out.
                            draft = ""
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    if (state.sending) Icons.Rounded.Stop else Icons.AutoMirrored.Rounded.Send,
                    contentDescription = if (state.sending) "Stop" else "Send",
                    tint = Color.White,
                    modifier = Modifier.size(18.dp),
                )
            }
            }
        }
    }
}

/**
 * The web-research switch: a globe, lit while the assistant reads the live web before answering.
 * It spins-ish while a fetch is in flight — the ring around it turns — so a two-second search does
 * not read as the app having frozen.
 */
@Composable
private fun WebResearchChip(enabled: Boolean, busy: Boolean, onClick: () -> Unit) {
    val accent = MaterialTheme.colorScheme.primary
    val tint = if (enabled) accent else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f)
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(if (enabled) accent.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.05f))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (busy) {
            CircularProgressIndicator(
                modifier = Modifier.size(30.dp),
                strokeWidth = 1.6.dp,
                color = accent,
            )
        }
        Icon(
            Icons.Rounded.TravelExplore,
            contentDescription = if (enabled) "Web research on" else "Web research off",
            tint = tint,
            modifier = Modifier.size(19.dp),
        )
    }
}

@Composable
private fun ModelChip(label: String, spec: AiProviderSpec, onClick: () -> Unit) {
    val accent = Color(spec.accent)
    Row(
        modifier = Modifier
            .height(44.dp)
            // 136dp: the 16dp mark plus the widest name that still leaves the message field enough
            // room that the placeholder does not wrap on a 360dp screen.
            .widthIn(max = 136.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(accent.copy(alpha = 0.14f))
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Whose model it is, at a glance: the provider's mark travels with the model name.
        ProviderAvatar(spec, size = 16)
        Spacer(Modifier.width(5.dp))
        Text(
            label,
            fontSize = 10.sp,
            fontFamily = FontFamily.Monospace,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
            color = accent,
        )
    }
}

@Composable
private fun EmptyChat() {
    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        SparkOrb(size = 40)
        Spacer(Modifier.height(12.dp))
        Text(
            "How can I help?",
            fontSize = 15.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun Bubble(
    message: AiMessage,
    isNewest: Boolean = false,
    busy: Boolean = false,
    onRegenerate: () -> Unit = {},
) {
    val isUser = message.isUser
    // fillMaxWidth(0.88f) forced EVERY bubble to 88% of the transcript, so "OK" arrived in a
    // full-width slab and short answers looked like paragraphs. The cap is now a maximum.
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // An answer gets the width it needs — tables and code were being folded into 88% of the
        // transcript for no reason. A question stays narrower, because it is short by nature.
        val cap = if (isUser) maxWidth * 0.88f else maxWidth
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = if (isUser) Alignment.End else Alignment.Start,
        ) {
        Box(
            modifier = Modifier
                .widthIn(max = cap)
                .clip(
                    if (isUser) {
                        RoundedCornerShape(18.dp, 18.dp, 6.dp, 18.dp)
                    } else {
                        RoundedCornerShape(18.dp, 18.dp, 18.dp, 6.dp)
                    },
                )
                .background(
                    brush = when {
                        message.error != null ->
                            SolidColor(MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f))
                        isUser -> AiAccentBrush
                        else -> SolidColor(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                    },
                )
                .padding(horizontal = 13.dp, vertical = 10.dp),
        ) {
            // Nothing in a Compose Text is selectable unless it is wrapped in one of these, so an
            // answer could not be long-pressed, selected or copied at all — only the whole message
            // through the button.
            SelectionContainer {
            when {
                message.error != null -> Text(
                    message.error,
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                )

                message.streaming && message.text.isBlank() -> Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(11.dp),
                        strokeWidth = 1.5.dp,
                        color = AiAzure,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "Thinking…",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                isUser -> Text(
                    message.text,
                    fontSize = 13.5.sp,
                    lineHeight = 19.5.sp,
                    color = Color.White,
                )

                else -> AiMarkdown(text = message.text, color = MaterialTheme.colorScheme.onSurface)
            }
            }
        }
        // What an answer can be turned into: copied, or asked again. Regenerate has been sitting
        // in the view model with no button anywhere, so the only way to retry a failed turn or a
        // bad one was to retype the question.
        if (!isUser && !message.streaming) {
            AnswerActions(
                text = message.text,
                canCopy = message.text.isNotBlank(),
                canRetry = isNewest && !busy,
                onRetry = onRegenerate,
            )
        }
        // Which provider actually answered. The view model has been filling routeLabel in since the
        // failover work; nothing ever drew it, so a failover was invisible in the transcript.
        message.routeLabel?.takeIf { !isUser && message.error == null }?.let { label ->
            Spacer(Modifier.height(3.dp))
            Text(
                "via $label",
                fontSize = 9.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                modifier = Modifier.padding(start = 4.dp),
            )
        }
        }
    }
}

/**
 * The row under an answer: copy it, or ask the same question again.
 *
 * Both live under the newest answer only. Copying takes the markdown source, so links, tables and
 * code survive the paste; asking again drops the failed or unwanted answer and re-runs the last
 * user turn through the same ladder, without the model being told it failed.
 */
@Composable
private fun AnswerActions(
    text: String,
    canCopy: Boolean,
    canRetry: Boolean,
    onRetry: () -> Unit,
) {
    var copied by remember(text) { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current
    LaunchedEffect(copied) {
        if (copied) {
            kotlinx.coroutines.delay(1_400)
            copied = false
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (canCopy) {
            Row(
                Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable {
                        clipboard.setText(AnnotatedString(text))
                        copied = true
                    }
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    if (copied) Icons.Rounded.Done else Icons.Rounded.ContentCopy,
                    contentDescription = if (copied) "Copied" else "Copy answer",
                    modifier = Modifier.size(11.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    if (copied) "copied" else "copy",
                    fontSize = 9.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                )
            }
        }
        if (canRetry) {
            Spacer(Modifier.width(4.dp))
            Row(
                Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onRetry)
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Rounded.Refresh,
                    contentDescription = "Ask again",
                    modifier = Modifier.size(11.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    "retry",
                    fontSize = 9.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                )
            }
        }
    }
}
