package app.mythos.ui.ai

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Visibility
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
 * Settings → AI providers & keys.
 *
 * Provider configuration is configuration, so it lives in Settings and not inside the chat panel.
 * On a phone this is one scrollable list; from 840dp up it becomes a master–detail screen — the
 * provider list on the left, the selected provider's key, console steps, models, usage and
 * diagnostics on the right — which is the layout a large tablet expects.
 */
@Composable
fun AiProvidersScreen(
    onBack: () -> Unit,
    viewModel: AiChatViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var selectedId by remember { mutableStateOf(state.providerId) }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 840.dp

        Column(
            Modifier
                .fillMaxSize()
                .padding(horizontal = if (wide) 24.dp else 14.dp),
        ) {
            Row(
                Modifier.fillMaxWidth().padding(top = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Rounded.ArrowBack, contentDescription = "Back", modifier = Modifier.size(19.dp))
                }
                Spacer(Modifier.width(4.dp))
                Column(Modifier.weight(1f)) {
                    Text("AI providers & keys", fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
                    Text(
                        "${state.keyed.size} of ${AiProviders.all.size} connected · " +
                            "${state.catalog.values.sumOf { it.size }} models known",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                SecondaryButton(label = "Refresh all", modifier = Modifier.width(104.dp)) {
                    viewModel.refreshAll()
                }
            }

            Spacer(Modifier.height(10.dp))

            if (wide) {
                Row(Modifier.fillMaxSize()) {
                    LazyColumn(
                        modifier = Modifier.width(300.dp).fillMaxHeight(),
                        contentPadding = PaddingValues(bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        items(AiProviders.all, key = { it.id }) { spec ->
                            ProviderRailRow(
                                spec = spec,
                                state = state,
                                selected = selectedId == spec.id,
                                onClick = { selectedId = spec.id },
                            )
                        }
                    }
                    Spacer(Modifier.width(16.dp))
                    Column(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState())
                            .padding(bottom = 24.dp),
                    ) {
                        val spec = AiProviders.byId(selectedId)
                        ProviderDetail(
                            spec = spec,
                            state = state,
                            viewModel = viewModel,
                            onOpenLink = { url ->
                                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                            },
                        )
                        Spacer(Modifier.height(12.dp))
                        AiDiagnosticsCard(state = state, viewModel = viewModel)
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    item("intro") {
                        Box(Modifier.aiCard()) {
                            Column {
                                Text("Bring your own key", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    "MYTHOS has no AI of its own and proxies nothing. Keys are encrypted with " +
                                        "the Android Keystore, never leave this phone, and are excluded from " +
                                        "settings backup. Two keys means a quota wall is invisible.",
                                    fontSize = 11.sp,
                                    lineHeight = 16.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    items(AiProviders.all, key = { it.id }) { spec ->
                        ProviderAccordion(
                            spec = spec,
                            state = state,
                            viewModel = viewModel,
                            onOpenLink = { url ->
                                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                            },
                        )
                    }
                    item("diag") {
                        AiDiagnosticsCard(state = state, viewModel = viewModel)
                    }
                }
            }
        }
    }
}

// --- tablet rail ------------------------------------------------------------------------------

@Composable
private fun ProviderRailRow(
    spec: AiProviderSpec,
    state: AiUiState,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val accent = Color(spec.accent)
    val keyed = state.isKeyed(spec.id)
    val health = state.healthOf(spec.id)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(
                if (selected) accent.copy(alpha = 0.13f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.28f),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ProviderAvatar(spec, size = 28)
        Spacer(Modifier.width(9.dp))
        Column(Modifier.weight(1f)) {
            Text(spec.label, fontSize = 12.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
            Text(
                when {
                    !keyed -> "Not connected"
                    state.modelsFor(spec.id).isNotEmpty() -> "${state.modelsFor(spec.id).size} models"
                    else -> "Connected"
                },
                fontSize = 9.5.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        StatusDot(
            when {
                !keyed -> DotState.IDLE
                health.hasFailed -> DotState.WARN
                else -> DotState.OK
            },
            size = 6,
        )
    }
}

// --- phone accordion --------------------------------------------------------------------------

@Composable
private fun ProviderAccordion(
    spec: AiProviderSpec,
    state: AiUiState,
    viewModel: AiChatViewModel,
    onOpenLink: (String) -> Unit,
) {
    var expanded by remember(spec.id) { mutableStateOf(state.providerId == spec.id) }
    val accent = Color(spec.accent)
    val keyed = state.isKeyed(spec.id)
    Column(
        modifier = Modifier
            .aiCard(
                borderColor = if (keyed) accent.copy(alpha = 0.4f) else null,
                borderWidth = if (keyed) 1.5f.dp else 1.dp,
            )
            .animateContentSize()
            .clickable { expanded = !expanded },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ProviderAvatar(spec)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(spec.label, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    if (spec.requiresBilling) {
                        Spacer(Modifier.width(6.dp))
                        Tag("CARD", AiWarn)
                    }
                }
                Text(
                    when {
                        !keyed -> "No key yet"
                        else -> "${state.modelsFor(spec.id).size} models"
                    },
                    fontSize = 10.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            StatusDot(if (keyed) DotState.OK else DotState.IDLE)
            Spacer(Modifier.width(8.dp))
            Icon(
                Icons.Rounded.ArrowDropDown,
                contentDescription = null,
                modifier = Modifier.size(17.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        AnimatedVisibility(visible = expanded) {
            Column {
                Spacer(Modifier.height(10.dp))
                ProviderDetailBody(spec, state, viewModel, onOpenLink)
            }
        }
    }
}

@Composable
private fun ProviderDetail(
    spec: AiProviderSpec,
    state: AiUiState,
    viewModel: AiChatViewModel,
    onOpenLink: (String) -> Unit,
) {
    Box(Modifier.aiCard(borderColor = Color(spec.accent).copy(alpha = 0.4f), borderWidth = 1.5f.dp)) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ProviderAvatar(spec, size = 34)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(spec.label, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    Text(
                        if (state.isKeyed(spec.id)) "Connected" else "Not connected",
                        fontSize = 10.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (spec.requiresBilling) Tag("CARD REQUIRED", AiWarn)
            }
            Spacer(Modifier.height(10.dp))
            ProviderDetailBody(spec, state, viewModel, onOpenLink)
        }
    }
}

@Composable
private fun ProviderDetailBody(
    spec: AiProviderSpec,
    state: AiUiState,
    viewModel: AiChatViewModel,
    onOpenLink: (String) -> Unit,
) {
    val accent = Color(spec.accent)
    val keyed = state.isKeyed(spec.id)
    val models = state.modelsFor(spec.id)
    var keyDraft by remember(spec.id) { mutableStateOf("") }
    var showKey by remember(spec.id) { mutableStateOf(false) }
    var baseDraft by remember(spec.id) { mutableStateOf(state.customBaseUrl) }

    Column {
        Text(spec.freeNote, fontSize = 10.5.sp, lineHeight = 15.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        spec.trainingWarning?.let { warning ->
            Spacer(Modifier.height(6.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.28f))
                    .padding(horizontal = 9.dp, vertical = 7.dp),
            ) {
                Text(
                    warning,
                    fontSize = 10.sp,
                    lineHeight = 14.sp,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                )
            }
        }

        if (spec.keySteps.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Text("Where to get the key", fontWeight = FontWeight.SemiBold, fontSize = 11.5.sp)
            Spacer(Modifier.height(4.dp))
            spec.keySteps.forEachIndexed { index, step ->
                Row(Modifier.padding(vertical = 1.5.dp)) {
                    Box(
                        Modifier.size(14.dp).clip(CircleShape).background(accent.copy(alpha = 0.18f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("${index + 1}", fontSize = 8.sp, fontWeight = FontWeight.Bold, color = accent)
                    }
                    Spacer(Modifier.width(7.dp))
                    Text(step, fontSize = 10.5.sp, lineHeight = 15.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (spec.keyUrl.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(accent.copy(alpha = 0.12f))
                        .clickable { onOpenLink(spec.keyUrl) }
                        .padding(horizontal = 10.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(13.dp), tint = accent)
                    Spacer(Modifier.width(7.dp))
                    Text(
                        spec.keyUrl,
                        fontSize = 10.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = accent,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = keyDraft,
            onValueChange = { keyDraft = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("API key (${spec.keyPrefixHint})", fontSize = 10.5.sp) },
            placeholder = { Text("Paste here", fontSize = 11.sp) },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            trailingIcon = {
                IconButton(onClick = { showKey = !showKey }, modifier = Modifier.size(34.dp)) {
                    Icon(
                        if (showKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                }
            },
        )

        if (spec.userSuppliedBaseUrl) {
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = baseDraft,
                onValueChange = { baseDraft = it; viewModel.updateCustomBaseUrl(it) },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Base URL", fontSize = 10.5.sp) },
                placeholder = { Text("https://host/v1", fontSize = 11.sp) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
            )
        }

        Spacer(Modifier.height(9.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            PrimaryButton(
                label = if (keyed) "Replace key" else "Save key",
                accent = accent,
                modifier = Modifier.weight(1f),
            ) {
                viewModel.saveKey(spec, keyDraft)
                keyDraft = ""
            }
            SecondaryButton(label = "Test", modifier = Modifier.weight(0.6f)) {
                viewModel.testProvider(spec, keyDraft, if (spec.id == state.providerId) state.model else "")
            }
            if (keyed) {
                SecondaryButton(label = "Remove", modifier = Modifier.weight(0.7f)) {
                    viewModel.removeKey(spec)
                    keyDraft = ""
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Models", fontWeight = FontWeight.SemiBold, fontSize = 11.5.sp)
            Spacer(Modifier.width(7.dp))
            if (state.isLoading(spec.id)) {
                CircularProgressIndicator(modifier = Modifier.size(10.dp), strokeWidth = 1.4.dp, color = accent)
                Spacer(Modifier.width(6.dp))
                Text("loading…", fontSize = 9.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else if (models.isNotEmpty()) {
                Text("${models.size}", fontSize = 9.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.weight(1f))
            IconButton(onClick = { viewModel.refreshModels(spec) }, modifier = Modifier.size(24.dp)) {
                Icon(
                    Icons.Rounded.Refresh,
                    contentDescription = "Reload",
                    modifier = Modifier.size(14.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        if (models.isEmpty()) {
            Text(
                if (keyed) "No list yet — tap reload." else "Save a key and the list loads itself.",
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 4.dp),
            )
        } else {
            Box(Modifier.fillMaxWidth().heightIn(max = 190.dp).padding(top = 2.dp)) {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    items(models, key = { it }) { id ->
                        val active = spec.id == state.providerId && state.model == id
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(9.dp))
                                .background(if (active) accent.copy(alpha = 0.12f) else Color.Transparent)
                                .clickable { viewModel.chooseModel(spec, id) }
                                .padding(horizontal = 8.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                id,
                                fontSize = 10.5.sp,
                                fontFamily = FontFamily.Monospace,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = if (active) accent else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f),
                            )
                            if (active) {
                                Icon(
                                    Icons.Rounded.Check,
                                    contentDescription = null,
                                    modifier = Modifier.size(13.dp),
                                    tint = accent,
                                )
                            }
                        }
                    }
                }
            }
        }

        val used = state.usedToday(spec.id)
        val limit = spec.freeDailyLimit
        Spacer(Modifier.height(8.dp))
        Text(
            if (limit != null) "$used of $limit free requests used today on this device" else "$used requests today",
            fontSize = 9.5.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        state.noteFor(spec.id)?.let { note ->
            Spacer(Modifier.height(4.dp))
            Text(note, fontSize = 9.5.sp, lineHeight = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun Tag(text: String, color: Color) {
    Box(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = 0.16f))
            .padding(horizontal = 6.dp, vertical = 1.dp),
    ) {
        Text(text, fontSize = 7.5.sp, fontWeight = FontWeight.Bold, color = color)
    }
}
