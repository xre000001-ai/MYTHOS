package app.mythos.ai.data

import app.mythos.ai.domain.AiFailure
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Which providers have recently refused to answer, and for how long they are left alone.
 *
 * Every multi-provider router that works in production does this — LiteLLM calls it a cooldown,
 * one-api disables a channel after it fails, OpenRouter demotes the upstream — and the reason is
 * the same: once a provider has said 429 or 500, asking it again on the next message wastes the
 * reader's time and, on a metered key, their quota. The ladder here is ordered by this class, so
 * the provider that answered a minute ago is tried before the one that is currently out of quota.
 *
 * The provider is never *removed*, only moved to the back: a device with one key must still try it
 * rather than refuse to answer at all. Nothing is persisted — a cooldown is a fact about this
 * session, and a restart is exactly when it should be forgotten.
 */
@Singleton
class AiProviderHealth @Inject constructor() {

    private companion object {
        /** A bad key does not fix itself in a minute; check again much later. */
        const val AUTH_COOLDOWN_MS = 15L * 60L * 1000L
        /** No Retry-After given: a short benefit of the doubt. */
        const val QUOTA_COOLDOWN_MS = 2L * 60L * 1000L
        /** 5xx and unreachable hosts are often a blip. */
        const val SERVER_COOLDOWN_MS = 60L * 1000L
        const val NETWORK_COOLDOWN_MS = 30L * 1000L
        /** A provider that keeps failing waits longer, but never forever. */
        const val MAX_COOLDOWN_MS = 15L * 60L * 1000L
    }

    private class State(val until: Long, val attempts: Int, val reason: String)

    private val lock = Any()
    private val states = HashMap<String, State>()

    /** Seconds this provider should be skipped for, or 0 when it is healthy. */
    fun cooldownRemainingSec(providerId: String, now: Long = System.currentTimeMillis()): Long =
        synchronized(lock) {
            val state = states[providerId] ?: return 0
            val left = state.until - now
            if (left <= 0) {
                states.remove(providerId)
                0
            } else {
                (left + 999) / 1000
            }
        }

    fun isCooling(providerId: String): Boolean = cooldownRemainingSec(providerId) > 0

    /**
     * Records a failure that was the provider's fault.
     *
     * A rejected model is not the provider's fault — the same host will happily answer as another
     * model — so those failures deliberately do not cool anything down. Returns the cooldown that
     * was applied, in seconds, or 0 when nothing was recorded.
     */
    fun recordFailure(providerId: String, failure: AiFailure): Long {
        val base = when (failure.kind) {
            AiFailure.Kind.AUTH -> AUTH_COOLDOWN_MS
            AiFailure.Kind.QUOTA -> (failure.retryAfterSec ?: 0L).takeIf { it in 5..3_600L }
                ?.times(1000L) ?: QUOTA_COOLDOWN_MS
            AiFailure.Kind.SERVER -> SERVER_COOLDOWN_MS
            AiFailure.Kind.NETWORK -> NETWORK_COOLDOWN_MS
            AiFailure.Kind.MODEL, AiFailure.Kind.CONFIG, AiFailure.Kind.UNKNOWN -> return 0
        }
        return synchronized(lock) {
            val previous = states[providerId]
            val attempts = (previous?.attempts ?: 0) + 1
            // Repeated failures on the same provider double the wait: 2m, 4m, 8m, then a quarter.
            val grown = (base shl (attempts - 1).coerceIn(0, 4)).coerceAtMost(MAX_COOLDOWN_MS)
            states[providerId] = State(
                until = System.currentTimeMillis() + grown,
                attempts = attempts,
                reason = failure.kind.name,
            )
            (grown + 999) / 1000
        }
    }

    /** An answer clears the history: the provider is trusted again from the next turn. */
    fun recordSuccess(providerId: String) {
        synchronized(lock) { states.remove(providerId) }
    }

    /** Why a provider is being skipped, for the diagnostics sheet. */
    fun reasonFor(providerId: String): String? = synchronized(lock) { states[providerId]?.reason }

    /** Provider ids currently cooling down, longest first. */
    fun cooling(now: Long = System.currentTimeMillis()): List<Pair<String, Long>> = synchronized(lock) {
        states.entries
            .mapNotNull { (id, state) ->
                val left = state.until - now
                if (left > 0) id to (left + 999) / 1000 else null
            }
            .sortedByDescending { it.second }
    }

    /** Forgets every cooldown — the Test button's "try anyway" and a restart both mean this. */
    fun reset() {
        synchronized(lock) { states.clear() }
    }
}
