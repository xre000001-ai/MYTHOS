package app.mythos.core.designsystem.surface

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import app.mythos.core.designsystem.theme.LocalMythosTokens
import app.mythos.core.model.GlassUiIntensity

/**
 * Nuvio-grade icy frosted obsidian glass surface tuned by GlassUiIntensity.
 * Single cached draw pass renders cool translucent ice fill, diagonal frost sheen,
 * bright top specular hairline, and crystalline gradient rim — zero heavy overdraw.
 */
@Composable
fun GlassSurface(
    shape: Shape,
    modifier: Modifier = Modifier,
    tint: Color = Color(0xFF0E1A2C),
    showRim: Boolean = true,
    content: @Composable BoxScope.() -> Unit,
) {
    val intensity = LocalMythosTokens.current.glassIntensity
    val (fillAlpha, frostAlpha, rimTopAlpha, rimBotAlpha) = when (intensity) {
        GlassUiIntensity.OFF -> Quad(0.96f, 0.0f, 0.12f, 0.06f)
        GlassUiIntensity.DARK -> Quad(0.76f, 0.11f, 0.36f, 0.16f)
        GlassUiIntensity.BALANCED -> Quad(0.58f, 0.18f, 0.60f, 0.28f)
        GlassUiIntensity.VIVID -> Quad(0.40f, 0.24f, 0.76f, 0.40f)
    }

    Box(
        modifier = modifier
            .clip(shape)
            .drawWithCache {
                val outline = shape.createOutline(size, layoutDirection, this)
                val iceBlue = Color(0xFFCDE7FF)
                val baseFill = tint.copy(alpha = fillAlpha)
                val frostSheen = Brush.verticalGradient(
                    0f to Color.White.copy(alpha = frostAlpha),
                    0.42f to Color.Transparent,
                    1f to iceBlue.copy(alpha = frostAlpha * 0.50f),
                    endY = size.height,
                )
                val baseFill = tint.copy(alpha = fillAlpha)
                val rimStroke = Stroke(width = 0.95.dp.toPx())
                val rimBrush = Brush.linearGradient(
                    colors = listOf(
                        Color.White.copy(alpha = rimTopAlpha),
                        Color.White.copy(alpha = rimTopAlpha * 0.28f),
                        iceBlue.copy(alpha = rimBotAlpha),
                    ),
                    start = Offset.Zero,
                    end = Offset(size.width, size.height),
                )
                val specBrush = Brush.horizontalGradient(
                    colors = listOf(
                        Color.Transparent,
                        Color.White.copy(alpha = rimTopAlpha * 0.95f),
                        Color.Transparent,
                    ),
                    startX = size.width * 0.10f,
                    endX = size.width * 0.90f,
                )
                val specY = 0.75.dp.toPx()
                val specWidth = 0.9.dp.toPx()

                onDrawWithContent {
                    drawOutline(outline = outline, color = baseFill)
                    if (frostAlpha > 0f) {
                        drawOutline(outline = outline, brush = frostSheen)
                    }
                    drawContent()
                    if (showRim) {
                        if (frostAlpha > 0f) {
                            drawLine(
                                brush = specBrush,
                                start = Offset(size.width * 0.10f, specY),
                                end = Offset(size.width * 0.90f, specY),
                                strokeWidth = specWidth,
                            )
                        }
                        drawOutline(outline = outline, brush = rimBrush, style = rimStroke)
                    }
                }
            },
        content = content,
    )
}

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
