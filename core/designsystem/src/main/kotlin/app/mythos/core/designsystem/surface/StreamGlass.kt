package app.mythos.core.designsystem.surface

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import app.mythos.core.designsystem.components.ImageUrlUpgrader
import coil3.compose.AsyncImage

/**
 * NuvioMobile-Enhanced inspired Liquid Glass styling tokens,
 * scoped strictly to the Smart Streams sheet and its stream option cards.
 */
object StreamGlassTokens {
    val CardShape: Shape = RoundedCornerShape(12.dp)
    val TextShadow = Shadow(
        color = Color.Black.copy(alpha = 0.62f),
        offset = Offset(0f, 1f),
        blurRadius = 4f,
    )
    private val NeutralRim = Brush.verticalGradient(
        colors = listOf(
            Color.White.copy(alpha = 0.24f),
            Color.White.copy(alpha = 0.06f),
            Color.White.copy(alpha = 0.13f),
        ),
    )
    private val NeutralFill = Brush.verticalGradient(
        colors = listOf(
            Color.White.copy(alpha = 0.085f),
            Color.White.copy(alpha = 0.035f),
        ),
    )
    private val GlassScrimBase = Color.Black.copy(alpha = 0.45f)

    fun neutralRim(): Brush = NeutralRim
    fun neutralFill(): Brush = NeutralFill
    fun baseScrim(): Color = GlassScrimBase
}

/**
 * Frosted dark glass modifier mirroring NuvioMobile-Enhanced StreamCard:
 * White@5% layered over Black@45% with a specular rim, and accent@14% tint +
 * accent@56% border when highlighted (Best Match / Pinned / Last Used).
 */
fun Modifier.nuvioStreamGlass(
    shape: Shape = StreamGlassTokens.CardShape,
    isHighlighted: Boolean = false,
    accent: Color = Color.White,
): Modifier = this
    .clip(shape)
    .background(
        color = if (isHighlighted) accent.copy(alpha = 0.14f) else StreamGlassTokens.baseScrim(),
        shape = shape,
    )
    .background(
        brush = if (isHighlighted) {
            Brush.verticalGradient(
                colors = listOf(
                    Color.Black.copy(alpha = 0.40f),
                    Color.Black.copy(alpha = 0.56f),
                ),
            )
        } else {
            StreamGlassTokens.neutralFill()
        },
        shape = shape,
    )
    .border(
        width = if (isHighlighted) 1.dp else 0.75.dp,
        brush = if (isHighlighted) {
            Brush.verticalGradient(
                colors = listOf(
                    accent.copy(alpha = 0.72f),
                    accent.copy(alpha = 0.36f),
                    accent.copy(alpha = 0.58f),
                ),
            )
        } else {
            StreamGlassTokens.neutralRim()
        },
        shape = shape,
    )

/**
 * Rounded top sheet container backed by a blurred movie/episode ArtworkBackdrop
 * (real RenderEffect blur on Android 12+, smoked translucent fallback on API 26–30).
 */
@Composable
fun StreamGlassSheetContainer(
    artworkUrl: String?,
    accent: Color,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val upgradedUrl = remember(artworkUrl) {
        ImageUrlUpgrader.upgrade(artworkUrl, preferHighResBackdrop = true)
    }
    val supportsRenderEffectBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
            .background(Color(0xFF0A0B10)),
    ) {
        if (!upgradedUrl.isNullOrBlank()) {
            AsyncImage(
                model = upgradedUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .matchParentSize()
                    .then(
                        if (supportsRenderEffectBlur) {
                            Modifier
                                .blur(radius = 28.dp, edgeTreatment = BlurredEdgeTreatment.Rectangle)
                                .alpha(0.72f)
                        } else {
                            Modifier.alpha(0.24f)
                        },
                    ),
            )
        }

        // Smoked atmospheric dark glass veil for crisp OLED readability over bright frames
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFF0D0E14).copy(alpha = 0.56f),
                            Color(0xFF0A0B10).copy(alpha = 0.74f),
                            Color(0xFF07070B).copy(alpha = 0.90f),
                        ),
                    ),
                ),
        )

        // Subtle ambient accent tint at the top edge
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            accent.copy(alpha = 0.14f),
                            Color.Transparent,
                        ),
                        center = Offset(180f, 0f),
                        radius = 900f,
                    ),
                ),
        )

        // Specular top glass rim highlight
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color.White.copy(alpha = 0.28f),
                            Color.Transparent,
                        ),
                    ),
                )
                .align(Alignment.TopCenter),
        )

        Column(modifier = Modifier.fillMaxWidth()) {
            Spacer(Modifier.height(10.dp))
            Box(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .width(40.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.34f)),
            )
            Spacer(Modifier.height(6.dp))
            Box(
                modifier = Modifier.fillMaxWidth(),
                content = content,
            )
        }
    }
}
