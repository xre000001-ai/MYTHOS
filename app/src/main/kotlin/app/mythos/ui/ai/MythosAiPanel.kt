package app.mythos.ui.ai

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import app.mythos.ai.domain.AiProviderSpec

/**
 * The dock orb's only destination.
 *
 * Chat on one tab, keys on the other, and a single switcher sheet reachable from the header that
 * moves provider **and** model in one tap — the reason switching stopped being a chore.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MythosAiPanel(
    onDismiss: () -> Unit,
    viewModel: AiChatViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var tab by remember { mutableStateOf(0) }
    var switcherOpen by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.94f)
                .imePadding()
                .navigationBarsPadding(),
        ) {
            PanelHeader(
                state = state,
                tab = tab,
                onTab = { tab = it },
                onDismiss = onDismiss,
                onOpenSwitcher = { switcherOpen = true },
            )

            AnimatedVisibility(visible = state.notice != null) {
                NoticeBar(text = state.notice.orEmpty(), onDismissNotice = viewModel::dismissNotice)
            }

            Box(Modifier.weight(1f)) {
                when (tab) {
                    0 -> AiChatTab(
                        state = state,
                        viewModel = viewModel,
                        onOpenSwitcher = { switcherOpen = true },
                        onOpenKeys = { tab = 1 },
                    )
                    else -> AiKeysTab(
                        state = state,
                        viewModel = viewModel,
                        onOpenSwitcher = { switcherOpen = true },
                    )
                }
            }
        }
    }

    if (switcherOpen) {
        AiModelSwitcher(
            state = state,
            onPick = { spec, modelId ->
                viewModel.chooseModel(spec, modelId)
                switcherOpen = false
            },
            onRefresh = { spec -> viewModel.refreshModels(spec) },
            onAddKey = {
                switcherOpen = false
                tab = 1
            },
            onClose = { switcherOpen = false },
        )
    }
}

@Composable
private fun PanelHeader(
    state: AiUiState,
    tab: Int,
    onTab: (Int) -> Unit,
    onDismiss: () -> Unit,
    onOpenSwitcher: () -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SparkOrb()
            Spacer(Modifier.width(11.dp))
            Column(Modifier.weight(1f)) {
                Text("MYTHOS AI", fontWeight = FontWeight.Bold, fontSize = 15.5.sp, letterSpacing = 0.4.sp)
                Text(
                    subtitle(state),
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onDismiss) {
                Icon(Icons.Rounded.Close, contentDescription = "Close", modifier = Modifier.size(19.dp))
            }
        }

        Spacer(Modifier.height(12.dp))
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                .padding(4.dp),
        ) {
            SegmentedTab("Chat", tab == 0, Modifier.weight(1f)) { onTab(0) }
            SegmentedTab("Providers & keys", tab == 1, Modifier.weight(1f)) { onTab(1) }
        }

        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            ProviderPill(state.provider, state.isKeyed(state.providerId), onClick = onOpenSwitcher)
            ModelPill(state.model.ifBlank { "choose a model" }, onClick = onOpenSwitcher)
            Spacer(Modifier.weight(1f))
            if (state.failoverCount > 0) {
                PillBox(
                    text = "auto-failover ${state.failoverCount + 1}",
                    accent = AiOk,
                    background = AiOk.copy(alpha = 0.14f),
                )
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

private fun subtitle(state: AiUiState): String {
    val models = state.models.size
    val provider = state.provider.label
    val base = if (models > 0) "$provider · $models models" else provider
    val routed = state.routedVia
    return when {
        routed != null && routed != provider -> "$base · answered via $routed"
        state.sending -> "$base · thinking…"
        else -> base
    }
}

@Composable
private fun ProviderPill(spec: AiProviderSpec, keyed: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StatusDot(if (keyed) DotState.OK else DotState.WARN)
        Spacer(Modifier.width(7.dp))
        Text(spec.shortLabel, fontSize = 11.sp, fontWeight = FontWeight.Medium)
        Spacer(Modifier.width(3.dp))
        Icon(
            Icons.Rounded.ArrowDropDown,
            contentDescription = null,
            modifier = Modifier.size(15.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ModelPill(model: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(AiAzure.copy(alpha = 0.13f))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            model,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = AiAzure,
        )
        Spacer(Modifier.width(3.dp))
        Icon(
            Icons.Rounded.ArrowDropDown,
            contentDescription = "Change model",
            modifier = Modifier.size(15.dp),
            tint = AiAzure,
        )
    }
}

@Composable
private fun PillBox(text: String, accent: Color, background: Color) {
    Box(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(background)
            .padding(horizontal = 9.dp, vertical = 5.dp),
    ) {
        Text(text, fontSize = 10.sp, fontWeight = FontWeight.Medium, color = accent)
    }
}

@Composable
private fun NoticeBar(text: String, onDismissNotice: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(13.dp))
            .background(AiAzure.copy(alpha = 0.12f))
            .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, fontSize = 11.5.sp, modifier = Modifier.weight(1f))
        IconButton(onClick = onDismissNotice, modifier = Modifier.size(28.dp)) {
            Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(14.dp))
        }
    }
}
