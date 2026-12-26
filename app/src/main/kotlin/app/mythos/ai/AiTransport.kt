package app.mythos.ai

import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/** One turn of the conversation. [role] is "user" or "assistant". */
data class ChatTurn(val role: String, val text: String) {
    val isUser: Boolean get() = role == "user"
}

sealed interface AiEvent {
    data class Delta(val text: String) : AiEvent
    data object Done : AiEvent
    data class Failure(val failure: AiFailure) : AiEvent
}

/** What went wrong, in the four shapes the UI actually reacts to. */
data class AiFailure(
    val kind: Kind,
    val message: String,
    val retryAfterSec: Long? = null,
) {
    enum class Kind { AUTH, QUOTA, MODEL, CONFIG, NETWORK, SERVER, UNKNOWN }
}

/**
 * Streams a chat completion from whichever provider the user configured.
 *
 * Runs on its own [OkHttpClient] derived from the app's shared client but with the cache removed
 * and both read/call timeouts disabled — the shared client's 60 s/65 s limits and 50 MB disk cache
 * would kill a stream mid-answer. Cancelling the collector cancels the socket.
 */
@Singleton
class AiTransport @Inject constructor(
    baseClient: OkHttpClient,
) {

    private val client: OkHttpClient = baseClient.newBuilder()
        .cache(null)
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .callTimeout(0, TimeUnit.MILLISECONDS)
        .build()

    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    fun stream(
        spec: AiProviderSpec,
        apiKey: String,
        model: String,
        baseUrlOverride: String,
        system: String,
        turns: List<ChatTurn>,
    ): Flow<AiEvent> = flow {
        if (apiKey.isBlank()) {
            emit(AiEvent.Failure(AiFailure(AiFailure.Kind.AUTH, "${spec.label}-এর key দেওয়া হয়নি।")))
            return@flow
        }
        val effectiveModel = model.ifBlank { spec.defaultModel }
        if (effectiveModel.isBlank()) {
            emit(AiEvent.Failure(AiFailure(AiFailure.Kind.CONFIG, "মডেলের নাম দেওয়া হয়নি।")))
            return@flow
        }
        val base = (if (spec.userSuppliedBaseUrl) baseUrlOverride else spec.baseUrl).trim().trimEnd('/')
        if (base.isBlank()) {
            emit(AiEvent.Failure(AiFailure(AiFailure.Kind.CONFIG, "Base URL দেওয়া হয়নি।")))
            return@flow
        }

        val request = when (spec.protocol) {
            AiProtocol.OPENAI -> openAiRequest(spec, base, apiKey, effectiveModel, system, turns)
            AiProtocol.GEMINI -> geminiRequest(spec, base, apiKey, effectiveModel, system, turns)
            AiProtocol.ANTHROPIC -> anthropicRequest(spec, base, apiKey, effectiveModel, system, turns)
        }

        val call = client.newCall(request)
        try {
            call.execute().use { response ->
                if (!response.isSuccessful) {
                    emit(AiEvent.Failure(mapHttpError(spec, response.code, response.body?.string(), response.header("Retry-After"))))
                    return@use
                }
                val body = response.body ?: run {
                    emit(AiEvent.Failure(AiFailure(AiFailure.Kind.SERVER, "খালি রেসপন্স এসেছে।")))
                    return@use
                }
                val contentType = response.header("Content-Type").orEmpty()
                if (!contentType.contains("event-stream", ignoreCase = true)) {
                    // A few gateways ignore `stream:true` and hand back one JSON body. Render it whole.
                    val whole = body.string()
                    val text = extractWholeBody(spec, whole)
                    if (text.isNotBlank()) emit(AiEvent.Delta(text))
                    emit(AiEvent.Done)
                    return@use
                }
                val source = body.source()
                while (!source.exhausted()) {
                    val line = source.readUtf8Line() ?: break
                    if (line.isBlank() || line.startsWith("event:") || line.startsWith(":")) continue
                    if (!line.startsWith("data:")) continue
                    val payload = line.removePrefix("data:").trim()
                    if (payload.isEmpty()) continue
                    if (payload == "[DONE]") {
                        emit(AiEvent.Done)
                        return@use
                    }
                    when (spec.protocol) {
                        AiProtocol.OPENAI -> parseOpenAiChunk(payload)?.let { emit(it) }
                        AiProtocol.GEMINI -> parseGeminiChunk(payload)?.let { emit(it) }
                        AiProtocol.ANTHROPIC -> parseAnthropicChunk(payload)?.let { emit(it) }
                    }
                    if (payload.contains("\"message_stop\"") || payload.contains("\"interaction.completed\"")) {
                        emit(AiEvent.Done)
                        return@use
                    }
                }
                emit(AiEvent.Done)
            }
        } catch (io: IOException) {
            emit(AiEvent.Failure(AiFailure(AiFailure.Kind.NETWORK, "নেটওয়ার্ক সমস্যা: ${io.message ?: "সংযোগ বিচ্ছিন্ন"}")))
        } finally {
            call.cancel()
        }
    }.flowOn(Dispatchers.IO)
        .catch { throwable ->
            emit(AiEvent.Failure(AiFailure(AiFailure.Kind.UNKNOWN, throwable.message ?: "অজানা সমস্যা")))
        }

    // --- request builders -----------------------------------------------------------------

    private fun openAiRequest(
        spec: AiProviderSpec,
        base: String,
        apiKey: String,
        model: String,
        system: String,
        turns: List<ChatTurn>,
    ): Request {
        val messages = JSONArray()
        if (system.isNotBlank()) messages.put(JSONObject().put("role", "system").put("content", system))
        turns.forEach { messages.put(JSONObject().put("role", it.role).put("content", it.text)) }
        val body = JSONObject()
            .put("model", model)
            .put("messages", messages)
            .put("stream", true)
            .put("temperature", 0.7)
        val builder = Request.Builder()
            .url("$base/chat/completions")
            .addHeader("Authorization", "Bearer $apiKey")
            .addHeader("Content-Type", "application/json")
            .post(body.toString().toRequestBody(jsonMedia))
        if (spec.id == AiProviders.OPENROUTER.id) {
            builder.addHeader("HTTP-Referer", "https://mythos.app")
            builder.addHeader("X-Title", "MYTHOS")
        }
        return builder.build()
    }

    private fun geminiRequest(
        spec: AiProviderSpec,
        base: String,
        apiKey: String,
        model: String,
        system: String,
        turns: List<ChatTurn>,
    ): Request {
        // Interactions is stateless for us: `store:false` keeps the conversation on the device and
        // means every turn has to be sent again, exactly as the API documents.
        val input = JSONArray()
        turns.forEach { turn ->
            input.put(
                JSONObject()
                    .put("type", if (turn.isUser) "user_input" else "model_output")
                    .put(
                        "content",
                        JSONArray().put(JSONObject().put("type", "text").put("text", turn.text)),
                    ),
            )
        }
        val body = JSONObject()
            .put("model", model)
            .put("input", input)
            .put("stream", true)
            .put("store", false)
        if (system.isNotBlank()) body.put("system_instruction", system)
        return Request.Builder()
            .url("$base/interactions")
            .addHeader("x-goog-api-key", apiKey)
            .addHeader("Content-Type", "application/json")
            .post(body.toString().toRequestBody(jsonMedia))
            .build()
    }

    private fun anthropicRequest(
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
            .put("max_tokens", 4096)
            .put("stream", true)
            .put("messages", messages)
        if (system.isNotBlank()) body.put("system", system)
        return Request.Builder()
            .url("$base/v1/messages")
            .addHeader("x-api-key", apiKey)
            .addHeader("anthropic-version", "2026-10-21")
            .addHeader("Content-Type", "application/json")
            .post(body.toString().toRequestBody(jsonMedia))
            .build()
    }

    // --- parsers --------------------------------------------------------------------------

    private fun parseOpenAiChunk(payload: String): AiEvent? = runCatching {
        val obj = JSONObject(payload)
        obj.optJSONObject("error")?.let {
            return AiEvent.Failure(AiFailure(AiFailure.Kind.UNKNOWN, it.optString("message")))
        }
        val choices = obj.optJSONArray("choices") ?: return null
        if (choices.length() == 0) return null // usage-only chunk
        val delta = choices.optJSONObject(0)?.optJSONObject("delta") ?: return null
        val text = delta.optString("content")
        if (text.isEmpty()) null else AiEvent.Delta(text)
    }.getOrNull()

    private fun parseGeminiChunk(payload: String): AiEvent? = runCatching {
        val obj = JSONObject(payload)
        when (obj.optString("event_type")) {
            "step.delta" -> {
                val delta = obj.optJSONObject("delta") ?: return null
                if (delta.optString("type") != "text") return null
                val text = delta.optString("text")
                if (text.isEmpty()) null else AiEvent.Delta(text)
            }
            "error" -> AiEvent.Failure(AiFailure(AiFailure.Kind.UNKNOWN, obj.optString("message")))
            else -> null
        }
    }.getOrNull() ?: runCatching {
        // Some responses arrive as a bare object without an SSE envelope.
        val obj = JSONObject(payload)
        obj.optString("output_text").takeIf { it.isNotBlank() }?.let { AiEvent.Delta(it) }
    }.getOrNull()

    private fun parseAnthropicChunk(payload: String): AiEvent? = runCatching {
        val obj = JSONObject(payload)
        when (obj.optString("type")) {
            "content_block_delta" -> {
                val delta = obj.optJSONObject("delta") ?: return null
                if (delta.optString("type") != "text_delta") return null
                val text = delta.optString("text")
                if (text.isEmpty()) null else AiEvent.Delta(text)
            }
            "error" -> AiEvent.Failure(
                AiFailure(AiFailure.Kind.UNKNOWN, obj.optJSONObject("error")?.optString("message").orEmpty()),
            )
            else -> null
        }
    }.getOrNull()

    private fun extractWholeBody(spec: AiProviderSpec, body: String): String = runCatching {
        val obj = JSONObject(body)
        when (spec.protocol) {
            AiProtocol.OPENAI -> obj.optJSONArray("choices")?.optJSONObject(0)
                ?.optJSONObject("message")?.optString("content").orEmpty()

            AiProtocol.GEMINI -> {
                val steps = obj.optJSONArray("steps")
                buildString {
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
                    if (isEmpty()) append(obj.optString("output_text"))
                }
            }

            AiProtocol.ANTHROPIC -> obj.optJSONArray("content")?.optJSONObject(0)?.optString("text").orEmpty()
        }
    }.getOrDefault("")

    // --- errors ---------------------------------------------------------------------------

    private fun mapHttpError(spec: AiProviderSpec, code: Int, body: String?, retryAfter: String?): AiFailure {
        val retry = retryAfter?.trim()?.toLongOrNull()
        val detail = extractMessage(body)
        return when (code) {
            401, 403 -> AiFailure(
                AiFailure.Kind.AUTH,
                buildString {
                    append("${spec.label}: key গ্রহণ করেনি (HTTP $code)। ")
                    append("কী-তে ঠিকমতো কপি হয়েছে কি না দেখো")
                    if (spec.protocol == AiProtocol.GEMINI) append("; Gemini key-তে 'Restrict to Gemini API only' দেওয়া আছে কি না দেখো")
                    append(". ")
                    if (detail.isNotBlank()) append(detail)
                },
            )
            429 -> AiFailure(
                AiFailure.Kind.QUOTA,
                buildString {
                    append("${spec.label}: আজকের ফ্রি কোটা শেষ বা অনেক দ্রুত রিকোয়েস্ট (HTTP 429)। ")
                    append(spec.freeNote)
                    if (detail.isNotBlank()) append(" · ").append(detail)
                },
                retry,
            )
            404 -> AiFailure(
                AiFailure.Kind.MODEL,
                "${spec.label}: '${detail.ifBlank { "এই" }}' মডেলটি নেই বা বন্ধ হয়ে গেছে (HTTP 404)। কনসোল থেকে নতুন মডেল ID বসাও।",
            )
            400, 413, 422 -> AiFailure(AiFailure.Kind.CONFIG, "${spec.label}: রিকোয়েস্ট গ্রহণ করেনি (HTTP $code)। $detail")
            500, 502, 503, 504 -> {
                // Cloudflare and Groq both return 410 for retired models.
                AiFailure(AiFailure.Kind.SERVER, "${spec.label}: সার্ভার এখন ব্যস্ত (HTTP $code)। কিছুক্ষণ পরে আবার চেষ্টা করো।")
            }
            410 -> AiFailure(AiFailure.Kind.MODEL, "${spec.label}: এই মডেলটি retire করা হয়েছে (HTTP 410)। নতুন মডেল ID বসাও।")
            else -> AiFailure(AiFailure.Kind.UNKNOWN, "${spec.label}: HTTP $code${if (detail.isNotBlank()) " · $detail" else ""}")
        }
    }

    private fun extractMessage(body: String?): String {
        if (body.isNullOrBlank()) return ""
        return runCatching {
            val obj = JSONObject(body)
            obj.optJSONObject("error")?.let { err ->
                return err.optString("message").ifBlank { err.optString("code") }
            }
            obj.optString("message").ifBlank { body.take(160) }
        }.getOrDefault(body.take(160))
    }

    /** Public so the Setup tab can run "test this key" without inventing a second code path. */
    suspend fun probe(spec: AiProviderSpec, apiKey: String, model: String, baseUrl: String): Result<String> {
        val reply = StringBuilder()
        var failure: AiFailure? = null
        stream(
            spec = spec,
            apiKey = apiKey,
            model = model,
            baseUrlOverride = baseUrl,
            system = "Reply with exactly: OK",
            turns = listOf(ChatTurn("user", "ping")),
        ).collect { event ->
            when (event) {
                is AiEvent.Delta -> reply.append(event.text)
                is AiEvent.Failure -> failure = event.failure
                AiEvent.Done -> Unit
            }
            if (reply.isNotEmpty()) return@collect
        }
        failure?.let { return Result.failure(IllegalStateException(it.message)) }
        return Result.success(reply.toString().trim().ifBlank { "OK" })
    }

    /** Kept for callers that need the raw base64 encoder without importing android.util. */
    internal fun encode(bytes: ByteArray): String = Base64.encodeToString(bytes, Base64.NO_WRAP)
}
