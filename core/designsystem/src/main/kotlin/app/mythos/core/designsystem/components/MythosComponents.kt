package app.mythos.core.designsystem.components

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
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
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
import coil3.compose.AsyncImage
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.size.Precision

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
    val accent = LocalMythosTokens.current.accent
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
                    .background(MythosColors.Mist)
                    .border(0.75.dp, MythosColors.HairlineSubtle, shape)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                leadingIcon?.invoke()
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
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
        colors = listOf(
            Color(0xFF0E0E13),
            Color(0xFF1D1D26),
            Color(0xFF0E0E13),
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
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MythosColors.Abyss)
            .border(0.75.dp, MythosColors.HairlineSubtle, RoundedCornerShape(16.dp))
            .padding(horizontal = 16.dp, vertical = 4.dp),
    ) {
        content()
    }
}

internal val PERMANENT_IMAGE_HTTP_REGEX = Regex("""^HTTP\s+(400|401|403|404|410)\b""", RegexOption.IGNORE_CASE)
private val LANDSCAPE_UI_RETRY_DELAYS_MS = longArrayOf(1_200L, 3_000L)
private val CARD_UI_RETRY_DELAYS_MS = longArrayOf(1_200L, 2_800L)
private val LOGO_UI_RETRY_DELAYS_MS = longArrayOf(1_000L, 2_500L)
private const val FALLBACK_UI_RETRY_DELAY_MS = 1_200L
private const val ARTWORK_AUTO_RECOVERY_DELAY_MS = 8_000L
private const val MAX_HERO_AUTO_RECOVERY_CYCLES = 1
private const val MAX_CARD_AUTO_RECOVERY_CYCLES = 1

internal fun isPermanentImageHttpError(throwable: Throwable?): Boolean {
    val msg = throwable?.message?.trim() ?: return false
    return PERMANENT_IMAGE_HTTP_REGEX.containsMatchIn(msg)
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
    val rawLogo = remember(logoUrl) { logoUrl?.trim()?.takeIf { it.isNotEmpty() } }
    val upgradedLogo = remember(rawLogo) { ImageUrlUpgrader.upgrade(rawLogo) }
    var logoFailed by remember(rawLogo) { mutableStateOf(false) }
    var sawTransientLogoError by remember(rawLogo) { mutableStateOf(false) }
    var logoRecoveryCycle by remember(rawLogo) { mutableIntStateOf(0) }
    var useRawFallback by remember(rawLogo) { mutableStateOf(false) }
    val effectiveLogo = if (useRawFallback) rawLogo else upgradedLogo
    var lastLoadedLogoKey by remember(rawLogo) { mutableStateOf<String?>(null) }
    var retryAttempt by remember(effectiveLogo, logoRecoveryCycle) { mutableIntStateOf(0) }
    var pendingRetry by remember(effectiveLogo, logoRecoveryCycle) { mutableStateOf(false) }
    LaunchedEffect(pendingRetry, effectiveLogo, retryAttempt, logoRecoveryCycle) {
        if (pendingRetry) {
            delay(LOGO_UI_RETRY_DELAYS_MS.getOrElse(retryAttempt) { LOGO_UI_RETRY_DELAYS_MS.last() })
            pendingRetry = false
            retryAttempt += 1
        }
    }
    LaunchedEffect(logoFailed, sawTransientLogoError, rawLogo, logoRecoveryCycle) {
        if (logoFailed && sawTransientLogoError && logoRecoveryCycle < MAX_HERO_AUTO_RECOVERY_CYCLES) {
            delay(ARTWORK_AUTO_RECOVERY_DELAY_MS)
            logoRecoveryCycle += 1
            useRawFallback = false
            sawTransientLogoError = false
            logoFailed = false
        }
    }
    val showLogo = !effectiveLogo.isNullOrBlank() && !logoFailed
    val logoMemoryKey = effectiveLogo?.let { "logo:$it" }
    val logoFallbacks = remember(effectiveLogo, rawLogo) {
        MythosImageExtras.encodeFallbacks(listOfNotNull(rawLogo), excludeUrl = effectiveLogo)
    }
    val logoRequest = remember(effectiveLogo, logoMemoryKey, lastLoadedLogoKey, logoFallbacks, retryAttempt, logoRecoveryCycle) {
        effectiveLogo?.let {
            ImageRequest.Builder(context)
                .data(it)
                .memoryCacheKey(logoMemoryKey)
                .placeholderMemoryCacheKey(lastLoadedLogoKey)
                .memoryCachePolicy(CachePolicy.ENABLED)
                .diskCachePolicy(CachePolicy.ENABLED)
                .size(1280, 512)
                .precision(Precision.INEXACT)
                .apply {
                    if (logoFallbacks != null) {
                        memoryCacheKeyExtra(MythosImageExtras.FALLBACK_URLS_KEY, logoFallbacks)
                    }
                    extras[MythosImageExtras.retryAttemptKey] = retryAttempt + logoRecoveryCycle * 10
                }
                .build()
        }
    }

    Box(modifier = modifier, contentAlignment = alignment) {
        if (showLogo) {
            key(rawLogo) {
                AsyncImage(
                    model = logoRequest,
                    contentDescription = title,
                    contentScale = ContentScale.Fit,
                    alignment = alignment,
                    onSuccess = {
                        lastLoadedLogoKey = logoMemoryKey
                        sawTransientLogoError = false
                    },
                    onError = { state ->
                        val perm = isPermanentImageHttpError(state.result.throwable)
                        if (!perm) sawTransientLogoError = true
                        if (!perm && retryAttempt < LOGO_UI_RETRY_DELAYS_MS.size && !pendingRetry) {
                            pendingRetry = true
                        } else if (!useRawFallback && rawLogo != null && rawLogo != upgradedLogo) {
                            useRawFallback = true
                        } else {
                            logoFailed = true
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(maxLogoHeight),
                )
            }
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
    val candidatesKey = remember(candidates) { candidates.joinToString("|") { "${it.first}:${it.second}" } }
    var candidateIdx by remember(candidatesKey) { mutableIntStateOf(0) }
    var recoveryCycle by remember(candidatesKey) { mutableIntStateOf(0) }
    var exhaustedTransient by remember(candidatesKey) { mutableStateOf(false) }
    var sawTransientError by remember(candidatesKey, recoveryCycle) { mutableStateOf(false) }
    var lastLoadedKey by remember(mediaId ?: candidatesKey) { mutableStateOf<String?>(null) }
    var backdropRetryAttempt by remember(candidatesKey, candidateIdx, recoveryCycle) { mutableIntStateOf(0) }
    var pendingBackdropRetry by remember(candidatesKey, candidateIdx, recoveryCycle) { mutableStateOf(false) }
    val activeCandidate = candidates.getOrNull(candidateIdx)
    val resolvedUrl = activeCandidate?.first
    val isPosterCandidate = activeCandidate?.second == true
    val maxRetriesForCandidate = if (isPosterCandidate) 2 else LANDSCAPE_UI_RETRY_DELAYS_MS.size
    var loadedIsPortrait by remember(resolvedUrl, activeCandidate?.second) {
        mutableStateOf(activeCandidate?.second ?: false)
    }
    LaunchedEffect(pendingBackdropRetry, candidateIdx, backdropRetryAttempt, recoveryCycle) {
        if (pendingBackdropRetry) {
            val waitMs = if (isPosterCandidate) {
                FALLBACK_UI_RETRY_DELAY_MS
            } else {
                LANDSCAPE_UI_RETRY_DELAYS_MS.getOrElse(backdropRetryAttempt) { LANDSCAPE_UI_RETRY_DELAYS_MS.last() }
            }
            delay(waitMs)
            pendingBackdropRetry = false
            backdropRetryAttempt += 1
        }
    }
    LaunchedEffect(exhaustedTransient, sawTransientError, candidatesKey, recoveryCycle) {
        if (exhaustedTransient && sawTransientError && recoveryCycle < MAX_HERO_AUTO_RECOVERY_CYCLES) {
            delay(ARTWORK_AUTO_RECOVERY_DELAY_MS)
            recoveryCycle += 1
            candidateIdx = 0
            exhaustedTransient = false
            sawTransientError = false
        }
    }
    val decodeW = if (isWideViewport) 1600 else 1280
    val decodeH = if (isWideViewport) 900 else 720
    val memoryKey = resolvedUrl?.let { "hero:${decodeW}x${decodeH}:$it" }
    val request = remember(resolvedUrl, decodeW, decodeH, memoryKey, lastLoadedKey, backdropRetryAttempt, recoveryCycle) {
        resolvedUrl?.let {
            ImageRequest.Builder(context)
                .data(it)
                .memoryCacheKey(memoryKey)
                .placeholderMemoryCacheKey(lastLoadedKey)
                .memoryCachePolicy(CachePolicy.ENABLED)
                .diskCachePolicy(CachePolicy.ENABLED)
                .size(decodeW, decodeH)
                .precision(Precision.INEXACT)
                .apply {
                    extras[MythosImageExtras.retryAttemptKey] = backdropRetryAttempt + recoveryCycle * 10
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
            key(resolvedUrl) {
                AsyncImage(
                    model = request,
                    contentDescription = contentDescription,
                    contentScale = ContentScale.Crop,
                    alignment = BiasAlignment(effectiveBiasX, effectiveBiasY),
                    onSuccess = { state ->
                        exhaustedTransient = false
                        sawTransientError = false
                        val im = state.result.image
                        if (im.width > 0 && im.height > 0) {
                            val isPortrait = im.height > im.width
                            // If a supposed "backdrop" URL actually returned a portrait poster image,
                            // skip to the next real widescreen backdrop candidate if one exists!
                            val hasLaterBackdrop = (candidateIdx + 1 until candidates.size).any { !candidates[it].second }
                            if (isPortrait && activeCandidate?.second == false && hasLaterBackdrop) {
                                lastLoadedKey = memoryKey
                                candidateIdx += 1
                            } else {
                                lastLoadedKey = memoryKey
                                loadedIsPortrait = isPortrait
                            }
                        } else {
                            lastLoadedKey = memoryKey
                        }
                    },
                    onError = { state ->
                        val perm = isPermanentImageHttpError(state.result.throwable)
                        if (!perm) sawTransientError = true
                        if (!perm && backdropRetryAttempt < maxRetriesForCandidate && !pendingBackdropRetry) {
                            // Retry transient failures (e.g. Xperience 302 redirect hiccups) before moving to fallback.
                            pendingBackdropRetry = true
                        } else if (candidateIdx < candidates.lastIndex) {
                            candidateIdx += 1
                        } else if (sawTransientError) {
                            exhaustedTransient = true
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            }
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
    val candidatesKey = remember(candidates) { candidates.joinToString("|") { "${it.first}:${it.second}" } }
    var candidateIdx by remember(candidatesKey) { mutableIntStateOf(0) }
    var recoveryCycle by remember(candidatesKey) { mutableIntStateOf(0) }
    var exhaustedTransient by remember(candidatesKey) { mutableStateOf(false) }
    var sawTransientError by remember(candidatesKey, recoveryCycle) { mutableStateOf(false) }
    var lastLoadedKey by remember(candidatesKey) { mutableStateOf<String?>(null) }
    var retryAttempt by remember(candidatesKey, candidateIdx, recoveryCycle) { mutableIntStateOf(0) }
    var pendingRetry by remember(candidatesKey, candidateIdx, recoveryCycle) { mutableStateOf(false) }
    val activeCandidate = candidates.getOrNull(candidateIdx)
    val resolvedUrl = activeCandidate?.first
    val isPosterCandidate = activeCandidate?.second == true
    val maxRetriesForCandidate = if (isPosterCandidate) 2 else CARD_UI_RETRY_DELAYS_MS.size
    var loadedIsPortrait by remember(resolvedUrl, activeCandidate?.second) {
        mutableStateOf(activeCandidate?.second ?: false)
    }
    LaunchedEffect(pendingRetry, candidateIdx, retryAttempt, recoveryCycle) {
        if (pendingRetry) {
            val waitMs = if (isPosterCandidate) {
                FALLBACK_UI_RETRY_DELAY_MS
            } else {
                CARD_UI_RETRY_DELAYS_MS.getOrElse(retryAttempt) { CARD_UI_RETRY_DELAYS_MS.last() }
            }
            delay(waitMs)
            pendingRetry = false
            retryAttempt += 1
        }
    }
    LaunchedEffect(exhaustedTransient, sawTransientError, candidatesKey, recoveryCycle) {
        if (exhaustedTransient && sawTransientError && recoveryCycle < MAX_HERO_AUTO_RECOVERY_CYCLES) {
            delay(ARTWORK_AUTO_RECOVERY_DELAY_MS)
            recoveryCycle += 1
            candidateIdx = 0
            exhaustedTransient = false
            sawTransientError = false
        }
    }
    val memoryKey = resolvedUrl?.let { "land:$it" }
    val request = remember(resolvedUrl, memoryKey, lastLoadedKey, retryAttempt, recoveryCycle) {
        resolvedUrl?.let {
            ImageRequest.Builder(context)
                .data(it)
                .memoryCacheKey(memoryKey)
                .placeholderMemoryCacheKey(lastLoadedKey)
                .memoryCachePolicy(CachePolicy.ENABLED)
                .diskCachePolicy(CachePolicy.ENABLED)
                .size(1280, 720)
                .precision(Precision.INEXACT)
                .apply {
                    extras[MythosImageExtras.retryAttemptKey] = retryAttempt + recoveryCycle * 10
                }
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
            key(resolvedUrl) {
                AsyncImage(
                    model = request,
                    contentDescription = contentDescription,
                    contentScale = ContentScale.Crop,
                    alignment = BiasAlignment(0f, if (loadedIsPortrait) -1.0f else -0.92f),
                    onSuccess = { state ->
                        exhaustedTransient = false
                        sawTransientError = false
                        val im = state.result.image
                        if (im.width > 0 && im.height > 0) {
                            val isPortrait = im.height > im.width
                            val hasLaterBackdrop = (candidateIdx + 1 until candidates.size).any { !candidates[it].second }
                            if (isPortrait && activeCandidate?.second == false && hasLaterBackdrop) {
                                lastLoadedKey = memoryKey
                                candidateIdx += 1
                            } else {
                                lastLoadedKey = memoryKey
                                loadedIsPortrait = isPortrait
                            }
                        } else {
                            lastLoadedKey = memoryKey
                        }
                    },
                    onError = { state ->
                        val perm = isPermanentImageHttpError(state.result.throwable)
                        if (!perm) sawTransientError = true
                        if (!perm && retryAttempt < maxRetriesForCandidate && !pendingRetry) {
                            pendingRetry = true
                        } else if (candidateIdx < candidates.lastIndex) {
                            candidateIdx += 1
                        } else if (sawTransientError) {
                            exhaustedTransient = true
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}

/**
 * Netflix-clean borderless poster / landscape tile with crisp 0.75dp specular rim,
 * tactile press scale animation, optional rating pill, CDN HD URL upgrade,
 * smart portrait-in-landscape framing, and elegant fallback typography.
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
) {
    val context = LocalContext.current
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
    var sawTransientError by remember(rawUrl, landscape) { mutableStateOf(false) }
    var recoveryCycle by remember(rawUrl, landscape) { mutableIntStateOf(0) }
    var lastLoadedCardKey by remember(rawUrl, landscape) { mutableStateOf<String?>(null) }
    val activeUrl = if (useRawFallback) rawUrl else upgradedUrl
    val hasRawFallback = !useRawFallback && rawUrl != null && rawUrl != upgradedUrl
    val maxCardRetries = if (hasRawFallback) 1 else CARD_UI_RETRY_DELAYS_MS.size
    var retryAttempt by remember(activeUrl, recoveryCycle) { mutableIntStateOf(0) }
    var pendingRetry by remember(activeUrl, recoveryCycle) { mutableStateOf(false) }
    LaunchedEffect(pendingRetry, activeUrl, retryAttempt, recoveryCycle) {
        if (pendingRetry) {
            delay(CARD_UI_RETRY_DELAYS_MS.getOrElse(retryAttempt) { CARD_UI_RETRY_DELAYS_MS.last() })
            pendingRetry = false
            retryAttempt += 1
        }
    }
    LaunchedEffect(imageFailed, sawTransientError, rawUrl, landscape, recoveryCycle) {
        if (imageFailed && sawTransientError && recoveryCycle < MAX_CARD_AUTO_RECOVERY_CYCLES) {
            delay(ARTWORK_AUTO_RECOVERY_DELAY_MS)
            recoveryCycle += 1
            useRawFallback = false
            sawTransientError = false
            imageFailed = false
        }
    }
    var loadedIsPortrait by remember(activeUrl, landscape) {
        mutableStateOf(landscape && ArtworkPolicy.isLikelyPosterUrl(activeUrl))
    }
    val shape = RoundedCornerShape(if (landscape) 10.dp else 9.dp)
    val showImage = !activeUrl.isNullOrBlank() && !imageFailed
    val isSquare = aspectRatioOverride != null && aspectRatioOverride in 0.9f..1.1f
    val cardMemoryKey = activeUrl?.let { "card:${if (landscape) "l" else if (isSquare) "s" else "p"}:$it" }
    val cardFallbacks = remember(activeUrl, rawUrl) {
        MythosImageExtras.encodeFallbacks(listOfNotNull(rawUrl), excludeUrl = activeUrl)
    }
    val imageRequest = remember(activeUrl, landscape, isSquare, cardMemoryKey, lastLoadedCardKey, cardFallbacks, retryAttempt, recoveryCycle) {
        activeUrl?.let {
            ImageRequest.Builder(context)
                .data(it)
                .memoryCacheKey(cardMemoryKey)
                .placeholderMemoryCacheKey(lastLoadedCardKey)
                .memoryCachePolicy(CachePolicy.ENABLED)
                .diskCachePolicy(CachePolicy.ENABLED)
                .size(
                    when {
                        landscape -> 720
                        isSquare -> 480
                        else -> 480
                    },
                    when {
                        landscape -> 405
                        isSquare -> 480
                        else -> 720
                    },
                )
                .precision(Precision.INEXACT)
                .apply {
                    if (cardFallbacks != null) {
                        memoryCacheKeyExtra(MythosImageExtras.FALLBACK_URLS_KEY, cardFallbacks)
                    }
                    extras[MythosImageExtras.retryAttemptKey] = retryAttempt + recoveryCycle * 10
                }
                .build()
        }
    }

    Box(
        modifier = modifier
            .aspectRatio(aspectRatioOverride ?: if (landscape) 16f / 9f else 2f / 3f)
            .netflixPress(onClick = onClick)
            .clip(shape)
            .background(
                Brush.linearGradient(
                    listOf(Color(0xFF1D1D27), Color(0xFF0C0C11)),
                ),
            )
            .border(
                0.75.dp,
                Brush.verticalGradient(
                    listOf(Color.White.copy(alpha = 0.16f), Color.White.copy(alpha = 0.04f)),
                ),
                shape,
            ),
    ) {
        if (showImage && imageRequest != null) {
            key(rawUrl) {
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
                        lastLoadedCardKey = cardMemoryKey
                        sawTransientError = false
                        if (landscape) {
                            val im = state.result.image
                            if (im.width > 0 && im.height > 0) {
                                loadedIsPortrait = im.height > im.width
                            }
                        }
                    },
                    onError = { state ->
                        val perm = isPermanentImageHttpError(state.result.throwable)
                        if (!perm) sawTransientError = true
                        if (!perm && retryAttempt < maxCardRetries && !pendingRetry) {
                            pendingRetry = true
                        } else if (hasRawFallback) {
                            useRawFallback = true
                        } else {
                            imageFailed = true
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            }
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

        // Landscape mode subtly shows title at bottom over a smooth dark scrim (Netflix Wide Rail style)
        if (landscape && showImage) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            0f to Color.Transparent,
                            0.55f to Color.Black.copy(alpha = 0.34f),
                            1f to Color.Black.copy(alpha = 0.76f),
                        ),
                    ),
            )
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
            )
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
}
