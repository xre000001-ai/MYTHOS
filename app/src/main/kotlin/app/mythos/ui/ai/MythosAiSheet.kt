package app.mythos.ui.ai

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.mythos.core.designsystem.theme.LocalMythosTokens
import app.mythos.core.designsystem.theme.MythosColors
import app.mythos.core.preferences.MythosPreferencesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Providers the AI panel knows about. [id] is what gets persisted. */
private enum class AiProvider(val id: String, val label: String, val keyHint: String, val modelHint: String) {
    OPENAI("OPENAI", "OpenAI", "sk-…", "gpt-4o-mini"),
    GEMINI("GEMINI", "Gemini", "AIza…", "gemini-1.5-flash"),
    ANTHROPIC("ANTHROPIC", "Claude", "sk-ant-…", "claude-3-5-sonnet-latest"),
    OPENROUTER("OPENROUTER", "OpenRouter", "sk-or-…", "openai/gpt-4o-mini"),
    CUSTOM("CUSTOM", "Custom", "key…", "model name"),
}

private fun AiProvider.keyOf(config: AiConfig): String = when (this) {
    AiProvider.OPENAI -> config.openAiKey
    AiProvider.GEMINI -> config.geminiKey
    AiProvider.ANTHROPIC -> config.anthropicKey
    AiProvider.OPENROUTER -> config.openRouterKey
    AiProvider.CUSTOM -> config.customKey
}

private fun AiConfig.withKey(provider: AiProvider, value: String): AiConfig = when (provider) {
    AiProvider.OPENAI -> copy(openAiKey = value)
    AiProvider.GEMINI -> copy(geminiKey = value)
    AiProvider.ANTHROPIC -> copy(anthropicKey = value)
    AiProvider.OPENROUTER -> copy(openRouterKey = value)
    AiProvider.CUSTOM -> copy(customKey = value)
}

/** Everything the orb's AI panel edits, mirrored into app preferences. */
data class AiConfig(
    val provider: String = "OPENAI",
    val model: String = "",
    val openAiKey: String = "",
    val geminiKey: String = "",
    val anthropicKey: String = "",
    val openRouterKey: String = "",
    val customBaseUrl: String = "",
    val customKey: String = "",
) {
    val activeKey: String
        get() = AiProvider.entries.firstOrNull { it.id == provider }?.keyOf(this).orEmpty()
}

@HiltViewModel
class MythosAiViewModel @Inject constructor(
    private val repo: MythosPreferencesRepository,
) : ViewModel() {

    val config: StateFlow<AiConfig> = repo.preferences
        .map { prefs ->
            val ext = prefs.extended
            AiConfig(
                provider = ext.aiProvider,
                model = ext.aiModel,
                openAiKey = ext.aiOpenAiKey,
                geminiKey = ext.aiGeminiKey,
                anthropicKey = ext.aiAnthropicKey,
                openRouterKey = ext.aiOpenRouterKey,
                customBaseUrl = ext.aiCustomBaseUrl,
                customKey = ext.aiCustomKey,
            )
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AiConfig())

    var saving by mutableStateOf(false)
        private set
    var savedMessage by mutableStateOf<String?>(null)
        private set

    fun save(config: AiConfig) {
        viewModelScope.launch {
            saving = true
            repo.updateExtended { ext ->
                ext.copy(
                    aiProvider = config.provider,
                    aiModel = config.model.trim(),
                    aiOpenAiKey = config.openAiKey.trim(),
                    aiGeminiKey = config.geminiKey.trim(),
                    aiAnthropicKey = config.anthropicKey.trim(),
                    aiOpenRouterKey = config.openRouterKey.trim(),
                    aiCustomBaseUrl = config.customBaseUrl.trim(),
                    aiCustomKey = config.customKey.trim(),
                )
            }
            saving = false
            savedMessage = "Saved on this device"
        }
    }

    fun clearSavedMessage() {
        savedMessage = null
    }
}

/**
 * The dock orb's destination: the AI panel. Keys for every supported provider live here and are
 * stored locally (never uploaded) so the assistant can be pointed at whichever backend you prefer.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MythosAiSheet(
    onDismiss: () -> Unit,
    viewModel: MythosAiViewModel = hiltViewModel(),
) {
    val tokens = LocalMythosTokens.current
    val stored by viewModel.config.collectAsStateWithLifecycle()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var provider by remember(stored.provider) {
        mutableStateOf(AiProvider.entries.firstOrNull { it.id == stored.provider } ?: AiProvider.OPENAI)
    }
    var model by remember(stored.model) { mutableStateOf(stored.model) }
    var key by remember(stored) { mutableStateOf(stored.activeKey) }
    var customBaseUrl by remember(stored.customBaseUrl) { mutableStateOf(stored.customBaseUrl) }
    var revealKey by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF0B0C10),
        contentColor = Color.White,
        dragHandle = null,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(tokens.accent.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = tokens.accent, modifier = Modifier.size(19.dp))
                }
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "AI",
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                        color = Color.White,
                    )
                    Text(
                        "Provider keys stay on this device.",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp),
                        color = MythosColors.TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = MythosColors.TextMuted)
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                AiProvider.entries.forEach { candidate ->
                    val selected = candidate == provider
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (selected) Color.White else Color.White.copy(alpha = 0.05f))
                            .clickable {
                                provider = candidate
                                key = candidate.keyOf(stored)
                            }
                            .padding(horizontal = 13.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            candidate.label,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            ),
                            color = if (selected) Color(0xFF0A0A0C) else MythosColors.TextSecondary,
                        )
                    }
                }
            }

            OutlinedTextField(
                value = key,
                onValueChange = { key = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text("${provider.label} API key") },
                placeholder = { Text(provider.keyHint) },
                visualTransformation = if (revealKey) VisualTransformation.None else PasswordVisualTransformation(),
                leadingIcon = {
                    Icon(Icons.Rounded.Key, contentDescription = null, tint = MythosColors.TextMuted, modifier = Modifier.size(18.dp))
                },
                trailingIcon = {
                    IconButton(onClick = { revealKey = !revealKey }) {
                        Icon(
                            if (revealKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                            contentDescription = if (revealKey) "Hide key" else "Show key",
                            tint = MythosColors.TextMuted,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                },
            )

            OutlinedTextField(
                value = model,
                onValueChange = { model = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text("Model") },
                placeholder = { Text(provider.modelHint) },
            )

            if (provider == AiProvider.CUSTOM) {
                OutlinedTextField(
                    value = customBaseUrl,
                    onValueChange = { customBaseUrl = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("Base URL") },
                    placeholder = { Text("https://api.example.com/v1") },
                )
            }

            Text(
                "Keys are written to this profile's local preferences only — nothing is sent anywhere until a request uses them.",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                color = MythosColors.TextMuted,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = viewModel.savedMessage.orEmpty(),
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                    color = Color(0xFF7EE787),
                    maxLines = 1,
                )
                Button(
                    onClick = {
                        viewModel.clearSavedMessage()
                        viewModel.save(
                            stored.withKey(provider, key).copy(
                                provider = provider.id,
                                model = model,
                                customBaseUrl = customBaseUrl,
                            ),
                        )
                    },
                    enabled = !viewModel.saving,
                    colors = ButtonDefaults.buttonColors(containerColor = tokens.accent, contentColor = Color.Black),
                ) {
                    if (viewModel.saving) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.Black)
                    } else {
                        Text("Save")
                    }
                }
            }

            Spacer(Modifier.height(4.dp))
        }
    }
}
