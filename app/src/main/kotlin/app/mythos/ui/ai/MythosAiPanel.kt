package app.mythos.ui.ai

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Settings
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

/**
 * The dock orb's only destination: a chat panel that keeps everything in one place.
 *
 * There are no tabs and no second screen. Provider and model switching happens inline under the
 * header, history opens inline as well, and provider/key management lives in
 * Settings → AI providers & keys (a configuration surface, not part of the conversation).
 *
 * Layout is responsive rather than merely scaled: phones get a bottom sheet with the picker folding
 * down over the transcript, while tablets (>= 840dp) get two panes — conversation on the left, model
 * and provider rail pinned on the right — which is what a large screen is actually good for.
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
                    Column(Modifier.weight(1f).fillMaxHeight()) {
                        PanelHeader(
                            state = state,
                            wide = true,
                            onToggleHistory = { viewModel.setHistoryOpen(!state.historyOpen) },
                            onNewChat = viewModel::newChat,
                            onToggleSwitcher = { viewModel.setModelSwitcher(!state.modelSwitcherOpen) },
                            onOpenProviderSettings = onOpenProviderSettings,
                            onDismiss = onDismiss,
                        )
                        NoticeSlot(state = state, onDismissNotice = viewModel::dismissNotice)
                        HistorySlot(
                            state = state,
                            onOpen = viewModel::openChat,
                            onDelete = viewModel::deleteChat,
                            onNew = viewModel::newChat,
                            inline = true,
                        )
                        Box(Modifier.weight(1f)) {
                            AiChatTab(
                                state = state,
                                viewModel = viewModel,
                                compact = false,
                                onOpenSwitcher = { viewModel.setModelSwitcher(true) },
                                onOpenProviderSettings = onOpenProviderSettings,
                            )
                        }
                    }
                    Box(
                        Modifier
                            .width(340.dp)
                            .fillMaxHeight()
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.22f))
                            .padding(top = 8.dp),
                    ) {
                        AiModelPanel(
                            state = state,
                            compact = false,
                            onPick = viewModel::chooseModel,
                            onRefresh = { spec -> viewModel.refreshModels(spec) },
                            onClose = { viewModel.setModelSwitcher(false) },
                            onOpenProviderSettings = onOpenProviderSettings,
                        )
                    }
                }
            } else {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .fillMaxHeight()
                        .widthIn(max = 900.dp),
                ) {
                    PanelHeader(
                        state = state,
                        wide = false,
                        onToggleHistory = { viewModel.setHistoryOpen(!state.historyOpen) },
                        onNewChat = viewModel::newChat,
                        onToggleSwitcher = { viewModel.setModelSwitcher(!state.modelSwitcherOpen) },
                        onOpenProviderSettings = onOpenProviderSettings,
                        onDismiss = onDismiss,
                    )
                    NoticeSlot(state = state, onDismissNotice = viewModel::dismissNotice)

                    AnimatedVisibility(visible = state.historyOpen) {
                        HistorySlot(
                            state = state,
                            onOpen = viewModel::openChat,
                            onDelete = viewModel::deleteChat,
                            onNew = viewModel::newChat,
                            inline = false,
                        )
                    }
                    AnimatedVisibility(visible = state.modelSwitcherOpen) {
                        AiModelPanel(
                            state = state,
                            compact = compact,
                            onPick = viewModel::chooseModel,
                            onRefresh = { spec -> viewModel.refreshModels(spec) },
                            onClose = { viewModel.setModelSwitcher(false) },
                            onOpenProviderSettings = onOpenProviderSettings,
                        )
                    }
                    Box(Modifier.weight(1f)) {
                        AiChatTab(
                            state = state,
                            viewModel = viewModel,
                            compact = compact,
                            onOpenSwitcher = { viewModel.setModelSwitcher(true) },
                            onOpenProviderSettings = onOpenProviderSettings,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PanelHeader(
    state: AiUiState,
    wide: Boolean,
    onToggleHistory: () -> Unit,
    onNewChat: () -> Unit,
    onToggleSwitcher: () -> Unit,
    onOpenProviderSettings: () -> Unit,
    onDismiss: () -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = if (wide) 16.dp else 14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SparkOrb(size = 32)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    "MYTHOS AI",
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.5.sp,
                    letterSpacing = 0.4.sp,
                )
                Text(
                    subtitle(state),
                    fontSize = 10.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onToggleHistory, modifier = Modifier.size(32.dp)) {
                Icon(
                    Icons.Rounded.History,
                    contentDescription = "History",
                    modifier = Modifier.size(17.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onNewChat, modifier = Modifier.size(32.dp)) {
                Icon(
                    Icons.Rounded.Add,
                    contentDescription = "New chat",
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onOpenProviderSettings, modifier = Modifier.size(32.dp)) {
                Icon(
                    Icons.Rounded.Settings,
                    contentDescription = "AI providers",
                    modifier = Modifier.size(17.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Rounded.Close, contentDescription = "Close", modifier = Modifier.size(18.dp))
            }
        }

        Spacer(Modifier.height(9.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SwitchPill(
                primary = state.provider.shortLabel,
                secondary = state.model.ifBlank { "choose a model" },
                accent = Color(state.provider.accent),
                dot = if (state.keyConfigured) DotState.OK else DotState.WARN,
                onClick = onToggleSwitcher,
            )
            val used = state.usedToday(state.providerId)
            val limit = state.provider.freeDailyLimit
            if (limit != null) {
                PillRow(
                    text = "$used/$limit today",
                    accent = if (used >= limit) AiWarn else MaterialTheme.colorScheme.onSurfaceVariant,
                    background = (if (used >= limit) AiWarn else AiAzure).copy(alpha = 0.12f),
                )
            }
            if (state.failoverCount > 0) {
                PillRow(
                    text = "${state.failoverCount + 1} ready",
                    accent = AiOk,
                    background = AiOk.copy(alpha = 0.13f),
                )
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

private fun subtitle(state: AiUiState): String {
    val routed = state.routedVia
    val base = buildString {
        append(state.provider.label)
        if (state.models.isNotEmpty()) append(" · ${state.models.size} models")
    }
    return when {
        routed != null && routed != state.provider.label -> "$base · answered via $routed"
        state.sending -> "$base · thinking…"
        else -> base
    }
}

@Composable
private fun SwitchPill(
    primary: String,
    secondary: String,
    accent: Color,
    dot: DotState,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(accent.copy(alpha = 0.14f))
            .clickable(onClick = onClick)
            .padding(start = 9.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StatusDot(dot, size = 6)
        Spacer(Modifier.width(6.dp))
        Text(primary, fontSize = 10.5.sp, fontWeight = FontWeight.Medium, color = accent)
        Spacer(Modifier.width(4.dp))
        Text(
            secondary,
            fontSize = 10.5.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 150.dp),
            color = accent.copy(alpha = 0.85f),
        )
        Icon(
            Icons.Rounded.ArrowDropDown,
            contentDescription = "Switch model",
            modifier = Modifier.size(15.dp),
            tint = accent,
        )
    }
}

@Composable
private fun NoticeSlot(state: AiUiState, onDismissNotice: () -> Unit) {
    AnimatedVisibility(visible = state.notice != null) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 3.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(AiAzure.copy(alpha = 0.12f))
                .padding(start = 11.dp, end = 3.dp, top = 5.dp, bottom = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(state.notice.orEmpty(), fontSize = 11.sp, modifier = Modifier.weight(1f))
            IconButton(onClick = onDismissNotice, modifier = Modifier.size(26.dp)) {
                Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(13.dp))
            }
        }
    }
}

@Composable
private fun HistorySlot(
    state: AiUiState,
    onOpen: (Long) -> Unit,
    onDelete: (Long) -> Unit,
    onNew: () -> Unit,
    inline: Boolean,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = if (inline) 16.dp else 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("History", fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
            Spacer(Modifier.width(7.dp))
            Text(
                "${state.sessions.size} saved",
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.weight(1f))
            SecondaryButton(label = "New", modifier = Modifier.width(58.dp)) { onNew() }
        }
        Spacer(Modifier.height(6.dp))
        if (state.sessions.isEmpty()) {
            Text(
                "No saved conversations yet.",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 8.dp),
            )
        } else {
            LazyColumn(Modifier.fillMaxWidth().height(if (inline) 260.dp else 200.dp)) {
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
        Spacer(Modifier.height(6.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
        Spacer(Modifier.height(6.dp))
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
            .clip(RoundedCornerShape(10.dp))
            .background(if (active) AiAzure.copy(alpha = 0.1f) else Color.Transparent)
            .clickable(onClick = onOpen)
            .padding(start = 9.dp, end = 3.dp, top = 7.dp, bottom = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                session.title,
                fontSize = 11.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                "${session.messageCount} messages",
                fontSize = 9.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        IconButton(onClick = onDelete, modifier = Modifier.size(24.dp)) {
            Icon(
                Icons.Rounded.Delete,
                contentDescription = "Delete",
                modifier = Modifier.size(13.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
