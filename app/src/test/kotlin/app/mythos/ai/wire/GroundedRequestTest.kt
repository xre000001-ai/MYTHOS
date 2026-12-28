package app.mythos.ai.wire

import app.mythos.ai.data.wire.AnthropicWire
import app.mythos.ai.data.wire.GeminiWire
import app.mythos.ai.data.wire.OpenAiWire
import app.mythos.ai.domain.AiProviders
import app.mythos.ai.domain.ChatTurn
import com.google.common.truth.Truth.assertThat
import okhttp3.Request
import okio.Buffer
import org.junit.Test

/**
 * Provider-side web search is a tool in the request body, so the body is what gets tested.
 *
 * Whether a given key is *allowed* to use it is a quota question that only the provider can answer —
 * `AiGrounding` measures that. What must never happen is the app asking for a tool the provider does
 * not have, or forgetting the tool when the caller asked for grounding.
 *
 * The body is read as text rather than parsed: `org.json` is a stub in local unit tests, and the
 * question here is only what was put on the wire.
 */
class GroundedRequestTest {

    private val turns = listOf(ChatTurn("user", "what is the latest demon slayer news"))

    private fun bodyOf(request: Request): String {
        val buffer = Buffer()
        request.body?.writeTo(buffer)
        return buffer.readUtf8()
    }

    private fun gemini(grounded: Boolean) = bodyOf(
        GeminiWire.chatRequest(
            spec = AiProviders.GEMINI,
            base = "https://generativelanguage.googleapis.com/v1beta",
            apiKey = "k",
            model = "gemini-3.5-flash-lite",
            system = "You are MYTHOS.",
            turns = turns,
            maxOutput = 100,
            grounded = grounded,
        ),
    )

    @Test
    fun geminiAsksForGoogleSearchOnlyWhenGrounded() {
        val grounded = gemini(true)
        assertThat(grounded).contains("\"tools\"")
        assertThat(grounded).contains("\"google_search\"")

        val plain = gemini(false)
        assertThat(plain).doesNotContain("\"tools\"")
        assertThat(plain).doesNotContain("google_search")
    }

    @Test
    fun ungroundedGeminiSwitchesItsOwnToolsOff() {
        // Gemini 3.x decides on its own to call a server-side research tool, the endpoint answers
        // with a functionCall and no text, and the app reported "the model sent nothing". Tools are
        // shut off for the turn when the app is not the one offering one.
        val plain = gemini(false)
        assertThat(plain).contains("\"toolConfig\"")
        assertThat(plain).contains("\"functionCallingConfig\"")
        assertThat(plain).contains("NONE")
    }

    @Test
    fun groundedGeminiKeepsToolCallingOpen() {
        val grounded = gemini(true)
        assertThat(grounded).doesNotContain("\"functionCallingConfig\"")
    }

    @Test
    fun geminiStillCarriesSystemInstructionAndOutputBudgetWhenGrounded() {
        val body = gemini(true)
        assertThat(body).contains("\"systemInstruction\"")
        assertThat(body).contains("You are MYTHOS.")
        assertThat(body).contains("\"maxOutputTokens\"")
        assertThat(body).contains("100")
        // The turn itself must still be there — a tool must never replace the conversation.
        assertThat(body).contains("demon slayer news")
    }

    @Test
    fun anthropicAsksForItsServerSideWebSearchOnlyWhenGrounded() {
        fun request(grounded: Boolean) = bodyOf(
            AnthropicWire.chatRequest(
                spec = AiProviders.ANTHROPIC,
                base = "https://api.anthropic.com",
                apiKey = "k",
                model = "claude-sonnet-4-5",
                system = "You are MYTHOS.",
                turns = turns,
                maxOutput = 100,
                grounded = grounded,
            ),
        )

        val grounded = request(true)
        assertThat(grounded).contains("\"tools\"")
        assertThat(grounded).contains("web_search")
        assertThat(grounded).contains("\"max_uses\"")

        assertThat(request(false)).doesNotContain("\"tools\"")
    }

    @Test
    fun anOpenAiCompatibleProviderIsNeverSentAToolItDoesNotHave() {
        // OpenRouter (like most OpenAI-shaped APIs) has no built-in browser of its own; asking it
        // for one is a 400 that costs the whole turn.
        val body = bodyOf(
            OpenAiWire.chatRequest(
                spec = AiProviders.OPENROUTER,
                base = "https://openrouter.ai/api/v1",
                apiKey = "k",
                model = "google/gemini-3.5-flash-lite",
                system = "You are MYTHOS.",
                turns = turns,
                maxOutput = 100,
                grounded = true,
            ),
        )
        assertThat(body).doesNotContain("\"tools\"")
    }

    @Test
    fun groqIsAskedForItsOwnBrowserOnlyWhenGrounded() {
        fun request(grounded: Boolean) = bodyOf(
            OpenAiWire.chatRequest(
                spec = AiProviders.GROQ,
                base = "https://api.groq.com/openai/v1",
                apiKey = "k",
                model = "openai/gpt-oss-20b",
                system = "You are MYTHOS.",
                turns = turns,
                maxOutput = 100,
                grounded = grounded,
            ),
        )

        val grounded = request(true)
        // Measured against the live API: this exact tool makes the model search before answering.
        assertThat(grounded).contains("\"type\":\"browser_search\"")
        // gpt-oss spends its budget on thinking first; low effort is what leaves room for an answer.
        assertThat(grounded).contains("\"reasoning_effort\":\"low\"")

        val plain = request(false)
        assertThat(plain).doesNotContain("browser_search")
        assertThat(plain).doesNotContain("\"tools\"")
    }

    @Test
    fun groqsBrowserToolAndTheAppsOwnToolsCanTravelTogether() {
        // Verified live: the API accepts a mixed tool list and the model uses the browser one.
        val body = bodyOf(
            OpenAiWire.chatRequest(
                spec = AiProviders.GROQ,
                base = "https://api.groq.com/openai/v1",
                apiKey = "k",
                model = "openai/gpt-oss-20b",
                system = "You are MYTHOS.",
                turns = turns,
                maxOutput = 100,
                grounded = true,
                tools = listOf(
                    app.mythos.ai.domain.AiToolSpec(
                        name = "search_catalog",
                        description = "Search the installed addons.",
                        parametersJson = """{"type":"object","properties":{"query":{"type":"string"}}}""",
                    ),
                ),
            ),
        )
        assertThat(body).contains("browser_search")
        assertThat(body).contains("search_catalog")
        assertThat(body).contains("\"tool_choice\":\"auto\"")
    }
}
