package app.mythos.core.sources.remote

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Quota-safe hedged metadata race:
 * - Starts target #0 immediately.
 * - If #0 answers quickly with a rich response (< [hedgeDelayMs]), NO other target is ever called.
 * - If #0 fails immediately, target #1 launches immediately with zero delay.
 * - If #0 stalls past [hedgeDelayMs], target #1 is launched as a hedge (max [maxActive] in flight)
 *   so a single hanging addon never blocks Details for 9–12s.
 * - If a target returns sparse metadata (e.g. missing clearlogo/backdrop or 0 episodes),
 *   [onPartial] is emitted right away and up to [maxEnrichFallbacks] enrichment fallbacks run
 *   with a tight [enrichTimeoutMs] budget, stopping the instant the merged result satisfies
 *   [isRich] (series with 0 episodes continue hedging until episodes arrive).
 */
object HedgedMetaResolver {

    data class AttemptOutcome<R>(
        val index: Int,
        val value: R?,
        val error: String? = null,
    )

    suspend fun <T, R> resolve(
        targets: List<T>,
        hedgeDelayMs: Long = DEFAULT_HEDGE_DELAY_MS,
        enrichTimeoutMs: Long = DEFAULT_ENRICH_TIMEOUT_MS,
        maxActive: Int = DEFAULT_MAX_ACTIVE,
        maxEnrichFallbacks: Int = DEFAULT_MAX_ENRICH_FALLBACKS,
        isRich: (R) -> Boolean,
        hasEpisodes: (R) -> Boolean,
        mergeEnrich: (primary: R, secondary: R) -> R,
        mergeEpisodes: (primary: R, episodesSource: R) -> R,
        onPartial: suspend (R) -> Unit = {},
        fetch: suspend (T) -> Pair<R?, String?>,
    ): Pair<R?, List<String>> = coroutineScope {
        if (targets.isEmpty()) return@coroutineScope null to emptyList()
        val results = Channel<AttemptOutcome<R>>(capacity = Channel.UNLIMITED)
        val jobs = mutableMapOf<Int, Job>()
        val errors = mutableListOf<String>()
        var nextIndex = 0
        var bestIndex = -1
        var bestValue: R? = null
        var enrichAttempts = 0

        fun launchNext() {
            if (nextIndex >= targets.size) return
            val idx = nextIndex++
            val target = targets[idx]
            jobs[idx] = launch {
                val (value, error) = try {
                    fetch(target)
                } catch (ce: CancellationException) {
                    throw ce
                } catch (t: Throwable) {
                    null to (t.message ?: "failed")
                }
                results.trySend(AttemptOutcome(idx, value, error))
            }
        }

        fun cancelAll() {
            jobs.values.forEach { it.cancel() }
            jobs.clear()
            results.close()
        }

        launchNext()

        try {
            while (jobs.isNotEmpty() || nextIndex < targets.size) {
                val currentBest = bestValue
                val needOnlyEnrichment = currentBest != null && hasEpisodes(currentBest)

                if (needOnlyEnrichment && (isRich(currentBest) || enrichAttempts >= maxEnrichFallbacks)) {
                    break
                }

                // Launch next target immediately when idle, including enrichment fallbacks.
                if (jobs.isEmpty() && nextIndex < targets.size) {
                    launchNext()
                }

                val waitMs = when {
                    needOnlyEnrichment -> enrichTimeoutMs
                    nextIndex < targets.size && jobs.size < maxActive -> hedgeDelayMs
                    else -> null
                }

                val outcome = if (waitMs != null) {
                    withTimeoutOrNull(waitMs) { results.receive() }
                } else {
                    results.receive()
                }

                if (outcome == null) {
                    if (needOnlyEnrichment) {
                        enrichAttempts++
                        if (enrichAttempts >= maxEnrichFallbacks || nextIndex >= targets.size) {
                            // Enrichment budget exhausted or no more fallback addons — return best merged meta.
                            break
                        }
                        if (jobs.size < maxActive) {
                            launchNext()
                        }
                        continue
                    }
                    if (nextIndex < targets.size && jobs.size < maxActive) {
                        launchNext()
                    }
                    continue
                }

                jobs.remove(outcome.index)
                if (outcome.error != null) {
                    errors += outcome.error
                }
                val candidate = outcome.value ?: continue

                if (bestValue == null) {
                    bestValue = candidate
                    bestIndex = outcome.index
                    if (isRich(candidate)) {
                        break
                    }
                    onPartial(candidate)
                    if (hasEpisodes(candidate) && jobs.isEmpty() && nextIndex < targets.size && enrichAttempts < maxEnrichFallbacks) {
                        launchNext()
                    }
                    continue
                }

                val prev = bestValue
                val prevHasEps = hasEpisodes(prev)
                val candHasEps = hasEpisodes(candidate)

                if (!prevHasEps && candHasEps) {
                    val merged = mergeEpisodes(prev, candidate)
                    bestValue = merged
                    bestIndex = minOf(bestIndex, outcome.index)
                    if (isRich(merged) || enrichAttempts >= maxEnrichFallbacks) {
                        break
                    }
                    onPartial(merged)
                    continue
                }

                if (prevHasEps && enrichAttempts < maxEnrichFallbacks) {
                    enrichAttempts++
                    val merged = if (outcome.index < bestIndex) {
                        mergeEnrich(candidate, prev)
                    } else {
                        mergeEnrich(prev, candidate)
                    }
                    bestValue = merged
                    bestIndex = minOf(bestIndex, outcome.index)
                    if (isRich(merged) || enrichAttempts >= maxEnrichFallbacks) {
                        break
                    }
                    onPartial(merged)
                    continue
                }

                if (!prevHasEps && !candHasEps) {
                    val merged = if (outcome.index < bestIndex) {
                        mergeEnrich(candidate, prev)
                    } else {
                        mergeEnrich(prev, candidate)
                    }
                    bestValue = merged
                    bestIndex = minOf(bestIndex, outcome.index)
                    onPartial(merged)
                    continue
                }
            }
        } finally {
            cancelAll()
        }

        bestValue to errors.toList()
    }

    const val DEFAULT_HEDGE_DELAY_MS = 3_200L
    const val BACKGROUND_HEDGE_DELAY_MS = 5_000L
    const val DEFAULT_ENRICH_TIMEOUT_MS = 12_500L
    const val DEFAULT_MAX_ACTIVE = 2
    const val DEFAULT_MAX_ENRICH_FALLBACKS = 4
}
