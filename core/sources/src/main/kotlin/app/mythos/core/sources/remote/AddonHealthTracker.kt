package app.mythos.core.sources.remote

import kotlinx.coroutines.TimeoutCancellationException
import java.io.IOException
import java.net.UnknownHostException
import java.util.concurrent.ConcurrentHashMap
import javax.net.ssl.SSLException

/**
 * Tracks per-addon, per-resource transient failures and HTTP 429 rate-limit cooldowns in memory.
 * - Resource-scoped keys (`catalog`, `meta`, `stream`, `subtitles`) prevent a flaky `/meta/` or
 *   `/stream/` call from skipping that addon's `/catalog/` rails on Home/Discover (and vice versa).
 * - HTTP 429 puts the addon/resource in immediate cooldown (honoring Retry-After, clamped 5s..60s).
 * - Two consecutive transient errors (502/503/504, timeout, dropped socket) apply a soft 15s cooldown
 *   so fallback addons are tried first instead of repeatedly stalling on a struggling host.
 * - HTTP 404 (title missing in that addon) NEVER penalizes addon health.
 * - Any HTTP 2xx success resets failures and cooldown immediately.
 */
class AddonHealthTracker(
    private val clockMs: () -> Long = System::currentTimeMillis,
) {
    private data class HealthState(
        val consecutiveTransientFailures: Int = 0,
        val cooldownUntilMs: Long = 0L,
    )

    private val states = ConcurrentHashMap<String, HealthState>()

    private fun keyOf(addonId: String, resource: String): String =
        if (resource == DEFAULT_RESOURCE) addonId else "$addonId::$resource"

    fun isInCooldown(addonId: String, nowMs: Long = clockMs(), resource: String = DEFAULT_RESOURCE): Boolean {
        val state = states[keyOf(addonId, resource)] ?: return false
        return state.cooldownUntilMs > nowMs
    }

    fun remainingCooldownMs(addonId: String, nowMs: Long = clockMs(), resource: String = DEFAULT_RESOURCE): Long {
        val state = states[keyOf(addonId, resource)] ?: return 0L
        return (state.cooldownUntilMs - nowMs).coerceAtLeast(0L)
    }

    fun recordSuccess(addonId: String, resource: String = DEFAULT_RESOURCE) {
        states.remove(keyOf(addonId, resource))
    }

    fun recordFailure(
        addonId: String,
        error: Throwable?,
        nowMs: Long = clockMs(),
        resource: String = DEFAULT_RESOURCE,
    ) {
        if (error == null) return
        val key = keyOf(addonId, resource)
        val http = error as? AddonHttpException
        if (http != null) {
            when (http.statusCode) {
                429 -> {
                    val waitMs = http.retryAfterMs?.coerceIn(MIN_RATE_LIMIT_COOLDOWN_MS, MAX_RATE_LIMIT_COOLDOWN_MS)
                        ?: DEFAULT_RATE_LIMIT_COOLDOWN_MS
                    states[key] = HealthState(
                        consecutiveTransientFailures = (states[key]?.consecutiveTransientFailures ?: 0) + 1,
                        cooldownUntilMs = nowMs + waitMs,
                    )
                }
                408, 502, 503, 504 -> markTransient(key, nowMs)
                else -> Unit // 400/401/403/404 are endpoint/item issues, not transient server overload.
            }
            return
        }
        val isTimeout = error is TimeoutCancellationException ||
            error.cause is TimeoutCancellationException ||
            error.message?.contains("timed out", ignoreCase = true) == true
        val isTransientIo = error is IOException && error !is UnknownHostException && error !is SSLException
        if (isTimeout || isTransientIo) {
            markTransient(key, nowMs)
        }
    }

    private fun markTransient(key: String, nowMs: Long) {
        states.compute(key) { _, prev ->
            val count = (prev?.consecutiveTransientFailures ?: 0) + 1
            val cooldown = if (count >= TRANSIENT_THRESHOLD) nowMs + TRANSIENT_COOLDOWN_MS else (prev?.cooldownUntilMs ?: 0L)
            HealthState(consecutiveTransientFailures = count, cooldownUntilMs = cooldown)
        }
    }

    fun reset() {
        states.clear()
    }

    companion object {
        const val DEFAULT_RESOURCE = "default"
        const val RESOURCE_CATALOG = "catalog"
        const val RESOURCE_META = "meta"
        const val RESOURCE_STREAM = "stream"
        const val RESOURCE_SUBTITLES = "subtitles"
        const val TRANSIENT_THRESHOLD = 2
        const val TRANSIENT_COOLDOWN_MS = 15_000L
        const val MIN_RATE_LIMIT_COOLDOWN_MS = 5_000L
        const val DEFAULT_RATE_LIMIT_COOLDOWN_MS = 15_000L
        const val MAX_RATE_LIMIT_COOLDOWN_MS = 60_000L
    }
}
