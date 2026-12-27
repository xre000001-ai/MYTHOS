package app.mythos.ui.ai

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/**
 * Tree for the streaming renderer.
 *
 * [MarkdownMemo] caches the document as blank-line-separated chunks instead of re-parsing the whole
 * answer on every delta. That is only safe if a document really is its chunks side by side — which
 * is what these tests pin down, so a future change to the parser cannot quietly make the two
 * disagree.
 */
class MarkdownMemoTest {

    private val document = """
        # Heading

        An opening paragraph
        that runs over two lines.

        - first bullet
        - second bullet

        ```kotlin
        val a = 1

        val b = 2
        ```

        | name | value |
        | --- | --- |
        | one | 1 |
        | two | 2 |

        > a quoted line

        https://example.com/page

        A closing sentence.
    """.trimIndent()

    @Test
    fun chunksParseToTheSameBlocksAsTheWholeDocument() {
        val whole = MarkdownParser.parse(document)
        val byChunks = MarkdownParser.split(document).flatMap { MarkdownParser.parse(it) }
        assertThat(byChunks).isEqualTo(whole)
    }

    @Test
    fun aBlankLineInsideFencedCodeStaysInOneChunk() {
        val chunks = MarkdownParser.split(document)
        // The fenced block holds a blank line, so it must not have been cut in two — otherwise the
        // second half would be read as prose and the code block would lose its body.
        assertThat(chunks.count { it.contains("val b = 2") }).isEqualTo(1)
        assertThat(chunks.any { it.contains("```kotlin") && it.contains("val b = 2") }).isTrue()
    }

    @Test
    fun memoMatchesAFullParseAtEveryStepOfAStream() {
        val memo = MarkdownMemo()
        // Grow the answer a few characters at a time, the way a stream arrives, and check the
        // memoised block list against a clean parse of the same text on every step.
        for (end in 1..document.length step 7) {
            val text = document.substring(0, end)
            assertThat(memo.blocks(text)).isEqualTo(MarkdownParser.parse(text))
        }
        assertThat(memo.blocks(document)).isEqualTo(MarkdownParser.parse(document))
    }

    @Test
    fun aDifferentAnswerDoesNotReuseThePreviousOne() {
        val memo = MarkdownMemo()
        memo.blocks(document)
        val other = "Just one line."
        assertThat(memo.blocks(other)).isEqualTo(MarkdownParser.parse(other))
    }
}
