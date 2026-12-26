package app.mythos.ai

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import okhttp3.Dns
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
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
 * Deliberately **not** derived from the app's shared media client. That client installs a
 * DNS-over-HTTPS resolver with a 4 s bootstrap budget, TLS-recovery and error-unwrapping
 * interceptors, and a 65 s call timeout — all sensible for posters and streams, all of them able to
 * turn a plain `POST api.groq.com` into an unexplained "Network error". This transport therefore
 * builds its own plain client: system DNS, no cache, no interceptors, no call timeout, and a long
 * idle read timeout so a slow first token is not mistaken for a hang.
 */
@Singleton
class AiTransport @Inject constructor() {

    private companion object {
        const val USER_AGENT = "MYTHOS-Android/2.0.11"
        const val SNIPPET = 220

        /** Ids that are definitely not chat models, so they never clutter the picker. */
        val NON_CHAT_MARKERS = listOf(
            "whisper", "orpheus", "guard", "embed", "tts", "dall-e", "moderation",
            "rerank", "stable-diffusion", "flux", "aqa", "imagen", "veo",
        )
    }

    private val client: OkHttpClient = OkHttpClient.Builder()
        .cache(null)
        .dns(Dns.SYSTEM)
        .retryOnConnectionFailure(true)
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .callTimeout(0, TimeUnit.MILLISECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val shortClient: OkHttpClient = client.newBuilder()
        .readTimeout(45, TimeUnit.SECONDS)
        .callTimeout(60, TimeUnit.SECONDS)
        .build()

    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    private fun resolvedBase(spec: AiProviderSpec, override: String): String =
        (if (spec.userSuppliedBaseUrl) override else spec.baseUrl).trim().trimEnd('/')

    // --- chat -----------------------------------------------------------------------------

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

        AiLog.add("→ POST ${request.url.host}${request.url.encodedPath}  model=$effectiveModel")
        val startedAt = System.currentTimeMillis()
        val call = client.newCall(request)
        try {
            call.execute().use { response ->
                val elapsed = System.currentTimeMillis() - startedAt
                val contentType = response.header("Content-Type").orEmpty()
                AiLog.add("← ${response.code}  ${elapsed} ms  ${contentType.substringBefore(';')}")

                if (!response.isSuccessful) {
                    val raw = response.body?.string().orEmpty()
                    AiLog.add("   ${raw.replace('\n', ' ').take(SNIPPET)}")
                    emit(AiEvent.Failure(mapHttpError(spec, response.code, raw, response.header("Retry-After"))))
                    return@use
                }
                val body = response.body ?: run {
                    emit(AiEvent.Failure(AiFailure(AiFailure.Kind.SERVER, "The server returned an empty response.")))
                    return@use
                }
                if (!contentType.contains("event-stream", ignoreCase = true)) {
                    // Some gateways ignore `stream:true` and hand back one JSON object.
                    val whole = body.string()
                    AiLog.add("   non-stream body ${whole.length} chars")
                    val text = extractWholeBody(spec, whole)
                    if (text.isNotBlank()) {
                        emit(AiEvent.Delta(text))
                        emit(AiEvent.Done)
                    } else {
                        val detail = extractMessage(whole).ifBlank { whole.take(SNIPPET) }
                        AiLog.add("   unreadable: $detail")
                        emit(AiEvent.Failure(AiFailure(
                            AiFailure.Kind.SERVER,
                            "${spec.label}: the reply could not be read. $detail",
                        )))
                    }
                    return@use
                }

                val source = body.source()
                var sawDelta = false
                var chunks = 0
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
                    chunks++
                    val event = when (spec.protocol) {
                        AiProtocol.OPENAI -> parseOpenAiChunk(payload)
                        AiProtocol.GEMINI -> parseGeminiChunk(payload)
                        AiProtocol.ANTHROPIC -> parseAnthropicChunk(payload)
                    }
                    when (event) {
                        is AiEvent.Delta -> {
                            sawDelta = true
                            emit(event)
                        }
                        is AiEvent.Failure -> emit(event)
                        else -> Unit
                    }
                    if (payload.contains("\"message_stop\"") ||
                        payload.contains("\"interaction.completed\"") ||
                        payload.contains("\"finishReason\"")
                    ) {
                        emit(AiEvent.Done)
                        return@use
                    }
                }
                AiLog.add("   stream ended: $chunks chunks, deltas=$sawDelta")
                if (!sawDelta) {
                    emit(AiEvent.Failure(AiFailure(
                        AiFailure.Kind.SERVER,
                        "${spec.label}: connected, but the model sent no text. Try another model from the list.",
                    )))
                }
                emit(AiEvent.Done)
            }
        } catch (io: IOException) {
            AiLog.add("✕ ${io.javaClass.simpleName}: ${io.message}")
            emit(AiEvent.Failure(AiFailure(
                AiFailure.Kind.NETWORK,
                "${spec.label}: connection failed (${io.javaClass.simpleName}: ${io.message ?: "no route"}). " +
                    "If this repeats on mobile data, try Wi-Fi.",
            )))
        } finally {
            call.cancel()
        }
    }.flowOn(Dispatchers.IO)
        .catch { throwable ->
            AiLog.add("✕ ${throwable.javaClass.simpleName}: ${throwable.message}")
            emit(AiEvent.Failure(AiFailure(AiFailure.Kind.UNKNOWN, throwable.message ?: "Unknown error")))
        }

    // --- model discovery ------------------------------------------------------------------

    /**
     * Asks the provider what this key can actually call, using the provider's own list endpoint, so
     * the picker can never go stale the way a hard-coded table does.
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
                AiProtocol.GEMINI -> "$base/models?pageSize=1000"
                AiProtocol.ANTHROPIC -> "$base/v1/models?limit=1000"
                AiProtocol.OPENAI -> "$base${spec.modelsPath}"
            }
            val builder = Request.Builder()
                .url(url)
                .get()
                .header("User-Agent", USER_AGENT)
                .header("Accept", "application/json")
            when (spec.protocol) {
                AiProtocol.GEMINI -> builder.header("x-goog-api-key", apiKey)
                AiProtocol.ANTHROPIC -> {
                    builder.header("x-api-key", apiKey)
                    builder.header("anthropic-version", ANTHROPIC_VERSION)
                }
                AiProtocol.OPENAI -> builder.header("Authorization", "Bearer $apiKey")
            }
            if (spec.id == AiProviders.OPENROUTER.id) {
                builder.header("HTTP-Referer", "https://mythos.app")
                builder.header("X-Title", "MYTHOS")
            }

            AiLog.add("→ GET ${url.substringAfter("://")}")
            val startedAt = System.currentTimeMillis()
            shortClient.newCall(builder.build()).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                AiLog.add("← ${response.code}  ${System.currentTimeMillis() - startedAt} ms  ${raw.length} chars")
                if (!response.isSuccessful) {
                    AiLog.add("   ${raw.replace('\n', ' ').take(SNIPPET)}")
                    throw IllegalStateException(
                        "${spec.label}: could not load the model list (HTTP ${response.code}). " +
                            describeBody(raw),
                    )
                }
                val ids = parseModelIds(spec, raw)
                AiLog.add("   ${ids.size} chat models parsed")
                if (ids.isEmpty()) {
                    throw IllegalStateException(
                        "${spec.label}: the key works, but returned no chat models. " +
                            "Raw reply: ${raw.replace('\n', ' ').take(SNIPPET)}",
                    )
                }
                ids
            }
        }
    }

    private fun parseModelIds(spec: AiProviderSpec, raw: String): List<String> {
        val ids = mutableListOf<String>()
        runCatching {
            if (raw.trimStart().startsWith("[")) {
                val array = JSONArray(raw)
                for (i in 0 until array.length()) {
                    array.optJSONObject(i)?.optString("id")
                        ?.takeIf { it.isNotBlank() }?.let(ids::add)
                }
            } else {
                val root = JSONObject(raw)
                if (spec.protocol == AiProtocol.GEMINI) {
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
                } else {
                    val data = root.optJSONArray("data") ?: root.optJSONArray("models") ?: JSONArray()
                    for (i in 0 until data.length()) {
                        val item = data.optJSONObject(i) ?: continue
                        val name = item.optString("id").ifBlank { item.optString("name") }
                            .removePrefix("models/")
                        if (name.isNotBlank()) ids.add(name)
                    }
                }
            }
        }
        return ids
            .distinct()
            .filterNot { id -> NON_CHAT_MARKERS.any { id.lowercase().contains(it) } }
            .let { list ->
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
        // No temperature: several reasoning models reject any value other than their default.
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
        if (spec.id == AiProviders.OPENROUTER.id) {
            builder.header("HTTP-Referer", "https://mythos.app")
            builder.header("X-Title", "MYTHOS")
        }
        return builder.build()
    }

    /**
     * Uses the standard `streamGenerateContent?alt=sse` route rather than the newer
     * `/interactions` surface, because it is the one every Gemini key is enabled for today. The
     * parser below still understands both shapes.
     */
    private fun geminiRequest(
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

    // --- parsers --------------------------------------------------------------------------

    private fun parseOpenAiChunk(payload: String): AiEvent? = runCatching {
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

    /** Understands the classic `candidates[].content.parts[].text` shape and the newer step shape. */
    private fun parseGeminiChunk(payload: String): AiEvent? = runCatching {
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

    private fun parseAnthropicChunk(payload: String): AiEvent? = runCatching {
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

    private fun extractWholeBody(spec: AiProviderSpec, body: String): String = runCatching {
        val obj = JSONObject(body)
        when (spec.protocol) {
            AiProtocol.OPENAI -> obj.optJSONArray("choices")?.optJSONObject(0)
                ?.optJSONObject("message")?.optString("content").orEmpty()

            AiProtocol.ANTHROPIC -> obj.optJSONArray("content")?.optJSONObject(0)?.optString("text").orEmpty()

            AiProtocol.GEMINI -> {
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
            }
        }
    }.getOrDefault("")

    // --- errors ---------------------------------------------------------------------------

    private fun describeBody(raw: String): String {
        if (raw.isBlank()) return "No message from the server."
        val lower = raw.lowercase()
        if (lower.contains("<html") || lower.contains("cloudflare")) {
            return "The provider's CDN blocked the request (not a key problem). Try another network."
        }
        val message = extractMessage(raw)
        return message.ifBlank { raw.replace('\n', ' ').take(SNIPPET) }
    }

    private fun mapHttpError(spec: AiProviderSpec, code: Int, raw: String, retryAfter: String?): AiFailure {
        val retry = retryAfter?.trim()?.toLongOrNull()
        val detail = describeBody(raw)
        return when (code) {
            400, 413, 422 -> {
                val modelish = detail.lowercase().let {
                    it.contains("model") && (it.contains("not") || it.contains("invalid") || it.contains("decommission"))
                }
                AiFailure(
                    if (modelish) AiFailure.Kind.MODEL else AiFailure.Kind.CONFIG,
                    if (modelish) {
                        "${spec.label}: this model cannot be used right now. $detail"
                    } else {
                        "${spec.label}: the request was rejected (HTTP $code). $detail"
                    },
                )
            }
            401, 403 -> AiFailure(
                AiFailure.Kind.AUTH,
                buildString {
                    append("${spec.label}: the API key was rejected (HTTP $code). ")
                    if (spec.protocol == AiProtocol.GEMINI) {
                        append("Check the key is enabled for the Gemini API and not restricted to another service. ")
                    }
                    append(detail)
                },
            )
            404 -> AiFailure(
                AiFailure.Kind.MODEL,
                "${spec.label}: that model is not available on this key (HTTP 404). $detail",
            )
            410 -> AiFailure(
                AiFailure.Kind.MODEL,
                "${spec.label}: that model has been retired (HTTP 410). Pick another from the list.",
            )
            429 -> AiFailure(
                AiFailure.Kind.QUOTA,
                "${spec.label}: rate limited or out of free quota (HTTP 429). ${spec.freeNote} · $detail",
                retry,
            )
            500, 502, 503, 504 -> AiFailure(
                AiFailure.Kind.SERVER,
                "${spec.label}: the provider is having trouble (HTTP $code). Try again shortly.",
            )
            else -> AiFailure(
                AiFailure.Kind.UNKNOWN,
                "${spec.label}: HTTP $code · $detail",
            )
        }
    }

    private fun extractMessage(body: String?): String {
        if (body.isNullOrBlank()) return ""
        return runCatching {
            val obj = JSONObject(body)
            obj.optJSONObject("error")?.let { error ->
                return error.optString("message").ifBlank { error.optString("code") }
            }
            obj.optString("message").ifBlank { "" }
        }.getOrDefault("")
    }

    /** Proves the key, model and base URL work together — the "Test" button and the diagnostics run. */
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
        val problem = failure
        if (problem != null && reply.isBlank()) return Result.failure(IllegalStateException(problem.message))
        if (reply.isBlank()) {
            return Result.failure(IllegalStateException("Connected, but the model replied with nothing."))
        }
        return Result.success(reply.toString().trim())
    }

    /** Cheap reachability probe used by Diagnostics: does the host answer at all, and how fast? */
    suspend fun reachable(host: String): String = withContext(Dispatchers.IO) {
        runCatching {
            val startedAt = System.currentTimeMillis()
            val response: Response = shortClient.newCall(
                Request.Builder().url("https://$host/").head().header("User-Agent", USER_AGENT).build(),
            ).execute()
            response.use {
                val ms = System.currentTimeMillis() - startedAt
                "ok  $host  HTTP ${it.code}  $ms ms"
            }
        }.getOrElse { error ->
            "fail  $host  ${error.javaClass.simpleName}: ${error.message}"
        }
    }
}

internal const val ANTHROPIC_VERSION = "2026-10-21"
