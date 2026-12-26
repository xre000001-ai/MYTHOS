package app.mythos.ui.ai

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
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Stop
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.mythos.ai.AiChatViewModel
import app.mythos.ai.AiMessage
import app.mythos.ai.AiUiState

@Composable
internal fun AiChatTab(
    state: AiUiState,
    viewModel: AiChatViewModel,
    onOpenSwitcher: () -> Unit,
    onOpenKeys: () -> Unit,
) {
    var draft by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    LaunchedEffect(state.messages.size, state.messages.lastOrNull()?.text?.length) {
        if (state.messages.isNotEmpty()) listState.scrollToItem(0)
    }

    Column(Modifier.fillMaxSize()) {
        if (!state.keyConfigured) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.3f))
                    .clickable(onClick = onOpenKeys)
                    .padding(horizontal = 13.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Key, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(9.dp))
                Text(
                    "${state.provider.label} has no API key yet — tap to add one",
                    fontSize = 12.sp,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        Box(Modifier.weight(1f)) {
            if (state.messages.isEmpty()) {
                ChatEmptyState(
                    state = state,
                    onSuggestion = { draft = it },
                    onOpenKeys = onOpenKeys,
                    onOpenSwitcher = onOpenSwitcher,
                )
            } else {
                LazyColumn(
                    state = listState,
                    reverseLayout = true,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(state.messages.reversed(), key = { it.id }) { message ->
                        MessageBubble(message)
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (state.messages.isNotEmpty()) {
                IconButton(onClick = viewModel::clearChat, modifier = Modifier.size(34.dp)) {
                    Icon(
                        Icons.Rounded.Delete,
                        contentDescription = "Clear chat",
                        modifier = Modifier.size(17.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.width(2.dp))
            }
            OutlinedTextField(
                value = draft,
                onValueChange = { draft = it },
                modifier = Modifier.weight(1f),
                placeholder = { Text("Message MYTHOS…", fontSize = 13.5.sp) },
                maxLines = 5,
                shape = RoundedCornerShape(22.dp),
            )
            Spacer(Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(CircleShape)
                    .background(
                        brush = if (state.sending) SolidColor(MaterialTheme.colorScheme.error) else AiAccentBrush,
                    )
                    .clickable {
                        if (state.sending) {
                            viewModel.stop()
                        } else {
                            viewModel.send(draft)
                            draft = ""
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    if (state.sending) Icons.Rounded.Stop else Icons.Rounded.Send,
                    contentDescription = if (state.sending) "Stop" else "Send",
                    tint = Color.White,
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
    onOpenKeys: () -> Unit,
    onOpenSwitcher: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 22.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        SparkOrb(size = 46)
        Spacer(Modifier.height(14.dp))
        Text("Ask anything", fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
        Spacer(Modifier.height(7.dp))
        Text(
            if (state.keyConfigured) {
                "${state.provider.shortLabel} answers with your own key, straight from this phone. " +
                    "No middleman, no shared quota."
            } else {
                "Add a free API key first — the Providers tab shows exactly where to create one."
            },
            fontSize = 12.5.sp,
            lineHeight = 18.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(16.dp))
        listOf(
            "What should I watch tonight?",
            "Summarise my watchlist",
            "Explain this show like I'm five",
        ).forEach { suggestion ->
            Box(
                modifier = Modifier
                    .padding(vertical = 3.dp)
                    .clip(RoundedCornerShape(50))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                    .clickable { onSuggestion(suggestion) }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            ) {
                Text(suggestion, fontSize = 12.sp)
            }
        }
        Spacer(Modifier.height(18.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SecondaryButton(label = "Change model", modifier = Modifier.width(132.dp)) { onOpenSwitcher() }
            SecondaryButton(label = "API keys", modifier = Modifier.width(110.dp)) { onOpenKeys() }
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
                .fillMaxWidth(0.9f)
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
            Column {
                when {
                    message.error != null -> Text(
                        message.error,
                        fontSize = 12.5.sp,
                        lineHeight = 18.sp,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                    )
                    message.streaming && message.text.isBlank() -> Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(12.dp),
                            strokeWidth = 1.6.dp,
                            color = AiAzure,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Thinking…", fontSize = 12.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    else -> Text(
                        message.text,
                        fontSize = 13.5.sp,
                        lineHeight = 19.sp,
                        color = if (isUser) Color.White else MaterialTheme.colorScheme.onSurface,
                    )
                }
                if (message.streaming && message.text.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Box(Modifier.size(8.dp).clip(CircleShape).background(AiAzure))
                }
            }
        }
    }
}
