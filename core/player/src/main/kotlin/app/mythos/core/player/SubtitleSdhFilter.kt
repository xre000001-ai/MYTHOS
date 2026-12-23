package app.mythos.core.player

import androidx.annotation.OptIn
import androidx.media3.common.text.Cue
import androidx.media3.common.text.CueGroup
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.text.TextOutput

/**
 * Strips hearing-impaired / SDH annotations (speaker labels, sound cues in
 * `[brackets]` / `(parentheses)`, and CEA-608 `>>` chevrons) from live subtitle cues.
 * Adapted from open-source NuvioTV `SubtitleSdhFilter`.
 */
object SubtitleSdhFilter {
    private val squareBrackets = Regex("\\[[^]]*][ \\t]*")
    private val speakerChevrons = Regex("[<>]{2,}[ \t]*")
    private val parentheses = Regex(
        "(?:\\((?=[A-Za-z0-9 '#.,\\\"\\\\\\-\\r\\n]*\\))(?![0-9]*\\))[^)]*\\)|" +
            "\uFF08(?=[A-Za-z0-9 '#.,\\\"\\\\\\-\\r\\n]*\uFF09)(?![0-9]*\uFF09)[^\uFF09]*\uFF09)[ \\t]*",
    )
    private val speakerLabel = Regex(
        "(?m)^([ \\t]*-[ \\t]*)?([A-Za-z0-9 ()'#.,]+|\\[[^]\\r\\n]*]):(?=\\s|$)[ \\t]*",
    )
    private val labelWords = Regex("[ \\t]+")

    fun filterCues(cues: List<Cue>): List<Cue> = cues.mapNotNull { cue ->
        val text = cue.text?.toString() ?: return@mapNotNull cue
        val filtered = filterPlainText(text) ?: return@mapNotNull null
        if (filtered == text) cue else cue.buildUpon().setText(filtered).build()
    }

    fun filterPlainText(text: String): String? {
        var filtered = speakerChevrons.replace(text, "")
        val unlabelled = filtered
        filtered = speakerLabel.replace(unlabelled) { match ->
            val textFollows = unlabelled.substring(match.range.last + 1).substringBefore('\n').isNotBlank()
            if (isSpeakerLabel(match.groupValues[2], textFollows)) match.groups[1]?.value.orEmpty() else match.value
        }
        filtered = squareBrackets.replace(filtered, "")
        filtered = parentheses.replace(filtered, "")
        return filtered.lines()
            .map { it.trimEnd() }
            .filter { line -> line.any { !it.isWhitespace() && it != '-' } }
            .joinToString("\n")
            .takeIf(String::isNotBlank)
    }

    internal fun isSpeakerLabel(label: String, textFollows: Boolean): Boolean {
        if (label.startsWith("[")) return true
        if (label.none(Char::isLetter)) return false
        if (label.none(Char::isLowerCase)) return true
        if (!textFollows) return false
        val words = label.trim().split(labelWords)
        return words.size <= 3 && words.none { it.first().isLowerCase() }
    }
}

@OptIn(UnstableApi::class)
internal class SdhFilteringTextOutput(
    private val delegate: TextOutput,
    private val enabled: () -> Boolean,
) : TextOutput {
    override fun onCues(cueGroup: CueGroup) {
        if (!enabled()) {
            delegate.onCues(cueGroup)
            return
        }
        delegate.onCues(
            CueGroup(SubtitleSdhFilter.filterCues(cueGroup.cues), cueGroup.presentationTimeUs),
        )
    }

    @Suppress("DEPRECATION")
    @Deprecated("Uses the deprecated Media3 callback for text outputs.")
    override fun onCues(cues: List<Cue>) {
        delegate.onCues(if (enabled()) SubtitleSdhFilter.filterCues(cues) else cues)
    }
}
