package app.mythos.ai

import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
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

/** What went wrong, in the shapes the UI actually reacts to. */
data class AiFailure(
    val kind: Kind,
    val message: String,
    val retryAfterSec: Long? = null,
) {
    enum class Kind { AUTH, QUOTA, MODEL, CONFIG, NETWORK, SERVER, UNKNOWN }
}

/**
 * Talks to whichever provider the user configured.
 *
 * Runs on its own [OkHttpClient] derived from the app's shared client, with the cache removed and
 * both read/call timeouts disabled — the shared client's 60 s/65 s limits and 50 MB disk cache
 * would end a stream mid-answer. Cancelling the collector cancels the socket.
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

    private fun resolvedBase(spec: AiProviderSpec, override: String): String =
        (if (spec.userSuppliedBaseUrl) override else spec.baseUrl).trim().trimEnd('/')

    // --- chat streaming -------------------------------------------------------------------

    fun stream(
        spec: AiProviderSpec,
        apiKey: String,
        model: String,
        baseUrlOverride: String,
        system: String,
        turns: List<ChatTurn>,
    ): Flow<AiEvent> = flow {
        if (apiKey.isBlank()) {
            emit(AiEvent.Failure(AiFailure(AiFailure.Kind.AUTH, "${spec.label}: no API key set.")))
            return@flow
        }
        val effectiveModel = model.ifBlank { spec.defaultModel }
        if (effectiveModel.isBlank()) {
            emit(AiEvent.Failure(AiFailure(AiFailure.Kind.CONFIG, "No model selected.")))
            return@flow
        }
        val base = resolvedBase(spec, baseUrlOverride)
        if (base.isBlank()) {
            emit(AiEvent.Failure(AiFailure(AiFailure.Kind.CONFIG, "No base URL set.")))
            return@flow
        }

        val request = when (spec.protocol) {
            AiProtocol.OPENAI -> openAiRequest(spec, base, apiKey, effectiveModel, system, turns)
            AiProtocol.GEMINI -> geminiRequest(base, apiKey, effectiveModel, system, turns)
            AiProtocol.ANTHROPIC -> anthropicRequest(base, apiKey, effectiveModel, system, turns)
        }

        val call = client.newCall(request)
        try {
            call.execute().use { response ->
                if (!response.isSuccessful) {
                    emit(AiEvent.Failure(mapHttpError(spec, response.code, response.body?.string(), response.header("Retry-After"))))
                    return@use
                }
                val body = response.body ?: run {
                    emit(AiEvent.Failure(AiFailure(AiFailure.Kind.SERVER, "The server returned an empty response.")))
                    return@use
                }
                val contentType = response.header("Content-Type").orEmpty()
                if (!contentType.contains("event-stream", ignoreCase = true)) {
                    // Some gateways ignore `stream:true` and return a single JSON body.
                    val whole = body.string()
                    val text = extractWholeBody(spec, whole)
                    if (text.isNotBlank()) emit(AiEvent.Delta(text)) else emit(AiEvent.Failure(
                        AiFailure(AiFailure.Kind.SERVER, "${spec.label}: could not read the reply. ${extractMessage(whole)}"),
                    ))
                    emit(AiEvent.Done)
                    return@use
                }
                val source = body.source()
                var sawAnything = false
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
                    val event = when (spec.protocol) {
                        AiProtocol.OPENAI -> parseOpenAiChunk(payload)
                        AiProtocol.GEMINI -> parseGeminiChunk(payload)
                        AiProtocol.ANTHROPIC -> parseAnthropicChunk(payload)
                    }
                    if (event != null) {
                        sawAnything = sawAnything || event is AiEvent.Delta
                        emit(event)
                    }
                    if (payload.contains("\"message_stop\"") || payload.contains("\"interaction.completed\"")) {
                        emit(AiEvent.Done)
                        return@use
                    }
                }
                if (!sawAnything) {
                    emit(AiEvent.Failure(AiFailure(AiFailure.Kind.SERVER, "${spec.label}: no reply arrived. Try a different model.")))
                }
                emit(AiEvent.Done)
            }
        } catch (io: IOException) {
            emit(AiEvent.Failure(AiFailure(AiFailure.Kind.NETWORK, "Network error: ${io.message ?: "connection lost"}")))
        } finally {
            call.cancel()
        }
    }.flowOn(Dispatchers.IO)
        .catch { throwable ->
            emit(AiEvent.Failure(AiFailure(AiFailure.Kind.UNKNOWN, throwable.message ?: "Unknown error")))
        }

    // --- model discovery ------------------------------------------------------------------

    /**
     * Asks the provider what this key can actually call. The list is the provider's own answer, so
     * it never goes stale the way a hard-coded table does — this is why the model field fills itself
     * in the moment a key is saved.
     */
    suspend fun listModels(
        spec: AiProviderSpec,
        apiKey: String,
        baseUrlOverride: String,
    ): Result<List<String>> = withContext(Dispatchers.IO) {
        runCatching {
            if (apiKey.isBlank()) throw IllegalStateException("No API key set.")
            val base = resolvedBase(spec, baseUrlOverride)
            if (base.isBlank()) throw IllegalStateException("No base URL set.")

            val url = when (spec.protocol) {
                AiProtocol.GEMINI -> "$base/models"
                AiProtocol.ANTHROPIC -> "$base/v1/models?limit=1000"
                AiProtocol.OPENAI -> "$base${spec.modelsPath}"
            }
            val builder = Request.Builder().url(url).get()
            when (spec.protocol) {
                AiProtocol.GEMINI -> builder.addHeader("x-goog-api-key", apiKey)
                AiProtocol.ANTHROPIC -> {
                    builder.addHeader("x-api-key", apiKey)
                    builder.addHeader("anthropic-version", "2026-10-21")
                }
                AiProtocol.OPENAI -> builder.addHeader("Authorization", "Bearer $apiKey")
            }
            if (spec.id == AiProviders.OPENROUTER.id) builder.addHeader("X-Title", "MYTHOS")

            val shortClient = client.newBuilder().readTimeout(30, TimeUnit.SECONDS).build()
            shortClient.newCall(builder.build()).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    throw IllegalStateException(
                        "${spec.label}: could not load the model list (HTTP ${response.code}). ${extractMessage(raw)}",
                    )
                }
                val ids = parseModelIds(spec, raw)
                if (ids.isEmpty()) {
                    throw IllegalStateException("${spec.label}: this key has no chat models.")
                }
                ids
            }
        }
    }

    private fun parseModelIds(spec: AiProviderSpec, raw: String): List<String> {
        val ids = mutableListOf<String>()
        runCatching {
            when {
                raw.trimStart().startsWith("[") -> {
                    val array = JSONArray(raw)
                    for (i in 0 until array.length()) {
                        array.optJSONObject(i)?.optString("id")?.takeIf { it.isNotBlank() }?.let(ids::add)
                    }
                }
                else -> {
                    val root = JSONObject(raw)
                    when (spec.protocol) {
                        AiProtocol.GEMINI -> {
                            val models = root.optJSONArray("models") ?: JSONArray()
                            for (i in 0 until models.length()) {
                                val model = models.optJSONObject(i) ?: continue
                                val methods = model.optJSONArray("supportedGenerationMethods")
                                val canGenerate = methods == null || (0 until methods.length())
                                    .any { methods.optString(it) == "generateContent" }
                                if (!canGenerate) continue
                                val name = model.optString("name").removePrefix("models/")
                                if (name.isNotBlank()) ids.add(name)
                            }
                        }
                        else -> {
                            val data = root.optJSONArray("data") ?: root.optJSONArray("models") ?: JSONArray()
                            for (i in 0 until data.length()) {
                                val item = data.optJSONObject(i) ?: continue
                                val name = item.optString("id").ifBlank { item.optString("name") }
                                if (name.isNotBlank()) ids.add(name)
                            }
                        }
                    }
                }
            }
        }
        return ids
            .distinct()
            .filterNot { id ->
                val lower = id.lowercase()
                NON_CHAT_MARKERS.any { lower.contains(it) }
            }
            .let { list ->
                // Put whatever family the provider defaults to first, keep the rest alphabetical.
                val preferred = spec.defaultModel.substringBeforeLast('-').ifBlank { spec.defaultModel }
                list.sortedWith(
                    compareByDescending<String> { preferred.isNotBlank() && it.startsWith(preferred, ignoreCase = true) }
                        .thenBy { it.lowercase() },
                )
            }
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
        base: String,
        apiKey: String,
        model: String,
        system: String,
        turns: List<ChatTurn>,
    ): Request {
        // `store:false` keeps the conversation on the device, which means every turn is re-sent.
        val input = JSONArray()
        turns.forEach { turn ->
            input.put(
                JSONObject()
                    .put("type", if (turn.isUser) "user_input" else "model_output")
                    .put("content", JSONArray().put(JSONObject().put("type", "text").put("text", turn.text))),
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
                    append("${spec.label}: the API key was rejected (HTTP $code). Check that it was copied completely")
                    if (spec.protocol == AiProtocol.GEMINI) {
                        append("; for Gemini, check the key is restricted to the Gemini API")
                    }
                    append(".")
                    if (detail.isNotBlank()) append(" ").append(detail)
                },
            )
            429 -> AiFailure(
                AiFailure.Kind.QUOTA,
                buildString {
                    append("${spec.label}: free quota reached, or requests are too fast (HTTP 429). ")
                    append(spec.freeNote)
                    if (detail.isNotBlank()) append(" · ").append(detail)
                },
                retry,
            )
            404 -> AiFailure(
                AiFailure.Kind.MODEL,
                "${spec.label}: that model doesn't exist or has been retired (HTTP 404). Pick another from the model list.",
            )
            410 -> AiFailure(
                AiFailure.Kind.MODEL,
                "${spec.label}: that model has been retired (HTTP 410). Pick another from the model list.",
            )
            400, 413, 422 -> AiFailure(
                AiFailure.Kind.CONFIG,
                "${spec.label}: the request was rejected (HTTP $code). $detail",
            )
            500, 502, 503, 504 -> AiFailure(
                AiFailure.Kind.SERVER,
                "${spec.label}: the server is busy (HTTP $code). Try again in a moment.",
            )
            else -> AiFailure(
                AiFailure.Kind.UNKNOWN,
                "${spec.label}: HTTP $code${if (detail.isNotBlank()) " · $detail" else ""}",
            )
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

    /** Used by the Setup tab's "Test" button: proves the key, model and base URL work together. */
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
        }
        failure?.let { return Result.failure(IllegalStateException(it.message)) }
        if (reply.isBlank()) return Result.failure(IllegalStateException("No reply — this model may not support chat."))
        return Result.success(reply.toString().trim())
    }

    internal fun encode(bytes: ByteArray): String = Base64.encodeToString(bytes, Base64.NO_WRAP)

    private companion object {
        /** Ids that are definitely not chat models, so they never clutter the picker. */
        val NON_CHAT_MARKERS = listOf(
            "whisper", "orpheus", "guard", "embed", "tts", "dall-e", "moderation",
            "rerank", "stable-diffusion", "flux", "aqa", "imagen", "veo",
        )
    }
}
