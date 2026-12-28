package app.mythos.ui.ai

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.SheetValue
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.mythos.ai.domain.AiProviderSpec
import app.mythos.core.designsystem.theme.MythosColors

/**
 * Which provider and which model: the app's own bottom sheet, two short steps, no explanation.
 *
 * The title names the step, the rows are the choices, the tick is what is set. One implementation
 * for every place that has to ask the question — the search query's model, and the orb's model when
 * it is held down — so the two can never drift apart in look or behaviour.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiModelPickerSheet(
    /** Providers that can actually answer on this device. Order is the caller's. */
    providers: List<AiProviderSpec>,
    /** That provider's models, live from the provider's own reply. */
    modelsFor: (String) -> List<String>,
    selectedProviderId: String,
    selectedModel: String,
    loading: Boolean,
    accent: Color,
    onPick: (AiProviderSpec, String) -> Unit,
    onDismiss: () -> Unit,
    title: String = "Model",
    /** A failed save or a missing key, shown above the rows. */
    message: String? = null,
    /** When not null, a first row with this label that clears the pin. */
    automaticLabel: String? = null,
    onAutomatic: (() -> Unit)? = null,
    emptyLabel: String = "No text models for this key.",
    onAddKey: (() -> Unit)? = null,
) {
    var browsing by remember { mutableStateOf<String?>(null) }
    val browsingSpec = providers.firstOrNull { it.id == browsing }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        // The list is long enough to scroll, and a drag at its top used to be taken by the sheet
        // instead of the list — the same fall-through that closed the chat panel.
        sheetState = rememberModalBottomSheetState(
            skipPartiallyExpanded = true,
            confirmValueChange = { it != SheetValue.Hidden },
        ),
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        // The same sheet surface, handle and scrim the addon and assistant sheets use.
        containerColor = Color(0xFF0E0F14),
        scrimColor = Color.Black.copy(alpha = 0.66f),
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 12.dp, bottom = 4.dp)
                    .width(36.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.22f)),
            )
        },
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxWidth()
                .padding(start = 20.dp, end = 20.dp, bottom = 26.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = browsingSpec?.label ?: title,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.2).sp,
                    color = MythosColors.TextPrimary,
                    modifier = Modifier.weight(1f),
                )
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.06f))
                        .clickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = "Close",
                        tint = MythosColors.TextSecondary,
                        modifier = Modifier.size(15.dp),
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            Box(modifier = Modifier.heightIn(max = 420.dp)) {
                Crossfade(
                    targetState = browsingSpec,
                    animationSpec = tween(durationMillis = 200),
                    label = "modelPickerStep",
                ) { spec ->
                    if (spec == null) {
                        ProviderStep(
                            providers = providers,
                            message = message,
                            loading = loading,
                            accent = accent,
                            automaticLabel = automaticLabel,
                            selectedProviderId = selectedProviderId,
                            onAutomatic = onAutomatic,
                            onBrowse = { id -> browsing = id },
                            onAddKey = onAddKey,
                        )
                    } else {
                        ModelStep(
                            spec = spec,
                            models = modelsFor(spec.id),
                            selectedProviderId = selectedProviderId,
                            selectedModel = selectedModel,
                            accent = accent,
                            loading = loading,
                            emptyLabel = emptyLabel,
                            onBack = { browsing = null },
                            onPick = { id -> onPick(spec, id) },
                        )
                    }
                }
            }
        }
    }
}

/** Step one: the providers that can answer. A tick marks the one in use. */
@Composable
private fun ProviderStep(
    providers: List<AiProviderSpec>,
    message: String?,
    loading: Boolean,
    accent: Color,
    automaticLabel: String?,
    selectedProviderId: String,
    onAutomatic: (() -> Unit)?,
    onBrowse: (String) -> Unit,
    onAddKey: (() -> Unit)?,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
    ) {
        message?.let { text ->
            Text(
                text = text,
                fontSize = 11.sp,
                lineHeight = 16.sp,
                color = accent,
                modifier = Modifier.padding(bottom = 8.dp),
            )
        }

        if (automaticLabel != null && onAutomatic != null) {
            ChoiceRow(
                title = automaticLabel,
                selected = selectedProviderId.isBlank(),
                accent = accent,
                onClick = onAutomatic,
            )
        }

        if (!loading && providers.isEmpty()) {
            Column(modifier = Modifier.padding(top = 14.dp, bottom = 4.dp)) {
                Text(
                    text = "No key yet.",
                    fontSize = 13.sp,
                    color = MythosColors.TextSecondary,
                )
                if (onAddKey != null) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "Add a key",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(accent)
                            .clickable(onClick = onAddKey)
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
            }
        }

        providers.forEach { spec ->
            ProviderChoiceRow(
                spec = spec,
                selected = selectedProviderId == spec.id,
                accent = accent,
                onClick = { onBrowse(spec.id) },
            )
        }

        // Below the rows, never above them: every provider here can already be opened, and the
        // line only says that the lists behind them are still arriving.
        if (loading && providers.isNotEmpty()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(vertical = 12.dp, horizontal = 4.dp),
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(14.dp),
                    strokeWidth = 1.5.dp,
                    color = accent,
                )
                Text(
                    text = "Reading model lists",
                    fontSize = 11.5.sp,
                    color = MythosColors.TextMuted,
                )
            }
        }
    }
}

/** Step two: that provider's models. A tick marks the one in use. */
@Composable
private fun ModelStep(
    spec: AiProviderSpec,
    models: List<String>,
    selectedProviderId: String,
    selectedModel: String,
    accent: Color,
    loading: Boolean,
    emptyLabel: String,
    onBack: () -> Unit,
    onPick: (String) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
    ) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .clickable(onClick = onBack)
                .padding(vertical = 4.dp, horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(13.dp),
            )
            Text(
                text = "All providers",
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = accent,
            )
        }
        Spacer(Modifier.height(6.dp))

        when {
            loading && models.isEmpty() -> Text(
                text = "Reading model list",
                fontSize = 11.5.sp,
                color = MythosColors.TextMuted,
                modifier = Modifier.padding(vertical = 12.dp),
            )

            models.isEmpty() -> Text(
                text = emptyLabel,
                fontSize = 12.5.sp,
                color = MythosColors.TextMuted,
                modifier = Modifier.padding(vertical = 12.dp),
            )

            else -> models.forEach { id ->
                ChoiceRow(
                    title = id,
                    selected = selectedProviderId == spec.id && selectedModel == id,
                    accent = accent,
                    onClick = { onPick(id) },
                )
            }
        }
    }
}

/** A row and nothing else: name on the left, a tick on the right when it is the one in use. */
@Composable
private fun ChoiceRow(
    title: String,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) accent.copy(alpha = 0.10f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            fontSize = 13.5.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) MythosColors.TextPrimary else MythosColors.TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (selected) {
            Icon(
                Icons.Rounded.Check,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(15.dp),
            )
        }
    }
}

/** A provider row: its mark and its name. Nothing to read, everything to recognise. */
@Composable
private fun ProviderChoiceRow(
    spec: AiProviderSpec,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) accent.copy(alpha = 0.10f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ProviderAvatar(spec = spec, size = 30)
        Text(
            text = spec.label,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            color = MythosColors.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (selected) {
            Icon(
                Icons.Rounded.Check,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(15.dp),
            )
        } else {
            Text(
                text = "›",
                fontSize = 17.sp,
                color = MythosColors.TextMuted.copy(alpha = 0.7f),
            )
        }
    }
}
