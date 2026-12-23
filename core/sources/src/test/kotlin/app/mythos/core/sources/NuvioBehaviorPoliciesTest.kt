package app.mythos.core.sources

import app.mythos.core.model.DownloadResolutionOption
import app.mythos.core.model.NuvioBehaviorPolicies
import app.mythos.core.model.RewatchTrackMode
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.time.Instant
import java.time.ZoneOffset

class NuvioBehaviorPoliciesTest {
    private val nowUtc = Instant.parse("2026-12-19T12:00:00Z").toEpochMilli()

    @Test
    fun `isEpisodeAired enforces exact ISO timestamp and date-only boundaries`() {
        // Full ISO timestamps: same day later hour is still unaired
        assertThat(NuvioBehaviorPolicies.isEpisodeAired("2026-12-19T11:59:59Z", nowUtc, ZoneOffset.UTC)).isTrue()
        assertThat(NuvioBehaviorPolicies.isEpisodeAired("2026-12-19T12:00:01Z", nowUtc, ZoneOffset.UTC)).isFalse()
        assertThat(NuvioBehaviorPolicies.isEpisodeAired("2026-12-20T01:00:00Z", nowUtc, ZoneOffset.UTC)).isFalse()
        // Date-only values compare by calendar day
        assertThat(NuvioBehaviorPolicies.isEpisodeAired("2026-12-19", nowUtc, ZoneOffset.UTC)).isTrue()
        assertThat(NuvioBehaviorPolicies.isEpisodeAired("2026-12-20", nowUtc, ZoneOffset.UTC)).isFalse()
        // Blank / unparseable never hides valid episodes
        assertThat(NuvioBehaviorPolicies.isEpisodeAired("", nowUtc, ZoneOffset.UTC)).isTrue()
        assertThat(NuvioBehaviorPolicies.isEpisodeAired("TBA", nowUtc, ZoneOffset.UTC)).isTrue()
    }

    @Test
    fun `isWithinPremiereWindow enforces 7-day NuvioTV range`() {
        assertThat(NuvioBehaviorPolicies.isWithinPremiereWindow("2026-12-12", nowUtc, ZoneOffset.UTC)).isTrue()
        assertThat(NuvioBehaviorPolicies.isWithinPremiereWindow("2026-12-26", nowUtc, ZoneOffset.UTC)).isTrue()
        assertThat(NuvioBehaviorPolicies.isWithinPremiereWindow("2026-12-11", nowUtc, ZoneOffset.UTC)).isFalse()
        assertThat(NuvioBehaviorPolicies.isWithinPremiereWindow("2026-12-27", nowUtc, ZoneOffset.UTC)).isFalse()
    }

    @Test
    fun `resolveCwImageUrl rejects series poster or backdrop disguised as episode still`() {
        val poster = "https://img.example/poster.jpg"
        val backdrop = "https://img.example/backdrop.jpg"
        val still = "https://img.example/ep1_still.jpg"

        assertThat(NuvioBehaviorPolicies.resolveCwImageUrl(true, still, backdrop, poster)).isEqualTo(still)
        assertThat(NuvioBehaviorPolicies.resolveCwImageUrl(true, backdrop, backdrop, poster)).isEqualTo(backdrop)
        assertThat(NuvioBehaviorPolicies.resolveCwImageUrl(true, poster, null, poster)).isEqualTo(poster)
        assertThat(NuvioBehaviorPolicies.resolveCwImageUrl(false, still, backdrop, poster)).isEqualTo(backdrop)
    }

    @Test
    fun `shouldBlurCwThumbnail applies calendar blur only to unwatched episode cards`() {
        assertThat(NuvioBehaviorPolicies.shouldBlurCwThumbnail(false, true, 0f, true)).isTrue()
        assertThat(NuvioBehaviorPolicies.shouldBlurCwThumbnail(false, true, 0f, false)).isFalse()
        assertThat(NuvioBehaviorPolicies.shouldBlurCwThumbnail(false, true, 0.25f, true)).isFalse()
        assertThat(NuvioBehaviorPolicies.shouldBlurCwThumbnail(true, false, 0f, false)).isTrue()
    }

    @Test
    fun `extractYouTubeVideoId and isDirectVideoUrl handle common trailer formats`() {
        assertThat(NuvioBehaviorPolicies.extractYouTubeVideoId("https://www.youtube.com/watch?v=dQw4w9WgXcQ&t=5s"))
            .isEqualTo("dQw4w9WgXcQ")
        assertThat(NuvioBehaviorPolicies.extractYouTubeVideoId("https://youtu.be/dQw4w9WgXcQ"))
            .isEqualTo("dQw4w9WgXcQ")
        assertThat(NuvioBehaviorPolicies.extractYouTubeVideoId("https://cdn.example/trailer.mp4")).isNull()

        assertThat(NuvioBehaviorPolicies.isDirectVideoUrl("https://cdn.example/trailer.mp4?token=abc")).isTrue()
        assertThat(NuvioBehaviorPolicies.isDirectVideoUrl("https://cdn.example/master.m3u8")).isTrue()
        assertThat(NuvioBehaviorPolicies.isDirectVideoUrl("https://youtu.be/dQw4w9WgXcQ")).isFalse()
    }

    @Test
    fun `shouldRecordRewatch enforces Off Semi-Auto and Auto semantics`() {
        // Never-watched item always records
        assertThat(NuvioBehaviorPolicies.shouldRecordRewatch(RewatchTrackMode.OFF, false, false, false)).isTrue()
        // Completed item obeys mode
        assertThat(NuvioBehaviorPolicies.shouldRecordRewatch(RewatchTrackMode.OFF, true, true, true)).isFalse()
        assertThat(NuvioBehaviorPolicies.shouldRecordRewatch(RewatchTrackMode.SEMI_AUTO, true, false, false)).isFalse()
        assertThat(NuvioBehaviorPolicies.shouldRecordRewatch(RewatchTrackMode.SEMI_AUTO, true, true, true)).isTrue()
        assertThat(NuvioBehaviorPolicies.shouldRecordRewatch(RewatchTrackMode.AUTO, true, false, false)).isTrue()
    }

    @Test
    fun `pickBestDownloadIndex honors preferred resolution with safe fallback`() {
        val heights = listOf(480, 720, 1080, 2160)
        assertThat(NuvioBehaviorPolicies.pickBestDownloadIndex(heights, DownloadResolutionOption.AUTO)).isEqualTo(3)
        assertThat(NuvioBehaviorPolicies.pickBestDownloadIndex(heights, DownloadResolutionOption.FHD_1080)).isEqualTo(2)
        assertThat(NuvioBehaviorPolicies.pickBestDownloadIndex(heights, DownloadResolutionOption.HD_720)).isEqualTo(1)
        assertThat(NuvioBehaviorPolicies.pickBestDownloadIndex(listOf(480, 2160), DownloadResolutionOption.FHD_1080)).isEqualTo(0)
    }

    @Test
    fun `parseSeasonEpisode parses standard episode key formats`() {
        assertThat(NuvioBehaviorPolicies.parseSeasonEpisode("S02E14")).isEqualTo(2 to 14)
        assertThat(NuvioBehaviorPolicies.parseSeasonEpisode("1x05")).isEqualTo(1 to 5)
        assertThat(NuvioBehaviorPolicies.parseSeasonEpisode("main")).isNull()
    }
}
