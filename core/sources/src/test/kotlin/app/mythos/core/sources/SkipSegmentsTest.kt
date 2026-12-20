package app.mythos.core.sources

import app.mythos.core.model.NextEpisodeThresholdMode
import app.mythos.core.model.SkipInterval
import app.mythos.core.model.SkipIntervalRules
import app.mythos.core.model.SkipSegmentType
import app.mythos.core.sources.remote.SkipSegmentsClient
import com.google.common.truth.Truth.assertThat
import kotlinx.serialization.json.Json
import org.junit.Test

class SkipSegmentsTest {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    @Test
    fun parseTheIntroDbV4_handlesNullStartAndOpenEnd() {
        val raw = """
            {
              "tvdb_id": 81189,
              "type": "tv",
              "intro": [{"start_ms": null, "end_ms": 58000}],
              "recap": [{"start_ms": 58000, "end_ms": 95000}],
              "credits": [{"start_ms": 2400000, "end_ms": null}]
            }
        """.trimIndent()
        val parsed = SkipSegmentsClient.parseTheIntroDbResponse(raw, json, durationMs = 2_550_000L)
        assertThat(parsed).hasSize(3)
        assertThat(parsed[0]).isEqualTo(SkipInterval(0L, 58_000L, SkipSegmentType.INTRO, "theintrodb"))
        assertThat(parsed[1]).isEqualTo(SkipInterval(58_000L, 95_000L, SkipSegmentType.RECAP, "theintrodb"))
        assertThat(parsed[2]).isEqualTo(SkipInterval(2_400_000L, 2_550_000L, SkipSegmentType.OUTRO, "theintrodb"))
    }

    @Test
    fun parseIntroDbAndAniSkip_preservePostCreditsAndTrimOverlap() {
        val introDbRaw = """
            {
              "intro": {"start_sec": 2.5, "end_sec": 58.0},
              "outro": {"start_ms": 6000000, "end_ms": 6600000},
              "post_credits": {"start_ms": 6400000, "end_ms": 6520000}
            }
        """.trimIndent()
        val movieSegs = SkipSegmentsClient.parseIntroDbResponse(introDbRaw, json, isMovie = true)
        val credits = movieSegs.first { it.type == SkipSegmentType.MOVIE_CREDITS }
        val post = movieSegs.first { it.type == SkipSegmentType.POST_CREDITS }
        assertThat(credits.endMs).isEqualTo(post.startMs)

        val aniRaw = """
            {
              "found": true,
              "results": [
                {"interval": {"startTime": 10.0, "endTime": 100.0}, "skipType": "op"},
                {"interval": {"startTime": 1320.0, "endTime": 1410.0}, "skipType": "ed"}
              ]
            }
        """.trimIndent()
        val animeSegs = SkipSegmentsClient.parseAniSkipResponse(aniRaw, json)
        assertThat(animeSegs).hasSize(2)
        assertThat(animeSegs[0].type).isEqualTo(SkipSegmentType.INTRO)
        assertThat(animeSegs[1].type).isEqualTo(SkipSegmentType.OUTRO)
    }

    @Test
    fun resolveActivePrompt_neverShowsFake85sByDefault() {
        val noData = SkipIntervalRules.resolveActivePrompt(
            intervals = emptyList(),
            positionMs = 15_000L,
            durationMs = 2_400_000L,
            isLive = false,
            controlsVisible = true,
            manualFallbackEnabled = false,
            manualOffsetSec = 85,
        )
        assertThat(noData).isNull()

        val optInManual = SkipIntervalRules.resolveActivePrompt(
            intervals = emptyList(),
            positionMs = 15_000L,
            durationMs = 2_400_000L,
            isLive = false,
            controlsVisible = true,
            manualFallbackEnabled = true,
            manualOffsetSec = 30,
        )
        assertThat(optInManual?.label).isEqualTo("Skip +30s")
        assertThat(optInManual?.targetMs).isEqualTo(45_000L)
        assertThat(
            SkipIntervalRules.shouldAutoSkip(optInManual!!, autoSkipIntro = true, autoSkipRecap = true, autoSkipOutro = true),
        ).isFalse()

        val introSegs = listOf(SkipInterval(12_000L, 96_000L, SkipSegmentType.INTRO, "theintrodb"))
        val introPrompt = SkipIntervalRules.resolveActivePrompt(
            intervals = introSegs,
            positionMs = 20_000L,
            durationMs = 2_400_000L,
            isLive = false,
            controlsVisible = false,
            manualFallbackEnabled = false,
            manualOffsetSec = 30,
        )
        assertThat(introPrompt?.label).isEqualTo("Skip Intro")
        assertThat(introPrompt?.targetMs).isEqualTo(96_000L)
        assertThat(SkipIntervalRules.shouldAutoSkip(introPrompt!!, autoSkipIntro = true, autoSkipRecap = false, autoSkipOutro = false)).isTrue()
    }

    @Test
    fun nextEpisodeCard_firesAtOutroAndWaitsForPostCredits() {
        val dur = 2_500_000L
        val outro = SkipInterval(2_380_000L, 2_495_000L, SkipSegmentType.OUTRO, "theintrodb")
        assertThat(
            SkipIntervalRules.shouldShowNextEpisodeCard(
                positionMs = 2_370_000L,
                durationMs = dur,
                intervals = listOf(outro),
                thresholdMode = NextEpisodeThresholdMode.PERCENTAGE,
                thresholdPercent = 97,
                thresholdMinutesBeforeEnd = 1.5f,
            ),
        ).isFalse()
        assertThat(
            SkipIntervalRules.shouldShowNextEpisodeCard(
                positionMs = 2_385_000L,
                durationMs = dur,
                intervals = listOf(outro),
                thresholdMode = NextEpisodeThresholdMode.PERCENTAGE,
                thresholdPercent = 97,
                thresholdMinutesBeforeEnd = 1.5f,
            ),
        ).isTrue()

        val withPostCredits = listOf(
            SkipInterval(2_300_000L, 2_390_000L, SkipSegmentType.OUTRO, "introdb"),
            SkipInterval(2_400_000L, 2_470_000L, SkipSegmentType.POST_CREDITS, "introdb"),
        )
        assertThat(
            SkipIntervalRules.shouldShowNextEpisodeCard(
                positionMs = 2_410_000L,
                durationMs = dur,
                intervals = withPostCredits,
                thresholdMode = NextEpisodeThresholdMode.PERCENTAGE,
                thresholdPercent = 97,
                thresholdMinutesBeforeEnd = 1.5f,
            ),
        ).isFalse()
        assertThat(
            SkipIntervalRules.shouldShowNextEpisodeCard(
                positionMs = 2_475_000L,
                durationMs = dur,
                intervals = withPostCredits,
                thresholdMode = NextEpisodeThresholdMode.PERCENTAGE,
                thresholdPercent = 97,
                thresholdMinutesBeforeEnd = 1.5f,
            ),
        ).isTrue()

        // Fallback minutes-before-end rule when no outro data exists
        assertThat(
            SkipIntervalRules.shouldShowNextEpisodeCard(
                positionMs = dur - 80_000L,
                durationMs = dur,
                intervals = emptyList(),
                thresholdMode = NextEpisodeThresholdMode.MINUTES_BEFORE_END,
                thresholdPercent = 97,
                thresholdMinutesBeforeEnd = 1.5f,
            ),
        ).isTrue()
    }
}
