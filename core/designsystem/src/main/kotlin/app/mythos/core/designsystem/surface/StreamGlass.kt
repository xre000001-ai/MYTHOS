package app.mythos.core.designsystem.surface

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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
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
import app.mythos.core.designsystem.components.isPermanentImageHttpError
import app.mythos.core.model.ArtworkPolicy
import coil3.compose.AsyncImage
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.size.Precision

/**
 * Soft polished clear glass tokens for Smart Streams sheet, cards, pills, and search field.
 * Zero blur — lets the razor-sharp cover artwork sit cleanly behind silky translucent cards.
 */
object StreamGlassTokens {
    val SheetShape: Shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    val SheetBaseColor: Color = Color(0xFF070A12)
    val CardShape: Shape = RoundedCornerShape(20.dp)
    val PillShape: Shape = RoundedCornerShape(50)

    private val CardGlassTint: Color = Color(0xFF0E1420).copy(alpha = 0.36f)
    private val PillGlassTint: Color = Color(0xFF0E1420).copy(alpha = 0.30f)

    private val NeutralRim = Brush.verticalGradient(
        colors = listOf(
            Color.White.copy(alpha = 0.44f),
            Color.White.copy(alpha = 0.14f),
            Color.White.copy(alpha = 0.24f),
        ),
    )

    private val NeutralFill = Brush.verticalGradient(
        colors = listOf(
            Color.White.copy(alpha = 0.15f),
            Color.White.copy(alpha = 0.05f),
            Color.White.copy(alpha = 0.09f),
        ),
    )

    private val NeutralPillFill = Brush.verticalGradient(
        colors = listOf(
            Color.White.copy(alpha = 0.16f),
            Color.White.copy(alpha = 0.06f),
        ),
    )

    fun cardDarkBase(): Color = CardGlassTint
    fun pillDarkBase(): Color = PillGlassTint
    fun neutralRim(): Brush = NeutralRim
    fun neutralFill(): Brush = NeutralFill
    fun neutralPillFill(): Brush = NeutralPillFill
}

/**
 * Soft polished clear glass modifier (zero blur, silky optical sheen, subtle refined rim):
 * Uses `drawWithCache` to cache the outline, stroke, and gradient brushes once per size
 * AND merges tint + sheen into a single fill pass (half the GPU overdraw while scrolling!).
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
        val strokeWidthPx = (if (isHighlighted) 1.0.dp else 0.85.dp).toPx()
        val specWidthPx = 0.85.dp.toPx()
        val specY = 0.75.dp.toPx()
        val specStart = Offset(size.width * 0.12f, specY)
        val specEnd = Offset(size.width * 0.88f, specY)
        val fillBrush = when {
            isHighlighted -> Brush.verticalGradient(
                0f to accent.copy(alpha = 0.28f),
                0.45f to Color(0xFF0E1420).copy(alpha = 0.40f),
                1f to accent.copy(alpha = 0.18f),
                endY = size.height,
            )
            isPill -> Brush.verticalGradient(
                0f to Color(0xFF1F2735).copy(alpha = 0.42f),
                1f to Color(0xFF0E1420).copy(alpha = 0.36f),
                endY = size.height,
            )
            else -> Brush.verticalGradient(
                0f to Color(0xFF232C3C).copy(alpha = 0.46f),
                0.45f to Color(0xFF101622).copy(alpha = 0.38f),
                1f to Color(0xFF161E2D).copy(alpha = 0.42f),
                endY = size.height,
            )
        }
        val specularBrush = Brush.horizontalGradient(
            colors = listOf(
                Color.Transparent,
                Color.White.copy(alpha = if (isHighlighted) 0.60f else 0.44f),
                Color.White.copy(alpha = if (isHighlighted) 0.28f else 0.18f),
                Color.Transparent,
            ),
            startX = specStart.x,
            endX = specEnd.x,
        )
        val rimBrush = if (isHighlighted) {
            Brush.verticalGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.62f),
                    accent.copy(alpha = 0.42f),
                    accent.copy(alpha = 0.50f),
                ),
                endY = size.height,
            )
        } else {
            StreamGlassTokens.neutralRim()
        }
        val rimStroke = Stroke(width = strokeWidthPx)

        onDrawWithContent {
            drawOutline(outline = outline, brush = fillBrush)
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
 * Matching soft polished clear glass search field for the Smart Streams sheet.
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
                    tint = Color.White.copy(alpha = 0.68f),
                    modifier = Modifier.size(18.dp),
                )
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (value.isEmpty()) {
                        Text(
                            text = placeholder,
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.56f),
                            maxLines = 1,
                        )
                    }
                    inner()
                }
                if (value.isNotEmpty()) {
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = "Clear search",
                        tint = Color.White.copy(alpha = 0.78f),
                        modifier = Modifier.size(17.dp).clickable { onValueChange("") },
                    )
                }
            }
        },
        modifier = modifier.fillMaxWidth(),
    )
}

/**
 * Soft polished clear glass sheet container:
 * - Zero blur, zero zoom distortion — displays the full-res cover picture crisply behind the cards.
 * - Gentle translucent tint veil keeps card text super legible without hiding the artwork.
 * - Subtle top specular rim + clean pill handle.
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
            val cleanBg = artworkUrl?.trim()?.takeIf { it.isNotEmpty() }
            if (cleanBg != null && ArtworkPolicy.hasRealBackdrop(cleanBg, fallbackPosterUrl)) {
                if (ArtworkPolicy.isMetahubMediumBackdrop(cleanBg)) {
                    // Sheet artwork is decoded at 1280x720; Metahub /medium/ is already crisp HD and avoids 3–10x heavier 4K /large/.
                    add(cleanBg to false)
                } else {
                    val upgraded = ImageUrlUpgrader.upgrade(
                        cleanBg,
                        preferHighResBackdrop = true,
                        preferOriginalBackdrop = false,
                    )
                    if (!upgraded.isNullOrBlank()) add(upgraded to false)
                    if (upgraded != null && "image.tmdb.org/t/p/original/" in upgraded.lowercase()) {
                        val w1280 = upgraded.replace("/original/", "/w1280/", ignoreCase = true)
                        if (none { it.first == w1280 }) add(w1280 to false)
                    }
                    if (none { it.first == cleanBg }) add(cleanBg to false)
                }
            }
            val cleanPoster = fallbackPosterUrl?.trim()?.takeIf { it.isNotEmpty() }
            if (cleanPoster != null) {
                val upgradedPoster = ImageUrlUpgrader.upgrade(cleanPoster, preferHighResBackdrop = false) ?: cleanPoster
                if (none { it.first == upgradedPoster }) add(upgradedPoster to true)
                if (upgradedPoster != cleanPoster && none { it.first == cleanPoster }) add(cleanPoster to true)
            }
        }
    }
    val candidatesKey = remember(candidates) { candidates.joinToString("|") { "${it.first}:${it.second}" } }
    var candidateIdx by remember(candidatesKey) { mutableIntStateOf(0) }
    var recoveryCycle by remember(candidatesKey) { mutableIntStateOf(0) }
    var sawTransientError by remember(candidatesKey, recoveryCycle) { mutableStateOf(false) }
    var lastLoadedKey by remember(candidatesKey) { mutableStateOf<String?>(null) }
    var retryAttempt by remember(candidatesKey, candidateIdx, recoveryCycle) { mutableIntStateOf(0) }
    var pendingRetry by remember(candidatesKey, candidateIdx, recoveryCycle) { mutableStateOf(false) }
    var hideArtwork by remember(candidatesKey) { mutableStateOf(false) }
    val activeCandidate = candidates.getOrNull(candidateIdx)
    val effectiveUrl = activeCandidate?.first
    var isPortraitArtwork by remember(effectiveUrl, activeCandidate?.second) {
        mutableStateOf(activeCandidate?.second ?: false)
    }

    LaunchedEffect(pendingRetry, candidateIdx, retryAttempt, candidatesKey, recoveryCycle) {
        if (!pendingRetry) return@LaunchedEffect
        val waitMs = if (activeCandidate?.second == false) {
            when (retryAttempt) {
                0 -> 700L
                1 -> 1_500L
                2 -> 2_800L
                else -> 4_200L
            }
        } else {
            if (retryAttempt == 0) 900L else 1_800L
        }
        delay(waitMs)
        pendingRetry = false
        retryAttempt += 1
    }
    LaunchedEffect(hideArtwork, sawTransientError, candidatesKey, recoveryCycle) {
        if (hideArtwork && sawTransientError && recoveryCycle < 2) {
            delay(7_500L)
            recoveryCycle += 1
            candidateIdx = 0
            sawTransientError = false
            hideArtwork = false
        }
    }

    val memoryKey = effectiveUrl?.let { "glass:$it" }
    val backdropRequest = remember(effectiveUrl, memoryKey, lastLoadedKey, retryAttempt, recoveryCycle) {
        effectiveUrl?.let {
            ImageRequest.Builder(context)
                .data(it)
                .memoryCacheKey(memoryKey)
                .placeholderMemoryCacheKey(lastLoadedKey)
                .memoryCachePolicy(CachePolicy.ENABLED)
                .diskCachePolicy(CachePolicy.ENABLED)
                .size(1280, 720)
                .precision(Precision.INEXACT)
                .apply {
                    extras[app.mythos.core.designsystem.components.MythosImageExtras.retryAttemptKey] = retryAttempt + recoveryCycle * 10
                }
                .build()
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(StreamGlassTokens.SheetShape)
            .background(StreamGlassTokens.SheetBaseColor),
    ) {
        // Layer 1: Sharp, unblurred cover picture decoded at fast HD resolution (1280x720) behind the scrolling cards
        if (backdropRequest != null && !hideArtwork) {
            key(effectiveUrl) {
                AsyncImage(
                    model = backdropRequest,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    alignment = BiasAlignment(0f, if (isPortraitArtwork) -1.0f else -0.70f),
                    onSuccess = { state ->
                        pendingRetry = false
                        sawTransientError = false
                        lastLoadedKey = memoryKey
                        val im = state.result.image
                        if (im.width > 0 && im.height > 0) {
                            val isPortrait = im.height > im.width
                            val hasLaterBackdrop = (candidateIdx + 1 until candidates.size).any { !candidates[it].second }
                            if (isPortrait && activeCandidate?.second == false && hasLaterBackdrop) {
                                candidateIdx += 1
                            } else {
                                isPortraitArtwork = isPortrait
                            }
                        }
                    },
                    onError = { errState ->
                        val permanent = isPermanentImageHttpError(errState.result.throwable)
                        if (!permanent) sawTransientError = true
                        val maxRetries = if (activeCandidate?.second == false) 4 else 2
                        if (!permanent && retryAttempt < maxRetries) {
                            pendingRetry = true
                        } else {
                            pendingRetry = false
                            if (candidateIdx < candidates.lastIndex) {
                                candidateIdx += 1
                            } else {
                                hideArtwork = true
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .alpha(0.92f),
                )
            }
        }

        // Layers 2–4 merged into a single cached draw pass (zero extra Box nodes, zero per-frame Brush allocations)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawWithCache {
                    val washBrush = Brush.verticalGradient(
                        0f to StreamGlassTokens.SheetBaseColor.copy(alpha = 0.18f),
                        0.28f to StreamGlassTokens.SheetBaseColor.copy(alpha = 0.34f),
                        0.68f to StreamGlassTokens.SheetBaseColor.copy(alpha = 0.50f),
                        1f to StreamGlassTokens.SheetBaseColor.copy(alpha = 0.68f),
                        endY = size.height,
                    )
                    val sheenBrush = Brush.radialGradient(
                        colors = listOf(accent.copy(alpha = 0.14f), Color.Transparent),
                        center = Offset(size.width * 0.2f, 40f),
                        radius = maxOf(size.width * 0.72f, 420f),
                    )
                    val topEdgeBrush = Brush.horizontalGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color.White.copy(alpha = 0.48f),
                            Color.White.copy(alpha = 0.22f),
                            Color.Transparent,
                        ),
                        endX = size.width,
                    )
                    val topStrokePx = 1.dp.toPx()
                    val topY = topStrokePx * 0.5f
                    onDrawBehind {
                        drawRect(brush = washBrush)
                        drawRect(brush = sheenBrush)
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
                    .width(42.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.48f)),
            )
            Spacer(Modifier.height(8.dp))
            content()
        }
    }
}
