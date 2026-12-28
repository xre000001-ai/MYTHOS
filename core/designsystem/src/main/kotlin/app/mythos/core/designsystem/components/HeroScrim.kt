package app.mythos.core.designsystem.components

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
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
 * Lightweight zero-dependency dominant atmospheric color sampler for hero artwork.
 * Samples a small 12x12 grid, ignores near-black/near-white pixels, and slightly lifts
 * saturation so dynamic hero backdrops produce a clear, cinema-grade ambient glow.
 */
fun extractAmbientArtworkColor(bitmap: Bitmap?): Color? {
    if (bitmap == null || bitmap.width <= 0 || bitmap.height <= 0 || bitmap.isRecycled) return null
    if (bitmap.config == Bitmap.Config.HARDWARE) return null
    return runCatching {
        val sample = if (bitmap.width > 24 || bitmap.height > 24) {
            Bitmap.createScaledBitmap(bitmap, 16, 9, true)
        } else {
            bitmap
        }
        var rSum = 0f
        var gSum = 0f
        var bSum = 0f
        var weightSum = 0f
        for (y in 0 until sample.height) {
            for (x in 0 until sample.width) {
                val px = sample.getPixel(x, y)
                val r = ((px shr 16) and 0xFF) / 255f
                val g = ((px shr 8) and 0xFF) / 255f
                val b = (px and 0xFF) / 255f
                val max = maxOf(r, g, b)
                val min = minOf(r, g, b)
                val lum = 0.2126f * r + 0.7152f * g + 0.0722f * b
                val sat = if (max > 0f) (max - min) / max else 0f
                if (lum < 0.08f || lum > 0.92f) continue
                // Bias toward vivid mid-tone cinema hues instead of neutral darks/greys
                val w = 0.25f + (sat * 2.2f) + (1f - kotlin.math.abs(lum - 0.45f) * 1.4f).coerceAtLeast(0f)
                rSum += r * w
                gSum += g * w
                bSum += b * w
                weightSum += w
            }
        }
        if (sample !== bitmap) sample.recycle()
        if (weightSum <= 0f) return@runCatching null
        val r = (rSum / weightSum).coerceIn(0f, 1f)
        val g = (gSum / weightSum).coerceIn(0f, 1f)
        val b = (bSum / weightSum).coerceIn(0f, 1f)
        val hsv = FloatArray(3)
        android.graphics.Color.RGBToHSV(
            (r * 255f).toInt(),
            (g * 255f).toInt(),
            (b * 255f).toInt(),
            hsv,
        )
        hsv[1] = (hsv[1] * 1.18f).coerceIn(0.28f, 0.85f)
        hsv[2] = hsv[2].coerceIn(0.38f, 0.78f)
        Color(android.graphics.Color.HSVToColor(hsv))
    }.getOrNull()
}

/**
 * Multi-stop cinematic scrim blending hero artwork cleanly into pure #000000 OLED canvas.
 * Adapts automatically between wide tablet/landscape billboards (strong left-to-right fade
 * protecting left-aligned title logo + synopsis) and compact portrait phones (deep lower fade).
 */
@Composable
fun HeroAtmosphericScrim(
    ambientTint: Color,
    isWideBillboard: Boolean = false,
    isDetailsBackdrop: Boolean = false,
    /**
     * Details' own Background Mode says when the ambient wash is wanted. Without this the wash
     * also needed Home's global "Dynamic Hero Background Tint" switch, so Normal and Cinematic
     * looked identical for anyone who had that off — the toggle appeared dead.
     */
    forceDynamic: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val dynamicEnabled = forceDynamic || LocalMythosTokens.current.dynamicBackgroundEnabled
    val strongTint = if (dynamicEnabled && ambientTint != Color.Transparent) {
        ambientTint.copy(alpha = if (isDetailsBackdrop && !isWideBillboard) 0.24f else 0.34f)
    } else {
        Color.Transparent
    }
    val tintWash = if (dynamicEnabled && ambientTint != Color.Transparent) {
        ambientTint.copy(alpha = if (isDetailsBackdrop && !isWideBillboard) 0.20f else 0.28f)
    } else {
        Color.Transparent
    }

    Box(modifier = modifier.fillMaxSize()) {
        if (dynamicEnabled && ambientTint != Color.Transparent) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0f to strongTint.copy(alpha = strongTint.alpha * 0.62f),
                            0.42f to Color.Transparent,
                            0.74f to tintWash.copy(alpha = tintWash.alpha * 0.85f),
                            1f to tintWash,
                        ),
                    ),
            )
        }

        // Subtle top vignette keeping the top edge of the backdrop bright, unclipped & clean
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(if (isDetailsBackdrop && !isWideBillboard) 0.10f else 0.12f)
                .align(Alignment.TopCenter)
                .background(
                    Brush.verticalGradient(
                        0f to MythosColors.Void.copy(alpha = if (isDetailsBackdrop && !isWideBillboard) 0.14f else 0.20f),
                        0.60f to MythosColors.Void.copy(alpha = 0.02f),
                        1f to Color.Transparent,
                    ),
                ),
        )

        // Directional side gradient — only needed on widescreen billboard or subtle edge blend on Home portrait
        if (isWideBillboard) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.horizontalGradient(
                            0f to MythosColors.Void.copy(alpha = 0.72f),
                            0.24f to MythosColors.Void.copy(alpha = 0.42f),
                            0.46f to MythosColors.Void.copy(alpha = 0.10f),
                            0.68f to Color.Transparent,
                            1f to Color.Transparent,
                        ),
                    ),
            )
        } else if (!isDetailsBackdrop) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.horizontalGradient(
                            0f to MythosColors.Void.copy(alpha = 0.16f),
                            0.26f to Color.Transparent,
                            0.74f to Color.Transparent,
                            1f to MythosColors.Void.copy(alpha = 0.16f),
                        ),
                    ),
            )
        }

        // Clean, airy bottom melt into pure #000000 OLED canvas without shadowing the artwork
        val bottomHeight = when {
            isDetailsBackdrop && !isWideBillboard -> 0.22f
            isWideBillboard -> 0.28f
            else -> 0.30f
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(bottomHeight)
                .align(Alignment.BottomCenter)
                .background(
                    if (isDetailsBackdrop && !isWideBillboard) {
                        Brush.verticalGradient(
                            0f to Color.Transparent,
                            0.45f to tintWash,
                            0.75f to MythosColors.Void.copy(alpha = 0.22f),
                            0.93f to MythosColors.Void.copy(alpha = 0.62f),
                            1f to MythosColors.Void,
                        )
                    } else {
                        Brush.verticalGradient(
                            0f to Color.Transparent,
                            0.36f to tintWash,
                            0.66f to MythosColors.Void.copy(alpha = 0.26f),
                            0.88f to MythosColors.Void.copy(alpha = 0.64f),
                            1f to MythosColors.Void,
                        )
                    },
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
        subjectXFraction: Float = 0.50f,
    ): Pair<Float, Float> {
        if (aspectHeight == 0) return 0f to -1.0f
        if (isWideViewport) {
            // Upper-balanced framing keeps heads, titles & upper backdrop edge completely unclipped
            return 0.0f to -0.74f
        }
        val isWideBackdrop = aspectWidth.toFloat() / aspectHeight.toFloat() > 1.4f
        val x = if (isWideBackdrop) ((subjectXFraction - 0.5f) * 2f).coerceIn(-0.4f, 0.4f) else 0f
        return x to -0.78f
    }
}
