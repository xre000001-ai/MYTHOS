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
 * Google Gemini.
 *
 * Uses the standard `models/{model}:streamGenerateContent?alt=sse` route rather than the newer
 * `/interactions` surface, because that is the endpoint every Generative Language API key is
 * enabled for today. The parser also understands the step-shaped replies, so nothing breaks if the
 * account is enrolled in the newer surface.
 */
object GeminiWire : AiWire {

    override val protocol: AiProtocol = AiProtocol.GEMINI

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
        tools: List<AiToolSpec>,
    ): Request {
        // Gemini rejects a conversation that does not begin with a user turn, and (like Anthropic)
        // two turns of the same role in a row. A transcript being regenerated can hold both.
        val repaired = mutableListOf<ChatTurn>()
        // Tool turns are never merged with prose: a `functionCall` part and the `functionResponse`
        // that answers it have to stay in their own turns or the model cannot read the result.
        turns.filter { it.text.isNotBlank() || it.isToolTurn }.forEach { turn ->
            val last = repaired.lastOrNull()
            if (!turn.isToolTurn && last != null && !last.isToolTurn && last.isUser == turn.isUser) {
                repaired[repaired.lastIndex] = ChatTurn(turn.role, last.text + "\n\n" + turn.text)
            } else {
                repaired.add(turn)
            }
        }
        while (repaired.isNotEmpty() && !repaired.first().isUser) repaired.removeAt(0)
        val contents = JSONArray()
        repaired.forEach { turn ->
            val parts = JSONArray()
            when {
                // The model's own function call, replayed back to it so it can see what it asked.
                turn.toolCalls.isNotEmpty() -> turn.toolCalls.forEach { call ->
                    val part = JSONObject().put(
                        "functionCall",
                        JSONObject()
                            .put("name", call.name)
                            .put("args", runCatching { JSONObject(call.argumentsJson) }
                                .getOrDefault(JSONObject())),
                    )
                    // Gemini 3.x signed the call when it made it and rejects the pair without the
                    // signature. It sits on the part, next to `functionCall`, not inside it.
                    call.signature?.takeIf { it.isNotBlank() }?.let { part.put("thoughtSignature", it) }
                    parts.put(part)
                }
                // The app's answer. Gemini has no `tool` role: results go back as a user turn.
                turn.toolResults.isNotEmpty() -> turn.toolResults.forEach { result ->
                    parts.put(
                        JSONObject().put(
                            "functionResponse",
                            JSONObject()
                                .put("name", result.name)
                                .put(
                                    "response",
                                    JSONObject().put("content", result.content),
                                ),
                        ),
                    )
                }
                else -> parts.put(JSONObject().put("text", turn.text))
            }
            // A functionResponse must come back as a *user* turn: Gemini has no tool role, and a
            // response filed under "model" is rejected as a call the model made to itself.
            val fedBack = turn.toolResults.isNotEmpty()
            contents.put(
                JSONObject()
                    .put("role", if (turn.isUser || fedBack) "user" else "model")
                    .put("parts", parts),
            )
        }
        val bare = model.removePrefix("models/")
        val body = JSONObject().put("contents", contents)
        if (system.isNotBlank()) {
            body.put(
                "systemInstruction",
                JSONObject().put("parts", JSONArray().put(JSONObject().put("text", system))),
            )
        }
        // Thinking-capable models spend the output budget on reasoning first; 2048 came back empty.
        // Gemini states the ceiling per model (outputTokenLimit) and defaults to 8192 when we do
        // not know it, so this is the model's own number rather than a constant of ours.
        body.put("generationConfig", JSONObject().put("maxOutputTokens", if (maxOutput > 0) maxOutput else 8_192))
        // Google's own search, run server-side: the model searches, reads and cites inside one
        // request. Free-tier keys may refuse the tool (429), which is why AiGrounding measures it
        // before any turn depends on it.
        // Tools first: `functionDeclarations` is how Gemini is told what this app can do for it.
        // Google's own search cannot be combined with declarations in one request, so a turn that
        // has tools does not also ask for grounding — the app's `web_search` covers it.
        if (tools.isNotEmpty()) {
            body.put(
                "tools",
                JSONArray().put(
                    JSONObject().put(
                        "functionDeclarations",
                        JSONArray().apply {
                            tools.forEach { tool ->
                                put(
                                    JSONObject()
                                        .put("name", tool.name)
                                        .put("description", tool.description)
                                        .put("parameters", runCatching { JSONObject(tool.parametersJson) }
                                            .getOrDefault(JSONObject().put("type", "object"))),
                                )
                            }
                        },
                    ),
                ),
            )
        } else if (grounded) {
            body.put("tools", JSONArray().put(JSONObject().put("google_search", JSONObject())))
        } else if (declaresOwnTools(bare)) {
            // Gemini 3.x will otherwise decide to run its own server-side research: the endpoint
            // hands back a `functionCall` part with no text, the app reads "the model sent
            // nothing", and the turn fails over to a provider with no tools at all. Measured
            // against the live API — with tools off, the same question answers normally.
            body.put(
                "toolConfig",
                JSONObject().put("functionCallingConfig", JSONObject().put("mode", "NONE")),
            )
        }
        return Request.Builder()
            .url("$base/models/$bare:streamGenerateContent?alt=sse")
            .header("x-goog-api-key", apiKey)
            .header("Content-Type", "application/json")
            .header("Accept", "text/event-stream")
            .header("User-Agent", USER_AGENT)
            .post(body.toString().toRequestBody(jsonMedia))
            .build()
    }

    /** Models that ship their own server-side tools; the rest predate them and reject the field. */
    private fun declaresOwnTools(bareModel: String): Boolean {
        val id = bareModel.lowercase()
        return id.startsWith("gemini-3") || id.startsWith("gemini-2.5") || id.contains("-latest")
    }

    override fun modelsRequest(spec: AiProviderSpec, base: String, apiKey: String): Request =
        Request.Builder()
            .url("$base/models?pageSize=1000")
            .get()
            .header("x-goog-api-key", apiKey)
            .header("Accept", "application/json")
            .header("User-Agent", USER_AGENT)
            .build()

    override fun parseChunk(payload: String): AiEvent? = runCatching {
        val obj = JSONObject(payload)
        obj.optJSONObject("error")?.let { error ->
            return AiEvent.Failure(AiFailure(
                AiFailure.Kind.UNKNOWN,
                error.optString("message").ifBlank { "Gemini error ${error.optInt("code")}" },
            ))
        }
        obj.optJSONArray("candidates")?.optJSONObject(0)
            ?.optJSONObject("content")
            ?.optJSONArray("parts")
            ?.let { parts ->
                val builder = StringBuilder()
                val thoughts = StringBuilder()
                for (i in 0 until parts.length()) {
                    val part = parts.optJSONObject(i) ?: continue
                    val text = (part.opt("text") as? String).orEmpty()
                    // Thinking models stream their reasoning as parts flagged thought=true. Those
                    // were once appended to the answer; now they are held apart and only shown when
                    // the model never gets as far as writing the reply.
                    if (part.optBoolean("thought", false)) {
                        thoughts.append(text)
                        continue
                    }
                    builder.append(text)
                }
                if (builder.isNotEmpty()) return AiEvent.Delta(builder.toString())
                if (thoughts.isNotEmpty()) return AiEvent.Thinking(thoughts.toString())
            }
        // No text this chunk. A candidate that ended on its own tool call, a safety block or a
        // recitation stop is not "nothing" — it is a specific reason, and saying it turns a
        // mysterious failover into something the reader can act on.
        val candidate = obj.optJSONArray("candidates")?.optJSONObject(0)
        val finish = candidate?.optString("finishReason").orEmpty()
        if (finish.isNotBlank() && finish != "STOP" && finish != "MAX_TOKENS") {
            return AiEvent.Failure(
                AiFailure(
                    AiFailure.Kind.MODEL,
                    when (finish) {
                        "SAFETY", "PROHIBITED_CONTENT", "BLOCKLIST", "SPII" ->
                            "Gemini refused this one on safety grounds ($finish). Try rephrasing it."
                        "RECITATION" ->
                            "Gemini stopped because the reply would have quoted the source word for word ($finish)."
                        else -> "Gemini stopped early ($finish)."
                    },
                ),
            )
        }
        // A `functionCall` part is the model asking this app to do something. Gemini sends the
        // whole call in one frame — name and arguments together — so the fragment is the call.
        val parts = candidate?.optJSONObject("content")?.optJSONArray("parts")
        if (parts != null) {
            for (i in 0 until parts.length()) {
                val part = parts.optJSONObject(i) ?: continue
                val call = part.optJSONObject("functionCall") ?: continue
                val name = call.optString("name")
                if (name.isBlank()) continue
                // The signature travels with the call or the next request is refused.
                val signature = part.optString("thoughtSignature").takeIf { it.isNotBlank() }
                return AiEvent.ToolCallDelta(
                    index = i,
                    id = (call.opt("id") as? String)?.takeIf { it.isNotBlank() },
                    name = name,
                    argumentsFragment = call.optJSONObject("args")?.toString() ?: "{}",
                    signature = signature,
                )
            }
        }
        obj.optJSONObject("promptFeedback")?.optString("blockReason")?.takeIf { it.isNotBlank() }
            ?.let { reason ->
                return AiEvent.Failure(
                    AiFailure(AiFailure.Kind.MODEL, "Gemini blocked the prompt itself ($reason)."),
                )
            }
        when (obj.optString("event_type")) {
            "step.delta" -> {
                val delta = obj.optJSONObject("delta") ?: return null
                if (delta.optString("type") != "text") return null
                delta.optString("text").takeIf { it.isNotEmpty() }?.let { AiEvent.Delta(it) }
            }
            else -> obj.optString("output_text").takeIf { it.isNotBlank() }?.let { AiEvent.Delta(it) }
        }
    }.getOrNull()

    override fun extractWholeBody(body: String): String = runCatching {
        val obj = JSONObject(body)
        val parts = obj.optJSONArray("candidates")?.optJSONObject(0)
            ?.optJSONObject("content")?.optJSONArray("parts")
        buildString {
            if (parts != null) {
                for (i in 0 until parts.length()) {
                    append(parts.optJSONObject(i)?.optString("text").orEmpty())
                }
            }
            if (isEmpty()) {
                val steps = obj.optJSONArray("steps")
                if (steps != null) {
                    for (i in 0 until steps.length()) {
                        val step = steps.optJSONObject(i) ?: continue
                        if (step.optString("type") != "model_output") continue
                        val content = step.optJSONArray("content") ?: continue
                        for (j in 0 until content.length()) {
                            append(content.optJSONObject(j)?.optString("text").orEmpty())
                        }
                    }
                }
            }
            if (isEmpty()) append(obj.optString("output_text"))
        }
    }.getOrDefault("")

    /**
     * Gemini publishes inputTokenLimit/outputTokenLimit/displayName per model and keeps image,
     * embedding and video models in the same list, marked by supportedGenerationMethods.
     */
    override fun parseModels(raw: String): List<AiModelInfo> {
        val out = mutableListOf<AiModelInfo>()
        runCatching {
            val models = JSONObject(raw).optJSONArray("models") ?: return emptyList<AiModelInfo>()
            for (i in 0 until models.length()) {
                val model = models.optJSONObject(i) ?: continue
                val methods = model.optJSONArray("supportedGenerationMethods")
                val canGenerate = methods == null ||
                    (0 until methods.length()).any { methods.optString(it) == "generateContent" }
                if (!canGenerate) continue
                val id = model.optString("name").removePrefix("models/").trim()
                if (id.isBlank()) continue
                out.add(
                    AiModelInfo(
                        id = id,
                        label = model.optString("displayName").trim(),
                        contextWindow = model.firstInt("inputTokenLimit"),
                        maxOutput = model.firstInt("outputTokenLimit"),
                    ),
                )
            }
        }
        return out
    }
}
