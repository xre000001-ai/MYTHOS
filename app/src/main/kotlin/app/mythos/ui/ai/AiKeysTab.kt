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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.mythos.ai.AiChatViewModel
import app.mythos.ai.AiUiState
import app.mythos.ai.domain.AiProviderSpec
import app.mythos.ai.domain.AiProviders

@Composable
internal fun AiKeysTab(
    state: AiUiState,
    viewModel: AiChatViewModel,
    onOpenSwitcher: () -> Unit,
) {
    val context = LocalContext.current
    var expandedId by remember { mutableStateOf<String?>(state.providerId) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = 26.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        item("intro") {
            Box(Modifier.aiCard()) {
                Column {
                    Text(
                        "Bring your own key",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "MYTHOS provides no AI of its own and proxies nothing. Keys are encrypted with " +
                            "the Android Keystore, never leave this phone, and are excluded from settings " +
                            "backup. Add one provider — or several, and let auto-failover cover the gaps.",
                        fontSize = 11.sp,
                        lineHeight = 16.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        items(AiProviders.all, key = { it.id }) { spec ->
            ProviderCard(
                spec = spec,
                state = state,
                expanded = expandedId == spec.id,
                onToggle = { expandedId = if (expandedId == spec.id) null else spec.id },
                onSaveKey = { key -> viewModel.saveKey(spec, key) },
                onRemoveKey = { viewModel.removeKey(spec) },
                onTest = { key, model -> viewModel.testProvider(spec, key, model) },
                onRefreshModels = { viewModel.refreshModels(spec) },
                onPickModel = onOpenSwitcher,
                onBaseUrlChange = viewModel::updateCustomBaseUrl,
                onOpenLink = { url ->
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                },
            )
        }

        item("diag") {
            AiDiagnosticsCard(state = state, viewModel = viewModel)
        }

        item("foot") {
            Text(
                "Free tiers change often. With two keys saved, a 429 on one provider is invisible: the " +
                    "engine retries the next provider and says which one answered.",
                fontSize = 10.5.sp,
                lineHeight = 15.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
            )
        }
    }
}

@Composable
private fun ProviderCard(
    spec: AiProviderSpec,
    state: AiUiState,
    expanded: Boolean,
    onToggle: () -> Unit,
    onSaveKey: (String) -> Boolean,
    onRemoveKey: () -> Unit,
    onTest: (String, String) -> Unit,
    onRefreshModels: () -> Unit,
    onPickModel: () -> Unit,
    onBaseUrlChange: (String) -> Unit,
    onOpenLink: (String) -> Unit,
) {
    val accent = Color(spec.accent)
    val keyed = state.isKeyed(spec.id)
    val active = state.providerId == spec.id
    val health = state.healthOf(spec.id)
    val models = state.modelsFor(spec.id)
    var keyDraft by remember(spec.id) { mutableStateOf("") }
    var showKey by remember(spec.id) { mutableStateOf(false) }
    var baseDraft by remember(spec.id) { mutableStateOf(state.customBaseUrl) }

    Column(
        modifier = Modifier
            .aiCard(borderColor = if (active) accent.copy(alpha = 0.55f) else null, borderWidth = if (active) 2 else 1)
            .animateContentSize()
            .clickable(onClick = onToggle),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ProviderAvatar(spec)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(spec.label, fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp)
                    if (active) {
                        Spacer(Modifier.width(6.dp))
                        Badge("ACTIVE", accent)
                    }
                    if (spec.requiresBilling) {
                        Spacer(Modifier.width(6.dp))
                        Badge("CARD", AiWarn)
                    }
                }
                Text(
                    when {
                        !keyed -> "No key yet"
                        models.isNotEmpty() -> "${models.size} models · ${if (state.isLive(spec.id)) "live" else "suggested"}"
                        else -> "Key saved"
                    },
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            StatusDot(
                when {
                    health.isHealthy -> DotState.OK
                    health.hasFailed -> DotState.WARN
                    keyed -> DotState.OK
                    else -> DotState.IDLE
                },
            )
            Spacer(Modifier.width(8.dp))
            Icon(
                if (expanded) Icons.Rounded.ArrowDropDown else Icons.Rounded.Add,
                contentDescription = null,
                modifier = Modifier.size(17.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        AnimatedVisibility(visible = expanded) {
            Column {
                Spacer(Modifier.height(10.dp))
                Text(
                    spec.freeNote,
                    fontSize = 11.sp,
                    lineHeight = 16.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                spec.trainingWarning?.let { warning ->
                    Spacer(Modifier.height(7.dp))
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.32f))
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                    ) {
                        Text(
                            warning,
                            fontSize = 10.5.sp,
                            lineHeight = 15.sp,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                    }
                }

                if (spec.keySteps.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    Text("Where to get the key", fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                    Spacer(Modifier.height(5.dp))
                    spec.keySteps.forEachIndexed { index, step ->
                        Row(Modifier.padding(vertical = 2.dp)) {
                            Box(
                                Modifier
                                    .size(15.dp)
                                    .clip(CircleShape)
                                    .background(accent.copy(alpha = 0.18f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text("${index + 1}", fontSize = 8.5.sp, fontWeight = FontWeight.Bold, color = accent)
                            }
                            Spacer(Modifier.width(7.dp))
                            Text(
                                step,
                                fontSize = 11.sp,
                                lineHeight = 15.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    if (spec.keyUrl.isNotBlank()) {
                        Spacer(Modifier.height(9.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(11.dp))
                                .background(accent.copy(alpha = 0.13f))
                                .clickable { onOpenLink(spec.keyUrl) }
                                .padding(horizontal = 11.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                Icons.Rounded.OpenInNew,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp),
                                tint = accent,
                            )
                            Spacer(Modifier.width(7.dp))
                            Text(
                                spec.keyUrl,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = accent,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = keyDraft,
                    onValueChange = { keyDraft = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("API key (${spec.keyPrefixHint})", fontSize = 11.sp) },
                    placeholder = { Text("Paste here", fontSize = 11.5.sp) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    trailingIcon = {
                        IconButton(onClick = { showKey = !showKey }) {
                            Icon(
                                if (showKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = null,
                                modifier = Modifier.size(17.dp),
                            )
                        }
                    },
                )

                if (spec.userSuppliedBaseUrl) {
                    Spacer(Modifier.height(7.dp))
                    OutlinedTextField(
                        value = baseDraft,
                        onValueChange = { baseDraft = it; onBaseUrlChange(it) },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Base URL", fontSize = 11.sp) },
                        placeholder = { Text("https://host/v1", fontSize = 11.5.sp) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                    )
                }

                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    PrimaryButton(
                        label = if (keyed) "Replace" else "Save key",
                        accent = accent,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            onSaveKey(keyDraft)
                            keyDraft = ""
                        },
                    )
                    SecondaryButton(label = "Test", modifier = Modifier.weight(0.7f)) {
                        onTest(keyDraft, if (active) state.model else models.firstOrNull().orEmpty())
                    }
                    if (keyed) {
                        SecondaryButton(label = "Remove", modifier = Modifier.weight(0.8f)) {
                            onRemoveKey()
                            keyDraft = ""
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Model", fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                    Spacer(Modifier.width(7.dp))
                    if (state.isLoading(spec.id)) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(10.dp),
                            strokeWidth = 1.4.dp,
                            color = accent,
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("loading…", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else if (models.isNotEmpty()) {
                        Text(
                            "${models.size} available",
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    IconButton(onClick = onRefreshModels, modifier = Modifier.size(26.dp)) {
                        Icon(
                            Icons.Rounded.Refresh,
                            contentDescription = "Reload models",
                            modifier = Modifier.size(15.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.55f))
                        .border(
                            1.dp,
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                            RoundedCornerShape(12.dp),
                        )
                        .clickable(onClick = onPickModel)
                        .padding(horizontal = 11.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        if (active) state.model.ifBlank { spec.modelHint } else models.firstOrNull() ?: spec.modelHint,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    Icon(
                        Icons.Rounded.ArrowDropDown,
                        contentDescription = "Choose model",
                        modifier = Modifier.size(19.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                state.noteFor(spec.id)?.let { note ->
                    Spacer(Modifier.height(7.dp))
                    Text(
                        note,
                        fontSize = 10.sp,
                        lineHeight = 14.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                if (active) {
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(accent.copy(alpha = 0.14f))
                            .padding(vertical = 10.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Rounded.Check,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                            tint = accent,
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("In use", fontSize = 11.5.sp, fontWeight = FontWeight.Medium, color = accent)
                    }
                }
            }
        }
    }
}

@Composable
private fun Badge(text: String, color: Color) {
    Box(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = 0.16f))
            .padding(horizontal = 6.dp, vertical = 1.dp),
    ) {
        Text(text, fontSize = 7.5.sp, fontWeight = FontWeight.Bold, color = color)
    }
}
