package app.mythos.ui.ai

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.mythos.ai.AiSessionSummary
import app.mythos.ai.AiUiState

/**
 * The list of saved chats.
 *
 * The view model has saved every finished answer since the panel was built — `newChat`, `openChat`,
 * `deleteChat` and `clearHistory` all existed and none of them had a caller, and `historyOpen` was
 * read by no composable. So a user was pinned to one conversation that grew until the trimming
 * budget threw the first turns away, with no way to start over or go back. This is that surface.
 */
@Composable
internal fun AiChatHistory(
    state: AiUiState,
    onOpen: (Long) -> Unit,
    onDelete: (Long) -> Unit,
    onNew: () -> Unit,
    onClear: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var deleteId by remember { mutableStateOf<Long?>(null) }
    var clearAll by remember { mutableStateOf(false) }

    Column(modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().padding(top = 2.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // 48dp, same rule as Settings: a back arrow under 48dp is a miss waiting to happen.
            IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                Icon(
                    Icons.Rounded.ArrowBack,
                    contentDescription = "Back to the chat",
                    modifier = Modifier.size(20.dp),
                )
            }
            Column(Modifier.weight(1f)) {
                Text("Chats", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                Text(
                    if (state.sessions.isEmpty()) {
                        "nothing saved yet"
                    } else {
                        "${state.sessions.size} saved · stored on this phone"
                    },
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onNew, modifier = Modifier.size(44.dp)) {
                Icon(
                    Icons.Rounded.Add,
                    contentDescription = "New chat",
                    modifier = Modifier.size(19.dp),
                )
            }
        }

        Spacer(Modifier.height(4.dp))

        if (state.sessions.isEmpty()) {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    "No saved chats",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "Answers are kept on this phone as you talk. Nothing is uploaded by MYTHOS.",
                    fontSize = 10.sp,
                    lineHeight = 14.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                )
            }
            return@Column
        }

        LazyColumn(
            Modifier.fillMaxWidth().weight(1f),
            contentPadding = PaddingValues(top = 2.dp, bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            items(state.sessions, key = { it.id }) { session ->
                ChatRow(
                    session = session,
                    active = session.id == state.activeSessionId,
                    onOpen = { onOpen(session.id) },
                    onDelete = { deleteId = session.id },
                )
            }
        }

        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = { clearAll = true }) {
                Text("Clear all chats", fontSize = 11.sp)
            }
        }
    }

    deleteId?.let { id ->
        AlertDialog(
            onDismissRequest = { deleteId = null },
            title = { Text("Delete this chat?", fontSize = 15.sp) },
            text = { Text("It is removed from this phone. This cannot be undone.", fontSize = 12.sp) },
            confirmButton = {
                TextButton(onClick = {
                    onDelete(id)
                    deleteId = null
                }) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { deleteId = null }) { Text("Keep") }
            },
        )
    }

    if (clearAll) {
        AlertDialog(
            onDismissRequest = { clearAll = false },
            title = { Text("Clear every chat?", fontSize = 15.sp) },
            text = { Text("All saved conversations on this phone are deleted. Keys are not affected.", fontSize = 12.sp) },
            confirmButton = {
                TextButton(onClick = {
                    onClear()
                    clearAll = false
                }) { Text("Clear all") }
            },
            dismissButton = {
                TextButton(onClick = { clearAll = false }) { Text("Keep") }
            },
        )
    }
}

@Composable
private fun ChatRow(
    session: AiSessionSummary,
    active: Boolean,
    onOpen: () -> Unit,
    onDelete: () -> Unit,
) {
    val accent = MaterialTheme.colorScheme.primary
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(
                if (active) accent.copy(alpha = 0.12f)
                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.28f),
            )
            .border(
                1.dp,
                if (active) accent.copy(alpha = 0.40f)
                else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.30f),
                RoundedCornerShape(14.dp),
            )
            .clickable(onClick = onOpen)
            .heightIn(min = 56.dp)
            .padding(start = 12.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                session.title.ifBlank { "Conversation" },
                fontSize = 12.5.sp,
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                "${session.messageCount} messages · ${ago(session.updatedAt)}" +
                    if (active) " · open" else "",
                fontSize = 10.sp,
                maxLines = 1,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        IconButton(onClick = onDelete, modifier = Modifier.size(40.dp)) {
            Icon(
                Icons.Rounded.Delete,
                contentDescription = "Delete ${session.title}",
                modifier = Modifier.size(16.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
            )
        }
    }
}

/** "3m ago" is what people read; a date is not. */
private fun ago(millis: Long): String {
    val minutes = ((System.currentTimeMillis() - millis) / 60_000).coerceAtLeast(0)
    return when {
        minutes < 1 -> "just now"
        minutes < 60 -> "${minutes}m ago"
        minutes < 24 * 60 -> "${minutes / 60}h ago"
        else -> "${minutes / (24 * 60)}d ago"
    }
}
