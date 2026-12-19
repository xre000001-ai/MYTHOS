package app.mythos.core.designsystem.surface

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import app.mythos.core.designsystem.theme.LocalMythosTokens
import app.mythos.core.model.GlassUiIntensity

/**
 * Refined specular-rim translucent surface tuned by GlassUiIntensity.
 * Adds a crisp 0.75dp top-lit hairline rim and soft vertical sheen so floating
 * docks, back buttons, and badges feel razor-sharp against pure OLED black.
 */
@Composable
fun GlassSurface(
    shape: Shape,
    modifier: Modifier = Modifier,
    tint: Color = Color(0xFF121217),
    showRim: Boolean = true,
    content: @Composable BoxScope.() -> Unit,
) {
    val intensity = LocalMythosTokens.current.glassIntensity
    val (fillAlpha, rimAlpha) = when (intensity) {
        GlassUiIntensity.OFF -> 0.96f to 0.14f
        GlassUiIntensity.DARK -> 0.86f to 0.16f
        GlassUiIntensity.BALANCED -> 0.74f to 0.20f
        GlassUiIntensity.VIVID -> 0.56f to 0.28f
    }

    val sheen = Brush.verticalGradient(
        0f to Color.White.copy(alpha = (rimAlpha * 0.26f).coerceAtMost(0.09f)),
        0.5f to tint.copy(alpha = fillAlpha),
        1f to tint.copy(alpha = (fillAlpha + 0.08f).coerceAtMost(0.98f)),
    )

    val rimModifier = if (showRim) {
        Modifier.border(
            width = 0.75.dp,
            brush = Brush.verticalGradient(
                0f to Color.White.copy(alpha = rimAlpha),
                1f to Color.White.copy(alpha = rimAlpha * 0.28f),
            ),
            shape = shape,
        )
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .clip(shape)
            .background(sheen)
            .then(rimModifier),
        content = content,
    )
}
