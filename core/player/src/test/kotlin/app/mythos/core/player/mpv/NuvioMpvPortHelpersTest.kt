package app.mythos.core.player.mpv

import app.mythos.core.player.ReceiveWindow
import app.mythos.core.player.StreamPlaybackPolicy
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class NuvioMpvPortHelpersTest {

    @Test
    fun extractUserAgentAndHeaders_splitsCaseInsensitiveUaAndKeepsOtherHeaders() {
        val (ua, others) = extractMpvUserAgentAndHeaders(
            mapOf(
                "user-agent" to "CustomAgent/1.0",
                "Referer" to "https://example.com/",
                "Origin" to "https://example.com",
                "Empty" to "   ",
            ),
        )
        assertThat(ua).isEqualTo("CustomAgent/1.0")
        assertThat(others).containsExactly(
            "Referer", "https://example.com/",
            "Origin", "https://example.com",
        )
    }

    @Test
    fun clearKeyLavfOptions_formatsLengthPrefixedQuoting() {
        val encoded = clearKeyLavfOptions("abcd:1234,ef01:5678")
        assertThat(encoded).isEqualTo("cenc_decryption_keys=%19%abcd=1234:ef01=5678,decryption_keys=%19%abcd=1234:ef01=5678")
    }

    @Test
    fun buildMpvLavfOptions_alwaysAllowsDisguisedHlsExtensions() {
        val defaults = buildMpvLavfOptions(null)
        assertThat(defaults).contains("allowed_extensions=ALL")
        assertThat(defaults).contains("allowed_segment_extensions=ALL")
        assertThat(defaults).contains("extension_picky=0")
        // A capped probe is what makes the duration appear quickly on slow hosts.
        assertThat(defaults).contains("probesize=2000000")
        assertThat(defaults).contains("analyzeduration=3000000")
        assertThat(buildMpvLavfOptions("   ")).isEqualTo(buildMpvLavfOptions(null))
        val withKey = buildMpvLavfOptions("abcd:1234")
        assertThat(withKey).contains("cenc_decryption_keys=%9%abcd=1234")
        assertThat(withKey).contains("decryption_keys=%9%abcd=1234")
    }

    @Test
    fun mpvPlaybackPositionSec_usesAudioClockWhenVideoPtsGlitchesToZero() {
        assertThat(
            mpvPlaybackPositionSec(timePosSec = 0.0, audioPtsSec = 145.2, seeking = false, audioDelaySec = 0.0),
        ).isWithin(0.01).of(145.2)
        assertThat(
            mpvPlaybackPositionSec(timePosSec = 0.0, audioPtsSec = 145.2, seeking = true, audioDelaySec = 0.0),
        ).isWithin(0.01).of(0.0)
        assertThat(
            mpvPlaybackPositionSec(timePosSec = 140.0, audioPtsSec = 145.2, seeking = false, audioDelaySec = 0.0),
        ).isWithin(0.01).of(140.0)
    }

    @Test
    fun isMpvPositionFromMediaRequest_ignoresStalePreviousFilePath() {
        val baseline = mpvPathBaselineForRequest(
            url = "https://new/stream.m3u8",
            requestedUrl = "https://old/stream.m3u8",
            pathAtRequest = null,
            currentPath = "https://old/stream.m3u8",
        )
        assertThat(baseline).isEqualTo("https://old/stream.m3u8")
        assertThat(isMpvPositionFromMediaRequest("https://new/stream.m3u8", baseline, "https://old/stream.m3u8")).isFalse()
        assertThat(isMpvPositionFromMediaRequest("https://new/stream.m3u8", baseline, "https://new/stream.m3u8")).isTrue()
        assertThat(isMpvPositionFromMediaRequest("https://new/stream.m3u8", baseline, "https://cdn/variant.m3u8")).isTrue()
    }

    @Test
    fun hi10pHintDetection_matchesH264TenBitAndIgnoresHevc() {
        assertThat(mpvPlaybackHintsIndicateHi10p("Movie.1080p.x264.10bit.BluRay.mkv")).isTrue()
        assertThat(mpvPlaybackHintsIndicateHi10p("Anime.Hi10P.1080p.mkv")).isTrue()
        assertThat(mpvPlaybackHintsIndicateHi10p("Movie.2160p.x265.10bit.HDR.mkv")).isFalse()
    }

    @Test
    fun startupWatchdog_triggersSurfaceIdleAndStallTimeouts() {
        var c = MpvStartupWatchdogPolicy.Counters()
        repeat(MpvStartupWatchdogPolicy.surfaceWaitTicks - 1) {
            val s = MpvStartupWatchdogPolicy.step(
                MpvStartupWatchdogPolicy.Input(true, waitingForSurface = true, idleActive = false, cacheProgressing = false, counters = c),
            )
            assertThat(s.action).isEqualTo(MpvStartupWatchdogPolicy.Action.Continue)
            c = s.counters
        }
        val finalSurface = MpvStartupWatchdogPolicy.step(
            MpvStartupWatchdogPolicy.Input(true, waitingForSurface = true, idleActive = false, cacheProgressing = false, counters = c),
        )
        assertThat(finalSurface.action).isEqualTo(MpvStartupWatchdogPolicy.Action.SurfaceTimeout)
    }

    @Test
    fun startupWatchdog_allowsSlowActiveDownloadsPastThirtySeconds() {
        var c = MpvStartupWatchdogPolicy.Counters()
        // 80 ticks * 500ms = 40s (> old 30s hard cap): actively downloading must continue cleanly.
        repeat(80) { tick ->
            val s = MpvStartupWatchdogPolicy.step(
                MpvStartupWatchdogPolicy.Input(
                    enabled = true,
                    waitingForSurface = false,
                    idleActive = false,
                    cacheProgressing = tick % 4 == 0,
                    counters = c,
                ),
            )
            assertThat(s.action).isEqualTo(MpvStartupWatchdogPolicy.Action.Continue)
            c = s.counters
        }
    }

    @Test
    fun trackRefreshGate_detectsStaleAfterMarkStale() {
        val gate = MpvTrackRefreshGate()
        assertThat(gate.isStale).isTrue()
        gate.onRefreshStarted()
        assertThat(gate.isStale).isFalse()
        gate.markStale()
        assertThat(gate.isStale).isTrue()
    }

    @Test
    fun receiveWindow_respectsKernelCeiling() {
        assertThat(ReceiveWindow.shouldAsk(grantedBytes = 10 * 1024 * 1024, tuningCeilingBytes = 6 * 1024 * 1024)).isTrue()
        assertThat(ReceiveWindow.shouldAsk(grantedBytes = 6 * 1024 * 1024, tuningCeilingBytes = 6 * 1024 * 1024)).isFalse()
        assertThat(ReceiveWindow.shouldAsk(grantedBytes = ReceiveWindow.UNKNOWN_CEILING_MIN_GRANT, tuningCeilingBytes = null)).isTrue()
        assertThat(ReceiveWindow.shouldAsk(grantedBytes = ReceiveWindow.REQUEST_BYTES, tuningCeilingBytes = null)).isFalse()
    }

    @Test
    fun extractUserAgentAndHeaders_stripsUnsafeAndHopByHopHeaders() {
        val (ua, others) = extractMpvUserAgentAndHeaders(
            mapOf(
                "Host" to "bad.example",
                "Range" to "bytes=0-100",
                "Connection" to "keep-alive",
                "Content-Length" to "512",
                "Accept-Encoding" to "gzip",
                "Referer" to "https://cdn.example/",
                "X-Bad" to "v\r\ninjected",
            ),
        )
        assertThat(ua).isEqualTo(StreamPlaybackPolicy.DEFAULT_USER_AGENT)
        assertThat(others).containsExactly("Referer", "https://cdn.example/")
    }

    @Test
    fun exoToMpvFailoverAndAutoToSoftwareGuards_skipNonEngineAndVideoOnlyFailures() {
        assertThat(StreamPlaybackPolicy.shouldAutoFailoverExoToMpv("ERROR_CODE_IO_BAD_HTTP_STATUS: HTTP 404")).isFalse()
        assertThat(StreamPlaybackPolicy.shouldAutoFailoverExoToMpv("Upstream CDN error: png2webp")).isFalse()
        assertThat(StreamPlaybackPolicy.shouldAutoFailoverExoToMpv("ERROR_CODE_IO_NETWORK_FAILED: Unable to resolve host")).isFalse()
        assertThat(StreamPlaybackPolicy.shouldAutoFailoverExoToMpv("ERROR_CODE_IO_BAD_HTTP_STATUS: response code: 502")).isFalse()
        assertThat(StreamPlaybackPolicy.shouldAutoFailoverExoToMpv("ERROR_CODE_DECODING_FAILED: MediaCodecVideoRenderer")).isTrue()
        assertThat(StreamPlaybackPolicy.shouldAutoFailoverExoToMpv("ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED")).isTrue()

        assertThat(StreamPlaybackPolicy.shouldEscalateAutoToSoftwareDecoder(1004, "runtime check failed")).isFalse()
        assertThat(StreamPlaybackPolicy.shouldEscalateAutoToSoftwareDecoder(4003, "c2.qti.avc.decoder failed")).isFalse()
        assertThat(StreamPlaybackPolicy.shouldEscalateAutoToSoftwareDecoder(5001, "AudioSink init failed")).isTrue()
        assertThat(StreamPlaybackPolicy.shouldEscalateAutoToSoftwareDecoder(4001, "video/av01 decoder failed")).isTrue()
        assertThat(StreamPlaybackPolicy.shouldEscalateAutoToSoftwareDecoder(4001, "audio/eac3 unsupported")).isTrue()
    }
}
