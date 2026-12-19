package app.mythos.core.player

import java.util.Locale

/**
 * Pure-Kotlin SRT & WebVTT timestamp shifter so Sync-by-Ear and manual -100ms/+100ms
 * offsets genuinely shift subtitle timing on Android ExoPlayer.
 */
object SubtitleOffsetHelper {
    private val srtTimeRegex = Regex("""(\d{2}):(\d{2}):(\d{2})[,.](\d{3})\s*-->\s*(\d{2}):(\d{2}):(\d{2})[,.](\d{3})""")

    fun shiftSubtitleText(raw: String, offsetMs: Long): String {
        if (offsetMs == 0L || raw.isBlank()) return raw
        val isVtt = raw.trimStart().startsWith("WEBVTT", ignoreCase = true)
        val sep = if (isVtt) '.' else ','
        return srtTimeRegex.replace(raw) { m ->
            val startMs = toMs(m.groupValues[1], m.groupValues[2], m.groupValues[3], m.groupValues[4])
            val endMs = toMs(m.groupValues[5], m.groupValues[6], m.groupValues[7], m.groupValues[8])
            val shiftedStart = (startMs + offsetMs).coerceAtLeast(0L)
            val shiftedEnd = (endMs + offsetMs).coerceAtLeast(shiftedStart + 250L)
            "${formatMs(shiftedStart, sep)} --> ${formatMs(shiftedEnd, sep)}"
        }
    }

    private fun toMs(h: String, m: String, s: String, ms: String): Long =
        h.toLong() * 3_600_000L + m.toLong() * 60_000L + s.toLong() * 1_000L + ms.toLong()

    private fun formatMs(totalMs: Long, decimalSep: Char): String {
        val h = totalMs / 3_600_000L
        val m = (totalMs % 3_600_000L) / 60_000L
        val s = (totalMs % 60_000L) / 1_000L
        val ms = totalMs % 1_000L
        return String.format(Locale.US, "%02d:%02d:%02d%c%03d", h, m, s, decimalSep, ms)
    }
}
