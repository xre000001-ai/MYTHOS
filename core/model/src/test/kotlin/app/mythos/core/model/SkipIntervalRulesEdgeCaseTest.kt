package app.mythos.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Edge cases for the skip/next-episode rules. These decide whether the user sees a button, when it
 * disappears, and where it jumps to, so every claim here is a behaviour claim.
 */
class SkipIntervalRulesEdgeCaseTest {

    private fun seg(
        startMs: Long,
        endMs: Long,
        type: SkipSegmentType,
        provider: String = "theintrodb",
    ) = SkipInterval(startMs, endMs, type, provider)

    // ---------- merging ----------

    @Test
    fun mergeKeepsProviderPriorityAndDropsJunk() {
        val merged = SkipIntervalRules.mergeByPriority(
            theIntroDb = listOf(seg(60_000, 120_000, SkipSegmentType.INTRO, "theintrodb")),
            introDb = listOf(
                seg(61_000, 121_000, SkipSegmentType.INTRO, "introdb"),
                seg(0, 1_000, SkipSegmentType.RECAP, "introdb"),   // too short
                seg(-5_000, 10_000, SkipSegmentType.RECAP, "introdb"), // negative start
            ),
            aniSkip = emptyList(),
        )
        assertEquals(1, merged.size)
        assertEquals("theintrodb", merged.single().provider)
    }

    @Test
    fun outroIsTrimmedToTheStartOfAPostCreditsScene() {
        val merged = SkipIntervalRules.mergeByPriority(
            theIntroDb = listOf(
                seg(1_380_000, 1_440_000, SkipSegmentType.OUTRO),
                seg(1_400_000, 1_470_000, SkipSegmentType.POST_CREDITS),
            ),
            introDb = emptyList(),
            aniSkip = emptyList(),
        )
        val outro = merged.first { it.type == SkipSegmentType.OUTRO }
        val post = merged.first { it.type == SkipSegmentType.POST_CREDITS }
        assertEquals(1_380_000L, outro.startMs)
        assertEquals(post.startMs, outro.endMs)
        assertTrue("post-credits must come after the trimmed outro", post.startMs >= outro.endMs)
    }

    @Test
    fun anOutroEntirelyInsideAPostCreditsSceneIsDropped() {
        val merged = SkipIntervalRules.mergeByPriority(
            theIntroDb = listOf(
                seg(1_400_000, 1_405_000, SkipSegmentType.OUTRO),
                seg(1_395_000, 1_470_000, SkipSegmentType.POST_CREDITS),
            ),
            introDb = emptyList(),
            aniSkip = emptyList(),
        )
        assertFalse(merged.any { it.type == SkipSegmentType.OUTRO })
        assertTrue(merged.any { it.type == SkipSegmentType.POST_CREDITS })
    }

    // ---------- the prompt ----------

    @Test
    fun promptIsLiveForTheWholeIntervalAndDiesAtItsEnd() {
        val intervals = listOf(seg(60_000, 120_000, SkipSegmentType.INTRO))
        fun promptAt(pos: Long) = SkipIntervalRules.resolveActivePrompt(
            intervals = intervals,
            positionMs = pos,
            durationMs = 1_440_000L,
            isLive = false,
            controlsVisible = true,
            manualFallbackEnabled = false,
            manualOffsetSec = 85,
        )
        assertNull("before the intro there is nothing to skip", promptAt(59_000))
        assertNotNull(promptAt(60_000))
        assertNotNull(promptAt(100_000))
        assertNull("the button must be gone before the interval ends", promptAt(120_000))
        assertNull("and it stays gone", promptAt(200_000))
    }

    @Test
    fun liveAndVeryShortMediaNeverGetASkipPrompt() {
        val intervals = listOf(seg(1_000, 20_000, SkipSegmentType.INTRO))
        assertNull(
            SkipIntervalRules.resolveActivePrompt(
                intervals, 5_000, 0L, isLive = true, controlsVisible = true,
                manualFallbackEnabled = true, manualOffsetSec = 85,
            ),
        )
        assertNull(
            SkipIntervalRules.resolveActivePrompt(
                intervals, 5_000, 20_000L, isLive = false, controlsVisible = true,
                manualFallbackEnabled = false, manualOffsetSec = 85,
            ),
        )
    }

    @Test
    fun outroTargetStaysInsideTheVideo() {
        val intervals = listOf(seg(1_400_000, 1_440_000, SkipSegmentType.OUTRO))
        val prompt = SkipIntervalRules.resolveActivePrompt(
            intervals, 1_410_000, 1_440_000L, isLive = false, controlsVisible = true,
            manualFallbackEnabled = false, manualOffsetSec = 85,
        )!!
        assertTrue("target must not be past the last second", prompt.targetMs <= 1_439_000L)
        assertFalse(prompt.skipsToPostCredits)
    }

    @Test
    fun outroWithARealPostCreditsSceneSkipsToIt() {
        val intervals = listOf(
            seg(1_400_000, 1_430_000, SkipSegmentType.OUTRO),
            seg(1_430_000, 1_470_000, SkipSegmentType.POST_CREDITS),
        )
        val prompt = SkipIntervalRules.resolveActivePrompt(
            intervals, 1_410_000, 1_470_000L, isLive = false, controlsVisible = true,
            manualFallbackEnabled = false, manualOffsetSec = 85,
        )!!
        assertEquals("Skip to Post-Credits", prompt.label)
        assertEquals(1_430_000L, prompt.targetMs)
        assertTrue(prompt.skipsToPostCredits)
    }

    @Test
    fun manualFallbackNeedsAnEmptyIntervalListAndVisibleControls() {
        fun manual(intervals: List<SkipInterval>, visible: Boolean) = SkipIntervalRules.resolveActivePrompt(
            intervals = intervals,
            positionMs = 60_000,
            durationMs = 1_440_000L,
            isLive = false,
            controlsVisible = visible,
            manualFallbackEnabled = true,
            manualOffsetSec = 85,
        )
        assertEquals(60_000L + 85_000L, manual(emptyList(), true)!!.targetMs)
        assertNull("no manual button while real markers exist", manual(listOf(seg(1_000, 30_000, SkipSegmentType.RECAP)), true))
        assertNull("no manual button with the controls hidden", manual(emptyList(), false))
        // The manual button must be a moving target, never a fixed one: one dismissal used to kill
        // every later manual prompt in the same playback.
        val later = SkipIntervalRules.resolveActivePrompt(
            emptyList(), 120_000, 1_440_000L, isLive = false, controlsVisible = true,
            manualFallbackEnabled = true, manualOffsetSec = 85,
        )!!
        assertTrue(manual(emptyList(), true)!!.key != later.key)
    }

    @Test
    fun manualPromptIsNeverAutoSkipped() {
        val prompt = SkipPromptAction("k", "Skip +85s", 200_000, SkipSegmentType.INTRO, SkipIntervalRules.MANUAL_PROVIDER)
        assertFalse(
            SkipIntervalRules.shouldAutoSkip(prompt, autoSkipIntro = true, autoSkipRecap = true, autoSkipOutro = true),
        )
    }

    // ---------- auto skip ----------

    @Test
    fun autoSkipFollowsThePerTypeSwitches() {
        fun prompt(type: SkipSegmentType) = SkipPromptAction("k", type.label, 0, type, "theintrodb")
        assertTrue(SkipIntervalRules.shouldAutoSkip(prompt(SkipSegmentType.INTRO), true, false, false))
        assertFalse(SkipIntervalRules.shouldAutoSkip(prompt(SkipSegmentType.INTRO), false, true, true))
        assertTrue(SkipIntervalRules.shouldAutoSkip(prompt(SkipSegmentType.RECAP), false, true, false))
        assertTrue(SkipIntervalRules.shouldAutoSkip(prompt(SkipSegmentType.OUTRO), false, false, true))
        assertTrue(SkipIntervalRules.shouldAutoSkip(prompt(SkipSegmentType.MOVIE_CREDITS), false, false, true))
        assertFalse(SkipIntervalRules.shouldAutoSkip(prompt(SkipSegmentType.PREVIEW), true, true, true))
        assertFalse(SkipIntervalRules.shouldAutoSkip(prompt(SkipSegmentType.POST_CREDITS), true, true, true))
    }

    // ---------- next episode ----------

    @Test
    fun nextEpisodeCardFollowsTheUserThresholdWithoutMarkers() {
        fun show(pos: Long, pct: Int = 95) = SkipIntervalRules.shouldShowNextEpisodeCard(
            positionMs = pos,
            durationMs = 1_440_000L,
            intervals = emptyList(),
            thresholdMode = NextEpisodeThresholdMode.PERCENTAGE,
            thresholdPercent = pct,
            thresholdMinutesBeforeEnd = 1f,
        )
        assertFalse(show(1_300_000))
        assertTrue(show(1_368_000))
        assertTrue("ended always shows the card", SkipIntervalRules.shouldShowNextEpisodeCard(
            0L, 1_440_000L, emptyList(), NextEpisodeThresholdMode.PERCENTAGE, 95, 1f, isEnded = true,
        ))
    }

    @Test
    fun thresholdPositionIsComputedFromPercentOrMinutes() {
        assertEquals(
            1_368_000L,
            SkipIntervalRules.computeUserThresholdPositionMs(1_440_000L, NextEpisodeThresholdMode.PERCENTAGE, 95, 1f),
        )
        assertEquals(
            1_380_000L,
            SkipIntervalRules.computeUserThresholdPositionMs(1_440_000L, NextEpisodeThresholdMode.MINUTES_BEFORE_END, 95, 1f),
        )
        assertEquals(
            Long.MAX_VALUE,
            SkipIntervalRules.computeUserThresholdPositionMs(0L, NextEpisodeThresholdMode.PERCENTAGE, 95, 1f),
        )
    }

    @Test
    fun aPostCreditsSceneMustBeFinishingBeforeTheCardShows() {
        val intervals = listOf(
            seg(1_400_000, 1_430_000, SkipSegmentType.OUTRO),
            seg(1_430_000, 1_460_000, SkipSegmentType.POST_CREDITS),
        )
        fun show(pos: Long) = SkipIntervalRules.shouldShowNextEpisodeCard(
            positionMs = pos,
            durationMs = 1_470_000L,
            intervals = intervals,
            thresholdMode = NextEpisodeThresholdMode.PERCENTAGE,
            thresholdPercent = 95,
            thresholdMinutesBeforeEnd = 1f,
        )
        assertFalse("mid-outro must not show the card when a scene follows", show(1_410_000))
        assertTrue("after the scene it must", show(1_461_000))
    }

    @Test
    fun summaryListsEverySegment() {
        val summary = SkipIntervalRules.formatSkipSummary(
            listOf(
                seg(60_000, 120_000, SkipSegmentType.INTRO),
                seg(1_400_000, 1_440_000, SkipSegmentType.OUTRO),
            ),
        )
        assertTrue(summary.contains("intro"))
        assertTrue(summary.contains("outro"))
        assertEquals("None", SkipIntervalRules.formatSkipSummary(emptyList()))
    }
}
