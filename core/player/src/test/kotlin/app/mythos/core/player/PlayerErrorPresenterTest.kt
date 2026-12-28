package app.mythos.core.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerErrorPresenterTest {

    @Test
    fun disguisedSegmentIsReportedAsABrokenSource() {
        val advice = PlayerErrorPresenter.summarize(
            "Upstream CDN error: the video segment was replaced by a 72 B image (png2webp), so the source itself is broken",
        )
        assertEquals(PlayerErrorPresenter.Kind.SOURCE_BROKEN, advice.kind)
        assertFalse(advice.retryWorthwhile)
        assertTrue(advice.hint.contains("another source", ignoreCase = true))
    }

    @Test
    fun http403IsAccessDeniedAndWorthRetryingOnce() {
        val advice = PlayerErrorPresenter.summarize(
            "ERROR_CODE_IO_BAD_HTTP_STATUS · InvalidResponseCodeException: HTTP 403",
        )
        assertEquals(PlayerErrorPresenter.Kind.ACCESS, advice.kind)
        assertTrue(advice.title.contains("403"))
        assertTrue(advice.retryWorthwhile)
    }

    @Test
    fun http404And410AreGoneForGood() {
        for (code in listOf(404, 410)) {
            val advice = PlayerErrorPresenter.summarize("ERROR_CODE_IO_BAD_HTTP_STATUS · HTTP $code")
            assertEquals(PlayerErrorPresenter.Kind.NOT_FOUND, advice.kind)
            assertFalse("HTTP $code should not be presented as retryable", advice.retryWorthwhile)
        }
    }

    @Test
    fun rateLimitAndServerErrorsAreTransient() {
        assertEquals(
            PlayerErrorPresenter.Kind.RATE_LIMITED,
            PlayerErrorPresenter.summarize("HTTP 429").kind,
        )
        val server = PlayerErrorPresenter.summarize("ERROR_CODE_IO_SERVER_ERROR · HttpDataSourceException: HTTP 503")
        assertEquals(PlayerErrorPresenter.Kind.SERVER, server.kind)
        assertTrue(server.retryWorthwhile)
    }

    @Test
    fun networkFailuresAreNamedAsNetworkFailures() {
        for (text in listOf(
            "ERROR_CODE_IO_NETWORK_CONNECTION_FAILED · SocketTimeoutException: timeout",
            "UnknownHostException: cdn.example",
            "ConnectException: Connection refused",
            "SSLHandshakeException: handshake failed",
        )) {
            assertEquals(text, PlayerErrorPresenter.Kind.NETWORK, PlayerErrorPresenter.summarize(text).kind)
        }
    }

    @Test
    fun decoderFailuresPointAtTheOtherEngines() {
        val advice = PlayerErrorPresenter.summarize(
            "ERROR_CODE_DECODING_FAILED · MediaCodecRenderer\$DecoderInitializationException: Decoder init failed: OMX.qcom.video.decoder.hevc",
        )
        assertEquals(PlayerErrorPresenter.Kind.DECODER, advice.kind)
        assertTrue(advice.hint.contains("MPV", ignoreCase = true))
    }

    @Test
    fun mpvStartupFailuresPointBackAtExoPlayer() {
        for (text in listOf(
            "MPV stayed idle after loading stream",
            "MPV surface timed out",
            "MPV: libmpv failed to start",
        )) {
            val advice = PlayerErrorPresenter.summarize(text)
            assertEquals(text, PlayerErrorPresenter.Kind.DECODER, advice.kind)
            assertTrue(advice.hint.contains("ExoPlayer", ignoreCase = true))
        }
    }

    @Test
    fun parserFailuresAreUnsupportedStreams() {
        val advice = PlayerErrorPresenter.summarize(
            "ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED · UnrecognizedInputFormatException: None of the available extractors could read the stream",
        )
        assertEquals(PlayerErrorPresenter.Kind.FORMAT, advice.kind)
    }

    @Test
    fun liveWindowIsCalledOut() {
        val advice = PlayerErrorPresenter.summarize("ERROR_CODE_IO_BAD_HTTP_STATUS · seek past the live window")
        assertEquals(PlayerErrorPresenter.Kind.LIVE_WINDOW, advice.kind)
    }

    @Test
    fun unknownAndEmptyInputStillProduceAHeadline() {
        for (text in listOf(null, "", "ERROR_CODE_UNSPECIFIED")) {
            val advice = PlayerErrorPresenter.summarize(text)
            assertEquals(PlayerErrorPresenter.Kind.UNKNOWN, advice.kind)
            assertTrue(advice.title.isNotBlank())
            assertTrue(advice.hint.isNotBlank())
            assertTrue(advice.retryWorthwhile)
        }
    }

    @Test
    fun aPathThatMerelyContainsThreeDigitsIsNotAnHttpStatus() {
        val advice = PlayerErrorPresenter.summarize(
            "ERROR_CODE_IO_UNSPECIFIED · failed to open http://cdn.example/403/segment.ts",
        )
        assertEquals(PlayerErrorPresenter.Kind.UNKNOWN, advice.kind)
    }
}
