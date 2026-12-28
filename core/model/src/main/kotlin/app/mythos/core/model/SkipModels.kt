package app.mythos.core.model

import kotlinx.serialization.Serializable
import kotlin.math.abs

@Serializable
enum class SkipSegmentType(val label: String) {
    INTRO("Skip Intro"),
    RECAP("Skip Recap"),
    OUTRO("Skip Outro"),
    MOVIE_CREDITS("Skip Credits"),
    POST_CREDITS("Post-Credits"),
    PREVIEW("Skip Preview"),
}

@Serializable
data class SkipInterval(
    val startMs: Long,
    val endMs: Long,
    val type: SkipSegmentType,
    val provider: String,
)

@Serializable
enum class NextEpisodeThresholdMode(val label: String) {
    PERCENTAGE("Percent"),
    MINUTES_BEFORE_END("Minutes"),
}

@Serializable
data class NextEpisodeInfo(
    val videoId: String,
    val seasonNumber: Int,
    val episodeNumber: Int,
    val title: String,
    val stillUrl: String? = null,
    val overview: String = "",
    val airDate: String? = null,
)

@Serializable
data class SkipPromptAction(
    val key: String,
    val label: String,
    val targetMs: Long,
    val type: SkipSegmentType,
    val provider: String,
    val skipsToPostCredits: Boolean = false,
)

/**
 * Pure, deterministic rules for real intro/recap/outro/credits skip markers and
 * Next Episode card timing (modeled on NuvioMobile-Enhanced SkipModels + PlayerNextEpisodeRules).
 */
object SkipIntervalRules {
    /** Provider name of the opt-in "Skip +Ns" fallback button; never auto-skipped. */
    const val MANUAL_PROVIDER = "manual"


    private const val POST_CREDITS_GAP_MS = 5_000L
    private const val MIN_VALID_DURATION_FOR_PROMPT_MS = 30_000L

    fun mergeByPriority(
        theIntroDb: List<SkipInterval>,
        introDb: List<SkipInterval>,
        aniSkip: List<SkipInterval>,
        isMovie: Boolean = false,
    ): List<SkipInterval> {
        val chosen = LinkedHashMap<SkipSegmentType, SkipInterval>()
        // Priority: TheIntroDB v4 (~5x coverage) -> IntroDB.app -> AniSkip v2
        val ordered = listOf(theIntroDb, introDb, aniSkip)
        val uncategorized = mutableListOf<SkipInterval>()
        for (source in ordered) {
            for (raw in source) {
                if (raw.startMs < 0L || raw.endMs <= raw.startMs + 2_000L) continue
                when (raw.type) {
                    SkipSegmentType.POST_CREDITS -> {
                        if (uncategorized.none { it.type == SkipSegmentType.POST_CREDITS && abs(it.startMs - raw.startMs) < 10_000L }) {
                            uncategorized += raw
                        }
                    }
                    SkipSegmentType.MOVIE_CREDITS -> {
                        chosen.putIfAbsent(SkipSegmentType.MOVIE_CREDITS, raw)
                    }
                    else -> {
                        chosen.putIfAbsent(raw.type, raw)
                    }
                }
            }
        }
        val postCredits = uncategorized.filter { it.type == SkipSegmentType.POST_CREDITS }
        val normalized = chosen.values.mapNotNull { seg ->
            if (seg.type == SkipSegmentType.OUTRO || seg.type == SkipSegmentType.MOVIE_CREDITS) {
                val overlappingScene = postCredits.firstOrNull {
                    it.startMs < seg.endMs && it.endMs > seg.startMs
                }
                if (overlappingScene != null) {
                    val trimmedEnd = overlappingScene.startMs
                    if (trimmedEnd > seg.startMs + 2_000L) seg.copy(endMs = trimmedEnd) else null
                } else {
                    seg
                }
            } else {
                seg
            }
        }
        return (normalized + postCredits).sortedBy { it.startMs }
    }

    fun resolveActivePrompt(
        intervals: List<SkipInterval>,
        positionMs: Long,
        durationMs: Long,
        isLive: Boolean,
        controlsVisible: Boolean,
        manualFallbackEnabled: Boolean,
        manualOffsetSec: Int,
    ): SkipPromptAction? {
        if (isLive || positionMs < 0L) return null
        if (durationMs in 1L until MIN_VALID_DURATION_FOR_PROMPT_MS) return null

        val active = intervals
            .filter { it.type != SkipSegmentType.POST_CREDITS }
            .filter { it.endMs > it.startMs + 2_000L }
            .firstOrNull { seg ->
                val effectiveEnd = if (durationMs > 0L) minOf(seg.endMs, durationMs) else seg.endMs
                positionMs in seg.startMs until (effectiveEnd - 1_000L).coerceAtLeast(seg.startMs)
            }

        if (active != null) {
            val isEnding = active.type == SkipSegmentType.OUTRO || active.type == SkipSegmentType.MOVIE_CREDITS
            val followingScene = if (isEnding) {
                intervals
                    .filter { it.type == SkipSegmentType.POST_CREDITS && it.startMs >= active.endMs && (durationMs <= 0L || it.startMs < durationMs) }
                    .minByOrNull { it.startMs }
            } else null
            val hasPostCreditsTail = isEnding && durationMs > 0L && (durationMs - active.endMs) > POST_CREDITS_GAP_MS
            val skipsToPost = followingScene != null || hasPostCreditsTail
            val rawTarget = followingScene?.startMs ?: active.endMs
            val clampedTarget = if (durationMs > 0L) rawTarget.coerceIn(0L, (durationMs - 1_000L).coerceAtLeast(0L)) else rawTarget
            val label = when {
                skipsToPost && followingScene != null -> "Skip to Post-Credits"
                else -> active.type.label
            }
            return SkipPromptAction(
                key = "${active.type.name.lowercase()}_${active.startMs}_${active.endMs}",
                label = label,
                targetMs = clampedTarget,
                type = active.type,
                provider = active.provider,
                // Only claim a post-credits jump when a real post-credits interval is there to
                // land on; a long tail after the outro alone still ends the video.
                skipsToPostCredits = followingScene != null,
            )
        }

        // Never fabricate an arbitrary "+85s" button unless the user explicitly enables manual fallback.
        if (manualFallbackEnabled && intervals.isEmpty() && controlsVisible && manualOffsetSec > 0) {
            val target = if (durationMs > 0L) {
                (positionMs + manualOffsetSec * 1_000L).coerceAtMost((durationMs - 1_000L).coerceAtLeast(0L))
            } else {
                positionMs + manualOffsetSec * 1_000L
            }
            if (target > positionMs + 1_000L) {
                return SkipPromptAction(
                    // The key used to be constant, so the auto-skip bookkeeping treated every
                    // manual prompt in a session as the same button and one dismissal killed it
                    // for the rest of playback. Bucket it by position instead.
                    key = "manual_${manualOffsetSec}_${positionMs / 1_000L}",
                    label = "Skip +${manualOffsetSec}s",
                    targetMs = target,
                    type = SkipSegmentType.INTRO,
                    provider = MANUAL_PROVIDER,
                )
            }
        }
        return null
    }

    fun shouldAutoSkip(
        prompt: SkipPromptAction,
        autoSkipIntro: Boolean,
        autoSkipRecap: Boolean,
        autoSkipOutro: Boolean,
    ): Boolean {
        if (prompt.provider == MANUAL_PROVIDER) return false
        return when (prompt.type) {
            SkipSegmentType.INTRO -> autoSkipIntro
            SkipSegmentType.RECAP -> autoSkipRecap
            SkipSegmentType.OUTRO, SkipSegmentType.MOVIE_CREDITS -> autoSkipOutro
            SkipSegmentType.PREVIEW, SkipSegmentType.POST_CREDITS -> false
        }
    }

    fun shouldShowNextEpisodeCard(
        positionMs: Long,
        durationMs: Long,
        intervals: List<SkipInterval>,
        thresholdMode: NextEpisodeThresholdMode,
        thresholdPercent: Int,
        thresholdMinutesBeforeEnd: Float,
        isEnded: Boolean = false,
    ): Boolean {
        if (isEnded) return true
        if (durationMs < MIN_VALID_DURATION_FOR_PROMPT_MS || positionMs < 0L) return false

        val userTriggerMs = computeUserThresholdPositionMs(durationMs, thresholdMode, thresholdPercent, thresholdMinutesBeforeEnd)
        val outroSegments = intervals.filter {
            it.type == SkipSegmentType.OUTRO && it.startMs < durationMs
        }

        if (outroSegments.isNotEmpty()) {
            val latestOutro = outroSegments.maxBy { it.endMs }
            val postCreditsScene = intervals
                .filter { it.type == SkipSegmentType.POST_CREDITS && it.startMs >= latestOutro.endMs && it.startMs < durationMs }
                .minByOrNull { it.startMs }
            if (postCreditsScene != null) {
                return positionMs >= maxOf(postCreditsScene.endMs.coerceAtMost(durationMs), userTriggerMs)
            }
            val latestEnd = minOf(latestOutro.endMs, durationMs)
            val postOutroGap = durationMs - latestEnd
            val userGapFromEnd = (durationMs - userTriggerMs).coerceAtLeast(0L)
            return if (postOutroGap > userGapFromEnd) {
                positionMs >= userTriggerMs
            } else {
                positionMs >= outroSegments.minOf { it.startMs }
            }
        }

        return positionMs >= userTriggerMs
    }

    fun computeUserThresholdPositionMs(
        durationMs: Long,
        thresholdMode: NextEpisodeThresholdMode,
        thresholdPercent: Int,
        thresholdMinutesBeforeEnd: Float,
    ): Long {
        if (durationMs <= 0L) return Long.MAX_VALUE
        return when (thresholdMode) {
            NextEpisodeThresholdMode.PERCENTAGE -> {
                val pct = thresholdPercent.coerceIn(85, 99)
                (durationMs * (pct / 100.0)).toLong()
            }
            NextEpisodeThresholdMode.MINUTES_BEFORE_END -> {
                val mins = thresholdMinutesBeforeEnd.coerceIn(0.5f, 3.5f)
                (durationMs - (mins * 60_000f).toLong()).coerceAtLeast(0L)
            }
        }
    }

    fun formatSkipSummary(intervals: List<SkipInterval>): String {
        if (intervals.isEmpty()) return "None"
        val providers = intervals.map { it.provider }.distinct().joinToString("+")
        val segments = intervals.joinToString(", ") { seg ->
            val short = when (seg.type) {
                SkipSegmentType.INTRO -> "intro"
                SkipSegmentType.RECAP -> "recap"
                SkipSegmentType.OUTRO -> "outro"
                SkipSegmentType.MOVIE_CREDITS -> "credits"
                SkipSegmentType.POST_CREDITS -> "post"
                SkipSegmentType.PREVIEW -> "preview"
            }
            val endLabel = if (seg.endMs >= Long.MAX_VALUE / 4L) "end" else "${seg.endMs / 1000}s"
            "$short ${seg.startMs / 1000}s–$endLabel"
        }
        return "$providers ($segments)"
    }
}
