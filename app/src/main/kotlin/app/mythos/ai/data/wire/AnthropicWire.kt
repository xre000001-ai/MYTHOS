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

/** Anthropic's Messages API: `x-api-key` + a pinned `anthropic-version`. */
object AnthropicWire : AiWire {

    override val protocol: AiProtocol = AiProtocol.ANTHROPIC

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
        turns.forEach { messages.put(JSONObject().put("role", it.role).put("content", it.text)) }
        val body = JSONObject()
            .put("model", model)
            .put("max_tokens", 2048)
            .put("stream", true)
            .put("messages", messages)
        if (system.isNotBlank()) body.put("system", system)
        return Request.Builder()
            .url("$base/v1/messages")
            .header("x-api-key", apiKey)
            .header("anthropic-version", ANTHROPIC_VERSION)
            .header("Content-Type", "application/json")
            .header("Accept", "text/event-stream")
            .header("User-Agent", USER_AGENT)
            .post(body.toString().toRequestBody(jsonMedia))
            .build()
    }

    override fun modelsRequest(spec: AiProviderSpec, base: String, apiKey: String): Request =
        Request.Builder()
            .url("$base/v1/models?limit=1000")
            .get()
            .header("x-api-key", apiKey)
            .header("anthropic-version", ANTHROPIC_VERSION)
            .header("Accept", "application/json")
            .header("User-Agent", USER_AGENT)
            .build()

    override fun parseChunk(payload: String): AiEvent? = runCatching {
        val obj = JSONObject(payload)
        when (obj.optString("type")) {
            "content_block_delta" -> {
                val delta = obj.optJSONObject("delta") ?: return null
                if (delta.optString("type") != "text_delta") return null
                val text = delta.optString("text")
                if (text.isEmpty()) null else AiEvent.Delta(text)
            }
            "error" -> AiEvent.Failure(AiFailure(
                AiFailure.Kind.UNKNOWN,
                obj.optJSONObject("error")?.optString("message").orEmpty().ifBlank { "Claude error" },
            ))
            else -> null
        }
    }.getOrNull()

    override fun extractWholeBody(body: String): String = runCatching {
        val obj = JSONObject(body)
        val content = obj.optJSONArray("content") ?: return ""
        buildString {
            for (i in 0 until content.length()) {
                append(content.optJSONObject(i)?.optString("text").orEmpty())
            }
        }
    }.getOrDefault("")

    override fun parseModels(raw: String): List<String> {
        val ids = mutableListOf<String>()
        runCatching {
            val root = JSONObject(raw)
            val data = root.optJSONArray("data") ?: return emptyList<String>()
            for (i in 0 until data.length()) {
                val item = data.optJSONObject(i) ?: continue
                val id = item.optString("id")
                if (id.isNotBlank()) ids.add(id)
            }
        }
        return ids
    }
}
