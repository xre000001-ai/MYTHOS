package app.mythos.core.player

import com.google.common.truth.Truth.assertThat
import org.junit.Assert.assertEquals
import org.junit.Test

class StreamPlaybackPolicyTest {

    @Test
    fun unknownDurationIsNotLiveAndTheBodyBeatsALyingContentType() {
        // A VOD whose duration has not arrived yet must not claim to be a live stream.
        assertEquals("00:05 / --:--", StreamPlaybackPolicy.formatPlayerRuntime(5_000L, 0L, false, false))
        assertEquals("● LIVE", StreamPlaybackPolicy.formatPlayerRuntime(0L, 0L, false, true))
        assertEquals("01:05 / 10:00", StreamPlaybackPolicy.formatPlayerRuntime(65_000L, 600_000L, false, false))

        // The bytes decide what has to be parsed; the header is only a fallback.
        assertEquals(
            "application/x-mpegURL",
            StreamPlaybackPolicy.sniffManifestMimeType("application/dash+xml", "#EXTM3U\n#EXT-X-VERSION:3\n"),
        )
        assertEquals(
            "application/vnd.ms-sstr+xml",
            StreamPlaybackPolicy.sniffManifestMimeType(
                "application/vnd.apple.mpegurl",
                "<SmoothStreamingMedia MajorVersion=\"2\"></SmoothStreamingMedia>",
            ),
        )
        assertEquals(
            "application/x-mpegURL",
            StreamPlaybackPolicy.sniffManifestMimeType("application/vnd.apple.mpegurl", "<html>gateway</html>"),
        )

        // A Dolby Vision MIME label is still Dolby Vision, not HDR10.
        assertEquals(
            "Dolby Vision",
            StreamPlaybackPolicy.classifyDynamicRange("video/dolby-vision", isPqTransfer = true, isHlgTransfer = false),
        )
    }

    @Test
    fun guessContainerMimeType_coversTheLongTailOfContainers() {
        assertEquals("video/mp4", StreamPlaybackPolicy.guessContainerMimeType("https://cdn/x/clip.3gp"))
        assertEquals("video/mp4", StreamPlaybackPolicy.guessContainerMimeType("https://cdn/x/chunk.m4s"))
        assertEquals("audio/mp4", StreamPlaybackPolicy.guessContainerMimeType("https://cdn/x/song.m4a"))
        assertEquals("audio/aac", StreamPlaybackPolicy.guessContainerMimeType("https://cdn/x/song.aac"))
        assertEquals("audio/mpeg", StreamPlaybackPolicy.guessContainerMimeType("https://cdn/x/song.mp3"))
        assertEquals("audio/ogg", StreamPlaybackPolicy.guessContainerMimeType("https://cdn/x/song.ogg"))
        assertEquals("audio/opus", StreamPlaybackPolicy.guessContainerMimeType("https://cdn/x/song.opus"))
        assertEquals("audio/flac", StreamPlaybackPolicy.guessContainerMimeType("https://cdn/x/song.flac"))
        assertEquals("video/x-msvideo", StreamPlaybackPolicy.guessContainerMimeType("https://cdn/x/old.avi"))
    }


    @Test
    fun sanitizeHeaders_stripsBlockedAndHopByHopHeaders() {
        val result = StreamPlaybackPolicy.sanitizeHeaders(
            mapOf(
                "Range" to "bytes=0-100",
                "Host" to "evil.example",
                "Content-Length" to "999",
                "Accept-Encoding" to "gzip",
                "Connection" to "close",
                "Transfer-Encoding" to "chunked",
                "Keep-Alive" to "timeout=5",
                "Upgrade" to "h2c",
                "Referer" to "https://cdn.example.com/",
                "Authorization" to "Bearer abc",
                "User-Agent" to "CustomPlayer/2.0",
            ),
        )
        assertThat(result.userAgent).isEqualTo("CustomPlayer/2.0")
        assertThat(result.headers.keys).containsExactly("Referer", "Authorization")
        assertThat(result.headers["Referer"]).isEqualTo("https://cdn.example.com/")
    }

    @Test
    fun sanitizeHeaders_blocksCrlfInjectionAndDeduplicatesCaseInsensitively() {
        val result = StreamPlaybackPolicy.sanitizeHeaders(
            mapOf(
                "X-Bad" to "val\r\nInjected: 1",
                "X-Bad\nName" to "nope",
                "referer" to "https://first.example",
                "Referer" to "https://second.example",
                "   " to "ignored",
            ),
        )
        assertThat(result.headers.keys).containsExactly("Referer")
        assertThat(result.headers["Referer"]).isEqualTo("https://second.example")
    }

    @Test
    fun guessContainerMimeType_detectsPathsSchemesAndQueryHints() {
        assertThat(StreamPlaybackPolicy.guessContainerMimeType("https://a.com/live/master.m3u8?token=xyz"))
            .isEqualTo("application/x-mpegURL")
        assertThat(StreamPlaybackPolicy.guessContainerMimeType("https://a.com/stream?ext=m3u8"))
            .isEqualTo("application/x-mpegURL")
        assertThat(StreamPlaybackPolicy.guessContainerMimeType("https://a.com/manifest.mpd"))
            .isEqualTo("application/dash+xml")
        assertThat(StreamPlaybackPolicy.guessContainerMimeType("https://a.com/stream?format=dash"))
            .isEqualTo("application/dash+xml")
        assertThat(StreamPlaybackPolicy.guessContainerMimeType("https://a.com/video.ism/Manifest"))
            .isEqualTo("application/vnd.ms-sstr+xml")
        assertThat(StreamPlaybackPolicy.guessContainerMimeType("rtsp://cam.local:554/stream1"))
            .isEqualTo("application/x-rtsp")
        assertThat(StreamPlaybackPolicy.guessContainerMimeType("https://a.com/iptv/user/pass/99.ts"))
            .isEqualTo("video/mp2t")
        assertThat(StreamPlaybackPolicy.guessContainerMimeType("https://a.com/dl/movie.mkv?sig=1"))
            .isEqualTo("video/x-matroska")
        assertThat(StreamPlaybackPolicy.guessContainerMimeType("https://a.com/dl/movie.mp4"))
            .isEqualTo("video/mp4")
        assertThat(StreamPlaybackPolicy.guessContainerMimeType("https://a.com/dl/clip.webm"))
            .isEqualTo("video/webm")
        assertThat(StreamPlaybackPolicy.guessContainerMimeType("https://a.com/dl/legacy.flv"))
            .isEqualTo("video/x-flv")
        assertThat(StreamPlaybackPolicy.guessContainerMimeType("https://a.com/opaque/stream123?id=42"))
            .isNull()
        assertThat(StreamPlaybackPolicy.guessContainerMimeType("https://api.cyneva.space/api/v1/proxy/hls/3xt1vVAT?token=abc"))
            .isEqualTo("application/x-mpegURL")
        assertThat(StreamPlaybackPolicy.guessContainerMimeType("https://cdn.example/stream/m3u8_master"))
            .isEqualTo("application/x-mpegURL")
        assertThat(StreamPlaybackPolicy.guessContainerMimeType("https://cdn.example/hls/movie.mp4"))
            .isEqualTo("video/mp4")
        val sanitizedAscii = StreamPlaybackPolicy.sanitizeHeaders(
            mapOf("Referer" to "https://valid.example/", "X-Bad" to "café", "Bad\nKey" to "x"),
        )
        assertThat(sanitizedAscii.headers.keys).containsExactly("Referer")
    }

    @Test
    fun guessSubtitleMimeType_handlesAllCommonFormatsAndQueryStrings() {
        assertThat(StreamPlaybackPolicy.guessSubtitleMimeType("https://a.com/en.vtt?t=1")).isEqualTo("text/vtt")
        assertThat(StreamPlaybackPolicy.guessSubtitleMimeType("https://a.com/sub?format=vtt")).isEqualTo("text/vtt")
        assertThat(StreamPlaybackPolicy.guessSubtitleMimeType("https://a.com/sub?file=track.ass")).isEqualTo("text/x-ssa")
        assertThat(StreamPlaybackPolicy.guessSubtitleMimeType("https://a.com/en.ass")).isEqualTo("text/x-ssa")
        assertThat(StreamPlaybackPolicy.guessSubtitleMimeType("https://a.com/en.ssa")).isEqualTo("text/x-ssa")
        assertThat(StreamPlaybackPolicy.guessSubtitleMimeType("https://a.com/en.ttml")).isEqualTo("application/ttml+xml")
        assertThat(StreamPlaybackPolicy.guessSubtitleMimeType("https://a.com/en.srt?dl=1")).isEqualTo("application/x-subrip")
        assertThat(StreamPlaybackPolicy.guessSubtitleMimeType("https://subs5.strem.io/en/download/file/1952160592", "movie.en.vtt")).isEqualTo("text/vtt")
        assertThat(StreamPlaybackPolicy.guessSubtitleMimeType("https://subs5.strem.io/en/download/file/1952160592", "ep1.ass")).isEqualTo("text/x-ssa")
    }

    @Test
    fun retryAndBackoffPolicies_handleTransientVsPermanentCodes() {
        assertThat(StreamPlaybackPolicy.shouldRetryHttpStatus(408)).isTrue()
        assertThat(StreamPlaybackPolicy.shouldRetryHttpStatus(429)).isTrue()
        assertThat(StreamPlaybackPolicy.shouldRetryHttpStatus(502)).isTrue()
        assertThat(StreamPlaybackPolicy.shouldRetryHttpStatus(503)).isTrue()
        assertThat(StreamPlaybackPolicy.shouldRetryHttpStatus(401)).isFalse()
        assertThat(StreamPlaybackPolicy.shouldRetryHttpStatus(403)).isFalse()
        assertThat(StreamPlaybackPolicy.shouldRetryHttpStatus(404)).isFalse()
        assertThat(StreamPlaybackPolicy.shouldRetryHttpStatus(416)).isFalse()
        assertThat(StreamPlaybackPolicy.isRecoverableHttpStatus(416)).isTrue()

        assertThat(StreamPlaybackPolicy.backoffDelayMs(1)).isEqualTo(400L)
        assertThat(StreamPlaybackPolicy.backoffDelayMs(6)).isEqualTo(3_500L)
        assertThat(StreamPlaybackPolicy.backoffDelayMs(99)).isEqualTo(3_500L)
    }

    @Test
    fun isDecoderError_neverTriggersOnIoOrParsingErrors() {
        assertThat(StreamPlaybackPolicy.isDecoderError(StreamPlaybackPolicy.CODE_IO_UNSPECIFIED, "Range unsupported")).isFalse()
        assertThat(StreamPlaybackPolicy.isDecoderError(StreamPlaybackPolicy.CODE_IO_BAD_HTTP_STATUS, "codec unsupported")).isFalse()
        assertThat(StreamPlaybackPolicy.isDecoderError(3001, "unsupported container")).isFalse()
        assertThat(StreamPlaybackPolicy.isDecoderError(StreamPlaybackPolicy.CODE_DECODING_FAILED, null)).isTrue()
        assertThat(StreamPlaybackPolicy.isDecoderError(StreamPlaybackPolicy.CODE_AUDIO_OFFLOAD_INIT_FAILED, null)).isTrue()
        assertThat(StreamPlaybackPolicy.isDecoderError(9999, "NO_EXCEEDS_CAPABILITIES")).isTrue()
    }

    @Test
    fun isRecoverableIoError_handles416AndTransientStatusesOnly() {
        assertThat(StreamPlaybackPolicy.isRecoverableIoError(StreamPlaybackPolicy.CODE_IO_UNSPECIFIED, null)).isTrue()
        assertThat(StreamPlaybackPolicy.isRecoverableIoError(StreamPlaybackPolicy.CODE_IO_NETWORK_TIMEOUT, null)).isTrue()
        assertThat(StreamPlaybackPolicy.isRecoverableIoError(StreamPlaybackPolicy.CODE_IO_READ_OUT_OF_RANGE, null)).isTrue()
        assertThat(StreamPlaybackPolicy.isRecoverableIoError(StreamPlaybackPolicy.CODE_IO_BAD_HTTP_STATUS, 416)).isTrue()
        assertThat(StreamPlaybackPolicy.isRecoverableIoError(StreamPlaybackPolicy.CODE_IO_BAD_HTTP_STATUS, 503)).isTrue()
        assertThat(StreamPlaybackPolicy.isRecoverableIoError(StreamPlaybackPolicy.CODE_IO_BAD_HTTP_STATUS, 404)).isFalse()
        assertThat(StreamPlaybackPolicy.isRecoverableIoError(StreamPlaybackPolicy.CODE_IO_BAD_HTTP_STATUS, 403)).isFalse()
        assertThat(StreamPlaybackPolicy.isRecoverableIoError(StreamPlaybackPolicy.CODE_DECODING_FAILED, null)).isFalse()
    }

    @Test
    fun clampSeekPosition_guardsAgainstEofSeekAndHandlesLiveAndShortClips() {
        assertThat(StreamPlaybackPolicy.clampSeekPosition(-500L, 60_000L)).isEqualTo(0L)
        assertThat(StreamPlaybackPolicy.clampSeekPosition(60_000L, 60_000L)).isEqualTo(58_500L)
        assertThat(StreamPlaybackPolicy.clampSeekPosition(30_000L, 60_000L)).isEqualTo(30_000L)
        assertThat(StreamPlaybackPolicy.clampSeekPosition(2_500L, 2_800L)).isEqualTo(2_500L)
        assertThat(StreamPlaybackPolicy.clampSeekPosition(90_000L, 0L, isLive = true)).isEqualTo(90_000L)
    }

    @Test
    fun classifyEngineBadge_reportsExactVideoAndAudioCombination() {
        assertThat(StreamPlaybackPolicy.classifyEngineBadge("ffmpeghevc", "ffmpegdca", "SW+")).isEqualTo("FFmpeg V+A")
        assertThat(StreamPlaybackPolicy.classifyEngineBadge("ffmpeghevc", "c2.android.aac.decoder", "SW+")).isEqualTo("FFmpeg Video")
        assertThat(StreamPlaybackPolicy.classifyEngineBadge("c2.qti.hevc.decoder", "ffmpegeac3", "AUTO")).isEqualTo("HW + FFmpeg Audio")
        assertThat(StreamPlaybackPolicy.classifyEngineBadge("c2.qti.hevc.decoder", "c2.android.aac.decoder", "AUTO")).isEqualTo("HW")
        assertThat(StreamPlaybackPolicy.classifyEngineBadge("c2.android.av1.decoder", "ffmpegtruehd", "AUTO")).isEqualTo("SW + FFmpeg Audio")
        assertThat(StreamPlaybackPolicy.classifyEngineBadge("", "", "AUTO")).isEqualTo("AUTO")
    }

    @Test
    fun formatHelpers_formatAbLoopAndSleepTimerCleanly() {
        assertThat(StreamPlaybackPolicy.formatAbLoopLabel(null, null)).isEqualTo("A–B Off")
        assertThat(StreamPlaybackPolicy.formatAbLoopLabel(65_000L, null)).isEqualTo("A: 01:05 → ?")
        assertThat(StreamPlaybackPolicy.formatAbLoopLabel(65_000L, 125_000L)).isEqualTo("Loop 01:05–02:05")
        assertThat(StreamPlaybackPolicy.formatRemainingTimer(95_000L)).isEqualTo("1:35")
        assertThat(StreamPlaybackPolicy.formatRemainingTimer(3_720_000L)).isEqualTo("1h02m")
    }

    @Test
    fun sniffManifestMimeType_detectsDashInsideM3u8RelayAndExtensionlessStreams() {
        val mpd = "\uFEFF  <?xml version=\"1.0\"?><MPD xmlns=\"urn:mpeg:dash:schema:mpd:2011\"></MPD>"
        assertThat(StreamPlaybackPolicy.sniffManifestMimeType("application/vnd.apple.mpegurl", mpd))
            .isEqualTo("application/dash+xml")
        assertThat(StreamPlaybackPolicy.sniffManifestMimeType("application/dash+xml", ""))
            .isEqualTo("application/dash+xml")
        assertThat(StreamPlaybackPolicy.sniffManifestMimeType("text/plain", "#EXTM3U\n#EXT-X-VERSION:3\n"))
            .isEqualTo("application/x-mpegURL")
        assertThat(StreamPlaybackPolicy.sniffManifestMimeType("application/octet-stream", "", "https://sun1.warmsquare.top/fine/abc.mpd?s=1"))
            .isEqualTo("application/dash+xml")
        assertThat(StreamPlaybackPolicy.sniffManifestMimeType("text/html", "<html>403</html>"))
            .isNull()
    }

    @Test
    fun manifestParsingAndAlternateMime_handleVidyNashvilleMismatch() {
        assertThat(StreamPlaybackPolicy.looksLikeManifestRelayUrl("https://vidy.example/vh/abc123/p.m3u8")).isTrue()
        assertThat(StreamPlaybackPolicy.looksLikeManifestRelayUrl("https://sun4.warmsquare.top/fine/token")).isTrue()
        assertThat(StreamPlaybackPolicy.looksLikeManifestRelayUrl("https://293c2a7d7dd6-phoenix.baby-beamup.club/t/MTc5ODA2NjI")).isTrue()
        assertThat(StreamPlaybackPolicy.looksLikeManifestRelayUrl("https://293c2a7d7dd6-nexa.baby-beamup.club/t/eyJ1Ijoi")).isTrue()
        assertThat(StreamPlaybackPolicy.looksLikeManifestRelayUrl("https://api.cyneva.space/api/v1/proxy/hls/3xt1vVAT?token=abc")).isTrue()
        assertThat(StreamPlaybackPolicy.looksLikeManifestRelayUrl("https://cdn.example/t/movie.mp4")).isFalse()
        assertThat(StreamPlaybackPolicy.looksLikeManifestRelayUrl("https://sun1.warmsquare.top/b3f8/master.m3u8")).isFalse()
        assertThat(StreamPlaybackPolicy.looksLikeManifestRelayUrl("https://sun2.warmsquare.top/hls/index.m3u8?t=1")).isFalse()
        assertThat(StreamPlaybackPolicy.looksLikeManifestRelayUrl("https://cdn.example/movie.mp4")).isFalse()
        assertThat(StreamPlaybackPolicy.DEFAULT_USER_AGENT)
            .matches("""MYTHOS/\d+\.\d+\.\d+ \(Android; Media3; MPV\)""")

        assertThat(StreamPlaybackPolicy.isManifestParsingError(3002, "Input does not start with the #EXTM3U header.")).isTrue()
        assertThat(StreamPlaybackPolicy.isManifestParsingError(2004, "HTTP 403")).isFalse()
        assertThat(
            StreamPlaybackPolicy.alternateManifestMime(
                "application/x-mpegURL",
                "Input does not start with the #EXTM3U header.",
            ),
        ).isEqualTo("application/dash+xml")
        assertThat(
            StreamPlaybackPolicy.alternateManifestMime(
                "application/dash+xml",
                "XmlPullParserException: unexpected token",
            ),
        ).isEqualTo("application/x-mpegURL")
    }

    @Test
    fun qualityChipsAndRuntime_matchNuvioEnhancedFormat() {
        assertThat(StreamPlaybackPolicy.formatPlayerRuntime(65_000L, 600_000L, showRemaining = false, isLive = false))
            .isEqualTo("01:05 / 10:00")
        assertThat(StreamPlaybackPolicy.formatPlayerRuntime(65_000L, 600_000L, showRemaining = true, isLive = false))
            .isEqualTo("-08:55 / 10:00")
        assertThat(StreamPlaybackPolicy.formatPlayerRuntime(0L, 0L, showRemaining = false, isLive = true))
            .isEqualTo("● LIVE")

        assertThat(StreamPlaybackPolicy.classifyDynamicRange("dvhe.05.06", isPqTransfer = false, isHlgTransfer = false))
            .isEqualTo("Dolby Vision")
        assertThat(StreamPlaybackPolicy.classifyDynamicRange("hvc1", isPqTransfer = true, isHlgTransfer = false))
            .isEqualTo("HDR10")
        assertThat(StreamPlaybackPolicy.classifyDynamicRange("hvc1", isPqTransfer = false, isHlgTransfer = true))
            .isEqualTo("HLG")

        val chips = StreamPlaybackPolicy.buildQualityChips(
            widthPx = 3840,
            heightPx = 2160,
            videoCodec = "video/hevc",
            dynamicRange = "Dolby Vision",
            audioCodec = "audio/eac3-joc",
            audioChannels = 6,
            audioLanguage = "en",
            decoderBadge = "HW",
            providerName = "Vidy",
        )
        assertThat(chips).containsExactly("4K", "Dolby Vision · Atmos", "EN 5.1", "HW", "via Vidy").inOrder()
    }

    @Test
    fun defaultBrowserUserAgent_challengeStatuses_andLoopbackDetection() {
        val defaultSanitized = StreamPlaybackPolicy.sanitizeHeaders(mapOf("Referer" to "https://cdn.example/"))
        assertThat(defaultSanitized.userAgent).isEqualTo(StreamPlaybackPolicy.BROWSER_USER_AGENT)
        assertThat(StreamPlaybackPolicy.isUserAgentChallengeStatus(403)).isTrue()
        assertThat(StreamPlaybackPolicy.isUserAgentChallengeStatus(428)).isTrue()
        assertThat(StreamPlaybackPolicy.isUserAgentChallengeStatus(404)).isFalse()
        assertThat(StreamPlaybackPolicy.isPermanentHttpStatus(426)).isTrue()
        assertThat(StreamPlaybackPolicy.shouldRetryHttpStatus(426)).isFalse()
        assertThat(StreamPlaybackPolicy.isRecoverableIoError(StreamPlaybackPolicy.CODE_IO_BAD_HTTP_STATUS, 426)).isFalse()
        assertThat(StreamPlaybackPolicy.isPermanentHttpStatus(503)).isFalse()
        assertThat(StreamPlaybackPolicy.isLoopbackHost("127.0.0.1")).isTrue()
        assertThat(StreamPlaybackPolicy.isLoopbackHost("localhost")).isTrue()
        assertThat(StreamPlaybackPolicy.isLoopbackHost("[::1]")).isTrue()
        assertThat(StreamPlaybackPolicy.isLoopbackHost("cdn.example.com")).isFalse()
    }

    @Test
    fun decoderPipelinePolicies_handleDv7FallbackExtensionModesAndSwitchTransitions() {
        assertThat(StreamPlaybackPolicy.DEFAULT_USER_AGENT)
            .isEqualTo("MYTHOS/1.9.3 (Android; Media3; MPV)")
        assertThat(StreamPlaybackPolicy.isDecoderError(StreamPlaybackPolicy.CODE_DECODING_RESOURCES_RECLAIMED, null)).isTrue()
        assertThat(StreamPlaybackPolicy.isDecoderError(9999, "AudioSink initialization failed")).isTrue()
        assertThat(StreamPlaybackPolicy.isDecoderError(StreamPlaybackPolicy.CODE_IO_NETWORK_FAILED, "AudioSink")).isFalse()

        assertThat(StreamPlaybackPolicy.isVideoFrameProcessingError(StreamPlaybackPolicy.CODE_VIDEO_FRAME_PROCESSING_FAILED, null)).isTrue()
        assertThat(StreamPlaybackPolicy.isVideoFrameProcessingError(StreamPlaybackPolicy.CODE_VIDEO_FRAME_PROCESSOR_INIT_FAILED, null)).isTrue()
        assertThat(StreamPlaybackPolicy.isVideoFrameProcessingError(0, "VideoSink error")).isTrue()
        assertThat(StreamPlaybackPolicy.isVideoFrameProcessingError(StreamPlaybackPolicy.CODE_DECODING_FAILED, "bad nal")).isFalse()

        assertThat(StreamPlaybackPolicy.resolveExtensionRendererMode("AUTO", ffmpegAvailable = true))
            .isEqualTo(StreamPlaybackPolicy.EXT_RENDERER_MODE_ON)
        assertThat(StreamPlaybackPolicy.resolveExtensionRendererMode("SOFTWARE", ffmpegAvailable = true))
            .isEqualTo(StreamPlaybackPolicy.EXT_RENDERER_MODE_PREFER)
        assertThat(StreamPlaybackPolicy.resolveExtensionRendererMode("HARDWARE", ffmpegAvailable = true))
            .isEqualTo(StreamPlaybackPolicy.EXT_RENDERER_MODE_OFF)
        assertThat(StreamPlaybackPolicy.resolveExtensionRendererMode("SOFTWARE", ffmpegAvailable = false))
            .isEqualTo(StreamPlaybackPolicy.EXT_RENDERER_MODE_OFF)

        assertThat(
            StreamPlaybackPolicy.nextDecoderFallbackMode(
                builtModeName = "AUTO",
                ffmpegAvailable = true,
                autoSwitchEnabled = true,
                triedSoftware = false,
                triedHardware = false,
            ),
        ).isEqualTo("SOFTWARE")
        assertThat(
            StreamPlaybackPolicy.nextDecoderFallbackMode(
                builtModeName = "SOFTWARE",
                ffmpegAvailable = true,
                autoSwitchEnabled = true,
                triedSoftware = true,
                triedHardware = false,
            ),
        ).isEqualTo("HARDWARE")
        assertThat(
            StreamPlaybackPolicy.nextDecoderFallbackMode(
                builtModeName = "SOFTWARE",
                ffmpegAvailable = true,
                autoSwitchEnabled = true,
                triedSoftware = true,
                triedHardware = true,
            ),
        ).isNull()
        assertThat(
            StreamPlaybackPolicy.nextDecoderFallbackMode(
                builtModeName = "HARDWARE",
                ffmpegAvailable = true,
                autoSwitchEnabled = true,
                triedSoftware = false,
                triedHardware = false,
            ),
        ).isNull()
        assertThat(
            StreamPlaybackPolicy.nextDecoderFallbackMode(
                builtModeName = "AUTO",
                ffmpegAvailable = true,
                autoSwitchEnabled = false,
                triedSoftware = false,
                triedHardware = false,
            ),
        ).isNull()

        val merged = StreamPlaybackPolicy.mergeDecoderCandidates(
            primary = listOf("c2.qti.dv.decoder", "c2.qti.hevc.decoder"),
            fallback = listOf("c2.qti.hevc.decoder", "c2.android.hevc.decoder"),
        ) { it }
        assertThat(merged)
            .containsExactly("c2.qti.dv.decoder", "c2.qti.hevc.decoder", "c2.android.hevc.decoder")
            .inOrder()
    }

    @Test
    fun audioOffloadAndSubtitleHeaderAndTx3gPolicies_preventConflictsAnd403s() {
        assertThat(StreamPlaybackPolicy.shouldEnableAudioOffload(passthroughRequested = true, downmixEnabled = false, skipSilenceEnabled = false)).isTrue()
        assertThat(StreamPlaybackPolicy.shouldEnableAudioOffload(passthroughRequested = true, downmixEnabled = true, skipSilenceEnabled = false)).isFalse()
        assertThat(StreamPlaybackPolicy.shouldEnableAudioOffload(passthroughRequested = true, downmixEnabled = false, skipSilenceEnabled = true)).isFalse()
        assertThat(StreamPlaybackPolicy.shouldEnableAudioOffload(passthroughRequested = false, downmixEnabled = false, skipSilenceEnabled = false)).isFalse()

        assertThat(
            StreamPlaybackPolicy.shouldUseVideoHeadersForSubtitle(
                "https://erebus.cursed.st/playlists/movie/27205/1080p.m3u8?token=x",
                "https://erebus.cursed.st/subs/27205/en.vtt",
            ),
        ).isTrue()
        assertThat(
            StreamPlaybackPolicy.shouldUseVideoHeadersForSubtitle(
                "https://erebus.cursed.st/playlists/movie/27205/1080p.m3u8",
                "https://subs5.strem.io/en/download/file/123",
            ),
        ).isFalse()
        assertThat(
            StreamPlaybackPolicy.shouldUseVideoHeadersForSubtitle(
                "https://erebus.cursed.st/playlists/movie/27205/1080p.m3u8",
                "file:///data/user/0/app.mythos.media/cache/sub.srt",
            ),
        ).isFalse()

        assertThat(StreamPlaybackPolicy.guessSubtitleMimeType("https://cdn.example/track.tx3g")).isEqualTo("application/x-quicktime-tx3g")
        assertThat(StreamPlaybackPolicy.guessSubtitleMimeType("https://cdn.example/track?format=mp4vtt")).isEqualTo("application/x-mp4-vtt")
    }

    @Test
    fun malformedContainerRescuePolicies_escalateTolerantExtractorsThenFfmpegDemuxer() {
        assertThat(StreamPlaybackPolicy.isContainerParseOrFormatError(StreamPlaybackPolicy.CODE_PARSING_CONTAINER_MALFORMED, null)).isTrue()
        assertThat(StreamPlaybackPolicy.isContainerParseOrFormatError(StreamPlaybackPolicy.CODE_PARSING_CONTAINER_UNSUPPORTED, null)).isTrue()
        assertThat(StreamPlaybackPolicy.isContainerParseOrFormatError(StreamPlaybackPolicy.CODE_PARSING_MANIFEST_MALFORMED, null)).isFalse()
        assertThat(StreamPlaybackPolicy.isContainerParseOrFormatError(StreamPlaybackPolicy.CODE_IO_NETWORK_FAILED, "corrupt header")).isFalse()
        assertThat(StreamPlaybackPolicy.isContainerParseOrFormatError(0, "UnrecognizedInputFormatException: none of the available extractors")).isTrue()
        assertThat(StreamPlaybackPolicy.isContainerParseOrFormatError(0, "missing moov atom in truncated mp4")).isTrue()

        // Step 1: tolerant Media3 extractors allowed for progressive/HLS malformed containers, skipped for DASH/SS or repeat
        assertThat(
            StreamPlaybackPolicy.shouldTryTolerantExtractors(
                isDash = false,
                isSmoothStreaming = false,
                alreadyTriedTolerant = false,
                errorCode = StreamPlaybackPolicy.CODE_PARSING_CONTAINER_MALFORMED,
                causeMessage = null,
            ),
        ).isTrue()
        assertThat(
            StreamPlaybackPolicy.shouldTryTolerantExtractors(
                isDash = true,
                isSmoothStreaming = false,
                alreadyTriedTolerant = false,
                errorCode = StreamPlaybackPolicy.CODE_PARSING_CONTAINER_MALFORMED,
                causeMessage = null,
            ),
        ).isFalse()
        assertThat(
            StreamPlaybackPolicy.shouldTryTolerantExtractors(
                isDash = false,
                isSmoothStreaming = false,
                alreadyTriedTolerant = true,
                errorCode = StreamPlaybackPolicy.CODE_PARSING_CONTAINER_MALFORMED,
                causeMessage = null,
            ),
        ).isFalse()

        // Step 2: native FFmpeg libavformat demuxer rescues progressive/exotic containers only (never HLS/DASH/SS)
        assertThat(
            StreamPlaybackPolicy.shouldTryFfmpegDemuxer(
                isHls = false,
                isDash = false,
                isSmoothStreaming = false,
                ffmpegAvailable = true,
                alreadyTriedFfmpegDemuxer = false,
                errorCode = StreamPlaybackPolicy.CODE_PARSING_CONTAINER_UNSUPPORTED,
                causeMessage = null,
            ),
        ).isTrue()
        assertThat(
            StreamPlaybackPolicy.shouldTryFfmpegDemuxer(
                isHls = true,
                isDash = false,
                isSmoothStreaming = false,
                ffmpegAvailable = true,
                alreadyTriedFfmpegDemuxer = false,
                errorCode = StreamPlaybackPolicy.CODE_PARSING_CONTAINER_MALFORMED,
                causeMessage = null,
            ),
        ).isFalse()
        assertThat(
            StreamPlaybackPolicy.shouldTryFfmpegDemuxer(
                isHls = false,
                isDash = false,
                isSmoothStreaming = false,
                ffmpegAvailable = false,
                alreadyTriedFfmpegDemuxer = false,
                errorCode = StreamPlaybackPolicy.CODE_PARSING_CONTAINER_MALFORMED,
                causeMessage = null,
            ),
        ).isFalse()
        assertThat(
            StreamPlaybackPolicy.shouldTryFfmpegDemuxer(
                isHls = false,
                isDash = false,
                isSmoothStreaming = false,
                ffmpegAvailable = true,
                alreadyTriedFfmpegDemuxer = true,
                errorCode = StreamPlaybackPolicy.CODE_PARSING_CONTAINER_MALFORMED,
                causeMessage = null,
            ),
        ).isFalse()
    }

    @Test
    fun decode_capability_hint_only_for_unsupported_codec_failures() {
        val hint = StreamPlaybackPolicy.decodeCapabilityHint(
            StreamPlaybackPolicy.CODE_DECODING_FAILED,
            "decoder init failed for video/hevc Main10",
        )
        assertThat(hint).isNotNull()
        assertThat(hint).contains("MPV")

        // HTTP and container problems are retryable/source problems, not device limits.
        assertThat(
            StreamPlaybackPolicy.decodeCapabilityHint(StreamPlaybackPolicy.CODE_IO_BAD_HTTP_STATUS, "HTTP 404"),
        ).isNull()
        assertThat(
            StreamPlaybackPolicy.decodeCapabilityHint(StreamPlaybackPolicy.CODE_PARSING_CONTAINER_MALFORMED, null),
        ).isNull()
    }
}
