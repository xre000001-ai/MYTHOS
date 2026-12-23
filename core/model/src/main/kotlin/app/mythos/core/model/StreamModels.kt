package app.mythos.core.model

import kotlinx.serialization.Serializable

@Serializable
enum class VideoResolution(val heightPx: Int, val label: String) {
    UHD_4K(2160, "4K"),
    FHD_1080(1080, "1080p"),
    HD_720(720, "720p"),
    SD_480(480, "480p"),
    UNKNOWN(0, "Auto"),
}

@Serializable
enum class HdrFormat(val label: String) {
    SDR("SDR"),
    HDR10("HDR10"),
    HDR10_PLUS("HDR10+"),
    HLG("HLG"),
    DOLBY_VISION("DV"),
}

@Serializable
enum class VideoCodec(val label: String) {
    AV1("AV1"),
    HEVC("HEVC"),
    H264("H.264"),
    VP9("VP9"),
    UNKNOWN("Unknown"),
}

@Serializable
enum class SourceReleaseType(val label: String, val isLowQuality: Boolean = false) {
    REMUX("Remux"),
    BLURAY("Blu-ray"),
    WEB_DL("WEB-DL"),
    WEB_RIP("WEBRip"),
    HLS_ADAPTIVE("HLS"),
    LOCAL("Local"),
    CAM("CAM", isLowQuality = true),
    TS("TS", isLowQuality = true),
}

@Serializable
enum class StreamSortMode {
    BEST_MATCH,
    HIGHEST_QUALITY,
    SMALLEST_FILE,
    LARGEST_FILE,
    PROVIDER_ORDER,
}

@Serializable
enum class NetworkType {
    WIFI,
    ETHERNET,
    CELLULAR,
    OFFLINE,
}

@Serializable
data class DeviceCapabilities(
    val screenWidthPx: Int = 1080,
    val screenHeightPx: Int = 2400,
    val totalRamMb: Int = 8192,
    val supportsHevcMain10: Boolean = true,
    val supportsAv1Hardware: Boolean = false,
    val supportedHdrFormats: Set<HdrFormat> = setOf(HdrFormat.HDR10),
    val networkType: NetworkType = NetworkType.WIFI,
    val preferredAudioLanguages: List<String> = listOf("en"),
    val maxResolutionCap: VideoResolution = VideoResolution.UHD_4K,
    val saveDataOnCellular: Boolean = true,
)

@Serializable
data class StreamSubtitle(
    val url: String,
    val lang: String = "und",
    val label: String = "",
)

@Serializable
data class StreamCandidate(
    val id: String,
    val url: String,
    val title: String,
    val providerId: String,
    val providerName: String,
    val addonDisplayName: String = "",
    val rawDescription: String = "",
    val filename: String = "",
    val bingeGroup: String = "",
    val resolution: VideoResolution = VideoResolution.FHD_1080,
    val hdr: HdrFormat = HdrFormat.SDR,
    val codec: VideoCodec = VideoCodec.HEVC,
    val audioLayout: String = "5.1",
    val audioLanguages: List<String> = listOf("en"),
    val releaseType: SourceReleaseType = SourceReleaseType.WEB_DL,
    val fileSizeBytes: Long? = null,
    val bitrateMbps: Float? = null,
    val isInstantPlay: Boolean = true,
    val isLastUsed: Boolean = false,
    val headers: Map<String, String> = emptyMap(),
    val subtitles: List<StreamSubtitle> = emptyList(),
)

@Serializable
data class StreamFilter(
    val resolutions: Set<VideoResolution> = emptySet(),
    val hdrFormats: Set<HdrFormat> = emptySet(),
    val codecs: Set<VideoCodec> = emptySet(),
    val releaseTypes: Set<SourceReleaseType> = emptySet(),
    val instantOnly: Boolean = false,
    val hideLowQuality: Boolean = true,
    val maxSizeGb: Float? = null,
    val query: String = "",
    val pinnedProviderIds: Set<String> = emptySet(),
)

@Serializable
data class ScoreFactor(
    val label: String,
    val delta: Int,
    val reason: String,
)

@Serializable
data class RankedStream(
    val candidate: StreamCandidate,
    val totalScore: Int,
    val isPinned: Boolean,
    val factors: List<ScoreFactor>,
)
