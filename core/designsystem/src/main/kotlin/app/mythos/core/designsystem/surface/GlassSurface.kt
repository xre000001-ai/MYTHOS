package app.mythos.core.designsystem.surface

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import app.mythos.core.designsystem.theme.LocalMythosTokens
import app.mythos.core.model.GlassUiIntensity

/**
 * Borderless atmospheric translucent surface tuned by GlassUiIntensity.
 * Avoids attaching a self-blur RenderEffect onto a flat tint box (which burns
 * GPU cycles without blurring underlying content).
 */
@Composable
fun GlassSurface(
    shape: Shape,
    modifier: Modifier = Modifier,
    tint: Color = Color(0xFF0E1016),
    content: @Composable BoxScope.() -> Unit,
) {
    val intensity = LocalMythosTokens.current.glassIntensity
    val fillAlpha = when (intensity) {
        GlassUiIntensity.OFF -> 0.94f
        GlassUiIntensity.DARK -> 0.78f
        GlassUiIntensity.BALANCED -> 0.62f
        GlassUiIntensity.VIVID -> 0.44f
    }

    Box(
        modifier = modifier
            .clip(shape)
            .background(tint.copy(alpha = fillAlpha)),
        content = content,
    )
}
