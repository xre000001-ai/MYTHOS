package app.mythos.core.sources.ranking

import app.mythos.core.model.DeviceCapabilities
import app.mythos.core.model.HdrFormat
import app.mythos.core.model.NetworkType
import app.mythos.core.model.RankedStream
import app.mythos.core.model.ScoreFactor
import app.mythos.core.model.SourceReleaseType
import app.mythos.core.model.StreamCandidate
import app.mythos.core.model.StreamFilter
import app.mythos.core.model.StreamSortMode
import app.mythos.core.model.VideoCodec
import app.mythos.core.model.VideoResolution
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Device-aware smart stream ranking engine.
 * Evaluates every candidate against hardware decoders, display HDR support,
 * RAM headroom, metered network state, preferred audio languages, and user pins.
 * Always explains *why* each stream achieved its score.
 */
@Singleton
class SmartStreamRanker @Inject constructor() {

    fun filterAndRank(
        candidates: List<StreamCandidate>,
        capabilities: DeviceCapabilities,
        filter: StreamFilter = StreamFilter(),
        sortMode: StreamSortMode = StreamSortMode.BEST_MATCH,
    ): List<RankedStream> {
        val tokens = filter.query
            .lowercase()
            .split(WS_REGEX)
            .filter { it.isNotBlank() }

        val filtered = candidates.filter { s ->
            if (filter.hideLowQuality && s.releaseType.isLowQuality) return@filter false
            if (filter.instantOnly && !s.isInstantPlay) return@filter false
            if (filter.resolutions.isNotEmpty() && s.resolution !in filter.resolutions) return@filter false
            if (filter.hdrFormats.isNotEmpty() && s.hdr !in filter.hdrFormats) return@filter false
            if (filter.codecs.isNotEmpty() && s.codec !in filter.codecs) return@filter false
            if (filter.releaseTypes.isNotEmpty() && s.releaseType !in filter.releaseTypes) return@filter false
            filter.maxSizeGb?.let { maxGb ->
                val bytes = s.fileSizeBytes ?: return@let
                if (bytes > maxGb * BYTES_PER_GB) return@filter false
            }
            if (tokens.isNotEmpty()) {
                val haystack = buildString {
                    append(s.title).append(' ')
                    append(s.filename).append(' ')
                    append(s.providerName).append(' ')
                    append(s.resolution.label).append(' ')
                    append(s.hdr.label).append(' ')
                    append(s.codec.label).append(' ')
                    append(s.releaseType.label).append(' ')
                    append(s.audioLayout).append(' ')
                    append(s.audioLanguages.joinToString(" "))
                }.lowercase()
                if (tokens.any { it !in haystack }) return@filter false
            }
            true
        }

        val scored = filtered.map { s ->
            score(s, capabilities, isPinned = s.providerId in filter.pinnedProviderIds)
        }

        val pinnedComparator = compareByDescending<RankedStream> { it.isPinned }
        return when (sortMode) {
            StreamSortMode.BEST_MATCH -> scored.sortedWith(
                pinnedComparator.thenByDescending { it.totalScore },
            )
            StreamSortMode.HIGHEST_QUALITY -> scored.sortedWith(
                pinnedComparator
                    .thenByDescending { it.candidate.resolution.heightPx }
                    .thenByDescending { hdrRank(it.candidate.hdr) }
                    .thenByDescending { it.candidate.fileSizeBytes ?: 0L },
            )
            StreamSortMode.SMALLEST_FILE -> scored.sortedWith(
                pinnedComparator.thenBy { it.candidate.fileSizeBytes ?: Long.MAX_VALUE },
            )
            StreamSortMode.LARGEST_FILE -> scored.sortedWith(
                pinnedComparator.thenByDescending { it.candidate.fileSizeBytes ?: 0L },
            )
            StreamSortMode.PROVIDER_ORDER -> scored.sortedWith(pinnedComparator)
        }
    }

    fun score(
        stream: StreamCandidate,
        caps: DeviceCapabilities,
        isPinned: Boolean = false,
    ): RankedStream {
        val factors = mutableListOf<ScoreFactor>()

        // 1. Resolution match relative to device display short side (vertical video height) & user cap
        val effectiveMaxHeight = minOf(
            caps.maxResolutionCap.heightPx.takeIf { it > 0 } ?: 2160,
            minOf(caps.screenWidthPx, caps.screenHeightPx).takeIf { it > 0 } ?: 2160,
        )
        val resDelta = when {
            stream.resolution == VideoResolution.UNKNOWN -> 4
            stream.resolution.heightPx <= effectiveMaxHeight -> when (stream.resolution) {
                VideoResolution.UHD_4K -> 38
                VideoResolution.FHD_1080 -> 32
                VideoResolution.HD_720 -> 20
                VideoResolution.SD_480 -> 8
                VideoResolution.UNKNOWN -> 4
            }
            else -> 18 // Downscaled above native panel height still crisp, modest penalty
        }
        factors += ScoreFactor(
            "Resolution",
            resDelta,
            "${stream.resolution.label} vs ${effectiveMaxHeight}p panel cap",
        )

        // 2. Codec hardware decode compatibility
        val codecDelta = when (stream.codec) {
            VideoCodec.AV1 -> if (caps.supportsAv1Hardware) 22 else -18
            VideoCodec.HEVC -> if (caps.supportsHevcMain10) 18 else -10
            VideoCodec.VP9 -> 10
            VideoCodec.H264 -> 12
            VideoCodec.UNKNOWN -> 0
        }
        val codecReason = when (stream.codec) {
            VideoCodec.AV1 -> if (caps.supportsAv1Hardware) "Hardware AV1 supported" else "Software AV1 fallback"
            VideoCodec.HEVC -> if (caps.supportsHevcMain10) "Hardware HEVC Main10" else "Software HEVC fallback"
            else -> "${stream.codec.label} universal decode"
        }
        factors += ScoreFactor("Decoder", codecDelta, codecReason)

        // 3. HDR / Dolby Vision display support
        val hdrDelta = when (stream.hdr) {
            HdrFormat.SDR -> 4
            HdrFormat.DOLBY_VISION -> if (HdrFormat.DOLBY_VISION in caps.supportedHdrFormats) 20 else -12
            else -> if (stream.hdr in caps.supportedHdrFormats) 14 else -6
        }
        factors += ScoreFactor(
            "HDR",
            hdrDelta,
            if (stream.hdr == HdrFormat.SDR || stream.hdr in caps.supportedHdrFormats) {
                "${stream.hdr.label} supported"
            } else {
                "${stream.hdr.label} unsupported (tone-map needed)"
            },
        )

        // 4. Memory headroom for large 4K / Remux streams
        val sizeGb = (stream.fileSizeBytes ?: 0L).toFloat() / BYTES_PER_GB
        if (stream.resolution == VideoResolution.UHD_4K && caps.totalRamMb < 4096) {
            factors += ScoreFactor("Memory", -16, "Low RAM (<4 GB) for 4K buffering")
        } else if (stream.releaseType == SourceReleaseType.REMUX && caps.totalRamMb < 5600 && sizeGb > 20f) {
            factors += ScoreFactor("Memory", -14, "Large Remux held back on ${caps.totalRamMb} MB device")
        } else {
            factors += ScoreFactor("Memory", 6, "Headroom OK (${caps.totalRamMb} MB)")
        }

        // 5. Cellular data saver awareness
        if (caps.networkType == NetworkType.CELLULAR && caps.saveDataOnCellular) {
            val cellDelta = when {
                sizeGb > 12f -> -28
                sizeGb > 4f -> -12
                sizeGb in 0.1f..2.5f -> 14
                else -> 4
            }
            factors += ScoreFactor("Mobile Data", cellDelta, "Data-saver active (${String.format(Locale.US, "%.1f", sizeGb)} GB)")
        }

        // 6. Release quality & instant play
        val sourceDelta = when (stream.releaseType) {
            SourceReleaseType.LOCAL -> 18
            SourceReleaseType.HLS_ADAPTIVE -> 14
            SourceReleaseType.REMUX -> 16
            SourceReleaseType.BLURAY -> 14
            SourceReleaseType.WEB_DL -> 12
            SourceReleaseType.WEB_RIP -> 6
            SourceReleaseType.CAM, SourceReleaseType.TS -> -45
            SourceReleaseType.UNKNOWN -> 0
        }
        factors += ScoreFactor("Release", sourceDelta, stream.releaseType.label.ifBlank { "Untagged" })

        if (stream.isInstantPlay) {
            factors += ScoreFactor("Instant", 12, "Ready for immediate playback")
        }
        if (stream.isLastUsed) {
            factors += ScoreFactor("Last Used", 8, "Previously played source")
        }

        // 7. Preferred audio language ranking
        val prefs = caps.preferredAudioLanguages.map { it.lowercase() }
        val streamLangs = stream.audioLanguages.map { it.lowercase() }
        val audioDelta = when {
            prefs.isNotEmpty() && prefs.first() in streamLangs -> 15
            prefs.size > 1 && prefs[1] in streamLangs -> 8
            streamLangs.size >= 2 -> 5
            streamLangs.isEmpty() -> 0
            else -> -8
        }
        factors += ScoreFactor(
            "Audio",
            audioDelta,
            if (streamLangs.isEmpty()) "Untagged audio" else streamLangs.joinToString("/").uppercase(),
        )

        // 8. Pinned source priority boost
        if (isPinned) {
            factors += ScoreFactor("Pinned", 100, "Pinned source (${stream.providerName})")
        }

        return RankedStream(
            candidate = stream,
            totalScore = factors.sumOf { it.delta },
            isPinned = isPinned,
            factors = factors,
        )
    }

    private fun hdrRank(hdr: HdrFormat): Int = when (hdr) {
        HdrFormat.DOLBY_VISION -> 4
        HdrFormat.HDR10_PLUS -> 3
        HdrFormat.HDR10 -> 2
        HdrFormat.HLG -> 1
        HdrFormat.SDR -> 0
    }

    companion object {
        private val WS_REGEX = Regex("\\s+")
        private const val BYTES_PER_GB = 1024f * 1024f * 1024f
    }
}
