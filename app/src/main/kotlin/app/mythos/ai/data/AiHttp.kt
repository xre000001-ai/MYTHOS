package app.mythos.ai.data

import android.content.Context
import android.util.Base64
import app.mythos.ai.AiLog
import app.mythos.ai.data.wire.AiWire
import app.mythos.ai.data.wire.AiWires
import app.mythos.ai.data.wire.parseDurationSeconds
import app.mythos.ai.data.wire.USER_AGENT
import app.mythos.ai.domain.AiEvent
import app.mythos.ai.domain.AiModelInfo
import app.mythos.ai.domain.AiProtocol
import app.mythos.ai.domain.AiFailure
import app.mythos.ai.domain.AiProviderSpec
import app.mythos.ai.domain.AiProviders
import app.mythos.ai.domain.AiRateLimit
import app.mythos.ai.domain.AiToolSpec
import app.mythos.ai.domain.ChatTurn
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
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
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The single HTTP door to every provider.
 *
 * Deliberately **not** derived from the app's shared media client. That client installs a
 * DNS-over-HTTPS resolver with a 4 s bootstrap budget, TLS-recovery and error-unwrapping
 * interceptors and a 65 s call timeout — all sensible for posters and streams, all of them able to
 * turn a plain `POST api.groq.com` into an unexplained "network error". This client is plain: system
 * DNS, no cache, no interceptors, a long idle read timeout and no call timeout, so a slow first
 * token is never mistaken for a hang.
 */
@Singleton
class AiHttp @Inject constructor(
    @param:ApplicationContext private val context: Context,
) {

    private companion object {
        const val SNIPPET = 200
        const val MODEL_LIST_TIMEOUT_S = 45L
        /** Pictures kept on disk before the oldest are deleted. */
        const val GENERATED_IMAGES_KEPT = 60
    }

    /**
     * Last quota snapshot seen on any response. Chat turns deliver theirs through [AiEvent.Limits];
     * this exists so a one-shot call (the Test button) can report it as well.
     */
    @Volatile
    var lastRateLimit: AiRateLimit? = null
        private set

    private val streamClient: OkHttpClient = OkHttpClient.Builder()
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

    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    /**
     * Image models are not streams: the request returns one JSON body once the picture has been
     * rendered, which can take a minute on a busy tier. The streaming client's 120 s idle read
     * timeout is the wrong shape for that, so this one waits longer and has no call timeout.
     */
    private val imageClient: OkHttpClient = OkHttpClient.Builder()
        .cache(null)
        .dns(Dns.SYSTEM)
        .retryOnConnectionFailure(true)
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(180, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .callTimeout(0, TimeUnit.MILLISECONDS)
        .build()

    private val blockingClient: OkHttpClient = streamClient.newBuilder()
        .readTimeout(MODEL_LIST_TIMEOUT_S, TimeUnit.SECONDS)
        .callTimeout(MODEL_LIST_TIMEOUT_S + 15, TimeUnit.SECONDS)
        .build()

    /** Pulls the provider's own model list. [AiModelCatalog] adds the caching on top. */
    suspend fun fetchModels(
        spec: AiProviderSpec,
        apiKey: String,
        baseUrl: String,
    ): Result<List<AiModelInfo>> = withContext(Dispatchers.IO) {
        runCatching {
            if (apiKey.isBlank()) throw IllegalStateException("No API key set.")
            if (baseUrl.isBlank()) throw IllegalStateException("No base URL set.")
            val wire: AiWire = AiWires.of(spec.protocol)
            val request = wire.modelsRequest(spec, baseUrl, apiKey)
            AiLog.add("→ GET ${request.url.host}${request.url.encodedPath}")
            val startedAt = System.currentTimeMillis()
            blockingClient.newCall(request).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                AiLog.add("← ${response.code}  ${System.currentTimeMillis() - startedAt} ms  ${raw.length} chars")
                if (!response.isSuccessful) {
                    AiLog.add("   ${raw.replace('\n', ' ').take(SNIPPET)}")
                    throw IllegalStateException(
                        "${spec.label}: model list rejected (HTTP ${response.code}). ${describeBody(raw)}",
                    )
                }
                val infos = wire.parseModels(raw).distinctBy { it.id }
                AiLog.add("   ${infos.size} models parsed")
                if (infos.isEmpty()) {
                    throw IllegalStateException(
                        "${spec.label}: the key works but no models came back. " +
                            "Raw reply: ${raw.replace('\n', ' ').take(SNIPPET)}",
                    )
                }
                infos
            }
        }
    }

    /**
     * Streams one answer attempt. Emits deltas as they arrive and exactly one terminal event:
     * either [AiEvent.Done] when text was produced, or [AiEvent.Failure] with a classified error.
     */
    fun stream(
        spec: AiProviderSpec,
        apiKey: String,
        model: String,
        baseUrl: String,
        system: String,
        turns: List<ChatTurn>,
        maxOutput: Int = 0,
        /** Let the provider run its own web search for this turn, when its API has one. */
        grounded: Boolean = false,
        /** Tools the model may call this turn. Empty keeps the request a plain completion. */
        tools: List<AiToolSpec> = emptyList(),
    ): Flow<AiEvent> = flow {
        if (apiKey.isBlank()) {
            emit(AiEvent.Failure(AiFailure(AiFailure.Kind.AUTH, "${spec.label}: no API key set.")))
            return@flow
        }
        if (model.isBlank()) {
            emit(AiEvent.Failure(AiFailure(AiFailure.Kind.CONFIG, "${spec.label}: no model selected.")))
            return@flow
        }
        if (baseUrl.isBlank()) {
            emit(AiEvent.Failure(AiFailure(AiFailure.Kind.CONFIG, "${spec.label}: no base URL set.")))
            return@flow
        }

        val wire = AiWires.of(spec.protocol)
        val request = wire.chatRequest(spec, baseUrl, apiKey, model, system, turns, maxOutput, grounded, tools)
        AiLog.add("→ POST ${request.url.host}${request.url.encodedPath}  $model")
        val startedAt = System.currentTimeMillis()
        val call = streamClient.newCall(request)

        // Stop, a 12 s search ceiling, leaving the screen — all of them cancel this coroutine while
        // `execute()` is blocked on the socket. Without this hook the socket stays open until the
        // provider finishes writing, which it bills for: the answer keeps being generated for a
        // reader who has already walked away. Cancelling the call closes the connection, and the
        // provider stops generating.
        val cancelOnExit = currentCoroutineContext()[Job]?.invokeOnCompletion { call.cancel() }

        try {
            call.execute().use { response ->
                val contentType = response.header("Content-Type").orEmpty()
                AiLog.add(
                    "← ${response.code}  ${System.currentTimeMillis() - startedAt} ms  " +
                        contentType.substringBefore(';'),
                )

                // The provider's own quota accounting travels in the headers, on refusals too — a
                // 429 is exactly when "0 of 100 left, resets in 14m" is worth showing.
                rateLimitFrom(spec, response.headers)?.let { limit ->
                    lastRateLimit = limit
                    AiLog.add("   quota: ${limit.summary()}")
                    emit(AiEvent.Limits(limit))
                }

                if (!response.isSuccessful) {
                    val raw = response.body?.string().orEmpty()
                    AiLog.add("   ${raw.replace('\n', ' ').take(SNIPPET)}")
                    emit(AiEvent.Failure(mapHttpError(spec, response.code, raw, response.header("Retry-After"))))
                    return@use
                }

                val body = response.body
                if (body == null) {
                    emit(AiEvent.Failure(AiFailure(AiFailure.Kind.SERVER, "${spec.label}: empty response body.")))
                    return@use
                }

                if (!contentType.contains("event-stream", ignoreCase = true)) {
                    val whole = body.string()
                    AiLog.add("   non-stream body ${whole.length} chars")
                    val wholeJson = runCatching { org.json.JSONObject(whole) }.getOrNull()
                    val reportedName = wholeJson?.optString("model").orEmpty()
                        .ifBlank { wholeJson?.optString("modelVersion").orEmpty() }
                    if (reportedName.isNotBlank()) {
                        val fingerprint = wholeJson?.optString("system_fingerprint")
                            ?.takeIf { it.isNotBlank() }
                        AiLog.add(
                            "   routed: model=$reportedName" +
                                (fingerprint?.let { " · fingerprint=$it" } ?: ""),
                        )
                        emit(AiEvent.Reported(spec.id, reportedName, fingerprint))
                    }
                    if (whole.contains("\"executed_tools\"")) {
                        AiLog.add("   provider ran its own web search for this turn")
                    }
                    val text = wire.extractWholeBody(whole)
                    if (text.isNotBlank()) {
                        emit(AiEvent.Delta(text))
                        emit(AiEvent.Done)
                    } else {
                        val detail = extractMessage(whole).ifBlank { whole.take(SNIPPET) }
                        AiLog.add("   unreadable: $detail")
                        emit(AiEvent.Failure(
                            AiFailure(AiFailure.Kind.SERVER, "${spec.label}: reply could not be read. $detail"),
                        ))
                    }
                    return@use
                }

                val source = body.source()
                var produced = false
                // What the provider calls the model it is running, taken from the wire itself.
                var reported: String? = null
                var chunks = 0
                var midFailure: AiFailure? = null
                // A round that only asked for a tool produced no text, and that is not a failure.
                var toolCalled = false
                // Reasoning models stream their thinking in a separate field. It is held here and
                // shown only if no answer text ever arrives.
                val thinking = StringBuilder()
                // The provider searched on its own (Groq's built-in browser tool and friends).
                var providerSearched = false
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
                    if (reported == null && payload.contains("\"model\"")) {
                        val frame = runCatching { org.json.JSONObject(payload) }.getOrNull()
                        // Gemini's stream calls it modelVersion; OpenAI-shaped providers call it
                        // model. Without the fallback, attribution simply never fired on Gemini.
                        val name = frame?.optString("model").orEmpty()
                            .ifBlank { frame?.optString("modelVersion").orEmpty() }
                        if (name.isNotBlank()) {
                            val fingerprint = frame?.optString("system_fingerprint")?.takeIf { it.isNotBlank() }
                            reported = name
                            // Not decoration: the model's own claim about its version is fiction,
                            // so the proof that the right deployment answered is what the provider
                            // puts on the wire — its model id and its build fingerprint, next to
                            // the per-model quota bucket in the headers.
                            AiLog.add(
                                "   routed: model=$name" +
                                    (fingerprint?.let { " · fingerprint=$it" } ?: ""),
                            )
                            emit(AiEvent.Reported(spec.id, name, fingerprint))
                        }
                    }
                    when (val event = wire.parseChunk(payload)) {
                        is AiEvent.Delta -> {
                            produced = true
                            emit(event)
                        }
                        // The model asked this app to run a tool. The engine assembles the
                        // fragments and decides what to do; the stream just passes them on.
                        is AiEvent.ToolCallDelta -> {
                            toolCalled = true
                            emit(event)
                        }
                        is AiEvent.Thinking -> {
                            // Accumulated, never shown: the reader asked for the answer.
                            thinking.append(event.text)
                        }
                        // A provider can send an error frame in the middle of a stream. It used to be
                        // swallowed and replaced by the generic "no text" message below, so the only
                        // record of what actually went wrong was thrown away.
                        is AiEvent.Failure -> {
                            midFailure = event.failure
                            emit(event)
                        }
                        else -> Unit
                    }
                    // The provider's own search ran inside this request. That is the difference
                    // between an answer written from memory and one written from the live web, so
                    // it is worth one line in Diagnostics.
                    if (!providerSearched && payload.contains("\"executed_tools\"")) {
                        providerSearched = true
                        AiLog.add("   provider ran its own web search for this turn")
                    }
                    if (midFailure != null) break
                    if (payload.contains("\"message_stop\"") ||
                        payload.contains("\"interaction.completed\"") ||
                        payload.contains("\"finishReason\"")
                    ) {
                        emit(AiEvent.Done)
                        return@use
                    }
                }
                AiLog.add(
                    "   stream closed after $chunks chunks (text=$produced, error=${midFailure != null})",
                )
                if (!produced && !toolCalled && midFailure == null) {
                    if (thinking.isNotEmpty()) {
                        // All thinking, no answer: a reasoning model that ran out of budget before
                        // it wrote the summary. Showing the work beats an empty bubble.
                        AiLog.add("   no answer text — showing ${thinking.length} chars of reasoning")
                        emit(AiEvent.Delta(thinking.toString()))
                        emit(AiEvent.Done)
                    } else {
                        emit(AiEvent.Failure(AiFailure(
                            AiFailure.Kind.SERVER,
                            "${spec.label}: connected, but the model returned no text — it may have " +
                                "spent the whole reply budget on reasoning.",
                        )))
                    }
                } else if (produced || toolCalled) {
                    emit(AiEvent.Done)
                }
            }
        } catch (io: IOException) {
            AiLog.add("✕ ${io.javaClass.simpleName}: ${io.message}")
            emit(AiEvent.Failure(AiFailure(
                AiFailure.Kind.NETWORK,
                "${spec.label}: connection failed (${io.javaClass.simpleName}: ${io.message ?: "no route"}).",
            )))
        } finally {
            cancelOnExit?.dispose()
            call.cancel()
        }
    }.flowOn(Dispatchers.IO)
        .catch { throwable ->
            // A cancelled turn is not a failed turn. Reporting "connection failed (IOException:
            // Canceled)" after the reader pressed Stop put an error bubble under a message they
            // had deliberately stopped.
            if (throwable is CancellationException) throw throwable
            AiLog.add("✕ ${throwable.javaClass.simpleName}: ${throwable.message}")
            emit(AiEvent.Failure(AiFailure(AiFailure.Kind.UNKNOWN, throwable.message ?: "Unknown error")))
        }

    /** Resolves and TLS-connects a host, so a blocked network is obvious in Diagnostics. */
    suspend fun reachable(host: String): String = withContext(Dispatchers.IO) {
        runCatching {
            val startedAt = System.currentTimeMillis()
            blockingClient.newCall(
                Request.Builder().url("https://$host/").head().header("User-Agent", USER_AGENT).build(),
            ).execute().use { response ->
                "ok    $host  HTTP ${response.code}  ${System.currentTimeMillis() - startedAt} ms"
            }
        }.getOrElse { error ->
            "fail  $host  ${error.javaClass.simpleName}: ${error.message}"
        }
    }

    /**
     * Reads the quota the provider published on this response. Three naming schemes cover every
     * provider in the app; anything missing stays null so the UI never prints a number nobody sent.
     */
    // --- image models ----------------------------------------------------------------------------

    /**
     * What one image request produced: markdown ready to drop into the transcript, or the reason
     * there is none. The markdown is the same `![alt](url)` the renderer already draws, so a
     * generated picture arrives in the chat exactly like a pasted one.
     */
    sealed interface ImageReply {
        data class Ok(val markdown: String) : ImageReply
        data class No(val failure: AiFailure) : ImageReply
    }

    /**
     * Runs an image model.
     *
     * Two protocols, because that is what the catalogue actually contains: OpenAI and every
     * OpenAI-compatible server answer `POST /images/generations` with base64 or a URL, and Gemini's
     * image models answer `:generateContent` with `inlineData` parts once the response modalities
     * are asked for. Anthropic publishes no image model, so it says so instead of sending a request
     * that can only fail.
     */
    suspend fun generateImage(
        spec: AiProviderSpec,
        apiKey: String,
        model: String,
        baseUrl: String,
        prompt: String,
    ): ImageReply = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) {
            return@withContext ImageReply.No(AiFailure(AiFailure.Kind.AUTH, "${spec.label}: no API key set."))
        }
        if (prompt.isBlank()) {
            return@withContext ImageReply.No(
                AiFailure(AiFailure.Kind.CONFIG, "Nothing to draw — the message was empty."),
            )
        }
        if (spec.protocol == AiProtocol.ANTHROPIC) {
            return@withContext ImageReply.No(
                AiFailure(
                    AiFailure.Kind.MODEL,
                    "${spec.label}: $model cannot draw images. Pick an image model from the list.",
                ),
            )
        }

        val gemini = spec.protocol == AiProtocol.GEMINI
        val url = if (gemini) {
            "$baseUrl/models/${model.removePrefix("models/")}:generateContent"
        } else {
            "$baseUrl/images/generations"
        }
        val body = JSONObject()
        if (gemini) {
            body.put(
                "contents",
                JSONArray().put(
                    JSONObject()
                        .put("role", "user")
                        .put("parts", JSONArray().put(JSONObject().put("text", prompt))),
                ),
            )
            body.put(
                "generationConfig",
                JSONObject().put("responseModalities", JSONArray().put("TEXT").put("IMAGE")),
            )
        } else {
            body.put("model", model)
            body.put("prompt", prompt)
            body.put("n", 1)
            // The size every image model understands; a model that only draws squares ignores it.
            body.put("size", "1024x1024")
            // `response_format` is documented by OpenAI and xAI, and a gateway that rejects fields
            // it does not know answers 400 instead of an image. It is only sent to the two that
            // publish it, and imageBytes() reads a base64 reply and a url reply equally, so the
            // ones that are not asked for base64 still arrive.
            if (spec.id == AiProviders.OPENAI.id || spec.id == AiProviders.XAI.id) {
                body.put("response_format", "b64_json")
            }
        }

        val builder = Request.Builder()
            .url(url)
            .header("Content-Type", "application/json")
            .header("User-Agent", USER_AGENT)
            .post(body.toString().toRequestBody(jsonMedia))
        if (gemini) builder.header("x-goog-api-key", apiKey)
        else builder.header("Authorization", "Bearer $apiKey")
        val request = builder.build()

        AiLog.add("→ IMAGE ${request.url.host}${request.url.encodedPath}  $model")
        val startedAt = System.currentTimeMillis()
        val call = imageClient.newCall(request)
        // Same rule as the chat stream: if the turn is cancelled, the call goes with it. A picture
        // nobody is waiting for is a picture nobody should be billed for.
        val cancelOnExit = currentCoroutineContext()[Job]?.invokeOnCompletion { call.cancel() }
        try {
            call.execute().use { response ->
                val raw = response.body?.string().orEmpty()
                AiLog.add("← ${response.code}  ${System.currentTimeMillis() - startedAt} ms  image")
                rateLimitFrom(spec, response.headers)?.let { lastRateLimit = it }
                if (!response.isSuccessful) {
                    return@withContext ImageReply.No(
                        mapHttpError(spec, response.code, raw, response.header("retry-after")),
                    )
                }
                val bytes = imageBytes(raw)
                    ?: return@withContext ImageReply.No(
                        AiFailure(
                            AiFailure.Kind.MODEL,
                            "${spec.label}: the request succeeded but no picture came back. " +
                                describeBody(raw).take(160),
                        ),
                    )
                val file = saveImage(bytes)
                    ?: return@withContext ImageReply.No(
                        AiFailure(AiFailure.Kind.SERVER, "Could not write the picture to this phone."),
                    )
                AiLog.add("   picture saved: ${file.name} · ${bytes.size / 1024} KB")
                ImageReply.Ok("\n![generated image](file://${file.absolutePath})\n")
            }
        } catch (io: IOException) {
            AiLog.add("✕ image · ${io.javaClass.simpleName}: ${io.message}")
            ImageReply.No(
                AiFailure(
                    AiFailure.Kind.NETWORK,
                    "${spec.label}: the picture request failed (${io.javaClass.simpleName}: ${io.message ?: "no route"}).",
                ),
            )
        } finally {
            cancelOnExit?.dispose()
        }
    }

    /** Pulls the picture bytes out of whichever shape the provider answered with. */
    private fun imageBytes(raw: String): ByteArray? {
        val root = runCatching { JSONObject(raw) }.getOrNull() ?: return null
        // OpenAI and its clones: data[0].b64_json, or data[0].url which this phone downloads.
        root.optJSONArray("data")?.optJSONObject(0)?.let { item ->
            item.optString("b64_json").takeIf { it.isNotBlank() }
                ?.let { return runCatching { Base64.decode(it, Base64.DEFAULT) }.getOrNull() }
            item.optString("url").takeIf { it.isNotBlank() }?.let { return downloadBytes(it) }
        }
        // Gemini: candidates[0].content.parts[].inlineData.data
        val parts = root.optJSONArray("candidates")?.optJSONObject(0)
            ?.optJSONObject("content")?.optJSONArray("parts") ?: return null
        for (index in 0 until parts.length()) {
            val data = parts.optJSONObject(index)?.optJSONObject("inlineData")?.optString("data").orEmpty()
            if (data.isNotBlank()) {
                return runCatching { Base64.decode(data, Base64.DEFAULT) }.getOrNull()
            }
        }
        return null
    }

    private fun downloadBytes(url: String): ByteArray? = runCatching {
        val request = Request.Builder().url(url).header("User-Agent", USER_AGENT).build()
        imageClient.newCall(request).execute().use { response ->
            if (response.isSuccessful) response.body?.bytes() else null
        }
    }.getOrNull()

    /** Writes the picture into this app's own storage, so the transcript keeps working offline. */
    private fun saveImage(bytes: ByteArray): File? = runCatching {
        val dir = File(context.filesDir, "generated").apply { mkdirs() }
        val file = File(dir, "mythos-${System.currentTimeMillis()}.png")
        file.writeBytes(bytes)
        pruneGenerated(dir)
        file
    }.getOrNull()

    /**
     * Keeps that folder bounded. Every other growing thing in this app has a ceiling — chats,
     * messages, keys, log lines, attempts — and a picture is one to four megabytes, so a chat that
     * draws would quietly eat the phone's storage. The newest [GENERATED_IMAGES_KEPT] stay, which
     * is more than any transcript a person scrolls back through.
     */
    private fun pruneGenerated(dir: File) {
        runCatching {
            val files = dir.listFiles()?.sortedByDescending { it.lastModified() } ?: return
            files.drop(GENERATED_IMAGES_KEPT).forEach { it.delete() }
        }
    }

    private fun rateLimitFrom(spec: AiProviderSpec, headers: okhttp3.Headers): AiRateLimit? {
        fun intOf(vararg names: String): Int? = names
            .firstNotNullOfOrNull { name -> headers.get(name)?.trim()?.toIntOrNull() }

        fun secondsOf(vararg names: String): Long? = names
            .firstNotNullOfOrNull { name -> parseDurationSeconds(headers.get(name)) }

        val limit = intOf(
            "x-ratelimit-limit-requests",
            "anthropic-ratelimit-requests-limit",
            "x-ratelimit-limit",
        )
        val remaining = intOf(
            "x-ratelimit-remaining-requests",
            "anthropic-ratelimit-requests-remaining",
            "x-ratelimit-remaining",
        )
        val tokenLimit = intOf(
            "x-ratelimit-limit-tokens",
            "anthropic-ratelimit-tokens-limit",
        )
        val tokensRemaining = intOf(
            "x-ratelimit-remaining-tokens",
            "anthropic-ratelimit-tokens-remaining",
        )
        val reset = secondsOf(
            "x-ratelimit-reset-requests",
            "anthropic-ratelimit-requests-reset",
            "x-ratelimit-reset",
        )
        val snapshot = AiRateLimit(
            providerId = spec.id,
            requestsLimit = limit,
            requestsRemaining = remaining,
            tokensLimit = tokenLimit,
            tokensRemaining = tokensRemaining,
            resetInSec = reset,
            atMs = System.currentTimeMillis(),
        )
        return snapshot.takeIf { it.hasData }
    }

    private fun describeBody(raw: String): String {
        if (raw.isBlank()) return "No message from the server."
        val lower = raw.lowercase()
        if (lower.contains("<html") || lower.contains("cloudflare")) {
            return "The provider's CDN blocked the request — this is a network/region block, not the key."
        }
        return extractMessage(raw).ifBlank { raw.replace('\n', ' ').take(SNIPPET) }
    }

    private fun extractMessage(body: String?): String {
        if (body.isNullOrBlank()) return ""
        return runCatching {
            val obj = org.json.JSONObject(body)
            obj.optJSONObject("error")?.let { error ->
                return error.optString("message").ifBlank { error.optString("code") }
            }
            obj.optString("message").ifBlank { "" }
        }.getOrDefault("")
    }

    private fun mapHttpError(spec: AiProviderSpec, code: Int, raw: String, retryAfter: String?): AiFailure {
        val detail = describeBody(raw)
        val retry = retryAfter?.trim()?.toLongOrNull()
        return when (code) {
            400, 413, 422 -> {
                val lower = detail.lowercase()
                val modelIssue = "model" in lower &&
                    ("not" in lower || "invalid" in lower || "decommission" in lower || "unsupported" in lower)
                AiFailure(
                    if (modelIssue) AiFailure.Kind.MODEL else AiFailure.Kind.CONFIG,
                    "${spec.label}: request rejected (HTTP $code). $detail",
                )
            }
            401, 403 -> AiFailure(
                AiFailure.Kind.AUTH,
                "${spec.label}: key rejected (HTTP $code). $detail",
            )
            404 -> AiFailure(
                AiFailure.Kind.MODEL,
                "${spec.label}: model not available on this key (HTTP 404). $detail",
            )
            410 -> AiFailure(
                AiFailure.Kind.MODEL,
                "${spec.label}: that model has been retired (HTTP 410).",
            )
            429 -> AiFailure(
                AiFailure.Kind.QUOTA,
                "${spec.label}: HTTP 429 — " +
                    detail.ifBlank { "rate limited" } +
                    // Z.ai and friends answer 429 when the account is empty, which is a billing
                    // problem no retry fixes.
                    if (raw.contains("balance", true) || raw.contains("insufficient", true) ||
                        raw.contains("1113")
                    ) " (this key has no balance left)" else "",
                retry,
            )
            500, 502, 503, 504 -> AiFailure(
                AiFailure.Kind.SERVER,
                "${spec.label}: provider is having trouble (HTTP $code).",
            )
            else -> AiFailure(AiFailure.Kind.UNKNOWN, "${spec.label}: HTTP $code · $detail")
        }
    }
}
