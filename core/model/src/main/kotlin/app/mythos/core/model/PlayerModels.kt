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
enum class BackgroundMode(
    val label: String,
    val canvasHex: Long,
    val surfaceHex: Long,
    val mistHex: Long,
    val elevatedHex: Long,
) {
    AMOLED("AMOLED", 0xFF000000, 0xFF08080C, 0xFF121218, 0xFF1C1C24),
    DEEP_DARK("Dark", 0xFF0B0E14, 0xFF121620, 0xFF1A1F2B, 0xFF242A38),
    SLATE("Slate", 0xFF12161E, 0xFF191F2B, 0xFF222938, 0xFF2C3548),
}

@Serializable
enum class AccentTheme(
    val id: String,
    val label: String,
    val primaryHex: Long,
    val secondaryHex: Long,
) {
    // Exact NuvioMobile-Enhanced AppTheme palette + MYTHOS legacy IDs preserved
    GOLD("gold", "Gold", 0xFFE8A91C, 0xFF9A6200),
    JADE("jade", "Jade", 0xFF22D37C, 0xFF0BBF9A),
    ROSE_GOLD("rose_gold", "Rose Gold", 0xFFEC70A9, 0xFFB75AFF),
    ARCTIC_BLUE("arctic_blue", "Arctic Blue", 0xFF3185F5, 0xFF4D55E8),
    GRAPHITE("graphite", "Graphite", 0xFFAAB2BE, 0xFF687381),
    CRIMSON("vermilion", "Crimson", 0xFFE53935, 0xFFC62828),
    OCEAN("ocean", "Ocean", 0xFF1E88E5, 0xFF1565C0),
    VIOLET("violet", "Violet", 0xFF8E24AA, 0xFF6A1B9A),
    EMERALD_VOID("emerald", "Emerald", 0xFF43A047, 0xFF2E7D32),
    AMBER("amber", "Amber", 0xFFFB8C00, 0xFFEF6C00),
    ROSE("rose", "Rose", 0xFFD81B60, 0xFFC2185B),
    WHITE("white", "White", 0xFFF5F5F5, 0xFFBDBDBD),
    CHAMPAGNE("champagne", "Champagne Cinema", 0xFFD8B46C, 0xFF785A28),
    TITANIUM("titanium", "Arctic Titanium", 0xFF93C5FD, 0xFF1D4ED8),
}

@Serializable
enum class SubtitleEdgeStyle(val label: String) {
    DROP_SHADOW("Drop Shadow"),
    OUTLINE("Outline"),
    RAISED("Raised"),
    DEPRESSED("Depressed"),
    NONE("None"),
}

@Serializable
enum class SubtitleFontFamily(val label: String) {
    DEFAULT("Default"),
    SANS_SERIF("Sans Serif"),
    SERIF("Serif"),
    MONOSPACE("Monospace"),
}

@Serializable
enum class PlayerBarAlignment(val label: String) {
    LEFT("Left"),
    CENTER("Center"),
    RIGHT("Right"),
}

@Serializable
enum class PlayerToolbarButton(val storageId: String, val label: String) {
    NEXT_EPISODE("next_episode", "Next Episode"),
    SUBTITLES("subtitles", "Subtitles"),
    AUDIO("audio", "Audio"),
    QUALITY("quality", "Quality"),
    SOURCES("sources", "Sources"),
    DECODER("decoder", "Engine"),
    SPEED("speed", "Speed"),
    RESIZE("resize", "Aspect Ratio"),
    LOOP("loop", "A-B Loop"),
    PIP("pip", "Picture-in-Picture"),
    INFO("info", "Stream Info"),
    EXTERNAL("external", "External Player"),
    ;

    companion object {
        fun fromStorageId(value: String): PlayerToolbarButton? =
            entries.firstOrNull { it.storageId.equals(value.trim(), ignoreCase = true) }
    }
}

@Serializable
enum class PlayerToolbarPlacement(val storageCode: String, val label: String) {
    BAR("v", "Bar"),
    OVERFLOW("o", "More"),
    HIDDEN("h", "Hide"),
    ;

    fun next(): PlayerToolbarPlacement = when (this) {
        BAR -> OVERFLOW
        OVERFLOW -> HIDDEN
        HIDDEN -> BAR
    }

    companion object {
        fun fromStorageCode(code: String): PlayerToolbarPlacement = when (code.trim().lowercase()) {
            "o" -> OVERFLOW
            "h" -> HIDDEN
            else -> BAR
        }
    }
}

@Serializable
data class PlayerToolbarEntry(
    val button: PlayerToolbarButton,
    val placement: PlayerToolbarPlacement = PlayerToolbarPlacement.BAR,
)

@Serializable
data class PlayerToolbarLayout(
    val entries: List<PlayerToolbarEntry>,
) {
    val visibleButtons: List<PlayerToolbarButton>
        get() = entries.filter { it.placement == PlayerToolbarPlacement.BAR }.map { it.button }

    val overflowButtons: List<PlayerToolbarButton>
        get() = entries.filter { it.placement == PlayerToolbarPlacement.OVERFLOW }.map { it.button }

    fun withPlacement(button: PlayerToolbarButton, placement: PlayerToolbarPlacement): PlayerToolbarLayout =
        copy(entries = entries.map { if (it.button == button) it.copy(placement = placement) else it })

    fun moved(fromIndex: Int, toIndex: Int): PlayerToolbarLayout {
        if (fromIndex !in entries.indices || toIndex !in entries.indices || fromIndex == toIndex) return this
        val updated = entries.toMutableList()
        updated.add(toIndex, updated.removeAt(fromIndex))
        return copy(entries = updated)
    }

    fun encode(): String = entries.joinToString(",") { "${it.button.storageId}:${it.placement.storageCode}" }

    companion object {
        val Default = PlayerToolbarLayout(
            entries = listOf(
                PlayerToolbarEntry(PlayerToolbarButton.NEXT_EPISODE, PlayerToolbarPlacement.BAR),
                PlayerToolbarEntry(PlayerToolbarButton.SUBTITLES, PlayerToolbarPlacement.BAR),
                PlayerToolbarEntry(PlayerToolbarButton.AUDIO, PlayerToolbarPlacement.BAR),
                PlayerToolbarEntry(PlayerToolbarButton.QUALITY, PlayerToolbarPlacement.BAR),
                PlayerToolbarEntry(PlayerToolbarButton.DECODER, PlayerToolbarPlacement.BAR),
                PlayerToolbarEntry(PlayerToolbarButton.SPEED, PlayerToolbarPlacement.BAR),
                PlayerToolbarEntry(PlayerToolbarButton.SOURCES, PlayerToolbarPlacement.OVERFLOW),
                PlayerToolbarEntry(PlayerToolbarButton.RESIZE, PlayerToolbarPlacement.OVERFLOW),
                PlayerToolbarEntry(PlayerToolbarButton.LOOP, PlayerToolbarPlacement.OVERFLOW),
                PlayerToolbarEntry(PlayerToolbarButton.PIP, PlayerToolbarPlacement.OVERFLOW),
                PlayerToolbarEntry(PlayerToolbarButton.INFO, PlayerToolbarPlacement.OVERFLOW),
                PlayerToolbarEntry(PlayerToolbarButton.EXTERNAL, PlayerToolbarPlacement.OVERFLOW),
            ),
        )

        fun decode(encoded: String?): PlayerToolbarLayout {
            if (encoded.isNullOrBlank()) return Default
            val parsed = encoded.split(',').mapNotNull { token ->
                val btn = PlayerToolbarButton.fromStorageId(token.substringBefore(':')) ?: return@mapNotNull null
                val placement = PlayerToolbarPlacement.fromStorageCode(token.substringAfter(':', "v"))
                PlayerToolbarEntry(btn, placement)
            }.distinctBy { it.button }
            val missing = Default.entries.filter { def -> parsed.none { it.button == def.button } }
            val (prepend, append) = missing.partition { it.button == PlayerToolbarButton.NEXT_EPISODE }
            return PlayerToolbarLayout(prepend + parsed + append)
        }
    }
}

@Serializable
enum class SubtitleTextColor(val label: String, val argb: Long) {
    WHITE("White", 0xFFFFFFFF),
    YELLOW("Cinema Yellow", 0xFFFFE066),
    CYAN("Cyan", 0xFF67E8F9),
    GREEN("Soft Green", 0xFF86EFAC),
    SILVER("Silver", 0xFFD1D5DB),
    BLACK("Black", 0xFF000000),
}

@Serializable
enum class MaxResolutionCap(val label: String, val resolution: VideoResolution) {
    AUTO("Auto (Screen)", VideoResolution.UHD_4K),
    UHD_4K("4K (2160p)", VideoResolution.UHD_4K),
    FHD_1080("1080p Full HD", VideoResolution.FHD_1080),
    HD_720("720p HD", VideoResolution.HD_720),
    SD_480("480p Data Saver", VideoResolution.SD_480),
}

@Serializable
data class SubtitleStyleConfig(
    val fontSizeSp: Float = 20f,
    val textColorArgb: Long = 0xFFFFFFFF,
    val textOpacity: Float = 1.0f,
    val fontFamily: SubtitleFontFamily = SubtitleFontFamily.DEFAULT,
    val edgeStyle: SubtitleEdgeStyle = SubtitleEdgeStyle.DROP_SHADOW,
    val backgroundOpacity: Float = 0.45f,
    val backgroundPerLine: Boolean = true,
    val shadowStrength: Float = 0.65f,
    val outlineBlurRadius: Float = 2.0f,
    val bottomPaddingFraction: Float = 0.08f,
    val customFontPath: String? = null,
    val preferredLanguage: String = "en",
    val offsetMs: Long = 0L,
)

@Serializable
enum class InternalPlayerEngine(val label: String, val shortLabel: String) {
    AUTO("Auto (ExoPlayer → MPV)", "AUTO"),
    EXOPLAYER("ExoPlayer (Nuvio Media3)", "EXO"),
    MPV("MPV (libmpv)", "MPV"),
}

@Serializable
enum class MpvHardwareDecodeMode(val label: String, val shortLabel: String) {
    LEGACY_DIRECT_COPY("HW Direct + Copy", "AUTO"),
    AUTO_SAFE("Auto Safe", "SAFE"),
    HARDWARE_COPY("HW Copy", "COPY"),
    HARDWARE_DIRECT("HW Direct", "HW"),
    DISABLED("Software Only", "SW"),
}

@Serializable
enum class DecoderMode(val label: String, val shortLabel: String) {
    AUTO("Auto (HW + FFmpeg)", "AUTO"),
    SOFTWARE("Software First (FFmpeg)", "SW+"),
    HARDWARE("Hardware Only (HW)", "HW"),
}

@Serializable
enum class SeekPrecision(val label: String, val shortLabel: String) {
    FAST("Fast (Nearest Keyframe)", "FAST"),
    PREVIOUS("Keyframe (Before)", "KEY"),
    EXACT("Exact (Frame-Accurate)", "EXACT"),
}

@Serializable
enum class BufferProfile(
    val label: String,
    val shortLabel: String,
    val minBufferMs: Int,
    val maxBufferMs: Int,
    val startPlaybackMs: Int,
    val rebufferMs: Int,
    val backBufferMs: Int,
) {
    LOW_LATENCY("Low Latency (Live/Fast)", "LOW", 4_000, 30_000, 500, 1_500, 15_000),
    BALANCED("Balanced (Default)", "BAL", 12_000, 90_000, 1_200, 2_500, 30_000),
    CINEMA_CACHE("Cinema Cache (4K/Slow ISP)", "PRO", 25_000, 180_000, 2_500, 4_500, 60_000),
}

@Serializable
enum class TransportMode(val label: String, val shortLabel: String) {
    AUTO("Auto (OkHttp H1 → Native)", "AUTO"),
    OKHTTP_H1("OkHttp HTTP/1.1", "H1"),
    ANDROID_HTTP("Android HttpURLConnection", "SYS"),
}

@Serializable
data class PlayerControlConfig(
    val glassButtons: Boolean = true,
    val showSkipButtons: Boolean = true,
    val showEndTime: Boolean = true,
    val showTitleLogo: Boolean = true,
    val swipeToSeek: Boolean = true,
    val avoidNotchAndCorners: Boolean = false,
    val skipIntroEnabled: Boolean = true,
    val autoSkipIntro: Boolean = false,
    val autoSkipRecap: Boolean = false,
    val autoSkipOutro: Boolean = false,
    val manualSkipFallbackEnabled: Boolean = false,
    val skipIntroOffsetSec: Int = 30,
    val nextEpisodePromptEnabled: Boolean = true,
    val autoPlayNextEpisode: Boolean = false,
    val nextEpisodeThresholdMode: NextEpisodeThresholdMode = NextEpisodeThresholdMode.PERCENTAGE,
    val nextEpisodeThresholdPercent: Int = 97,
    val nextEpisodeThresholdMinutes: Float = 1.5f,
    val autoPipOnMinimize: Boolean = true,
    val watchedThresholdPercent: Int = 90,
    val privateViewing: Boolean = false,
    val movieRecommendations: Boolean = true,
    val nightMode: NightModeLevel = NightModeLevel.OFF,
    val volumeBoostPercent: Int = 100,
    val externalPlayerPackage: String? = null,
    val internalPlayerEngine: InternalPlayerEngine = InternalPlayerEngine.AUTO,
    val mpvHardwareDecodeMode: MpvHardwareDecodeMode = MpvHardwareDecodeMode.LEGACY_DIRECT_COPY,
    val decoderMode: DecoderMode = DecoderMode.AUTO,
    val seekPrecision: SeekPrecision = SeekPrecision.FAST,
    val bufferProfile: BufferProfile = BufferProfile.BALANCED,
    val transportMode: TransportMode = TransportMode.AUTO,
    val skipSilence: Boolean = false,
    val defaultLandscapeLock: Boolean = true,
    val doubleTapSeekEnabled: Boolean = true,
    val doubleTapSeekSec: Int = 10,
    val holdToSpeedEnabled: Boolean = true,
    val sideGesturesEnabled: Boolean = true,
    val showSpeedRail: Boolean = true,
    val showQualityChipsOnPause: Boolean = true,
    val showBufferedRange: Boolean = true,
    val controlsAutoHideSec: Int = 4,
    val toolbarAlignment: PlayerBarAlignment = PlayerBarAlignment.LEFT,
    val toolbarLayoutEncoded: String = "",
)

@Serializable
enum class DohProvider(val label: String, val endpointUrl: String) {
    SYSTEM("System Default", ""),
    CLOUDFLARE("Cloudflare (1.1.1.1)", "https://1.1.1.1/dns-query"),
    GOOGLE("Google (8.8.8.8)", "https://8.8.8.8/dns-query"),
    QUAD9("Quad9 (9.9.9.9)", "https://9.9.9.9/dns-query"),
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
    val videoDecoderName: String = "—",
    val audioDecoderName: String = "—",
    val ffmpegVersion: String = "",
    val transportEngine: String = "—",
    val recoveryCount: Int = 0,
    val seekPrecision: String = "FAST",
    val bufferProfile: String = "BAL",
    val backBufferSec: Float = 0f,
    val skipSilence: Boolean = false,
    val containerMime: String = "auto",
    val widthPx: Int = 0,
    val heightPx: Int = 0,
    val audioChannels: Int = 0,
    val audioLanguage: String = "",
    val dynamicRange: String = "",
)
