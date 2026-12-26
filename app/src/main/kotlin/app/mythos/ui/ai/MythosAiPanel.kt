package app.mythos.ui.ai

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.mythos.ai.AiMessage
import app.mythos.ai.AiProviderSpec
import app.mythos.ai.AiProviders
import app.mythos.ai.AiChatViewModel

/**
 * The dock orb's only destination: the AI panel.
 *
 * Two tabs — Chat and Setup. Setup is where a key is pasted, and every provider card shows that
 * provider's own console link plus what its free tier gives, so the app never has to guess or host
 * an AI of its own.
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
            PanelHeader(
                title = "MYTHOS AI",
                subtitle = "${state.provider.label} · ${state.model.ifBlank { "মডেল দেওয়া হয়নি" }}",
                tab = tab,
                onTab = { tab = it },
                onDismiss = onDismiss,
            )
            state.notice?.let { notice ->
                NoticeBar(notice, onDismissNotice = viewModel::dismissNotice)
            }
            Box(Modifier.weight(1f)) {
                when (tab) {
                    0 -> ChatTab(
                        state = state,
                        onSend = viewModel::send,
                        onStop = viewModel::stop,
                        onOpenSetup = { tab = 1 },
                    )
                    else -> SetupTab(
                        state = state,
                        viewModel = viewModel,
                    )
                }
            }
        }
    }
}

@Composable
private fun PanelHeader(
    title: String,
    subtitle: String,
    tab: Int,
    onTab: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
                Text(
                    subtitle,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onDismiss) {
                Icon(Icons.Rounded.Close, contentDescription = "বন্ধ করো")
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                .padding(4.dp),
        ) {
            SegmentTab("চ্যাট", selected = tab == 0, Modifier.weight(1f)) { onTab(0) }
            SegmentTab("Key সেটআপ", selected = tab == 1, Modifier.weight(1f)) { onTab(1) }
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun SegmentTab(label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(11.dp))
            .background(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(vertical = 9.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun NoticeBar(text: String, onDismissNotice: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text,
            fontSize = 12.sp,
            modifier = Modifier.weight(1f),
            color = MaterialTheme.colorScheme.onSecondaryContainer,
        )
        IconButton(onClick = onDismissNotice, modifier = Modifier.size(28.dp)) {
            Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(16.dp))
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Chat
// ---------------------------------------------------------------------------------------------

@Composable
private fun ChatTab(
    state: app.mythos.ai.AiUiState,
    onSend: (String) -> Unit,
    onStop: () -> Unit,
    onOpenSetup: () -> Unit,
) {
    var draft by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    LaunchedEffect(state.messages.size, state.messages.lastOrNull()?.text?.length) {
        if (state.messages.isNotEmpty()) listState.scrollToItem(0)
    }

    Column(Modifier.fillMaxSize()) {
        if (!state.keyConfigured) {
            NoKeyCard(spec = state.provider, onOpenSetup = onOpenSetup)
        }
        if (state.messages.isEmpty()) {
            EmptyChatHint(spec = state.provider, keyConfigured = state.keyConfigured)
        } else {
            LazyColumn(
                state = listState,
                reverseLayout = true,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                    start = 20.dp, end = 20.dp, top = 8.dp, bottom = 8.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(state.messages.reversed(), key = { it.id }) { message ->
                    MessageBubble(message)
                }
            }
        }
        if (state.messages.isEmpty()) Spacer(Modifier.weight(1f))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            OutlinedTextField(
                value = draft,
                onValueChange = { draft = it },
                modifier = Modifier.weight(1f),
                placeholder = { Text("কিছু জিজ্ঞেস করো…", fontSize = 14.sp) },
                maxLines = 4,
                shape = RoundedCornerShape(18.dp),
            )
            Spacer(Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(
                        if (state.sending) MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.primary,
                    )
                    .clickable {
                        if (state.sending) {
                            onStop()
                        } else {
                            val text = draft
                            draft = ""
                            onSend(text)
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                if (state.sending) {
                    Icon(Icons.Rounded.Stop, contentDescription = "থামাও", tint = MaterialTheme.colorScheme.onError)
                } else {
                    Icon(Icons.Rounded.Send, contentDescription = "পাঠাও", tint = MaterialTheme.colorScheme.onPrimary)
                }
            }
        }
    }
}

@Composable
private fun NoKeyCard(spec: AiProviderSpec, onOpenSetup: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f))
            .clickable(onClick = onOpenSetup)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Key, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(10.dp))
        Text(
            "${spec.label}-এর API key যোগ করা হয়নি — ট্যাপ করে যোগ করো",
            fontSize = 12.5.sp,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun EmptyChatHint(spec: AiProviderSpec, keyConfigured: Boolean) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("অর্ব", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
        Spacer(Modifier.height(6.dp))
        Text(
            if (keyConfigured) {
                "এই অ্যাপে কোনো নিজস্ব AI নেই — তোমার নিজের key দিয়ে সোজা ${spec.label}-এ রিকোয়েস্ট যাচ্ছে।"
            } else {
                "শুরু করতে ${spec.label}-এর একটা ফ্রি API key দরকার। Key সেটআপ ট্যাবে কোথা থেকে আনবে ধাপে ধাপে লেখা আছে।"
            },
            fontSize = 12.5.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(10.dp))
        Text(
            "উদাহরণ: “আজ কী দেখব?”, “এই সিরিজটা কোন প্ল্যাটফর্মে আছে?”",
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
        )
    }
}

@Composable
private fun MessageBubble(message: AiMessage) {
    val isUser = message.isUser
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.86f)
                .clip(RoundedCornerShape(16.dp))
                .background(
                    when {
                        message.error != null -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f)
                        isUser -> MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                        else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                    },
                )
                .padding(horizontal = 14.dp, vertical = 10.dp),
        ) {
            val body = when {
                message.error != null -> message.error
                message.text.isBlank() && message.streaming -> "…"
                else -> message.text
            }
            Text(body, fontSize = 13.5.sp, lineHeight = 19.sp)
            if (message.streaming && message.text.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                CircularProgressIndicator(
                    modifier = Modifier.size(12.dp),
                    strokeWidth = 1.5.dp,
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Setup
// ---------------------------------------------------------------------------------------------

@Composable
private fun SetupTab(
    state: app.mythos.ai.AiUiState,
    viewModel: AiChatViewModel,
) {
    var expandedId by remember { mutableStateOf<String?>(state.providerId) }
    val context = LocalContext.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
    ) {
        Text(
            "MYTHOS নিজে কোনো AI বা API দেয় না। নিচের যেকোনো একটার key নিয়ে বসাও — " +
                "সব key এই ডিভাইসেই এনক্রিপ্ট হয়ে থাকে (Android Keystore), কোথাও আপলোড হয় না।",
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
        )

        AiProviders.all.forEach { spec ->
            ProviderCard(
                spec = spec,
                expanded = expandedId == spec.id,
                isActive = state.providerId == spec.id,
                keySet = viewModel.storedKey(spec.id).isNotBlank(),
                model = if (state.providerId == spec.id) state.model else spec.defaultModel,
                customBaseUrl = state.customBaseUrl,
                saving = state.sending,
                onExpand = { expandedId = if (expandedId == spec.id) null else spec.id },
                onActivate = {
                    viewModel.selectProvider(spec)
                    viewModel.saveSelection()
                },
                onSaveKey = { key -> viewModel.saveKey(spec, key) },
                onModelChange = viewModel::updateModel,
                onBaseUrlChange = viewModel::updateCustomBaseUrl,
                onTest = { key, model -> viewModel.testKey(spec, key, model, state.customBaseUrl) },
                onOpenKeyPage = { url ->
                    runCatching {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                    }
                },
            )
            Spacer(Modifier.height(10.dp))
        }

        Text(
            "নোট: ফ্রি টিয়ারের সীমা প্রায়ই বদলায় (Groq ১৪ ডিসেম্বর ২০২৬-এ নিজের ফ্রি লিমিট কেটেছে)। " +
                "ফ্রি কোটা শেষ হলে অ্যাপ স্পষ্ট মেসেজ দেখাবে — তখন অন্য provider-এ বদলে নাও।",
            fontSize = 11.5.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
        )
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun ProviderCard(
    spec: AiProviderSpec,
    expanded: Boolean,
    isActive: Boolean,
    keySet: Boolean,
    model: String,
    customBaseUrl: String,
    saving: Boolean,
    onExpand: () -> Unit,
    onActivate: () -> Unit,
    onSaveKey: (String) -> Boolean,
    onModelChange: (String) -> Unit,
    onBaseUrlChange: (String) -> Unit,
    onTest: (String, String) -> Unit,
    onOpenKeyPage: (String) -> Unit,
) {
    var keyDraft by remember(spec.id, expanded) { mutableStateOf("") }
    var showKey by remember(spec.id) { mutableStateOf(false) }
    var modelDraft by remember(spec.id, expanded) { mutableStateOf(model) }
    var baseDraft by remember(spec.id, expanded) { mutableStateOf(customBaseUrl) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
            .border(
                width = if (isActive) 1.5.dp else 1.dp,
                color = if (isActive) MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)
                else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                shape = RoundedCornerShape(16.dp),
            )
            .clickable(onClick = onExpand)
            .padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(
                        when {
                            keySet -> Color(0xFF4CAF50)
                            else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                        },
                    ),
            )
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(spec.label, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                Text(
                    when {
                        isActive && keySet -> "চালু · key সেভ আছে"
                        isActive -> "চালু · key নেই"
                        keySet -> "key সেভ আছে"
                        else -> "key নেই"
                    },
                    fontSize = 11.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (expanded) {
                Icon(Icons.Rounded.Settings, contentDescription = null, modifier = Modifier.size(16.dp))
            } else {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
            }
        }

        if (!expanded) return@Column

        Spacer(Modifier.height(12.dp))
        Text(spec.freeNote, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        spec.trainingWarning?.let { warning ->
            Spacer(Modifier.height(6.dp))
            Text("⚠ $warning", fontSize = 11.5.sp, color = MaterialTheme.colorScheme.error)
        }

        if (spec.keyUrl.isNotBlank()) {
            Spacer(Modifier.height(12.dp))
            Text("Key কোথায় পাবে", fontWeight = FontWeight.SemiBold, fontSize = 12.5.sp)
            Spacer(Modifier.height(4.dp))
            spec.keySteps.forEachIndexed { index, step ->
                Text("${index + 1}. $step", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(2.dp))
            }
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f))
                    .clickable { onOpenKeyPage(spec.keyUrl) }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(8.dp))
                Text(spec.keyUrl, fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }

        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = keyDraft,
            onValueChange = { keyDraft = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("API key (${spec.keyPrefixHint})", fontSize = 12.sp) },
            placeholder = { Text("এখানে পেস্ট করো", fontSize = 12.sp) },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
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
                label = { Text("Base URL", fontSize = 12.sp) },
                placeholder = { Text("https://host/v1", fontSize = 12.sp) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
            )
        }

        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = modelDraft,
            onValueChange = { modelDraft = it; onModelChange(it) },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("মডেল", fontSize = 12.sp) },
            placeholder = { Text(spec.modelHint, fontSize = 12.sp) },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
        )
        if (spec.suggestedModels.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                spec.suggestedModels.take(3).forEach { suggestion ->
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(9.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f))
                            .clickable { modelDraft = suggestion; onModelChange(suggestion) }
                            .padding(horizontal = 8.dp, vertical = 5.dp),
                    ) {
                        Text(suggestion, fontSize = 10.5.sp, maxLines = 1)
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ActionChip(
                label = if (keySet) "Key বদলাও" else "Key সেভ করো",
                primary = true,
                modifier = Modifier.weight(1f),
            ) {
                onSaveKey(keyDraft)
                keyDraft = ""
            }
            ActionChip(label = "টেস্ট", primary = false, modifier = Modifier.weight(1f)) {
                onTest(keyDraft, modelDraft)
            }
            if (keySet) {
                ActionChip(label = "মুছো", primary = false, modifier = Modifier.weight(0.7f)) {
                    onSaveKey("")
                    keyDraft = ""
                }
            }
        }

        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            ActionChip(
                label = if (isActive) "✓ এই provider চালু" else "এটাই ব্যবহার করো",
                primary = !isActive,
                modifier = Modifier.weight(1f),
                enabled = !isActive,
            ) { onActivate() }
        }
    }
}

@Composable
private fun ActionChip(
    label: String,
    primary: Boolean,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(11.dp))
            .background(
                when {
                    !enabled -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                    primary -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.surfaceVariant
                },
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (label.startsWith("✓")) {
                Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(4.dp))
            }
            Text(
                label.removePrefix("✓ "),
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = when {
                    !enabled -> MaterialTheme.colorScheme.onSurfaceVariant
                    primary -> MaterialTheme.colorScheme.onPrimary
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
        }
    }
}
