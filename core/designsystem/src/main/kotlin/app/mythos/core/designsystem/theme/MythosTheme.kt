package app.mythos.core.designsystem.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.mythos.core.model.AccentTheme
import app.mythos.core.model.GlassUiIntensity

/**
 * MYTHOS Cinema OLED Palette.
 * Pure #000000 void canvas with crisp elevated obsidian planes and hairline specular rims
 * so artwork, typography, and hero billboards pop with Netflix-grade contrast.
 */
object MythosColors {
    val Void = Color(0xFF000000)
    val Abyss = Color(0xFF101014)
    val Mist = Color(0xFF1A1A21)
    val Elevated = Color(0xFF25252E)
    val Scrim = Color(0xCC000000)
    val TextPrimary = Color(0xFFFFFFFF)
    val TextSecondary = Color(0xFFB8BCC8)
    val TextMuted = Color(0xFF7D8394)
    val HairlineSubtle = Color(0x1BFFFFFF)
    val HairlineStrong = Color(0x33FFFFFF)
    val LivePulse = Color(0xFFE50914)
    val GoldRating = Color(0xFFF5C518)
    val PositiveMatch = Color(0xFF46D369)
}

enum class MythosWidthClass {
    COMPACT,   // Phone portrait (< 600dp)
    MEDIUM,    // Small tablet portrait / phone landscape (600..839dp)
    EXPANDED,  // Rotated tablet / large tablet / desktop (>= 840dp)
}

/**
 * Responsive layout metrics derived purely from current viewport size.
 * Updates live during tablet rotation without activity recreation.
 */
@Immutable
data class MythosLayoutSpec(
    val widthDp: Int = 412,
    val heightDp: Int = 915,
    val widthClass: MythosWidthClass = MythosWidthClass.COMPACT,
) {
    val isLandscape: Boolean get() = widthDp > heightDp
    val isMediumOrWider: Boolean get() = widthClass != MythosWidthClass.COMPACT
    val isExpanded: Boolean get() = widthClass == MythosWidthClass.EXPANDED
    val isWideBillboard: Boolean get() = (isExpanded || (isMediumOrWider && isLandscape))
    val useSideRail: Boolean get() = isExpanded
    val isShortLandscape: Boolean get() = isLandscape && heightDp < 520

    val edgePadding: Dp
        get() = when {
            isShortLandscape -> 20.dp
            widthClass == MythosWidthClass.COMPACT -> 16.dp
            widthClass == MythosWidthClass.MEDIUM -> 24.dp
            else -> 34.dp
        }

    val posterWidth: Dp
        get() = when {
            isShortLandscape -> 108.dp
            widthClass == MythosWidthClass.COMPACT -> 114.dp
            widthClass == MythosWidthClass.MEDIUM -> 138.dp
            else -> 158.dp
        }

    val landscapeCardWidth: Dp
        get() = when {
            isShortLandscape -> 196.dp
            widthClass == MythosWidthClass.COMPACT -> 212.dp
            widthClass == MythosWidthClass.MEDIUM -> 252.dp
            else -> 288.dp
        }

    val cwCardWidth: Dp
        get() = when {
            isShortLandscape -> 192.dp
            widthClass == MythosWidthClass.COMPACT -> 196.dp
            widthClass == MythosWidthClass.MEDIUM -> 236.dp
            else -> 272.dp
        }

    val posterGridMinSize: Dp
        get() = when {
            isShortLandscape -> 104.dp
            widthClass == MythosWidthClass.COMPACT -> 108.dp
            widthClass == MythosWidthClass.MEDIUM -> 136.dp
            else -> 154.dp
        }

    val landscapeGridMinSize: Dp
        get() = when {
            isShortLandscape -> 178.dp
            widthClass == MythosWidthClass.COMPACT -> 170.dp
            widthClass == MythosWidthClass.MEDIUM -> 228.dp
            else -> 260.dp
        }

    val heroHeight: Dp
        get() = when {
            isShortLandscape -> (heightDp * 0.88f).coerceIn(300f, 430f).dp
            isWideBillboard -> (heightDp * 0.72f).coerceIn(440f, 600f).dp
            isMediumOrWider -> (heightDp * 0.64f).coerceIn(480f, 620f).dp
            else -> (heightDp * 0.68f).coerceIn(500f, 650f).dp
        }

    val detailsHeroHeight: Dp
        get() = when {
            isShortLandscape -> (heightDp * 0.82f).coerceIn(280f, 400f).dp
            isWideBillboard -> (heightDp * 0.64f).coerceIn(380f, 520f).dp
            isMediumOrWider -> (heightDp * 0.54f).coerceIn(430f, 560f).dp
            else -> (heightDp * 0.52f).coerceIn(420f, 540f).dp
        }

    val bottomContentPadding: Dp
        get() = if (useSideRail) 44.dp else 112.dp
}

@Composable
fun rememberMythosLayoutSpec(): MythosLayoutSpec {
    val cfg = LocalConfiguration.current
    val w = cfg.screenWidthDp
    val h = cfg.screenHeightDp
    val cls = when {
        w >= 840 -> MythosWidthClass.EXPANDED
        w >= 600 -> MythosWidthClass.MEDIUM
        else -> MythosWidthClass.COMPACT
    }
    return androidx.compose.runtime.remember(w, h, cls) {
        MythosLayoutSpec(widthDp = w, heightDp = h, widthClass = cls)
    }
}

@Immutable
data class MythosTokens(
    val accent: Color = Color(0xFFE50914),
    val accentDeep: Color = Color(0xFF7F1D1D),
    val ambientHeroTint: Color = Color(0xFF280608),
    val glassIntensity: GlassUiIntensity = GlassUiIntensity.BALANCED,
    val dynamicBackgroundEnabled: Boolean = true,
    val catalogAccentUnderline: Boolean = false,
    val screenEdgePadding: Dp = 18.dp,
    val railItemGap: Dp = 10.dp,
)

val LocalMythosTokens = staticCompositionLocalOf { MythosTokens() }
val LocalMythosLayout = staticCompositionLocalOf { MythosLayoutSpec() }

private val MythosTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Black,
        fontSize = 46.sp,
        lineHeight = 48.sp,
        letterSpacing = (-1.8).sp,
        color = MythosColors.TextPrimary,
    ),
    displaySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 28.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.9).sp,
        color = MythosColors.TextPrimary,
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 19.sp,
        lineHeight = 24.sp,
        letterSpacing = (-0.35).sp,
        color = MythosColors.TextPrimary,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 20.sp,
        letterSpacing = (-0.15).sp,
        color = MythosColors.TextPrimary,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 21.sp,
        color = MythosColors.TextSecondary,
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.1.sp,
        color = MythosColors.TextSecondary,
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.35.sp,
        color = MythosColors.TextMuted,
    ),
)

@Composable
fun MythosTheme(
    accentTheme: AccentTheme = AccentTheme.CRIMSON,
    ambientHeroTint: Color = Color(accentTheme.primaryHex).copy(alpha = 0.16f),
    glassIntensity: GlassUiIntensity = GlassUiIntensity.BALANCED,
    dynamicBackgroundEnabled: Boolean = true,
    catalogAccentUnderline: Boolean = false,
    content: @Composable () -> Unit,
) {
    val primary = Color(accentTheme.primaryHex)
    val secondary = Color(accentTheme.secondaryHex)
    val layout = rememberMythosLayoutSpec()
    val tokens = MythosTokens(
        accent = primary,
        accentDeep = secondary,
        ambientHeroTint = ambientHeroTint,
        glassIntensity = glassIntensity,
        dynamicBackgroundEnabled = dynamicBackgroundEnabled,
        catalogAccentUnderline = catalogAccentUnderline,
        screenEdgePadding = layout.edgePadding,
    )

    val colorScheme = darkColorScheme(
        primary = primary,
        onPrimary = Color.White,
        secondary = secondary,
        onSecondary = Color.White,
        background = MythosColors.Void,
        onBackground = MythosColors.TextPrimary,
        surface = MythosColors.Abyss,
        onSurface = MythosColors.TextPrimary,
        surfaceVariant = MythosColors.Mist,
        onSurfaceVariant = MythosColors.TextSecondary,
        outline = MythosColors.HairlineStrong,
        outlineVariant = MythosColors.HairlineSubtle,
    )

    CompositionLocalProvider(
        LocalMythosTokens provides tokens,
        LocalMythosLayout provides layout,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = MythosTypography,
            content = content,
        )
    }
}
