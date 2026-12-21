package app.mythos.core.sources.remote

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.util.Locale
import java.util.concurrent.ThreadLocalRandom
import kotlin.math.roundToLong

/**
 * Shared pure-Kotlin retry, jitter, and HTTP-200 error-envelope policy.
 * Used across `AddonManifestClient`, `JellyfinClient`, `XtreamClient`, `WebDavClient`,
 * `TmdbClient`, `SkipSegmentsClient`, and `TraktSyncClient` to eliminate synchronized
 * thundering-herd retries and silently swallowed HTTP-200 error payloads.
 */
object RetryPolicy {

    const val DEFAULT_JITTER_FRACTION: Double = 0.15

    private val validEnvelopeKeys = setOf(
        "meta",
        "metas",
        "streams",
        "subtitles",
        "subtitle",
        "data",
        "id",
        "catalogs",
        "resources",
    )

    private val transientKeywords = listOf(
        "timeout",
        "timed out",
        "rate limit",
        "too many requests",
        "temporarily unavailable",
        "service unavailable",
        "bad gateway",
        "gateway timeout",
        "overload",
        "busy",
        "try again",
        "upstream",
        "econnreset",
        "socket hang up",
        "connection reset",
        "502",
        "503",
        "504",
        "520",
        "521",
        "522",
        "523",
        "524",
    )

    /**
     * Applies bounded symmetric jitter (default ±15%) around [baseMs] to prevent
     * synchronized retry waves during burst recovery.
     * Passing `randomUnitDouble = 0.5` yields exact [baseMs]; `0.0` yields `-fraction`; `1.0` yields `+fraction`.
     */
    fun jitterDelayMs(
        baseMs: Long,
        jitterFraction: Double = DEFAULT_JITTER_FRACTION,
        randomUnitDouble: Double = ThreadLocalRandom.current().nextDouble(),
    ): Long {
        if (baseMs <= 0L) return 0L
        val safeFraction = jitterFraction.coerceIn(0.0, 0.5)
        if (safeFraction == 0.0) return baseMs
        val unit = randomUnitDouble.coerceIn(0.0, 1.0)
        val multiplier = 1.0 + ((unit * 2.0) - 1.0) * safeFraction
        val minFloor = minOf(baseMs, 200L)
        return (baseMs.toDouble() * multiplier).roundToLong().coerceAtLeast(minFloor)
    }

    /**
     * Computes backoff for 1-based [retryNumber], honoring [serverRetryAfterMs] as a lower bound
     * and applying bounded jitter to the schedule base when [serverRetryAfterMs] is absent.
     */
    fun computeBackoffMs(
        retryNumber: Int,
        scheduleMs: LongArray,
        serverRetryAfterMs: Long? = null,
        jitterFraction: Double = DEFAULT_JITTER_FRACTION,
        randomUnitDouble: Double = ThreadLocalRandom.current().nextDouble(),
    ): Long {
        if (scheduleMs.isEmpty()) return serverRetryAfterMs?.coerceAtLeast(0L) ?: 0L
        val rawBase = scheduleMs.getOrElse((retryNumber - 1).coerceAtLeast(0)) { scheduleMs.last() }
        val jittered = jitterDelayMs(rawBase, jitterFraction, randomUnitDouble)
        return if (serverRetryAfterMs != null) maxOf(serverRetryAfterMs, jittered) else jittered
    }

    /**
     * Detects broken Stremio-compatible endpoints that return HTTP 200 with ONLY an error JSON
     * envelope (e.g. `{"error":"upstream timeout"}` or `{"err":"rate limit exceeded"}`) and no
     * payload keys (`meta`, `metas`, `streams`, `subtitles`, `data`, `id`, `catalogs`, `resources`).
     */
    fun detectHttp200ErrorMessage(
        rawJson: String,
        json: Json = defaultJson,
    ): String? {
        val trimmed = rawJson.trimStart('\uFEFF', ' ', '\t', '\r', '\n')
        if (!trimmed.startsWith("{")) return null
        val obj = runCatching { json.parseToJsonElement(trimmed) as? JsonObject }.getOrNull() ?: return null
        return detectHttp200ErrorMessage(obj)
    }

    /**
     * Zero-reparse overload for callers that already parsed the response body into a [JsonObject].
     */
    fun detectHttp200ErrorMessage(obj: JsonObject): String? {
        if (obj.keys.any { it.lowercase(Locale.ROOT) in validEnvelopeKeys }) return null
        val errText = listOf("error", "err", "message")
            .firstNotNullOfOrNull { key ->
                val el = obj[key]
                when (el) {
                    is JsonPrimitive -> el.contentOrNull?.trim()?.takeIf { it.isNotEmpty() && !it.equals("null", true) && !it.equals("false", true) }
                    is JsonObject -> (el["message"] as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
                    else -> null
                }
            }
        return errText?.take(200)
    }

    fun isTransientErrorMessage(message: String?): Boolean {
        val clean = message?.trim()?.lowercase(Locale.ROOT) ?: return false
        if (clean.isEmpty()) return false
        return transientKeywords.any { clean.contains(it) }
    }

    private val defaultJson = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }
}
