package app.mythos.core.designsystem.surface

import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.mythos.core.designsystem.components.ImageUrlUpgrader
import coil3.compose.AsyncImage
import coil3.request.ImageRequest

/**
 * NuvioMobile-Enhanced v1.0.0 (157)-style full Liquid Glass design tokens
 * scoped cleanly to the Smart Streams sheet, cards, chips, and search bar.
 *
 * Performance note: blur is applied ONCE to a single downscaled, static non-scrolling
 * artwork backdrop behind the sheet (never on scrolling LazyColumn cards).
 */
object StreamGlassTokens {
    val SheetShape: Shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    val SheetBaseColor: Color = Color(0xFF090B12)
    val CardShape: Shape = RoundedCornerShape(18.dp)
    val PillShape: Shape = RoundedCornerShape(50)

    private val NeutralRim = Brush.verticalGradient(
        colors = listOf(
            Color.White.copy(alpha = 0.34f),
            Color.White.copy(alpha = 0.08f),
            Color.White.copy(alpha = 0.18f),
        ),
    )

    private val NeutralFill = Brush.linearGradient(
        colors = listOf(
            Color.White.copy(alpha = 0.12f),
            Color.White.copy(alpha = 0.055f),
            Color.White.copy(alpha = 0.075f),
        ),
    )

    private val NeutralPillFill = Brush.verticalGradient(
        colors = listOf(
            Color.White.copy(alpha = 0.13f),
            Color.White.copy(alpha = 0.06f),
        ),
    )

    fun neutralRim(): Brush = NeutralRim
    fun neutralFill(): Brush = NeutralFill
    fun neutralPillFill(): Brush = NeutralPillFill
}

/**
 * True translucent frosted-glass modifier for Smart Streams cards, pills, and buttons.
 * Lets the full-sheet blurred artwork backdrop shine directly through every card with
 * top-bright specular glass rims and zero per-item RenderEffect reallocation.
 */
fun Modifier.nuvioStreamGlass(
    shape: Shape = StreamGlassTokens.CardShape,
    isHighlighted: Boolean = false,
    accent: Color = Color.White,
    isPill: Boolean = false,
): Modifier = this
    .clip(shape)
    .background(
        brush = if (isHighlighted) {
            Brush.linearGradient(
                colors = listOf(
                    accent.copy(alpha = 0.28f),
                    accent.copy(alpha = 0.10f),
                    Color.White.copy(alpha = 0.07f),
                ),
            )
        } else if (isPill) {
            StreamGlassTokens.neutralPillFill()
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
                    accent.copy(alpha = 0.84f),
                    Color.White.copy(alpha = 0.24f),
                    accent.copy(alpha = 0.50f),
                ),
            )
        } else {
            StreamGlassTokens.neutralRim()
        },
        shape = shape,
    )

/**
 * Matching translucent frosted-glass search field for the Smart Streams sheet
 * (replaces opaque dark MythosInputField so the full-sheet glass remains uninterrupted).
 */
@Composable
fun StreamGlassSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyMedium.copy(color = Color.White),
        cursorBrush = SolidColor(accent),
        decorationBox = { inner ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .nuvioStreamGlass(shape = RoundedCornerShape(14.dp), isPill = true)
                    .padding(horizontal = 13.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    Icons.Rounded.Search,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.62f),
                    modifier = Modifier.size(18.dp),
                )
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (value.isEmpty()) {
                        Text(
                            text = placeholder,
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.52f),
                            maxLines = 1,
                        )
                    }
                    inner()
                }
                if (value.isNotEmpty()) {
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = "Clear search",
                        tint = Color.White.copy(alpha = 0.72f),
                        modifier = Modifier.size(17.dp).clickable { onValueChange("") },
                    )
                }
            }
        },
        modifier = modifier.fillMaxWidth(),
    )
}

/**
 * Full-bleed Liquid Glass sheet container modeled after NuvioMobile-Enhanced v1.0.0 (157):
 * 1. Downscaled static artwork fills 100% of the sheet (`RenderEffect` blur once on API 31+,
 *    soft low-alpha tint on API 26–30) so glowing artwork colors shine behind EVERY card.
 * 2. Seamless upper artwork header window melts smoothly into the full frosted backdrop
 *    (zero harsh seam between header artwork and lower stream list).
 * 3. Specular top edge sheen + translucent handle pill.
 */
@Composable
fun StreamGlassSheetContainer(
    artworkUrl: String?,
    accent: Color,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val context = LocalContext.current
    val candidateUrl = remember(artworkUrl) {
        val raw = artworkUrl?.trim()?.takeIf { it.isNotEmpty() }
        ImageUrlUpgrader.upgrade(raw, preferHighResBackdrop = true)
    }
    var hideArtwork by remember(candidateUrl) { mutableStateOf(false) }
    var isPortraitArtwork by remember(candidateUrl) {
        mutableStateOf(candidateUrl?.contains("/poster/", ignoreCase = true) == true)
    }

    val blurRequest = remember(candidateUrl) {
        candidateUrl?.let {
            ImageRequest.Builder(context)
                .data(it)
                .size(512, 512)
                .build()
        }
    }
    val headerRequest = remember(candidateUrl) {
        candidateUrl?.let {
            ImageRequest.Builder(context)
                .data(it)
                .size(1080, 608)
                .build()
        }
    }
    val supportsRenderEffect = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val headerBiasY = if (isPortraitArtwork) -0.32f else -0.82f

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(StreamGlassTokens.SheetShape)
            .background(StreamGlassTokens.SheetBaseColor),
    ) {
        // Layer 1: Full-sheet static blurred artwork backdrop (glows behind ALL cards at 60/120fps)
        if (blurRequest != null && !hideArtwork) {
            AsyncImage(
                model = blurRequest,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alignment = BiasAlignment(0f, headerBiasY),
                onSuccess = { state ->
                    val im = state.result.image
                    if (im.width > 0 && im.height > 0) {
                        isPortraitArtwork = im.height > im.width
                    }
                },
                onError = { hideArtwork = true },
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            scaleX = 1.22f
                            scaleY = 1.22f
                            compositingStrategy = CompositingStrategy.Offscreen
                            renderEffect = RenderEffect
                                .createBlurEffect(62f, 62f, Shader.TileMode.CLAMP)
                                .asComposeRenderEffect()
                        }
                    }
                    .alpha(if (supportsRenderEffect) 0.78f else 0.36f),
            )
        }

        // Layer 2: Soft translucent atmospheric wash over the full blurred artwork
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to StreamGlassTokens.SheetBaseColor.copy(alpha = 0.34f),
                        0.32f to StreamGlassTokens.SheetBaseColor.copy(alpha = 0.50f),
                        0.72f to StreamGlassTokens.SheetBaseColor.copy(alpha = 0.62f),
                        1f to StreamGlassTokens.SheetBaseColor.copy(alpha = 0.72f),
                    ),
                ),
        )

        // Layer 3: Subtle unblurred episode/movie header window seamlessly fading into the frosted glass
        if (headerRequest != null && !hideArtwork) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(236.dp)
                    .align(Alignment.TopCenter),
            ) {
                AsyncImage(
                    model = headerRequest,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    alignment = BiasAlignment(0f, headerBiasY),
                    onError = { hideArtwork = true },
                    modifier = Modifier
                        .fillMaxSize()
                        .alpha(if (supportsRenderEffect) 0.42f else 0.24f),
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0f to Color.Transparent,
                                0.45f to StreamGlassTokens.SheetBaseColor.copy(alpha = 0.16f),
                                0.80f to StreamGlassTokens.SheetBaseColor.copy(alpha = 0.46f),
                                1f to Color.Transparent,
                            ),
                        ),
                )
            }
        }

        // Layer 4: Ambient corner color refraction glows for depth when artwork is absent or dark
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(accent.copy(alpha = 0.18f), Color.Transparent),
                        center = Offset(180f, 60f),
                        radius = 780f,
                    ),
                ),
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(Color.White.copy(alpha = 0.06f), Color.Transparent),
                        center = Offset(980f, 1480f),
                        radius = 860f,
                    ),
                ),
        )

        // Layer 5: Specular top Liquid Glass edge sheen
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.25.dp)
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color.White.copy(alpha = 0.48f),
                            Color.White.copy(alpha = 0.22f),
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
                    .width(42.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.42f)),
            )
            Spacer(Modifier.height(8.dp))
            content()
        }
    }
}
