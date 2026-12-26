package app.mythos.ui.ai

import android.speech.tts.TextToSpeech
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Done
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.mythos.ai.AiChatViewModel
import app.mythos.ai.AiMessage
import app.mythos.ai.AiUiState
import java.util.Locale

@Composable
internal fun AiChatTab(
    state: AiUiState,
    viewModel: AiChatViewModel,
    compact: Boolean,
    onOpenSwitcher: () -> Unit,
    onOpenProviderSettings: () -> Unit,
) {
    var draft by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    val speaker = rememberSpeaker()

    LaunchedEffect(state.messages.size, state.messages.lastOrNull()?.text?.length) {
        if (state.messages.isNotEmpty()) listState.scrollToItem(0)
    }

    Column(Modifier.fillMaxSize()) {
        AnimatedVisibility(visible = !state.keyConfigured) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = if (compact) 14.dp else 4.dp, vertical = 4.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.28f))
                    .clickable(onClick = onOpenProviderSettings)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Key, contentDescription = null, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    "${state.provider.label} has no API key yet — tap to add one in Settings",
                    fontSize = 11.5.sp,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        Box(Modifier.weight(1f)) {
            if (state.messages.isEmpty()) {
                ChatEmptyState(
                    state = state,
                    onSuggestion = { draft = it },
                    onOpenSwitcher = onOpenSwitcher,
                    onOpenProviderSettings = onOpenProviderSettings,
                )
            } else {
                LazyColumn(
                    state = listState,
                    reverseLayout = true,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = if (compact) 14.dp else 4.dp,
                        end = if (compact) 14.dp else 4.dp,
                        top = 8.dp,
                        bottom = 8.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    val ordered = state.messages.reversed()
                    items(ordered, key = { it.id }) { message ->
                        MessageBubble(
                            message = message,
                            compact = compact,
                            canRegenerate = !state.sending && message == ordered.lastOrNull { !it.isUser },
                            onRegenerate = viewModel::regenerate,
                            onSpeak = { speaker.speak(message.text) },
                        )
                    }
                }
            }
        }

        Composer(
            draft = draft,
            onDraftChange = { draft = it },
            sending = state.sending,
            compact = compact,
            providerLabel = state.provider.shortLabel,
            modelLabel = state.model,
            onToggleModel = onOpenSwitcher,
            onStop = viewModel::stop,
            onSend = {
                viewModel.send(draft)
                draft = ""
            },
        )
    }
}

@Composable
private fun Composer(
    draft: String,
    onDraftChange: (String) -> Unit,
    sending: Boolean,
    compact: Boolean,
    providerLabel: String,
    modelLabel: String,
    onToggleModel: () -> Unit,
    onStop: () -> Unit,
    onSend: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(start = if (compact) 12.dp else 4.dp, end = 8.dp, bottom = 8.dp),
    ) {
        Row(
            Modifier
                .clip(RoundedCornerShape(50))
                .clickable(onClick = onToggleModel)
                .padding(horizontal = 2.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "$providerLabel · $modelLabel",
                fontSize = 9.5.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            OutlinedTextField(
                value = draft,
                onValueChange = onDraftChange,
                modifier = Modifier.weight(1f),
                placeholder = { Text("Message MYTHOS…", fontSize = 13.5.sp) },
                maxLines = 6,
                shape = RoundedCornerShape(22.dp),
            )
            Spacer(Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(CircleShape)
                    .background(
                        brush = if (sending) SolidColor(MaterialTheme.colorScheme.error) else AiAccentBrush,
                    )
                    .clickable { if (sending) onStop() else onSend() },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    if (sending) Icons.Rounded.Stop else Icons.Rounded.Send,
                    contentDescription = if (sending) "Stop" else "Send",
                    tint = androidx.compose.ui.graphics.Color.White,
                    modifier = Modifier.size(19.dp),
                )
            }
        }
    }
}

@Composable
private fun ChatEmptyState(
    state: AiUiState,
    onSuggestion: (String) -> Unit,
    onOpenSwitcher: () -> Unit,
    onOpenProviderSettings: () -> Unit,
) {
    val provider = state.provider
    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 22.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        SparkOrb(size = 44)
        Spacer(Modifier.height(12.dp))
        Text("Ask anything", fontWeight = FontWeight.SemiBold, fontSize = 16.5.sp)
        Spacer(Modifier.height(6.dp))
        Text(
            if (state.keyConfigured) {
                "${provider.shortLabel} answers with your own key, straight from this phone."
            } else {
                "Add a free API key in Settings → AI providers & keys to start."
            },
            fontSize = 12.sp,
            lineHeight = 17.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            PillRow(provider.speedLabel, accent = androidx.compose.ui.graphics.Color(provider.accent))
            PillRow(
                if (state.models.isNotEmpty()) "${state.models.size} models" else "no models yet",
            )
            if (state.failoverCount > 0) PillRow("${state.failoverCount + 1} providers", accent = AiOk)
        }

        Spacer(Modifier.height(16.dp))
        listOf(
            "What should I watch tonight?",
            "Summarise my watchlist",
            "Explain this show like I'm five",
        ).forEach { suggestion ->
            Box(
                modifier = Modifier
                    .padding(vertical = 2.5.dp)
                    .clip(RoundedCornerShape(50))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                    .clickable { onSuggestion(suggestion) }
                    .padding(horizontal = 14.dp, vertical = 7.dp),
            ) {
                Text(suggestion, fontSize = 11.5.sp)
            }
        }

        Spacer(Modifier.height(18.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SecondaryButton(label = "Change model", modifier = Modifier.width(130.dp)) { onOpenSwitcher() }
            SecondaryButton(label = "Add a key", modifier = Modifier.width(110.dp)) { onOpenProviderSettings() }
        }
    }
}

@Composable
private fun MessageBubble(
    message: AiMessage,
    compact: Boolean,
    canRegenerate: Boolean,
    onRegenerate: () -> Unit,
    onSpeak: () -> Unit,
) {
    val isUser = message.isUser
    val clipboard = LocalClipboardManager.current
    var copied by remember(message.id) { mutableStateOf(false) }
    val bubbleWidth = if (compact) 0.9f else 0.78f

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isUser) Alignment.End else Alignment.Start,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(bubbleWidth)
                .clip(
                    if (isUser) {
                        RoundedCornerShape(18.dp, 18.dp, 6.dp, 18.dp)
                    } else {
                        RoundedCornerShape(18.dp, 18.dp, 18.dp, 6.dp)
                    },
                )
                .background(
                    brush = when {
                        message.error != null ->
                            SolidColor(MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f))
                        isUser -> AiAccentBrush
                        else -> SolidColor(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                    },
                )
                .padding(horizontal = 13.dp, vertical = 10.dp),
        ) {
            when {
                message.error != null -> Text(
                    message.error,
                    fontSize = 12.5.sp,
                    lineHeight = 18.sp,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                )

                message.streaming && message.text.isBlank() -> Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(11.dp),
                        strokeWidth = 1.5.dp,
                        color = AiAzure,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "Thinking…",
                        fontSize = 12.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                isUser -> Text(
                    message.text,
                    fontSize = 13.5.sp,
                    lineHeight = 19.5.sp,
                    color = androidx.compose.ui.graphics.Color.White,
                )

                else -> AiMarkdown(
                    text = message.text,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }

        if (!isUser && message.text.isNotBlank()) {
            Row(
                modifier = Modifier.padding(top = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SmallAction(
                    icon = if (copied) Icons.Rounded.Done else Icons.Rounded.ContentCopy,
                    label = if (copied) "Copied" else "Copy",
                ) {
                    clipboard.setText(AnnotatedString(message.text))
                    copied = true
                }
                if (canRegenerate) {
                    SmallAction(icon = Icons.Rounded.Refresh, label = "Retry", onClick = onRegenerate)
                }
                SmallAction(icon = Icons.Rounded.VolumeUp, label = "Read", onClick = onSpeak)
                Spacer(Modifier.weight(1f))
                Text(
                    buildString {
                        message.routeLabel?.let { append(it).append(" · ") }
                        append("~${message.tokenEstimate} tok")
                    },
                    fontSize = 8.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                )
            }
        }
    }
}

@Composable
private fun SmallAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 7.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            icon,
            contentDescription = label,
            modifier = Modifier.size(11.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.width(4.dp))
        Text(label, fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

// --- read aloud -------------------------------------------------------------------------------

internal class Speaker(private val engine: TextToSpeech?) {
    fun speak(text: String) {
        if (text.isBlank()) return
        engine?.speak(text.take(3000), TextToSpeech.QUEUE_FLUSH, null, "mythos-${text.hashCode()}")
    }
}

@Composable
private fun rememberSpeaker(): Speaker {
    val context = LocalContext.current
    var engine by remember { mutableStateOf<TextToSpeech?>(null) }
    DisposableEffect(context) {
        var instance: TextToSpeech? = null
        instance = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                runCatching { instance?.language = Locale.US }
                engine = instance
            }
        }
        engine = instance
        onDispose {
            runCatching {
                instance?.stop()
                instance?.shutdown()
            }
            engine = null
        }
    }
    return remember(engine) { Speaker(engine) }
}
