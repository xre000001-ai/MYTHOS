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
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.alpha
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
import app.mythos.core.designsystem.surface.platformArtworkBlur
import app.mythos.core.designsystem.surface.rememberFrostedBackdrop
import app.mythos.core.designsystem.theme.LocalMythosLayout
import app.mythos.core.designsystem.theme.LocalMythosTokens
import app.mythos.core.designsystem.theme.MythosColors
import app.mythos.core.model.ArtworkPolicy
import coil3.compose.AsyncImage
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
    val upgradedLogo = remember(rawLogo) { ImageUrlUpgrader.upgrade(rawLogo) }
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
                onError = {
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
 * - Real widescreen backdrops: crisp edge-to-edge `ContentScale.Crop` anchored toward the top.
 * - Missing backdrop (genuinely only a portrait `2:3` poster exists across all addons):
 *   renders a **luminous frosted blurred ambient canvas** filling 100% of the wide frame
 *   with the crisp uncropped poster framed cleanly — zero sliced heads, zero fake stretched backdrop!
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
    val candidates = remember(backdropUrl, posterUrl, mediaId) {
        buildList {
            // Pure Stremio/Nuvio router: use the exact `background` URL from the addon first.
            // Never rewrite CDN URLs and never crop `posterUrl` as a widescreen backdrop!
            val cleanBg = backdropUrl?.trim()?.takeIf { it.isNotEmpty() }
            if (cleanBg != null && ArtworkPolicy.hasRealBackdrop(cleanBg, posterUrl)) {
                add(cleanBg to false)
            }
            // If the addon genuinely provided NO `background`, display the crisp uncropped poster
            // centered on a clean obsidian canvas (never cropped full-bleed across the hero!).
            val cleanPoster = posterUrl?.trim()?.takeIf { it.isNotEmpty() }
            if (isEmpty() && cleanPoster != null) {
                add(cleanPoster to true)
            }
        }
    }
    var candidateIdx by remember(candidates) { mutableIntStateOf(0) }
    val activeCandidate = candidates.getOrNull(candidateIdx)
    val resolvedUrl = activeCandidate?.first
    var loadedIsPortrait by remember(resolvedUrl, activeCandidate?.second) {
        mutableStateOf(activeCandidate?.second ?: false)
    }
    val request = remember(resolvedUrl) {
        resolvedUrl?.let {
            ImageRequest.Builder(context)
                .data(it)
                .size(1920, 1080)
                .precision(Precision.INEXACT)
                .build()
        }
    }
    val ambientBlur = rememberFrostedBackdrop(
        imageUrl = resolvedUrl,
        enabled = loadedIsPortrait,
        passes = 4,
    )

    Box(
        modifier = modifier.background(MythosColors.Void),
    ) {
        if (request != null) {
            if (loadedIsPortrait) {
                // Atmospheric blurred ambient wash behind uncropped portrait poster (never stretched/sliced!)
                if (ambientBlur != null) {
                    Image(
                        bitmap = ambientBlur,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize().alpha(0.72f),
                    )
                } else {
                    AsyncImage(
                        model = request,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .platformArtworkBlur(30.dp)
                            .alpha(0.55f),
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0f to Color(0xFF0A0F1A).copy(alpha = 0.25f),
                                1f to MythosColors.Void.copy(alpha = 0.88f),
                            ),
                        ),
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(
                            top = if (isWideViewport) 52.dp else 72.dp,
                            bottom = if (isWideViewport) 44.dp else 110.dp,
                            start = if (isWideViewport) 0.dp else 28.dp,
                            end = if (isWideViewport) 72.dp else 28.dp,
                        ),
                    contentAlignment = if (isWideViewport) Alignment.CenterEnd else Alignment.TopCenter,
                ) {
                    val frameShape = RoundedCornerShape(16.dp)
                    AsyncImage(
                        model = request,
                        contentDescription = contentDescription,
                        contentScale = ContentScale.Fit,
                        onError = {
                            if (candidateIdx < candidates.lastIndex) {
                                candidateIdx += 1
                            }
                        },
                        modifier = Modifier
                            .fillMaxHeight()
                            .aspectRatio(2f / 3f)
                            .shadow(22.dp, frameShape, ambientColor = Color.Black, clip = false)
                            .clip(frameShape)
                            .border(
                                0.9.dp,
                                Brush.linearGradient(
                                    listOf(Color.White.copy(alpha = 0.45f), Color.White.copy(alpha = 0.12f)),
                                ),
                                frameShape,
                            ),
                    )
                }
            } else {
                AsyncImage(
                    model = request,
                    contentDescription = contentDescription,
                    contentScale = ContentScale.Crop,
                    alignment = BiasAlignment(alignmentBiasX, alignmentBiasY),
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
}

/**
 * Full-bleed `16:9` artwork tile for Continue Watching & Episode stills.
 * - Real widescreen still/backdrop: razor-sharp `ContentScale.Crop`.
 * - Missing real landscape artwork (portrait fallback only): renders blurred ambient backdrop wash
 *   behind the uncropped centered poster so actors' faces are never sliced off.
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
            addUnique(clean, false)
        }
        // Pure Stremio/Nuvio router: display exact addon landscape URL verbatim — zero rewriting!
        addLandscapeCandidate(landscapeUrl)
        addLandscapeCandidate(fallbackBackdropUrl)
        val cleanPoster = fallbackPosterUrl?.trim()?.takeIf { it.isNotEmpty() }
        if (list.isEmpty() && cleanPoster != null) {
            addUnique(cleanPoster, true)
        }
        list.toList()
    }
    var candidateIdx by remember(candidates) { mutableIntStateOf(0) }
    val activeCandidate = candidates.getOrNull(candidateIdx)
    val resolvedUrl = activeCandidate?.first
    var loadedIsPortrait by remember(resolvedUrl, activeCandidate?.second) {
        mutableStateOf(activeCandidate?.second ?: false)
    }
    val request = remember(resolvedUrl) {
        resolvedUrl?.let {
            ImageRequest.Builder(context)
                .data(it)
                .size(1280, 720)
                .precision(Precision.INEXACT)
                .build()
        }
    }
    val ambientBlur = rememberFrostedBackdrop(
        imageUrl = resolvedUrl,
        enabled = loadedIsPortrait,
        passes = 3,
    )

    Box(
        modifier = modifier.background(
            Brush.linearGradient(
                listOf(Color(0xFF151C28), Color(0xFF0A0E16)),
            ),
        ),
    ) {
        if (request != null) {
            if (loadedIsPortrait) {
                if (ambientBlur != null) {
                    Image(
                        bitmap = ambientBlur,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize().alpha(0.68f),
                    )
                } else {
                    AsyncImage(
                        model = request,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize().platformArtworkBlur(22.dp).alpha(0.50f),
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xFF070C16).copy(alpha = 0.34f)),
                )
                AsyncImage(
                    model = request,
                    contentDescription = contentDescription,
                    contentScale = ContentScale.Fit,
                    onError = {
                        if (candidateIdx < candidates.lastIndex) {
                            candidateIdx += 1
                        }
                    },
                    modifier = Modifier
                        .fillMaxHeight()
                        .padding(vertical = 4.dp)
                        .align(Alignment.Center)
                        .clip(RoundedCornerShape(6.dp)),
                )
            } else {
                AsyncImage(
                    model = request,
                    contentDescription = contentDescription,
                    contentScale = ContentScale.Crop,
                    alignment = BiasAlignment(0f, -0.88f),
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
        ImageUrlUpgrader.upgrade(rawUrl, preferHighResBackdrop = landscape)
    }
    var useRawFallback by remember(rawUrl, landscape) { mutableStateOf(false) }
    var imageFailed by remember(rawUrl, landscape) { mutableStateOf(false) }
    val activeUrl = if (useRawFallback) rawUrl else upgradedUrl
    var loadedIsPortrait by remember(activeUrl, landscape) {
        mutableStateOf(landscape && ArtworkPolicy.isLikelyPosterUrl(activeUrl))
    }
    val shape = RoundedCornerShape(if (landscape) 10.dp else 9.dp)
    val showImage = !activeUrl.isNullOrBlank() && !imageFailed
    val isSquare = aspectRatioOverride != null && aspectRatioOverride in 0.9f..1.1f
    val imageRequest = remember(activeUrl, landscape, isSquare) {
        activeUrl?.let {
            ImageRequest.Builder(context)
                .data(it)
                .size(
                    when {
                        landscape -> 1280
                        isSquare -> 800
                        else -> 800
                    },
                    when {
                        landscape -> 720
                        isSquare -> 800
                        else -> 1200
                    },
                )
                .precision(Precision.INEXACT)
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
            if (landscape && loadedIsPortrait) {
                AsyncImage(
                    model = imageRequest,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().platformArtworkBlur(20.dp).alpha(0.55f),
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xFF080D18).copy(alpha = 0.36f)),
                )
                AsyncImage(
                    model = imageRequest,
                    contentDescription = title,
                    contentScale = ContentScale.Fit,
                    onError = {
                        if (!useRawFallback && rawUrl != null && rawUrl != upgradedUrl) {
                            useRawFallback = true
                        } else {
                            imageFailed = true
                        }
                    },
                    modifier = Modifier
                        .fillMaxHeight()
                        .padding(vertical = 4.dp)
                        .align(Alignment.Center)
                        .clip(RoundedCornerShape(5.dp)),
                )
            } else {
                AsyncImage(
                    model = imageRequest,
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    alignment = BiasAlignment(
                        0f,
                        when {
                            landscape -> -0.88f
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
