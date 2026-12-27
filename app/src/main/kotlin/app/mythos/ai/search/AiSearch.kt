package app.mythos.ai.search

import app.mythos.core.model.MediaItem
import java.util.Locale

/**
 * The assistant's side of search.
 *
 * It is not a search engine and it draws nothing. All it does is read a rough sentence ("the SRK
 * movie about Mumbai") and name the titles that sentence probably means, best first. The addons
 * then resolve each of those names into a real catalogue entry, and those entries — poster, year,
 * kind, rating — are what the person sees. A title the addons cannot resolve is never drawn as a
 * card, because a card with no catalogue behind it would be a guess wearing a poster.
 */
object AiSearch {
    /** How many titles to ask for. Six fits one row on any phone and keeps the request short. */
    const val MAX_TITLES = 6

    const val SYSTEM: String =
        "You are the search helper inside a movie and series app. Turn what the person typed into " +
            "the titles they most likely mean.\n" +
            "Reply with up to " + MAX_TITLES + " lines and nothing else. One title per line, in " +
            "exactly this shape:\n" +
            "TITLE | movie or series | year\n" +
            "Best match first, exact English title, and ? for the year when you are not sure. " +
            "No numbering, no bullets, no commentary, no headings, no blank lines.\n" +
            "Rules: never say whether a title is available anywhere, because you cannot see this " +
            "person's catalogues. If what they typed is not a title at all — a question, a mood, a " +
            "person, a plot — name the titles that answer it. Keep the person's own language out of " +
            "the titles: they must be the real, searchable names."

    fun question(query: String): String = "What they typed: \"$query\""
}

/** The words a model puts right after an opening fence. None of them is a title. */
private val FENCE_TAGS = setOf(
    "text", "txt", "plaintext", "plain", "markdown", "md", "csv", "tsv", "output", "result", "results",
)

/** One title the assistant named, before the addons resolved it. */
data class AiSuggestion(
    val title: String,
    /** "movie", "series", or null when it did not say. */
    val type: String? = null,
    val year: Int? = null,
)

/** Everything the unified search screen needs to draw the AI row, or nothing at all. */
data class AiSearchState(
    val query: String = "",
    val running: Boolean = false,
    /** What the assistant named, in its own order. Kept even when nothing resolved. */
    val suggestions: List<AiSuggestion> = emptyList(),
    /** The same titles as real catalogue entries; this is the only thing drawn as cards. */
    val items: List<MediaItem> = emptyList(),
    /** Which provider and model actually produced this, for attribution. */
    val providerLabel: String = "",
    val model: String = "",
    val error: String? = null,
    /** True when no provider has a key, so the row stays hidden instead of nagging. */
    val noKey: Boolean = false,
) {
    /** Nothing worth drawing: no cards, no failure, nothing running. */
    val isEmpty: Boolean get() = items.isEmpty() && error == null && !running
}

/**
 * Reads the `TITLE | TYPE | YEAR` lines back out of whatever the model sent.
 *
 * Every step is a fallback rather than an assumption: providers wrap answers in fences, number the
 * lines anyway, use an em dash instead of a pipe, or drop the type and year entirely. A line that
 * cannot be split is still a title, and a title is still useful; only a line with no words in it is
 * dropped.
 */
fun parseAiSuggestions(raw: String): List<AiSuggestion> {
    var cleaned = raw.trim()
    // A fenced block, with or without a language tag. `removePrefix("```")` used to leave the tag
    // in place, so ```text at the top of a reply became a suggestion called "text".
    if (cleaned.startsWith("```")) {
        cleaned = cleaned.removePrefix("```")
        val first = cleaned.substringBefore('\n').trim()
        if (first.lowercase() in FENCE_TAGS) cleaned = cleaned.substringAfter('\n', "")
    }
    if (cleaned.endsWith("```")) cleaned = cleaned.removeSuffix("```")
    cleaned = cleaned.trim()
    if (cleaned.isEmpty()) return emptyList()

    val seen = LinkedHashSet<String>()
    val out = ArrayList<AiSuggestion>()
    for (line in cleaned.lines()) {
        // "1. Title", "- Title", "* Title", "TITLE: Title" — none of these are the format, but a
        // model that had a different day still means the same thing.
        var work = line.trim()
            .removePrefix("- ").removePrefix("* ").removePrefix("• ")
            .trim()
        work = work.replace(Regex("^\\d+[.)]\\s*"), "")
        work = work.replace(Regex("^(?i)TITLE\\s*[:\\-]\\s*"), "")
        if (work.isBlank()) continue
        // "Here are the titles:" is a sentence about the answer, not one of the titles: a real
        // title almost never ends in a colon, and a heading never contains a field separator.
        if (work.endsWith(":") && work.none { it == '|' || it == '\u2014' || it == '\t' }) continue

        val parts = work.split('|', '—', '\t')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        if (parts.isEmpty()) continue

        val title = parts.first().trim().trim('"', '\u201C', '\u201D', '.')
        if (title.isBlank() || title.equals("NONE", true)) continue
        val key = title.lowercase(Locale.ROOT)
        if (!seen.add(key)) continue

        val rest = parts.drop(1)
        val type = rest.firstOrNull { it.any { c -> c.isLetter() } }?.let { value ->
            when {
                value.startsWith("movie", true) || value.startsWith("film", true) -> "movie"
                value.startsWith("series", true) || value.startsWith("tv", true) ||
                    value.startsWith("show", true) -> "series"
                else -> null
            }
        }
        val year = rest.firstOrNull { it.length == 4 && it.all { c -> c.isDigit() } }?.toIntOrNull()
            ?: Regex("\\b(19|20)\\d{2}\\b").find(rest.joinToString(" "))?.value?.toIntOrNull()

        out.add(AiSuggestion(title = title, type = type, year = year))
        if (out.size >= AiSearch.MAX_TITLES) break
    }
    return out
}
