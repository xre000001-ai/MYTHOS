package app.mythos.core.designsystem.components

import android.util.Log
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import app.mythos.core.model.CardDepthCoverage
import app.mythos.core.model.CardDepthEdge
import app.mythos.core.model.CardDepthSheen
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.mythos.core.designsystem.theme.LocalMythosLayout
import app.mythos.core.designsystem.theme.LocalMythosTokens
import app.mythos.core.designsystem.theme.MythosColors
import app.mythos.core.model.ArtworkPolicy
import coil3.BitmapImage
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.size.Precision
import coil3.size.Scale

/**
 * Tactile spring scale-down press modifier for Netflix-grade poster & CTA responsiveness.
 */
fun Modifier.netflixPress(
    pressedScale: Float = 0.955f,
    onClick: () -> Unit,
): Modifier = composed {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "pressScale",
    )
    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .clickable(
            interactionSource = interaction,
            indication = null,
            onClick = onClick,
        )
}

/**
 * Clean geometric MYTHOS cinema monogram ("M") rendered in the active accent gradient.
 */
@Composable
fun MythosMonogram(
    size: Dp = 28.dp,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalMythosTokens.current
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(7.dp))
            .background(
                Brush.linearGradient(
                    listOf(tokens.accent, tokens.accentDeep),
                ),
            )
            .border(0.75.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(7.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "M",
            color = Color.White,
            fontWeight = FontWeight.Black,
            fontSize = (size.value * 0.62f).sp,
            letterSpacing = (-1).sp,
        )
    }
}

/**
 * Crisp high-contrast micro-badge (e.g., "4K", "HDR", "SERIES").
 */
@Composable
fun NetflixBadge(
    label: String,
    modifier: Modifier = Modifier,
    backgroundColor: Color = Color.White.copy(alpha = 0.14f),
    contentColor: Color = Color.White,
    borderColor: Color = Color.White.copy(alpha = 0.24f),
) {
    Text(
        text = label,
        style = MaterialTheme.typography.labelSmall.copy(
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.6.sp,
        ),
        color = contentColor,
        modifier = modifier
            .clip(RoundedCornerShape(4.dp))
            .background(backgroundColor)
            .border(0.6.dp, borderColor, RoundedCornerShape(4.dp))
            .padding(horizontal = 6.dp, vertical = 2.dp),
    )
}

/**
 * Sculptural editorial rank numeral for MYTHOS curated "Top" catalog rail.
 */
@Composable
fun TopTenRankNumeral(
    rank: Int,
    fontSize: TextUnit = 88.sp,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalMythosTokens.current
    val baseStyle = TextStyle(
        fontWeight = FontWeight.Black,
        fontSize = fontSize,
        lineHeight = fontSize,
        letterSpacing = (-4).sp,
    )
    Box(modifier = modifier, contentAlignment = Alignment.BottomCenter) {
        Text(
            text = "$rank",
            style = baseStyle.copy(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.92f),
                        tokens.accent.copy(alpha = 0.56f),
                        Color(0xFF141822),
                    ),
                ),
            ),
        )
        Text(
            text = "$rank",
            style = baseStyle.copy(
                color = Color.White.copy(alpha = 0.72f),
                drawStyle = Stroke(width = 2.4f, join = StrokeJoin.Round),
            ),
        )
    }
}

/**
 * Sleek obsidian text input replacing stock Material3 outlined grey boxes.
 */
@Composable
fun MythosInputField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
    singleLine: Boolean = true,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    shape: Shape = RoundedCornerShape(12.dp),
) {
    val tokens = LocalMythosTokens.current
    val accent = tokens.accent
    val selectionColors = androidx.compose.runtime.remember(accent) {
        androidx.compose.foundation.text.selection.TextSelectionColors(
            handleColor = accent,
            backgroundColor = accent.copy(alpha = 0.35f),
        )
    }
    androidx.compose.runtime.CompositionLocalProvider(
        androidx.compose.foundation.text.selection.LocalTextSelectionColors provides selectionColors,
    ) {
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = singleLine,
            textStyle = MaterialTheme.typography.bodyMedium.copy(color = Color.White),
            cursorBrush = SolidColor(accent),
            visualTransformation = visualTransformation,
            keyboardOptions = keyboardOptions,
            keyboardActions = keyboardActions,
            decorationBox = { inner ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(shape)
                        .background(tokens.mistColor)
                        .border(0.75.dp, MythosColors.HairlineSubtle, shape)
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = if (singleLine) Alignment.CenterVertically else Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    leadingIcon?.invoke()
                    Box(
                        modifier = Modifier.weight(1f),
                        contentAlignment = if (singleLine) Alignment.CenterStart else Alignment.TopStart,
                    ) {
                        if (value.isEmpty()) {
                            Text(
                                text = placeholder,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MythosColors.TextMuted,
                                maxLines = 1,
                            )
                        }
                        inner()
                    }
                    trailingIcon?.invoke()
                }
            },
            modifier = modifier,
        )
    }
}

/**
 * Animated dark obsidian shimmer placeholder brush.
 */
@Composable
fun rememberMythosShimmerBrush(): Brush {
    val transition = rememberInfiniteTransition(label = "shimmer")
    val shift by transition.animateFloat(
        initialValue = -400f,
        targetValue = 1200f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1250, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "shimmerShift",
    )
    return Brush.linearGradient(
        // Lifted out of near-black: at 0x0E→0x1D the shimmer was indistinguishable from the void
        // it sits on, so the app's first second looked like a black screen rather than loading.
        colors = listOf(
            Color(0xFF16161E),
            Color(0xFF2A2A38),
            Color(0xFF16161E),
        ),
        start = Offset(shift, 0f),
        end = Offset(shift + 380f, 180f),
    )
}

/**
 * Full cinematic skeleton loader for Home screen (replaces raw spinner in void).
 */
@Composable
fun HomeLoadingSkeleton(modifier: Modifier = Modifier) {
    val layout = LocalMythosLayout.current
    val brush = rememberMythosShimmerBrush()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MythosColors.Void),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(layout.heroHeight * 0.88f)
                .background(brush),
        )
        Spacer(Modifier.height(22.dp))
        repeat(2) {
            Box(
                modifier = Modifier
                    .padding(horizontal = layout.edgePadding)
                    .width(148.dp)
                    .height(18.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(brush),
            )
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = layout.edgePadding),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                repeat(if (layout.isExpanded) 7 else if (layout.isMediumOrWider) 5 else 4) {
                    Box(
                        modifier = Modifier
                            .width(layout.posterWidth)
                            .aspectRatio(2f / 3f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(brush),
                    )
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

/**
 * Shimmer skeleton rows for Discover / Search so loading never shows a bare spinner in void.
 */
@Composable
fun DiscoverLoadingSkeleton(modifier: Modifier = Modifier) {
    val layout = LocalMythosLayout.current
    val brush = rememberMythosShimmerBrush()

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(top = 6.dp),
        verticalArrangement = Arrangement.spacedBy(22.dp),
    ) {
        repeat(3) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    modifier = Modifier
                        .width(156.dp)
                        .height(16.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(brush),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    repeat(if (layout.isExpanded) 6 else if (layout.isMediumOrWider) 4 else 3) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .aspectRatio(2f / 3f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(brush),
                        )
                    }
                }
            }
        }
    }
}

/**
 * Shimmer skeleton for Details screen shown while full metadata (overview, cast, seasons/episodes) loads,
 * preventing a half-empty flash right after tapping a poster.
 */
@Composable
fun DetailsLoadingSkeleton(modifier: Modifier = Modifier) {
    val layout = LocalMythosLayout.current
    val brush = rememberMythosShimmerBrush()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MythosColors.Void),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(layout.detailsHeroHeight)
                .background(brush),
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = layout.edgePadding, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(modifier = Modifier.width(220.dp).height(26.dp).clip(RoundedCornerShape(6.dp)).background(brush))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                repeat(3) {
                    Box(modifier = Modifier.width(58.dp).height(20.dp).clip(RoundedCornerShape(4.dp)).background(brush))
                }
            }
            Spacer(Modifier.height(4.dp))
            Box(modifier = Modifier.fillMaxWidth().height(44.dp).clip(RoundedCornerShape(8.dp)).background(brush))
            Box(modifier = Modifier.fillMaxWidth().height(40.dp).clip(RoundedCornerShape(8.dp)).background(brush))
            Spacer(Modifier.height(6.dp))
            Box(modifier = Modifier.fillMaxWidth().height(14.dp).clip(RoundedCornerShape(4.dp)).background(brush))
            Box(modifier = Modifier.fillMaxWidth(0.84f).height(14.dp).clip(RoundedCornerShape(4.dp)).background(brush))
            Box(modifier = Modifier.fillMaxWidth(0.62f).height(14.dp).clip(RoundedCornerShape(4.dp)).background(brush))
        }
    }
}

/**
 * Subtle section card container for grouped Settings & management screens.
 */
@Composable
fun ObsidianSectionCard(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val tokens = LocalMythosTokens.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(tokens.surfaceColor)
            .border(0.75.dp, MythosColors.HairlineSubtle, RoundedCornerShape(16.dp))
            .padding(horizontal = 16.dp, vertical = 4.dp),
    ) {
        content()
    }
}

/**
 * Displays the official transparent title-logo artwork when provided by the addon,
 * gracefully falling back to bold Netflix-style editorial typography.
 */
@Composable
fun MythosTitleLogo(
    title: String,
    logoUrl: String?,
    alignment: Alignment = Alignment.Center,
    textAlign: TextAlign = TextAlign.Center,
    maxLogoHeight: Dp = 84.dp,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var logoFailed by remember(logoUrl) { mutableStateOf(false) }
    var useRawFallback by remember(logoUrl) { mutableStateOf(false) }
    val rawLogo = remember(logoUrl) { logoUrl?.trim()?.takeIf { it.isNotEmpty() } }
    val upgradedLogo = remember(rawLogo) { ImageUrlUpgrader.upgradeLogo(rawLogo) }
    val effectiveLogo = if (useRawFallback) rawLogo else upgradedLogo
    val showLogo = !effectiveLogo.isNullOrBlank() && !logoFailed
    val logoRequest = remember(effectiveLogo) {
        effectiveLogo?.let {
            ImageRequest.Builder(context)
                .data(it)
                .size(1280, 512)
                .precision(Precision.INEXACT)
                .build()
        }
    }

    Box(modifier = modifier, contentAlignment = alignment) {
        if (showLogo) {
            AsyncImage(
                model = logoRequest,
                contentDescription = title,
                contentScale = ContentScale.Fit,
                alignment = alignment,
                onError = { err ->
                    Log.w(
                        "MythosImg",
                        "Logo failed: $effectiveLogo -> ${err.result.throwable.javaClass.simpleName}: ${err.result.throwable.message}",
                    )
                    if (!useRawFallback && rawLogo != null && rawLogo != upgradedLogo) {
                        useRawFallback = true
                    } else {
                        logoFailed = true
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(maxLogoHeight),
            )
        } else {
            Text(
                text = title,
                style = MaterialTheme.typography.displaySmall.copy(
                    fontWeight = FontWeight.Black,
                    letterSpacing = (-1.1).sp,
                    lineHeight = 34.sp,
                ),
                textAlign = textAlign,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Full-resolution, full-bleed hero artwork for Home & Details billboards.
 * - Real widescreen backdrops: top-anchored (`-0.96f` wide / `-0.90f` portrait).
 * - Missing backdrop (using a vertical `2:3` poster as the full-bleed backdrop):
 *   renders full-bleed `ContentScale.Crop` anchored to exact `Alignment.TopCenter`
 *   (`BiasAlignment(0f, -1.0f)`) so 0% is sliced from the top and actors' heads,
 *   hair, and titles never get cut off.
 */
@Composable
fun MythosHeroArtwork(
    backdropUrl: String?,
    posterUrl: String?,
    contentDescription: String,
    isWideViewport: Boolean,
    alignmentBiasX: Float = 0f,
    alignmentBiasY: Float = if (isWideViewport) -0.74f else -0.78f,
    modifier: Modifier = Modifier,
    mediaId: String? = null,
    extractAmbientColor: Boolean = false,
    onAmbientColor: ((Color) -> Unit)? = null,
    onBackdropLoadError: ((String?) -> Unit)? = null,
) {
    val context = LocalContext.current
    // Strict landscape-first chain:
    // 1) Addon's real widescreen backdrop (upgraded, then /w1280/ if /original/, then raw e.g. /medium/ 191KB!)
    // 2) `posterUrl` STRICTLY as the last resort when NO real widescreen backdrop exists.
    val candidates = remember(backdropUrl, posterUrl, mediaId) {
        buildList {
            val cleanBg = backdropUrl?.trim()?.takeIf { it.isNotEmpty() }
            if (cleanBg != null && ArtworkPolicy.hasRealBackdrop(cleanBg, posterUrl)) {
                if (ArtworkPolicy.isMetahubMediumBackdrop(cleanBg)) {
                    // Metahub /background/medium/ is already 1280x720–1920x1080; skip 3–10x heavier 4K /large/ on cold start.
                    add(cleanBg to false)
                } else {
                    val upgraded = ImageUrlUpgrader.upgrade(
                        cleanBg,
                        preferHighResBackdrop = true,
                        preferOriginalBackdrop = true,
                    )
                    if (!upgraded.isNullOrBlank()) add(upgraded to false)
                    if (upgraded != null && "image.tmdb.org/t/p/original/" in upgraded.lowercase()) {
                        val w1280 = upgraded.replace("/original/", "/w1280/", ignoreCase = true)
                        if (none { it.first == w1280 }) add(w1280 to false)
                    }
                    if (none { it.first == cleanBg }) add(cleanBg to false)
                }
            }
            val cleanPoster = posterUrl?.trim()?.takeIf { it.isNotEmpty() }
            if (cleanPoster != null) {
                val upgradedPoster = ImageUrlUpgrader.upgrade(
                    cleanPoster,
                    preferHighResBackdrop = false,
                    preferOriginalBackdrop = false,
                ) ?: cleanPoster
                if (none { it.first == upgradedPoster }) add(upgradedPoster to true)
                if (upgradedPoster != cleanPoster && none { it.first == cleanPoster }) {
                    add(cleanPoster to true)
                }
            }
        }
    }
    var candidateIdx by remember(candidates) { mutableIntStateOf(0) }
    val activeCandidate = candidates.getOrNull(candidateIdx)
    val resolvedUrl = activeCandidate?.first
    var loadedIsPortrait by remember(resolvedUrl, activeCandidate?.second) {
        mutableStateOf(activeCandidate?.second ?: false)
    }
    val decodeW = if (isWideViewport) 2048 else 1920
    val decodeH = if (isWideViewport) 1152 else 1080
    val needsSoftwareBitmap = extractAmbientColor && onAmbientColor != null
    val request = remember(resolvedUrl, decodeW, decodeH, needsSoftwareBitmap) {
        resolvedUrl?.let {
            ImageRequest.Builder(context)
                .data(it)
                .size(decodeW, decodeH)
                .scale(Scale.FILL)
                .precision(Precision.INEXACT)
                .apply {
                    if (needsSoftwareBitmap) allowHardware(false)
                }
                .build()
        }
    }
    val effectiveBiasX = if (loadedIsPortrait) 0f else alignmentBiasX
    val effectiveBiasY = if (loadedIsPortrait) -1.0f else alignmentBiasY

    Box(
        modifier = modifier.background(MythosColors.Void),
    ) {
        if (request != null) {
            AsyncImage(
                model = request,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                alignment = BiasAlignment(effectiveBiasX, effectiveBiasY),
                onSuccess = { state ->
                    val im = state.result.image
                    if (im.width > 0 && im.height > 0) {
                        val isPortrait = im.height > im.width
                        // If a supposed "backdrop" URL actually returned a portrait poster image,
                        // skip to the next real widescreen backdrop candidate if one exists!
                        val hasLaterBackdrop = (candidateIdx + 1 until candidates.size).any { !candidates[it].second }
                        if (isPortrait && activeCandidate?.second == false && hasLaterBackdrop) {
                            candidateIdx += 1
                        } else {
                            loadedIsPortrait = isPortrait
                            if (!isPortrait && activeCandidate?.second == false) {
                                onBackdropLoadError?.invoke(null)
                            }
                            if (needsSoftwareBitmap) {
                                val bmp = (im as? BitmapImage)?.bitmap
                                extractAmbientArtworkColor(bmp)?.let { color ->
                                    onAmbientColor?.invoke(color)
                                }
                            }
                        }
                    }
                },
                onError = { err ->
                    val failedMsg = "${err.result.throwable.javaClass.simpleName}: ${err.result.throwable.message ?: "failed"}"
                    if (activeCandidate?.second == false) {
                        Log.w("MythosImg", "Backdrop candidate failed ($resolvedUrl): $failedMsg")
                    }
                    val hasLaterBackdrop = (candidateIdx + 1 until candidates.size).any { !candidates[it].second }
                    if (activeCandidate?.second == false && !hasLaterBackdrop) {
                        onBackdropLoadError?.invoke(failedMsg)
                    }
                    if (candidateIdx < candidates.lastIndex) {
                        candidateIdx += 1
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/**
 * Full-bleed `16:9` artwork tile for Continue Watching & Episode stills.
 * Anchors real landscape stills near the top (`-0.92f`) and portrait poster fallbacks
 * at exact top (`-1.0f`) so heads/titles are never sliced off.
 */
@Composable
fun PortraitSafeLandscapeArtwork(
    landscapeUrl: String?,
    fallbackPosterUrl: String?,
    contentDescription: String,
    modifier: Modifier = Modifier,
    fallbackBackdropUrl: String? = null,
    decodeWidthPx: Int = 960,
    decodeHeightPx: Int = 540,
) {
    val context = LocalContext.current
    val candidates = remember(landscapeUrl, fallbackBackdropUrl, fallbackPosterUrl) {
        val list = mutableListOf<Pair<String, Boolean>>()
        fun addUnique(url: String, isPoster: Boolean) {
            if (list.none { it.first == url }) list.add(url to isPoster)
        }
        fun addLandscapeCandidate(raw: String?) {
            val clean = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return
            if (!ArtworkPolicy.hasRealBackdrop(clean, fallbackPosterUrl)) return
            if (ArtworkPolicy.isMetahubMediumBackdrop(clean)) {
                // Metahub /medium/ is already 1280x720–1920x1080; skip 3–10x heavier 4K /large/ on 16:9 tiles.
                addUnique(clean, false)
                return
            }
            val upgraded = ImageUrlUpgrader.upgrade(
                clean,
                preferHighResBackdrop = true,
                preferOriginalBackdrop = false,
            )
            if (!upgraded.isNullOrBlank()) addUnique(upgraded, false)
            if (upgraded != null && "image.tmdb.org/t/p/original/" in upgraded.lowercase()) {
                val w1280 = upgraded.replace("/original/", "/w1280/", ignoreCase = true)
                addUnique(w1280, false)
            }
            addUnique(clean, false)
        }
        addLandscapeCandidate(landscapeUrl)
        addLandscapeCandidate(fallbackBackdropUrl)
        val cleanPoster = fallbackPosterUrl?.trim()?.takeIf { it.isNotEmpty() }
        if (cleanPoster != null) {
            val upgradedPoster = ImageUrlUpgrader.upgrade(cleanPoster, preferHighResBackdrop = false) ?: cleanPoster
            addUnique(upgradedPoster, true)
            if (upgradedPoster != cleanPoster) addUnique(cleanPoster, true)
        }
        val rawPrimary = landscapeUrl?.trim()?.takeIf { it.isNotEmpty() }
        if (rawPrimary != null) addUnique(rawPrimary, true)
        list.toList()
    }
    var candidateIdx by remember(candidates) { mutableIntStateOf(0) }
    val activeCandidate = candidates.getOrNull(candidateIdx)
    val resolvedUrl = activeCandidate?.first
    var loadedIsPortrait by remember(resolvedUrl, activeCandidate?.second) {
        mutableStateOf(activeCandidate?.second ?: false)
    }
    val request = remember(resolvedUrl, decodeWidthPx, decodeHeightPx) {
        resolvedUrl?.let {
            ImageRequest.Builder(context)
                .data(it)
                .size(decodeWidthPx, decodeHeightPx)
                .scale(Scale.FILL)
                .precision(Precision.INEXACT)
                .build()
        }
    }

    Box(
        modifier = modifier.background(
            Brush.linearGradient(
                listOf(Color(0xFF191B24), Color(0xFF0D0E14)),
            ),
        ),
    ) {
        if (request != null) {
            AsyncImage(
                model = request,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                alignment = BiasAlignment(0f, if (loadedIsPortrait) -1.0f else -0.92f),
                onSuccess = { state ->
                    val im = state.result.image
                    if (im.width > 0 && im.height > 0) {
                        val isPortrait = im.height > im.width
                        val hasLaterBackdrop = (candidateIdx + 1 until candidates.size).any { !candidates[it].second }
                        if (isPortrait && activeCandidate?.second == false && hasLaterBackdrop) {
                            candidateIdx += 1
                        } else {
                            loadedIsPortrait = isPortrait
                        }
                    }
                },
                onError = {
                    if (candidateIdx < candidates.lastIndex) {
                        candidateIdx += 1
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

private fun Outline.toMythosPath(): Path = when (this) {
    is Outline.Rectangle -> Path().apply { addRect(rect) }
    is Outline.Rounded -> Path().apply { addRoundRect(roundRect) }
    is Outline.Generic -> path
}

/**
 * Draws crisp NuvioMobile-Enhanced card depth (clean 1dp vertical rim highlight + soft top 22% sheen)
 * strictly ON TOP of artwork and clipped to `shape` — no milky diagonal haze over dark posters.
 */
fun Modifier.mythosCardDepth(
    shape: Shape,
    enabled: Boolean = true,
    edge: CardDepthEdge = CardDepthEdge.SUBTLE,
    sheen: CardDepthSheen = CardDepthSheen.OFF,
    coverage: CardDepthCoverage = CardDepthCoverage.TOP,
): Modifier {
    if (!enabled) return this
    val edgeTopAlpha = when (edge) {
        CardDepthEdge.SUBTLE -> 0.22f
        CardDepthEdge.BALANCED -> 0.40f
        CardDepthEdge.BOLD -> 0.66f
    }
    val edgeStrokeDp = when (edge) {
        CardDepthEdge.SUBTLE -> 1.0f
        CardDepthEdge.BALANCED -> 1.0f
        CardDepthEdge.BOLD -> 1.25f
    }
    val covFactor = when (coverage) {
        CardDepthCoverage.TOP -> 0f
        CardDepthCoverage.HALF -> 0.38f
        CardDepthCoverage.FULL -> 0.90f
    }
    val sheenTopAlpha = when (sheen) {
        CardDepthSheen.OFF -> 0f
        CardDepthSheen.SOFT -> 0.10f
        CardDepthSheen.BRIGHT -> 0.22f
    }
    val withEdge = if (edgeTopAlpha > 0f) {
        this.border(
            width = edgeStrokeDp.dp,
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color.White.copy(alpha = edgeTopAlpha),
                    Color.White.copy(alpha = edgeTopAlpha * (0.33f + 0.67f * covFactor)),
                    Color.White.copy(alpha = edgeTopAlpha * covFactor),
                ),
            ),
            shape = shape,
        )
    } else {
        this
    }
    return if (sheenTopAlpha > 0f) {
        withEdge.drawWithCache {
            val sheenHeight = size.height * 0.22f
            if (size.width <= 0f || sheenHeight <= 0f) {
                return@drawWithCache onDrawWithContent { drawContent() }
            }
            val shapePath = shape.createOutline(size, layoutDirection, this).toMythosPath()
            val sheenBrush = Brush.verticalGradient(
                colors = listOf(
                    Color.White.copy(alpha = sheenTopAlpha),
                    Color.Transparent,
                ),
                startY = 0f,
                endY = sheenHeight,
            )
            val sheenSize = Size(size.width, sheenHeight)
            onDrawWithContent {
                drawContent()
                clipPath(shapePath) {
                    drawRect(brush = sheenBrush, size = sheenSize)
                }
            }
        }
    } else {
        withEdge
    }
}

/**
 * Netflix-clean borderless poster / landscape tile with crisp specular rim/sheen depth overlay,
 * tactile press scale animation, optional rating pill, CDN HD URL upgrade,
 * smart portrait-in-landscape framing, optional clearlogo overlay, and fallback typography.
 */
@Composable
fun MythosPosterCard(
    title: String,
    imageUrl: String?,
    landscape: Boolean,
    rating: Float = 0f,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    aspectRatioOverride: Float? = null,
    topEndOverlay: (@Composable () -> Unit)? = null,
    cornerRadiusDp: Int? = null,
    cardDepthEnabled: Boolean = true,
    cardDepthEdge: CardDepthEdge = CardDepthEdge.SUBTLE,
    cardDepthSheen: CardDepthSheen = CardDepthSheen.OFF,
    cardDepthCoverage: CardDepthCoverage = CardDepthCoverage.TOP,
    inLibraryBadge: Boolean = false,
    hideLabel: Boolean = false,
    logoUrl: String? = null,
    showLogoOverlay: Boolean = false,
) {
    val context = LocalContext.current
    val tokens = LocalMythosTokens.current
    val rawUrl = remember(imageUrl) { imageUrl?.trim()?.takeIf { it.isNotEmpty() } }
    val upgradedUrl = remember(rawUrl, landscape) {
        if (landscape && ArtworkPolicy.isMetahubMediumBackdrop(rawUrl)) {
            rawUrl
        } else {
            ImageUrlUpgrader.upgrade(rawUrl, preferHighResBackdrop = landscape)
        }
    }
    var useRawFallback by remember(rawUrl, landscape) { mutableStateOf(false) }
    var imageFailed by remember(rawUrl, landscape) { mutableStateOf(false) }
    val activeUrl = if (useRawFallback) rawUrl else upgradedUrl
    var loadedIsPortrait by remember(activeUrl, landscape) {
        mutableStateOf(landscape && ArtworkPolicy.isLikelyPosterUrl(activeUrl))
    }
    val radiusDp = (cornerRadiusDp ?: if (landscape) 10 else 9).coerceIn(0, 28)
    val shape = RoundedCornerShape(radiusDp.dp)
    val showImage = !activeUrl.isNullOrBlank() && !imageFailed
    val isSquare = aspectRatioOverride != null && aspectRatioOverride in 0.9f..1.1f
    val imageRequest = remember(activeUrl, landscape, isSquare) {
        activeUrl?.let {
            ImageRequest.Builder(context)
                .data(it)
                .size(
                    when {
                        landscape -> 1280
                        isSquare -> 1000
                        else -> 1000
                    },
                    when {
                        landscape -> 720
                        isSquare -> 1000
                        else -> 1500
                    },
                )
                .scale(Scale.FILL)
                .precision(Precision.INEXACT)
                .build()
        }
    }
    var logoFailed by remember(logoUrl) { mutableStateOf(false) }
    val cleanLogo = remember(logoUrl) { logoUrl?.trim()?.takeIf { it.isNotEmpty() } }
    val useLogoOverlay = landscape && showLogoOverlay && !cleanLogo.isNullOrBlank() && !logoFailed

    Column(modifier = modifier) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(aspectRatioOverride ?: if (landscape) 16f / 9f else 2f / 3f)
                .netflixPress(onClick = onClick)
                .clip(shape)
                .background(
                    Brush.linearGradient(
                        listOf(Color(0xFF1D1D27), Color(0xFF0C0C11)),
                    ),
                )
                .mythosCardDepth(
                    shape = shape,
                    enabled = cardDepthEnabled,
                    edge = cardDepthEdge,
                    sheen = cardDepthSheen,
                    coverage = cardDepthCoverage,
                ),
        ) {
            if (showImage && imageRequest != null) {
                AsyncImage(
                    model = imageRequest,
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    alignment = BiasAlignment(
                        0f,
                        when {
                            landscape && loadedIsPortrait -> -1.0f
                            landscape -> -0.92f
                            else -> -0.75f
                        },
                    ),
                    onSuccess = { state ->
                        if (landscape) {
                            val im = state.result.image
                            if (im.width > 0 && im.height > 0) {
                                loadedIsPortrait = im.height > im.width
                            }
                        }
                    },
                    onError = {
                        if (!useRawFallback && rawUrl != null && rawUrl != upgradedUrl) {
                            useRawFallback = true
                        } else {
                            imageFailed = true
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = MythosColors.TextSecondary,
                        textAlign = TextAlign.Center,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            // Landscape mode shows clearlogo overlay ONLY when the user enabled it and a clearlogo exists.
            // Never stamp text titles on top of clean landscape poster artwork.
            if (landscape && showImage && useLogoOverlay) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(64.dp)
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(
                                0f to Color.Transparent,
                                0.55f to Color.Black.copy(alpha = 0.28f),
                                1f to Color.Black.copy(alpha = 0.64f),
                            ),
                        ),
                )
                val upgradedCardLogo = remember(cleanLogo) { ImageUrlUpgrader.upgradeLogo(cleanLogo) }
                val logoReq = remember(upgradedCardLogo) {
                    upgradedCardLogo?.let {
                        ImageRequest.Builder(context).data(it).size(512, 192).precision(Precision.INEXACT).build()
                    }
                }
                AsyncImage(
                    model = logoReq,
                    contentDescription = title,
                    contentScale = ContentScale.Fit,
                    alignment = Alignment.BottomStart,
                    onError = { logoFailed = true },
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth(0.68f)
                        .height(34.dp)
                        .padding(start = 10.dp, bottom = 8.dp),
                )
            }

            if (inLibraryBadge) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                        .size(22.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color.Black.copy(alpha = 0.74f))
                        .border(0.6.dp, tokens.accent.copy(alpha = 0.75f), RoundedCornerShape(6.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Bookmark,
                        contentDescription = "In Library",
                        tint = tokens.accent,
                        modifier = Modifier.size(13.dp),
                    )
                }
            }

            if (topEndOverlay != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp),
                ) {
                    topEndOverlay()
                }
            }
        }

        // The show / film name under the artwork. This is the label the "names under posters"
        // switches control: the global one in Settings → Posters, and the per-catalog one in
        // Settings → Catalogs. One line, so a rail's rhythm never shifts between cards.
        if (!hideLabel && title.isNotBlank()) {
            Text(
                text = title,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium,
                color = MythosColors.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp, start = 2.dp, end = 2.dp),
            )
        }
    }
}
