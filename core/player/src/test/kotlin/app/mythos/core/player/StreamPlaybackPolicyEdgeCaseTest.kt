package app.mythos.core.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Edge cases for the pure policy surface. Everything here is a claim about correct behaviour, so a
 * failure is either a bug in the code or a wrong claim — both worth knowing before a release.
 */
class StreamPlaybackPolicyEdgeCaseTest {

    // ---------- formatting ----------

    @Test
    fun clocksHandleBoundariesAndNegatives() {
        assertEquals("00:00", StreamPlaybackPolicy.formatCompactClock(0L))
        assertEquals("00:59", StreamPlaybackPolicy.formatCompactClock(59_999L))
        assertEquals("01:00", StreamPlaybackPolicy.formatCompactClock(60_000L))
        assertEquals("59:59", StreamPlaybackPolicy.formatCompactClock(3_599_999L))
        assertEquals("1:00:00", StreamPlaybackPolicy.formatCompactClock(3_600_000L))
        assertEquals("2:03:04", StreamPlaybackPolicy.formatCompactClock(7_384_000L))
        // A negative position (mpv can report one during a seek) must not print "-1:-1".
        assertEquals("00:00", StreamPlaybackPolicy.formatCompactClock(-5_000L))
    }

    @Test
    fun remainingTimerSwitchesToHoursAtSixtyMinutes() {
        assertEquals("0:00", StreamPlaybackPolicy.formatRemainingTimer(0L))
        assertEquals("0:59", StreamPlaybackPolicy.formatRemainingTimer(59_999L))
        assertEquals("59:59", StreamPlaybackPolicy.formatRemainingTimer(3_599_000L))
        assertEquals("1h00m", StreamPlaybackPolicy.formatRemainingTimer(3_600_000L))
        assertEquals("2h03m", StreamPlaybackPolicy.formatRemainingTimer(7_380_000L))
        assertEquals("0:00", StreamPlaybackPolicy.formatRemainingTimer(-1_000L))
    }

    @Test
    fun abLoopLabelIsReadableInEveryState() {
        assertEquals("A–B Off", StreamPlaybackPolicy.formatAbLoopLabel(null, null))
        assertEquals("A: 01:05 → ?", StreamPlaybackPolicy.formatAbLoopLabel(65_000L, null))
        assertEquals("Loop 01:05–02:10", StreamPlaybackPolicy.formatAbLoopLabel(65_000L, 130_000L))
    }

    // ---------- subtitle mime ----------

    @Test
    fun subtitleMimeComesFromPathQueryOrHint() {
        assertEquals("application/x-subrip", StreamPlaybackPolicy.guessSubtitleMimeType("https://x/a.SRT"))
        assertEquals("text/vtt", StreamPlaybackPolicy.guessSubtitleMimeType("https://x/a.vtt?token=1"))
        assertEquals("text/x-ssa", StreamPlaybackPolicy.guessSubtitleMimeType("https://x/a.ass"))
        assertEquals("application/ttml+xml", StreamPlaybackPolicy.guessSubtitleMimeType("https://x/a.dfxp"))
        // Extensionless URL with the format in the query.
        assertEquals("text/vtt", StreamPlaybackPolicy.guessSubtitleMimeType("https://x/sub?format=vtt"))
        assertEquals("text/x-ssa", StreamPlaybackPolicy.guessSubtitleMimeType("https://x/sub?f=ass"))
        assertEquals("application/x-subrip", StreamPlaybackPolicy.guessSubtitleMimeType("https://x/sub?f=srt"))
        // Nothing to go on: the hint label decides.
        assertEquals("text/vtt", StreamPlaybackPolicy.guessSubtitleMimeType("https://x/sub", "English.vtt"))
        assertEquals("application/x-subrip", StreamPlaybackPolicy.guessSubtitleMimeType("https://x/sub", "English SDH"))
    }

    // ---------- headers and hosts ----------

    @Test
    fun loopbackDetectionCoversBracketAndSuffixForms() {
        assertTrue(StreamPlaybackPolicy.isLoopbackHost("localhost"))
        assertTrue(StreamPlaybackPolicy.isLoopbackHost("LOCALHOST"))
        assertTrue(StreamPlaybackPolicy.isLoopbackHost("127.0.0.1"))
        assertTrue(StreamPlaybackPolicy.isLoopbackHost("[::1]"))
        assertTrue(StreamPlaybackPolicy.isLoopbackHost("box.localhost"))
        assertFalse(StreamPlaybackPolicy.isLoopbackHost("10.0.0.2"))
        assertFalse(StreamPlaybackPolicy.isLoopbackHost("example.com"))
        assertFalse(StreamPlaybackPolicy.isLoopbackHost("localhost.example.com"))
    }

    @Test
    fun videoHeadersOnlyGoToTheSameHost() {
        assertTrue(StreamPlaybackPolicy.shouldUseVideoHeadersForSubtitle("https://a.com/v.m3u8", "https://a.com/s.srt"))
        assertTrue(StreamPlaybackPolicy.shouldUseVideoHeadersForSubtitle("https://A.com/v", "https://a.com/s"))
        assertFalse(StreamPlaybackPolicy.shouldUseVideoHeadersForSubtitle("https://a.com/v", "https://cdn.a.com/s"))
        assertFalse(StreamPlaybackPolicy.shouldUseVideoHeadersForSubtitle("https://a.com/v", "not a url"))
    }

    // ---------- decoder classification ----------

    @Test
    fun hardwareDecoderNamesExcludeGoogleImplementations() {
        assertTrue(StreamPlaybackPolicy.isHardwareDecoderName("OMX.qcom.video.decoder.avc"))
        assertTrue(StreamPlaybackPolicy.isHardwareDecoderName("c2.exynos.h264.decoder"))
        assertFalse(StreamPlaybackPolicy.isHardwareDecoderName("c2.android.avc.decoder"))
        assertFalse(StreamPlaybackPolicy.isHardwareDecoderName("OMX.google.h264.decoder"))
        assertFalse(StreamPlaybackPolicy.isHardwareDecoderName("ffmpeg-video"))
        assertFalse(StreamPlaybackPolicy.isHardwareDecoderName(""))
    }

    @Test
    fun codecSelectorFallbackModesKeepTheirPriority() {
        assertEquals("SOFTWARE", StreamPlaybackPolicy.nextDecoderFallbackMode("AUTO", true, true, false, false))
        assertNull(StreamPlaybackPolicy.nextDecoderFallbackMode("AUTO", false, true, false, false))
        assertEquals("HARDWARE", StreamPlaybackPolicy.nextDecoderFallbackMode("SOFTWARE", true, true, true, false))
        assertNull(StreamPlaybackPolicy.nextDecoderFallbackMode("SOFTWARE", true, true, true, true))
        assertNull(StreamPlaybackPolicy.nextDecoderFallbackMode("HARDWARE", true, true, false, false))
        assertNull(StreamPlaybackPolicy.nextDecoderFallbackMode("AUTO", true, false, false, false))
    }

    @Test
    fun decoderCandidatesAreMergedWithoutDuplicates() {
        assertEquals(
            listOf("a", "b", "c"),
            StreamPlaybackPolicy.mergeDecoderCandidates(listOf("a", "b"), listOf("b", "c")) { it },
        )
        assertEquals(listOf("a"), StreamPlaybackPolicy.mergeDecoderCandidates(listOf("a"), emptyList()) { it })
        assertEquals(listOf("b"), StreamPlaybackPolicy.mergeDecoderCandidates(emptyList(), listOf("b")) { it })
    }

    // ---------- retry / error classification ----------

    @Test
    fun backoffIsClampedAtBothEnds() {
        assertEquals(400L, StreamPlaybackPolicy.backoffDelayMs(0))
        assertEquals(400L, StreamPlaybackPolicy.backoffDelayMs(1))
        assertEquals(800L, StreamPlaybackPolicy.backoffDelayMs(2))
        assertEquals(3_500L, StreamPlaybackPolicy.backoffDelayMs(6))
        assertEquals(3_500L, StreamPlaybackPolicy.backoffDelayMs(500))
    }

    @Test
    fun httpStatusesAreClassifiedTheWayTheRecoveryLadderExpects() {
        assertTrue(StreamPlaybackPolicy.isUserAgentChallengeStatus(403))
        assertTrue(StreamPlaybackPolicy.isUserAgentChallengeStatus(428))
        assertFalse(StreamPlaybackPolicy.isUserAgentChallengeStatus(429))
        assertTrue(StreamPlaybackPolicy.isPermanentHttpStatus(410))
        assertFalse(StreamPlaybackPolicy.isPermanentHttpStatus(408))
        assertTrue(StreamPlaybackPolicy.isRecoverableHttpStatus(416))
        assertFalse(StreamPlaybackPolicy.isRecoverableHttpStatus(403))
    }

    @Test
    fun ioErrorsAreRecoverableOnlyWhenRetryingCanHelp() {
        assertTrue(StreamPlaybackPolicy.isRecoverableIoError(StreamPlaybackPolicy.CODE_IO_NETWORK_TIMEOUT, null))
        assertTrue(StreamPlaybackPolicy.isRecoverableIoError(StreamPlaybackPolicy.CODE_IO_BAD_HTTP_STATUS, 503))
        assertTrue(StreamPlaybackPolicy.isRecoverableIoError(StreamPlaybackPolicy.CODE_IO_BAD_HTTP_STATUS, 416))
        assertFalse(StreamPlaybackPolicy.isRecoverableIoError(StreamPlaybackPolicy.CODE_IO_BAD_HTTP_STATUS, 403))
        assertFalse(StreamPlaybackPolicy.isRecoverableIoError(StreamPlaybackPolicy.CODE_PARSING_CONTAINER_MALFORMED, 200))
    }

    @Test
    fun decoderErrorsAreNeverIoOrParsingErrors() {
        assertTrue(StreamPlaybackPolicy.isDecoderError(StreamPlaybackPolicy.CODE_DECODING_FAILED, null))
        assertTrue(StreamPlaybackPolicy.isDecoderError(StreamPlaybackPolicy.CODE_DECODER_INIT_FAILED, null))
        assertFalse(StreamPlaybackPolicy.isDecoderError(StreamPlaybackPolicy.CODE_IO_NETWORK_FAILED, "decoder"))
        assertFalse(StreamPlaybackPolicy.isDecoderError(StreamPlaybackPolicy.CODE_PARSING_CONTAINER_MALFORMED, "codec"))
    }

    @Test
    fun tolerantExtractorsAndFfmpegAreOnlyForProgressiveContainers() {
        val code = StreamPlaybackPolicy.CODE_PARSING_CONTAINER_MALFORMED
        assertTrue(StreamPlaybackPolicy.shouldTryTolerantExtractors(false, false, false, code, null))
        assertFalse(StreamPlaybackPolicy.shouldTryTolerantExtractors(true, false, false, code, null))
        assertFalse(StreamPlaybackPolicy.shouldTryTolerantExtractors(false, true, false, code, null))
        assertFalse(StreamPlaybackPolicy.shouldTryTolerantExtractors(false, false, true, code, null))
        assertTrue(StreamPlaybackPolicy.shouldTryFfmpegDemuxer(false, false, false, true, false, code, null))
        assertFalse(StreamPlaybackPolicy.shouldTryFfmpegDemuxer(true, false, false, true, false, code, null))
        assertFalse(StreamPlaybackPolicy.shouldTryFfmpegDemuxer(false, false, false, false, false, code, null))
    }

    @Test
    fun audioOffloadIsOffWheneverProcessorsRun() {
        assertTrue(StreamPlaybackPolicy.shouldEnableAudioOffload(true, false, false))
        assertFalse(StreamPlaybackPolicy.shouldEnableAudioOffload(true, true, false))
        assertFalse(StreamPlaybackPolicy.shouldEnableAudioOffload(true, false, true))
        assertFalse(StreamPlaybackPolicy.shouldEnableAudioOffload(false, false, false))
    }

    @Test
    fun autoEngineSendsLegacyContainersToMpvOnly() {
        for (url in listOf(
            "https://x/movie.avi",
            "https://x/movie.wmv",
            "https://x/movie.flv",
            "https://x/movie.mpg",
            "https://x/movie.ogv",
            "https://x/movie.rmvb",
            "https://x/MOVIE.AVI?token=abc",
        )) {
            assertTrue(url, StreamPlaybackPolicy.autoEnginePrefersMpv(url))
        }
        for (url in listOf(
            "https://x/movie.mp4",
            "https://x/live.m3u8",
            "https://x/movie.mkv",
            "https://x/manifest.mpd",
            "https://x/stream.ts",
            "https://x/endpoint?type=avi",
            "https://x/stream",
            "",
            null,
        )) {
            assertFalse(url.toString(), StreamPlaybackPolicy.autoEnginePrefersMpv(url))
        }
    }
}
