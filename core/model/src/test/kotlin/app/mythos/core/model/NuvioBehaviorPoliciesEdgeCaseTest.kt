package app.mythos.core.model

import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NuvioBehaviorPoliciesEdgeCaseTest {

    private val utc: ZoneId = ZoneId.of("UTC")
    private fun epoch(y: Int, mo: Int, d: Int, h: Int = 12): Long =
        ZonedDateTime.of(y, mo, d, h, 0, 0, 0, utc).toInstant().toEpochMilli()

    @Test
    fun airtimeRespectsTimezonesAndUnparseableDates() {
        val now = epoch(2026, 12, 19)
        // Date-only: aired on the day itself, not before.
        assertTrue(NuvioBehaviorPolicies.isEpisodeAired("2026-12-19", now, utc))
        assertTrue(NuvioBehaviorPolicies.isEpisodeAired("2026-12-18", now, utc))
        assertFalse(NuvioBehaviorPolicies.isEpisodeAired("2026-12-20", now, utc))
        // Full timestamps are compared as instants, not as dates: 23:00Z today is still in the future
        // when "now" is noon UTC.
        assertFalse(NuvioBehaviorPolicies.isEpisodeAired("2026-12-19T23:00:00Z", now, utc))
        assertTrue(NuvioBehaviorPolicies.isEpisodeAired("2026-12-19T05:00:00Z", now, utc))
        assertTrue(NuvioBehaviorPolicies.isEpisodeAired("2026-12-19T05:00:00+02:00", now, utc))
        // Unknown formats must never hide an episode.
        assertTrue(NuvioBehaviorPolicies.isEpisodeAired("", now, utc))
        assertTrue(NuvioBehaviorPolicies.isEpisodeAired("someday", now, utc))
    }

    @Test
    fun premiereWindowIsSevenDaysEitherSide() {
        val now = epoch(2026, 12, 19)
        assertTrue(NuvioBehaviorPolicies.isWithinPremiereWindow("2026-12-19", now, utc))
        assertTrue(NuvioBehaviorPolicies.isWithinPremiereWindow("2026-12-12", now, utc))
        assertTrue(NuvioBehaviorPolicies.isWithinPremiereWindow("2026-12-26", now, utc))
        assertFalse(NuvioBehaviorPolicies.isWithinPremiereWindow("2026-12-11", now, utc))
        assertFalse(NuvioBehaviorPolicies.isWithinPremiereWindow("2026-12-27", now, utc))
        assertFalse(NuvioBehaviorPolicies.isWithinPremiereWindow("", now, utc))
    }

    @Test
    fun stillImageNeverReusesTheSeriesPoster() {
        assertEquals(
            "https://x/ep.jpg",
            NuvioBehaviorPolicies.resolveCwImageUrl(true, "https://x/ep.jpg", "https://x/bd.jpg", "https://x/p.jpg"),
        )
        // A still equal to the backdrop or poster is not a genuine still.
        assertEquals(
            "https://x/bd.jpg",
            NuvioBehaviorPolicies.resolveCwImageUrl(true, "https://x/bd.jpg", "https://x/bd.jpg", "https://x/p.jpg"),
        )
        assertEquals(
            "https://x/p.jpg",
            NuvioBehaviorPolicies.resolveCwImageUrl(false, "https://x/p.jpg", null, "https://x/p.jpg"),
        )
        assertNull(NuvioBehaviorPolicies.resolveCwImageUrl(false, null, null, null))
    }

    @Test
    fun blurOnlyAppliesToBarelyStartedUnwatchedCards() {
        assertTrue(NuvioBehaviorPolicies.shouldBlurCwThumbnail(true, false, 0f, true))
        assertFalse(NuvioBehaviorPolicies.shouldBlurCwThumbnail(true, false, 0.5f, true))
        assertFalse(NuvioBehaviorPolicies.shouldBlurCwThumbnail(false, false, 0f, true))
        assertTrue(NuvioBehaviorPolicies.shouldBlurCwThumbnail(false, true, 0f, true))
        assertFalse(NuvioBehaviorPolicies.shouldBlurCwThumbnail(false, true, 0f, false))
    }

    @Test
    fun trailerIdsComeFromEveryCommonYoutubeShape() {
        for (url in listOf(
            "https://www.youtube.com/watch?v=dQw4w9WgXcQ",
            "https://www.youtube.com/watch?feature=share&v=dQw4w9WgXcQ",
            "https://youtu.be/dQw4w9WgXcQ",
            "https://youtu.be/dQw4w9WgXcQ?si=abc",
            "https://www.youtube.com/embed/dQw4w9WgXcQ",
            "https://www.youtube.com/shorts/dQw4w9WgXcQ",
            "https://m.youtube.com/watch?v=dQw4w9WgXcQ&t=30s",
        )) {
            assertEquals(url, "dQw4w9WgXcQ", NuvioBehaviorPolicies.extractYouTubeVideoId(url))
        }
        assertNull(NuvioBehaviorPolicies.extractYouTubeVideoId("https://vimeo.com/12345"))
        assertNull(NuvioBehaviorPolicies.extractYouTubeVideoId(null))
    }

    @Test
    fun directVideoUrlsNeedHttpAndAKnownContainer() {
        assertTrue(NuvioBehaviorPolicies.isDirectVideoUrl("https://x/a.mp4"))
        assertTrue(NuvioBehaviorPolicies.isDirectVideoUrl("https://x/a.m3u8?token=1"))
        assertTrue(NuvioBehaviorPolicies.isDirectVideoUrl("HTTP://X/A.MKV"))
        assertFalse(NuvioBehaviorPolicies.isDirectVideoUrl("ftp://x/a.mp4"))
        assertFalse(NuvioBehaviorPolicies.isDirectVideoUrl("https://x/page.html"))
        assertFalse(NuvioBehaviorPolicies.isDirectVideoUrl(null))
    }

    @Test
    fun downloadPickerPrefersTargetThenLowerThenSmallestHigher() {
        val ladder = listOf(360, 480, 720, 1080, 2160)
        assertEquals(2, NuvioBehaviorPolicies.pickBestDownloadIndex(ladder, DownloadResolutionOption.HD_720))
        assertEquals(3, NuvioBehaviorPolicies.pickBestDownloadIndex(ladder, DownloadResolutionOption.FHD_1080))
        // No 4K available: the highest lower wins (1080 sits at index 2 of a three-item ladder).
        assertEquals(2, NuvioBehaviorPolicies.pickBestDownloadIndex(listOf(360, 480, 1080), DownloadResolutionOption.UHD_4K))
        // Nothing lower than the target: the smallest higher wins.
        assertEquals(0, NuvioBehaviorPolicies.pickBestDownloadIndex(listOf(1080, 2160), DownloadResolutionOption.HD_720))
        assertEquals(4, NuvioBehaviorPolicies.pickBestDownloadIndex(ladder, DownloadResolutionOption.AUTO))
        assertEquals(-1, NuvioBehaviorPolicies.pickBestDownloadIndex(emptyList(), DownloadResolutionOption.AUTO))
        assertEquals(720, NuvioBehaviorPolicies.targetHeightPx(DownloadResolutionOption.HD_720))
        assertEquals(null, NuvioBehaviorPolicies.targetHeightPx(DownloadResolutionOption.AUTO))
    }

    @Test
    fun rewatchIsRecordedOnlyWhenTheModeAllowsIt() {
        // A first watch always counts, whatever the mode.
        for (mode in RewatchTrackMode.entries) {
            assertTrue(NuvioBehaviorPolicies.shouldRecordRewatch(mode, false, false, false))
        }
        assertFalse(NuvioBehaviorPolicies.shouldRecordRewatch(RewatchTrackMode.OFF, true, true, true))
        assertFalse(NuvioBehaviorPolicies.shouldRecordRewatch(RewatchTrackMode.SEMI_AUTO, true, false, false))
        assertTrue(NuvioBehaviorPolicies.shouldRecordRewatch(RewatchTrackMode.SEMI_AUTO, true, true, false))
        assertTrue(NuvioBehaviorPolicies.shouldRecordRewatch(RewatchTrackMode.SEMI_AUTO, true, false, true))
        assertTrue(NuvioBehaviorPolicies.shouldRecordRewatch(RewatchTrackMode.AUTO, true, false, false))
    }

    @Test
    fun aWatchedEpisodeAlwaysStartsFromTheBeginning() {
        // A completed item keeps its near-end progress row; resuming from it drops the user into
        // the credits, so watched wins over every stored position.
        assertEquals(
            0L,
            NuvioBehaviorPolicies.resolveResumePositionMs(
                isWatched = true,
                episodePositionMs = 1_430_000L,
                lastSessionPositionMs = 1_430_000L,
                isLastEpisode = true,
            ),
        )
    }

    @Test
    fun resumePrefersThisEpisodesPositionThenTheLastSession() {
        fun resume(epPos: Long?, last: Long, isLast: Boolean) =
            NuvioBehaviorPolicies.resolveResumePositionMs(false, epPos, last, isLast)
        assertEquals(600_000L, resume(600_000L, 900_000L, true))
        assertEquals(900_000L, resume(null, 900_000L, true))
        // The last-session position belongs to one episode only.
        assertEquals(0L, resume(null, 900_000L, false))
        // Ten seconds in is not worth resuming.
        assertEquals(0L, resume(null, 10_000L, true))
        assertEquals(0L, resume(null, 0L, true))
        // A stored zero must not mask the last-session position.
        assertEquals(900_000L, resume(0L, 900_000L, true))
    }

    @Test
    fun episodeKeysParseInEverySupportedShape() {
        assertEquals(1 to 2, NuvioBehaviorPolicies.parseSeasonEpisode("S01E02"))
        assertEquals(1 to 2, NuvioBehaviorPolicies.parseSeasonEpisode("s1e2"))
        assertEquals(1 to 2, NuvioBehaviorPolicies.parseSeasonEpisode("1x02"))
        assertEquals(12 to 345, NuvioBehaviorPolicies.parseSeasonEpisode("S12E345"))
        assertNull(NuvioBehaviorPolicies.parseSeasonEpisode("main"))
        assertNull(NuvioBehaviorPolicies.parseSeasonEpisode(""))
        assertNull(NuvioBehaviorPolicies.parseSeasonEpisode(null))
        assertNull(NuvioBehaviorPolicies.parseSeasonEpisode("episode-two"))
    }
}
