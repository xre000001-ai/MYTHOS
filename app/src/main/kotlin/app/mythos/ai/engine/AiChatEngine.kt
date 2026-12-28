package app.mythos.ai.engine

import app.mythos.ai.AiLog
import app.mythos.ai.data.AiHttp
import app.mythos.ai.data.AiKeyStore
import app.mythos.ai.data.AiModelCatalog
import app.mythos.ai.data.AiProviderHealth
import app.mythos.ai.data.AiToolbox
import app.mythos.ai.domain.AiEvent
import app.mythos.ai.domain.AiFailure
import app.mythos.ai.domain.AiProviderSpec
import app.mythos.ai.domain.AiToolCall
import app.mythos.ai.domain.AiToolResult
import app.mythos.ai.domain.AiProviders
import app.mythos.ai.domain.AiRateLimit
import app.mythos.ai.domain.ChatTurn
import app.mythos.ai.domain.ModelKind
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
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
    private val health: AiProviderHealth,
    private val toolbox: AiToolbox,
) {

    companion object {
        /** Hard ceiling so a broken setup can never loop forever. */
        private const val MAX_ATTEMPTS = 12
        /** Fallback ids to try when the user has not picked a model. */
        private const val MODELS_PER_PROVIDER = 8
        /** How many times a turn may go back to the model with tool results before it has to answer. */
        private const val MAX_TOOL_ROUNDS = 5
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
        val preferred = keyed.firstOrNull { it.id == preferredProviderId }
        // A provider that just said 429 or 500 waits at the back of the queue instead of being
        // asked the same question again one message later. It is never dropped: on a device with
        // one key, the cooling provider is still the only one that can answer.
        //
        // The provider the user selected is the one exception, and it is sorted on its own. It used
        // to be partitioned together with the rest, so one 429 in an earlier turn pushed the pick
        // behind every other key on the device for the whole cooldown — and the reply then came
        // from the first provider in the list on its first model, which is exactly the "it answered
        // with the top provider's top model instead of mine" report. A cooling pick is tried first
        // anyway: one attempt costs one round trip, and being told "try again in 20s" by the
        // provider the user chose is honest, while a silent answer from somewhere else is not.
        val rest = keyed.filter { it.id != preferred?.id }
        val (healthy, cooling) = rest.partition { !health.isCooling(it.id) }
        return listOfNotNull(preferred) + healthy + cooling
    }

    /**
     * How many tokens this answer may run to.
     *
     * The wire used to be told 2048 for every provider and every model, which is not a policy, it
     * is a word count — and it is why a long answer stopped mid-sentence with finish_reason=length.
     * The right number is the model's own output ceiling. When the catalogue also knows the context
     * window, the answer cannot claim more room than the window has left after the prompt, because
     * that request is rejected outright by stricter gateways.
     *
     * 0 means the catalogue has no numbers for this model: the wire then leaves the field out, so
     * the provider applies the model's real maximum.
     */
    private fun answerRoomFor(
        spec: AiProviderSpec,
        model: String,
        system: String,
        turns: List<ChatTurn>,
    ): Int {
        val info = catalog.info(spec, model) ?: return 0
        val ceiling = info.maxOutput.takeIf { it > 0 } ?: return 0
        val window = info.contextWindow.takeIf { it > 0 } ?: return ceiling
        // ~4 characters per token on every provider's tokenizer, plus a small reserve for the
        // chat template the server adds around each turn.
        val promptTokens = ((system.length + turns.sumOf { it.text.length }) / 4) + 128
        val headroom = (window - promptTokens).coerceAtLeast(256)
        return ceiling.coerceAtMost(headroom)
    }

    /**
     * The history that actually fits inside this model's window.
     *
     * The panel keeps a generous history — roughly 12k tokens — because most modern models have far
     * more room than that. A small model does not. Sending it the whole history is the worst of both
     * outcomes: a strict gateway rejects the request with a 400 that costs a round trip, and the
     * ladder then walks to the next model or provider and pays for the *same long prompt again*.
     * Trimming to the window first means the first attempt is a valid one, and the oldest turns —
     * the ones a model forgets first anyway — are the ones that go.
     *
     * Only a catalogue that states a window is trusted here. Unknown models keep the full history,
     * because guessing a limit low is how context silently disappears.
     */
    private fun fitTurns(
        spec: AiProviderSpec,
        model: String,
        system: String,
        turns: List<ChatTurn>,
    ): List<ChatTurn> {
        if (turns.size <= 1) return turns
        val info = catalog.info(spec, model) ?: return turns
        val window = info.contextWindow.takeIf { it > 0 } ?: return turns
        val output = info.maxOutput.takeIf { it > 0 } ?: 1024
        // Room for the prompt: the window, less the answer's ceiling, less the chat template the
        // server wraps around every turn (128 tokens), at ~4 characters per token.
        val budget = ((window - output - 128).coerceAtLeast(1024)) * 4
        // The question being asked is never the part that gets dropped.
        val question = turns.lastOrNull { it.isUser } ?: return turns
        var used = system.length + question.text.length
        val kept = ArrayDeque<ChatTurn>()
        kept.addFirst(question)
        for (turn in turns.asReversed()) {
            if (turn === question) continue
            if (used + turn.text.length > budget) break
            kept.addFirst(turn)
            used += turn.text.length
        }
        // A history opening on an assistant line is rejected by stricter providers; drop those.
        while (kept.size > 1 && !kept.first().isUser) kept.removeFirst()
        return kept.toList()
    }

    fun baseUrlFor(spec: AiProviderSpec, customBaseUrl: String): String =
        if (spec.userSuppliedBaseUrl) customBaseUrl.trim().trimEnd('/') else spec.baseUrl

    /**
     * Model ids worth trying for one provider, best first.
     *
     * A model the user picked is the only candidate on the provider they picked it for. Adding the
     * provider's default model and the rest of the catalogue behind it is how "I switched to 120B
     * and got the same answer" happened: the pick failed, a sibling model answered, and the reply
     * looked like it came from the model now on screen. A rejected model is reported, not replaced.
     */
    private fun candidates(spec: AiProviderSpec, requested: String): List<String> {
        if (requested.isNotBlank()) return listOf(requested)
        // No pick yet (first launch, empty catalogue): a default and then the live ids.
        val list = mutableListOf<String>()
        if (spec.defaultModel.isNotBlank()) list.add(spec.defaultModel)
        // Only a list the provider actually returned with this key is worth trying. The built-in
        // suggestions are a guess, and every wrong id costs a whole round trip (usually a 404)
        // before the failover ladder moves on.
        // Only chat models belong in a chat ladder: a whisper or an embedding id would burn an
        // attempt on a request that cannot answer. Image models are reached by picking them.
        if (catalog.isLive(spec)) {
            list.addAll(catalog.infos(spec).filter { it.kind == ModelKind.TEXT }.map { it.id })
        }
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
        /**
         * True when the caller picked a provider by name and meant it. The ladder is then cut down
         * to that one provider: a failure is reported instead of being answered by a different
         * provider's different model, which would look like the pinned choice had been lost.
         */
        sameProviderOnly: Boolean = false,
        /** Ground the turn with the provider's own web search, when it has one. */
        grounded: Boolean = false,
    ): Flow<AiEvent> = flow {
        val providers = chain(preferredProviderId)
            .let { all -> if (sameProviderOnly) all.filter { it.id == preferredProviderId } else all }
        if (providers.isEmpty()) {
            emit(AiEvent.Failure(AiFailure(
                AiFailure.Kind.AUTH,
                "No provider is ready right now.",
            )))
            return@flow
        }

        var attempts = 0
        var lastFailure: AiFailure? = null
        var previous: AiProviderSpec? = null

        // The model the user picked, on the provider they picked it on, is final. Failures there
        // are reported: sliding over to another provider's different model answers a question with
        // something the user did not ask for.
        val strictModel = preferredModel.isNotBlank() || sameProviderOnly

        providerLoop@ for (spec in providers) {
            if (attempts >= MAX_ATTEMPTS) break
            val keys = keyStore.attemptOrder(spec.id)
            if (keys.isEmpty()) continue
            val base = baseUrlFor(spec, customBaseUrl)
            if (base.isBlank()) {
                lastFailure = AiFailure(AiFailure.Kind.CONFIG, "${spec.label}: no base URL set.")
                continue
            }

            previous?.let { last ->
                emit(AiEvent.Failover(
                    fromProvider = last.label,
                    toProvider = spec.label,
                    reason = lastFailure?.message.orEmpty(),
                ))
            }

            // Several keys for one provider: run out of quota on one, carry on with the next.
            keyLoop@ for ((keyIndex, key) in keys.withIndex()) {
                val slot = keyStore.slotOf(spec.id, key)
                if (keyIndex > 0) AiLog.add("↻ ${spec.label}: switching to key ${slot + 1} of ${keys.size}")
            for (model in candidates(spec, if (spec.id == preferredProviderId) preferredModel else "")) {
                if (attempts >= MAX_ATTEMPTS) break
                attempts++
                emit(AiEvent.Route(spec.id, model, keyStore.slotOf(spec.id, key)))

                var produced = false
                var failure: AiFailure? = null

                // What this model is, from the provider's own catalogue. A model that cannot chat
                // is named as such; a model that draws is sent to the image endpoint. Everything
                // else is a normal streamed turn.
                val kind = catalog.info(spec, model)?.kind
                when (kind) {
                    ModelKind.IMAGE -> {
                        if (!spec.imageModels) {
                            failure = AiFailure(
                                AiFailure.Kind.MODEL,
                                "${spec.label} has no image endpoint, so $model cannot be used. " +
                                    "Pick a text model, or an image model on a provider that draws.",
                            )
                        } else {
                            when (val drawing = http.generateImage(
                                spec = spec,
                                apiKey = key,
                                model = model,
                                baseUrl = base,
                                prompt = turns.lastOrNull { it.isUser }?.text.orEmpty(),
                            )) {
                                is AiHttp.ImageReply.Ok -> {
                                    emit(AiEvent.Delta(drawing.markdown))
                                    produced = true
                                }
                                is AiHttp.ImageReply.No -> failure = drawing.failure
                            }
                        }
                    }

                    ModelKind.AUDIO, ModelKind.EMBED, ModelKind.OTHER -> failure = AiFailure(
                        AiFailure.Kind.MODEL,
                        "${spec.label}: $model is a ${kind.name.lowercase()} model, not a chat " +
                            "model. Pick a text model to talk, or an image model to draw.",
                    )

                    else -> {
                        // Trimmed for *this* model, not for the largest one in the catalogue: the
                        // first attempt should be a request that can succeed.
                        val fitted = fitTurns(spec, model, system, turns)
                        if (fitted.size < turns.size) {
                            AiLog.add("   history trimmed for $model: ${turns.size} → ${fitted.size} turns")
                        }
                        // A turn is now a small loop: the model may ask this app to search the web
                        // or read a title out of the user's addons, and it needs the answer before
                        // it can reply. Each round is a normal streamed completion; only the final
                        // round's text is the answer.
                        var conversation = fitted
                        var round = 0
                        var offeredTools = !grounded
                        while (true) {
                            val pending = LinkedHashMap<Int, StringBuilder>()
                            val names = LinkedHashMap<Int, String>()
                            val ids = LinkedHashMap<Int, String>()
                            // Gemini's opaque per-call token; empty everywhere else.
                            val signatures = LinkedHashMap<Int, String>()
                            http.stream(
                                spec = spec,
                                apiKey = key,
                                model = model,
                                baseUrl = base,
                                system = system,
                                turns = conversation,
                                maxOutput = answerRoomFor(spec, model, system, conversation),
                                grounded = grounded,
                                tools = if (offeredTools) toolbox.specs() else emptyList(),
                            ).collect { event ->
                        when (event) {
                            is AiEvent.Delta -> {
                                produced = true
                                emit(event)
                            }
                            // A fragment of a tool call. Assembled below, once the stream is done.
                            is AiEvent.ToolCallDelta -> {
                                event.name?.let { names[event.index] = it }
                                event.id?.let { ids[event.index] = it }
                                event.argumentsFragment?.let { fragment ->
                                    pending.getOrPut(event.index) { StringBuilder() }.append(fragment)
                                }
                                event.signature?.let { signatures[event.index] = it }
                            }
                            is AiEvent.Failure -> failure = event.failure
                            // Quota snapshots are for the UI, not for the ladder — pass them on.
                            is AiEvent.Limits -> emit(
                                AiEvent.Limits(event.rateLimit.copy(keySlot = slot)),
                            )
                            // The provider's own name for the model it ran, straight from the wire.
                            is AiEvent.Reported -> {
                                if (event.model != model) {
                                    AiLog.add("   provider reports '${event.model}' for requested '$model'")
                                }
                                emit(event)
                            }
                            else -> Unit
                        }
                            }
                            // The stream is done: was this round an answer, or a request for help?
                            val calls = names.keys.sorted().mapNotNull { index ->
                                val name = names[index] ?: return@mapNotNull null
                                AiToolCall(
                                    id = ids[index] ?: "call_${round}_$index",
                                    name = name,
                                    argumentsJson = pending[index]?.toString().orEmpty().ifBlank { "{}" },
                                    signature = signatures[index],
                                )
                            }
                            if (calls.isEmpty()) {
                                // A provider that does not accept tools refuses the whole request;
                                // the turn is retried once as a plain completion rather than being
                                // failed for offering something the endpoint cannot express.
                                val problem = failure
                                if (problem != null && offeredTools && problem.kind == AiFailure.Kind.MODEL &&
                                    problem.message.contains("tool", ignoreCase = true)
                                ) {
                                    AiLog.add("   ${spec.label} refused the tools — retrying without them")
                                    offeredTools = false
                                    failure = null
                                    produced = false
                                    continue
                                }
                                break
                            }
                            // The budget exists because a model can loop: search, read, search
                            // again, and never answer. When it runs out the tools are taken away
                            // and the model is told to use what it already has, so the turn ends in
                            // an answer rather than in an error about an empty reply.
                            val exhausted = round >= MAX_TOOL_ROUNDS
                            if (exhausted && !offeredTools) {
                                AiLog.add("   tool rounds exhausted with ${calls.size} still open — giving up")
                                break
                            }
                            if (exhausted) {
                                AiLog.add("   tool rounds exhausted — answering with what was found")
                                offeredTools = false
                            }
                            // Text streamed before a tool call was preamble, not the answer.
                            produced = false
                            failure = null
                            round++
                            // A plain loop, not forEach: emit is suspending.
                            for (call in calls) emit(AiEvent.ToolCall(call))
                            // Browsing is the slow part, so several calls run at once: reading three
                            // sources costs one round trip instead of three. awaitAll keeps the
                            // results in the order the model asked for them, which is what the
                            // transcript has to match.
                            val results = coroutineScope {
                                calls.map { call ->
                                    async {
                                        val answer = toolbox.execute(call.name, call.argumentsJson)
                                        AiLog.add(
                                            "  🔧 ${call.name}(${call.argumentsJson.take(80)}) → " +
                                                "${answer.length} chars",
                                        )
                                        AiToolResult(call.id, call.name, answer)
                                    }
                                }.awaitAll()
                            }
                            val pressed = if (exhausted) {
                                listOf(ChatTurn(
                                    role = "user",
                                    text = "Answer now, in full, from the tool results above. " +
                                        "Do not ask for more searches.",
                                ))
                            } else {
                                emptyList()
                            }
                            conversation = conversation +
                                ChatTurn(role = "assistant", text = "", toolCalls = calls) +
                                ChatTurn(role = "tool", text = "", toolResults = results) +
                                pressed
                        }
                    }
                }

                if (produced) {
                    // Remember the key that worked; the next message starts from it, and the
                    // provider goes back to the front of the ladder.
                    keyStore.promoteKey(spec.id, key)
                    health.recordSuccess(spec.id)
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
                // Provider-wide failures (bad key, no quota, server down) put the provider at the
                // back of the next ladder for a while, growing if it keeps failing.
                health.recordFailure(spec.id, problem).takeIf { it > 0 }?.let { seconds ->
                    AiLog.add("⏸ ${spec.label} cooling down ${seconds}s after ${problem.kind}")
                }

                // AUTH / QUOTA with another key left: the key is the problem, not the provider.
                if ((problem.kind == AiFailure.Kind.AUTH || problem.kind == AiFailure.Kind.QUOTA) &&
                    keyIndex < keys.size - 1
                ) {
                    continue@keyLoop
                }

                if (strictModel && spec.id == preferredProviderId &&
                    (problem.kind == AiFailure.Kind.MODEL ||
                        problem.kind == AiFailure.Kind.CONFIG ||
                        problem.kind == AiFailure.Kind.UNKNOWN)
                ) {
                    // The provider is reachable, the chosen model is the problem (retired id, no
                    // access, bad parameter). Nothing else on this device can answer as that model,
                    // so stop and say exactly what happened instead of failing over.
                    AiLog.add("■ strict: $model rejected by ${spec.label} — not substituting another model")
                    break@providerLoop
                }

                if (problem.kind.isProviderFatal) {
                    // Provider-wide (bad key with no spare, server down, network blocked): no other
                    // key and no other model of this provider can help.
                    break@keyLoop
                }
                // MODEL / CONFIG / UNKNOWN: the provider is fine, this model is not — next model.
            }
            // Every candidate model failed on this key without a provider-wide verdict, so the ids
            // were the problem. Walking the remaining keys would repeat the same requests and eat
            // the attempt cap before the ladder ever reaches the next provider.
            break@keyLoop
            }

            previous = spec
            if (attempts >= MAX_ATTEMPTS) break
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
        val resolvedModel = model.ifBlank {
            spec.defaultModel.ifBlank {
                if (!catalog.isLive(spec)) "" else {
                    // An image or embedding id would report a key failure that is really a kind
                    // mismatch, so only a chat model may be used to prove a key works.
                    catalog.infos(spec).firstOrNull { it.isTextChat }?.id
                        ?: catalog.models(spec).firstOrNull().orEmpty()
                }
            }
        }
        // A request with an empty model id comes back 400/404, which reads as "your key is bad" —
        // the opposite of what this button exists to prove.
        if (resolvedModel.isBlank()) {
            return Result.failure(
                IllegalStateException("${spec.label}: no model id known yet — reload the model list first."),
            )
        }
        http.stream(
            spec = spec,
            apiKey = key.ifBlank { keyStore.get(spec.id) },
            model = resolvedModel,
            baseUrl = baseUrl.ifBlank { baseUrlFor(spec, "") },
            system = "Reply with exactly: OK",
            turns = listOf(ChatTurn("user", "ping")),
            // A test is a handshake, not a conversation: sixteen tokens is enough for "OK" and it
            // caps what a chatty model can bill for proving that a key works.
            maxOutput = 16,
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

    /** Quota the provider reported on the most recent request, for one-shot probes. */
    fun lastRateLimit(): AiRateLimit? = http.lastRateLimit

    /** Resolves and TLS-connects every provider host. Returned lines are Diagnostics-ready. */
    suspend fun networkCheck(): List<String> {
        val hosts = AiProviders.all
            .filterNot { it.userSuppliedBaseUrl }
            .map { it.baseUrl.substringAfter("://").substringBefore('/') }
            .distinct()
        val lines = hosts.map { host -> http.reachable(host) }
        val ok = lines.count { it.startsWith("ok") }
        val cooling = health.cooling()
        val coolingLine = if (cooling.isEmpty()) {
            "providers · none cooling down"
        } else {
            "providers · cooling down: " + cooling.joinToString(", ") { (id, seconds) ->
                "$id for ${seconds}s (${health.reasonFor(id) ?: "unknown"})"
            }
        }
        return lines + "network check · $ok/${hosts.size} hosts reachable" + coolingLine
    }

    /** Cooldowns, for the Test button's "try anyway" and for a fresh start. */
    fun forgetProviderCooldowns() = health.reset()

    /** Fetches and caches one provider's live model list. */
    suspend fun refreshModels(spec: AiProviderSpec, customBaseUrl: String, key: String = ""): Result<List<String>> {
        val keys = if (key.isNotBlank()) listOf(key) else keyStore.attemptOrder(spec.id)
        if (keys.isEmpty()) return Result.failure(IllegalStateException("${spec.label}: no API key."))
        // Walk the pool: a dead first key must not make the whole provider look unconfigured.
        var lastProblem: Throwable? = null
        for (candidate in keys) {
            val result = http.fetchModels(spec, candidate, baseUrlFor(spec, customBaseUrl))
            result.onSuccess { infos ->
                catalog.store(spec, infos)
                keyStore.promoteKey(spec.id, candidate)
                return Result.success(catalog.models(spec))
            }
            lastProblem = result.exceptionOrNull()
            AiLog.add("✕ model list with one key failed, trying the next · ${spec.label}")
        }
        return Result.failure(
            lastProblem ?: IllegalStateException("${spec.label}: no key returned a model list."),
        )
    }
}
