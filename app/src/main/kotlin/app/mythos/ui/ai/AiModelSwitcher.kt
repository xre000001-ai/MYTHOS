package app.mythos.ui.ai

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.mythos.ai.AiUiState
import app.mythos.ai.domain.AiProviderSpec
import app.mythos.ai.domain.AiProviders

/**
 * The inline model picker.
 *
 * It lives *inside* the panel, under the header — switching provider or model never opens another
 * screen and never loses the conversation. A provider rail on top, a searchable model list below,
 * both driven by the cached catalogue so it appears instantly and scrolls at frame rate.
 *
 * @param compact true when rendered in a narrow column, false in the wide two-pane layout.
 */
@Composable
internal fun AiModelPanel(
    state: AiUiState,
    compact: Boolean,
    onPick: (AiProviderSpec, String) -> Unit,
    onRefresh: (AiProviderSpec) -> Unit,
    onClose: () -> Unit,
    onOpenProviderSettings: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var providerFilter by remember { mutableStateOf<String?>(null) }

    val visibleProviders = remember(state.keyed, providerFilter) {
        AiProviders.all.sortedWith(
            compareByDescending<AiProviderSpec> { state.isKeyed(it.id) }
                .thenByDescending { it.id == state.providerId },
        ).filter { providerFilter == null || it.id == providerFilter }
    }

    val rows = remember(state.catalog, query, providerFilter, state.keyed, state.providerId, state.model) {
        buildRows(state, query, providerFilter)
    }

    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = if (compact) 12.dp else 4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Switch model", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
            Spacer(Modifier.width(8.dp))
            Text(
                "${state.keyed.size} providers · ${state.catalog.values.sumOf { it.size }} models",
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.weight(1f))
            IconButton(onClick = onOpenProviderSettings, modifier = Modifier.size(26.dp)) {
                Icon(
                    Icons.Rounded.Settings,
                    contentDescription = "Provider settings",
                    modifier = Modifier.size(15.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onClose, modifier = Modifier.size(26.dp)) {
                Icon(Icons.Rounded.Close, contentDescription = "Close", modifier = Modifier.size(15.dp))
            }
        }

        Spacer(Modifier.height(8.dp))
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(end = 8.dp),
        ) {
            item("all") {
                ProviderChip(
                    label = "All",
                    accent = AiAzure,
                    selected = providerFilter == null,
                    keyed = state.keyed.isNotEmpty(),
                    onClick = { providerFilter = null },
                )
            }
            items(visibleProviders, key = { it.id }) { spec ->
                ProviderChip(
                    label = spec.shortLabel,
                    accent = Color(spec.accent),
                    selected = providerFilter == spec.id,
                    keyed = state.isKeyed(spec.id),
                    loading = state.isLoading(spec.id),
                    onClick = { providerFilter = spec.id },
                )
            }
        }

        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("Search models", fontSize = 12.5.sp) },
            leadingIcon = {
                Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(16.dp))
            },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
        )

        Spacer(Modifier.height(8.dp))
        LazyColumn(
            modifier = Modifier.fillMaxWidth().heightIn(max = if (compact) 300.dp else 420.dp),
        ) {
            items(rows, key = { it.key }) { row ->
                when (row) {
                    is SwitchRow.Header -> ProviderHeaderRow(
                        row = row,
                        onRefresh = { onRefresh(row.spec) },
                    )
                    is SwitchRow.Model -> ModelRow(
                        id = row.id,
                        accent = Color(row.spec.accent),
                        selected = row.selected,
                        used = row.used,
                        limit = row.limit,
                        onClick = { onPick(row.spec, row.id) },
                    )
                    is SwitchRow.Empty -> EmptyRow(row.text)
                }
            }
        }
    }
}

@Composable
private fun ProviderChip(
    label: String,
    accent: Color,
    selected: Boolean,
    keyed: Boolean,
    loading: Boolean = false,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) accent.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (loading) {
            CircularProgressIndicator(modifier = Modifier.size(9.dp), strokeWidth = 1.3.dp, color = accent)
            Spacer(Modifier.width(6.dp))
        } else {
            StatusDot(if (keyed) DotState.OK else DotState.IDLE, size = 6)
            Spacer(Modifier.width(6.dp))
        }
        Text(
            label,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) accent else MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun ProviderHeaderRow(row: SwitchRow.Header, onRefresh: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ProviderAvatar(row.spec, size = 22)
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Text(row.spec.label, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
            Text(
                when {
                    !row.keyed -> "No key — add one in Settings"
                    row.count == 0 -> "Loading models…"
                    row.live -> "${row.count} models · live"
                    else -> "${row.count} suggested models"
                },
                fontSize = 9.5.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (row.keyed) {
            IconButton(onClick = onRefresh, modifier = Modifier.size(24.dp)) {
                Icon(
                    Icons.Rounded.Refresh,
                    contentDescription = "Reload",
                    modifier = Modifier.size(13.dp),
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
    used: Int,
    limit: Int?,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 1.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) accent.copy(alpha = 0.12f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            id,
            fontSize = 11.5.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier.weight(1f),
            color = if (selected) accent else MaterialTheme.colorScheme.onSurface,
        )
        if (id.contains(":free")) {
            Spacer(Modifier.width(6.dp))
            MiniBadge("FREE", AiOk)
        }
        if (limit != null && used > 0) {
            Spacer(Modifier.width(6.dp))
            MiniBadge("$used/$limit", if (used >= limit) AiWarn else MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (selected) {
            Spacer(Modifier.width(6.dp))
            Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(14.dp), tint = accent)
        }
    }
}

@Composable
private fun MiniBadge(text: String, color: Color) {
    Box(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = 0.14f))
            .padding(horizontal = 5.dp, vertical = 1.dp),
    ) {
        Text(text, fontSize = 7.5.sp, fontWeight = FontWeight.Medium, color = color)
    }
}

@Composable
private fun EmptyRow(text: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp)
            .clip(RoundedCornerShape(10.dp))
            .border(
                1.dp,
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                RoundedCornerShape(10.dp),
            )
            .padding(horizontal = 10.dp, vertical = 9.dp),
    ) {
        Text(text, fontSize = 10.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

// --- rows -------------------------------------------------------------------------------------

private sealed interface SwitchRow {
    val key: String

    data class Header(
        val spec: AiProviderSpec,
        val keyed: Boolean,
        val count: Int,
        val live: Boolean,
    ) : SwitchRow {
        override val key: String get() = "h-${spec.id}"
    }

    data class Model(
        val spec: AiProviderSpec,
        val id: String,
        val selected: Boolean,
        val used: Int,
        val limit: Int?,
    ) : SwitchRow {
        override val key: String get() = "m-${spec.id}-$id"
    }

    data class Empty(val text: String, override val key: String) : SwitchRow
}

private fun buildRows(state: AiUiState, query: String, providerFilter: String?): List<SwitchRow> {
    val rows = mutableListOf<SwitchRow>()
    val needle = query.trim().lowercase()
    val providers = AiProviders.all
        .sortedWith(
            compareByDescending<AiProviderSpec> { state.isKeyed(it.id) }
                .thenByDescending { it.id == state.providerId },
        )
        .filter { providerFilter == null || it.id == providerFilter }

    providers.forEach { spec ->
        val all = state.modelsFor(spec.id)
        val matching = if (needle.isEmpty()) all else all.filter { it.lowercase().contains(needle) }
        if (needle.isNotEmpty() && matching.isEmpty()) return@forEach

        rows.add(
            SwitchRow.Header(
                spec = spec,
                keyed = state.isKeyed(spec.id),
                count = all.size,
                live = state.isLive(spec.id),
            ),
        )
        if (!state.isKeyed(spec.id)) {
            rows.add(SwitchRow.Empty("${spec.label} needs a key — Settings → AI providers", "e-${spec.id}"))
            return@forEach
        }
        if (matching.isEmpty()) {
            rows.add(SwitchRow.Empty("${spec.label}: tap reload to fetch the list", "e-${spec.id}"))
            return@forEach
        }
        matching.forEach { id ->
            rows.add(
                SwitchRow.Model(
                    spec = spec,
                    id = id,
                    selected = state.providerId == spec.id && state.model == id,
                    used = state.usedToday(spec.id),
                    limit = spec.freeDailyLimit,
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
