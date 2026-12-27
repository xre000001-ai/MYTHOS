package app.mythos.ui.ai

import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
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
import app.mythos.ai.domain.ModelKind
import app.mythos.ai.domain.AiProviders

/**
 * The provider menu: **only** providers that already have a key.
 *
 * A provider without a key is not a choice, so it is not listed. That is the whole rule — the orb
 * never asks for keys, it only lets you pick between the ones you configured in
 * Settings → Integrations → AI & API Keys.
 */
@Composable
internal fun ProviderMenu(
    state: AiUiState,
    onPick: (AiProviderSpec) -> Unit,
) {
    val available = AiProviders.all.filter { state.isKeyed(it.id) }

    Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp)) {
        Text(
            "Provider",
            fontSize = 9.5.sp,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 2.dp, bottom = 4.dp),
        )

        if (available.isEmpty()) {
            Text(
                "No provider connected yet.",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 10.dp, horizontal = 2.dp),
            )
            return@Column
        }

        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 264.dp)) {
            items(available, key = { it.id }) { spec ->
                val accent = Color(spec.accent)
                val selected = spec.id == state.providerId
                val models = state.modelsFor(spec.id)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 1.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(if (selected) accent.copy(alpha = 0.13f) else Color.Transparent)
                        .clickable { onPick(spec) }
                        .padding(horizontal = 9.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ProviderAvatar(spec, size = 24)
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            spec.label,
                            fontSize = 12.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        )
                        Text(
                            when {
                                state.isLoading(spec.id) -> "loading models…"
                                models.isEmpty() -> "no models fetched yet"
                                state.isLive(spec.id) -> "${models.size} models"
                                else -> "${models.size} suggested"
                            },
                            fontSize = 9.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (state.isLoading(spec.id)) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(10.dp),
                            strokeWidth = 1.3.dp,
                            color = accent,
                        )
                    } else if (selected) {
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

/** The model menu for the provider that is currently selected. */
@Composable
internal fun ModelMenu(
    state: AiUiState,
    onPick: (String) -> Unit,
) {
    // Providers do return the same id twice (mirrored aliases); a lazy list with a duplicate key
    // throws at runtime, so the menu lists each model once.
    val models = remember(state.providerId, state.catalog) { state.models.distinct() }
    // Open on the selection. A provider with 300 models (OpenRouter) otherwise presents the top of
    // the alphabet, and the row under the finger is rarely the row the user meant.
    val listState = rememberLazyListState()
    val selectedIndex = models.indexOf(state.model)
    LaunchedEffect(state.providerId, models.size) {
        if (selectedIndex > 0) listState.scrollToItem((selectedIndex - 1).coerceAtLeast(0))
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                state.provider.shortLabel + " model" +
                    if (state.isLive(state.providerId)) "" else " · suggested, not fetched with your key",
                fontSize = 9.5.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 2.dp),
            )
            Spacer(Modifier.weight(1f))
            if (state.isLoading(state.providerId)) {
                CircularProgressIndicator(
                    modifier = Modifier.size(10.dp),
                    strokeWidth = 1.3.dp,
                    color = Color(state.provider.accent),
                )
            }
        }
        Spacer(Modifier.height(4.dp))

        if (models.isEmpty()) {
            Text(
                if (state.isLoading(state.providerId)) {
                    "Fetching models…"
                } else {
                    state.provider.modelHint
                },
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 8.dp, horizontal = 2.dp),
            )
            return@Column
        }

        val accent = Color(state.provider.accent)
        LazyColumn(state = listState, modifier = Modifier.fillMaxWidth().heightIn(max = 300.dp)) {
            items(models, key = { it }) { id ->
                val selected = state.model == id
                // Context window, straight from the provider's /models reply. Blank for providers
                // that do not publish it (Anthropic), so nothing is invented.
                val info = state.infoFor(id)
                val detail = info?.detailLine.orEmpty()
                // "GPT OSS 20B" is what the provider calls it; the id is only for people who need it.
                val title = info?.label?.takeIf { it.isNotBlank() } ?: id
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 1.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (selected) accent.copy(alpha = 0.13f) else Color.Transparent)
                        .clickable { onPick(id) }
                        .padding(horizontal = 9.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                title,
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                                color = if (selected) accent.forText(isSystemInDarkTheme())
                                else MaterialTheme.colorScheme.onSurface,
                            )
                            // Non-chat models are in the list now instead of being deleted from it,
                            // so each one says what it is before it is picked.
                            when (info?.kind) {
                                ModelKind.IMAGE -> KindTag("image", accent)
                                ModelKind.AUDIO -> KindTag("audio", accent)
                                ModelKind.EMBED -> KindTag("embed", accent)
                                ModelKind.OTHER -> KindTag("tool", accent)
                                else -> Unit
                            }
                        }
                        if (detail.isNotEmpty()) {
                            Text(
                                detail,
                                fontSize = 9.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                            )
                        }
                        if (title != id) {
                            Text(
                                id,
                                fontSize = 9.5.sp,
                                fontFamily = FontFamily.Monospace,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                            )
                        }
                    }
                    if (selected) {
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

        // The contract, stated where the choice is made: the pick is what answers, and a refusal is
        // shown as a refusal rather than covered by another model's reply.
        Text(
            "The selected model answers. A rejection is reported, not swapped for another.",
            fontSize = 9.sp,
            lineHeight = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
            modifier = Modifier.padding(top = 4.dp, bottom = 2.dp, start = 2.dp, end = 2.dp),
        )
    }
}

/** A one-word hint that a model is not a chat model. */
@Composable
private fun KindTag(label: String, accent: Color) {
    Box(
        Modifier
            .padding(start = 6.dp)
            .clip(RoundedCornerShape(50))
            .background(accent.copy(alpha = 0.18f))
            .padding(horizontal = 6.dp, vertical = 1.dp),
    ) {
        Text(
            label,
            fontSize = 8.5.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.3.sp,
            color = accent.forText(isSystemInDarkTheme()),
        )
    }
}
