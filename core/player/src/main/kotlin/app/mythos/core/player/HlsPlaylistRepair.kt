package app.mythos.core.player

import java.util.Locale
import kotlin.math.ceil

/**
 * Repairs the small malformations that make a strict parser reject an otherwise playable HLS
 * playlist. Real hosts emit all of these:
 *
 * - a UTF-8 BOM or NUL padding in front of `#EXTM3U`, so the header is never recognised;
 * - no `#EXTM3U` line at all, just tags and segment names;
 * - blanks lines between `#EXTINF` and its segment URI;
 * - `#EXTINF` without a duration (`#EXTINF:,` / `#EXTINF:` / `#EXTINF:abc,`) — the parser throws;
 * - `URI=` attribute values without the quotes the spec requires (`#EXT-X-KEY:…,URI=https://…`);
 * - no `#EXT-X-TARGETDURATION` in a media playlist;
 * - `\r` line endings and stray whitespace around URIs, which end up inside the request URL.
 *
 * Every change is conditional. A playlist that is already well-formed is returned byte for byte
 * with `changed == false`, so this can run on every playlist fetch without touching healthy
 * streams — which matters, because a wrong rewrite is far worse than a stream that fails.
 */
object HlsPlaylistRepair {

    class Result(val playlist: String, val changed: Boolean)

    private const val DEFAULT_SEGMENT_SECONDS = 10.0
    private const val HEADER = "#EXTM3U"

    private val UNQUOTED_URI = Regex("""(URI=)([^"\s,][^",]*)""", RegexOption.IGNORE_CASE)

    fun repair(raw: String): Result {
        if (raw.isEmpty()) return Result(raw, false)

        var text = raw
            .replace("\uFEFF", "")
            .replace("\u0000", "")
            .replace("\r\n", "\n")
            .replace('\r', '\n')
        var changed = text != raw

        val lines = text.split('\n').let { split ->
            // The split of a trailing newline yields a final empty element that is not a blank
            // line in the file; drop it so real blank lines can be counted as a change.
            if (split.isNotEmpty() && split.last().isEmpty()) split.subList(0, split.size - 1) else split
        }
        val result = ArrayList<String>(lines.size + 4)
        val knownDurations = lines.mapNotNull { extinfSeconds(it) }
        val fallbackDuration = median(knownDurations) ?: DEFAULT_SEGMENT_SECONDS

        for (line in lines) {
            val trimmed = line.trim()
            if (trimmed.isEmpty()) {
                changed = true
                continue
            }
            val repairedLine = when {
                trimmed.startsWith("#EXTINF", ignoreCase = true) -> fixExtinf(trimmed, fallbackDuration)
                trimmed.contains("URI=", ignoreCase = true) -> fixUnquotedUri(trimmed)
                else -> trimmed
            }
            if (repairedLine != line) changed = true
            result += repairedLine
        }

        val hasHeader = result.firstOrNull()?.startsWith(HEADER, ignoreCase = true) == true
        val looksLikePlaylist = result.any {
            it.startsWith("#EXTINF", ignoreCase = true) || it.startsWith("#EXT-X-", ignoreCase = true)
        }
        // Never invent a header for something that is not a playlist at all (an HTML error page or
        // a JSON body would otherwise be turned into a one-segment playlist).
        if (!hasHeader && !looksLikePlaylist) return Result(raw, false)
        if (!hasHeader) {
            result.add(0, HEADER)
            changed = true
        }

        val hasTargetDuration = result.any { it.startsWith("#EXT-X-TARGETDURATION", ignoreCase = true) }
        if (!hasTargetDuration) {
            val longest = result.mapNotNull { extinfSeconds(it) }.maxOrNull()
            if (longest != null && longest > 0.0) {
                val insertAt = if (result.size > 1 && result[1].startsWith("#EXT-X-VERSION", ignoreCase = true)) 2 else 1
                result.add(insertAt, "#EXT-X-TARGETDURATION:${ceil(longest).toInt().coerceAtLeast(1)}")
                changed = true
            }
        }

        if (!changed) return Result(raw, false)
        val joined = result.joinToString("\n")
        return Result(if (raw.endsWith("\n")) joined + "\n" else joined, true)
    }

    /** `#EXTINF:<seconds>,<title>`; a missing or unparseable duration makes the parser throw. */
    private fun fixExtinf(line: String, fallbackSeconds: Double): String {
        val body = line.substringAfter(':', "")
        val head = body.substringBefore(',').trim()
        val seconds = head.toDoubleOrNull()
        if (seconds != null && seconds >= 0.0) return line
        val tail = if (body.contains(',')) body.substring(body.indexOf(',')) else ","
        return "#EXTINF:" + formatSeconds(fallbackSeconds) + tail
    }

    private fun fixUnquotedUri(line: String): String =
        UNQUOTED_URI.replace(line) { match -> "${match.groupValues[1]}\"${match.groupValues[2]}\"" }

    private fun extinfSeconds(line: String): Double? {
        if (!line.trimStart().startsWith("#EXTINF", ignoreCase = true)) return null
        val head = line.substringAfter(':', "").substringBefore(',').trim()
        return head.toDoubleOrNull()?.takeIf { it > 0.0 }
    }

    private fun formatSeconds(value: Double): String {
        val text = String.format(Locale.US, "%.3f", value)
        return text.trimEnd('0').trimEnd('.')
    }

    private fun median(values: List<Double>): Double? {
        if (values.isEmpty()) return null
        val sorted = values.sorted()
        return sorted[sorted.size / 2]
    }
}
