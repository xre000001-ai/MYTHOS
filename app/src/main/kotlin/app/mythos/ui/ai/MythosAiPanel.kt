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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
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
import app.mythos.ai.AiSessionSummary
import app.mythos.ai.AiUiState
import app.mythos.ai.PickerStep

/**
 * The orb's destination — deliberately small.
 *
 * One selector, one conversation, one place to switch:
 *   1. Tap the selector → pick a **provider**.
 *   2. Its models appear → pick a **model**.
 * Both steps happen inside this panel; nothing opens another screen and nothing is hidden behind a
 * second row of tabs. Keys are configured in Settings → AI & API keys, because keys are
 * configuration, not conversation.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MythosAiPanel(
    onDismiss: () -> Unit,
    onOpenProviderSettings: () -> Unit = {},
    viewModel: AiChatViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        BoxWithConstraints(
            Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.95f)
                .imePadding()
                .navigationBarsPadding(),
        ) {
            val wide = maxWidth >= 840.dp
            val compact = maxWidth < 600.dp

            if (wide) {
                Row(Modifier.fillMaxSize()) {
                    Conversation(
                        state = state,
                        viewModel = viewModel,
                        compact = false,
                        onOpenSelector = viewModel::openProviderPicker,
                        onOpenProviderSettings = onOpenProviderSettings,
                        onDismiss = onDismiss,
                        modifier = Modifier.weight(1f),
                    )
                    Box(
                        Modifier
                            .width(360.dp)
                            .fillMaxHeight()
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.18f)),
                    ) {
                        Column(Modifier.padding(top = 12.dp)) {
                            AiSelector(
                                state = state,
                                onPickProvider = { spec -> viewModel.openModelPicker(spec.id) },
                                onPickModel = viewModel::chooseModel,
                                onRefresh = { spec -> viewModel.refreshModels(spec) },
                                onBack = viewModel::openProviderPicker,
                                onClose = viewModel::closePicker,
                                onOpenProviderSettings = onOpenProviderSettings,
                            )
                        }
                    }
                }
            } else {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .fillMaxHeight()
                        .widthIn(max = 760.dp),
                ) {
                    Conversation(
                        state = state,
                        viewModel = viewModel,
                        compact = compact,
                        onOpenSelector = viewModel::openProviderPicker,
                        onOpenProviderSettings = onOpenProviderSettings,
                        onDismiss = onDismiss,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
    }
}

@Composable
private fun Conversation(
    state: AiUiState,
    viewModel: AiChatViewModel,
    compact: Boolean,
    onOpenSelector: () -> Unit,
    onOpenProviderSettings: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier) {
        // Title row — one line, one close button.
        Row(
            Modifier.fillMaxWidth().padding(start = 14.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SparkOrb(size = 30)
            Spacer(Modifier.width(9.dp))
            Column(Modifier.weight(1f)) {
                Text("MYTHOS AI", fontWeight = FontWeight.Bold, fontSize = 14.sp, letterSpacing = 0.3.sp)
                Text(
                    subtitle(state),
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            TextButton("History") { viewModel.setHistoryOpen(!state.historyOpen) }
            TextButton("New") { viewModel.newChat() }
            IconButton(onClick = onDismiss, modifier = Modifier.size(30.dp)) {
                Icon(Icons.Rounded.Close, contentDescription = "Close", modifier = Modifier.size(17.dp))
            }
        }

        // The single control that matters.
        SelectorBar(
            provider = state.provider.label,
            model = state.model,
            accent = Color(state.provider.accent),
            keyed = state.keyConfigured,
            open = state.pickerStep != PickerStep.CLOSED,
            onClick = onOpenSelector,
        )

        AnimatedVisibility(visible = state.notice != null) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 3.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(AiAzure.copy(alpha = 0.12f))
                    .padding(start = 10.dp, end = 2.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(state.notice.orEmpty(), fontSize = 10.5.sp, modifier = Modifier.weight(1f))
                IconButton(onClick = viewModel::dismissNotice, modifier = Modifier.size(24.dp)) {
                    Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(12.dp))
                }
            }
        }

        AnimatedVisibility(visible = state.historyOpen) {
            HistoryPanel(
                state = state,
                onOpen = viewModel::openChat,
                onDelete = viewModel::deleteChat,
                onNew = viewModel::newChat,
            )
        }

        // Inline picker: providers first, then that provider's models.
        AnimatedVisibility(visible = state.pickerStep != PickerStep.CLOSED) {
            AiSelector(
                state = state,
                onPickProvider = { spec -> viewModel.openModelPicker(spec.id) },
                onPickModel = viewModel::chooseModel,
                onRefresh = { spec -> viewModel.refreshModels(spec) },
                onBack = viewModel::openProviderPicker,
                onClose = viewModel::closePicker,
                onOpenProviderSettings = onOpenProviderSettings,
            )
        }

        Box(Modifier.weight(1f)) {
            AiChatTab(
                state = state,
                viewModel = viewModel,
                compact = compact,
                onOpenSwitcher = onOpenSelector,
                onOpenProviderSettings = onOpenProviderSettings,
            )
        }
    }
}

private fun subtitle(state: AiUiState): String {
    val models = if (state.models.isNotEmpty()) " · ${state.models.size} models" else ""
    val routed = state.routedVia?.takeIf { it != state.provider.label }
    return when {
        routed != null -> "${state.provider.label}$models · via $routed"
        state.sending -> "${state.provider.label}$models · thinking…"
        else -> "${state.provider.label}$models"
    }
}

@Composable
private fun TextButton(label: String, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 5.dp),
    ) {
        Text(label, fontSize = 10.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun SelectorBar(
    provider: String,
    model: String,
    accent: Color,
    keyed: Boolean,
    open: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(accent.copy(alpha = if (open) 0.18f else 0.12f))
            .clickable(onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StatusDot(if (keyed) DotState.OK else DotState.WARN, size = 7)
        Spacer(Modifier.width(8.dp))
        Text(provider, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = accent)
        Spacer(Modifier.width(6.dp))
        Text(
            model.ifBlank { "select a model" },
            fontSize = 11.5.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
            color = accent.copy(alpha = 0.85f),
        )
        Text(
            if (open) "close" else "change",
            fontSize = 10.sp,
            color = accent.copy(alpha = 0.9f),
        )
    }
}

@Composable
private fun HistoryPanel(
    state: AiUiState,
    onOpen: (Long) -> Unit,
    onDelete: (Long) -> Unit,
    onNew: () -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 2.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Saved chats", fontWeight = FontWeight.SemiBold, fontSize = 11.5.sp)
            Spacer(Modifier.width(6.dp))
            Text("${state.sessions.size}", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.weight(1f))
            SecondaryButton(label = "New", modifier = Modifier.width(56.dp)) { onNew() }
        }
        Spacer(Modifier.height(4.dp))
        if (state.sessions.isEmpty()) {
            Text(
                "No saved chats yet.",
                fontSize = 10.5.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 6.dp),
            )
        } else {
            LazyColumn(Modifier.fillMaxWidth().height(160.dp)) {
                items(state.sessions, key = { it.id }) { session ->
                    HistoryRow(
                        session = session,
                        active = session.id == state.activeSessionId,
                        onOpen = { onOpen(session.id) },
                        onDelete = { onDelete(session.id) },
                    )
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
    }
}

@Composable
private fun HistoryRow(
    session: AiSessionSummary,
    active: Boolean,
    onOpen: () -> Unit,
    onDelete: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 1.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(if (active) AiAzure.copy(alpha = 0.1f) else Color.Transparent)
            .clickable(onClick = onOpen)
            .padding(start = 8.dp, end = 2.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(session.title, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                "${session.messageCount} messages",
                fontSize = 8.5.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        IconButton(onClick = onDelete, modifier = Modifier.size(22.dp)) {
            Icon(
                Icons.Rounded.Delete,
                contentDescription = "Delete",
                modifier = Modifier.size(12.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
