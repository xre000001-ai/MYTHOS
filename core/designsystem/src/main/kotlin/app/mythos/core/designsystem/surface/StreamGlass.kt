package app.mythos.core.designsystem.surface

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.mythos.core.designsystem.components.ImageUrlUpgrader
import app.mythos.core.model.ArtworkPolicy
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.size.Precision

/**
 * Nuvio-grade icy frosted liquid glass tokens for Smart Streams sheet, cards, pills, and search field.
 * Uses cool glacier highlights, multi-stop crystalline rims, and luminous frosted backdrop bleed.
 */
object StreamGlassTokens {
    val SheetShape: Shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    val SheetBaseColor: Color = Color(0xFF070E1A)
    val CardShape: Shape = RoundedCornerShape(18.dp)
    val PillShape: Shape = RoundedCornerShape(50)

    private val IceBlue = Color(0xFFCAE6FF)

    private val NeutralRim = Brush.linearGradient(
        colors = listOf(
            Color.White.copy(alpha = 0.72f),
            Color.White.copy(alpha = 0.22f),
            IceBlue.copy(alpha = 0.16f),
            IceBlue.copy(alpha = 0.44f),
        ),
    )

    private val NeutralPillRim = Brush.linearGradient(
        colors = listOf(
            Color.White.copy(alpha = 0.64f),
            Color.White.copy(alpha = 0.18f),
            IceBlue.copy(alpha = 0.34f),
        ),
    )

    private val NeutralFill = Brush.verticalGradient(
        colors = listOf(
            Color.White.copy(alpha = 0.20f),
            IceBlue.copy(alpha = 0.08f),
            Color.White.copy(alpha = 0.12f),
        ),
    )

    private val NeutralPillFill = Brush.verticalGradient(
        colors = listOf(
            Color.White.copy(alpha = 0.22f),
            IceBlue.copy(alpha = 0.09f),
        ),
    )

    fun cardDarkBase(): Color = Color(0xFF0E1B2E).copy(alpha = 0.30f)
    fun pillDarkBase(): Color = Color(0xFF0E1B2E).copy(alpha = 0.24f)
    fun neutralRim(): Brush = NeutralRim
    fun neutralPillRim(): Brush = NeutralPillRim
    fun neutralFill(): Brush = NeutralFill
    fun neutralPillFill(): Brush = NeutralPillFill
}

/**
 * True Nuvio-inspired icy frosted glass modifier:
 * - Layered luminous white-to-glacier frost wash (no dull flat dark box!).
 * - Diagonal specular ice reflection sheen across the upper glass face.
 * - Bright crystalline multi-stop rim + crisp inner top frost hairline.
 * - Single cached `drawWithCache` pass per size for silky 120Hz scrolling!
 */
fun Modifier.nuvioStreamGlass(
    shape: Shape = StreamGlassTokens.CardShape,
    isHighlighted: Boolean = false,
    accent: Color = Color.White,
    isPill: Boolean = false,
): Modifier = this
    .clip(shape)
    .drawWithCache {
        val outline = shape.createOutline(size, layoutDirection, this)
        val iceTint = Color(0xFFD6EAFF)
        val strokeWidthPx = (if (isHighlighted) 1.15.dp else 0.95.dp).toPx()
        val specWidthPx = 1.0.dp.toPx()
        val specY = 0.85.dp.toPx()
        val specStart = Offset(size.width * 0.08f, specY)
        val specEnd = Offset(size.width * 0.92f, specY)

        // Luminous icy base + frost sheen merged into 2 ultra-fast cached brushes
        val baseFill = when {
            isHighlighted -> Brush.verticalGradient(
                0f to Color.White.copy(alpha = 0.22f),
                0.28f to accent.copy(alpha = 0.28f),
                0.70f to Color(0xFF0E1A2E).copy(alpha = 0.34f),
                1f to accent.copy(alpha = 0.22f),
                endY = size.height,
            )
            isPill -> Brush.verticalGradient(
                0f to Color.White.copy(alpha = 0.24f),
                0.55f to Color(0xFF1A2C46).copy(alpha = 0.30f),
                1f to iceTint.copy(alpha = 0.14f),
                endY = size.height,
            )
            else -> Brush.verticalGradient(
                0f to Color.White.copy(alpha = 0.20f),
                0.24f to iceTint.copy(alpha = 0.12f),
                0.55f to Color(0xFF122138).copy(alpha = 0.34f),
                1f to iceTint.copy(alpha = 0.14f),
                endY = size.height,
            )
        }
        val frostDiagonal = Brush.linearGradient(
            colors = listOf(
                Color.White.copy(alpha = if (isHighlighted) 0.16f else 0.12f),
                Color.Transparent,
                iceTint.copy(alpha = if (isPill) 0.04f else 0.08f),
            ),
            start = Offset.Zero,
            end = Offset(size.width, size.height),
        )
        val specularBrush = Brush.horizontalGradient(
            colors = listOf(
                Color.Transparent,
                Color.White.copy(alpha = if (isHighlighted) 0.85f else 0.72f),
                iceTint.copy(alpha = if (isHighlighted) 0.48f else 0.34f),
                Color.Transparent,
            ),
            startX = specStart.x,
            endX = specEnd.x,
        )
        val rimBrush = when {
            isHighlighted -> Brush.linearGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.82f),
                    accent.copy(alpha = 0.62f),
                    iceTint.copy(alpha = 0.36f),
                    accent.copy(alpha = 0.72f),
                ),
                start = Offset.Zero,
                end = Offset(size.width, size.height),
            )
            isPill -> StreamGlassTokens.neutralPillRim()
            else -> StreamGlassTokens.neutralRim()
        }
        val rimStroke = Stroke(width = strokeWidthPx)

        onDrawWithContent {
            drawOutline(outline = outline, brush = baseFill)
            drawOutline(outline = outline, brush = frostDiagonal)
            drawContent()
            drawLine(
                brush = specularBrush,
                start = specStart,
                end = specEnd,
                strokeWidth = specWidthPx,
            )
            drawOutline(outline = outline, brush = rimBrush, style = rimStroke)
        }
    }

/**
 * Matching icy frosted glass search field for the Smart Streams sheet.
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
                    tint = Color.White.copy(alpha = 0.78f),
                    modifier = Modifier.size(18.dp),
                )
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (value.isEmpty()) {
                        Text(
                            text = placeholder,
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.64f),
                            maxLines = 1,
                        )
                    }
                    inner()
                }
                if (value.isNotEmpty()) {
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = "Clear search",
                        tint = Color.White.copy(alpha = 0.86f),
                        modifier = Modifier.size(17.dp).clickable { onValueChange("") },
                    )
                }
            }
        },
        modifier = modifier.fillMaxWidth(),
    )
}

/**
 * Nuvio-grade icy frosted glass sheet container:
 * - Strictly prefers the title's REAL widescreen backdrop (upgraded cleanly; Metahub `/medium/` stays crisp & fast).
 * - Renders a genuine luminous frosted blur behind the cards using a cached 256px 3-pass box-blur
 *   (Nuvio `ArtworkBackdrop` technique — works on ALL Android versions API 26–36 at 120 FPS)
 *   layered with API 31+ `RenderEffect` blur fallback while loading so the sheet NEVER looks flat or unblurred!
 * - Only touches `fallbackPosterUrl` as a deeply-blurred atmospheric color wash when NO real backdrop exists
 *   (never displays a cropped vertical portrait poster as a sharp sheet background!).
 */
@Composable
fun StreamGlassSheetContainer(
    artworkUrl: String?,
    accent: Color,
    modifier: Modifier = Modifier,
    mediaId: String? = null,
    fallbackPosterUrl: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val context = LocalContext.current
    val candidates = remember(artworkUrl, fallbackPosterUrl, mediaId) {
        buildList {
            // Pure Stremio/Nuvio router: render ONLY the addon's real widescreen `background` URL verbatim.
            // Never fall back to portrait `posterUrl` or rewrite CDN URLs!
            val cleanBg = artworkUrl?.trim()?.takeIf { it.isNotEmpty() }
            if (cleanBg != null && ArtworkPolicy.hasRealBackdrop(cleanBg, fallbackPosterUrl)) {
                add(cleanBg to false)
            }
        }
    }
    var candidateIdx by remember(candidates) { mutableIntStateOf(0) }
    var hideArtwork by remember(candidates) { mutableStateOf(false) }
    val activeCandidate = candidates.getOrNull(candidateIdx)
    val effectiveUrl = activeCandidate?.first
    val isPosterFallback = activeCandidate?.second ?: false
    var isPortraitArtwork by remember(effectiveUrl, isPosterFallback) {
        mutableStateOf(isPosterFallback)
    }

    // Genuine cached frosted box-blur bitmap (gives unmistakable silky icy glow across API 26–36!)
    val frostedBitmap = rememberFrostedBackdrop(
        imageUrl = effectiveUrl,
        enabled = !hideArtwork,
        passes = if (isPortraitArtwork) 4 else 3,
    )

    val liveRequest = remember(effectiveUrl) {
        effectiveUrl?.let {
            ImageRequest.Builder(context)
                .data(it)
                .size(640, 360)
                .precision(Precision.INEXACT)
                .build()
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(StreamGlassTokens.SheetShape)
            .background(StreamGlassTokens.SheetBaseColor),
    ) {
        // Layer 1: Luminous frosted blurred artwork backdrop (high brightness so movie colors glow through icy cards!)
        if (!hideArtwork && effectiveUrl != null) {
            Crossfade(
                targetState = frostedBitmap,
                animationSpec = tween(260, easing = FastOutSlowInEasing),
                label = "icySheetFrost",
                modifier = Modifier.fillMaxSize(),
            ) { bmp ->
                if (bmp != null) {
                    Image(
                        bitmap = bmp,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        alignment = BiasAlignment(0f, if (isPortraitArtwork) -0.4f else -0.5f),
                        modifier = Modifier
                            .fillMaxSize()
                            .alpha(if (isPortraitArtwork) 0.72f else 0.90f),
                    )
                } else if (liveRequest != null) {
                    AsyncImage(
                        model = liveRequest,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        alignment = BiasAlignment(0f, if (isPortraitArtwork) -0.5f else -0.6f),
                        onSuccess = { state ->
                            val im = state.result.image
                            if (im.width > 0 && im.height > 0) {
                                val isPortrait = im.height > im.width
                                val hasLaterBackdrop = (candidateIdx + 1 until candidates.size).any { !candidates[it].second }
                                if (isPortrait && !isPosterFallback && hasLaterBackdrop) {
                                    candidateIdx += 1
                                } else {
                                    isPortraitArtwork = isPortrait
                                }
                            }
                        },
                        onError = {
                            if (candidateIdx < candidates.lastIndex) {
                                candidateIdx += 1
                            } else {
                                hideArtwork = true
                            }
                        },
                        modifier = Modifier
                            .fillMaxSize()
                            .platformArtworkBlur(26.dp)
                            .alpha(if (isPortraitArtwork) 0.62f else 0.80f),
                    )
                }
            }
        }

        // Layers 2–4: Cool icy glacier frost veil + atmospheric accent glow + crisp top ice rim
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawWithCache {
                    val iceVeil = Brush.verticalGradient(
                        0f to Color(0xFF0E1B30).copy(alpha = 0.24f),
                        0.30f to Color(0xFF0B1424).copy(alpha = 0.36f),
                        0.72f to Color(0xFF080E1A).copy(alpha = 0.52f),
                        1f to Color(0xFF050A14).copy(alpha = 0.66f),
                        endY = size.height,
                    )
                    val topIceFrost = Brush.radialGradient(
                        colors = listOf(Color(0xFFCDE7FF).copy(alpha = 0.16f), Color.Transparent),
                        center = Offset(size.width * 0.5f, 0f),
                        radius = maxOf(size.width * 0.80f, 380f),
                    )
                    val accentBloom = Brush.radialGradient(
                        colors = listOf(accent.copy(alpha = 0.14f), Color.Transparent),
                        center = Offset(size.width * 0.16f, 60f),
                        radius = maxOf(size.width * 0.64f, 360f),
                    )
                    val topEdgeBrush = Brush.horizontalGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color.White.copy(alpha = 0.78f),
                            Color(0xFFBFE2FF).copy(alpha = 0.52f),
                            Color.Transparent,
                        ),
                        endX = size.width,
                    )
                    val topStrokePx = 1.25.dp.toPx()
                    val topY = topStrokePx * 0.5f
                    onDrawBehind {
                        drawRect(brush = iceVeil)
                        drawRect(brush = topIceFrost)
                        drawRect(brush = accentBloom)
                        drawLine(
                            brush = topEdgeBrush,
                            start = Offset(0f, topY),
                            end = Offset(size.width, topY),
                            strokeWidth = topStrokePx,
                        )
                    }
                },
        )

        Column(modifier = Modifier.fillMaxSize()) {
            Spacer(Modifier.height(10.dp))
            Box(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .width(44.dp)
                    .height(4.5.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.62f)),
            )
            Spacer(Modifier.height(8.dp))
            content()
        }
    }
}
