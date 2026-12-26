package app.mythos.ui.ai

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.mythos.ai.AiChatViewModel
import app.mythos.ai.AiMessage
import app.mythos.ai.AiProviderSpec
import app.mythos.ai.AiProviders
import app.mythos.ai.AiUiState

private val Azure = Color(0xFF4FA8FF)
private val AzureDeep = Color(0xFF2F6BFF)
private val AccentBrush: Brush = Brush.linearGradient(listOf(Azure, AzureDeep))

/**
 * The dock orb's only destination: the AI panel.
 *
 * Chat on one tab, key setup on the other. MYTHOS hosts no AI service and proxies nothing — the
 * user pastes their own key, and each provider card says exactly where that key comes from.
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
            PanelHeader(state = state, tab = tab, onTab = { tab = it }, onDismiss = onDismiss)

            AnimatedVisibility(visible = state.notice != null) {
                NoticeBar(text = state.notice.orEmpty(), onDismissNotice = viewModel::dismissNotice)
            }

            Box(Modifier.weight(1f)) {
                if (tab == 0) {
                    ChatTab(
                        state = state,
                        onSend = viewModel::send,
                        onStop = viewModel::stop,
                        onOpenKeys = { tab = 1 },
                    )
                } else {
                    KeysTab(state = state, viewModel = viewModel)
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Chrome
// ---------------------------------------------------------------------------------------------

@Composable
private fun PanelHeader(
    state: AiUiState,
    tab: Int,
    onTab: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SparkOrb()
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("MYTHOS AI", fontWeight = FontWeight.Bold, fontSize = 16.sp, letterSpacing = 0.4.sp)
                Text(
                    "${state.provider.label}  ·  ${state.model.ifBlank { "no model" }}",
                    fontSize = 11.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onDismiss) {
                Icon(Icons.Rounded.Close, contentDescription = "Close", modifier = Modifier.size(20.dp))
            }
        }
        Spacer(Modifier.height(14.dp))
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                .padding(4.dp),
        ) {
            SegmentedTab("Chat", tab == 0, Modifier.weight(1f)) { onTab(0) }
            SegmentedTab("API keys", tab == 1, Modifier.weight(1f)) { onTab(1) }
        }
        Spacer(Modifier.height(10.dp))
    }
}

@Composable
private fun SparkOrb() {
    Box(
        Modifier
            .size(34.dp)
            .clip(CircleShape)
            .background(AccentBrush),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(12.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.92f)),
        )
    }
}

@Composable
private fun SegmentedTab(label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val weight by animateFloatAsState(if (selected) 1f else 0f, label = "tab")
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(13.dp))
            .background(if (selected) MaterialTheme.colorScheme.surface else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(vertical = 9.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = if (selected) {
                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f + 0.4f * weight)
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
        )
    }
}

@Composable
private fun NoticeBar(text: String, onDismissNotice: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(13.dp))
            .background(Azure.copy(alpha = 0.12f))
            .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text,
            fontSize = 12.sp,
            modifier = Modifier.weight(1f),
            color = MaterialTheme.colorScheme.onSurface,
        )
        IconButton(onClick = onDismissNotice, modifier = Modifier.size(28.dp)) {
            Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(15.dp))
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Chat
// ---------------------------------------------------------------------------------------------

@Composable
private fun ChatTab(
    state: AiUiState,
    onSend: (String) -> Unit,
    onStop: () -> Unit,
    onOpenKeys: () -> Unit,
) {
    var draft by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    LaunchedEffect(state.messages.size, state.messages.lastOrNull()?.text?.length) {
        if (state.messages.isNotEmpty()) listState.scrollToItem(0)
    }

    Column(Modifier.fillMaxSize()) {
        ProviderChip(state = state, onClick = onOpenKeys)

        if (!state.keyConfigured) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 4.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.30f))
                    .clickable(onClick = onOpenKeys)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Key, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(10.dp))
                Text(
                    "${state.provider.label} has no API key yet — tap to add one",
                    fontSize = 12.5.sp,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        if (state.messages.isEmpty()) {
            EmptyState(
                spec = state.provider,
                keyConfigured = state.keyConfigured,
                onPickSuggestion = { draft = it },
                modifier = Modifier.weight(1f),
            )
        } else {
            LazyColumn(
                state = listState,
                reverseLayout = true,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 10.dp, bottom = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(state.messages.reversed(), key = { it.id }) { message ->
                    MessageBubble(message)
                }
            }
        }

        InputBar(
            draft = draft,
            onDraftChange = { draft = it },
            sending = state.sending,
            onSendOrStop = {
                if (state.sending) {
                    onStop()
                } else {
                    val text = draft
                    draft = ""
                    onSend(text)
                }
            },
        )
    }
}

@Composable
private fun ProviderChip(state: AiUiState, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .padding(horizontal = 18.dp, vertical = 2.dp)
            .clip(RoundedCornerShape(50))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StatusDot(configured = state.keyConfigured)
        Spacer(Modifier.width(8.dp))
        Text(
            state.provider.label,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Medium,
        )
        Text("  ·  ", fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            state.model.ifBlank { "choose a model" },
            fontSize = 11.5.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f, fill = false),
        )
    }
}

@Composable
private fun StatusDot(configured: Boolean) {
    Box(
        Modifier
            .size(7.dp)
            .clip(CircleShape)
            .background(if (configured) Color(0xFF34C759) else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
    )
}

@Composable
private fun EmptyState(
    spec: AiProviderSpec,
    keyConfigured: Boolean,
    onPickSuggestion: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth().padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text("Ask anything", fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
        Spacer(Modifier.height(8.dp))
        Text(
            if (keyConfigured) {
                "No AI runs inside MYTHOS. Your own ${spec.label} key sends this request straight " +
                    "from your phone to ${spec.label} — we never see it."
            } else {
                "${spec.label} needs a free API key first. The API keys tab shows exactly where to " +
                    "create one, step by step."
            },
            fontSize = 12.5.sp,
            lineHeight = 18.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(16.dp))
        listOf("What should I watch tonight?", "Summarise my watchlist").forEach { suggestion ->
            Box(
                modifier = Modifier
                    .padding(vertical = 3.dp)
                    .clip(RoundedCornerShape(50))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                    .clickable { onPickSuggestion(suggestion) }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            ) {
                Text(suggestion, fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun MessageBubble(message: AiMessage) {
    val isUser = message.isUser
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(0.88f)
                .clip(
                    if (isUser) RoundedCornerShape(18.dp, 18.dp, 6.dp, 18.dp)
                    else RoundedCornerShape(18.dp, 18.dp, 18.dp, 6.dp),
                )
                .background(
                    brush = when {
                        message.error != null ->
                            SolidColor(MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f))
                        isUser -> AccentBrush
                        else ->
                            SolidColor(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                    },
                )
                .padding(horizontal = 14.dp, vertical = 10.dp),
        ) {
            val body = when {
                message.error != null -> message.error
                message.text.isBlank() && message.streaming -> "Thinking…"
                else -> message.text
            }
            Column {
                Text(
                    body,
                    fontSize = 13.5.sp,
                    lineHeight = 19.sp,
                    color = if (isUser) Color.White else MaterialTheme.colorScheme.onSurface,
                )
                if (message.streaming && message.text.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Box(
                        Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(Azure),
                    )
                }
            }
        }
    }
}

@Composable
private fun InputBar(
    draft: String,
    onDraftChange: (String) -> Unit,
    sending: Boolean,
    onSendOrStop: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        OutlinedTextField(
            value = draft,
            onValueChange = onDraftChange,
            modifier = Modifier.weight(1f),
            placeholder = { Text("Message MYTHOS…", fontSize = 14.sp) },
            maxLines = 5,
            shape = RoundedCornerShape(22.dp),
        )
        Spacer(Modifier.width(10.dp))
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(brush = if (sending) SolidColor(MaterialTheme.colorScheme.error) else AccentBrush)
                .clickable(onClick = onSendOrStop),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                if (sending) Icons.Rounded.Stop else Icons.Rounded.Send,
                contentDescription = if (sending) "Stop" else "Send",
                tint = Color.White,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Keys
// ---------------------------------------------------------------------------------------------

@Composable
private fun KeysTab(state: AiUiState, viewModel: AiChatViewModel) {
    var expandedId by remember { mutableStateOf<String?>(state.providerId) }
    var pickerFor by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.30f),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 8.dp),
        ) {
            Text(
                "MYTHOS doesn't provide any AI or API. Add a key from any provider below — keys are " +
                    "encrypted on this device (Android Keystore) and never uploaded anywhere.",
                fontSize = 11.5.sp,
                lineHeight = 17.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            )
        }

        AiProviders.all.forEach { spec ->
            val isActive = state.providerId == spec.id
            ProviderCard(
                spec = spec,
                expanded = expandedId == spec.id,
                isActive = isActive,
                keySet = state.keySet(spec.id),
                model = if (isActive) {
                    state.model
                } else {
                    state.modelsFor(spec.id).firstOrNull() ?: spec.defaultModel
                },
                models = state.modelsFor(spec.id),
                modelsLoading = state.isLoading(spec.id),
                modelNotice = state.noteFor(spec.id),
                customBaseUrl = state.customBaseUrl,
                onExpand = { expandedId = if (expandedId == spec.id) null else spec.id },
                onActivate = {
                    viewModel.chooseModel(
                        spec,
                        state.modelsFor(spec.id).firstOrNull() ?: spec.defaultModel,
                    )
                },
                onSaveKey = { key -> viewModel.saveKey(spec, key) },
                onModelChange = { id -> viewModel.chooseModel(spec, id) },
                onBaseUrlChange = viewModel::updateCustomBaseUrl,
                onRefreshModels = { viewModel.refreshModels(spec) },
                onOpenPicker = { pickerFor = spec.id },
                onTest = { key, model -> viewModel.testKey(spec, key, model, state.customBaseUrl) },
                onOpenKeyPage = { url ->
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                },
            )
            Spacer(Modifier.height(10.dp))
        }

        Text(
            "No reply at all? Open Diagnostics below — it lists every request the app made, the HTTP " +
                "status the provider returned and the exact error text. Copy it and it is clear whether " +
                "the key, the model or the network is at fault.",
            fontSize = 11.sp,
            lineHeight = 16.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
        )
        Spacer(Modifier.height(10.dp))
        DiagnosticsCard(state = state, viewModel = viewModel)
        Spacer(Modifier.height(26.dp))
    }

    val pickerSpec = pickerFor?.let { id -> AiProviders.all.firstOrNull { it.id == id } }
    if (pickerSpec != null) {
        ModelPickerDialog(
            title = pickerSpec.label,
            models = state.modelsFor(pickerSpec.id),
            selected = if (pickerSpec.id == state.providerId) state.model else "",
            suggestions = pickerSpec.suggestedModels,
            loading = state.isLoading(pickerSpec.id),
            note = state.noteFor(pickerSpec.id),
            onReload = { viewModel.refreshModels(pickerSpec) },
            onPick = { picked ->
                viewModel.chooseModel(pickerSpec, picked)
                pickerFor = null
            },
            onDismiss = { pickerFor = null },
        )
    }
}

@Composable
private fun ProviderCard(
    spec: AiProviderSpec,
    expanded: Boolean,
    isActive: Boolean,
    keySet: Boolean,
    model: String,
    models: List<String>,
    modelsLoading: Boolean,
    modelNotice: String?,
    customBaseUrl: String,
    onExpand: () -> Unit,
    onActivate: () -> Unit,
    onSaveKey: (String) -> Boolean,
    onModelChange: (String) -> Unit,
    onBaseUrlChange: (String) -> Unit,
    onRefreshModels: () -> Unit,
    onOpenPicker: () -> Unit,
    onTest: (String, String) -> Unit,
    onOpenKeyPage: (String) -> Unit,
) {
    var keyDraft by remember(spec.id) { mutableStateOf("") }
    var showKey by remember(spec.id) { mutableStateOf(false) }
    var baseDraft by remember(spec.id) { mutableStateOf(customBaseUrl) }
    val accent = Color(spec.accent)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.32f))
            .border(
                width = if (isActive) 1.5.dp else 1.dp,
                color = if (isActive) accent.copy(alpha = 0.55f)
                else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                shape = RoundedCornerShape(18.dp),
            )
            .animateContentSize()
            .clickable(onClick = onExpand)
            .padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(accent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    spec.label.take(1),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = accent,
                )
            }
            Spacer(Modifier.width(11.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(spec.label, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    if (isActive) {
                        Spacer(Modifier.width(6.dp))
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(50))
                                .background(accent.copy(alpha = 0.16f))
                                .padding(horizontal = 7.dp, vertical = 2.dp),
                        ) {
                            Text("ACTIVE", fontSize = 8.5.sp, fontWeight = FontWeight.Bold, color = accent)
                        }
                    }
                }
                Text(
                    when {
                        keySet && isActive && model.isNotBlank() -> model
                        keySet -> "Key saved"
                        else -> "No key yet"
                    },
                    fontSize = 11.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(
                if (expanded) Icons.Rounded.ArrowDropDown else Icons.Rounded.Add,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        AnimatedVisibility(visible = expanded) {
            Column {
                Spacer(Modifier.height(12.dp))
                Text(spec.freeNote, fontSize = 11.5.sp, lineHeight = 17.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                spec.trainingWarning?.let { warning ->
                    Spacer(Modifier.height(8.dp))
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f),
                        shape = RoundedCornerShape(10.dp),
                    ) {
                        Text(
                            warning,
                            fontSize = 11.sp,
                            lineHeight = 16.sp,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        )
                    }
                }

                if (spec.keyUrl.isNotBlank()) {
                    Spacer(Modifier.height(14.dp))
                    Text("Where to get the key", fontWeight = FontWeight.SemiBold, fontSize = 12.5.sp)
                    Spacer(Modifier.height(6.dp))
                    spec.keySteps.forEachIndexed { index, step ->
                        Row(Modifier.padding(vertical = 2.dp)) {
                            Box(
                                Modifier
                                    .size(16.dp)
                                    .clip(CircleShape)
                                    .background(accent.copy(alpha = 0.18f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text("${index + 1}", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = accent)
                            }
                            Spacer(Modifier.width(8.dp))
                            Text(
                                step,
                                fontSize = 11.5.sp,
                                lineHeight = 16.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(accent.copy(alpha = 0.14f))
                            .clickable { onOpenKeyPage(spec.keyUrl) }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(15.dp), tint = accent)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            spec.keyUrl,
                            fontSize = 11.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = accent,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                Spacer(Modifier.height(14.dp))
                OutlinedTextField(
                    value = keyDraft,
                    onValueChange = { keyDraft = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("API key (${spec.keyPrefixHint})", fontSize = 11.5.sp) },
                    placeholder = { Text("Paste it here", fontSize = 12.sp) },
                    singleLine = true,
                    shape = RoundedCornerShape(13.dp),
                    visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    trailingIcon = {
                        IconButton(onClick = { showKey = !showKey }) {
                            Icon(
                                if (showKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    },
                )

                if (spec.userSuppliedBaseUrl) {
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = baseDraft,
                        onValueChange = { baseDraft = it; onBaseUrlChange(it) },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Base URL", fontSize = 11.5.sp) },
                        placeholder = { Text("https://host/v1", fontSize = 12.sp) },
                        singleLine = true,
                        shape = RoundedCornerShape(13.dp),
                    )
                }

                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PrimaryButton(
                        label = if (keySet) "Replace key" else "Save key",
                        modifier = Modifier.weight(1f),
                        accent = accent,
                    ) {
                        onSaveKey(keyDraft)
                        keyDraft = ""
                    }
                    SecondaryButton(label = "Test", modifier = Modifier.weight(0.6f)) {
                        onTest(keyDraft, model)
                    }
                    if (keySet) {
                        SecondaryButton(label = "Remove", modifier = Modifier.weight(0.7f)) {
                            onSaveKey("")
                            keyDraft = ""
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                Spacer(Modifier.height(12.dp))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Model", fontWeight = FontWeight.SemiBold, fontSize = 12.5.sp)
                    Spacer(Modifier.width(8.dp))
                    if (modelsLoading) {
                        CircularProgressIndicator(modifier = Modifier.size(11.dp), strokeWidth = 1.5.dp, color = accent)
                        Spacer(Modifier.width(6.dp))
                        Text("Loading…", fontSize = 10.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else if (models.isNotEmpty()) {
                        Text("${models.size} available", fontSize = 10.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Spacer(Modifier.weight(1f))
                    IconButton(onClick = onRefreshModels, modifier = Modifier.size(28.dp)) {
                        Icon(
                            Icons.Rounded.Refresh,
                            contentDescription = "Reload model list",
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(13.dp))
                        .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.6f))
                        .border(
                            1.dp,
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                            RoundedCornerShape(13.dp),
                        )
                        .clickable(onClick = onOpenPicker)
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        model.ifBlank { spec.modelHint },
                        fontSize = 12.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = if (model.isBlank()) MaterialTheme.colorScheme.onSurfaceVariant
                        else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    Icon(
                        Icons.Rounded.ArrowDropDown,
                        contentDescription = "Choose model",
                        modifier = Modifier.size(20.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                if (models.isEmpty() && spec.suggestedModels.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        spec.suggestedModels.take(3).forEach { suggestion ->
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(accent.copy(alpha = 0.12f))
                                    .clickable {
                                        if (isActive) {
                                            onModelChange(suggestion)
                                        }
                                    }
                                    .padding(horizontal = 9.dp, vertical = 6.dp),
                            ) {
                                Text(suggestion, fontSize = 10.5.sp, maxLines = 1, color = accent)
                            }
                        }
                    }
                }

                modelNotice?.let { notice ->
                    Spacer(Modifier.height(8.dp))
                    Text(
                        notice,
                        fontSize = 10.5.sp,
                        lineHeight = 15.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Spacer(Modifier.height(12.dp))
                if (isActive) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(13.dp))
                            .background(accent.copy(alpha = 0.14f))
                            .padding(vertical = 11.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(15.dp), tint = accent)
                        Spacer(Modifier.width(6.dp))
                        Text("In use", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = accent)
                    }
                } else {
                    SecondaryButton(label = "Use this provider", modifier = Modifier.fillMaxWidth()) { onActivate() }
                }
            }
        }
    }
}

@Composable
private fun PrimaryButton(
    label: String,
    modifier: Modifier = Modifier,
    accent: Color,
    onClick: () -> Unit,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(accent)
            .clickable(onClick = onClick)
            .padding(vertical = 11.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
    }
}

@Composable
private fun SecondaryButton(
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.75f))
            .clickable(onClick = onClick)
            .padding(vertical = 11.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

// ---------------------------------------------------------------------------------------------
// Model picker
// ---------------------------------------------------------------------------------------------

@Composable
private fun ModelPickerDialog(
    title: String,
    models: List<String>,
    selected: String,
    suggestions: List<String>,
    loading: Boolean,
    note: String?,
    onReload: () -> Unit,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val rows = remember(models, query) {
        val source = if (models.isEmpty()) suggestions else models
        if (query.isBlank()) source else source.filter { it.contains(query, ignoreCase = true) }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.fillMaxWidth().padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("$title models", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                    Spacer(Modifier.weight(1f))
                    if (loading) {
                        CircularProgressIndicator(modifier = Modifier.size(13.dp), strokeWidth = 1.6.dp)
                        Spacer(Modifier.width(10.dp))
                    }
                    IconButton(onClick = onReload, modifier = Modifier.size(28.dp)) {
                        Icon(
                            Icons.Rounded.Refresh,
                            contentDescription = "Reload from provider",
                            modifier = Modifier.size(17.dp),
                        )
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(17.dp))
                    }
                }
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("Search models", fontSize = 13.sp) },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    singleLine = true,
                    shape = RoundedCornerShape(13.dp),
                )
                Spacer(Modifier.height(8.dp))
                if (rows.isEmpty()) {
                    Text(
                        when {
                            loading -> "Loading the model list from $title…"
                            models.isEmpty() -> note?.takeIf { it.isNotBlank() }
                                ?: "No list yet — save the API key for $title and the app fetches it automatically."
                            else -> "Nothing matches “$query”."
                        },
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 16.dp),
                    )
                } else {
                    LazyColumn(Modifier.heightIn(max = 380.dp)) {
                        items(rows, key = { it }) { id ->
                            val isSelected = id == selected
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(11.dp))
                                    .background(
                                        if (isSelected) Azure.copy(alpha = 0.12f) else Color.Transparent,
                                    )
                                    .clickable { onPick(id) }
                                    .padding(horizontal = 10.dp, vertical = 11.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    id,
                                    fontSize = 12.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                if (isSelected) {
                                    Icon(
                                        Icons.Rounded.Check,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                        tint = Azure,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Diagnostics
// ---------------------------------------------------------------------------------------------

/**
 * The answer to "it does nothing". Every request the AI layer makes is recorded with its host, HTTP
 * status, duration and the provider's own error text, so a failure is visible instead of silent.
 */
@Composable
private fun DiagnosticsCard(state: AiUiState, viewModel: AiChatViewModel) {
    val context = LocalContext.current
    var open by remember { mutableStateOf(false) }
    var copied by remember { mutableStateOf(false) }
    val lines = remember(state.logVersion, open) { viewModel.diagnostics() }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.32f))
            .border(
                1.dp,
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                RoundedCornerShape(18.dp),
            )
            .padding(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().clickable { open = !open },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Diagnostics", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            Spacer(Modifier.width(8.dp))
            Text(
                "${lines.size} entries",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.weight(1f))
            Icon(
                if (open) Icons.Rounded.ArrowDropDown else Icons.Rounded.OpenInNew,
                contentDescription = null,
                modifier = Modifier.size(17.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        AnimatedVisibility(visible = open) {
            Column {
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SecondaryButton(label = "Network check", modifier = Modifier.weight(1f)) {
                        viewModel.runNetworkCheck()
                    }
                    SecondaryButton(label = if (copied) "Copied" else "Copy log", modifier = Modifier.weight(1f)) {
                        val text = if (lines.isEmpty()) "(empty)" else lines.joinToString("\n")
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        clipboard?.setPrimaryClip(ClipData.newPlainText("MYTHOS AI diagnostics", text))
                        copied = true
                    }
                    SecondaryButton(label = "Clear", modifier = Modifier.weight(0.6f)) {
                        viewModel.clearDiagnostics()
                        copied = false
                    }
                }
                Spacer(Modifier.height(10.dp))
                Surface(
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.75f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(max = 260.dp)
                            .verticalScroll(rememberScrollState())
                            .padding(10.dp),
                    ) {
                        if (lines.isEmpty()) {
                            Text(
                                "Nothing logged yet. Send a message or tap Test on a provider card and " +
                                    "the request will appear here.",
                                fontSize = 11.sp,
                                lineHeight = 16.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        } else {
                            lines.forEach { line ->
                                Text(
                                    line,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 9.5.sp,
                                    lineHeight = 13.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
                Text(
                    "API keys are never written to this log — only the host, the status code and the " +
                        "provider's error text.",
                    fontSize = 10.sp,
                    lineHeight = 14.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        }
    }
}
