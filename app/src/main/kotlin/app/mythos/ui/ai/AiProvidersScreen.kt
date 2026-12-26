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
import androidx.compose.foundation.layout.padding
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
 * row shows the state of that key in plain words ("saved ✓ · 12 models"), and the save button
 * reports the result on the same row, so a key can never appear to vanish.
 */
@Composable
fun AiProvidersScreen(
    onBack: () -> Unit,
    viewModel: AiChatViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 840.dp
        Column(Modifier.fillMaxSize().padding(horizontal = if (wide) 24.dp else 14.dp)) {
            Row(
                Modifier.fillMaxWidth().padding(top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Rounded.ArrowBack, contentDescription = "Back", modifier = Modifier.size(18.dp))
                }
                Spacer(Modifier.width(4.dp))
                Column(Modifier.weight(1f)) {
                    Text("AI & API keys", fontWeight = FontWeight.SemiBold, fontSize = 16.5.sp)
                    Text(
                        "${state.keyed.size} connected · keys never leave this phone",
                        fontSize = 10.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                SecondaryButton(label = "Refresh models", modifier = Modifier.width(120.dp)) {
                    viewModel.refreshAll()
                }
            }

            Spacer(Modifier.height(8.dp))
            LazyColumn(
                modifier = Modifier.fillMaxSize().widthIn(max = if (wide) 900.dp else 2000.dp),
                contentPadding = PaddingValues(bottom = 30.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item("intro") {
                    Text(
                        "Add a key for any provider — one is enough, two means a quota wall is invisible " +
                            "because the app switches automatically. Free options: Groq, Gemini, Z.ai, " +
                            "OpenRouter, Cerebras trial.",
                        fontSize = 10.5.sp,
                        lineHeight = 15.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 2.dp),
                    )
                }

                items(AiProviders.all, key = { it.id }) { spec ->
                    KeyRow(
                        spec = spec,
                        state = state,
                        viewModel = viewModel,
                        onOpenLink = { url ->
                            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                        },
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
    onOpenLink: (String) -> Unit,
) {
    val accent = Color(spec.accent)
    val keyed = state.isKeyed(spec.id)
    val models = state.modelsFor(spec.id)
    var keyDraft by remember(spec.id) { mutableStateOf("") }
    var showKey by remember(spec.id) { mutableStateOf(false) }
    var showSteps by remember(spec.id) { mutableStateOf(false) }
    var baseDraft by remember(spec.id) { mutableStateOf(state.customBaseUrl) }
    val message = state.keyMessageFor(spec.id)

    Column(
        Modifier
            .aiCard(
                borderColor = if (keyed) accent.copy(alpha = 0.45f) else null,
                borderWidth = if (keyed) 1.5.dp else 1.dp,
            ),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ProviderAvatar(spec, size = 30)
            Spacer(Modifier.width(9.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(spec.label, fontWeight = FontWeight.SemiBold, fontSize = 12.5.sp)
                    if (spec.requiresBilling) {
                        Spacer(Modifier.width(6.dp))
                        Tag("CARD", AiWarn)
                    }
                }
                Text(
                    when {
                        !keyed -> "No key yet"
                        models.isNotEmpty() -> "${models.size} models ready"
                        else -> "Key saved"
                    },
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (state.isLoading(spec.id)) {
                CircularProgressIndicator(modifier = Modifier.size(11.dp), strokeWidth = 1.4.dp, color = accent)
                Spacer(Modifier.width(6.dp))
            }
            StatusDot(if (keyed) DotState.OK else DotState.IDLE, size = 7)
        }

        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = keyDraft,
            onValueChange = { keyDraft = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("API key (${spec.keyPrefixHint})", fontSize = 10.5.sp) },
            placeholder = { Text(if (keyed) "Saved — paste a new one to replace" else "Paste here", fontSize = 11.sp) },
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
                value = baseDraft,
                onValueChange = { baseDraft = it; viewModel.updateCustomBaseUrl(it) },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Base URL", fontSize = 10.5.sp) },
                placeholder = { Text("https://host/v1", fontSize = 11.sp) },
                singleLine = true,
                shape = RoundedCornerShape(11.dp),
            )
        }

        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
            PrimaryButton(
                label = if (keyed) "Replace key" else "Save key",
                accent = accent,
                modifier = Modifier.weight(1f),
            ) {
                viewModel.saveKey(spec, keyDraft)
                keyDraft = ""
            }
            SecondaryButton(label = "Test", modifier = Modifier.width(64.dp)) {
                viewModel.testProvider(spec, keyDraft, models.firstOrNull().orEmpty())
            }
            if (keyed) {
                SecondaryButton(label = "Reload", modifier = Modifier.width(72.dp)) {
                    viewModel.refreshModels(spec)
                }
            }
        }

        // The result of the last save / reload for this provider, right where the eye already is.
        message?.let {
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Rounded.Check,
                    contentDescription = null,
                    modifier = Modifier.size(12.dp),
                    tint = if (it.contains("✓")) AiOk else AiWarn,
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    it,
                    fontSize = 10.sp,
                    lineHeight = 14.sp,
                    color = if (it.contains("✓")) AiOk else AiWarn,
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
            Text(
                "${state.usedToday(spec.id)} requests today" +
                    (spec.freeDailyLimit?.let { " of $it free" } ?: ""),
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
                        models.take(6).joinToString("  ·  "),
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
            .padding(horizontal = 5.dp, vertical = 1.dp),
    ) {
        Text(text, fontSize = 7.sp, fontWeight = FontWeight.Bold, color = color)
    }
}
