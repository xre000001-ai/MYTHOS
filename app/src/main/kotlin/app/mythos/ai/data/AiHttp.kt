package app.mythos.ai.data

import app.mythos.ai.AiLog
import app.mythos.ai.data.wire.AiWire
import app.mythos.ai.data.wire.AiWires
import app.mythos.ai.data.wire.parseDurationSeconds
import app.mythos.ai.data.wire.USER_AGENT
import app.mythos.ai.domain.AiEvent
import app.mythos.ai.domain.AiModelInfo
import app.mythos.ai.domain.AiFailure
import app.mythos.ai.domain.AiProviderSpec
import app.mythos.ai.domain.AiRateLimit
import app.mythos.ai.domain.ChatTurn
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.Request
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
class AiHttp @Inject constructor() {

    private companion object {
        const val SNIPPET = 200
        const val MODEL_LIST_TIMEOUT_S = 45L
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
        val request = wire.chatRequest(spec, baseUrl, apiKey, model, system, turns)
        AiLog.add("→ POST ${request.url.host}${request.url.encodedPath}  $model")
        val startedAt = System.currentTimeMillis()
        val call = streamClient.newCall(request)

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
                        // A provider can send an error frame in the middle of a stream. It used to be
                        // swallowed and replaced by the generic "no text" message below, so the only
                        // record of what actually went wrong was thrown away.
                        is AiEvent.Failure -> {
                            midFailure = event.failure
                            emit(event)
                        }
                        else -> Unit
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
                if (!produced && midFailure == null) {
                    emit(AiEvent.Failure(AiFailure(
                        AiFailure.Kind.SERVER,
                        "${spec.label}: connected, but the model returned no text — it may have spent " +
                            "the whole reply budget on reasoning.",
                    )))
                } else if (produced) {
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
            call.cancel()
        }
    }.flowOn(Dispatchers.IO)
        .catch { throwable ->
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
