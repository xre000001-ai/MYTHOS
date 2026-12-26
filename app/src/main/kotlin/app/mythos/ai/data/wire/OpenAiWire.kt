package app.mythos.ai.data.wire

import app.mythos.ai.domain.AiEvent
import app.mythos.ai.domain.AiFailure
import app.mythos.ai.domain.AiProtocol
import app.mythos.ai.domain.AiProviderSpec
import app.mythos.ai.domain.ChatTurn
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

/**
 * The OpenAI `/chat/completions` shape, used by Groq, Z.ai, OpenAI, OpenRouter and any custom
 * OpenAI-compatible server. Groq and OpenRouter add their own identification headers.
 */
object OpenAiWire : AiWire {

    override val protocol: AiProtocol = AiProtocol.OPENAI

    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    override fun chatRequest(
        spec: AiProviderSpec,
        base: String,
        apiKey: String,
        model: String,
        system: String,
        turns: List<ChatTurn>,
    ): Request {
        val messages = JSONArray()
        if (system.isNotBlank()) {
            messages.put(JSONObject().put("role", "system").put("content", system))
        }
        turns.forEach { messages.put(JSONObject().put("role", it.role).put("content", it.text)) }
        // No temperature: reasoning models reject any value other than their own default.
        val body = JSONObject()
            .put("model", model)
            .put("messages", messages)
            .put("stream", true)
            .put("max_tokens", 2048)

        val builder = Request.Builder()
            .url("$base/chat/completions")
            .header("Authorization", "Bearer $apiKey")
            .header("Content-Type", "application/json")
            .header("Accept", "text/event-stream")
            .header("User-Agent", USER_AGENT)
            .post(body.toString().toRequestBody(jsonMedia))

        if (spec.id == "OPENROUTER") {
            builder.header("HTTP-Referer", "https://mythos.app")
            builder.header("X-Title", "MYTHOS")
        }
        return builder.build()
    }

    override fun modelsRequest(spec: AiProviderSpec, base: String, apiKey: String): Request {
        val builder = Request.Builder()
            .url("$base${spec.modelsPath}")
            .get()
            .header("Authorization", "Bearer $apiKey")
            .header("Accept", "application/json")
            .header("User-Agent", USER_AGENT)
        if (spec.id == "OPENROUTER") {
            builder.header("HTTP-Referer", "https://mythos.app")
            builder.header("X-Title", "MYTHOS")
        }
        return builder.build()
    }

    override fun parseChunk(payload: String): AiEvent? = runCatching {
        val obj = JSONObject(payload)
        obj.optJSONObject("error")?.let { error ->
            return AiEvent.Failure(
                AiFailure(AiFailure.Kind.UNKNOWN, error.optString("message").ifBlank { "provider error" }),
            )
        }
        val choices = obj.optJSONArray("choices") ?: return null
        if (choices.length() == 0) return null // usage-only chunk
        val delta = choices.optJSONObject(0)?.optJSONObject("delta") ?: return null
        val text = delta.optString("content")
        if (text.isEmpty()) null else AiEvent.Delta(text)
    }.getOrNull()

    override fun extractWholeBody(body: String): String = runCatching {
        val obj = JSONObject(body)
        obj.optJSONArray("choices")?.optJSONObject(0)
            ?.optJSONObject("message")?.optString("content").orEmpty()
    }.getOrDefault("")

    override fun parseModels(raw: String): List<String> {
        val ids = mutableListOf<String>()
        runCatching {
            if (raw.trimStart().startsWith("[")) {
                val array = JSONArray(raw)
                for (i in 0 until array.length()) {
                    array.optJSONObject(i)?.optString("id")?.takeIf { it.isNotBlank() }?.let(ids::add)
                }
            } else {
                val root = JSONObject(raw)
                val data = root.optJSONArray("data") ?: root.optJSONArray("models") ?: JSONArray()
                for (i in 0 until data.length()) {
                    val item = data.optJSONObject(i) ?: continue
                    val name = item.optString("id").ifBlank { item.optString("name") }
                        .removePrefix("models/")
                    if (name.isNotBlank()) ids.add(name)
                }
            }
        }
        return ids
    }
}
