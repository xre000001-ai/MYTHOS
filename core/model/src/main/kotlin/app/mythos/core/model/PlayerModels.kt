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
    CRIMSON("crimson", "Mythos Crimson", 0xFFE50914, 0xFF8B0000),
    ELECTRIC_ICE("ice", "Electric Ice", 0xFF38BDF8, 0xFF0284C7),
    SOLAR_AMBER("amber", "Solar Amber", 0xFFF59E0B, 0xFFB45309),
    EMERALD_VOID("emerald", "Emerald Void", 0xFF10B981, 0xFF047857),
    ULTRAVIOLET("violet", "Ultraviolet", 0xFFA855F7, 0xFF6D28D9),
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
