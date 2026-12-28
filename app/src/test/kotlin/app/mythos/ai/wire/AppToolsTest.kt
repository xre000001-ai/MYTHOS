package app.mythos.ai.wire

import app.mythos.ai.data.wire.AnthropicWire
import app.mythos.ai.data.wire.GeminiWire
import app.mythos.ai.data.wire.OpenAiWire
import app.mythos.ai.domain.AiEvent
import app.mythos.ai.domain.AiProviders
import app.mythos.ai.domain.AiToolCall
import app.mythos.ai.domain.AiToolResult
import app.mythos.ai.domain.AiToolSpec
import app.mythos.ai.domain.ChatTurn
import com.google.common.truth.Truth.assertThat
import okhttp3.Request
import okio.Buffer
import org.junit.Test

/**
 * The app's own tools, on the wire.
 *
 * A chat-completion endpoint has no browsing of its own: the search a hosted assistant appears to
 * have is its application running a tool. MYTHOS is that application, so every wire has to be able
 * to say what the app can do, replay what the model asked for, and read the request back out of the
 * stream. Each of those three is a request body or a chunk, which is what is tested here — the
 * bodies read as text, because `org.json` is a stub in local unit tests and the question is only
 * what was put on the wire.
 */
class AppToolsTest {

    private val tools = listOf(
        AiToolSpec(
            name = "web_search",
            description = "Search the live web.",
            parametersJson = """{"type":"object","properties":{"query":{"type":"string"}},"required":["query"]}""",
        ),
        AiToolSpec(
            name = "search_catalog",
            description = "Search the installed addons.",
            parametersJson = """{"type":"object","properties":{"query":{"type":"string"}},"required":["query"]}""",
        ),
    )

    private val asked = ChatTurn("user", "is Dune Part Three out yet?")

    /** The transcript after one round: the model called a tool and the app answered it. */
    private val transcript = listOf(
        asked,
        ChatTurn(role = "assistant", text = "", toolCalls = listOf(
            AiToolCall(id = "call_1", name = "web_search", argumentsJson = """{"query":"Dune Part Three"}"""),
        )),
        ChatTurn(role = "tool", text = "", toolResults = listOf(
            AiToolResult(id = "call_1", name = "web_search", content = """{"results":[]}"""),
        )),
    )

    private fun bodyOf(request: Request): String {
        val buffer = Buffer()
        request.body?.writeTo(buffer)
        return buffer.readUtf8()
    }

    private fun openAi(turns: List<ChatTurn>, offer: List<AiToolSpec>) = bodyOf(
        OpenAiWire.chatRequest(
            spec = AiProviders.GROQ,
            base = "https://api.groq.com/openai/v1",
            apiKey = "k",
            model = "llama-3.3-70b-versatile",
            system = "You are MYTHOS.",
            turns = turns,
            maxOutput = 100,
            grounded = false,
            tools = offer,
        ),
    )

    private fun gemini(turns: List<ChatTurn>, offer: List<AiToolSpec>, grounded: Boolean = false) = bodyOf(
        GeminiWire.chatRequest(
            spec = AiProviders.GEMINI,
            base = "https://generativelanguage.googleapis.com/v1beta",
            apiKey = "k",
            model = "gemini-3.5-flash-lite",
            system = "You are MYTHOS.",
            turns = turns,
            maxOutput = 100,
            grounded = grounded,
            tools = offer,
        ),
    )

    @Test
    fun openAiIsToldWhatTheAppCanDo() {
        val body = openAi(listOf(asked), tools)
        assertThat(body).contains("\"tools\"")
        assertThat(body).contains("web_search")
        assertThat(body).contains("search_catalog")
        // The model chooses; without this the provider picks for it and can refuse to call at all.
        assertThat(body).contains("\"tool_choice\":\"auto\"")
        // The schema travels with the tool, or the model has to guess the argument name.
        assertThat(body).contains("\"required\":[\"query\"]")
    }

    @Test
    fun openAiWithNoToolsSaysNothingAboutThem() {
        val body = openAi(listOf(asked), emptyList())
        assertThat(body).doesNotContain("\"tools\"")
        assertThat(body).doesNotContain("tool_choice")
    }

    @Test
    fun openAiReplaysTheCallAndTheAnswer() {
        val body = openAi(transcript, tools)
        assertThat(body).contains("\"tool_calls\"")
        assertThat(body).contains("\"id\":\"call_1\"")
        // The answer goes back on the `tool` role, tied to the call, or the provider rejects it.
        assertThat(body).contains("\"role\":\"tool\"")
        assertThat(body).contains("\"tool_call_id\":\"call_1\"")
        assertThat(body).contains("Dune Part Three")
    }

    @Test
    fun openAiReadsAFragmentedToolCallOutOfTheStream() {
        val first = OpenAiWire.parseChunk(
            """{"choices":[{"delta":{"tool_calls":[{"index":0,"id":"call_9","type":"function","function":{"name":"web_search","arguments":"{\"que"}}]}}]}""",
        )
        val second = OpenAiWire.parseChunk(
            """{"choices":[{"delta":{"tool_calls":[{"index":0,"function":{"arguments":"ry\":\"dune\"}"}}]}}]}""",
        )
        assertThat(first).isInstanceOf(AiEvent.ToolCallDelta::class.java)
        assertThat(second).isInstanceOf(AiEvent.ToolCallDelta::class.java)

        val open = first as AiEvent.ToolCallDelta
        assertThat(open.index).isEqualTo(0)
        assertThat(open.id).isEqualTo("call_9")
        assertThat(open.name).isEqualTo("web_search")
        assertThat(open.argumentsFragment).isEqualTo("{\"que")

        // The continuation frame carries no id and no name: those arrive once, and only once.
        val rest = second as AiEvent.ToolCallDelta
        assertThat(rest.id).isNull()
        assertThat(rest.name).isNull()
        assertThat(rest.argumentsFragment).isEqualTo("ry\":\"dune\"}")
    }

    @Test
    fun geminiIsToldWhatTheAppCanDoAndNotAskedToSearchItself() {
        val body = gemini(listOf(asked), tools)
        assertThat(body).contains("\"functionDeclarations\"")
        assertThat(body).contains("web_search")
        assertThat(body).contains("search_catalog")
        // Google's own search cannot share a request with declarations — tools take precedence.
        assertThat(body).doesNotContain("google_search")
    }

    @Test
    fun evenAGroundedTurnSaysNothingAboutGoogleSearchWhenToolsAreOffered() {
        val body = gemini(listOf(asked), tools, grounded = true)
        assertThat(body).contains("\"functionDeclarations\"")
        assertThat(body).doesNotContain("google_search")
    }

    @Test
    fun geminiReplaysTheCallAndAnswersItAsAUserTurn() {
        val body = gemini(transcript, tools)
        assertThat(body).contains("\"functionCall\"")
        assertThat(body).contains("\"functionResponse\"")
        // The call is the model's own turn; the response has to come back as a user turn, because
        // Gemini has no tool role and rejects a functionResponse filed under "model".
        assertThat(body.split("\"role\":\"user\"").size - 1).isEqualTo(2)
        assertThat(body.split("\"role\":\"model\"").size - 1).isEqualTo(1)
    }

    @Test
    fun geminiReadsAFunctionCallFrame() {
        val event = GeminiWire.parseChunk(
            """{"candidates":[{"content":{"role":"model","parts":[{"functionCall":{"name":"web_search","args":{"query":"dune part three"}}}]},"finishReason":"STOP"}]}""",
        )
        assertThat(event).isInstanceOf(AiEvent.ToolCallDelta::class.java)
        val call = event as AiEvent.ToolCallDelta
        assertThat(call.name).isEqualTo("web_search")
        assertThat(call.argumentsFragment).contains("dune part three")
    }

    @Test
    fun geminiSignatureTravelsOutOfTheStreamAndBackIntoTheNextRequest() {
        // Gemini 3.x signs every functionCall and rejects the follow-up request with a 400 if the
        // call is sent back unsigned ("Function call is missing a thought_signature"). Measured
        // against the live API: with the signature replayed, round two answers normally.
        val event = GeminiWire.parseChunk(
            """{"candidates":[{"content":{"parts":[{"functionCall":{"name":"web_search","args":{"query":"dune"}},"thoughtSignature":"EqQB+/sig=="}]}}]}""",
        )
        val call = event as AiEvent.ToolCallDelta
        assertThat(call.signature).isEqualTo("EqQB+/sig==")

        val body = gemini(
            listOf(
                asked,
                ChatTurn(role = "assistant", text = "", toolCalls = listOf(
                    AiToolCall(
                        id = "call_1",
                        name = "web_search",
                        argumentsJson = """{"query":"dune"}""",
                        signature = "EqQB+/sig==",
                    ),
                )),
                ChatTurn(role = "tool", text = "", toolResults = listOf(
                    AiToolResult(id = "call_1", name = "web_search", content = """{"results":[]}"""),
                )),
            ),
            tools,
        )
        assertThat(body).contains("thoughtSignature")
        assertThat(body).contains("EqQB+/sig==")
    }

    @Test
    fun aCallWithNoSignatureIsReplayedWithoutOne() {
        // Every other provider sends none, and an empty thoughtSignature field is not the same as
        // no field at all.
        val body = gemini(transcript, tools)
        assertThat(body).doesNotContain("thoughtSignature")
    }

    @Test
    fun anthropicIsNotSentToolsItCannotRun() {
        // Its wire reads tool_use as content blocks and the app does not speak that back, so the app
        // offers it nothing and relies on the research block instead.
        val body = bodyOf(
            AnthropicWire.chatRequest(
                spec = AiProviders.ANTHROPIC,
                base = "https://api.anthropic.com",
                apiKey = "k",
                model = "claude-sonnet-4-5",
                system = "You are MYTHOS.",
                turns = listOf(asked),
                maxOutput = 100,
                grounded = false,
                tools = tools,
            ),
        )
        assertThat(body).doesNotContain("web_search")
        assertThat(body).doesNotContain("search_catalog")
        assertThat(body).doesNotContain("\"tools\"")
        // The conversation itself is untouched.
        assertThat(body).contains("Dune Part Three")
    }
}
