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
        maxOutput: Int,
        @Suppress("UNUSED_PARAMETER")
        grounded: Boolean,
        tools: List<AiToolSpec>,
    ): Request {
        val messages = JSONArray()
        if (system.isNotBlank()) {
            messages.put(JSONObject().put("role", "system").put("content", system))
        }
        turns.forEach { turn ->
            when {
                // The tool's answer: OpenAI's `tool` role, tied back by the call's id.
                turn.toolResults.isNotEmpty() -> turn.toolResults.forEach { result ->
                    messages.put(
                        JSONObject()
                            .put("role", "tool")
                            .put("tool_call_id", result.id)
                            .put("content", result.content),
                    )
                }
                // The assistant asking for tools.
                turn.toolCalls.isNotEmpty() -> messages.put(
                    JSONObject()
                        .put("role", "assistant")
                        .put("content", turn.text.ifBlank { JSONObject.NULL })
                        .put(
                            "tool_calls",
                            JSONArray().apply {
                                turn.toolCalls.forEach { call ->
                                    put(
                                        JSONObject()
                                            .put("id", call.id)
                                            .put("type", "function")
                                            .put(
                                                "function",
                                                JSONObject()
                                                    .put("name", call.name)
                                                    .put("arguments", call.argumentsJson.ifBlank { "{}" }),
                                            ),
                                    )
                                }
                            },
                        ),
                )
                else -> messages.put(JSONObject().put("role", turn.role).put("content", turn.text))
            }
        }
        // No temperature: reasoning models reject any value other than their own default.
        val body = JSONObject()
            .put("model", model)
            .put("messages", messages)
            .put("stream", true)
        // A flat 2048 was this app's own ceiling and nothing else, and it is what cut long answers
        // off mid-sentence. When the catalogue knows the model's limit we send that many tokens;
        // when it does not, we send no field at all, which makes the provider apply the model's
        // real maximum. OpenAI retired `max_tokens` for its current models; Groq accepts both.
        if (maxOutput > 0) {
            if (spec.id == "OPENAI" || spec.id == "GROQ") {
                body.put("max_completion_tokens", maxOutput)
            } else {
                body.put("max_tokens", maxOutput)
            }
        }
        // Tools, in OpenAI's dialect. `tool_choice: auto` lets the model decide; a provider that
        // does not support tools answers with a 400 and the engine retries the turn without them.
        val toolArray = JSONArray()
        tools.forEach { tool ->
            toolArray.put(
                JSONObject()
                    .put("type", "function")
                    .put(
                        "function",
                        JSONObject()
                            .put("name", tool.name)
                            .put("description", tool.description)
                            .put("parameters", runCatching { JSONObject(tool.parametersJson) }
                                .getOrDefault(JSONObject().put("type", "object"))),
                    ),
            )
        }
        // Some providers run a search for the model themselves. Groq's built-in tool is measured:
        // with `{"type":"browser_search"}` in `tools` the model searches before answering, from the
        // provider's own index, and cites what it read. It mixes with function tools — verified — so
        // a grounded turn still offers the app's catalog tools when the caller wants both.
        if (grounded && spec.nativeSearch) {
            toolArray.put(JSONObject().put("type", "browser_search"))
        }
        if (toolArray.length() > 0) {
            body.put("tools", toolArray)
            // Only the function tools are the model's to choose between in the usual sense; the
            // provider's browser tool is invoked by the provider. Asking for `auto` alongside it is
            // harmless and keeps the function tools callable.
            if (tools.isNotEmpty()) body.put("tool_choice", "auto")
        }
        // gpt-oss on Groq is a reasoning model: at the default effort the thinking stream eats the
        // reply budget and `content` comes back empty (verified against the live API — 16 tokens of
        // budget produced 0 answer characters and finish_reason=length). Low effort answers in 18
        // tokens instead of 54 and still returns the text.
        if (spec.id == "GROQ" && model.contains("gpt-oss", ignoreCase = true)) {
            body.put("reasoning_effort", "low")
        }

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
        // optString renders a JSON null as the four characters "null" (JSONObject.NULL.toString),
        // so a reasoning or tool-call chunk whose content is null spliced "null" into the answer.
        val text = (delta.opt("content") as? String).orEmpty()
        if (text.isNotEmpty()) return AiEvent.Delta(text)
        // A tool call streams as `delta.tool_calls[]`: the id and the function name once, then the
        // arguments in fragments, keyed by `index`. Optional fields are read as nulls so "not sent
        // in this frame" stays different from "sent empty".
        val toolCalls = delta.optJSONArray("tool_calls")
        if (toolCalls != null && toolCalls.length() > 0) {
            val first = toolCalls.optJSONObject(0) ?: return null
            val function = first.optJSONObject("function")
            return AiEvent.ToolCallDelta(
                index = first.optInt("index", 0),
                id = (first.opt("id") as? String)?.takeIf { it.isNotBlank() },
                name = (function?.opt("name") as? String)?.takeIf { it.isNotBlank() },
                argumentsFragment = function?.opt("arguments") as? String,
            )
        }
        // Some models — DeepSeek R1, QwQ, vLLM and Groq's gpt-oss — stream their thinking in
        // `reasoning_content` and the answer in `content`. This used to be returned as answer text,
        // so a reply opened with paragraphs of the model arguing with itself; with a built-in web
        // search it is worse, because the thinking includes choosing the query. It is a separate
        // event now, and [AiHttp] falls back to it only when no answer ever arrives.
        val thinking = (delta.opt("reasoning_content") as? String)
            ?: (delta.opt("reasoning") as? String)
        return if (thinking.isNullOrEmpty()) null else AiEvent.Thinking(thinking)
    }.getOrNull()

    override fun extractWholeBody(body: String): String = runCatching {
        val obj = JSONObject(body)
        (obj.optJSONArray("choices")?.optJSONObject(0)
            ?.optJSONObject("message")?.opt("content") as? String).orEmpty()
    }.getOrDefault("")

    /**
     * Groq answers with a full model record (context_window, max_completion_tokens, modalities,
     * features, pricing); plain OpenAI-compatible servers answer with `{"id": ...}` and nothing
     * else. Both shapes land in [AiModelInfo], and unknown fields simply stay at their defaults.
     */
    override fun parseModels(raw: String): List<AiModelInfo> {
        val out = mutableListOf<AiModelInfo>()
        runCatching {
            val array = if (raw.trimStart().startsWith("[")) {
                JSONArray(raw)
            } else {
                val root = JSONObject(raw)
                root.optJSONArray("data") ?: root.optJSONArray("models") ?: JSONArray()
            }
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                val id = item.optString("id").ifBlank { item.optString("name") }
                    .removePrefix("models/")
                    .trim()
                if (id.isBlank()) continue
                out.add(
                    AiModelInfo(
                        id = id,
                        label = item.optString("name").trim(),
                        contextWindow = item.firstInt("context_window", "context_length", "max_context_length"),
                        maxOutput = item.firstInt("max_completion_tokens", "max_output_length", "max_tokens"),
                        inputModalities = item.stringList("input_modalities"),
                        outputModalities = item.stringList("output_modalities"),
                        features = item.stringList("supported_features"),
                    ),
                )
            }
        }
        return out
    }
}
