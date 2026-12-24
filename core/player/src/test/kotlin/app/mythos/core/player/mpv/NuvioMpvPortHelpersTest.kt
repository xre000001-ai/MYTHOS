package app.mythos.core.player.mpv

import app.mythos.core.player.ReceiveWindow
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
}
