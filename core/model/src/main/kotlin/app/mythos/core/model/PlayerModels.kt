package app.mythos.core.model

import kotlinx.serialization.Serializable

@Serializable
enum class NightModeLevel(val boostDb: Int, val label: String) {
    OFF(0, "Off"),
    LIGHT(6, "Light (+6 dB)"),
    MEDIUM(10, "Medium (+10 dB)"),
    STRONG(15, "Strong (+15 dB)"),
}

@Serializable
enum class GlassUiIntensity(val label: String) {
    OFF("Off"),
    DARK("Dark"),
    BALANCED("Balanced"),
    VIVID("Vivid"),
}

@Serializable
enum class HeroStyle(val label: String) {
    FULL_BLEED("Full-bleed"),
    ROUNDED_CARD("Rounded"),
}

@Serializable
enum class AccentTheme(
    val id: String,
    val label: String,
    val primaryHex: Long,
    val secondaryHex: Long,
) {
    CRIMSON("vermilion", "Obsidian Vermilion", 0xFFE0243C, 0xFF7F1D1D),
    CHAMPAGNE("champagne", "Champagne Cinema", 0xFFD8B46C, 0xFF785A28),
    TITANIUM("titanium", "Arctic Titanium", 0xFF93C5FD, 0xFF1D4ED8),
    EMERALD_VOID("emerald", "Emerald Noir", 0xFF34D399, 0xFF047857),
}

@Serializable
data class SubtitleStyleConfig(
    val fontSizeSp: Float = 20f,
    val textColorArgb: Long = 0xFFFFFFFF,
    val backgroundOpacity: Float = 0.45f,
    val backgroundPerLine: Boolean = true,
    val shadowStrength: Float = 0.65f,
    val outlineBlurRadius: Float = 2.0f,
    val bottomPaddingFraction: Float = 0.08f,
    val customFontPath: String? = null,
    val offsetMs: Long = 0L,
)

@Serializable
data class PlayerControlConfig(
    val glassButtons: Boolean = true,
    val showSkipButtons: Boolean = true,
    val showEndTime: Boolean = true,
    val showTitleLogo: Boolean = true,
    val swipeToSeek: Boolean = true,
    val avoidNotchAndCorners: Boolean = false,
    val skipIntroOffsetSec: Int = 0,
    val autoPipOnMinimize: Boolean = true,
    val watchedThresholdPercent: Int = 90,
    val privateViewing: Boolean = false,
    val nightMode: NightModeLevel = NightModeLevel.OFF,
    val volumeBoostPercent: Int = 100,
    val externalPlayerPackage: String? = null,
)

@Serializable
enum class DohProvider(val label: String, val endpointUrl: String) {
    SYSTEM("System Default", ""),
    CLOUDFLARE("Cloudflare (1.1.1.1)", "https://cloudflare-dns.com/dns-query"),
    QUAD9("Quad9 (9.9.9.9)", "https://dns.quad9.net/dns-query"),
    ADGUARD("AdGuard DNS", "https://dns.adguard-dns.com/dns-query"),
}

@Serializable
enum class NavBarPosition(val label: String) {
    BOTTOM("Bottom"),
    TOP("Top"),
}

@Serializable
data class PlaybackInfoSnapshot(
    val videoCodec: String = "—",
    val audioCodec: String = "—",
    val resolution: String = "—",
    val fps: Float = 0f,
    val bitrateKbps: Int = 0,
    val droppedFrames: Int = 0,
    val downloadSpeedMbps: Float = 0f,
    val bufferAheadSec: Float = 0f,
    val isHardwareDecoded: Boolean = true,
)
