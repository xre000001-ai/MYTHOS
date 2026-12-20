package app.mythos.core.designsystem.surface

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import app.mythos.core.designsystem.components.ImageUrlUpgrader
import coil3.compose.AsyncImage

/**
 * Clean dark frosted-glass styling tokens scoped strictly to the Smart Streams sheet
 * and its stream option cards (zero GPU RenderEffect blur reallocation during scroll/drag).
 */
object StreamGlassTokens {
    val SheetShape: Shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    val SheetBaseColor: Color = Color(0xFF0B0C11)
    val CardShape: Shape = RoundedCornerShape(14.dp)

    private val NeutralRim = Brush.verticalGradient(
        colors = listOf(
            Color.White.copy(alpha = 0.16f),
            Color.White.copy(alpha = 0.05f),
            Color.White.copy(alpha = 0.10f),
        ),
    )
    private val NeutralFill = Brush.verticalGradient(
        colors = listOf(
            Color(0xFF1A1C26).copy(alpha = 0.88f),
            Color(0xFF13151D).copy(alpha = 0.92f),
        ),
    )

    fun neutralRim(): Brush = NeutralRim
    fun neutralFill(): Brush = NeutralFill
}

/**
 * Lightweight single-pass frosted card modifier for smooth 60/120fps scrolling
 * inside the Smart Streams sheet.
 */
fun Modifier.nuvioStreamGlass(
    shape: Shape = StreamGlassTokens.CardShape,
    isHighlighted: Boolean = false,
    accent: Color = Color.White,
): Modifier = this
    .clip(shape)
    .background(
        brush = if (isHighlighted) {
            Brush.verticalGradient(
                colors = listOf(
                    accent.copy(alpha = 0.18f),
                    Color(0xFF141620).copy(alpha = 0.94f),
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
                    accent.copy(alpha = 0.78f),
                    accent.copy(alpha = 0.34f),
                    accent.copy(alpha = 0.56f),
                ),
            )
        } else {
            StreamGlassTokens.neutralRim()
        },
        shape = shape,
    )

/**
 * Stable fixed-height bottom sheet container for Smart Streams.
 * Never renders a portrait poster behind the sheet and avoids dynamic RenderEffect blur
 * so dragging, keyboard input, filtering, and LazyColumn scrolling stay silky smooth.
 */
@Composable
fun StreamGlassSheetContainer(
    artworkUrl: String?,
    accent: Color,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val candidateUrl = remember(artworkUrl) {
        val raw = artworkUrl?.trim()?.takeIf { it.isNotEmpty() && !ImageUrlUpgrader.looksLikePosterUrl(it) }
        ImageUrlUpgrader.upgrade(raw, preferHighResBackdrop = true)
    }
    var hideArtwork by remember(candidateUrl) { mutableStateOf(false) }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(StreamGlassTokens.SheetShape)
            .background(StreamGlassTokens.SheetBaseColor),
    ) {
        // Optional subtle widescreen backdrop strip at top only (hidden immediately if portrait or error)
        if (!candidateUrl.isNullOrBlank() && !hideArtwork) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(190.dp)
                    .align(Alignment.TopCenter),
            ) {
                AsyncImage(
                    model = candidateUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    onSuccess = { state ->
                        val im = state.result.image
                        if (im.width <= 0 || im.height <= 0 || im.height > im.width) {
                            hideArtwork = true
                        }
                    },
                    onError = { hideArtwork = true },
                    modifier = Modifier
                        .fillMaxSize()
                        .alpha(0.26f),
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    StreamGlassTokens.SheetBaseColor.copy(alpha = 0.28f),
                                    StreamGlassTokens.SheetBaseColor.copy(alpha = 0.80f),
                                    StreamGlassTokens.SheetBaseColor,
                                ),
                            ),
                        ),
                )
            }
        }

        // Subtle ambient accent glow at the top corner
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(220.dp)
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            accent.copy(alpha = 0.14f),
                            Color.Transparent,
                        ),
                        center = Offset(220f, 0f),
                        radius = 760f,
                    ),
                )
                .align(Alignment.TopCenter),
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
                            Color.White.copy(alpha = 0.26f),
                            Color.Transparent,
                        ),
                    ),
                )
                .align(Alignment.TopCenter),
        )

        Column(modifier = Modifier.fillMaxSize()) {
            Spacer(Modifier.height(10.dp))
            Box(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .width(40.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.30f)),
            )
            Spacer(Modifier.height(8.dp))
            content()
        }
    }
}
