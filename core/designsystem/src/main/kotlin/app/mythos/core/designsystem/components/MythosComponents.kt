package app.mythos.core.designsystem.components

import android.os.Build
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.mythos.core.designsystem.theme.LocalMythosLayout
import app.mythos.core.designsystem.theme.LocalMythosTokens
import app.mythos.core.designsystem.theme.MythosColors
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.size.Precision
import coil3.size.Size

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
 * Authentic Netflix-style oversized outlined numeral for Top 10 ranked rails.
 */
@Composable
fun TopTenRankNumeral(
    rank: Int,
    fontSize: TextUnit = 88.sp,
    modifier: Modifier = Modifier,
) {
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
                color = Color.White.copy(alpha = 0.56f),
                drawStyle = Stroke(width = 4.5f, join = StrokeJoin.Round),
            ),
        )
        Text(
            text = "$rank",
            style = baseStyle.copy(color = Color(0xFF0A0A0E)),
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
    val showLogo = !logoUrl.isNullOrBlank() && !logoFailed
    val logoRequest = remember(logoUrl) {
        ImageRequest.Builder(context)
            .data(logoUrl)
            .size(Size.ORIGINAL)
            .build()
    }

    Box(modifier = modifier, contentAlignment = alignment) {
        if (showLogo) {
            AsyncImage(
                model = logoRequest,
                contentDescription = title,
                contentScale = ContentScale.Fit,
                alignment = alignment,
                onError = { logoFailed = true },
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
 * Full-resolution, aspect-ratio-safe hero artwork for Home & Details billboards.
 * - Landscape / wide viewports with a real landscape backdrop: crisp full-bleed widescreen artwork.
 * - Tall portrait Home heroes (`preferPosterInPortrait = true`): fills edge-to-edge with crisp `2:3` poster.
 * - Missing backdrop or portrait poster in a backdrop slot (Details portrait/wide, Home wide):
 *   renders an atmospheric blurred ambient backdrop + a cleanly framed floating `2:3` poster card
 *   instead of awkwardly cropping/stretching a portrait image across the header.
 */
@Composable
fun MythosHeroArtwork(
    backdropUrl: String?,
    posterUrl: String?,
    contentDescription: String,
    isWideViewport: Boolean,
    preferPosterInPortrait: Boolean = false,
    alignmentBiasX: Float = if (isWideViewport) 0.10f else 0f,
    alignmentBiasY: Float = if (isWideViewport) -0.78f else if (preferPosterInPortrait) -0.35f else -0.62f,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val supportsBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val hasDistinctBackdrop = remember(backdropUrl, posterUrl) {
        !backdropUrl.isNullOrBlank() && backdropUrl != posterUrl
    }
    val usingPosterForPortrait = !isWideViewport && preferPosterInPortrait && !posterUrl.isNullOrBlank()
    val resolvedUrl = remember(backdropUrl, posterUrl, isWideViewport, preferPosterInPortrait) {
        val raw = when {
            isWideViewport -> backdropUrl?.takeIf { it.isNotBlank() } ?: posterUrl
            preferPosterInPortrait -> posterUrl?.takeIf { it.isNotBlank() } ?: backdropUrl
            else -> backdropUrl?.takeIf { it.isNotBlank() } ?: posterUrl
        }
        ImageUrlUpgrader.upgrade(raw, preferHighResBackdrop = !usingPosterForPortrait && hasDistinctBackdrop)
    }
    var imgSize by remember(resolvedUrl) { mutableStateOf(IntSize.Zero) }
    var boxSize by remember { mutableStateOf(IntSize.Zero) }
    val request = remember(resolvedUrl) {
        resolvedUrl?.let {
            ImageRequest.Builder(context)
                .data(it)
                .size(Size.ORIGINAL)
                .precision(Precision.EXACT)
                .build()
        }
    }

    val loadedIsPortrait = imgSize.width > 0 && imgSize.height > 0 && imgSize.height > imgSize.width * 1.04f
    val isBackdropSlot = isWideViewport || !preferPosterInPortrait
    val showAmbientPosterFrame = isBackdropSlot && (
        (!hasDistinctBackdrop && !resolvedUrl.isNullOrBlank()) ||
            loadedIsPortrait ||
            (imgSize == IntSize.Zero && ImageUrlUpgrader.looksLikePosterUrl(resolvedUrl))
        )

    val landscapeMismatch = remember(imgSize, boxSize, resolvedUrl, isWideViewport) {
        if (imgSize.width > 0 && imgSize.height > 0 && boxSize.width > 0 && boxSize.height > 0) {
            ImageUrlUpgrader.shouldFitInsteadOfCrop(
                imageWidth = imgSize.width,
                imageHeight = imgSize.height,
                containerWidth = boxSize.width,
                containerHeight = boxSize.height,
                maxCropRatio = 1.95f,
            )
        } else {
            false
        }
    }
    val useFitLandscapeMismatch = !showAmbientPosterFrame && landscapeMismatch

    Box(
        modifier = modifier
            .background(MythosColors.Void)
            .onSizeChanged { boxSize = it },
    ) {
        if (request != null) {
            when {
                showAmbientPosterFrame -> {
                    // Layer 1: Atmospheric blurred backdrop derived from the poster (never harsh black or chopped crop)
                    AsyncImage(
                        model = request,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        onSuccess = { state ->
                            val im = state.result.image
                            imgSize = IntSize(im.width, im.height)
                        },
                        modifier = Modifier
                            .fillMaxSize()
                            .then(
                                if (supportsBlur) {
                                    Modifier
                                        .blur(radius = 38.dp, edgeTreatment = BlurredEdgeTreatment.Rectangle)
                                        .alpha(0.46f)
                                } else {
                                    Modifier.alpha(0.20f)
                                },
                            ),
                    )
                    // Layer 2: Soft edge-blending atmospheric darkening wash
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    0f to Color.Black.copy(alpha = 0.34f),
                                    0.45f to Color.Black.copy(alpha = 0.24f),
                                    1f to Color.Black.copy(alpha = 0.80f),
                                ),
                            ),
                    )
                    // Layer 3: Crisp un-cropped 2:3 floating poster card (right on wide billboards, centered on portrait)
                    val posterShape = RoundedCornerShape(14.dp)
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(
                                start = if (isWideViewport) 36.dp else 24.dp,
                                end = if (isWideViewport) 48.dp else 24.dp,
                                top = if (isWideViewport) 28.dp else 64.dp,
                                bottom = if (isWideViewport) 28.dp else 46.dp,
                            ),
                        contentAlignment = if (isWideViewport) Alignment.CenterEnd else Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .aspectRatio(2f / 3f, matchHeightConstraintsFirst = true)
                                .shadow(20.dp, posterShape, clip = false)
                                .clip(posterShape)
                                .background(MythosColors.Abyss)
                                .border(0.8.dp, Color.White.copy(alpha = 0.20f), posterShape),
                        ) {
                            AsyncImage(
                                model = request,
                                contentDescription = contentDescription,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                }
                useFitLandscapeMismatch -> {
                    AsyncImage(
                        model = request,
                        contentDescription = contentDescription,
                        contentScale = ContentScale.Fit,
                        alignment = if (isWideViewport) Alignment.CenterEnd else Alignment.TopCenter,
                        onSuccess = { state ->
                            val im = state.result.image
                            imgSize = IntSize(im.width, im.height)
                        },
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(
                                end = if (isWideViewport) 36.dp else 0.dp,
                                top = if (isWideViewport) 16.dp else 0.dp,
                                bottom = if (isWideViewport) 16.dp else 0.dp,
                            ),
                    )
                }
                else -> {
                    AsyncImage(
                        model = request,
                        contentDescription = contentDescription,
                        contentScale = ContentScale.Crop,
                        alignment = BiasAlignment(alignmentBiasX, alignmentBiasY),
                        onSuccess = { state ->
                            val im = state.result.image
                            imgSize = IntSize(im.width, im.height)
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
    }
}

/**
 * Aspect-ratio-safe `16:9` artwork tile for Continue Watching & Episode stills.
 * When no distinct landscape image exists (or the loaded image is portrait),
 * renders a subtle blurred ambient fill + centered un-cropped artwork instead of slicing off faces.
 */
@Composable
fun PortraitSafeLandscapeArtwork(
    landscapeUrl: String?,
    fallbackPosterUrl: String?,
    contentDescription: String,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val supportsBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val hasDistinctLandscape = !landscapeUrl.isNullOrBlank() && landscapeUrl != fallbackPosterUrl
    val resolvedUrl = remember(landscapeUrl, fallbackPosterUrl, hasDistinctLandscape) {
        val raw = landscapeUrl?.takeIf { it.isNotBlank() } ?: fallbackPosterUrl
        ImageUrlUpgrader.upgrade(raw, preferHighResBackdrop = hasDistinctLandscape)
    }
    var imgSize by remember(resolvedUrl) { mutableStateOf(IntSize.Zero) }
    val request = remember(resolvedUrl) {
        resolvedUrl?.let {
            ImageRequest.Builder(context).data(it).size(960, 540).build()
        }
    }
    val loadedIsPortrait = imgSize.width > 0 && imgSize.height > 0 && imgSize.height > imgSize.width * 1.04f
    val showFit = !hasDistinctLandscape ||
        loadedIsPortrait ||
        (imgSize == IntSize.Zero && ImageUrlUpgrader.looksLikePosterUrl(resolvedUrl))

    Box(modifier = modifier.background(MythosColors.Abyss)) {
        if (request != null) {
            if (showFit) {
                AsyncImage(
                    model = request,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    onSuccess = { state ->
                        val im = state.result.image
                        imgSize = IntSize(im.width, im.height)
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .then(
                            if (supportsBlur) {
                                Modifier
                                    .blur(radius = 22.dp, edgeTreatment = BlurredEdgeTreatment.Rectangle)
                                    .alpha(0.38f)
                            } else {
                                Modifier.alpha(0.18f)
                            },
                        ),
                )
                AsyncImage(
                    model = request,
                    contentDescription = contentDescription,
                    contentScale = ContentScale.Fit,
                    alignment = Alignment.Center,
                    modifier = Modifier.fillMaxSize().padding(vertical = 4.dp),
                )
            } else {
                AsyncImage(
                    model = request,
                    contentDescription = contentDescription,
                    contentScale = ContentScale.Crop,
                    alignment = BiasAlignment(0f, -0.55f),
                    onSuccess = { state ->
                        val im = state.result.image
                        imgSize = IntSize(im.width, im.height)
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
    topEndOverlay: (@Composable () -> Unit)? = null,
) {
    val context = LocalContext.current
    val upgradedUrl = remember(imageUrl, landscape) {
        ImageUrlUpgrader.upgrade(imageUrl, preferHighResBackdrop = landscape)
    }
    var imageFailed by remember(upgradedUrl) { mutableStateOf(false) }
    var naturalSize by remember(upgradedUrl) { mutableStateOf(IntSize.Zero) }
    val shape = RoundedCornerShape(if (landscape) 10.dp else 8.dp)
    val showImage = !upgradedUrl.isNullOrBlank() && !imageFailed
    val imageRequest = remember(upgradedUrl, landscape) {
        upgradedUrl?.let {
            ImageRequest.Builder(context)
                .data(it)
                .apply {
                    if (landscape) size(960, 540)
                }
                .build()
        }
    }
    val fitInLandscape = remember(landscape, naturalSize, upgradedUrl) {
        landscape && (
            if (naturalSize.width > 0 && naturalSize.height > 0) {
                ImageUrlUpgrader.shouldFitInsteadOfCrop(
                    imageWidth = naturalSize.width,
                    imageHeight = naturalSize.height,
                    containerWidth = 16,
                    containerHeight = 9,
                )
            } else {
                ImageUrlUpgrader.looksLikePosterUrl(upgradedUrl)
            }
        )
    }

    Box(
        modifier = modifier
            .aspectRatio(if (landscape) 16f / 9f else 2f / 3f)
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
            if (fitInLandscape) {
                AsyncImage(
                    model = imageRequest,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    onError = { imageFailed = true },
                    onSuccess = { state ->
                        val im = state.result.image
                        naturalSize = IntSize(im.width, im.height)
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .then(
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                Modifier
                                    .blur(radius = 22.dp, edgeTreatment = BlurredEdgeTreatment.Rectangle)
                                    .alpha(0.36f)
                            } else {
                                Modifier.alpha(0.16f)
                            },
                        ),
                )
                AsyncImage(
                    model = imageRequest,
                    contentDescription = title,
                    contentScale = ContentScale.Fit,
                    alignment = Alignment.Center,
                    onError = { imageFailed = true },
                    onSuccess = { state ->
                        val im = state.result.image
                        naturalSize = IntSize(im.width, im.height)
                    },
                    modifier = Modifier.fillMaxSize().padding(vertical = 4.dp),
                )
            } else {
                AsyncImage(
                    model = imageRequest,
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    alignment = BiasAlignment(0f, if (landscape) -0.58f else -0.35f),
                    onError = { imageFailed = true },
                    onSuccess = { state ->
                        val im = state.result.image
                        naturalSize = IntSize(im.width, im.height)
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
                    .height(64.dp)
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            0f to Color.Transparent,
                            0.5f to Color.Black.copy(alpha = 0.56f),
                            1f to Color.Black.copy(alpha = 0.92f),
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
