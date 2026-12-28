package app.mythos.ai.data

import android.content.Context
import app.mythos.ai.AiLog
import app.mythos.ai.domain.AiEvent
import app.mythos.ai.domain.AiFailure
import app.mythos.ai.domain.AiProtocol
import app.mythos.ai.domain.AiProviderSpec
import app.mythos.ai.domain.ChatTurn
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The providers' *own* web search, used before this app's own.
 *
 * Every answer that needed the live web used to be grounded by fetching pages on the device — a
 * search engine, three pages, a few thousand characters — which is fine, and slow, and can be
 * blocked. Google and Anthropic both expose their search as a **server-side tool**: the model
 * searches inside the provider, cites what it read, and the app makes one request instead of ten.
 *
 * It is not free the way the app's own fetches are: on a free-tier key the tool can be refused
 * outright (a real `429 RESOURCE_EXHAUSTED`, measured while building this), and a refused tool makes
 * the whole turn fail. So the capability is **measured once per provider+model**, cached for a day,
 * and the app's own research is used whenever the provider says no. A model is never left unable to
 * answer because a search tool was unavailable.
 */
@Singleton
class AiGrounding @Inject constructor(
    @ApplicationContext context: Context,
) {

    private companion object {
        const val PREFS = "mythos_ai_grounding_v1"
        /** A yes is good for a day; a no is retried after six hours, because quotas reset. */
        const val YES_TTL_MS = 24L * 3_600_000L
        const val NO_TTL_MS = 6L * 3_600_000L
    }

    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val inFlight = java.util.concurrent.ConcurrentHashMap<String, Boolean>()

    /**
     * Providers whose API offers its own search tool.
     *
     * Gemini and Anthropic expose it as a server-side tool in their own dialects; Groq exposes it as
     * a built-in tool type on the OpenAI-shaped API (`{"type":"browser_search"}`), which is why the
     * flag lives on the provider rather than being inferred from the protocol.
     */
    fun supportedBy(spec: AiProviderSpec): Boolean =
        spec.nativeSearch || (when (spec.protocol) {
            AiProtocol.GEMINI, AiProtocol.ANTHROPIC -> true
            AiProtocol.OPENAI -> false
        })

    private fun key(spec: AiProviderSpec, model: String) = "${spec.id}::${model.trim().lowercase()}"

    private fun cached(key: String): Boolean? {
        val stamp = prefs.getLong("at_$key", 0L)
        if (stamp <= 0L) return null
        val value = prefs.getBoolean("ok_$key", false)
        val ttl = if (value) YES_TTL_MS else NO_TTL_MS
        if (System.currentTimeMillis() - stamp > ttl) return null
        return value
    }

    private fun remember(key: String, ok: Boolean) {
        prefs.edit()
            .putBoolean("ok_$key", ok)
            .putLong("at_$key", System.currentTimeMillis())
            .apply()
    }

    /**
     * Whether this provider+model will accept its search tool right now.
     *
     * One tiny grounded request decides it. Until it is answered the answer is "no": the app's own
     * research covers the turn, so a slow probe never delays an answer.
     */
    suspend fun usable(http: AiHttp, spec: AiProviderSpec, apiKey: String, model: String, baseUrl: String): Boolean {
        if (!supportedBy(spec) || apiKey.isBlank() || model.isBlank() || baseUrl.isBlank()) return false
        // A provider that carries a built-in search tool needs no handshake: a probe would have to
        // run a whole search to prove anything (the tool is executed server-side, so a 16-token
        // request proves nothing), and a failed grounded turn already fails over in the engine.
        if (spec.nativeSearch) {
            AiLog.add("native web search · ${spec.label} · $model has a built-in browser tool")
            return true
        }
        val cacheKey = key(spec, model)
        cached(cacheKey)?.let { return it }
        inFlight[cacheKey]?.let { return it }
        inFlight[cacheKey] = false
        val ok = runCatching { probe(http, spec, apiKey, model, baseUrl) }.getOrDefault(false)
        inFlight[cacheKey] = ok
        remember(cacheKey, ok)
        AiLog.add(
            if (ok) "native web search · ${spec.label} · $model accepts its search tool"
            else "native web search · ${spec.label} · $model refused the search tool — using on-device research",
        )
        return ok
    }

    /**
     * A grounded handshake: sixteen tokens, no history. A refusal is a [AiFailure] of kind QUOTA,
     * AUTH, MODEL or CONFIG; an answer with no text and no failure still proves the tool was
     * accepted, which is all this asks.
     */
    private suspend fun probe(http: AiHttp, spec: AiProviderSpec, apiKey: String, model: String, baseUrl: String): Boolean {
        val first = http.stream(
            spec = spec,
            apiKey = apiKey,
            model = model,
            baseUrl = baseUrl,
            system = "Reply with exactly: OK",
            turns = listOf(ChatTurn("user", "ping")),
            maxOutput = 16,
            grounded = true,
        ).first { event -> event is AiEvent.Failure || event is AiEvent.Done || event is AiEvent.Delta }
        // A refusal is the provider saying "not on this key/model". A network failure says nothing
        // about the tool, so it is not held against it.
        return first !is AiEvent.Failure || first.failure.kind == AiFailure.Kind.NETWORK
    }
}
