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
 * Multi-stop cinematic scrim fading hero artwork seamlessly into the #060608 void
 * with zero hard edge or frame.
 */
@Composable
fun HeroAtmosphericScrim(
    ambientTint: Color,
    modifier: Modifier = Modifier,
) {
    val dynamicEnabled = LocalMythosTokens.current.dynamicBackgroundEnabled
    val lowerMid = if (dynamicEnabled) ambientTint.copy(alpha = 0.28f) else Color.Transparent

    Box(modifier = modifier.fillMaxSize()) {
        // Subtle top vignette for transparent status bar readability
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(140.dp)
                .align(Alignment.TopCenter)
                .background(
                    Brush.verticalGradient(
                        0f to MythosColors.Void.copy(alpha = 0.72f),
                        1f to Color.Transparent,
                    ),
                ),
        )
        // Left-side directional fade for crisp hero typography
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        0f to MythosColors.Void.copy(alpha = 0.86f),
                        0.48f to MythosColors.Void.copy(alpha = 0.34f),
                        1f to Color.Transparent,
                    ),
                ),
        )
        // Deep bottom bleed directly into page canvas
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(280.dp)
                .align(Alignment.BottomCenter)
                .background(
                    Brush.verticalGradient(
                        0f to Color.Transparent,
                        0.38f to lowerMid,
                        0.78f to MythosColors.Void.copy(alpha = 0.90f),
                        1f to MythosColors.Void,
                    ),
                ),
        )
    }
}

/**
 * Minimal 2.5dp hairline progress indicator overlaid smoothly at the bottom of
 * borderless Continue Watching / Episode imagery.
 */
@Composable
fun HairlineProgressBar(
    progress: Float,
    modifier: Modifier = Modifier,
    height: Dp = 2.5.dp,
    trackColor: Color = Color.White.copy(alpha = 0.18f),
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
 * Chooses optimal horizontal crop bias for wide hero backdrops on portrait phones
 * (smart hero framing — keeps focal subject centered instead of blindly clipping to 0.5).
 */
object SmartHeroFraming {
    fun computeAlignmentBias(aspectWidth: Int, aspectHeight: Int, subjectXFraction: Float = 0.62f): Float {
        if (aspectHeight == 0) return 0f
        val isWideBackdrop = aspectWidth.toFloat() / aspectHeight.toFloat() > 1.4f
        return if (isWideBackdrop) ((subjectXFraction - 0.5f) * 2f).coerceIn(-0.6f, 0.6f) else 0f
    }
}
