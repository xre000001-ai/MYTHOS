package app.mythos.ui.ai

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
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
 * One list, every provider, one card open at a time. A closed row answers "is anything wrong"
 * in a single word; an open card holds the keys, the three actions that act on them, and one
 * status line. The card is never wider than a sheet on a tablet: the same screen used to stretch
 * 10sp text across 1 200px of glass, which is most of why it read as cheap.
 */
@Composable
fun AiProvidersScreen(
    onBack: () -> Unit,
    viewModel: AiChatViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    // No BoxWithConstraints here: that wrapper adds a subcomposition around the whole screen and
    // re-measures every child when the window changes. The only thing it was used for was a
    // max-width, which the list enforces itself.

    // One card open at a time, and NOTHING is open on arrival: the provider in use used to open
    // itself, so the first thing the screen did was show a form nobody had asked for. A list of
    // eight rows is the answer to "what is my state"; opening one is a choice.
    var expandedId by rememberSaveable { mutableStateOf<String?>(null) }
    var filterName by rememberSaveable { mutableStateOf(Filter.ALL.name) }
    val filter = runCatching { Filter.valueOf(filterName) }.getOrDefault(Filter.ALL)
    val openId = expandedId
    val toggle: (String) -> Unit = { id ->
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
    Box(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        Column(Modifier.fillMaxSize().padding(horizontal = 14.dp)) {
            Row(
                Modifier.fillMaxWidth().padding(top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // 48dp: the arrow was 34dp — under the touch target — and it shared its row with a
                // 120dp "Refresh models" button. Tint is explicit: nothing in this screen inherits
                // a content colour, and the default one is black on a black canvas.
                IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                    Icon(
                        Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        modifier = Modifier.size(21.dp),
                        tint = MaterialTheme.colorScheme.onSurface,
                    )
                }
                Spacer(Modifier.width(2.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        "AI & API keys",
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 17.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        subtitle,
                        fontSize = 11.sp,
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

            Spacer(Modifier.height(10.dp))
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.TopCenter) {
                // 620dp is a column of text at a reading width. Wider than that and the trailing
                // word of each row ("ready", "add key") floats a hand-width away from the row it
                // belongs to.
                LazyColumn(
                    modifier = Modifier.fillMaxHeight().widthIn(max = 620.dp),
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
                        item("h-use") { SectionLabel("In use", inUse.size) }
                        items(inUse, key = { "use-${it.id}" }) { spec ->
                            KeyRow(spec, state, viewModel, expanded = openId == spec.id,
                                onToggle = { toggle(spec.id) }, onOpenLink = openLink)
                        }
                    }
                    if (attention.isNotEmpty()) {
                        item("h-attn") { SectionLabel("Needs attention", attention.size) }
                        items(attention, key = { "attn-${it.id}" }) { spec ->
                            KeyRow(spec, state, viewModel, expanded = openId == spec.id,
                                onToggle = { toggle(spec.id) }, onOpenLink = openLink)
                        }
                    }
                    if (filter != Filter.ATTENTION && connected.isNotEmpty()) {
                        item("h-con") { SectionLabel("Connected", connected.size) }
                        items(connected, key = { "con-${it.id}" }) { spec ->
                            KeyRow(spec, state, viewModel, expanded = openId == spec.id,
                                onToggle = { toggle(spec.id) }, onOpenLink = openLink)
                        }
                    }
                    if (filter == Filter.ALL && idle.isNotEmpty()) {
                        item("h-idle") { SectionLabel("Not connected", idle.size) }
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
                                "comes from a different account or project. Free tiers: Groq · Gemini · Z.ai · " +
                                "Mistral · OpenRouter's free models · Cerebras trial.",
                            fontSize = 10.sp,
                            lineHeight = 14.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                            modifier = Modifier.padding(start = 2.dp, end = 2.dp, top = 4.dp, bottom = 2.dp),
                        )
                    }

                    // Google's own web results, when the user brings a key. The row is at the end
                    // because it is optional: everything above it makes the assistant work.
                    item("gsearch") { GoogleSearchCard(state = state, viewModel = viewModel) }

                    item("diag") { AiDiagnosticsCard(state = state, viewModel = viewModel) }
                }
            }
        }
    }
}

/**
 * Google Custom Search, optional.
 *
 * Google's search page answers a script with a JavaScript shell that contains no results — measured,
 * 93 KB of it and not one result link — so the only honest way to ask Google itself is its Custom
 * Search API, and that needs a key and an engine id of the user's own. Without them the assistant
 * searches Google's news index, Bing, Wikipedia and IMDb, which is why this card is optional and
 * says so.
 */
@Composable
private fun GoogleSearchCard(state: AiUiState, viewModel: AiChatViewModel) {
    val configured = state.googleSearchKey.isNotBlank() && state.googleSearchCx.isNotBlank()
    var keyDraft by rememberSaveable { mutableStateOf(state.googleSearchKey) }
    var cxDraft by rememberSaveable { mutableStateOf(state.googleSearchCx) }
    var opened by rememberSaveable { mutableStateOf(false) }
    val accent = MaterialTheme.colorScheme.primary
    val muted = MaterialTheme.colorScheme.onSurfaceVariant

    // The saved value lands after the first frame (it comes from DataStore), so the fields are
    // refreshed when it arrives — otherwise the card would open empty over a configured pair.
    LaunchedEffect(state.googleSearchKey, state.googleSearchCx) {
        if (!opened) {
            keyDraft = state.googleSearchKey
            cxDraft = state.googleSearchCx
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .aiCard()
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    "Google Search",
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    if (configured) "Google first, then Google News, Bing, Wikipedia" else
                        "Optional · without a key the assistant uses Google News, Bing, Wikipedia and IMDb",
                    fontSize = 10.5.sp,
                    lineHeight = 14.sp,
                    color = if (configured) accent.copy(alpha = 0.9f) else muted,
                )
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { opened = !opened }
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            ) {
                Text(
                    if (opened) "Close" else if (configured) "Edit" else "Add",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = accent,
                )
            }
        }
        AnimatedVisibility(visible = opened) {
            Column {
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = keyDraft,
                    onValueChange = { keyDraft = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("API key", fontSize = 11.sp) },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    visualTransformation = PasswordVisualTransformation(),
                )
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = cxDraft,
                    onValueChange = { cxDraft = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Search engine id (cx)", fontSize = 11.sp) },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                )
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(accent.copy(alpha = 0.16f))
                            .clickable {
                                viewModel.setGoogleSearch(keyDraft, cxDraft)
                                opened = false
                            }
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                    ) {
                        Text("Save", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = accent)
                    }
                    Spacer(Modifier.width(8.dp))
                    if (configured) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    keyDraft = ""
                                    cxDraft = ""
                                    viewModel.setGoogleSearch("", "")
                                    opened = false
                                }
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                        ) {
                            Text("Clear", fontSize = 11.5.sp, color = muted)
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    "console.cloud.google.com → enable Custom Search API → key. " +
                        "programmablesearchengine.google.com → your engine's cx. Free tier: 100 searches a day.",
                    fontSize = 9.5.sp,
                    lineHeight = 13.sp,
                    color = muted.copy(alpha = 0.8f),
                )
            }
        }
    }
}

/**
 * A row, or the card behind it.
 *
 * Closed is a row, not a panel: logo, name, what state it is in, and a chevron. Everything below —
 * key field, buttons, steps, quota — only exists once the row is opened, and the card fades and
 * slides in over 160ms instead of appearing between two frames.
 */
@Composable
private fun KeyRow(
    spec: AiProviderSpec,
    state: AiUiState,
    viewModel: AiChatViewModel,
    expanded: Boolean = true,
    onToggle: (() -> Unit)? = null,
    onOpenLink: (String) -> Unit,
) {
    if (!expanded) {
        ProviderRow(spec = spec, state = state, onOpen = { onToggle?.invoke() })
        return
    }
    ExpandedKeyCard(
        spec = spec,
        state = state,
        viewModel = viewModel,
        onToggle = onToggle,
        onOpenLink = onOpenLink,
    )
}

@Composable
private fun ExpandedKeyCard(
    spec: AiProviderSpec,
    state: AiUiState,
    viewModel: AiChatViewModel,
    onToggle: (() -> Unit)?,
    onOpenLink: (String) -> Unit,
) {
    val accent = Color(spec.accent)
    val keyed = state.isKeyed(spec.id)
    val models = state.modelsFor(spec.id)
    var keyDraft by remember(spec.id) { mutableStateOf("") }
    var showKey by remember(spec.id) { mutableStateOf(false) }
    var showSteps by remember(spec.id) { mutableStateOf(false) }
    // The key field is not furniture. It sits closed behind one button, and opens when a key is
    // actually being added.
    var addingKey by remember(spec.id) { mutableStateOf(false) }

    val message = state.keyMessageFor(spec.id)
    val text = MaterialTheme.colorScheme.onSurface
    val muted = MaterialTheme.colorScheme.onSurfaceVariant

    // The card exists the frame it is asked for; a 160ms fade keeps that from looking like a
    // glitch on a screen where the row it replaced was a fiftieth of its height.
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    val appear by animateFloatAsState(
        targetValue = if (shown) 1f else 0f,
        animationSpec = tween(durationMillis = 160, easing = LinearOutSlowInEasing),
        label = "key-card-in",
    )
    val chevron by animateFloatAsState(
        targetValue = if (shown) 180f else 0f,
        animationSpec = tween(durationMillis = 200, easing = LinearOutSlowInEasing),
        label = "key-card-chevron",
    )

    Column(
        Modifier
            .graphicsLayer { alpha = appear }
            .aiCard(borderColor = if (keyed) accent.copy(alpha = 0.45f) else null),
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
                    Text(spec.label, fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp, color = text)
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
                        else -> "${models.size} suggested · tap Reload"
                    },
                    fontSize = 10.5.sp,
                    color = muted,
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
            // The card is open, so its chevron points up — and it turns rather than jumps, the
            // same 200ms as the card's own fade.
            Spacer(Modifier.width(4.dp))
            Icon(
                Icons.Rounded.KeyboardArrowDown,
                contentDescription = "Close ${spec.label}",
                modifier = Modifier.size(17.dp).graphicsLayer { rotationZ = chevron },
                tint = muted.copy(alpha = 0.8f),
            )
        }

        // Every key this provider holds, in slot order. The one in use is labelled by activeSlot,
        // which is whichever key answered last — not row 0.
        val storedKeys = remember(state.keyRevision) { viewModel.keysFor(spec.id) }
        if (storedKeys.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            storedKeys.forEachIndexed { index, stored ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "Key ${index + 1}",
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = accent,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        maskKey(stored),
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        color = muted,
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
                        fontSize = 10.5.sp,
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
                                tint = muted,
                            )
                        }
                    }
                }
            }
        }

        if (keyed) {
            // One row of actions for a provider that already holds a key. An unkeyed provider gets
            // no Test button at all: saving already fetches the model list with the key, so a
            // full-width "Test" over an empty field was a dead bar pretending to be a feature.
            Spacer(Modifier.height(10.dp))
            Hairline()
            Spacer(Modifier.height(10.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SecondaryButton(label = "Test", modifier = Modifier.weight(1f)) {
                    // Never test with a guessed id: a 404 from a model that does not exist reads
                    // as "your key is bad", which is the opposite of what this button is for.
                    viewModel.testProvider(
                        spec = spec,
                        key = keyDraft,
                        model = if (state.isLive(spec.id)) models.firstOrNull().orEmpty() else spec.defaultModel,
                    )
                }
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
                Spacer(Modifier.height(if (keyed) 8.dp else 10.dp))
                KeyField(
                    draft = keyDraft,
                    onDraft = { keyDraft = it },
                    hint = spec.keyPrefixHint,
                    placeholder = if (keyed) "Paste another key to add it to the pool" else "Paste the key here",
                    show = showKey,
                    onToggleShow = { showKey = !showKey },
                )

                if (spec.userSuppliedBaseUrl) {
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(
                        // Bound to the state, not to a remember seeded at first composition: the
                        // stored URL arrives from the repository a moment later, so the field
                        // used to look empty.
                        value = state.customBaseUrl,
                        onValueChange = { viewModel.updateCustomBaseUrl(it) },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Base URL", fontSize = 11.sp) },
                        placeholder = { Text("https://host/v1", fontSize = 11.5.sp) },
                        singleLine = true,
                        shape = RoundedCornerShape(11.dp),
                    )
                }

                Spacer(Modifier.height(8.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PrimaryButton(
                        label = if (keyed) "Add this key" else "Save key",
                        accent = accent,
                        modifier = Modifier.weight(1.5f),
                        // An empty box must never overwrite or clear a key that is already stored,
                        // and a refused add (duplicate, pool full, keystore failure) must not
                        // silently eat the text the user pasted.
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
                    SecondaryButton(
                        label = "Test",
                        modifier = Modifier.weight(1f),
                        enabled = keyDraft.isNotBlank(),
                    ) {
                        viewModel.testProvider(spec = spec, key = keyDraft, model = spec.defaultModel)
                    }
                }
            }
        }

        // One status line for this provider. `notes` had been dead state — the view model wrote
        // the model count and list failures into it and no composable read them — and drawing
        // both it and `keyMessages` put two lines on screen that usually said the same thing.
        (message ?: state.notes[spec.id])?.takeIf { it.isNotBlank() }?.let { line ->
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    if (line.contains("✓")) Icons.Rounded.Check else Icons.Rounded.Warning,
                    contentDescription = null,
                    modifier = Modifier.size(13.dp),
                    tint = if (line.contains("✓")) AiOk else AiWarn,
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    line,
                    fontSize = 10.5.sp,
                    lineHeight = 14.sp,
                    color = if (line.contains("✓")) AiOk else AiWarn,
                )
            }
        }

        if (keyed && !state.keyIsEncrypted(spec.id)) {
            Spacer(Modifier.height(5.dp))
            Text(
                "Stored in this app's private storage — the device keystore could not encrypt on this phone.",
                fontSize = 10.sp,
                lineHeight = 14.sp,
                color = AiWarn,
            )
        }

        Spacer(Modifier.height(8.dp))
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
                        val keys = storedKeys.size.coerceAtLeast(1)
                        val sent = state.usedToday(spec.id)
                        "remaining unknown — no quota headers · ≈${spec.freeDailyLimit}/day per key" +
                            (if (keys > 1) " ($keys keys)" else "") +
                            (if (sent > 0) " · $sent sent from this phone" else "")
                    }
                    else -> "remaining unknown — this provider sends no quota headers"
                },
                fontSize = 10.sp,
                lineHeight = 14.sp,
                color = muted.copy(alpha = 0.9f),
                modifier = Modifier.weight(1f),
            )
            // Two different verbs, two different words: "steps" opens instructions, "Get key"
            // leaves the app. They used to be one label plus a stray icon next to it.
            Box(
                Modifier
                    .clip(RoundedCornerShape(50))
                    .clickable { showSteps = !showSteps }
                    .padding(horizontal = 8.dp, vertical = 5.dp),
            ) {
                Text(
                    if (showSteps) "hide steps" else "steps",
                    fontSize = 10.5.sp,
                    color = muted,
                )
            }
            if (spec.keyUrl.isNotBlank()) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .clickable { onOpenLink(spec.keyUrl) }
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Get key", fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, color = accent)
                    Spacer(Modifier.width(3.dp))
                    Icon(
                        Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = "Open ${spec.label} console",
                        modifier = Modifier.size(12.dp),
                        tint = accent,
                    )
                }
            }
        }

        AnimatedVisibility(visible = showSteps) {
            Column(Modifier.padding(top = 4.dp)) {
                Text(spec.freeNote, fontSize = 10.5.sp, lineHeight = 15.sp, color = muted)
                spec.trainingWarning?.let { warning ->
                    Spacer(Modifier.height(5.dp))
                    Text(warning, fontSize = 10.sp, lineHeight = 14.sp, color = AiWarn)
                }
                Spacer(Modifier.height(5.dp))
                spec.keySteps.forEachIndexed { index, step ->
                    Row(Modifier.padding(vertical = 1.dp)) {
                        Text("${index + 1}.", fontSize = 10.sp, color = accent, modifier = Modifier.width(16.dp))
                        Text(step, fontSize = 10.sp, lineHeight = 14.sp, color = muted)
                    }
                }
                if (models.isNotEmpty()) {
                    Spacer(Modifier.height(5.dp))
                    Text(
                        models.take(6).joinToString("  ·  ") +
                            if (state.isLive(spec.id)) "" else "   (suggested — not from your key yet)",
                        fontSize = 10.sp,
                        lineHeight = 14.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        color = muted,
                    )
                }
            }
        }
    }
}

/** The one text field this screen owns, sized like a field and not like a panel. */
@Composable
private fun KeyField(
    draft: String,
    onDraft: (String) -> Unit,
    hint: String,
    placeholder: String,
    show: Boolean,
    onToggleShow: () -> Unit,
) {
    OutlinedTextField(
        value = draft,
        onValueChange = onDraft,
        modifier = Modifier.fillMaxWidth(),
        label = { Text("API key ($hint)", fontSize = 11.sp) },
        placeholder = { Text(placeholder, fontSize = 11.5.sp) },
        singleLine = true,
        shape = RoundedCornerShape(11.dp),
        visualTransformation = if (show) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        trailingIcon = {
            IconButton(onClick = onToggleShow, modifier = Modifier.size(36.dp)) {
                Icon(
                    if (show) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                    contentDescription = if (show) "Hide key" else "Show key",
                    modifier = Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
    )
}

/** A 1dp rule that separates the rows of a card from the actions under them. */
@Composable
private fun Hairline() {
    Box(
        Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
    )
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
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            color = if (on) accent else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** A small caps label with a rule running out to the edge — the cheapest way to show structure. */
@Composable
private fun SectionLabel(text: String, count: Int) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 3.dp, end = 3.dp, top = 10.dp, bottom = 1.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text.uppercase(),
            fontSize = 9.5.sp,
            letterSpacing = 0.9.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            "$count",
            fontSize = 9.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
        )
        Spacer(Modifier.width(10.dp))
        Box(
            Modifier
                .weight(1f)
                .height(1.dp)
                .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
        )
    }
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
        !keyed -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
        noCredit || health.hasFailed -> AiWarn
        else -> AiOk
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f))
            .border(
                1.dp,
                if (keyed) accent.copy(alpha = if (noCredit) 0.34f else 0.45f)
                else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                RoundedCornerShape(14.dp),
            )
            .clickable(onClick = onOpen)
            .heightIn(min = 54.dp)
            .padding(horizontal = 11.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ProviderAvatar(spec, size = 26)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                spec.label,
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.sp,
                maxLines = 1,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                meta,
                fontSize = 10.5.sp,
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
        Text(statusText, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, color = statusColor)
        Spacer(Modifier.width(6.dp))
        Icon(
            Icons.Rounded.KeyboardArrowDown,
            contentDescription = if (keyed) "Open ${spec.label}" else "Add a ${spec.label} key",
            modifier = Modifier.size(17.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
        )
    }
}
