package app.mythos.core.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.mythos.core.designsystem.theme.LocalMythosTokens
import app.mythos.core.designsystem.theme.MythosColors

/**
 * Multi-stop cinematic scrim blending hero artwork cleanly into pure #000000 OLED canvas.
 * Adapts automatically between wide tablet/landscape billboards (strong left-to-right fade
 * protecting left-aligned title logo + synopsis) and compact portrait phones (deep lower fade).
 */
@Composable
fun HeroAtmosphericScrim(
    ambientTint: Color,
    isWideBillboard: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val dynamicEnabled = LocalMythosTokens.current.dynamicBackgroundEnabled
    val tintWash = if (dynamicEnabled) ambientTint.copy(alpha = 0.22f) else Color.Transparent

    Box(modifier = modifier.fillMaxSize()) {
        // Subtle top vignette for status bar / floating filter pills
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (isWideBillboard) 128.dp else 138.dp)
                .align(Alignment.TopCenter)
                .background(
                    Brush.verticalGradient(
                        0f to MythosColors.Void.copy(alpha = 0.78f),
                        0.55f to MythosColors.Void.copy(alpha = 0.28f),
                        1f to Color.Transparent,
                    ),
                ),
        )

        // Directional side gradient — bold on widescreen tablet so left billboard typography pops
        if (isWideBillboard) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.horizontalGradient(
                            0f to MythosColors.Void.copy(alpha = 0.94f),
                            0.32f to MythosColors.Void.copy(alpha = 0.78f),
                            0.58f to MythosColors.Void.copy(alpha = 0.28f),
                            0.82f to Color.Transparent,
                            1f to Color.Transparent,
                        ),
                    ),
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.horizontalGradient(
                            0f to MythosColors.Void.copy(alpha = 0.44f),
                            0.35f to Color.Transparent,
                            0.65f to Color.Transparent,
                            1f to MythosColors.Void.copy(alpha = 0.44f),
                        ),
                    ),
            )
        }

        // Smooth OLED bottom melt directly into page void
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (isWideBillboard) 220.dp else 300.dp)
                .align(Alignment.BottomCenter)
                .background(
                    Brush.verticalGradient(
                        0f to Color.Transparent,
                        0.32f to tintWash,
                        0.68f to MythosColors.Void.copy(alpha = 0.80f),
                        0.92f to MythosColors.Void.copy(alpha = 0.97f),
                        1f to MythosColors.Void,
                    ),
                ),
        )
    }
}

/**
 * Minimal hairline progress indicator overlaid cleanly at the bottom edge of
 * Continue Watching / Episode stills.
 */
@Composable
fun HairlineProgressBar(
    progress: Float,
    modifier: Modifier = Modifier,
    height: Dp = 3.dp,
    trackColor: Color = Color.White.copy(alpha = 0.22f),
) {
    val clamped = progress.coerceIn(0f, 1f)
    val accent = LocalMythosTokens.current.accent

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(percent = 50))
            .background(trackColor),
    ) {
        if (clamped > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(clamped)
                    .height(height)
                    .clip(RoundedCornerShape(percent = 50))
                    .background(accent),
            )
        }
    }
}

/**
 * Viewport-aware hero crop bias: shifts slightly horizontally on narrow portrait phones
 * viewing wide 16:9 backdrops, and preserves centered upper composition on rotated tablets
 * so subjects/faces stay framed cleanly.
 */
object SmartHeroFraming {
    fun computeAlignmentBias(
        aspectWidth: Int,
        aspectHeight: Int,
        isWideViewport: Boolean = false,
        subjectXFraction: Float = 0.56f,
    ): Pair<Float, Float> {
        if (aspectHeight == 0) return 0f to -0.15f
        if (isWideViewport) {
            // Bias slightly toward right-of-center artwork & upper third on widescreen billboards
            return 0.12f to -0.22f
        }
        val isWideBackdrop = aspectWidth.toFloat() / aspectHeight.toFloat() > 1.4f
        val x = if (isWideBackdrop) ((subjectXFraction - 0.5f) * 2f).coerceIn(-0.4f, 0.4f) else 0f
        return x to -0.18f
    }
}
