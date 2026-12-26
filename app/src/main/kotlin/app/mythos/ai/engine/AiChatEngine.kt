package app.mythos.ai.engine

import app.mythos.ai.AiLog
import app.mythos.ai.data.AiHttp
import app.mythos.ai.data.AiKeyStore
import app.mythos.ai.data.AiModelCatalog
import app.mythos.ai.domain.AiEvent
import app.mythos.ai.domain.AiFailure
import app.mythos.ai.domain.AiProviderSpec
import app.mythos.ai.domain.AiProviders
import app.mythos.ai.domain.ChatTurn
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Turns "answer this prompt" into "some provider answered it".
 *
 * The engine owns the retry ladder that used to be the user's job:
 *
 * 1. Start with the model the user picked.
 * 2. If that model is rejected (retired id, unsupported parameter) try the provider's own default
 *    and then the first two live models for that provider.
 * 3. If the provider itself cannot answer — bad key, exhausted free quota, network block, 5xx —
 *    move to the next provider that has a key, in free-first order, and tell the UI it happened.
 *
 * Everything it does is streamed out as [AiEvent]s, so the panel can show the real routing
 * ("Groq → Gemini") instead of a spinner that never resolves.
 */
@Singleton
class AiChatEngine @Inject constructor(
    private val http: AiHttp,
    private val catalog: AiModelCatalog,
    private val keyStore: AiKeyStore,
) {

    companion object {
        /** Hard ceiling so a broken setup can never loop forever. */
        private const val MAX_ATTEMPTS = 6
        private const val MODELS_PER_PROVIDER = 3
    }

    /** Providers with a key on this device, free tiers first. */
    fun keyedProviders(): List<AiProviderSpec> {
        val order = AiProviders.failoverOrder
        return AiProviders.all
            .filter { keyStore.has(it.id) }
            .sortedBy { spec -> order.indexOf(spec.id).let { if (it < 0) Int.MAX_VALUE else it } }
    }

    /**
     * Which providers this turn may use: the one the user is looking at, then every other provider
     * that has a key. So a Groq user with a spare Gemini key silently survives a Groq 429.
     */
    fun chain(preferredProviderId: String): List<AiProviderSpec> {
        val keyed = keyedProviders()
        if (keyed.isEmpty()) return emptyList()
        val preferred = AiProviders.optional(preferredProviderId)
        return if (preferred != null && keyed.any { it.id == preferred.id }) {
            listOf(preferred) + keyed.filterNot { it.id == preferred.id }
        } else {
            keyed
        }
    }

    fun baseUrlFor(spec: AiProviderSpec, customBaseUrl: String): String =
        if (spec.userSuppliedBaseUrl) customBaseUrl.trim().trimEnd('/') else spec.baseUrl

    /** Model ids worth trying for one provider, best first. */
    private fun candidates(spec: AiProviderSpec, requested: String): List<String> {
        val list = mutableListOf<String>()
        if (requested.isNotBlank()) list.add(requested)
        if (spec.defaultModel.isNotBlank()) list.add(spec.defaultModel)
        list.addAll(catalog.models(spec))
        return list.filter { it.isNotBlank() }.distinct().take(MODELS_PER_PROVIDER)
    }

    /**
     * Runs the ladder. Emits [AiEvent.Route] for every attempt, [AiEvent.Failover] whenever it moves
     * on, and finally either deltas + [AiEvent.Done] or a single [AiEvent.Failure].
     */
    fun chat(
        preferredProviderId: String,
        preferredModel: String,
        customBaseUrl: String,
        system: String,
        turns: List<ChatTurn>,
    ): Flow<AiEvent> = flow {
        val providers = chain(preferredProviderId)
        if (providers.isEmpty()) {
            emit(AiEvent.Failure(AiFailure(
                AiFailure.Kind.AUTH,
                "No provider has an API key yet. Open the API keys tab and add one.",
            )))
            return@flow
        }

        var attempts = 0
        var lastFailure: AiFailure? = null
        var previous: AiProviderSpec? = null

        for (spec in providers) {
            if (attempts >= MAX_ATTEMPTS) break
            val key = keyStore.get(spec.id)
            if (key.isBlank()) continue
            val base = baseUrlFor(spec, customBaseUrl)
            if (base.isBlank()) {
                lastFailure = AiFailure(AiFailure.Kind.CONFIG, "${spec.label}: no base URL set.")
                continue
            }

            if (previous != null) {
                emit(AiEvent.Failover(
                    fromProvider = previous!!.label,
                    toProvider = spec.label,
                    reason = lastFailure?.message.orEmpty(),
                ))
            }

            var providerFatal = false
            for (model in candidates(spec, if (spec.id == preferredProviderId) preferredModel else "")) {
                if (attempts >= MAX_ATTEMPTS) break
                attempts++
                emit(AiEvent.Route(spec.id, model))

                var produced = false
                var failure: AiFailure? = null
                http.stream(
                    spec = spec,
                    apiKey = key,
                    model = model,
                    baseUrl = base,
                    system = system,
                    turns = turns,
                ).collect { event ->
                    when (event) {
                        is AiEvent.Delta -> {
                            produced = true
                            emit(event)
                        }
                        is AiEvent.Failure -> failure = event.failure
                        else -> Unit
                    }
                }

                if (produced) {
                    AiLog.add("✔ answered by ${spec.label} · $model")
                    emit(AiEvent.Done)
                    return@flow
                }

                val problem = failure ?: AiFailure(
                    AiFailure.Kind.SERVER,
                    "${spec.label}: the model sent nothing.",
                )
                lastFailure = problem
                AiLog.add("✕ ${spec.label} · $model · ${problem.kind} · ${problem.message.take(120)}")

                if (problem.kind.isProviderFatal) {
                    providerFatal = true
                    break
                }
                // MODEL / CONFIG / UNKNOWN: the provider is fine, this model is not — next model.
            }

            previous = spec
            if (!providerFatal && attempts >= MAX_ATTEMPTS) break
        }

        val failure = lastFailure ?: AiFailure(
            AiFailure.Kind.UNKNOWN,
            "Every provider declined the request. Open Diagnostics for the exact responses.",
        )
        emit(AiEvent.Failure(failure))
    }

    /** Proves one provider works end to end, for the Test button and the diagnostics run. */
    suspend fun probe(spec: AiProviderSpec, key: String, model: String, baseUrl: String): Result<String> {
        val reply = StringBuilder()
        var failure: AiFailure? = null
        http.stream(
            spec = spec,
            apiKey = key.ifBlank { keyStore.get(spec.id) },
            model = model.ifBlank { spec.defaultModel.ifBlank { catalog.models(spec).firstOrNull().orEmpty() } },
            baseUrl = baseUrl.ifBlank { baseUrlFor(spec, "") },
            system = "Reply with exactly: OK",
            turns = listOf(ChatTurn("user", "ping")),
        ).collect { event ->
            when (event) {
                is AiEvent.Delta -> reply.append(event.text)
                is AiEvent.Failure -> failure = event.failure
                else -> Unit
            }
        }
        val problem = failure
        if (problem != null && reply.isBlank()) return Result.failure(IllegalStateException(problem.message))
        if (reply.isBlank()) return Result.failure(IllegalStateException("Connected, but the model said nothing."))
        return Result.success(reply.toString().trim())
    }

    /** Resolves and TLS-connects every provider host. Returned lines are Diagnostics-ready. */
    suspend fun networkCheck(): List<String> {
        val hosts = AiProviders.all
            .filterNot { it.userSuppliedBaseUrl }
            .map { it.baseUrl.substringAfter("://").substringBefore('/') }
            .distinct()
        val lines = hosts.map { host -> http.reachable(host) }
        val ok = lines.count { it.startsWith("ok") }
        return lines + "network check · $ok/${hosts.size} hosts reachable"
    }

    /** Fetches and caches one provider's live model list. */
    suspend fun refreshModels(spec: AiProviderSpec, customBaseUrl: String, key: String = ""): Result<List<String>> {
        val effectiveKey = key.ifBlank { keyStore.get(spec.id) }
        if (effectiveKey.isBlank()) return Result.failure(IllegalStateException("${spec.label}: no API key."))
        val result = http.fetchModels(spec, effectiveKey, baseUrlFor(spec, customBaseUrl))
        result.onSuccess { ids -> catalog.store(spec, ids) }
        return result.map { catalog.models(spec) }
    }
}
