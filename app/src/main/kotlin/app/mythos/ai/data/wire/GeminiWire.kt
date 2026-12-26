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
    ): Request {
        val contents = JSONArray()
        turns.forEach { turn ->
            contents.put(
                JSONObject()
                    .put("role", if (turn.isUser) "user" else "model")
                    .put("parts", JSONArray().put(JSONObject().put("text", turn.text))),
            )
        }
        val body = JSONObject().put("contents", contents)
        if (system.isNotBlank()) {
            body.put(
                "systemInstruction",
                JSONObject().put("parts", JSONArray().put(JSONObject().put("text", system))),
            )
        }
        body.put(
            "generationConfig",
            JSONObject().put("maxOutputTokens", 2048).put("temperature", 0.7),
        )
        val bare = model.removePrefix("models/")
        return Request.Builder()
            .url("$base/models/$bare:streamGenerateContent?alt=sse")
            .header("x-goog-api-key", apiKey)
            .header("Content-Type", "application/json")
            .header("Accept", "text/event-stream")
            .header("User-Agent", USER_AGENT)
            .post(body.toString().toRequestBody(jsonMedia))
            .build()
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
                for (i in 0 until parts.length()) {
                    builder.append(parts.optJSONObject(i)?.optString("text").orEmpty())
                }
                if (builder.isNotEmpty()) return AiEvent.Delta(builder.toString())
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

    override fun parseModels(raw: String): List<String> {
        val ids = mutableListOf<String>()
        runCatching {
            val root = JSONObject(raw)
            val models = root.optJSONArray("models") ?: return emptyList<String>()
            for (i in 0 until models.length()) {
                val model = models.optJSONObject(i) ?: continue
                val methods = model.optJSONArray("supportedGenerationMethods")
                val canGenerate = methods == null ||
                    (0 until methods.length()).any { methods.optString(it) == "generateContent" }
                if (!canGenerate) continue
                val name = model.optString("name").removePrefix("models/")
                if (name.isNotBlank()) ids.add(name)
            }
        }
        return ids
    }
}
