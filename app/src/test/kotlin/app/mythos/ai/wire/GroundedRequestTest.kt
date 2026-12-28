package app.mythos.ai.wire

import app.mythos.ai.domain.AiProviders
import app.mythos.ai.domain.ChatTurn
import app.mythos.ai.data.wire.AnthropicWire
import app.mythos.ai.data.wire.GeminiWire
import app.mythos.ai.data.wire.OpenAiWire
import com.google.common.truth.Truth.assertThat
import okio.Buffer
import org.json.JSONObject
import org.junit.Test

/**
 * Provider-side web search is a tool in the request body, so the body is what gets tested.
 *
 * Whether a given key is *allowed* to use it is a quota question that only the provider can answer —
 * `AiGrounding` measures that. What must never happen is the app asking for a tool the provider does
 * not have, or forgetting the tool when the caller asked for grounding.
 */
class GroundedRequestTest {

    private val turns = listOf(ChatTurn("user", "what is the latest demon slayer news"))

    private fun bodyOf(request: okhttp3.Request): JSONObject {
        val buffer = Buffer()
        request.body?.writeTo(buffer)
        return JSONObject(buffer.readUtf8())
    }

    private fun gemini(grounded: Boolean) = GeminiWire.chatRequest(
        spec = AiProviders.GEMINI,
        base = "https://generativelanguage.googleapis.com/v1beta",
        apiKey = "k",
        model = "gemini-3.5-flash-lite",
        system = "You are MYTHOS.",
        turns = turns,
        maxOutput = 100,
        grounded = grounded,
    )

    @Test
    fun geminiAsksForGoogleSearchOnlyWhenGrounded() {
        val grounded = bodyOf(gemini(true))
        assertThat(grounded.has("tools")).isTrue()
        val tool = grounded.getJSONArray("tools").getJSONObject(0)
        assertThat(tool.has("google_search")).isTrue()

        val plain = bodyOf(gemini(false))
        assertThat(plain.has("tools")).isFalse()
    }

    @Test
    fun geminiStillCarriesSystemInstructionAndOutputBudgetWhenGrounded() {
        val body = bodyOf(gemini(true))
        assertThat(body.getJSONObject("systemInstruction").getJSONArray("parts")
            .getJSONObject(0).getString("text")).contains("MYTHOS")
        assertThat(body.getJSONObject("generationConfig").getInt("maxOutputTokens")).isEqualTo(100)
    }

    @Test
    fun anthropicAsksForItsServerSideWebSearchOnlyWhenGrounded() {
        fun request(grounded: Boolean) = AnthropicWire.chatRequest(
            spec = AiProviders.ANTHROPIC,
            base = "https://api.anthropic.com",
            apiKey = "k",
            model = "claude-sonnet-4-5",
            system = "You are MYTHOS.",
            turns = turns,
            maxOutput = 100,
            grounded = grounded,
        )

        val tool = bodyOf(request(true)).getJSONArray("tools").getJSONObject(0)
        assertThat(tool.getString("type")).startsWith("web_search")
        assertThat(tool.getString("name")).isEqualTo("web_search")

        assertThat(bodyOf(request(false)).has("tools")).isFalse()
    }

    @Test
    fun anOpenAiCompatibleProviderIsNeverSentAToolItDoesNotHave() {
        val body = bodyOf(
            OpenAiWire.chatRequest(
                spec = AiProviders.GROQ,
                base = "https://api.groq.com/openai/v1",
                apiKey = "k",
                model = "llama-3.3-70b-versatile",
                system = "You are MYTHOS.",
                turns = turns,
                maxOutput = 100,
                grounded = true,
            ),
        )
        assertThat(body.has("tools")).isFalse()
    }
}
