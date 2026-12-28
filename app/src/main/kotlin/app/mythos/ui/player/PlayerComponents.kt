package app.mythos.ui.player

import android.graphics.Bitmap
import androidx.core.graphics.get
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Forward30
import androidx.compose.material.icons.rounded.Forward5
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Replay30
import androidx.compose.material.icons.rounded.Replay5
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import app.mythos.core.designsystem.components.ImageUrlUpgrader
import app.mythos.core.designsystem.components.PortraitSafeLandscapeArtwork
import app.mythos.core.designsystem.theme.LocalMythosTokens
import app.mythos.core.model.ArtworkPolicy
import app.mythos.core.model.GlassUiIntensity
import app.mythos.core.model.NextEpisodeInfo
import app.mythos.core.model.PlayerBarAlignment
import app.mythos.core.model.PlayerToolbarLayout
import app.mythos.core.model.PlayerToolbarPlacement
import coil3.BitmapImage
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.size.Precision
import coil3.size.Scale
import androidx.compose.ui.platform.LocalContext
import java.util.Locale
import kotlin.math.abs

// Exact NuvioMobile-Enhanced PlayerLiquidGlass tokens
internal val PlayerGlassCapsuleShape = RoundedCornerShape(percent = 50)
internal val PlayerGlassSurfaceTint = Color.White.copy(alpha = 0.08f)
internal val PlayerGlassDarkBacking = Color(0xFF101016).copy(alpha = 0.42f)
internal val PlayerGlassRimColor = Color.White.copy(alpha = 0.22f)
internal val PlayerBaseTrackColor = Color.White.copy(alpha = 0.24f)
internal val PlayerBufferedTrackColor = Color.White.copy(alpha = 0.44f)

/**
 * The player's floating controls, in the strength chosen in Appearance → Liquid Glass Effects.
 *
 * BALANCED is byte-for-byte the shipped look (the three alphas below are the original constants).
 * DARK and VIVID move only those alphas — never the shape, the rim width or the layout — so the
 * setting can change how the glass reads without moving a single control. OFF draws no glass at
 * all, which is what "Liquid Glass Effects: off" promises.
 */
@Composable
internal fun Modifier.nuvioPlayerGlass(
    shape: Shape,
    enabled: Boolean,
    tint: Color = PlayerGlassSurfaceTint,
    rim: Boolean = true,
): Modifier {
    val level = LocalMythosTokens.current.glassIntensity
    if (!enabled || level == GlassUiIntensity.OFF) return this
    val (backingAlpha, tintAlpha, rimAlpha) = when (level) {
        GlassUiIntensity.OFF -> Triple(0f, 0f, 0f)
        GlassUiIntensity.DARK -> Triple(0.58f, 0.05f, 0.16f)
        GlassUiIntensity.BALANCED -> Triple(0.42f, 0.08f, 0.22f)
        GlassUiIntensity.VIVID -> Triple(0.30f, 0.14f, 0.30f)
    }
    val base = clip(shape)
        .background(PlayerGlassDarkBacking.copy(alpha = backingAlpha), shape)
        .background(tint.copy(alpha = tintAlpha), shape)
    return if (rim) base.border(0.75.dp, PlayerGlassRimColor.copy(alpha = rimAlpha), shape) else base
}

/**
 * Exact NuvioMobile-Enhanced OpeningOverlay.kt:
 * Full-bleed top-aligned artwork, 4-stop vertical scrim, pulsing logo/title,
 * start-up status + download speed, and top-end circular Close button.
 */
@Composable
internal fun NuvioOpeningOverlay(
    visible: Boolean,
    artworkUrl: String?,
    logoUrl: String?,
    title: String,
    statusMessage: String,
    speedLabel: String?,
    accent: Color,
    safeMarginMod: Modifier,
    onBack: () -> Unit,
    mediaId: String? = null,
    posterUrl: String? = null,
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(180)),
        exit = fadeOut(tween(260)),
        modifier = Modifier.fillMaxSize(),
    ) {
        val contentAlpha by animateFloatAsState(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 700, delayMillis = 250, easing = LinearEasing),
            label = "openingContentAlpha",
        )
        val pulse = rememberInfiniteTransition(label = "openingContentPulse")
        val contentScale by pulse.animateFloat(
            initialValue = 1f,
            targetValue = 1.04f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2000, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "openingContentScale",
        )
        var logoError by remember(logoUrl) { mutableStateOf(false) }
        var lightenLogo by remember(logoUrl) { mutableStateOf(false) }
        val cleanLogo = logoUrl?.takeIf { it.isNotBlank() }
        val context = LocalContext.current
        val backdropCandidates = remember(artworkUrl, mediaId, posterUrl) {
            buildList {
                val raw = artworkUrl?.trim()?.takeIf { it.isNotEmpty() }
                if (raw != null && ArtworkPolicy.hasRealBackdrop(raw, posterUrl)) {
                    if (ArtworkPolicy.isMetahubMediumBackdrop(raw)) {
                        add(raw to false)
                    } else {
                        val upgraded = ImageUrlUpgrader.upgrade(
                            raw,
                            preferHighResBackdrop = true,
                            preferOriginalBackdrop = false,
                        )
                        if (!upgraded.isNullOrBlank()) add(upgraded to false)
                        if (upgraded != null && "image.tmdb.org/t/p/original/" in upgraded.lowercase()) {
                            val w1280 = upgraded.replace("/original/", "/w1280/", ignoreCase = true)
                            if (none { it.first == w1280 }) add(w1280 to false)
                        }
                        if (none { it.first == raw }) add(raw to false)
                    }
                }
                val cleanPoster = posterUrl?.trim()?.takeIf { it.isNotEmpty() }
                if (cleanPoster != null) {
                    val upgradedPoster = ImageUrlUpgrader.upgrade(cleanPoster, preferHighResBackdrop = false) ?: cleanPoster
                    if (none { it.first == upgradedPoster }) add(upgradedPoster to true)
                    if (upgradedPoster != cleanPoster && none { it.first == cleanPoster }) add(cleanPoster to true)
                }
                if (raw != null && none { it.first == raw }) add(raw to true)
            }
        }
        var backdropIdx by remember(backdropCandidates) { mutableIntStateOf(0) }
        val activeBg = backdropCandidates.getOrNull(backdropIdx)
        val backdropReq = remember(activeBg?.first) {
            activeBg?.first?.let {
                ImageRequest.Builder(context)
                    .data(it)
                    .size(1920, 1080)
                    .scale(Scale.FILL)
                    .precision(Precision.INEXACT)
                    .build()
            }
        }
        val logoReq = remember(cleanLogo) {
            ImageUrlUpgrader.upgradeLogo(cleanLogo)?.let {
                ImageRequest.Builder(context).data(it).size(1024, 384).precision(Precision.INEXACT).build()
            }
        }

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
        ) {
            val logoWidth = minOf(300.dp, maxWidth - 64.dp)
            val logoHeight = minOf(150.dp, maxHeight * 0.36f)
            val titleFontSize = if (maxWidth < 600.dp) 28.sp else 38.sp

            if (backdropReq != null) {
                AsyncImage(
                    model = backdropReq,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                    alignment = Alignment.TopCenter,
                    onSuccess = { state ->
                        val im = state.result.image
                        val hasLaterBg = (backdropIdx + 1 until backdropCandidates.size).any { !backdropCandidates[it].second }
                        if (im.height > im.width && activeBg?.second == false && hasLaterBg) {
                            backdropIdx += 1
                        }
                    },
                    onError = {
                        if (backdropIdx < backdropCandidates.lastIndex) {
                            backdropIdx += 1
                        }
                    },
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colorStops = arrayOf(
                                    0f to Color.Black.copy(alpha = 0.30f),
                                    0.35f to Color.Black.copy(alpha = 0.60f),
                                    0.70f to Color.Black.copy(alpha = 0.80f),
                                    1f to Color.Black.copy(alpha = 0.92f),
                                ),
                            ),
                        ),
                )
            }

            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .then(safeMarginMod)
                    .padding(top = 16.dp, end = 18.dp)
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.38f))
                    .border(0.75.dp, PlayerGlassRimColor, CircleShape)
                    .clickable(onClick = onBack),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color.White, modifier = Modifier.size(22.dp))
            }

            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                Box(
                    modifier = Modifier.graphicsLayer {
                        alpha = contentAlpha
                        scaleX = contentScale
                        scaleY = contentScale
                    },
                    contentAlignment = Alignment.Center,
                ) {
                    if (logoReq != null && !logoError) {
                        AsyncImage(
                            model = logoReq,
                            contentDescription = title,
                            contentScale = ContentScale.Fit,
                            colorFilter = if (lightenLogo) ColorFilter.tint(Color.White, BlendMode.SrcIn) else null,
                            onSuccess = { state ->
                                lightenLogo = detectDarkBitmapLogo(state.result.image)
                            },
                            onError = { logoError = true },
                            modifier = Modifier
                                .width(logoWidth)
                                .height(logoHeight),
                        )
                    } else {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.displaySmall.copy(
                                fontSize = titleFontSize,
                                fontWeight = FontWeight.Bold,
                            ),
                            color = Color.White,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                CircularProgressIndicator(
                    color = accent,
                    strokeWidth = 3.dp,
                    modifier = Modifier.size(30.dp),
                )
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = statusMessage,
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                        color = Color.White.copy(alpha = 0.85f),
                    )
                    if (!speedLabel.isNullOrBlank()) {
                        Text(
                            text = speedLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.62f),
                        )
                    }
                }
            }
        }
    }
}

/**
 * Exact NuvioMobile-Enhanced PlayerOverlays.kt PauseMetadataOverlay:
 * Shows "You're watching", logo/title, episode/provider, overview when paused with controls hidden.
 */
@Composable
internal fun NuvioPauseMetadataOverlay(
    visible: Boolean,
    title: String,
    logoUrl: String?,
    seasonNumber: Int?,
    episodeNumber: Int?,
    episodeTitle: String?,
    overview: String,
    providerName: String,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(220)),
        exit = fadeOut(tween(180)),
        modifier = Modifier.fillMaxSize(),
    ) {
        var logoError by remember(logoUrl) { mutableStateOf(false) }
        var lightenLogo by remember(logoUrl) { mutableStateOf(false) }
        val cleanLogo = logoUrl?.takeIf { it.isNotBlank() }
        val context = LocalContext.current
        val pauseLogoReq = remember(cleanLogo) {
            ImageUrlUpgrader.upgradeLogo(cleanLogo)?.let {
                ImageRequest.Builder(context).data(it).size(1024, 384).precision(Precision.INEXACT).build()
            }
        }

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        colorStops = arrayOf(
                            0f to Color.Black.copy(alpha = 0.85f),
                            0.55f to Color.Black.copy(alpha = 0.45f),
                            1f to Color.Transparent,
                        ),
                    ),
                ),
        ) {
            val compactHeight = maxHeight < 420.dp
            val veryCompact = maxHeight < 340.dp
            val bottomPad = when {
                veryCompact -> 24.dp
                compactHeight -> 38.dp
                else -> 112.dp
            }
            val logoHeight = when {
                veryCompact -> 46.dp
                compactHeight -> 64.dp
                else -> 92.dp
            }
            val maxLinesDesc = if (compactHeight) 2 else 3
            val descWidthFrac = if (compactHeight) 0.82f else 0.62f

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .then(modifier)
                    .padding(start = 28.dp, end = 28.dp, top = 28.dp, bottom = bottomPad),
                verticalArrangement = Arrangement.Bottom,
            ) {
                Text(
                    text = "You're watching",
                    style = MaterialTheme.typography.titleMedium,
                    color = Color(0xFFB8B8B8),
                )
                Spacer(Modifier.height(if (compactHeight) 8.dp else 12.dp))
                if (pauseLogoReq != null && !logoError) {
                    AsyncImage(
                        model = pauseLogoReq,
                        contentDescription = title,
                        contentScale = ContentScale.Fit,
                        alignment = Alignment.BottomStart,
                        colorFilter = if (lightenLogo) ColorFilter.tint(Color.White, BlendMode.SrcIn) else null,
                        onSuccess = { state ->
                            lightenLogo = detectDarkBitmapLogo(state.result.image)
                        },
                        onError = { logoError = true },
                        modifier = Modifier
                            .height(logoHeight)
                            .widthIn(max = 320.dp),
                    )
                } else {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.displaySmall.copy(
                            fontSize = if (compactHeight) 28.sp else 36.sp,
                            fontWeight = FontWeight.ExtraBold,
                        ),
                        color = Color.White,
                        maxLines = if (compactHeight) 1 else 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                val subHeader = if (seasonNumber != null && episodeNumber != null) {
                    String.format(Locale.US, "S%02dE%02d", seasonNumber, episodeNumber)
                } else {
                    providerName
                }
                if (subHeader.isNotBlank()) {
                    Text(
                        text = subHeader,
                        style = MaterialTheme.typography.bodyLarge,
                        color = Color(0xFFCCCCCC),
                        modifier = Modifier.padding(top = if (compactHeight) 6.dp else 8.dp),
                    )
                }
                if (!episodeTitle.isNullOrBlank()) {
                    Text(
                        text = episodeTitle,
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
                if (overview.isNotBlank()) {
                    Text(
                        text = overview,
                        style = MaterialTheme.typography.bodyMedium.copy(lineHeight = if (compactHeight) 19.sp else 22.sp),
                        color = Color(0xFFD6D6D6),
                        maxLines = maxLinesDesc,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .padding(top = if (compactHeight) 8.dp else 12.dp)
                            .fillMaxWidth(descWidthFrac),
                    )
                }
            }
        }
    }
}

/**
 * Exact NuvioMobile-Enhanced PlayerTitleArtwork.kt:
 * Text holds its own layout space until artwork loads successfully,
 * and dark logos are inverted to crisp white for legibility over video.
 */
@Composable
internal fun NuvioTitleLogo(
    title: String,
    logoUrl: String?,
    showLogo: Boolean,
    textStyle: TextStyle,
    maxLines: Int = 1,
    maxLogoHeight: Dp = 36.dp,
    maxLogoWidth: Dp = 260.dp,
    modifier: Modifier = Modifier,
) {
    val cleanUrl = logoUrl?.takeIf { it.isNotBlank() }
    var loaded by remember(cleanUrl) { mutableStateOf(false) }
    var failed by remember(cleanUrl) { mutableStateOf(false) }
    var lighten by remember(cleanUrl) { mutableStateOf(false) }
    val context = LocalContext.current
    val titleLogoReq = remember(cleanUrl) {
        ImageUrlUpgrader.upgradeLogo(cleanUrl)?.let {
            ImageRequest.Builder(context).data(it).size(512, 192).precision(Precision.INEXACT).build()
        }
    }

    if (showLogo && titleLogoReq != null && !failed) {
        Box(
            modifier = modifier.animateContentSize(tween(200)),
            contentAlignment = Alignment.CenterStart,
        ) {
            if (!loaded) {
                Text(
                    text = title,
                    style = textStyle,
                    color = Color.White,
                    maxLines = maxLines,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            AsyncImage(
                model = titleLogoReq,
                contentDescription = title,
                contentScale = ContentScale.Fit,
                alignment = Alignment.CenterStart,
                colorFilter = if (lighten) ColorFilter.tint(Color.White, BlendMode.SrcIn) else null,
                onSuccess = { state ->
                    lighten = detectDarkBitmapLogo(state.result.image)
                    loaded = true
                },
                onError = { failed = true },
                modifier = if (loaded) {
                    Modifier
                        .height(maxLogoHeight)
                        .widthIn(max = maxLogoWidth)
                } else {
                    Modifier
                        .size(1.dp)
                        .alpha(0f)
                },
            )
        }
    } else {
        Text(
            text = title,
            style = textStyle,
            color = Color.White,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis,
            modifier = modifier,
        )
    }
}

private fun detectDarkBitmapLogo(image: coil3.Image): Boolean = runCatching {
    val bmp = (image as? BitmapImage)?.bitmap ?: return@runCatching false
    if (bmp.config == Bitmap.Config.HARDWARE || bmp.width <= 0 || bmp.height <= 0) return@runCatching false
    val total = bmp.width * bmp.height
    val step = (total / 400).coerceAtLeast(1)
    var lumSum = 0.0
    var count = 0
    var idx = 0
    while (idx < total) {
        val x = idx % bmp.width
        val y = idx / bmp.width
        val pixel = bmp[x, y]
        val a = (pixel ushr 24) and 255
        if (a >= 160) {
            val r = (pixel ushr 16) and 255
            val g = (pixel ushr 8) and 255
            val b = pixel and 255
            lumSum += (0.2126 * r + 0.7152 * g + 0.0722 * b) / 255.0
            count++
        }
        idx += step
    }
    count >= 16 && (lumSum / count) < 0.22
}.getOrDefault(false)

/**
 * Exact NuvioMobile-Enhanced PlayerControls.kt SkipStepIcon:
 * Native numbered icons for 5/10/30s, or mirrored Replay glyph with exact seconds inside.
 */
@Composable
internal fun NuvioSkipStepIcon(
    seconds: Int,
    forward: Boolean,
    size: Dp,
) {
    val numbered = when (seconds) {
        5 -> if (forward) Icons.Rounded.Forward5 else Icons.Rounded.Replay5
        10 -> if (forward) Icons.Rounded.Forward10 else Icons.Rounded.Replay10
        30 -> if (forward) Icons.Rounded.Forward30 else Icons.Rounded.Replay30
        else -> null
    }
    if (numbered != null) {
        Icon(numbered, contentDescription = null, tint = Color.White, modifier = Modifier.size(size))
        return
    }
    val density = LocalDensity.current
    Box(modifier = Modifier.size(size), contentAlignment = Alignment.Center) {
        Icon(
            imageVector = Icons.Rounded.Replay,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { if (forward) scaleX = -1f },
        )
        Text(
            text = seconds.toString(),
            color = Color.White,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = with(density) { (size * 0.28f).toSp() },
                lineHeight = with(density) { (size * 0.28f).toSp() },
                fontWeight = FontWeight.Bold,
            ),
            modifier = Modifier.offset(y = size * 0.09f),
        )
    }
}

/**
 * Exact NuvioMobile-Enhanced PlayerGestureOverlay.kt vertical capsule indicator:
 * Brightness drag on LEFT shows bar on RIGHT; Volume drag on RIGHT shows bar on LEFT.
 */
@Composable
internal fun NuvioGestureSideBar(
    visible: Boolean,
    isBrightness: Boolean,
    level: Float,
    reading: String,
    accent: Color,
    safeMarginMod: Modifier,
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(110)),
        exit = fadeOut(tween(180)),
        modifier = Modifier.fillMaxSize(),
    ) {
        val animatedLevel by animateFloatAsState(level.coerceIn(0f, 1f), tween(80), label = "nuvioGestureLevel")
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .then(safeMarginMod),
        ) {
            val trackHeight = minOf(maxHeight / 4, 108.dp)
            Column(
                modifier = Modifier
                    .align(if (isBrightness) Alignment.CenterEnd else Alignment.CenterStart)
                    .padding(horizontal = 24.dp)
                    .width(6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = reading,
                    color = Color.White,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.SemiBold,
                        shadow = Shadow(Color.Black.copy(alpha = 0.85f), blurRadius = 8f),
                    ),
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.wrapContentWidth(unbounded = true),
                )
                Spacer(Modifier.height(6.dp))
                Box(
                    modifier = Modifier
                        .width(6.dp)
                        .height(trackHeight)
                        .clip(RoundedCornerShape(3.dp))
                        .background(Color.White.copy(alpha = 0.30f)),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .fillMaxHeight(animatedLevel)
                            .clip(RoundedCornerShape(3.dp))
                            .background(accent),
                    )
                }
            }
        }
    }
}

/**
 * Exact NuvioMobile-Enhanced PlayerSidePanel.kt:
 * Slide-in frosted RIGHT side panel with dim scrim, rounded start corners, and BackHandler.
 */
@Composable
internal fun NuvioSidePanel(
    visible: Boolean,
    onDismiss: () -> Unit,
    width: Dp = 368.dp,
    avoidNotch: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    BackHandler(enabled = visible, onBack = onDismiss)

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(180)),
        exit = fadeOut(tween(150)),
        modifier = Modifier.fillMaxSize(),
    ) {
        val bgInteraction = remember { MutableInteractionSource() }
        val panelInteraction = remember { MutableInteractionSource() }

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.28f))
                .clickable(
                    interactionSource = bgInteraction,
                    indication = null,
                    onClick = onDismiss,
                ),
        ) {
            val resolvedWidth = minOf(maxWidth * 0.88f, width)
            val shape = RoundedCornerShape(topStart = 26.dp, bottomStart = 26.dp)
            Column(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .animateEnterExit(
                        enter = slideInHorizontally(tween(240)) { it },
                        exit = slideOutHorizontally(tween(180)) { it },
                    )
                    .width(resolvedWidth)
                    .fillMaxHeight()
                    .clip(shape)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color(0xF00D1017),
                                Color(0xF707090E),
                            ),
                        ),
                        shape,
                    )
                    .border(
                        0.6.dp,
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.14f),
                                Color.White.copy(alpha = 0.05f),
                            ),
                        ),
                        shape,
                    )
                    .clickable(
                        interactionSource = panelInteraction,
                        indication = null,
                        onClick = {},
                    )
                    .statusBarsPadding()
                    .then(if (avoidNotch) Modifier.displayCutoutPadding() else Modifier)
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 18.dp),
            ) {
                content()
            }
        }
    }
}

/**
 * Subtle grouped container inside Player tools side panels (Apple TV+ / Infuse style).
 */
@Composable
internal fun PanelGroupCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Color.White.copy(alpha = 0.042f))
            .border(0.5.dp, Color.White.copy(alpha = 0.075f), shape)
            .padding(horizontal = 14.dp, vertical = 13.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        content = content,
    )
}

@Composable
internal fun PanelSpecChip(
    text: String,
    accent: Color = Color.White,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall.copy(
            fontSize = 10.5.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.3.sp,
        ),
        color = accent,
        maxLines = 1,
        softWrap = false,
        modifier = modifier
            .clip(CircleShape)
            .background(accent.copy(alpha = 0.11f))
            .border(0.5.dp, accent.copy(alpha = 0.25f), CircleShape)
            .padding(horizontal = 9.dp, vertical = 4.dp),
    )
}

@Composable
internal fun PanelSectionLabel(
    text: String,
    trailing: String? = null,
    trailingColor: Color = Color.White.copy(alpha = 0.62f),
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = text.uppercase(),
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 10.5.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.9.sp,
            ),
            color = Color.White.copy(alpha = 0.44f),
            maxLines = 1,
        )
        if (!trailing.isNullOrBlank()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                if (trailingColor != Color.White.copy(alpha = 0.62f)) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(trailingColor),
                    )
                }
                Text(
                    text = trailing,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = trailingColor,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
internal fun PanelHairlineDivider(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(0.5.dp)
            .background(Color.White.copy(alpha = 0.07f)),
    )
}

@Composable
internal fun NuvioPanelHeader(
    title: String,
    subtitle: String? = null,
    onClose: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge.copy(
                    fontSize = 19.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.2).sp,
                ),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 10.dp),
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                actions()
                if (onClose != null) {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.08f))
                            .clickable(onClick = onClose),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Rounded.Close,
                            contentDescription = "Close",
                            tint = Color.White.copy(alpha = 0.84f),
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
        }
        if (!subtitle.isNullOrBlank()) {
            Spacer(Modifier.height(3.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp),
                color = Color.White.copy(alpha = 0.50f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
internal fun NuvioPanelButton(
    label: String,
    onClick: () -> Unit,
    highlighted: Boolean = false,
    accent: Color = Color.White,
    modifier: Modifier = Modifier,
) {
    val bgColor by animateColorAsState(
        targetValue = if (highlighted) Color.White else Color.White.copy(alpha = 0.065f),
        animationSpec = tween(140),
        label = "pillBg",
    )
    val fgColor by animateColorAsState(
        targetValue = if (highlighted) Color(0xFF0A0B0E) else Color.White.copy(alpha = 0.86f),
        animationSpec = tween(140),
        label = "pillFg",
    )
    val borderColor by animateColorAsState(
        targetValue = if (highlighted) Color.White else Color.White.copy(alpha = 0.09f),
        animationSpec = tween(140),
        label = "pillBorder",
    )
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(bgColor)
            .border(0.5.dp, borderColor, CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 13.dp, vertical = 8.5.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = 12.sp,
                fontWeight = if (highlighted) FontWeight.SemiBold else FontWeight.Medium,
            ),
            color = fgColor,
            maxLines = 1,
            softWrap = false,
            textAlign = TextAlign.Center,
        )
    }
}

/**
 * Exact NuvioMobile-Enhanced PlayerSpeedPopup.kt floating vertical frosted picker above anchor.
 */
@Composable
internal fun NuvioSpeedPopup(
    visible: Boolean,
    currentSpeed: Float,
    accent: Color,
    onSpeedSelected: (Float) -> Unit,
    onDismiss: () -> Unit,
) {
    if (!visible) return
    val options = remember { listOf(0.25f, 0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f) }
    val gapPx = with(LocalDensity.current) { 10.dp.roundToPx() }
    val provider = remember(gapPx) {
        object : PopupPositionProvider {
            override fun calculatePosition(
                anchorBounds: IntRect,
                windowSize: IntSize,
                layoutDirection: LayoutDirection,
                popupContentSize: IntSize,
            ): IntOffset {
                val maxX = (windowSize.width - popupContentSize.width).coerceAtLeast(0)
                val x = (anchorBounds.center.x - popupContentSize.width / 2).coerceIn(0, maxX)
                val above = anchorBounds.top - gapPx - popupContentSize.height
                val y = if (above >= 0) above else (anchorBounds.bottom + gapPx)
                return IntOffset(x, y)
            }
        }
    }
    Popup(
        popupPositionProvider = provider,
        onDismissRequest = onDismiss,
        properties = PopupProperties(focusable = true),
    ) {
        val shape = RoundedCornerShape(14.dp)
        Column(
            modifier = Modifier
                .width(80.dp)
                .clip(shape)
                .background(Color(0xFF0E0E14).copy(alpha = 0.88f), shape)
                .border(0.75.dp, PlayerGlassRimColor, shape)
                .padding(vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            options.asReversed().forEach { speed ->
                val selected = abs(currentSpeed - speed) < 0.01f
                val lbl = if (speed == speed.toInt().toFloat()) "${speed.toInt()}×" else "${speed}×"
                Text(
                    text = lbl,
                    color = if (selected) accent else Color.White,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    ),
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .padding(horizontal = 6.dp, vertical = 1.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (selected) Color.White.copy(alpha = 0.14f) else Color.Transparent)
                        .clickable { onSpeedSelected(speed) }
                        .padding(vertical = 6.dp)
                        .width(66.dp),
                )
            }
        }
    }
}

/**
 * Exact NuvioMobile-Enhanced SkipIntroButton.kt:
 * Scale+alpha enter/exit, 10s bottom timer bar when controls hidden, swipe-to-dismiss.
 */
@OptIn(ExperimentalAnimationApi::class)
@Composable
internal fun NuvioSkipIntroButton(
    visible: Boolean,
    skipKey: String,
    label: String,
    controlsVisible: Boolean,
    accent: Color,
    onSkip: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var autoHidden by remember(skipKey) { mutableStateOf(false) }
    val progress = remember(skipKey) { Animatable(0f) }

    LaunchedEffect(visible, autoHidden, controlsVisible) {
        if (visible && !autoHidden && !controlsVisible) {
            progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = ((1f - progress.value) * 10_000).toInt().coerceAtLeast(1),
                    easing = LinearEasing,
                ),
            )
            autoHidden = true
        }
    }

    val show = visible && (!autoHidden || controlsVisible)
    var dragOffsetX by remember(skipKey) { mutableFloatStateOf(0f) }
    var dragging by remember(skipKey) { mutableStateOf(false) }
    val animOffsetX by animateFloatAsState(
        targetValue = dragOffsetX,
        animationSpec = if (dragging) snap() else tween(160),
        label = "skipIntroSwipe",
    )
    val dismissThreshold = with(LocalDensity.current) { 60.dp.toPx() }
    val latestOnDismiss by rememberUpdatedState(onDismiss)
    val emphasized = show && !controlsVisible
    val containerColor by animateColorAsState(
        targetValue = if (emphasized) accent else Color(0xFF1A1A22).copy(alpha = 0.86f),
        label = "skipIntroBg",
    )
    val contentColor by animateColorAsState(
        targetValue = Color.White,
        label = "skipIntroFg",
    )

    AnimatedVisibility(
        visible = show,
        enter = scaleIn(tween(260), initialScale = 0.82f) + fadeIn(tween(260)),
        exit = scaleOut(tween(180), targetScale = 0.82f) + fadeOut(tween(180)),
        modifier = modifier,
    ) {
        val shape = RoundedCornerShape(14.dp)
        Column(
            modifier = Modifier
                .widthIn(min = 116.dp, max = 224.dp)
                .graphicsLayer {
                    translationX = animOffsetX
                    compositingStrategy = CompositingStrategy.ModulateAlpha
                }
                .clip(shape)
                .background(containerColor, shape)
                .border(0.75.dp, Color.White.copy(alpha = 0.24f), shape)
                .pointerInput(dismissThreshold) {
                    detectHorizontalDragGestures(
                        onDragStart = { dragging = true },
                        onHorizontalDrag = { change, amount ->
                            change.consume()
                            dragOffsetX += amount
                        },
                        onDragEnd = {
                            dragging = false
                            if (abs(dragOffsetX) >= dismissThreshold) latestOnDismiss() else dragOffsetX = 0f
                        },
                        onDragCancel = {
                            dragging = false
                            dragOffsetX = 0f
                        },
                    )
                }
                .clickable(onClick = onSkip),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(Icons.Rounded.SkipNext, contentDescription = null, tint = contentColor, modifier = Modifier.size(18.dp))
                Text(
                    text = label,
                    color = contentColor,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (!controlsVisible && !autoHidden) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .background(Color.White.copy(alpha = 0.18f)),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(progress.value)
                            .height(3.dp)
                            .background(Color.White.copy(alpha = 0.85f)),
                    )
                }
            }
        }
    }
}

/**
 * Exact NuvioMobile-Enhanced PlayerToolbarSidePanel.kt:
 * Live in-player toolbar layout editor: alignment + reorder + 3-state placement (Bar / More / Hide).
 */
@Composable
internal fun NuvioToolbarEditorPanel(
    visible: Boolean,
    layout: PlayerToolbarLayout,
    alignment: PlayerBarAlignment,
    accent: Color,
    avoidNotch: Boolean = true,
    onLayoutChange: (PlayerToolbarLayout) -> Unit,
    onAlignmentChange: (PlayerBarAlignment) -> Unit,
    onDismiss: () -> Unit,
) {
    NuvioSidePanel(visible = visible, onDismiss = onDismiss, width = 388.dp, avoidNotch = avoidNotch) {
        NuvioPanelHeader(
            title = "Customize Toolbar",
            actions = {
                NuvioPanelButton("Reset", onClick = {
                    onLayoutChange(PlayerToolbarLayout.Default)
                    onAlignmentChange(PlayerBarAlignment.LEFT)
                })
                NuvioPanelButton("Done", highlighted = true, accent = accent, onClick = onDismiss)
            },
        )
        PanelSectionLabel("Bar Alignment")
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.055f))
                .border(0.5.dp, Color.White.copy(alpha = 0.08f), CircleShape)
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            PlayerBarAlignment.entries.forEach { align ->
                val sel = align == alignment
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(CircleShape)
                        .background(if (sel) Color.White else Color.Transparent)
                        .clickable { onAlignmentChange(align) }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        align.label,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontSize = 12.sp,
                            fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Medium,
                        ),
                        color = if (sel) Color(0xFF0A0B0E) else Color.White.copy(alpha = 0.64f),
                    )
                }
            }
        }
        Spacer(Modifier.height(18.dp))
        PanelSectionLabel("Buttons", trailing = "Tap pill to cycle")
        Spacer(Modifier.height(8.dp))
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            verticalArrangement = Arrangement.spacedBy(0.dp),
        ) {
            itemsIndexed(layout.entries, key = { _, e -> e.button.storageId }) { idx, entry ->
                val badgeBg = when (entry.placement) {
                    PlayerToolbarPlacement.BAR -> Color.White
                    PlayerToolbarPlacement.OVERFLOW -> Color.White.copy(alpha = 0.14f)
                    PlayerToolbarPlacement.HIDDEN -> Color.White.copy(alpha = 0.05f)
                }
                val badgeText = when (entry.placement) {
                    PlayerToolbarPlacement.BAR -> Color(0xFF0A0B0E)
                    PlayerToolbarPlacement.OVERFLOW -> Color.White.copy(alpha = 0.88f)
                    PlayerToolbarPlacement.HIDDEN -> Color.White.copy(alpha = 0.40f)
                }
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 2.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            entry.button.label,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontSize = 14.5.sp,
                                fontWeight = if (entry.placement == PlayerToolbarPlacement.HIDDEN) FontWeight.Normal else FontWeight.Medium,
                            ),
                            color = if (entry.placement == PlayerToolbarPlacement.HIDDEN) Color.White.copy(alpha = 0.40f) else Color.White,
                            modifier = Modifier.weight(1f),
                        )
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(badgeBg)
                                .clickable { onLayoutChange(layout.withPlacement(entry.button, entry.placement.next())) }
                                .padding(horizontal = 12.dp, vertical = 5.dp),
                        ) {
                            Text(
                                entry.placement.label,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                ),
                                color = badgeText,
                            )
                        }
                        Icon(
                            Icons.Rounded.ArrowUpward,
                            contentDescription = "Move up",
                            tint = if (idx > 0) Color.White.copy(alpha = 0.82f) else Color.White.copy(alpha = 0.18f),
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .clickable(enabled = idx > 0) { onLayoutChange(layout.moved(idx, idx - 1)) }
                                .padding(5.dp),
                        )
                        Icon(
                            Icons.Rounded.ArrowDownward,
                            contentDescription = "Move down",
                            tint = if (idx < layout.entries.lastIndex) Color.White.copy(alpha = 0.82f) else Color.White.copy(alpha = 0.18f),
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .clickable(enabled = idx < layout.entries.lastIndex) { onLayoutChange(layout.moved(idx, idx + 1)) }
                                .padding(5.dp),
                        )
                    }
                    if (idx < layout.entries.lastIndex) {
                        PanelHairlineDivider()
                    }
                }
            }
        }
    }
}

@Composable
internal fun NuvioQualityBadge(text: String) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(Color.Black.copy(alpha = 0.28f))
            .border(0.75.dp, Color.White.copy(alpha = 0.34f), RoundedCornerShape(50))
            .padding(horizontal = 9.dp, vertical = 3.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 10.5.sp,
                fontWeight = FontWeight.SemiBold,
            ),
            color = Color.White,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Exact NuvioMobile-Enhanced PlayerTimeline.kt:
 * Thumbless capsule seekbar expanding smoothly from 6dp to 10dp on press/drag.
 */
@Composable
internal fun NuvioCapsuleSeekbar(
    positionMs: Long,
    bufferedMs: Long,
    durationMs: Long,
    isSeekable: Boolean,
    isLive: Boolean = false,
    accentColor: Color,
    onTouchChange: (Boolean) -> Unit,
    onScrubChange: (Long) -> Unit,
    onScrubFinished: (Long) -> Unit,
    onScrubCancel: () -> Unit = {},
) {
    val safeDur = durationMs.coerceAtLeast(1L)
    var dragging by remember { mutableStateOf(false) }
    var dragTargetMs by remember { mutableLongStateOf(positionMs) }
    val latestOnTouch by rememberUpdatedState(onTouchChange)
    val latestOnChange by rememberUpdatedState(onScrubChange)
    val latestOnFinish by rememberUpdatedState(onScrubFinished)
    val latestOnCancel by rememberUpdatedState(onScrubCancel)

    val playedFrac = if (isLive) 1f else if (durationMs > 0L) (positionMs.toFloat() / safeDur).coerceIn(0f, 1f) else 0f
    val bufferedFrac = if (isLive || !isSeekable) 0f else if (durationMs > 0L) (bufferedMs.toFloat() / safeDur).coerceIn(0f, 1f) else 0f
    val trackThickness by animateDpAsState(
        targetValue = if (dragging) 10.dp else 6.dp,
        animationSpec = tween(durationMillis = if (dragging) 140 else 180),
        label = "nuvioTimelineThickness",
    )

    LaunchedEffect(dragging) { latestOnTouch(dragging) }
    // A drag can end without onDragEnd/onDragCancel ever running — the bar leaves composition
    // (rotation, a sheet opening, controls hiding) in the middle of the gesture. The parent then
    // stays "touching the timeline" forever, which keeps the seekbar invisible and stops the
    // controls from auto-hiding.
    DisposableEffect(Unit) {
        onDispose { latestOnTouch(false) }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(28.dp)
            .pointerInput(isSeekable, durationMs) {
                if (!isSeekable || durationMs <= 0L) return@pointerInput
                detectTapGestures { offset ->
                    val frac = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                    val target = (frac * safeDur).toLong()
                    latestOnFinish(target)
                }
            }
            .pointerInput(isSeekable, durationMs) {
                if (!isSeekable || durationMs <= 0L) return@pointerInput
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        dragging = true
                        val frac = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                        dragTargetMs = (frac * safeDur).toLong()
                        latestOnChange(dragTargetMs)
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        val frac = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                        dragTargetMs = (frac * safeDur).toLong()
                        latestOnChange(dragTargetMs)
                    },
                    onDragEnd = {
                        dragging = false
                        latestOnFinish(dragTargetMs)
                    },
                    onDragCancel = {
                        dragging = false
                        latestOnCancel()
                    },
                )
            }
            .drawBehind {
                val th = trackThickness.toPx()
                val topY = (size.height - th) / 2f
                val r = CornerRadius(th / 2f, th / 2f)
                drawRoundRect(
                    color = PlayerBaseTrackColor,
                    topLeft = Offset(0f, topY),
                    size = Size(size.width, th),
                    cornerRadius = r,
                )
                if (bufferedFrac > 0f) {
                    drawRoundRect(
                        color = PlayerBufferedTrackColor,
                        topLeft = Offset(0f, topY),
                        size = Size(size.width * bufferedFrac, th),
                        cornerRadius = r,
                    )
                }
                if (playedFrac > 0f) {
                    drawRoundRect(
                        color = accentColor,
                        topLeft = Offset(0f, topY),
                        size = Size(size.width * playedFrac, th),
                        cornerRadius = r,
                    )
                }
            },
    )
}

@Composable
internal fun NuvioPanelTabBar(
    tabs: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(bottom = 16.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.055f))
            .border(0.5.dp, Color.White.copy(alpha = 0.08f), CircleShape)
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        tabs.forEachIndexed { idx, label ->
            val active = idx == selectedIndex
            val segBg by animateColorAsState(
                targetValue = if (active) Color.White else Color.Transparent,
                animationSpec = tween(160),
                label = "tabBg",
            )
            val segFg by animateColorAsState(
                targetValue = if (active) Color(0xFF0A0B0E) else Color.White.copy(alpha = 0.62f),
                animationSpec = tween(160),
                label = "tabFg",
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(CircleShape)
                    .background(segBg)
                    .clickable { onSelect(idx) }
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontSize = 12.sp,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                    ),
                    color = segFg,
                    maxLines = 1,
                )
            }
        }
    }
}

/**
 * NuvioMobile-Enhanced NextEpisodeCard:
 * Displays upcoming episode artwork, SxxExx label, title, optional auto-play countdown bar,
 * swipe-right to dismiss, and immediate "Play Next" action.
 */
@Composable
internal fun NuvioNextEpisodeCard(
    nextEpisode: NextEpisodeInfo?,
    visible: Boolean,
    countdownSec: Int?,
    autoPlayEnabled: Boolean,
    accent: Color,
    onPlayNext: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (nextEpisode == null) return
    val latestOnDismiss by rememberUpdatedState(onDismiss)
    var dragOffsetX by remember(nextEpisode.videoId) { mutableFloatStateOf(0f) }
    var dragging by remember(nextEpisode.videoId) { mutableStateOf(false) }
    val animOffsetX by animateFloatAsState(
        targetValue = dragOffsetX,
        animationSpec = if (dragging) snap() else tween(160),
        label = "nextEpSwipe",
    )
    val dismissThreshold = with(LocalDensity.current) { 64.dp.toPx() }

    LaunchedEffect(nextEpisode.videoId, visible) {
        if (visible) {
            dragOffsetX = 0f
            dragging = false
        }
    }

    AnimatedVisibility(
        visible = visible,
        enter = slideInHorizontally(tween(260)) { it / 2 } + fadeIn(tween(220)),
        exit = slideOutHorizontally(tween(200)) { it / 2 } + fadeOut(tween(160)),
        modifier = modifier,
    ) {
        val shape = RoundedCornerShape(16.dp)
        Column(
            modifier = Modifier
                .widthIn(min = 244.dp, max = 304.dp)
                .graphicsLayer { translationX = animOffsetX }
                .clip(shape)
                .background(Color(0xFF14141C).copy(alpha = 0.92f), shape)
                .border(0.75.dp, Color.White.copy(alpha = 0.16f), shape)
                .pointerInput(nextEpisode.videoId, dismissThreshold) {
                    detectHorizontalDragGestures(
                        onDragStart = { dragging = true },
                        onHorizontalDrag = { change, amount ->
                            change.consume()
                            dragOffsetX = (dragOffsetX + amount).coerceAtLeast(0f)
                        },
                        onDragEnd = {
                            dragging = false
                            if (dragOffsetX >= dismissThreshold) latestOnDismiss() else dragOffsetX = 0f
                        },
                        onDragCancel = {
                            dragging = false
                            dragOffsetX = 0f
                        },
                    )
                }
                .clickable(onClick = onPlayNext),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 80.dp, height = 46.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(Color.White.copy(alpha = 0.08f)),
                    contentAlignment = Alignment.Center,
                ) {
                    val stillIsReal = ArtworkPolicy.hasRealBackdrop(nextEpisode.stillUrl)
                    PortraitSafeLandscapeArtwork(
                        landscapeUrl = nextEpisode.stillUrl?.takeIf { stillIsReal },
                        fallbackBackdropUrl = null,
                        fallbackPosterUrl = nextEpisode.stillUrl?.takeIf { !stillIsReal && it.isNotBlank() },
                        contentDescription = nextEpisode.title,
                        modifier = Modifier.fillMaxSize(),
                    )
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.58f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Rounded.PlayArrow,
                            contentDescription = "Play Next",
                            tint = Color.White,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    val epTag = String.format(Locale.US, "S%02dE%02d", nextEpisode.seasonNumber, nextEpisode.episodeNumber)
                    val headerText = if (autoPlayEnabled && countdownSec != null && countdownSec > 0) {
                        "NEXT IN ${countdownSec}S · $epTag"
                    } else {
                        "UP NEXT · $epTag"
                    }
                    Text(
                        text = headerText,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                        color = accent,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = nextEpisode.title,
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold, fontSize = 13.sp),
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (!autoPlayEnabled) {
                        Text(
                            text = "Tap to play",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = Color.White.copy(alpha = 0.64f),
                            maxLines = 1,
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.10f))
                        .clickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = "Dismiss Next Episode",
                        tint = Color.White.copy(alpha = 0.80f),
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
            if (autoPlayEnabled && countdownSec != null && countdownSec > 0) {
                val frac = (1f - (countdownSec / 10f)).coerceIn(0f, 1f)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .background(Color.White.copy(alpha = 0.14f)),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(frac)
                            .height(3.dp)
                            .background(accent),
                    )
                }
            }
        }
    }
}
