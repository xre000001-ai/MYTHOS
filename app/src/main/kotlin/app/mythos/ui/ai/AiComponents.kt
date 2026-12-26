package app.mythos.ui.ai

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.mythos.ai.domain.AiProviderSpec

/** The panel's single accent, used for gradients, selection and the send button. */
internal val AiAzure = Color(0xFF4FA8FF)
internal val AiAzureDeep = Color(0xFF2F6BFF)
internal val AiAccentBrush: Brush = Brush.linearGradient(listOf(AiAzure, AiAzureDeep))
internal val AiOk = Color(0xFF34C759)
internal val AiWarn = Color(0xFFFFB020)

@Composable
internal fun SparkOrb(modifier: Modifier = Modifier, size: Int = 34) {
    Box(
        modifier = modifier
            .size(size.dp)
            .clip(CircleShape)
            .background(AiAccentBrush),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size((size / 3).dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.92f)),
        )
    }
}

@Composable
internal fun SegmentedTab(label: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val weight by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "segmented",
    )
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(13.dp))
            .background(
                if (selected) MaterialTheme.colorScheme.surface else Color.Transparent,
            )
            .clickable(onClick = onClick)
            .padding(vertical = 9.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = if (selected) {
                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f + 0.25f * weight)
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
        )
    }
}

@Composable
internal fun StatusDot(state: DotState, size: Int = 7) {
    val color = when (state) {
        DotState.OK -> AiOk
        DotState.WARN -> AiWarn
        DotState.IDLE -> MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
    }
    Box(Modifier.size(size.dp).clip(CircleShape).background(color))
}

internal enum class DotState { OK, WARN, IDLE }

@Composable
internal fun ProviderAvatar(spec: AiProviderSpec, size: Int = 34) {
    val accent = Color(spec.accent)
    Box(
        Modifier
            .size(size.dp)
            .clip(RoundedCornerShape((size / 3).dp))
            .background(accent.copy(alpha = 0.16f)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            spec.shortLabel.take(1),
            fontSize = (size / 2.2f).sp,
            fontWeight = FontWeight.Bold,
            color = accent,
        )
    }
}

@Composable
internal fun PillRow(
    text: String,
    accent: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    background: Color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(background)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 11.dp, vertical = 6.dp),
    ) {
        Text(text, fontSize = 11.sp, maxLines = 1, color = accent)
    }
}

@Composable
internal fun PrimaryButton(
    label: String,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(accent)
            .clickable(onClick = onClick)
            .padding(vertical = 11.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
    }
}

@Composable
internal fun SecondaryButton(
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.75f))
            .clickable(onClick = onClick)
            .padding(vertical = 11.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Card shell shared by the provider cards and the diagnostics block. */
@Composable
internal fun Modifier.aiCard(
    borderColor: Color? = null,
    borderWidth: androidx.compose.ui.unit.Dp = 1.dp,
): Modifier = this
    .fillMaxWidth()
    .clip(RoundedCornerShape(18.dp))
    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.32f))
    .border(
        borderWidth,
        borderColor ?: MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
        RoundedCornerShape(18.dp),
    )
    .padding(14.dp)

@Composable
internal fun KeyValueRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, fontSize = 11.sp, maxLines = 1)
    }
}

@Composable
internal fun TinyDivider() {
    Spacer(Modifier.height(10.dp))
    Box(
        Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
    )
    Spacer(Modifier.height(10.dp))
}

@Composable
internal fun IconText(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String,
    tint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    fontSize: Int = 11,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(13.dp), tint = tint)
        Spacer(Modifier.width(6.dp))
        Text(text, fontSize = fontSize.sp, color = tint)
    }
}
