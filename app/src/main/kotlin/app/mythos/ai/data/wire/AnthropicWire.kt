package app.mythos.ai.data.wire

import app.mythos.ai.domain.AiEvent
import app.mythos.ai.domain.AiModelInfo
import app.mythos.ai.domain.AiFailure
import app.mythos.ai.domain.AiProtocol
import app.mythos.ai.domain.AiProviderSpec
import app.mythos.ai.domain.AiToolSpec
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
        maxOutput: Int,
        grounded: Boolean,
        @Suppress("UNUSED_PARAMETER")
        tools: List<AiToolSpec>,
    ): Request {
        // Anthropic's own `web_search` tool is declared below when grounding is allowed, and its
        // tool_use blocks arrive as content blocks rather than as a message role. The app's tools
        // are therefore not declared to this wire in this build: a provider that answers without
        // them still gets every fact the app fetched, injected into the system prompt.
        // Anthropic requires strict user/assistant alternation starting with a user turn, while a
        // chat transcript can hold two assistant turns in a row (retry after an error). Merge them.
        val repaired = mutableListOf<ChatTurn>()
        turns.filter { it.text.isNotBlank() }.forEach { turn ->
            val last = repaired.lastOrNull()
            if (last != null && last.role == turn.role) {
                repaired[repaired.lastIndex] = ChatTurn(turn.role, last.text + "\n\n" + turn.text)
            } else {
                repaired.add(turn)
            }
        }
        while (repaired.isNotEmpty() && repaired.first().role != "user") repaired.removeAt(0)
        val messages = JSONArray()
        repaired.forEach { messages.put(JSONObject().put("role", it.role).put("content", it.text)) }
        val body = JSONObject()
            .put("model", model)
            // Required by this API, unlike the OpenAI shape. The catalogue's own ceiling when we
            // know it; otherwise the documented floor across the current Messages models.
            .put("max_tokens", if (maxOutput > 0) maxOutput else 4_096)
            .put("stream", true)
            .put("messages", messages)
        if (system.isNotBlank()) body.put("system", system)
        // Anthropic's own search tool, executed on their side: three searches per turn, results
        // cited by the model. It is a server-side tool — nothing to execute on the phone.
        if (grounded) {
            body.put(
                "tools",
                JSONArray().put(
                    JSONObject()
                        .put("type", "web_search_20250305")
                        .put("name", "web_search")
                        .put("max_uses", 3),
                ),
            )
        }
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

    /** Anthropic publishes id and display_name only; context limits are not in this reply. */
    override fun parseModels(raw: String): List<AiModelInfo> {
        val out = mutableListOf<AiModelInfo>()
        runCatching {
            val data = JSONObject(raw).optJSONArray("data") ?: return emptyList<AiModelInfo>()
            for (i in 0 until data.length()) {
                val item = data.optJSONObject(i) ?: continue
                val id = item.optString("id").trim()
                if (id.isBlank()) continue
                out.add(AiModelInfo(id = id, label = item.optString("display_name").trim()))
            }
        }
        return out
    }
}
