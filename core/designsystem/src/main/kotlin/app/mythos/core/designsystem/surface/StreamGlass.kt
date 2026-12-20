package app.mythos.core.designsystem.surface

import android.graphics.Bitmap
import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import androidx.compose.foundation.Image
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.mythos.core.designsystem.components.ImageUrlUpgrader
import coil3.BitmapImage
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.size.Precision
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * NuvioMobile-Enhanced v1.0.0-style full Liquid Glass design tokens
 * scoped cleanly to the Smart Streams sheet, cards, chips, and search bar.
 *
 * Performance & quality:
 * - API 31+: crisp 960x540 static backdrop blurred ONCE with GPU RenderEffect.
 * - API 26–30: pure-Kotlin 3-pass separable box blur on a 180px-wide ARGB_8888
 *   bitmap (~2ms off-main), eliminating pixelated unblurred artwork fallbacks.
 */
object StreamGlassTokens {
    val SheetShape: Shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    val SheetBaseColor: Color = Color(0xFF0A0D16)
    val CardShape: Shape = RoundedCornerShape(20.dp)
    val PillShape: Shape = RoundedCornerShape(50)

    private val CardDarkBase: Color = Color(0xFF1A2233).copy(alpha = 0.28f)
    private val PillDarkBase: Color = Color(0xFF1A2233).copy(alpha = 0.24f)

    private val NeutralRim = Brush.verticalGradient(
        colors = listOf(
            Color.White.copy(alpha = 0.58f),
            Color.White.copy(alpha = 0.16f),
            Color.White.copy(alpha = 0.34f),
        ),
    )

    private val NeutralFill = Brush.linearGradient(
        colors = listOf(
            Color.White.copy(alpha = 0.24f),
            Color.White.copy(alpha = 0.085f),
            Color.White.copy(alpha = 0.145f),
        ),
    )

    private val NeutralPillFill = Brush.verticalGradient(
        colors = listOf(
            Color.White.copy(alpha = 0.22f),
            Color.White.copy(alpha = 0.09f),
        ),
    )

    fun cardDarkBase(): Color = CardDarkBase
    fun pillDarkBase(): Color = PillDarkBase
    fun neutralRim(): Brush = NeutralRim
    fun neutralFill(): Brush = NeutralFill
    fun neutralPillFill(): Brush = NeutralPillFill
}

/**
 * Tactile frosted Liquid Glass modifier modeled after NuvioMobile-Enhanced:
 * - Translucent cool-slate frosted base so white text stays crisp without flattening cards black.
 * - Multi-stop diagonal acrylic sheen letting vivid blurred backdrop colors refract through.
 * - Top inner specular glass highlight + refractive outer bevel rim.
 */
fun Modifier.nuvioStreamGlass(
    shape: Shape = StreamGlassTokens.CardShape,
    isHighlighted: Boolean = false,
    accent: Color = Color.White,
    isPill: Boolean = false,
): Modifier = this
    .clip(shape)
    .background(
        color = if (isPill) StreamGlassTokens.pillDarkBase() else StreamGlassTokens.cardDarkBase(),
        shape = shape,
    )
    .background(
        brush = if (isHighlighted) {
            Brush.linearGradient(
                colors = listOf(
                    accent.copy(alpha = 0.26f),
                    Color.White.copy(alpha = 0.14f),
                    accent.copy(alpha = 0.10f),
                ),
            )
        } else if (isPill) {
            StreamGlassTokens.neutralPillFill()
        } else {
            StreamGlassTokens.neutralFill()
        },
        shape = shape,
    )
    .drawWithContent {
        drawContent()
        val sheenAlpha = if (isHighlighted) 0.62f else 0.44f
        drawRect(
            brush = Brush.verticalGradient(
                0f to Color.White.copy(alpha = sheenAlpha * 0.30f),
                0.18f to Color.Transparent,
                0.86f to Color.Transparent,
                1f to Color.Black.copy(alpha = 0.16f),
            ),
        )
        drawLine(
            brush = Brush.horizontalGradient(
                colors = listOf(
                    Color.Transparent,
                    Color.White.copy(alpha = sheenAlpha),
                    Color.White.copy(alpha = sheenAlpha * 0.42f),
                    Color.Transparent,
                ),
            ),
            start = Offset(size.width * 0.10f, 1.dp.toPx()),
            end = Offset(size.width * 0.90f, 1.dp.toPx()),
            strokeWidth = 1.dp.toPx(),
        )
    }
    .border(
        width = if (isHighlighted) 1.15.dp else 0.95.dp,
        brush = if (isHighlighted) {
            Brush.verticalGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.72f),
                    accent.copy(alpha = 0.45f),
                    accent.copy(alpha = 0.68f),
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
 * 1. SINGLE downscaled static artwork layer fills 100% of the sheet (`RenderEffect` blur once
 *    on API 31+, soft low-alpha wash on API 26–30) — NO duplicated second image stacked on top.
 * 2. Smooth translucent dark wash keeps text sharp while glowing colors shine through ALL cards.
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
    val rawUrl = remember(artworkUrl) { artworkUrl?.trim()?.takeIf { it.isNotEmpty() } }
    val upgradedUrl = remember(rawUrl) { ImageUrlUpgrader.upgrade(rawUrl, preferHighResBackdrop = true) }
    var useRawFallback by remember(rawUrl) { mutableStateOf(false) }
    var hideArtwork by remember(rawUrl) { mutableStateOf(false) }
    var legacyRawBitmap by remember(rawUrl) { mutableStateOf<Bitmap?>(null) }
    var legacyBlurredBitmap by remember(rawUrl) { mutableStateOf<ImageBitmap?>(null) }

    val supportsRenderEffect = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val effectiveUrl = if (useRawFallback) rawUrl else upgradedUrl

    LaunchedEffect(legacyRawBitmap) {
        val src = legacyRawBitmap ?: return@LaunchedEffect
        legacyBlurredBitmap = withContext(Dispatchers.Default) {
            runCatching { blurBitmapForGlass(src, maxWidth = 180, radius = 12, passes = 3).asImageBitmap() }.getOrNull()
        }
    }

    val backdropRequest = remember(effectiveUrl, supportsRenderEffect) {
        effectiveUrl?.let {
            ImageRequest.Builder(context)
                .data(it)
                .size(if (supportsRenderEffect) 960 else 360, if (supportsRenderEffect) 540 else 203)
                .precision(Precision.INEXACT)
                .allowHardware(supportsRenderEffect)
                .build()
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(StreamGlassTokens.SheetShape)
            .background(StreamGlassTokens.SheetBaseColor),
    ) {
        // Layer 1: Single full-sheet frosted artwork backdrop (center-upper framing so artwork colors shine through!)
        if (backdropRequest != null && !hideArtwork) {
            if (supportsRenderEffect) {
                AsyncImage(
                    model = backdropRequest,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    alignment = BiasAlignment(0f, -0.20f),
                    onError = {
                        if (!useRawFallback && rawUrl != null && rawUrl != upgradedUrl) {
                            useRawFallback = true
                        } else {
                            hideArtwork = true
                        }
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                scaleX = 1.24f
                                scaleY = 1.24f
                                compositingStrategy = CompositingStrategy.Offscreen
                                renderEffect = RenderEffect
                                    .createBlurEffect(48f, 48f, Shader.TileMode.CLAMP)
                                    .asComposeRenderEffect()
                            }
                        }
                        .alpha(0.94f),
                )
            } else {
                // Hidden loader triggers fast off-main 3-pass separable box blur for smooth Android 8–11 glass
                if (legacyBlurredBitmap == null) {
                    AsyncImage(
                        model = backdropRequest,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        onSuccess = { state ->
                            val bmp = (state.result.image as? BitmapImage)?.bitmap
                            if (bmp != null && !bmp.isRecycled) {
                                legacyRawBitmap = bmp
                            }
                        },
                        onError = {
                            if (!useRawFallback && rawUrl != null && rawUrl != upgradedUrl) {
                                useRawFallback = true
                            } else {
                                hideArtwork = true
                            }
                        },
                        modifier = Modifier.size(1.dp).alpha(0f),
                    )
                }
                legacyBlurredBitmap?.let { blurred ->
                    Image(
                        bitmap = blurred,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        alignment = BiasAlignment(0f, -0.20f),
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = 1.18f
                                scaleY = 1.18f
                            }
                            .alpha(0.92f),
                    )
                }
            }
        }

        // Layer 2: Lighter translucent atmospheric wash keeping vivid glass glow & sharp typography
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to StreamGlassTokens.SheetBaseColor.copy(alpha = 0.16f),
                        0.32f to StreamGlassTokens.SheetBaseColor.copy(alpha = 0.26f),
                        0.72f to StreamGlassTokens.SheetBaseColor.copy(alpha = 0.42f),
                        1f to StreamGlassTokens.SheetBaseColor.copy(alpha = 0.56f),
                    ),
                ),
        )

        // Layer 3: Subtle ambient corner refraction glows
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(accent.copy(alpha = 0.20f), Color.Transparent),
                        center = Offset(180f, 60f),
                        radius = 820f,
                    ),
                ),
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(Color.White.copy(alpha = 0.08f), Color.Transparent),
                        center = Offset(980f, 1480f),
                        radius = 880f,
                    ),
                ),
        )

        // Layer 4: Specular top Liquid Glass edge sheen
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.5.dp)
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color.White.copy(alpha = 0.58f),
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
                    .width(42.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.46f)),
            )
            Spacer(Modifier.height(8.dp))
            content()
        }
    }
}

/**
 * Pure-Kotlin 3-pass separable box blur over a small ARGB_8888 bitmap (~2ms on background thread).
 * Approximates Gaussian bokeh cleanly on Android 8–11 without RenderScript or native deps.
 */
private fun blurBitmapForGlass(source: Bitmap, maxWidth: Int, radius: Int, passes: Int): Bitmap {
    val safeSrc = if (source.config == Bitmap.Config.ARGB_8888) source else source.copy(Bitmap.Config.ARGB_8888, false)
    val scale = if (safeSrc.width > maxWidth && safeSrc.width > 0) maxWidth.toFloat() / safeSrc.width.toFloat() else 1f
    val w = (safeSrc.width * scale).toInt().coerceAtLeast(16)
    val h = (safeSrc.height * scale).toInt().coerceAtLeast(16)
    val work = Bitmap.createScaledBitmap(safeSrc, w, h, true)
    if (safeSrc !== source && safeSrc !== work) safeSrc.recycle()

    val r = radius.coerceIn(1, 20)
    val pixels = IntArray(w * h)
    val temp = IntArray(w * h)
    work.getPixels(pixels, 0, w, 0, 0, w, h)
    val div = r * 2 + 1

    repeat(passes.coerceIn(1, 4)) {
        // Horizontal pass
        for (y in 0 until h) {
            val row = y * w
            var rSum = 0
            var gSum = 0
            var bSum = 0
            for (k in -r..r) {
                val px = pixels[row + k.coerceIn(0, w - 1)]
                rSum += (px ushr 16) and 0xFF
                gSum += (px ushr 8) and 0xFF
                bSum += px and 0xFF
            }
            for (x in 0 until w) {
                temp[row + x] = (0xFF shl 24) or ((rSum / div) shl 16) or ((gSum / div) shl 8) or (bSum / div)
                val outX = (x - r).coerceIn(0, w - 1)
                val inX = (x + r + 1).coerceIn(0, w - 1)
                val pOut = pixels[row + outX]
                val pIn = pixels[row + inX]
                rSum += ((pIn ushr 16) and 0xFF) - ((pOut ushr 16) and 0xFF)
                gSum += ((pIn ushr 8) and 0xFF) - ((pOut ushr 8) and 0xFF)
                bSum += (pIn and 0xFF) - (pOut and 0xFF)
            }
        }
        // Vertical pass
        for (x in 0 until w) {
            var rSum = 0
            var gSum = 0
            var bSum = 0
            for (k in -r..r) {
                val px = temp[k.coerceIn(0, h - 1) * w + x]
                rSum += (px ushr 16) and 0xFF
                gSum += (px ushr 8) and 0xFF
                bSum += px and 0xFF
            }
            for (y in 0 until h) {
                pixels[y * w + x] = (0xFF shl 24) or ((rSum / div) shl 16) or ((gSum / div) shl 8) or (bSum / div)
                val outY = (y - r).coerceIn(0, h - 1)
                val inY = (y + r + 1).coerceIn(0, h - 1)
                val pOut = temp[outY * w + x]
                val pIn = temp[inY * w + x]
                rSum += ((pIn ushr 16) and 0xFF) - ((pOut ushr 16) and 0xFF)
                gSum += ((pIn ushr 8) and 0xFF) - ((pOut ushr 8) and 0xFF)
                bSum += (pIn and 0xFF) - (pOut and 0xFF)
            }
        }
    }
    work.setPixels(pixels, 0, w, 0, 0, w, h)
    return work
}
