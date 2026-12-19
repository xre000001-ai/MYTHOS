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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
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
import coil3.compose.AsyncImage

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
 * Crisp high-contrast micro-badge (e.g., "4K", "HDR", "SERIES", "★ 8.4").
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
    var logoFailed by remember(logoUrl) { mutableStateOf(false) }
    val showLogo = !logoUrl.isNullOrBlank() && !logoFailed

    Box(modifier = modifier, contentAlignment = alignment) {
        if (showLogo) {
            AsyncImage(
                model = logoUrl,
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
 * Netflix-clean borderless poster / landscape tile with crisp 0.75dp specular rim,
 * tactile press scale animation, optional rating pill, and elegant fallback typography
 * when artwork is absent or fails to load.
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
    var imageFailed by remember(imageUrl) { mutableStateOf(false) }
    val shape = RoundedCornerShape(if (landscape) 10.dp else 8.dp)
    val showImage = !imageUrl.isNullOrBlank() && !imageFailed

    Box(
        modifier = modifier
            .aspectRatio(if (landscape) 16f / 9f else 2f / 3f)
            .netflixPress(onClick = onClick)
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF1A1A22), Color(0xFF0C0C10)),
                ),
            )
            .border(0.75.dp, MythosColors.HairlineSubtle, shape),
    ) {
        if (showImage) {
            AsyncImage(
                model = imageUrl,
                contentDescription = title,
                contentScale = ContentScale.Crop,
                onError = { imageFailed = true },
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

        // Landscape mode subtly shows title at bottom over a smooth dark scrim (Netflix Wide Rail style)
        if (landscape && showImage) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            0f to Color.Transparent,
                            1f to Color.Black.copy(alpha = 0.88f),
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
        } else if (rating >= 7.0f) {
            Text(
                text = "★ ${"%.1f".format(rating)}",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                ),
                color = MythosColors.GoldRating,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color.Black.copy(alpha = 0.68f))
                    .border(0.5.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(4.dp))
                    .padding(horizontal = 5.dp, vertical = 2.dp),
            )
        }
    }
}
