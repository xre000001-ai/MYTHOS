package app.mythos.core.player

import java.util.Locale

/**
 * Pure-Kotlin SRT & WebVTT timestamp shifter supporting:
 * - HH:MM:SS,mmm (SRT)
 * - HH:MM:SS.mmm (WebVTT full)
 * - MM:SS.mmm    (WebVTT short)
 * - H:MM:SS,mmm  (single-digit hour SRT/VTT)
 */
object SubtitleOffsetHelper {
    private val cueTimeRegex = Regex(
        """(?:(\d{1,2}):)?(\d{2}):(\d{2})[,.](\d{3})(\s*-->\s*)(?:(\d{1,2}):)?(\d{2}):(\d{2})[,.](\d{3})""",
    )

    fun shiftSubtitleText(raw: String, offsetMs: Long): String {
        if (offsetMs == 0L || raw.isBlank()) return raw
        val isVtt = raw.trimStart('\uFEFF', ' ', '\t', '\r', '\n').startsWith("WEBVTT", ignoreCase = true)
        val sep = if (isVtt) '.' else ','
        return cueTimeRegex.replace(raw) { m ->
            val h1 = m.groupValues[1].ifBlank { "0" }
            val startMs = toMs(h1, m.groupValues[2], m.groupValues[3], m.groupValues[4])
            val arrow = m.groupValues[5]
            val h2 = m.groupValues[6].ifBlank { "0" }
            val endMs = toMs(h2, m.groupValues[7], m.groupValues[8], m.groupValues[9])
            val shiftedStart = (startMs + offsetMs).coerceAtLeast(0L)
            val shiftedEnd = (endMs + offsetMs).coerceAtLeast(shiftedStart + 250L)
            "${formatMs(shiftedStart, sep)}$arrow${formatMs(shiftedEnd, sep)}"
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
