package app.mythos.core.designsystem.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.mythos.core.model.AccentTheme
import app.mythos.core.model.GlassUiIntensity

/**
 * MYTHOS Zero-Box Obsidian Palette.
 * No card outlines or boxed backgrounds — depth comes purely from tonal scrims,
 * typography hierarchy, and atmospheric color bleed from active artwork.
 */
object MythosColors {
    val Void = Color(0xFF060608)
    val Abyss = Color(0xFF0C0D12)
    val Mist = Color(0xFF151720)
    val Scrim = Color(0xCC060608)
    val TextPrimary = Color(0xFFF5F7FA)
    val TextSecondary = Color(0xFFB4BAC8)
    val TextMuted = Color(0xFF6F7687)
    val HairlineSubtle = Color(0x14FFFFFF)
    val LivePulse = Color(0xFFEF4444)
    val GoldRating = Color(0xFFFBBF24)
}

@Immutable
data class MythosTokens(
    val accent: Color = Color(0xFFE50914),
    val accentDeep: Color = Color(0xFF8B0000),
    val ambientHeroTint: Color = Color(0xFF1F0A0C),
    val glassIntensity: GlassUiIntensity = GlassUiIntensity.BALANCED,
    val dynamicBackgroundEnabled: Boolean = true,
    val catalogAccentUnderline: Boolean = false,
    val screenEdgePadding: androidx.compose.ui.unit.Dp = 20.dp,
    val railItemGap: androidx.compose.ui.unit.Dp = 12.dp,
)

val LocalMythosTokens = staticCompositionLocalOf { MythosTokens() }

private val MythosTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Black,
        fontSize = 44.sp,
        lineHeight = 46.sp,
        letterSpacing = (-1.6).sp,
        color = MythosColors.TextPrimary,
    ),
    displaySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 28.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.8).sp,
        color = MythosColors.TextPrimary,
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        letterSpacing = (-0.4).sp,
        color = MythosColors.TextPrimary,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 20.sp,
        letterSpacing = (-0.1).sp,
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
        letterSpacing = 0.2.sp,
        color = MythosColors.TextSecondary,
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 10.sp,
        lineHeight = 13.sp,
        letterSpacing = 0.8.sp,
        color = MythosColors.TextMuted,
    ),
)

@Composable
fun MythosTheme(
    accentTheme: AccentTheme = AccentTheme.CRIMSON,
    ambientHeroTint: Color = Color(accentTheme.primaryHex).copy(alpha = 0.14f),
    glassIntensity: GlassUiIntensity = GlassUiIntensity.BALANCED,
    dynamicBackgroundEnabled: Boolean = true,
    catalogAccentUnderline: Boolean = false,
    content: @Composable () -> Unit,
) {
    val primary = Color(accentTheme.primaryHex)
    val secondary = Color(accentTheme.secondaryHex)
    val tokens = MythosTokens(
        accent = primary,
        accentDeep = secondary,
        ambientHeroTint = ambientHeroTint,
        glassIntensity = glassIntensity,
        dynamicBackgroundEnabled = dynamicBackgroundEnabled,
        catalogAccentUnderline = catalogAccentUnderline,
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
        outline = Color.Transparent,
        outlineVariant = MythosColors.HairlineSubtle,
    )

    CompositionLocalProvider(LocalMythosTokens provides tokens) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = MythosTypography,
            content = content,
        )
    }
}
