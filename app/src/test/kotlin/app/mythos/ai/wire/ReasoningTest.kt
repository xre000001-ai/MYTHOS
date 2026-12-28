package app.mythos.ai.wire

import app.mythos.ai.data.wire.GeminiWire
import app.mythos.ai.data.wire.OpenAiWire
import app.mythos.ai.domain.AiEvent
import com.google.common.truth.Truth.assertThat
import org.junit.Test

/**
 * Thinking is not the answer.
 *
 * Reasoning models stream their chain of thought in a field next to the reply — `reasoning` on
 * Groq's gpt-oss, `reasoning_content` elsewhere, and thought-flagged parts on Gemini. It used to be
 * emitted as answer text, so a reply opened with the model arguing with itself; with a built-in web
 * search that "thinking" also contains the decision of what to search for, which reads as nonsense to
 * anyone waiting for an answer. It travels as its own event now, and the stream shows it only when no
 * reply ever arrives.
 */
class ReasoningTest {

    @Test
    fun groqsReasoningIsNotAnswerText() {
        val event = OpenAiWire.parseChunk(
            """{"choices":[{"delta":{"reasoning":"We need to search for Dune","channel":"analysis"}}]}""",
        )
        assertThat(event).isInstanceOf(AiEvent.Thinking::class.java)
        assertThat((event as AiEvent.Thinking).text).isEqualTo("We need to search for Dune")
    }

    @Test
    fun deepSeeksReasoningFieldIsTheSameThing() {
        val event = OpenAiWire.parseChunk(
            """{"choices":[{"delta":{"reasoning_content":"The user wants a film answer"}}]}""",
        )
        assertThat(event).isInstanceOf(AiEvent.Thinking::class.java)
    }

    @Test
    fun theAnswerItselfIsStillADelta() {
        val event = OpenAiWire.parseChunk("""{"choices":[{"delta":{"content":"Dune Part Three"}}]}""")
        assertThat(event).isInstanceOf(AiEvent.Delta::class.java)
        assertThat((event as AiEvent.Delta).text).isEqualTo("Dune Part Three")
    }

    @Test
    fun geminiThoughtPartsAreThinkingToo() {
        val event = GeminiWire.parseChunk(
            """{"candidates":[{"content":{"parts":[{"text":"Let me pick a query","thought":true}]}}]}""",
        )
        assertThat(event).isInstanceOf(AiEvent.Thinking::class.java)
    }

    @Test
    fun aFrameCarryingBothPrefersTheAnswer() {
        // The thought is still readable for the model; the reader gets the sentence it wrote.
        val event = GeminiWire.parseChunk(
            """{"candidates":[{"content":{"parts":[{"text":"hmm","thought":true},{"text":"It is out now."}]}}]}""",
        )
        assertThat(event).isInstanceOf(AiEvent.Delta::class.java)
        assertThat((event as AiEvent.Delta).text).isEqualTo("It is out now.")
    }
}
