package app.mythos.ui.ai

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.mythos.ai.AiChatViewModel
import app.mythos.ai.AiUiState
import app.mythos.ai.PickerStep
import app.mythos.ai.domain.AiProviderSpec
import app.mythos.ai.domain.ProviderHealth
import kotlinx.coroutines.delay

/**
 * The orb.
 *
 * Three things, in this order: which provider, the conversation, and — next to Send — which model.
 *
 * There is no settings surface, no key prompt and no second screen: a provider only appears in the
 * menu if its key was already added in Settings → Integrations → AI & API Keys. Selecting a
 * provider immediately loads that provider's models; tapping the chip beside the message field
 * chooses one.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MythosAiPanel(
    onDismiss: () -> Unit,
    /** A question handed over from the dock's prompt sheet or a title's page. */
    initialPrompt: String? = null,
    onInitialPromptSent: () -> Unit = {},
    viewModel: AiChatViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    // Reading further up a transcript used to drag the sheet down with it, and a chat short enough
    // to have nothing to scroll was closed outright by the gesture meant to scroll it — with the
    // list unable to consume the drag it fell through to the sheet. The sheet now only leaves by
    // its close button, a tap on the scrim, or back.
    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { it != SheetValue.Hidden },
    )

    // Asked at once, so a ready-made question costs one tap and not two. The prompt is consumed
    // whether or not there is a key to answer it: leaving it pending would fire it later, out of
    // nowhere, the next time the panel happened to open.
    LaunchedEffect(initialPrompt) {
        val question = initialPrompt?.trim().orEmpty()
        if (question.isEmpty()) return@LaunchedEffect
        // `send` refuses for two reasons: no key on this device, or a turn already streaming. Both
        // used to look identical — the sheet closed, the panel opened, nothing happened. The
        // reason goes into the header line the panel already uses for its own news.
        val asked = viewModel.send(question)
        if (!asked) {
            viewModel.note(
                if (state.keyed.isEmpty()) {
                    "No key yet — Settings → Integrations → AI & API Keys."
                } else {
                    "Still answering the last one — send it in a moment."
                },
            )
        }
        onInitialPromptSent()
    }

    // `notice` outranks every other status line, and dismissNotice() had no caller: after one save
    // or one network check the header said "key saved" forever, even while an answer streamed.
    LaunchedEffect(state.notice) {
        if (state.notice != null) {
            delay(6_000)
            viewModel.dismissNotice()
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        BoxWithConstraints(
            Modifier
                .fillMaxWidth()
                // The whole screen. At 0.92f the composer sat inside the keyboard's way and the
                // transcript had a strip of nothing above it; a chat is the only thing here, so it
                // gets the room.
                .fillMaxHeight()
                // ModalBottomSheet already pads its own surface with BottomSheetDefaults.windowInsets,
                // which includes the navigation bar. Adding navigationBarsPadding() here as well left
                // the composer floating 24-48dp above the bottom edge on top of that inset.
                .imePadding(),
        ) {
            val compact = maxWidth < 600.dp
            Column(
                Modifier
                    // widthIn before fillMaxSize: after it, the width is already fixed to the
                    // sheet's and the cap does nothing on a tablet.
                    .widthIn(max = 780.dp)
                    .fillMaxSize(),
            ) {
                Header(
                    state = state,
                    onDismiss = onDismiss,
                    onOpenChats = { viewModel.setHistoryOpen(true) },
                )

                if (state.historyOpen) {
                    AiChatHistory(
                        state = state,
                        onOpen = { id -> viewModel.openChat(id) },
                        onDelete = { id -> viewModel.deleteChat(id) },
                        onNew = { viewModel.newChat() },
                        onClear = { viewModel.clearHistory() },
                        onBack = { viewModel.setHistoryOpen(false) },
                        modifier = Modifier.weight(1f),
                    )
                    return@Column
                }

                ProviderChip(
                    spec = state.provider,
                    enabled = state.keyed.isNotEmpty(),
                    health = state.healthOf(state.providerId),
                    open = state.pickerStep == PickerStep.PROVIDER,
                    onClick = {
                        if (state.pickerStep == PickerStep.PROVIDER) {
                            viewModel.closePicker()
                        } else {
                            viewModel.openProviderPicker()
                        }
                    },
                )

                AnimatedVisibility(visible = state.pickerStep == PickerStep.PROVIDER) {
                    Column(Modifier.padding(top = 4.dp, bottom = 6.dp)) {
                        ProviderMenu(
                            state = state,
                            onPick = { spec ->
                                // Switch only. The model list belongs to the chip beside Send.
                                viewModel.selectProvider(spec)
                                viewModel.closePicker()
                            },
                        )
                    }
                }

                Box(Modifier.weight(1f)) {
                    AiChatTab(
                        state = state,
                        viewModel = viewModel,
                        compact = compact,
                        onOpenModelMenu = {
                            if (state.pickerStep == PickerStep.MODEL) {
                                viewModel.closePicker()
                            } else {
                                viewModel.openModelPicker(state.providerId)
                            }
                        },
                        modelMenu = {
                            // The lambda has no receiver of its own, so ColumnScope's
                            // AnimatedVisibility would not resolve here. The Column both gives the
                            // slot a scope and keeps the menu's padding.
                            Column(Modifier.padding(horizontal = 10.dp)) {
                                AnimatedVisibility(visible = state.pickerStep == PickerStep.MODEL) {
                                    ModelMenu(
                                        state = state,
                                        onPick = { modelId -> viewModel.chooseModel(state.provider, modelId) },
                                    )
                                }
                            }
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun Header(state: AiUiState, onDismiss: () -> Unit, onOpenChats: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(start = 14.dp, end = 6.dp, top = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SparkOrb(size = 26)
        Spacer(Modifier.width(9.dp))
        Column(Modifier.weight(1f)) {
            Text(
                "MYTHOS AI",
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                letterSpacing = 0.3.sp,
            )
            Text(
                statusLine(state),
                fontSize = 9.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        // The chat list had no way in at all: `newChat`, `openChat`, `deleteChat` and `clearHistory`
        // existed in the view model with no caller. 44dp, next to the close target.
        IconButton(onClick = onOpenChats, modifier = Modifier.size(44.dp)) {
            Icon(
                Icons.AutoMirrored.Rounded.List,
                contentDescription = "Saved chats",
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        IconButton(onClick = onDismiss, modifier = Modifier.size(44.dp)) {
            Icon(Icons.Rounded.Close, contentDescription = "Close", modifier = Modifier.size(18.dp))
        }
    }
}

private fun statusLine(state: AiUiState): String {
    // Anything the view model wanted to say (a failed send, a probe result, a refusal) outranks the
    // idle status: it used to be written into state that no composable ever read.
    state.notice?.takeIf { it.isNotBlank() }?.let { return it }
    if (state.keyed.isEmpty()) return "no provider connected"
    val routed = state.routedVia?.takeIf { it != state.provider.label }
    return when {
        state.sending -> "thinking…"
        routed != null -> "answered via $routed"
        else -> buildString {
            // The selected model, by name, in the header as well as on the chip. Switching a model
            // used to leave no trace anywhere else, so "it did not switch" could not be checked.
            val info = state.infoFor(state.providerId, state.model)
            append(info?.label?.takeIf { it.isNotBlank() } ?: state.model.ifBlank { "no model" })
            // Context window of the selected model — a real number from the provider's reply.
            val context = info?.contextLabel.orEmpty()
            if (context.isNotEmpty()) append(" · $context ctx")
            append(" · ${state.models.size} models")
            if (!state.isLive(state.providerId)) append(" · suggested")
        }
    }
}

@Composable
private fun ProviderChip(
    spec: AiProviderSpec,
    enabled: Boolean,
    open: Boolean,
    health: ProviderHealth,
    onClick: () -> Unit,
) {
    val accent = Color(spec.accent)
    Row(
        modifier = Modifier
            .padding(start = 14.dp, top = 6.dp, bottom = 2.dp)
            .clip(RoundedCornerShape(50))
            .background(accent.copy(alpha = if (open) 0.18f else 0.12f))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(start = 10.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Follow what actually happened to this provider, not "a key is stored".
        val dotState = when {
            !enabled -> DotState.IDLE
            health.hasFailed -> DotState.WARN
            health.isHealthy -> DotState.OK
            else -> DotState.IDLE
        }
        if (enabled) {
            // The provider's own mark, so the chip shows which provider you are on without reading
            // the word; the health dot rides on its corner instead of taking a slot of its own.
            Box(Modifier.size(18.dp)) {
                ProviderAvatar(spec, size = 18)
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .size(9.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surface),
                    contentAlignment = Alignment.Center,
                ) {
                    StatusDot(dotState, size = 6)
                }
            }
            Spacer(Modifier.width(7.dp))
        } else {
            StatusDot(dotState, size = 6)
            Spacer(Modifier.width(6.dp))
        }
        // No drop-down triangle: the pill itself is the affordance, and the mark plus the name
        // already say which provider is showing.
        Text(
            if (enabled) spec.label else "Select provider",
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Medium,
            color = accent,
        )
    }
}
