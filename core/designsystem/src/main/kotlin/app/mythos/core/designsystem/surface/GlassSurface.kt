package app.mythos.core.designsystem.surface

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import app.mythos.core.designsystem.theme.LocalMythosTokens
import app.mythos.core.model.GlassUiIntensity

/**
 * Clean matte obsidian surface tuned by GlassUiIntensity.
 * Kept intentionally subtle and opaque so floating docks and buttons blend cleanly
 * into OLED black without loud milky glass glare.
 */
@Composable
fun GlassSurface(
    shape: Shape,
    modifier: Modifier = Modifier,
    tint: Color = Color(0xFF101015),
    showRim: Boolean = true,
    content: @Composable BoxScope.() -> Unit,
) {
    val intensity = LocalMythosTokens.current.glassIntensity
    val (fillAlpha, rimAlpha) = when (intensity) {
        GlassUiIntensity.OFF -> 0.98f to 0.06f
        GlassUiIntensity.DARK -> 0.95f to 0.07f
        GlassUiIntensity.BALANCED -> 0.92f to 0.08f
        GlassUiIntensity.VIVID -> 0.84f to 0.12f
    }

    val rimModifier = if (showRim) {
        Modifier.border(
            width = 0.75.dp,
            color = Color.White.copy(alpha = rimAlpha),
            shape = shape,
        )
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .clip(shape)
            .background(tint.copy(alpha = fillAlpha))
            .then(rimModifier),
        content = content,
    )
}
