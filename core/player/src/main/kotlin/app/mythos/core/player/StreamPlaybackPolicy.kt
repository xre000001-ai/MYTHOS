package app.mythos.core.player

import java.util.Locale

data class SanitizedHeaders(
    val userAgent: String,
    val headers: Map<String, String>,
)

/**
 * Pure-Kotlin playback policy & resilience helpers (zero Android/Media3 dependencies,
 * fully unit-tested on JVM). Shared by [MythosPlayerController] and [PlayerScreen].
 */
object StreamPlaybackPolicy {

    const val DEFAULT_USER_AGENT = "MYTHOS/1.9.3 (Android; Media3; MPV)"
    const val BROWSER_USER_AGENT =
        "Mozilla/5.0 (Linux; Android 13; Pixel 7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36"

    fun isUserAgentChallengeStatus(code: Int): Boolean = code == 403 || code == 428
    fun isPermanentHttpStatus(code: Int): Boolean =
        code in setOf(400, 401, 403, 404, 405, 410, 416, 426, 428, 451)

    fun isLoopbackHost(host: String): Boolean {
        val clean = host.trim().trimStart('[').trimEnd(']').lowercase(Locale.ROOT)
        return clean == "localhost" || clean == "127.0.0.1" || clean == "::1" || clean.endsWith(".localhost")
    }

    val RETRY_BACKOFF_MS: LongArray = longArrayOf(400L, 800L, 1_200L, 1_800L, 2_500L, 3_500L)
    val TRANSIENT_HTTP_CODES: Set<Int> = setOf(408, 429, 500, 502, 503, 504)
    val BLOCKED_HEADERS: Set<String> = setOf(
        "range",
        "host",
        "content-length",
        "accept-encoding",
        "connection",
        "keep-alive",
        "te",
        "trailer",
        "transfer-encoding",
        "upgrade",
    )

    // Media3 PlaybackException error code values (mirrored here to keep policy pure-JVM testable)
    const val CODE_BEHIND_LIVE_WINDOW = 1002
    const val CODE_IO_UNSPECIFIED = 2000
    const val CODE_IO_NETWORK_FAILED = 2001
    const val CODE_IO_NETWORK_TIMEOUT = 2002
    const val CODE_IO_BAD_HTTP_STATUS = 2004
    const val CODE_IO_READ_OUT_OF_RANGE = 2008

    const val CODE_PARSING_CONTAINER_MALFORMED = 3001
    const val CODE_PARSING_MANIFEST_MALFORMED = 3002
    const val CODE_PARSING_CONTAINER_UNSUPPORTED = 3003
    const val CODE_PARSING_MANIFEST_UNSUPPORTED = 3004

    const val CODE_DECODER_INIT_FAILED = 4001
    const val CODE_DECODER_QUERY_FAILED = 4002
    const val CODE_DECODING_FAILED = 4003
    const val CODE_DECODING_EXCEEDS_CAPS = 4004
    const val CODE_DECODING_UNSUPPORTED = 4005
    const val CODE_DECODING_RESOURCES_RECLAIMED = 4006
    const val CODE_AUDIO_TRACK_INIT_FAILED = 5001
    const val CODE_AUDIO_TRACK_WRITE_FAILED = 5002
    const val CODE_AUDIO_OFFLOAD_WRITE_FAILED = 5003
    const val CODE_AUDIO_OFFLOAD_INIT_FAILED = 5004
    const val CODE_VIDEO_FRAME_PROCESSOR_INIT_FAILED = 7000
    const val CODE_VIDEO_FRAME_PROCESSING_FAILED = 7001

    // Media3 DefaultRenderersFactory extension renderer modes
    const val EXT_RENDERER_MODE_OFF = 0
    const val EXT_RENDERER_MODE_ON = 1
    const val EXT_RENDERER_MODE_PREFER = 2

    /**
     * Strips hop-by-hop & range-clobbering headers and CR/LF header-injection attempts,
     * extracting any custom User-Agent cleanly.
     */
    fun sanitizeHeaders(
        raw: Map<String, String>,
        defaultUserAgent: String = BROWSER_USER_AGENT,
    ): SanitizedHeaders {
        val cleaned = LinkedHashMap<String, String>()
        var userAgent = defaultUserAgent
        for ((rawKey, rawVal) in raw) {
            val k = rawKey.trim()
            val v = rawVal.trim()
            if (k.isBlank() || v.isBlank()) continue
            if (k.contains('\r') || k.contains('\n') || v.contains('\r') || v.contains('\n')) continue
            if (!isValidHttpHeaderName(k) || !isValidHttpHeaderValue(v)) continue
            val lower = k.lowercase(Locale.ROOT)
            if (lower in BLOCKED_HEADERS) continue
            if (lower == "user-agent") {
                userAgent = v
                continue
            }
            // Deduplicate case-insensitively keeping latest value
            val existingKey = cleaned.keys.firstOrNull { it.equals(k, ignoreCase = true) }
            if (existingKey != null) cleaned.remove(existingKey)
            cleaned[k] = v
        }
        return SanitizedHeaders(userAgent = userAgent, headers = cleaned)
    }

    private val DELIMITED_M3U8_PATTERN = Regex("(^|[=/_.?&-])(m3u8|m3u)($|[=/_.?&-])")
    private val PLAYLIST_HLS_PATTERN = Regex("/(playlist|hls|manifest|master|vs)/(?!stream$|list$|info$|details$)[a-zA-Z0-9_/-]+$")
    private val DELIMITED_MPD_PATTERN = Regex("(^|[=/_.?&-])mpd($|[=/_.?&-])")
    private val DELIMITED_SS_PATTERN = Regex("(^|[=/_.?&-])(ism|isml)($|[=/_.?&-])")

    private fun isValidHttpHeaderName(name: String): Boolean {
        if (name.isEmpty()) return false
        for (i in name.indices) {
            val c = name[i]
            if (c !in '\u0021'..'\u007e') return false
        }
        return true
    }

    private fun isValidHttpHeaderValue(value: String): Boolean {
        for (i in value.indices) {
            val c = value[i]
            if (c != '\t' && c !in '\u0020'..'\u007e') return false
        }
        return true
    }

    /**
     * Guesses explicit Media3 container MIME type when the URL (path or query hint) is unambiguous.
     * Matches Nuvio PlayerMediaSourceFactory patterns. Returns null when ambiguous.
     */
    fun guessContainerMimeType(url: String): String? {
        val trimmed = url.trim()
        if (trimmed.isBlank()) return null
        val lower = trimmed.lowercase(Locale.ROOT)
        if (lower.startsWith("rtsp://") || lower.startsWith("rtsps://")) return "application/x-rtsp"

        val withoutFragment = lower.substringBefore('#')
        val path = withoutFragment.substringBefore('?')
        val query = if ('?' in withoutFragment) withoutFragment.substringAfter('?') else ""

        mimeFromToken(path)?.let { return it }
        if (path.contains(".ism/manifest") || path.endsWith(".isml/manifest")) {
            return "application/vnd.ms-sstr+xml"
        }
        if (query.isNotBlank()) {
            // Check explicit query hints like ?ext=m3u8, ?format=mpd, ?type=ts, ?output=hls, ?file=video.mkv
            for (pair in query.split('&')) {
                val value = pair.substringAfter('=', "").trim()
                if (value.isBlank()) continue
                mimeFromToken(value)?.let { return it }
                when (value) {
                    "m3u8", "m3u", "hls", "application/vnd.apple.mpegurl", "application/x-mpegurl", "application/m3u8" ->
                        return "application/x-mpegURL"
                    "mpd", "dash", "application/dash+xml" ->
                        return "application/dash+xml"
                    "ism", "isml", "smooth", "smoothstreaming", "application/vnd.ms-sstr+xml" ->
                        return "application/vnd.ms-sstr+xml"
                    "ts", "m2ts", "mts", "mpegts" -> return "video/mp2t"
                    "mkv", "matroska" -> return "video/x-matroska"
                    "webm" -> return "video/webm"
                    "mp4", "m4v" -> return "video/mp4"
                    "flv" -> return "video/x-flv"
                }
            }
        }
        return when {
            DELIMITED_M3U8_PATTERN.containsMatchIn(path) -> "application/x-mpegURL"
            PLAYLIST_HLS_PATTERN.containsMatchIn(path) -> "application/x-mpegURL"
            DELIMITED_MPD_PATTERN.containsMatchIn(path) -> "application/dash+xml"
            DELIMITED_SS_PATTERN.containsMatchIn(path) -> "application/vnd.ms-sstr+xml"
            query.isNotBlank() && DELIMITED_M3U8_PATTERN.containsMatchIn(query) -> "application/x-mpegURL"
            query.isNotBlank() && DELIMITED_MPD_PATTERN.containsMatchIn(query) -> "application/dash+xml"
            query.isNotBlank() && DELIMITED_SS_PATTERN.containsMatchIn(query) -> "application/vnd.ms-sstr+xml"
            else -> null
        }
    }

    private fun mimeFromToken(token: String): String? = when {
        token.endsWith(".m3u8") || token.endsWith(".m3u8/") || token.endsWith(".m3u") -> "application/x-mpegURL"
        token.endsWith(".mpd") -> "application/dash+xml"
        token.endsWith(".ism") || token.endsWith(".isml") -> "application/vnd.ms-sstr+xml"
        token.endsWith(".ts") || token.endsWith(".m2ts") || token.endsWith(".mts") -> "video/mp2t"
        token.endsWith(".mkv") -> "video/x-matroska"
        token.endsWith(".webm") -> "video/webm"
        // .m4s is a raw fMP4 segment (DASH/HLS CMAF). Handed to a player on its own it is a plain
        // fragmented MP4, and without this it fell through to "unknown" and the extractor had to
        // sniff it.
        token.endsWith(".mp4") || token.endsWith(".m4v") || token.endsWith(".mov") ||
            token.endsWith(".m4s") || token.endsWith(".3gp") || token.endsWith(".3g2") -> "video/mp4"
        token.endsWith(".m4a") -> "audio/mp4"
        token.endsWith(".aac") -> "audio/aac"
        token.endsWith(".mp3") -> "audio/mpeg"
        token.endsWith(".ogg") || token.endsWith(".oga") -> "audio/ogg"
        token.endsWith(".opus") -> "audio/opus"
        token.endsWith(".flac") -> "audio/flac"
        token.endsWith(".wav") -> "audio/wav"
        token.endsWith(".avi") -> "video/x-msvideo"
        token.endsWith(".flv") -> "video/x-flv"
        else -> null
    }

    fun guessSubtitleMimeType(url: String, hintFilename: String? = null): String {
        val withoutFragment = url.trim().lowercase(Locale.ROOT).substringBefore('#')
        val path = withoutFragment.substringBefore('?')
        val query = if ('?' in withoutFragment) withoutFragment.substringAfter('?') else ""
        subtitleMimeFromPathOrToken(path)?.let { return it }
        if (query.isNotBlank()) {
            for (pair in query.split('&')) {
                val value = pair.substringAfter('=', "").trim()
                if (value.isBlank()) continue
                subtitleMimeFromPathOrToken(value)?.let { return it }
                when (value) {
                    "vtt", "webvtt" -> return "text/vtt"
                    "ass", "ssa" -> return "text/x-ssa"
                    "ttml", "dfxp", "xml" -> return "application/ttml+xml"
                    "srt", "subrip" -> return "application/x-subrip"
                    "tx3g" -> return "application/x-quicktime-tx3g"
                    "mp4vtt" -> return "application/x-mp4-vtt"
                }
            }
        }
        hintFilename?.trim()?.lowercase(Locale.ROOT)?.takeIf { it.isNotEmpty() }?.let { hint ->
            subtitleMimeFromPathOrToken(hint)?.let { return it }
        }
        return "application/x-subrip"
    }

    private fun subtitleMimeFromPathOrToken(token: String): String? = when {
        token.endsWith(".vtt") || token.endsWith(".webvtt") -> "text/vtt"
        token.endsWith(".ass") || token.endsWith(".ssa") -> "text/x-ssa"
        token.endsWith(".ttml") || token.endsWith(".xml") || token.endsWith(".dfxp") -> "application/ttml+xml"
        token.endsWith(".tx3g") -> "application/x-quicktime-tx3g"
        token.endsWith(".mp4vtt") -> "application/x-mp4-vtt"
        token.endsWith(".srt") -> "application/x-subrip"
        else -> null
    }

    fun shouldRetryHttpStatus(code: Int): Boolean = code in TRANSIENT_HTTP_CODES

    fun isRecoverableHttpStatus(code: Int): Boolean = code in TRANSIENT_HTTP_CODES || code == 416

    fun backoffDelayMs(errorCount: Int): Long {
        val idx = (errorCount - 1).coerceIn(0, RETRY_BACKOFF_MS.lastIndex)
        return RETRY_BACKOFF_MS[idx]
    }

    fun isRecoverableIoError(errorCode: Int, httpStatusCode: Int?): Boolean = when (errorCode) {
        CODE_IO_UNSPECIFIED,
        CODE_IO_NETWORK_FAILED,
        CODE_IO_NETWORK_TIMEOUT,
        CODE_IO_READ_OUT_OF_RANGE,
        -> true
        CODE_IO_BAD_HTTP_STATUS -> httpStatusCode == null || isRecoverableHttpStatus(httpStatusCode)
        else -> false
    }

    fun isDecoderError(errorCode: Int, causeMessage: String?): Boolean = when (errorCode) {
        CODE_DECODER_INIT_FAILED,
        CODE_DECODER_QUERY_FAILED,
        CODE_DECODING_FAILED,
        CODE_DECODING_EXCEEDS_CAPS,
        CODE_DECODING_UNSUPPORTED,
        CODE_DECODING_RESOURCES_RECLAIMED,
        CODE_AUDIO_TRACK_INIT_FAILED,
        CODE_AUDIO_TRACK_WRITE_FAILED,
        CODE_AUDIO_OFFLOAD_INIT_FAILED,
        CODE_AUDIO_OFFLOAD_WRITE_FAILED,
        -> true
        in 2000..3999 -> false
        else -> {
            val msg = causeMessage.orEmpty().lowercase(Locale.ROOT)
            msg.contains("codec") ||
                msg.contains("decoder") ||
                msg.contains("no_exceeds") ||
                msg.contains("audiotrack") ||
                msg.contains("audiosink") ||
                msg.contains("ffmpeg")
        }
    }

    /**
     * User-facing hint for a decode failure that retrying the same source cannot fix: the device has
     * no decoder for this video (or the selected decoder mode has none). The commonest real case is
     * a 4K HEVC Main10 / HDR entry on a device that only decodes 4K H.264 — ExoPlayer surfaces it as
     * `ERROR_CODE_DECODING_FAILED` ("decoding failed"), while a 1080p H.264 sibling of the same title
     * plays fine.
     */
    fun decodeCapabilityHint(errorCode: Int, causeMessage: String?): String? =
        if (isDecoderError(errorCode, causeMessage)) {
            "This device cannot decode this video format (e.g. 4K HEVC 10-bit / HDR). " +
                "Switch to the MPV engine or pick a lower-resolution source."
        } else {
            null
        }

    fun isVideoFrameProcessingError(errorCode: Int, causeMessage: String?): Boolean =
        errorCode == CODE_VIDEO_FRAME_PROCESSING_FAILED ||
            errorCode == CODE_VIDEO_FRAME_PROCESSOR_INIT_FAILED ||
            causeMessage?.contains("VideoSink", ignoreCase = true) == true ||
            causeMessage?.contains("VideoFrame", ignoreCase = true) == true ||
            causeMessage?.contains("Anime shader", ignoreCase = true) == true

    /**
     * Maps DecoderMode name (`AUTO`, `SOFTWARE`, `HARDWARE`) + FFmpeg availability
     * to Media3 `DefaultRenderersFactory.EXTENSION_RENDERER_MODE_*`.
     */
    fun resolveExtensionRendererMode(modeName: String, ffmpegAvailable: Boolean): Int {
        if (!ffmpegAvailable) return EXT_RENDERER_MODE_OFF
        return when (modeName.uppercase(Locale.ROOT)) {
            "AUTO" -> EXT_RENDERER_MODE_ON
            "SOFTWARE" -> EXT_RENDERER_MODE_PREFER
            else -> EXT_RENDERER_MODE_OFF
        }
    }

    /**
     * Decides the next decoder engine fallback on a codec error:
     * - `AUTO` -> `SOFTWARE` (bundled FFmpeg extension renderers) once
     * - `SOFTWARE` -> `HARDWARE` (platform MediaCodec) once if software decode crashes
     * - `HARDWARE` -> null (respects explicit device-only selection)
     */
    fun nextDecoderFallbackMode(
        builtModeName: String,
        ffmpegAvailable: Boolean,
        autoSwitchEnabled: Boolean,
        triedSoftware: Boolean,
        triedHardware: Boolean,
    ): String? {
        if (!autoSwitchEnabled) return null
        return when (builtModeName.uppercase(Locale.ROOT)) {
            "AUTO" -> if (ffmpegAvailable && !triedSoftware) "SOFTWARE" else null
            "SOFTWARE" -> if (!triedHardware) "HARDWARE" else null
            else -> null
        }
    }

    /**
     * Appends fallback decoder candidates (e.g. HEVC base-layer for Dolby Vision Profile 7)
     * while preserving primary priority order and deduplicating by [key].
     */
    fun <T> mergeDecoderCandidates(
        primary: List<T>,
        fallback: List<T>,
        key: (T) -> String,
    ): List<T> {
        if (fallback.isEmpty()) return primary
        if (primary.isEmpty()) return fallback
        val seen = HashSet<String>(primary.size + fallback.size)
        val merged = ArrayList<T>(primary.size + fallback.size)
        for (item in primary) {
            if (seen.add(key(item))) merged += item
        }
        for (item in fallback) {
            if (seen.add(key(item))) merged += item
        }
        return merged
    }

    /**
     * Disables Android Audio Offload whenever PCM audio processors (downmix) or skip-silence
     * are active, avoiding silent output or offload init crashes on OEM devices.
     */
    fun shouldEnableAudioOffload(
        passthroughRequested: Boolean,
        downmixEnabled: Boolean,
        skipSilenceEnabled: Boolean,
    ): Boolean = passthroughRequested && !downmixEnabled && !skipSilenceEnabled

    /**
     * Sends video request headers (`Referer`, `Origin`, `Cookie`, etc.) to sidecar subtitles
     * ONLY when the subtitle shares the exact host of the video stream.
     * Prevents cross-host subtitle CDNs (OpenSubtitles, SubDL, Wyzie) from rejecting requests with 403.
     */
    fun shouldUseVideoHeadersForSubtitle(videoUrl: String, subtitleUrl: String): Boolean {
        val vHost = extractHostLower(videoUrl) ?: return false
        val sHost = extractHostLower(subtitleUrl) ?: return false
        return vHost == sHost
    }

    private fun extractHostLower(url: String): String? = runCatching {
        java.net.URI(url.trim()).host?.takeIf { it.isNotBlank() }?.lowercase(Locale.ROOT)
    }.getOrNull()

    /**
     * Detects manifest/container parsing mismatches such as DASH `<MPD>` XML served behind
     * a relay URL ending in `/p.m3u8` (e.g. Vidy Nashville `/vh/<b64>/p.m3u8`).
     */
    fun isManifestParsingError(errorCode: Int, causeMessage: String?): Boolean = when (errorCode) {
        CODE_PARSING_CONTAINER_MALFORMED,
        CODE_PARSING_MANIFEST_MALFORMED,
        CODE_PARSING_CONTAINER_UNSUPPORTED,
        CODE_PARSING_MANIFEST_UNSUPPORTED,
        -> true
        else -> {
            val msg = causeMessage.orEmpty().lowercase(Locale.ROOT)
            msg.contains("extm3u") || msg.contains("unrecognizedinputformatexception") || msg.contains("xmlpullparser")
        }
    }

    /**
     * True when the error indicates a malformed, truncated, non-standard, or unsupported
     * media container/bitstream that tolerant extractor flags or FFmpeg `libavformat` may rescue.
     * Excludes manifest-only errors (`CODE_PARSING_MANIFEST_*`) which need manifest MIME sniffing.
     */
    fun isContainerParseOrFormatError(errorCode: Int, causeMessage: String?): Boolean = when (errorCode) {
        CODE_PARSING_CONTAINER_MALFORMED,
        CODE_PARSING_CONTAINER_UNSUPPORTED,
        -> true
        CODE_PARSING_MANIFEST_MALFORMED,
        CODE_PARSING_MANIFEST_UNSUPPORTED,
        in 2000..2999,
        -> false
        else -> {
            val msg = causeMessage.orEmpty().lowercase(Locale.ROOT)
            msg.contains("unrecognizedinputformatexception") ||
                msg.contains("parserexception") ||
                msg.contains("malformed") ||
                msg.contains("corrupt") ||
                msg.contains("truncated") ||
                msg.contains("invalid nal") ||
                msg.contains("missing moov") ||
                msg.contains("ebml") ||
                msg.contains("matroska") ||
                msg.contains("none of the available extractors")
        }
    }

    /**
     * Decides whether to retry a malformed non-DASH/non-SS container with Media3 tolerant
     * extractor flags (ignore broken edit lists / TFDT / MKV cues, multi-PMT TS, always-CBR seek).
     */
    fun shouldTryTolerantExtractors(
        isDash: Boolean,
        isSmoothStreaming: Boolean,
        alreadyTriedTolerant: Boolean,
        errorCode: Int,
        causeMessage: String?,
    ): Boolean =
        !isDash &&
            !isSmoothStreaming &&
            !alreadyTriedTolerant &&
            isContainerParseOrFormatError(errorCode, causeMessage)

    /**
     * Decides whether to escalate a progressive/exotic container failure to
     * `EXTENSION_RENDERER_MODE_PREFER` (NuvioTV bundled FFmpeg/AV1/IAMF/MPEG-H decoders).
     * Adaptive manifests (HLS/DASH/SS) stay on Media3's adaptive pipelines.
     */
    fun shouldTryFfmpegDemuxer(
        isHls: Boolean,
        isDash: Boolean,
        isSmoothStreaming: Boolean,
        ffmpegAvailable: Boolean,
        alreadyTriedFfmpegDemuxer: Boolean,
        errorCode: Int,
        causeMessage: String?,
    ): Boolean =
        ffmpegAvailable &&
            !isHls &&
            !isDash &&
            !isSmoothStreaming &&
            !alreadyTriedFfmpegDemuxer &&
            isContainerParseOrFormatError(errorCode, causeMessage)

    /**
     * Sniffs the real streaming manifest MIME type from HTTP Content-Type, final redirected URL,
     * and the first bytes of the response body (BOM/whitespace safe).
     */
    fun sniffManifestMimeType(
        contentType: String?,
        headText: String,
        finalUrl: String? = null,
    ): String? {
        val cleanHead = headText.trimStart('\uFEFF', ' ', '\t', '\r', '\n')
        val headUpper = cleanHead.take(800).uppercase(Locale.ROOT)
        val ct = contentType.orEmpty().lowercase(Locale.ROOT)
        // What the bytes say beats what the header claims: hosts routinely serve a DASH manifest
        // as `application/vnd.apple.mpegurl` (and, more rarely, the other way round), and only the
        // body decides what Media3 has to parse.
        val fromBody = when {
            headUpper.contains("<MPD") -> "application/dash+xml"
            headUpper.startsWith("#EXTM3U") || headUpper.contains("#EXT-X-") -> "application/x-mpegURL"
            headUpper.contains("<SMOOTHSTREAMINGMEDIA") -> "application/vnd.ms-sstr+xml"
            else -> null
        }
        if (fromBody != null) return fromBody
        when {
            ct.contains("dash+xml") || ct.contains("application/dash") -> return "application/dash+xml"
            ct.contains("mpegurl") -> return "application/x-mpegURL"
            ct.contains("ms-sstr") -> return "application/vnd.ms-sstr+xml"
        }
        return finalUrl?.let { guessContainerMimeType(it) }
    }

    /**
     * Fallback manifest MIME toggle when a body probe is inconclusive after a parser mismatch.
     */
    fun alternateManifestMime(currentMime: String?, errorMessage: String?): String? {
        val msg = errorMessage.orEmpty().lowercase(Locale.ROOT)
        return when (currentMime) {
            "application/x-mpegURL" ->
                if (msg.contains("extm3u") || msg.contains("parser") || msg.contains("manifest") || msg.contains("mpd")) {
                    "application/dash+xml"
                } else {
                    null
                }
            "application/dash+xml" ->
                if (msg.contains("extm3u") || msg.contains("xml") || msg.contains("parser") || msg.contains("manifest")) {
                    "application/x-mpegURL"
                } else {
                    null
                }
            else -> null
        }
    }

    /**
     * True for relay/proxy playlist URLs whose path extension may hide the real manifest type
     * (e.g. Vidy `/vh/<b64>/p.m3u8` serving DASH `.mpd`, Phoenix/Nexa `/t/<tok>` serving HLS or DASH,
     * extensionless `/proxy/hls/<id>`, or `warmsquare.top/fine/<tok>`).
     * Direct `.m3u8` / `.mpd` / `.mp4` / `.mkv` URLs skip the extra pre-probe GET.
     */
    fun looksLikeManifestRelayUrl(url: String): Boolean {
        val lower = url.trim().lowercase(Locale.ROOT)
        val path = lower.substringBefore('#').substringBefore('?')
        val hasDirectMediaExt = path.endsWith(".mp4") || path.endsWith(".mkv") ||
            path.endsWith(".webm") || path.endsWith(".avi") || path.endsWith(".mov") || path.endsWith(".ts")
        // Match against the path only: signed CDN URLs routinely carry tokens like
        // "?type=m3u8" or "&ref=/fine/" in the query, which used to mark a plain segment host
        // as a manifest relay and route it down the wrong pipeline.
        return path.contains("/vh/") ||
            path.contains("/fine/") ||
            (path.contains("/t/") && !hasDirectMediaExt && !path.endsWith(".m3u8") && !path.endsWith(".mpd")) ||
            (path.contains("/proxy/hls/") && !path.endsWith(".m3u8")) ||
            (path.contains("warmsquare.top/") && !path.endsWith(".m3u8"))
    }

    /**
     * Clamps seek target safely before EOF on VOD streams (prevents Range: bytes=EOF- HTTP 416 errors).
     */
    fun clampSeekPosition(
        targetMs: Long,
        durationMs: Long,
        isLive: Boolean = false,
        eofGuardMs: Long = 1_500L,
    ): Long {
        if (targetMs <= 0L) return 0L
        if (isLive || durationMs <= 0L) return targetMs
        val maxSeek = if (durationMs > eofGuardMs * 2L) durationMs - eofGuardMs else durationMs
        return targetMs.coerceIn(0L, maxSeek)
    }

    fun isHardwareDecoderName(decoderName: String): Boolean {
        val lower = decoderName.lowercase(Locale.ROOT)
        return lower.isNotBlank() &&
            !lower.startsWith("c2.android.") &&
            !lower.startsWith("omx.google.") &&
            !lower.contains("ffmpeg")
    }

    fun classifyEngineBadge(
        videoDecoderName: String,
        audioDecoderName: String,
        fallbackShortLabel: String,
    ): String {
        val vFfmpeg = videoDecoderName.contains("ffmpeg", ignoreCase = true)
        val aFfmpeg = audioDecoderName.contains("ffmpeg", ignoreCase = true)
        val isHw = isHardwareDecoderName(videoDecoderName)
        return when {
            vFfmpeg && aFfmpeg -> "FFmpeg V+A"
            vFfmpeg -> "FFmpeg Video"
            isHw && aFfmpeg -> "HW + FFmpeg Audio"
            isHw -> "HW"
            aFfmpeg -> "SW + FFmpeg Audio"
            else -> fallbackShortLabel
        }
    }

    fun formatAbLoopLabel(startMs: Long?, endMs: Long?): String = when {
        startMs == null -> "A–B Off"
        endMs == null -> "A: ${formatCompactClock(startMs)} → ?"
        else -> "Loop ${formatCompactClock(startMs)}–${formatCompactClock(endMs)}"
    }

    fun formatRemainingTimer(remainingMs: Long): String {
        val totalSec = (remainingMs / 1_000L).coerceAtLeast(0L)
        val m = totalSec / 60L
        val s = totalSec % 60L
        return if (m >= 60L) {
            val h = m / 60L
            String.format(Locale.US, "%dh%02dm", h, m % 60L)
        } else {
            String.format(Locale.US, "%d:%02d", m, s)
        }
    }

    fun formatCompactClock(ms: Long): String {
        val totalSec = (ms / 1_000L).coerceAtLeast(0L)
        val h = totalSec / 3_600L
        val m = (totalSec % 3_600L) / 60L
        val s = totalSec % 60L
        return if (h > 0L) {
            String.format(Locale.US, "%d:%02d:%02d", h, m, s)
        } else {
            String.format(Locale.US, "%02d:%02d", m, s)
        }
    }

    /**
     * Nuvio-style single runtime readout (`04:12 / 1:42:10` or remaining `-1:37:58 / 1:42:10`).
     */
    fun formatPlayerRuntime(
        positionMs: Long,
        durationMs: Long,
        showRemaining: Boolean,
        isLive: Boolean,
    ): String {
        if (isLive) return "● LIVE"
        // A VOD whose duration has not arrived yet is not a live stream. Saying "● LIVE" for the
        // first half second of every film is exactly the kind of flicker users notice.
        if (durationMs <= 0L) return "${formatCompactClock(positionMs)} / --:--"
        val pos = positionMs.coerceIn(0L, durationMs)
        val primary = if (showRemaining) {
            "-${formatCompactClock((durationMs - pos).coerceAtLeast(0L))}"
        } else {
            formatCompactClock(pos)
        }
        return "$primary / ${formatCompactClock(durationMs)}"
    }

    /**
     * Detects Dolby Vision / HDR10 / HLG label from codec string & color transfer metadata.
     */
    fun classifyDynamicRange(
        codecs: String?,
        isPqTransfer: Boolean,
        isHlgTransfer: Boolean,
    ): String {
        val c = codecs.orEmpty().lowercase(Locale.ROOT)
        return when {
            c.contains("dvhe") || c.contains("dvh1") || c.contains("dav1") || c.contains("dovi") ||
                c.contains("dolby") -> "Dolby Vision"
            isPqTransfer -> "HDR10"
            isHlgTransfer -> "HLG"
            else -> ""
        }
    }

    /**
     * Builds concise NuvioMobile-Enhanced paused-only metadata chips
     * (e.g. `4K`, `Dolby Vision · Atmos`, `EN 5.1`, `HW`, `via Vidy`).
     */
    fun buildQualityChips(
        widthPx: Int,
        heightPx: Int,
        videoCodec: String,
        dynamicRange: String,
        audioCodec: String,
        audioChannels: Int,
        audioLanguage: String,
        decoderBadge: String,
        providerName: String,
    ): List<String> {
        val chips = mutableListOf<String>()
        when {
            widthPx >= 3800 || heightPx >= 2100 -> chips += "4K"
            widthPx >= 2500 || heightPx >= 1400 -> chips += "1440p"
            widthPx >= 1900 || heightPx >= 1000 -> chips += "1080p"
            widthPx >= 1260 || heightPx >= 700 -> chips += "720p"
            widthPx > 0 || heightPx > 0 -> chips += "SD"
        }
        val audioUpper = audioCodec.uppercase(Locale.ROOT)
        val hasAtmos = audioUpper.endsWith("JOC") || audioUpper.contains("ATMOS")
        val hdrAtmos = listOfNotNull(
            dynamicRange.takeIf { it.isNotBlank() },
            "Atmos".takeIf { hasAtmos },
        ).joinToString(" · ")
        if (hdrAtmos.isNotBlank()) chips += hdrAtmos

        val shortVCodec = videoCodec.substringAfter('/').uppercase(Locale.ROOT).takeIf {
            it.isNotBlank() && it != "—"
        }
        if (chips.size < 3 && shortVCodec != null && hdrAtmos.isBlank()) {
            chips += when (shortVCodec) {
                "AVC", "H264" -> "H.264"
                "HEVC", "H265" -> "HEVC"
                "AV01" -> "AV1"
                else -> shortVCodec
            }
        }

        val layout = when (audioChannels) {
            1 -> "Mono"
            2 -> "Stereo"
            6 -> "5.1"
            8 -> "7.1"
            else -> ""
        }
        val langOrCodec = audioLanguage.uppercase(Locale.ROOT).ifBlank {
            audioCodec.substringAfter('/').uppercase(Locale.ROOT).takeIf { it.isNotBlank() && it != "—" }.orEmpty()
        }
        val audioChip = listOf(langOrCodec, layout).filter { it.isNotBlank() }.joinToString(" ")
        if (audioChip.isNotBlank()) chips += audioChip

        if (decoderBadge.isNotBlank() && decoderBadge != "—") chips += decoderBadge

        val cleanProvider = providerName.trim().replace('\n', ' ')
        if (cleanProvider.isNotBlank()) chips += "via $cleanProvider"

        return chips
    }

    /** Containers whose ffmpeg demuxers in mpv are markedly more tolerant than Media3's extractors. */
    private val legacyContainerExtensions = listOf(
        ".avi", ".divx", ".wmv", ".asf", ".flv", ".mpg", ".mpeg", ".m2v", ".ogv", ".rm", ".rmvb", ".vob",
    )

    /**
     * Engine choice for the `AUTO` preference. ExoPlayer stays the default — it starts faster and
     * handles HLS/DASH/MP4/MKV/TS best — but the legacy containers below are parsed far more
     * reliably by the ffmpeg demuxers inside mpv, so `AUTO` starts those on mpv instead of burning a
     * failed ExoPlayer load and an error card before the failover runs.
     *
     * Only the path is inspected: query strings carry tokens and ids, never a container.
     */
    fun autoEnginePrefersMpv(url: String?): Boolean {
        val clean = url?.trim().orEmpty()
        if (clean.isEmpty()) return false
        val path = clean.substringBefore('?').substringBefore('#').lowercase()
        return legacyContainerExtensions.any { path.endsWith(it) }
    }

    /**
     * Prevents blind ExoPlayer -> MPV auto-failover on errors that libmpv cannot possibly solve
     * (HTTP 4xx/5xx, dead/unreachable hosts, png2webp corrupted image segments).
     * Only codec, container, demuxer, audio-sink, and format compatibility failures escalate to MPV.
     */
    fun shouldAutoFailoverExoToMpv(errorMessage: String?): Boolean {
        val msg = errorMessage?.trim()?.lowercase(Locale.ROOT).orEmpty()
        if (msg.isEmpty()) return false
        val nonEngineMarkers = listOf(
            "png2webp",
            "replaced with an image",
            "http 400",
            "http 401",
            "http 403",
            "http 404",
            "http 410",
            "http 426",
            "http 428",
            "http 429",
            "http 451",
            "http 500",
            "http 502",
            "http 503",
            "http 504",
            "response code: 40",
            "response code: 410",
            "response code: 429",
            "response code: 50",
            "bad_http_status",
            "unknownhost",
            "unable to resolve host",
            "connection refused",
            "connectexception",
            "network_failed",
            "network_timeout",
            "network_connection",
            "sockettimeoutexception",
            "io_network",
            "io_file_not_found",
            "cleartext",
        )
        if (nonEngineMarkers.any { msg.contains(it) }) return false
        return true
    }

    /**
     * In MYTHOS, bundled Media3 extension decoders cover audio (FFmpeg) and AV1 (libgav1) — not H.264/HEVC video.
     * Avoid tearing down and rebuilding ExoPlayer as SOFTWARE on pure video/runtime failures where FFmpeg
     * cannot replace MediaCodec, preventing needless AUTO -> SOFTWARE -> HARDWARE -> MPV bouncing.
     */
    fun shouldEscalateAutoToSoftwareDecoder(errorCode: Int, causeMessage: String?): Boolean {
        if (errorCode == 1004) return false // ERROR_CODE_FAILED_RUNTIME_CHECK (often subtitle/surface/UI)
        if (errorCode in 5000..5999) return true // AudioTrack / AudioSink / AudioOffload failures
        val msg = causeMessage.orEmpty().lowercase(Locale.ROOT)
        val audioOrAv1Hints = listOf(
            "audio",
            "aac",
            "ac3",
            "ac-3",
            "eac3",
            "ec-3",
            "dts",
            "dca",
            "truehd",
            "mlp",
            "flac",
            "opus",
            "vorbis",
            "pcm",
            "iamf",
            "mpegh",
            "mpegh3da",
            "av01",
            "av1",
            "ffmpeg",
        )
        return audioOrAv1Hints.any { msg.contains(it) }
    }
}
