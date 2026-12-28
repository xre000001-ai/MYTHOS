package app.mythos.core.player.mpv

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MpvHi10pFallbackTest {

    @Test
    fun markersSpreadAcrossHintsStillCountAsHi10p() {
        // Title says 10-bit, file name says x264 — the pair only exists across the two hints.
        assertTrue(mpvPlaybackHintsIndicateHi10p("Show S01E01 [10-bit]", "https://cdn/x/show.x264.mkv"))
        assertTrue(mpvPlaybackHintsIndicateHi10p("[Hi10P]", null))
        assertTrue(mpvPlaybackHintsIndicateHi10p("10 bit", "h.264"))
    }

    @Test
    fun hevcHintsNeverTriggerTheH264Fallback() {
        assertFalse(mpvPlaybackHintsIndicateHi10p("Show [10-bit]", "show.x265.mkv"))
        assertFalse(mpvPlaybackHintsIndicateHi10p("Movie 10-bit HEVC", "movie.hevc.mp4"))
    }

    @Test
    fun ordinaryHintsDoNotTrigger() {
        assertFalse(mpvPlaybackHintsIndicateHi10p("Show S01E01 1080p", "https://cdn/x/show.x264.mkv"))
        assertFalse(mpvPlaybackHintsIndicateHi10p(null, ""))
    }
}
