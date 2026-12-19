package app.mythos.core.designsystem.surface

import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import app.mythos.core.designsystem.theme.LocalMythosTokens
import app.mythos.core.model.GlassUiIntensity

/**
 * Borderless atmospheric surface.
 * Uses pure translucency and optional Android 12+ RenderEffect backdrop blur —
 * never draws a rigid box stroke.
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
        GlassUiIntensity.OFF -> 0.92f
        GlassUiIntensity.DARK -> 0.72f
        GlassUiIntensity.BALANCED -> 0.54f
        GlassUiIntensity.VIVID -> 0.36f
    }

    val blurModifier = if (intensity != GlassUiIntensity.OFF && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        Modifier.graphicsLayer {
            val radius = when (intensity) {
                GlassUiIntensity.DARK -> 18f
                GlassUiIntensity.BALANCED -> 26f
                GlassUiIntensity.VIVID -> 38f
                GlassUiIntensity.OFF -> 0f
            }
            if (radius > 0f) {
                renderEffect = RenderEffect.createBlurEffect(radius, radius, Shader.TileMode.CLAMP)
                    .asComposeRenderEffect()
            }
        }
    } else {
        Modifier
    }

    Box(modifier = modifier.clip(shape)) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .then(blurModifier)
                .background(tint.copy(alpha = fillAlpha)),
        )
        content()
    }
}
