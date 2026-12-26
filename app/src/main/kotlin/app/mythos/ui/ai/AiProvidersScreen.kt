package app.mythos.ui.ai

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.mythos.ai.AiChatViewModel
import app.mythos.ai.AiUiState
import app.mythos.ai.domain.AiProviderSpec
import app.mythos.ai.domain.AiProviders

/**
 * Settings → AI & API keys.
 *
 * One list, every provider, every key field visible at once — no accordions to hunt through. Each
 * row shows the state of that key in plain words ("3 models from your key"), its own remaining
 * quota when the provider publishes one, and the result of the last save or probe on the same row,
 * so a key can never appear to vanish.
 */
@Composable
fun AiProvidersScreen(
    onBack: () -> Unit,
    viewModel: AiChatViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current

    // One card open at a time, and the provider in use starts open: the eight cards used to be
    // eight fully expanded panels, ~1 400dp of scrolling for eight rows of information.
    var expandedId by rememberSaveable { mutableStateOf<String?>(null) }
    var touched by rememberSaveable { mutableStateOf(false) }
    var filterName by rememberSaveable { mutableStateOf(Filter.ALL.name) }
    val filter = runCatching { Filter.valueOf(filterName) }.getOrDefault(Filter.ALL)
    val openId = if (touched) expandedId else state.providerId.takeIf { state.isKeyed(it) }
    val toggle: (String) -> Unit = { id ->
        touched = true
        expandedId = if (openId == id) null else id
    }
    val problems = AiProviders.all.filter {
        state.isKeyed(it.id) &&
            state.keyMessageFor(it.id)?.contains("balance", ignoreCase = true) == true
    }
    val subtitle = buildString {
        append("${state.keyed.size} connected")
        append(" · ")
        if (problems.isEmpty()) append("keys never leave this phone")
        else append("${problems.size} need${if (problems.size == 1) "s" else ""} attention")
    }

    // Every other full-screen destination pads the system bars itself (SettingsScreen,
    // PluginsScreen); without this the back arrow and the title sit under the status bar.
    BoxWithConstraints(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        val wide = maxWidth >= 840.dp
        Column(Modifier.fillMaxSize().padding(horizontal = if (wide) 24.dp else 14.dp)) {
            // 48dp: the arrow was 34dp — under the touch target — and it shared its row with a
            // 120dp "Refresh models" button, which is why the screen opened looking crowded. The
            // global refresh is an icon at the trailing edge now, and the title gets its room.
            Row(
                Modifier.fillMaxWidth().padding(top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Rounded.ArrowBack, contentDescription = "Back", modifier = Modifier.size(20.dp))
                }
                Column(Modifier.weight(1f)) {
                    Text("AI & API keys", fontWeight = FontWeight.SemiBold, fontSize = 16.5.sp)
                    Text(
                        subtitle,
                        fontSize = 10.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = { viewModel.refreshAll() }, modifier = Modifier.size(44.dp)) {
                    Icon(
                        Icons.Rounded.Refresh,
                        contentDescription = "Refresh models",
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Spacer(Modifier.height(8.dp))
            LazyColumn(
                modifier = Modifier.fillMaxSize().widthIn(max = if (wide) 900.dp else 2000.dp),
                contentPadding = PaddingValues(bottom = 30.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item("filters") {
                    FilterRow(
                        selected = filter,
                        all = AiProviders.all.size,
                        connected = state.keyed.size,
                        attention = problems.size,
                        onPick = { filterName = it.name },
                    )
                }

                val inUse = AiProviders.all.filter { it.id == state.providerId && state.isKeyed(it.id) }
                val attention = if (filter == Filter.ALL) problems else emptyList()
                val connected = AiProviders.all.filter {
                    it.id != state.providerId && state.isKeyed(it.id) && it !in problems
                }
                val idle = AiProviders.all.filter { !state.isKeyed(it.id) }
                val openLink: (String) -> Unit = { url ->
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                }

                if (filter != Filter.ATTENTION && inUse.isNotEmpty()) {
                    item("h-use") { SectionLabel("In use") }
                    items(inUse, key = { "use-${it.id}" }) { spec ->
                        KeyRow(spec, state, viewModel, expanded = openId == spec.id,
                            onToggle = { toggle(spec.id) }, onOpenLink = openLink)
                    }
                }
                if (attention.isNotEmpty()) {
                    item("h-attn") { SectionLabel("Needs attention") }
                    items(attention, key = { "attn-${it.id}" }) { spec ->
                        KeyRow(spec, state, viewModel, expanded = openId == spec.id,
                            onToggle = { toggle(spec.id) }, onOpenLink = openLink)
                    }
                }
                if (filter != Filter.ATTENTION && connected.isNotEmpty()) {
                    item("h-con") { SectionLabel("Connected") }
                    items(connected, key = { "con-${it.id}" }) { spec ->
                        KeyRow(spec, state, viewModel, expanded = openId == spec.id,
                            onToggle = { toggle(spec.id) }, onOpenLink = openLink)
                    }
                }
                if (filter == Filter.ALL && idle.isNotEmpty()) {
                    item("h-idle") { SectionLabel("Not connected") }
                    items(idle, key = { "idle-${it.id}" }) { spec ->
                        KeyRow(spec, state, viewModel, expanded = openId == spec.id,
                            onToggle = { toggle(spec.id) }, onOpenLink = openLink)
                    }
                }

                // The paragraph that used to sit above everything, kept as a footnote where it
                // belongs — the one fact that changes how people add keys.
                item("free") {
                    Text(
                        "Quota is counted per account, not per key: a second key only adds room when it " +
                            "comes from a different account or project. Free: Groq · Gemini · Z.ai · " +
                            "OpenRouter · Cerebras trial.",
                        fontSize = 9.5.sp,
                        lineHeight = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                        modifier = Modifier.padding(horizontal = 2.dp, vertical = 2.dp),
                    )
                }

                item("diag") { AiDiagnosticsCard(state = state, viewModel = viewModel) }
            }
        }
    }
}

@Composable
private fun KeyRow(
    spec: AiProviderSpec,
    state: AiUiState,
    viewModel: AiChatViewModel,
    expanded: Boolean = true,
    onToggle: (() -> Unit)? = null,
    onOpenLink: (String) -> Unit,
) {
    // Closed is a row, not a panel: logo, name, what state it is in, and a chevron. Everything
    // below — key field, buttons, steps, quota — only exists once the row is opened.
    if (!expanded) {
        ProviderRow(spec = spec, state = state, onOpen = { onToggle?.invoke() })
        return
    }
    val accent = Color(spec.accent)
    val keyed = state.isKeyed(spec.id)
    val models = state.modelsFor(spec.id)
    var keyDraft by remember(spec.id) { mutableStateOf("") }
    var showKey by remember(spec.id) { mutableStateOf(false) }
    var showSteps by remember(spec.id) { mutableStateOf(false) }
    // The key field is not furniture. It sits closed behind one button, and opens when a key is
    // actually being added: an always-open text field under every provider is most of what made
    // this page read as a wall of forms.
    var addingKey by remember(spec.id) { mutableStateOf(false) }

    val message = state.keyMessageFor(spec.id)

    Column(
        Modifier
            .aiCard(
                borderColor = if (keyed) accent.copy(alpha = 0.45f) else null,
                borderWidth = if (keyed) 1.5.dp else 1.dp,
            ),
    ) {
        Row(
            modifier = if (onToggle != null) {
                Modifier.fillMaxWidth().clickable { onToggle() }
            } else {
                Modifier.fillMaxWidth()
            },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ProviderAvatar(spec, size = 30)
            Spacer(Modifier.width(9.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(spec.label, fontWeight = FontWeight.SemiBold, fontSize = 12.5.sp)
                    if (spec.requiresBilling) {
                        Spacer(Modifier.width(6.dp))
                        Tag("BILLING", AiWarn)
                    }
                }
                Text(
                    when {
                        !keyed -> "No key yet"
                        models.isEmpty() -> "Key saved"
                        state.isLive(spec.id) -> "${models.size} models from your key"
                        else -> "${models.size} suggested · tap Refresh"
                    },
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (state.isLoading(spec.id)) {
                CircularProgressIndicator(modifier = Modifier.size(11.dp), strokeWidth = 1.4.dp, color = accent)
                Spacer(Modifier.width(6.dp))
            }
            // A stored key is not a working provider. The dot follows what actually happened.
            val health = state.healthOf(spec.id)
            StatusDot(
                when {
                    !keyed -> DotState.IDLE
                    health.hasFailed -> DotState.WARN
                    health.isHealthy -> DotState.OK
                    else -> DotState.IDLE
                },
                size = 7,
            )
        }

        // Every key this provider holds, in slot order. The one in use is labelled by activeSlot,
        // which is whichever key answered last — not row 0.
        val storedKeys = remember(state.keyRevision) { viewModel.keysFor(spec.id) }
        if (storedKeys.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            storedKeys.forEachIndexed { index, stored ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "Key ${index + 1}",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = accent,
                    )
                    Spacer(Modifier.width(7.dp))
                    Text(
                        maskKey(stored),
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    // Slot 0 is not necessarily the key in use: the engine starts from whichever
                    // key answered last, so the label has to follow that, not the row number.
                    val inUse = index == viewModel.activeSlotFor(spec.id)
                    val keyLimit = state.limitFor(spec.id, index)
                    Text(
                        buildString {
                            append(if (inUse) "in use" else "standby")
                            // A key's own remaining quota, straight from its last response.
                            keyLimit?.requestsRemaining?.let { append(" · $it left") }
                        },
                        fontSize = 10.sp,
                        color = if (inUse) AiOk else AiWarn,
                    )
                    if (storedKeys.size > 1) {
                        Spacer(Modifier.width(4.dp))
                        // Was a 20x16dp glyph. Removing the wrong key because the target was tiny
                        // is exactly the bug this row already had once.
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { viewModel.removeKeyAt(spec, index) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Rounded.Close,
                                contentDescription = "Remove key ${index + 1}",
                                modifier = Modifier.size(15.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }

        // One row of actions, and the field only when it is needed.
        Spacer(Modifier.height(8.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SecondaryButton(
                label = "Test",
                modifier = Modifier.weight(1f),
                // Never test with a guessed id: a 404 from a model that does not exist reads as
                // "your key is bad", which is the opposite of what this button is for.
                enabled = keyed || keyDraft.isNotBlank(),
            ) {
                viewModel.testProvider(
                    spec = spec,
                    key = keyDraft,
                    model = if (state.isLive(spec.id)) models.firstOrNull().orEmpty() else spec.defaultModel,
                )
            }
            if (keyed) {
                SecondaryButton(label = "Reload", modifier = Modifier.weight(1f)) {
                    viewModel.refreshModels(spec)
                }
                SecondaryButton(
                    label = if (addingKey) "Cancel" else "Add key",
                    modifier = Modifier.weight(1f),
                ) {
                    addingKey = !addingKey
                    if (!addingKey) keyDraft = ""
                }
            }
        }

        AnimatedVisibility(visible = !keyed || addingKey) {
            Column {
                Spacer(Modifier.height(7.dp))
                OutlinedTextField(
                    value = keyDraft,
                    onValueChange = { keyDraft = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("API key (${spec.keyPrefixHint})", fontSize = 10.5.sp) },
                    placeholder = {
                        Text(
                            if (keyed) "Paste another key to add it to the pool" else "Paste here",
                            fontSize = 11.sp,
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(11.dp),
                    visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    trailingIcon = {
                        IconButton(onClick = { showKey = !showKey }, modifier = Modifier.size(32.dp)) {
                            Icon(
                                if (showKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = null,
                                modifier = Modifier.size(15.dp),
                            )
                        }
                    },
                )

                if (spec.userSuppliedBaseUrl) {
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(
                        // Bound to the state, not to a remember seeded at first composition: the
                        // stored URL arrives from the repository a moment later, so the field used
                        // to look empty.
                        value = state.customBaseUrl,
                        onValueChange = { viewModel.updateCustomBaseUrl(it) },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Base URL", fontSize = 10.5.sp) },
                        placeholder = { Text("https://host/v1", fontSize = 11.sp) },
                        singleLine = true,
                        shape = RoundedCornerShape(11.dp),
                    )
                }

                Spacer(Modifier.height(7.dp))
                PrimaryButton(
                    label = if (keyed) "Add this key" else "Save key",
                    accent = accent,
                    modifier = Modifier.fillMaxWidth(),
                    // An empty box must never overwrite or clear a key that is already stored, and a
                    // refused add (duplicate, pool full, keystore failure) must not silently eat the
                    // text the user pasted.
                    enabled = keyDraft.isNotBlank(),
                ) {
                    if (keyDraft.isNotBlank()) {
                        val stored = if (keyed) {
                            viewModel.addKey(spec, keyDraft)
                        } else {
                            viewModel.saveKey(spec, keyDraft)
                        }
                        if (stored) {
                            keyDraft = ""
                            addingKey = false
                        }
                    }
                }
            }
        }

        // One status line for this provider. `notes` had been dead state — the view model wrote the
        // model count and list failures into it and no composable read them — and drawing both it
        // and `keyMessages` put two lines on screen that usually said the same thing.
        (message ?: state.notes[spec.id])?.takeIf { it.isNotBlank() }?.let { line ->
            Spacer(Modifier.height(5.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    if (line.contains("✓")) Icons.Rounded.Check else Icons.Rounded.Warning,
                    contentDescription = null,
                    modifier = Modifier.size(12.dp),
                    tint = if (line.contains("✓")) AiOk else AiWarn,
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    line,
                    fontSize = 10.sp,
                    lineHeight = 14.sp,
                    color = if (line.contains("✓")) AiOk else AiWarn,
                )
            }
        }

        if (keyed && !state.keyIsEncrypted(spec.id)) {
            Spacer(Modifier.height(4.dp))
            Text(
                "Stored in this app's private storage — the device keystore could not encrypt on this phone.",
                fontSize = 9.sp,
                lineHeight = 13.sp,
                color = AiWarn,
            )
        }

        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            // Remaining, never "used": the provider sends what is left in every response.
            val providerLimit = state.limitFor(spec.id)?.takeIf { it.hasData }
            // No subtraction when the provider said nothing. "ceiling minus what this phone sent"
            // was not a quota: the ceiling is per key and per provider window, the counter is per
            // device since local midnight, and a key used in a browser makes the two disagree.
            Text(
                when {
                    providerLimit != null -> providerLimit.summary()
                    spec.freeDailyLimit != null -> {
                        val keys = viewModel.keyCountFor(spec.id).coerceAtLeast(1)
                        val sent = state.usedToday(spec.id)
                        "remaining unknown — no quota headers · ≈${spec.freeDailyLimit}/day per key" +
                            (if (keys > 1) " ($keys keys)" else "") +
                            (if (sent > 0) " · $sent sent from this phone" else "")
                    }
                    else -> "remaining unknown — this provider sends no quota headers"
                },
                fontSize = 9.5.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.weight(1f))
            Box(
                Modifier
                    .clip(RoundedCornerShape(50))
                    .clickable { showSteps = !showSteps }
                    .padding(horizontal = 7.dp, vertical = 3.dp),
            ) {
                Text(
                    if (showSteps) "hide steps" else "where to get the key",
                    fontSize = 9.5.sp,
                    color = accent,
                )
            }
            if (spec.keyUrl.isNotBlank()) {
                IconButton(onClick = { onOpenLink(spec.keyUrl) }, modifier = Modifier.size(24.dp)) {
                    Icon(
                        Icons.Rounded.OpenInNew,
                        contentDescription = "Open console",
                        modifier = Modifier.size(12.dp),
                        tint = accent,
                    )
                }
            }
        }

        AnimatedVisibility(visible = showSteps) {
            Column(Modifier.padding(top = 4.dp)) {
                Text(spec.freeNote, fontSize = 10.sp, lineHeight = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                spec.trainingWarning?.let { warning ->
                    Spacer(Modifier.height(5.dp))
                    Text(warning, fontSize = 9.5.sp, lineHeight = 13.sp, color = AiWarn)
                }
                Spacer(Modifier.height(5.dp))
                spec.keySteps.forEachIndexed { index, step ->
                    Row(Modifier.padding(vertical = 1.dp)) {
                        Text("${index + 1}.", fontSize = 9.5.sp, color = accent, modifier = Modifier.width(14.dp))
                        Text(step, fontSize = 9.5.sp, lineHeight = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                if (models.isNotEmpty()) {
                    Spacer(Modifier.height(5.dp))
                    Text(
                        models.take(6).joinToString("  ·  ") +
                            if (state.isLive(spec.id)) "" else "   (suggested — not from your key yet)",
                        fontSize = 9.sp,
                        lineHeight = 13.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun Tag(text: String, color: Color) {
    Box(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = 0.16f))
            .padding(horizontal = 6.dp, vertical = 2.dp),
    ) {
        Text(text, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.2.sp, color = color)
    }
}

/** `gsk_1234…9abc` — enough to tell two keys apart, not enough to use one. */
private fun maskKey(value: String): String {
    val v = value.trim()
    // Four and four was eight characters of a credential on screen and in any screenshot of it.
    // Two and two is enough to tell two keys apart.
    if (v.length <= 12) return "••••••"
    return v.take(2) + "••••••" + v.takeLast(2)
}

/** Which slice of the provider list is on screen. Three chips, no hidden state. */
private enum class Filter { ALL, CONNECTED, ATTENTION }

@Composable
private fun FilterRow(
    selected: Filter,
    all: Int,
    connected: Int,
    attention: Int,
    onPick: (Filter) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        FilterPill("All $all", selected == Filter.ALL) { onPick(Filter.ALL) }
        FilterPill("Connected $connected", selected == Filter.CONNECTED) { onPick(Filter.CONNECTED) }
        // Only offered when something is actually wrong: an empty "Needs attention 0" chip is
        // noise on the one screen that is supposed to be calm.
        if (attention > 0) {
            FilterPill("Needs attention $attention", selected == Filter.ATTENTION) {
                onPick(Filter.ATTENTION)
            }
        }
    }
}

@Composable
private fun FilterPill(text: String, on: Boolean, onClick: () -> Unit) {
    val accent = MaterialTheme.colorScheme.primary
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(15.dp))
            .background(
                if (on) accent.copy(alpha = 0.18f)
                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.30f),
            )
            .border(
                1.dp,
                if (on) accent.copy(alpha = 0.50f)
                else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.30f),
                RoundedCornerShape(15.dp),
            )
            .clickable(onClick = onClick)
            .heightIn(min = 40.dp)
            .padding(horizontal = 11.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            color = if (on) accent else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text,
        fontSize = 9.5.sp,
        letterSpacing = 0.7.sp,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
        modifier = Modifier.padding(start = 2.dp, top = 8.dp, bottom = 1.dp),
    )
}

/**
 * A provider, closed. The state of the key is a word on the right — ready, top up, add key — so the
 * screen answers "is anything wrong" without opening anything.
 */
@Composable
private fun ProviderRow(spec: AiProviderSpec, state: AiUiState, onOpen: () -> Unit) {
    val accent = Color(spec.accent)
    val keyed = state.isKeyed(spec.id)
    val models = state.modelsFor(spec.id)
    val message = state.keyMessageFor(spec.id)
    val noCredit = message?.contains("balance", ignoreCase = true) == true
    val health = state.healthOf(spec.id)

    val meta = when {
        !keyed -> "no key yet"
        noCredit -> "key accepted · balance empty"
        models.isEmpty() -> "key saved · no models listed yet"
        spec.id == state.providerId ->
            "${models.size} models · " +
                (state.infoFor(state.model)?.label?.takeIf { it.isNotBlank() } ?: state.model)
        else -> "${models.size} models"
    }
    val statusText = when {
        !keyed -> "add key"
        noCredit -> "top up"
        health.hasFailed -> "failing"
        else -> "ready"
    }
    val statusColor = when {
        !keyed -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
        noCredit || health.hasFailed -> AiWarn
        else -> AiOk
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.28f))
            .border(
                1.dp,
                if (keyed) accent.copy(alpha = if (noCredit) 0.28f else 0.38f)
                else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.30f),
                RoundedCornerShape(14.dp),
            )
            .clickable(onClick = onOpen)
            .heightIn(min = 48.dp)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ProviderAvatar(spec, size = 24)
        Spacer(Modifier.width(9.dp))
        Column(Modifier.weight(1f)) {
            Text(spec.label, fontWeight = FontWeight.SemiBold, fontSize = 12.5.sp, maxLines = 1)
            Text(
                meta,
                fontSize = 10.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (state.isLoading(spec.id)) {
            CircularProgressIndicator(
                modifier = Modifier.size(11.dp),
                strokeWidth = 1.4.dp,
                color = accent,
            )
            Spacer(Modifier.width(6.dp))
        }
        Text(statusText, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = statusColor)
        Spacer(Modifier.width(5.dp))
        Icon(
            Icons.Rounded.KeyboardArrowDown,
            contentDescription = if (keyed) "Open ${spec.label}" else "Add a ${spec.label} key",
            modifier = Modifier.size(16.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
        )
    }
}
