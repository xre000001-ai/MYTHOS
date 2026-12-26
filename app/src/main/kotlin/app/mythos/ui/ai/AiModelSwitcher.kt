package app.mythos.ui.ai

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import app.mythos.ai.AiUiState
import app.mythos.ai.domain.AiModel
import app.mythos.ai.domain.AiProviderSpec
import app.mythos.ai.domain.AiProviders

/**
 * One sheet that answers both questions at once: which provider, and which model.
 *
 * Cached catalogues are shown immediately (no spinner on open), grouped per provider, searchable
 * across every provider at once, and a single tap moves provider + model together — so switching
 * from Groq to Gemini is one gesture instead of two screens.
 */
@Composable
internal fun AiModelSwitcher(
    state: AiUiState,
    onPick: (AiProviderSpec, String) -> Unit,
    onRefresh: (AiProviderSpec) -> Unit,
    onAddKey: () -> Unit,
    onClose: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var keyedOnly by remember { mutableStateOf(false) }
    var collapsed by remember { mutableStateOf(setOf<String>()) }

    val filtered = remember(query, keyedOnly, collapsed, state.catalog, state.keyed, state.providerId) {
        buildRows(state, query, keyedOnly, collapsed)
    }

    Dialog(onDismissRequest = onClose) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.fillMaxWidth().fillMaxHeight(0.86f).padding(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Switch model", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                        Text(
                            "${state.keyed.size} provider(s) ready · ${state.catalog.values.sumOf { it.size }} models known",
                            fontSize = 10.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = onClose, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(17.dp))
                    }
                }

                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("Search every provider's models", fontSize = 12.5.sp) },
                    leadingIcon = {
                        Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(17.dp))
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(13.dp),
                )

                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip("All", !keyedOnly) { keyedOnly = false }
                    FilterChip("With a key", keyedOnly) { keyedOnly = true }
                    Spacer(Modifier.weight(1f))
                    if (state.keyed.isEmpty()) {
                        FilterChip("Add a key", true, onClick = onAddKey)
                    }
                }

                Spacer(Modifier.height(8.dp))
                LazyColumn(Modifier.weight(1f)) {
                    items(filtered, key = { it.key }) { row ->
                        when (row) {
                            is SwitchRow.Header -> ProviderHeaderRow(
                                row = row,
                                onToggle = {
                                    collapsed = if (collapsed.contains(row.spec.id)) {
                                        collapsed - row.spec.id
                                    } else {
                                        collapsed + row.spec.id
                                    }
                                },
                                onRefresh = { onRefresh(row.spec) },
                            )
                            is SwitchRow.Model -> ModelRow(
                                id = row.id,
                                accent = Color(row.spec.accent),
                                selected = row.selected,
                                free = row.id.contains(":free"),
                                onClick = { onPick(row.spec, row.id) },
                            )
                            is SwitchRow.Empty -> EmptyHintRow(row.text, onAddKey)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FilterChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(
                if (selected) AiAzure.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 6.dp),
    ) {
        Text(
            label,
            fontSize = 11.sp,
            color = if (selected) AiAzure else MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
        )
    }
}

@Composable
private fun ProviderHeaderRow(
    row: SwitchRow.Header,
    onToggle: () -> Unit,
    onRefresh: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onToggle)
            .padding(horizontal = 4.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ProviderAvatar(row.spec, size = 26)
        Spacer(Modifier.width(9.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(row.spec.label, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                if (row.spec.id == row.activeProviderId) {
                    Spacer(Modifier.width(6.dp))
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(50))
                            .background(AiAzure.copy(alpha = 0.16f))
                            .padding(horizontal = 6.dp, vertical = 1.dp),
                    ) {
                        Text("CURRENT", fontSize = 7.5.sp, fontWeight = FontWeight.Bold, color = AiAzure)
                    }
                }
            }
            Text(
                when {
                    !row.keyed -> "No API key — tap Add a key"
                    row.count == 0 -> "Loading models…"
                    row.live -> "${row.count} models from the provider"
                    else -> "${row.count} suggested models"
                },
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (row.loading) {
            CircularProgressIndicator(modifier = Modifier.size(11.dp), strokeWidth = 1.5.dp, color = AiAzure)
        } else if (row.keyed) {
            IconButton(onClick = onRefresh, modifier = Modifier.size(26.dp)) {
                Icon(
                    Icons.Rounded.Refresh,
                    contentDescription = "Reload",
                    modifier = Modifier.size(15.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun ModelRow(
    id: String,
    accent: Color,
    selected: Boolean,
    free: Boolean,
    onClick: () -> Unit,
) {
    val model = AiModel(id = id, providerId = "")
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 1.dp)
            .clip(RoundedCornerShape(11.dp))
            .background(if (selected) accent.copy(alpha = 0.13f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            id,
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
            color = if (selected) accent else MaterialTheme.colorScheme.onSurface,
        )
        if (free) {
            Box(
                Modifier
                    .clip(RoundedCornerShape(50))
                    .background(AiOk.copy(alpha = 0.16f))
                    .padding(horizontal = 6.dp, vertical = 1.dp),
            ) {
                Text("FREE", fontSize = 7.5.sp, fontWeight = FontWeight.Bold, color = AiOk)
            }
            Spacer(Modifier.width(6.dp))
        }
        Box(
            Modifier
                .clip(RoundedCornerShape(50))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                .padding(horizontal = 6.dp, vertical = 1.dp),
        ) {
            Text(model.family, fontSize = 7.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (selected) {
            Spacer(Modifier.width(6.dp))
            Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(15.dp), tint = accent)
        }
    }
}

@Composable
private fun EmptyHintRow(text: String, onAddKey: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp)
            .clip(RoundedCornerShape(11.dp))
            .border(
                1.dp,
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                RoundedCornerShape(11.dp),
            )
            .clickable(onClick = onAddKey)
            .padding(horizontal = 11.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.Rounded.Key,
            contentDescription = null,
            modifier = Modifier.size(14.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.width(8.dp))
        Text(text, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

// --- row model --------------------------------------------------------------------------------

private sealed interface SwitchRow {
    val key: String

    data class Header(
        val spec: AiProviderSpec,
        val keyed: Boolean,
        val count: Int,
        val live: Boolean,
        val loading: Boolean,
        val expanded: Boolean,
        val activeProviderId: String,
        val hasModels: Boolean,
    ) : SwitchRow {
        override val key: String get() = "h-${spec.id}"
    }

    data class Model(
        val spec: AiProviderSpec,
        val id: String,
        val selected: Boolean,
    ) : SwitchRow {
        override val key: String get() = "m-${spec.id}-$id"
    }

    data class Empty(val text: String, override val key: String) : SwitchRow
}

private fun buildRows(
    state: AiUiState,
    query: String,
    keyedOnly: Boolean,
    collapsed: Set<String>,
): List<SwitchRow> {
    val rows = mutableListOf<SwitchRow>()
    val needle = query.trim().lowercase()

    val ordered = AiProviders.all.sortedWith(
        compareByDescending<AiProviderSpec> { state.isKeyed(it.id) }
            .thenByDescending { it.id == state.providerId },
    )

    ordered.forEach { spec ->
        if (keyedOnly && !state.isKeyed(spec.id)) return@forEach
        val all = state.modelsFor(spec.id)
        val matching = if (needle.isEmpty()) all else all.filter { it.lowercase().contains(needle) }
        if (needle.isNotEmpty() && matching.isEmpty()) return@forEach

        val isCollapsed = collapsed.contains(spec.id) && needle.isEmpty()
        rows.add(
            SwitchRow.Header(
                spec = spec,
                keyed = state.isKeyed(spec.id),
                count = all.size,
                live = state.isLive(spec.id),
                loading = state.isLoading(spec.id),
                expanded = !isCollapsed,
                activeProviderId = state.providerId,
                hasModels = all.isNotEmpty(),
            ),
        )

        if (isCollapsed) return@forEach

        if (!state.isKeyed(spec.id)) {
            rows.add(SwitchRow.Empty("${spec.label} needs a key — tap to add one", "e-${spec.id}"))
            return@forEach
        }

        if (matching.isEmpty()) {
            rows.add(
                SwitchRow.Empty(
                    "${spec.label}: no models cached yet — tap the reload arrow",
                    "e-${spec.id}",
                ),
            )
            return@forEach
        }

        matching.forEach { id ->
            rows.add(
                SwitchRow.Model(
                    spec = spec,
                    id = id,
                    selected = state.providerId == spec.id && state.model == id,
                ),
            )
        }
    }

    if (rows.isEmpty()) {
        rows.add(
            SwitchRow.Empty(
                if (needle.isEmpty()) "No provider has a key yet." else "Nothing matches “$query”.",
                "e-none",
            ),
        )
    }
    return rows
}
