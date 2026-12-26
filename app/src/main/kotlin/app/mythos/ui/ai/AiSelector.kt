package app.mythos.ui.ai

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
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
import app.mythos.ai.PickerStep
import app.mythos.ai.domain.AiProviderSpec
import app.mythos.ai.domain.AiProviders

/**
 * The whole switching flow, in one surface, in two steps.
 *
 * Step 1 — **which provider**. Step 2 — **which of that provider's models**. Nothing else is on
 * screen, nothing navigates away, and the conversation behind it never scrolls or reloads.
 */
@Composable
internal fun AiSelector(
    state: AiUiState,
    onPickProvider: (AiProviderSpec) -> Unit,
    onPickModel: (AiProviderSpec, String) -> Unit,
    onRefresh: (AiProviderSpec) -> Unit,
    onBack: () -> Unit,
    onClose: () -> Unit,
    onOpenProviderSettings: () -> Unit,
) {
    when (state.pickerStep) {
        PickerStep.PROVIDER -> ProviderStep(
            state = state,
            onPickProvider = onPickProvider,
            onClose = onClose,
            onOpenProviderSettings = onOpenProviderSettings,
        )

        PickerStep.MODEL -> ModelStep(
            state = state,
            spec = AiProviders.byId(state.pickerProviderId),
            onPickModel = onPickModel,
            onRefresh = onRefresh,
            onBack = onBack,
            onClose = onClose,
            onOpenProviderSettings = onOpenProviderSettings,
        )

        PickerStep.CLOSED -> Unit
    }
}

// --- step 1: providers ------------------------------------------------------------------------

@Composable
private fun ProviderStep(
    state: AiUiState,
    onPickProvider: (AiProviderSpec) -> Unit,
    onClose: () -> Unit,
    onOpenProviderSettings: () -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Choose provider", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
            Spacer(Modifier.weight(1f))
            IconButton(onClick = onClose, modifier = Modifier.size(26.dp)) {
                Icon(Icons.Rounded.Close, contentDescription = "Close", modifier = Modifier.size(15.dp))
            }
        }
        Spacer(Modifier.height(4.dp))

        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 340.dp)) {
            items(AiProviders.all, key = { it.id }) { spec ->
                val keyed = state.isKeyed(spec.id)
                val models = state.modelsFor(spec.id)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 1.5.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            if (spec.id == state.providerId) {
                                Color(spec.accent).copy(alpha = 0.12f)
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
                            },
                        )
                        .clickable { onPickProvider(spec) }
                        .padding(horizontal = 10.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ProviderAvatar(spec, size = 28)
                    Spacer(Modifier.width(9.dp))
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                spec.label,
                                fontSize = 12.5.sp,
                                fontWeight = if (spec.id == state.providerId) FontWeight.SemiBold else FontWeight.Normal,
                            )
                            if (spec.id == state.providerId) {
                                Spacer(Modifier.width(6.dp))
                                Text("in use", fontSize = 8.5.sp, color = Color(spec.accent))
                            }
                        }
                        Text(
                            when {
                                !keyed -> "No API key — tap to see how to add one"
                                models.isNotEmpty() -> "${models.size} models"
                                else -> "Key saved · loading models"
                            },
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (state.isLoading(spec.id)) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(11.dp),
                            strokeWidth = 1.4.dp,
                            color = Color(spec.accent),
                        )
                        Spacer(Modifier.width(6.dp))
                    }
                    StatusDot(if (keyed) DotState.OK else DotState.IDLE, size = 6)
                }
            }
        }

        Spacer(Modifier.height(8.dp))
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .clickable(onClick = onOpenProviderSettings)
                .padding(vertical = 6.dp),
            horizontalArrangement = Arrangement.Center,
        ) {
            Text(
                "Add or change API keys in Settings",
                fontSize = 10.5.sp,
                color = AiAzure,
            )
        }
    }
}

// --- step 2: models ---------------------------------------------------------------------------

@Composable
private fun ModelStep(
    state: AiUiState,
    spec: AiProviderSpec,
    onPickModel: (AiProviderSpec, String) -> Unit,
    onRefresh: (AiProviderSpec) -> Unit,
    onBack: () -> Unit,
    onClose: () -> Unit,
    onOpenProviderSettings: () -> Unit,
) {
    var query by remember(spec.id) { mutableStateOf("") }
    val accent = Color(spec.accent)
    val keyed = state.isKeyed(spec.id)
    val models = state.modelsFor(spec.id)
    val filtered = remember(models, query) {
        if (query.isBlank()) models else models.filter { it.contains(query, ignoreCase = true) }
    }

    Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack, modifier = Modifier.size(26.dp)) {
                Icon(Icons.Rounded.ArrowBack, contentDescription = "Providers", modifier = Modifier.size(15.dp))
            }
            Spacer(Modifier.width(2.dp))
            Text("${spec.shortLabel} models", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
            Spacer(Modifier.width(7.dp))
            if (state.isLoading(spec.id)) {
                CircularProgressIndicator(modifier = Modifier.size(10.dp), strokeWidth = 1.4.dp, color = accent)
            } else if (models.isNotEmpty()) {
                Text("${models.size}", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.weight(1f))
            if (keyed) {
                IconButton(onClick = { onRefresh(spec) }, modifier = Modifier.size(26.dp)) {
                    Icon(
                        Icons.Rounded.Refresh,
                        contentDescription = "Reload",
                        modifier = Modifier.size(14.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            IconButton(onClick = onClose, modifier = Modifier.size(26.dp)) {
                Icon(Icons.Rounded.Close, contentDescription = "Close", modifier = Modifier.size(15.dp))
            }
        }

        Spacer(Modifier.height(6.dp))
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("Search ${spec.shortLabel} models", fontSize = 12.sp) },
            leadingIcon = {
                Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(15.dp))
            },
            singleLine = true,
            shape = RoundedCornerShape(11.dp),
        )
        Spacer(Modifier.height(6.dp))

        when {
            !keyed -> NotReadyBox(
                text = "${spec.label} has no API key yet. Add one in Settings → AI & API keys, " +
                    "then this list fills itself.",
                accent = accent,
                onClick = onOpenProviderSettings,
            )

            filtered.isEmpty() && state.isLoading(spec.id) -> NotReadyBox(
                text = "Asking ${spec.label} which models this key can use…",
                accent = accent,
                onClick = {},
            )

            filtered.isEmpty() -> NotReadyBox(
                text = state.noteFor(spec.id) ?: "No models cached yet — tap reload.",
                accent = accent,
                onClick = { onRefresh(spec) },
            )

            else -> LazyColumn(
                Modifier.fillMaxWidth().heightIn(max = 320.dp),
                contentPadding = PaddingValues(bottom = 4.dp),
            ) {
                items(filtered, key = { it }) { id ->
                    val selected = state.providerId == spec.id && state.model == id
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = 1.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected) accent.copy(alpha = 0.13f) else Color.Transparent)
                            .clickable { onPickModel(spec, id) }
                            .padding(horizontal = 9.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            id,
                            fontSize = 11.5.sp,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = if (selected) accent else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                        if (selected) {
                            Icon(
                                Icons.Rounded.Check,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp),
                                tint = accent,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NotReadyBox(text: String, accent: Color, onClick: () -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 54.dp)
            .clip(RoundedCornerShape(11.dp))
            .border(1.dp, accent.copy(alpha = 0.3f), RoundedCornerShape(11.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 12.dp),
    ) {
        Text(text, fontSize = 10.5.sp, lineHeight = 15.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
