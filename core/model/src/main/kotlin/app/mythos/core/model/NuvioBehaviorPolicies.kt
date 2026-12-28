package app.mythos.core.model

import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Pure JVM behavior helpers implementing exact Nuvio Android / TV semantics for:
 * - Continue Watching airtime filtering (NuvioTV PR #5391) & 7-day premiere window (PR #5062)
 * - Episode thumbnail vs backdrop fallback guard (NuvioTV PR #4945)
 * - Trailer URL extraction (YouTube video IDs & direct MP4/M3U8 streams)
 * - Rewatch tracking mode rules
 * - Smart Download preferred resolution picker
 */
object NuvioBehaviorPolicies {
    private const val DAY_MS = 86_400_000L
    private const val PREMIERE_WINDOW_DAYS = 7L

    private val youtubeIdPatterns = listOf(
        Regex("""(?:youtube\.com/watch\?(?:.*&)?v=|youtu\.be/|youtube\.com/embed/|youtube\.com/shorts/)([A-Za-z0-9_-]{11})(?:[&?/#]|$)"""),
    )
    private val directVideoExt = listOf(".mp4", ".m3u8", ".webm", ".mov", ".mkv", ".m4v")

    /**
     * Exact airtime check following NuvioTV PR #5391:
     * - Full ISO-8601 timestamps (with `Z` or explicit offset) compare against exact [nowEpochMs].
     * - Date-only `YYYY-MM-DD` values compare against local calendar date in [zoneId].
     * - Blank or unparseable dates return `true` so valid episodes are never accidentally hidden.
     */
    fun isEpisodeAired(
        airDate: String,
        nowEpochMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): Boolean {
        val clean = airDate.trim()
        if (clean.isEmpty()) return true
        // Full timestamp with time component (e.g. 2026-12-21T01:00:00Z or 2026-12-20T20:00:00-05:00)
        if (clean.contains('T')) {
            val instant = runCatching { Instant.parse(clean) }.getOrNull()
                ?: runCatching { OffsetDateTime.parse(clean).toInstant() }.getOrNull()
            if (instant != null) return instant.toEpochMilli() <= nowEpochMs
        }
        // Date-only YYYY-MM-DD
        val datePart = clean.take(10)
        val localDate = runCatching { LocalDate.parse(datePart, DateTimeFormatter.ISO_LOCAL_DATE) }.getOrNull()
            ?: return true
        val today = Instant.ofEpochMilli(nowEpochMs).atZone(zoneId).toLocalDate()
        return !localDate.isAfter(today)
    }

    /**
     * NuvioTV PR #5062: show never-watched library series S01E01 premiere from 7 days before
     * through 7 days after its air date.
     */
    fun isWithinPremiereWindow(
        airDate: String,
        nowEpochMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): Boolean {
        val clean = airDate.trim()
        if (clean.isEmpty()) return false
        val datePart = clean.take(10)
        val premiereDate = runCatching { LocalDate.parse(datePart, DateTimeFormatter.ISO_LOCAL_DATE) }.getOrNull()
            ?: return false
        val today = Instant.ofEpochMilli(nowEpochMs).atZone(zoneId).toLocalDate()
        val deltaDays = today.toEpochDay() - premiereDate.toEpochDay()
        return deltaDays in -PREMIERE_WINDOW_DAYS..PREMIERE_WINDOW_DAYS
    }

    /**
     * NuvioTV PR #4945: never treat artwork equal to series poster or backdrop as an episode still.
     */
    fun resolveCwImageUrl(
        useEpisodeThumbnail: Boolean,
        episodeStillUrl: String?,
        backdropUrl: String?,
        posterUrl: String?,
    ): String? {
        val still = episodeStillUrl?.trim()?.takeIf { it.isNotEmpty() }
        val backdrop = backdropUrl?.trim()?.takeIf { it.isNotEmpty() }
        val poster = posterUrl?.trim()?.takeIf { it.isNotEmpty() }
        val genuineStill = still?.takeUnless {
            (backdrop != null && it.equals(backdrop, ignoreCase = true)) ||
                (poster != null && it.equals(poster, ignoreCase = true))
        }
        return if (useEpisodeThumbnail) {
            genuineStill ?: backdrop ?: poster
        } else {
            backdrop ?: poster ?: genuineStill
        }
    }

    /**
     * Unifies `cwBlurUnwatched` and `cwBlurCalendar` for Continue Watching & Calendar tiles.
     */
    fun shouldBlurCwThumbnail(
        blurUnwatched: Boolean,
        blurCalendar: Boolean,
        progressFraction: Float,
        isEpisodeCard: Boolean,
    ): Boolean {
        val unwatched = progressFraction.coerceIn(0f, 1f) < 0.05f
        if (!unwatched) return false
        return blurUnwatched || (blurCalendar && isEpisodeCard)
    }

    /**
     * Validates and extracts an 11-char YouTube video ID from common YouTube URL shapes.
     */
    fun extractYouTubeVideoId(rawUrl: String?): String? {
        val clean = rawUrl?.trim().orEmpty()
        if (clean.isEmpty()) return null
        for (rx in youtubeIdPatterns) {
            val id = rx.find(clean)?.groupValues?.getOrNull(1)
            if (!id.isNullOrBlank()) return id
        }
        return null
    }

    /**
     * True when [rawUrl] points directly to a playable HTTP(S) video container or playlist.
     */
    fun isDirectVideoUrl(rawUrl: String?): Boolean {
        val clean = rawUrl?.trim()?.lowercase(Locale.US).orEmpty()
        if (!clean.startsWith("https://") && !clean.startsWith("http://")) return false
        val path = clean.substringBefore('?').substringBefore('#')
        return directVideoExt.any { path.endsWith(it) }
    }

    /**
     * Determines whether a playback save should write/update the watch-progress entry for an
     * item that is already marked completed.
     */
    fun shouldRecordRewatch(
        mode: RewatchTrackMode,
        alreadyCompleted: Boolean,
        ended: Boolean,
        reachedWatchedThreshold: Boolean,
    ): Boolean {
        if (!alreadyCompleted) return true
        return when (mode) {
            RewatchTrackMode.OFF -> false
            RewatchTrackMode.SEMI_AUTO -> ended || reachedWatchedThreshold
            RewatchTrackMode.AUTO -> true
        }
    }

    /**
     * Where a play tap should start.
     *
     * A watched episode always starts at the beginning, whatever position is still stored for it —
     * a completed item keeps its near-end progress row, and resuming from it drops the user straight
     * into the credits. The previous-episode position is only used when it is worth resuming from,
     * and only for the episode that was actually being watched ([isLastEpisode]).
     */
    fun resolveResumePositionMs(
        isWatched: Boolean,
        episodePositionMs: Long?,
        lastSessionPositionMs: Long,
        isLastEpisode: Boolean,
        minResumeMs: Long = 15_000L,
    ): Long {
        if (isWatched) return 0L
        if (episodePositionMs != null && episodePositionMs > 0L) return episodePositionMs
        if (isLastEpisode && lastSessionPositionMs > minResumeMs) return lastSessionPositionMs
        return 0L
    }

    /**
     * Target vertical resolution in pixels for [DownloadResolutionOption], or `null` for `AUTO`.
     */
    fun targetHeightPx(option: DownloadResolutionOption): Int? = when (option) {
        DownloadResolutionOption.AUTO -> null
        DownloadResolutionOption.HD_720 -> 720
        DownloadResolutionOption.FHD_1080 -> 1080
        DownloadResolutionOption.UHD_4K -> 2160
    }

    /**
     * Selects the index of the best direct stream matching [preferred] resolution.
     * Falls back to closest lower resolution, then smallest higher resolution if none are lower.
     */
    fun pickBestDownloadIndex(
        heights: List<Int>,
        preferred: DownloadResolutionOption,
    ): Int {
        if (heights.isEmpty()) return -1
        val target = targetHeightPx(preferred) ?: return heights.indices.maxByOrNull { heights[it] } ?: 0
        // Exact match first
        heights.indexOfFirst { it in (target - 60)..(target + 60) }.takeIf { it >= 0 }?.let { return it }
        // Closest lower resolution next
        val lower = heights.withIndex().filter { it.value in 1..target }.maxByOrNull { it.value }
        if (lower != null) return lower.index
        // Otherwise closest higher resolution
        return heights.withIndex().filter { it.value > 0 }.minByOrNull { it.value }?.index ?: 0
    }

    /**
     * Parses `S01E02`, `S1E2`, or `1x02` episode keys into `(season, episode)` for sorting.
     */
    fun parseSeasonEpisode(episodeKey: String?): Pair<Int, Int>? {
        val clean = episodeKey?.trim().orEmpty()
        if (clean.isEmpty() || clean.equals("main", ignoreCase = true)) return null
        val rx = Regex("""[Ss](\d{1,3})\s*[Ee](\d{1,4})|(\d{1,3})[xX](\d{1,4})""")
        val m = rx.find(clean) ?: return null
        val s = (m.groupValues[1].ifEmpty { m.groupValues[3] }).toIntOrNull() ?: return null
        val e = (m.groupValues[2].ifEmpty { m.groupValues[4] }).toIntOrNull() ?: return null
        return s to e
    }
}
