package app.mythos.core.sources.remote

import app.mythos.core.model.AddonCatalogExtra
import app.mythos.core.model.AddonCatalogSpec
import app.mythos.core.model.AddonManifest
import app.mythos.core.model.AddonResourceSpec
import app.mythos.core.model.ArtworkPolicy
import app.mythos.core.model.CastMember
import app.mythos.core.model.Episode
import app.mythos.core.model.HdrFormat
import app.mythos.core.model.MediaItem
import app.mythos.core.model.MediaKind
import app.mythos.core.model.PosterShape
import app.mythos.core.model.Season
import app.mythos.core.model.SourceReleaseType
import app.mythos.core.model.StreamCandidate
import app.mythos.core.model.VideoCodec
import app.mythos.core.model.VideoResolution
import app.mythos.core.network.isTransientTransportFailure
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.security.MessageDigest
import java.util.Locale

private class TransientEmptyBodyException(message: String) : IllegalStateException(message)
private class TransientEnvelopeException(message: String) : IllegalStateException(message)

/**
 * Typed HTTP error carrying exact status code and optional parsed `Retry-After` delay
 * so repositories can cool down rate-limited addons without brittle message parsing.
 */
class AddonHttpException(
    val statusCode: Int,
    val retryAfterMs: Long? = null,
    message: String = "HTTP $statusCode",
) : IllegalStateException(message)

@Serializable
data class StremioManifestBehaviorHintsDto(
    val configurable: Boolean = false,
    val configurationRequired: Boolean = false,
    val p2p: Boolean = false,
)

@Serializable
data class StremioManifestDto(
    val id: String,
    val name: String,
    val version: String = "1.0.0",
    val description: String = "",
    val logo: String? = null,
    val background: String? = null,
    val types: List<String> = emptyList(),
    val idPrefixes: List<String> = emptyList(),
    val resources: List<JsonElement> = emptyList(),
    val catalogs: List<StremioCatalogDto> = emptyList(),
    val behaviorHints: StremioManifestBehaviorHintsDto? = null,
)

@Serializable
data class StremioCatalogDto(
    val id: String,
    val type: String,
    val name: String = "",
    val extra: List<StremioCatalogExtraDto> = emptyList(),
    val extraSupported: List<String> = emptyList(),
    val extraRequired: List<String> = emptyList(),
    val genres: List<String> = emptyList(),
)

@Serializable
data class StremioCatalogExtraDto(
    val name: String,
    val isRequired: Boolean = false,
    val options: List<String> = emptyList(),
)

@Serializable
data class AddonCatalogResponse(
    val metas: List<AddonMetaDto> = emptyList(),
)

@Serializable
data class AddonMetaEnvelope(
    val meta: AddonMetaDto? = null,
)

@Serializable
data class AddonVideoDto(
    val id: String = "",
    val season: JsonElement? = null,
    val episode: JsonElement? = null,
    val number: JsonElement? = null,
    val name: String? = null,
    val title: String? = null,
    val overview: String? = null,
    val description: String? = null,
    val thumbnail: String? = null,
    val released: String? = null,
    val firstAired: String? = null,
    val runtime: JsonElement? = null,
    val rating: JsonElement? = null,
)

@Serializable
data class AddonLinkDto(
    val name: String = "",
    val category: String = "",
    val url: String = "",
)

@Serializable
data class AddonTrailerDto(
    val source: String? = null,
    val type: String? = null,
)

@Serializable
data class AddonTrailerStreamDto(
    val title: String? = null,
    val ytId: String? = null,
)

@Serializable
data class AddonMetaDto(
    val id: String,
    val type: String = "movie",
    val name: String,
    val originalTitle: String? = null,
    val originalName: String? = null,
    val tagline: String? = null,
    val description: String = "",
    val poster: String? = null,
    val posterShape: String? = null,
    val background: String? = null,
    val logo: String? = null,
    val releaseInfo: JsonElement? = null,
    val year: JsonElement? = null,
    val runtime: JsonElement? = null,
    val imdbRating: JsonElement? = null,
    val certification: String? = null,
    val ageRating: String? = null,
    val status: String? = null,
    val country: JsonElement? = null,
    val language: JsonElement? = null,
    val awards: String? = null,
    val genres: List<String> = emptyList(),
    val genre: List<String> = emptyList(),
    val cast: JsonElement? = null,
    val director: JsonElement? = null,
    val writer: JsonElement? = null,
    val writers: JsonElement? = null,
    val links: List<AddonLinkDto> = emptyList(),
    val trailers: List<AddonTrailerDto> = emptyList(),
    val trailerStreams: List<AddonTrailerStreamDto> = emptyList(),
    val app_extras: JsonElement? = null,
    val videos: List<AddonVideoDto> = emptyList(),
)

@Serializable
data class AddonStreamResponse(
    val streams: List<AddonStreamDto> = emptyList(),
)

@Serializable
data class AddonProxyHeadersDto(
    val request: Map<String, String> = emptyMap(),
)

@Serializable
data class AddonStreamBehaviorHintsDto(
    val notWebReady: Boolean? = null,
    val bingeGroup: String? = null,
    val filename: String? = null,
    val videoSize: Long? = null,
    val proxyHeaders: AddonProxyHeadersDto? = null,
)

/**
 * Stremio v3 compliant stream DTO.
 * Supports direct HTTP/HLS `url` + `behaviorHints.proxyHeaders.request`,
 * external deep-link `externalUrl`, `title` / `description`, and safely flags P2P `infoHash`
 * without executing any torrent swarm.
 */
@Serializable
data class AddonStreamDto(
    val id: String? = null,
    val url: String? = null,
    val externalUrl: String? = null,
    val infoHash: String? = null,
    val fileIdx: Int? = null,
    val ytId: String? = null,
    val title: String? = null,
    val description: String? = null,
    val name: String? = null,
    val resolution: String? = null,
    val headers: Map<String, String> = emptyMap(),
    val behaviorHints: AddonStreamBehaviorHintsDto? = null,
    val subtitles: List<AddonSubtitleDto> = emptyList(),
)

@Serializable
data class AddonSubtitlesResponse(
    val subtitles: List<AddonSubtitleDto> = emptyList(),
)

@Serializable
data class AddonSubtitleDto(
    val id: String? = null,
    val url: String = "",
    val lang: String = "und",
    val language: String? = null,
    val languageCode: String? = null,
    val locale: String? = null,
    val label: String? = null,
    val subtitleFileName: String? = null,
)

data class AddonExternalLink(
    val name: String,
    val label: String,
    val externalUrl: String,
)

data class AddonStreamBundle(
    val directPlayable: List<StreamCandidate> = emptyList(),
    val externalLinks: List<AddonExternalLink> = emptyList(),
    val skippedP2pHashes: List<String> = emptyList(),
)

data class AddonDiagnosticStep(
    val step: String,
    val passed: Boolean,
    val detail: String,
)

/**
 * Stremio v3 HTTP(S) JSON addon client aligned with NuvioMobile-Enhanced.
 * Handles polymorphic `resources` (strings and `{name, types, idPrefixes}` objects),
 * `extra` definitions, `meta` + `videos` episodes, `stream` + `proxyHeaders`, and `subtitles`.
 */
class AddonManifestClient(
    private val httpClient: HttpClient,
    private val manifestUrl: String,
    private val json: Json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    },
) {
    private val rootUrl: String
        get() = endpointParts(manifestUrl).first

    private val manifestQuery: String
        get() = endpointParts(manifestUrl).second

    private fun buildUrl(resourcePath: String): String {
        val base = "$rootUrl/${resourcePath.trimStart('/')}"
        return if (manifestQuery.isNotBlank()) "$base?$manifestQuery" else base
    }

    private data class ParsedJsonResponse(val raw: String, val rootObject: JsonObject?)

    private suspend fun executeJsonGetOnce(
        url: String,
        label: String,
        forceRefresh: Boolean,
        isRetry: Boolean,
        canRetry: Boolean,
    ): Pair<ParsedJsonResponse?, Long?> {
        val resp = httpClient.get(url) {
            header(HttpHeaders.Accept, "application/json")
            header(HttpHeaders.UserAgent, DEFAULT_USER_AGENT)
            if (forceRefresh || isRetry || label == "Meta") {
                header(HttpHeaders.CacheControl, "no-cache")
            }
        }
        if (!resp.status.isSuccess()) {
            val code = resp.status.value
            val retryAfterMs = parseRetryAfterMs(resp.headers[HttpHeaders.RetryAfter])
            if (canRetry) {
                val backoffMs = computeRetryDelayMs(code, retryAfterMs)
                if (backoffMs != null) return null to backoffMs
            }
            throw AddonHttpException(code, retryAfterMs, "$label HTTP $code")
        }
        val body = resp.bodyAsText()
        ensureJsonResponseBody(body, resp.contentType(), label)
        // Parse the JSON object once and reuse it for both error-envelope detection and payload parsing.
        val trimmed = body.trimStart('\uFEFF', ' ', '\t', '\r', '\n')
        val rootObj = if (trimmed.startsWith("{")) {
            runCatching { json.parseToJsonElement(trimmed) as? JsonObject }.getOrNull()
        } else {
            null
        }
        val envError = if (rootObj != null) {
            RetryPolicy.detectHttp200ErrorMessage(rootObj)
        } else {
            null
        }
        if (envError != null) {
            if (RetryPolicy.isTransientErrorMessage(envError)) {
                throw TransientEnvelopeException("$label transient error: $envError")
            }
            throw IllegalStateException("$label error: $envError")
        }
        return ParsedJsonResponse(body, rootObj) to null
    }

    private fun backoffDelayForAttempt(retryNumber: Int, serverRetryAfterMs: Long? = null): Long =
        RetryPolicy.computeBackoffMs(
            retryNumber = retryNumber,
            scheduleMs = RETRY_BACKOFF_MS,
            serverRetryAfterMs = serverRetryAfterMs,
        )

    private fun hasBudgetForRetry(startMs: Long, delayMs: Long, totalTimeoutMs: Long): Boolean {
        if (totalTimeoutMs <= 0L) return true
        val elapsedMs = (System.nanoTime() - startMs) / 1_000_000L
        return elapsedMs + delayMs + MIN_RETRY_REMAINING_BUDGET_MS <= totalTimeoutMs
    }

    private suspend fun fetchJsonResponse(
        url: String,
        label: String,
        forceRefresh: Boolean = false,
        attemptTimeoutMs: Long = 0L,
        totalTimeoutMs: Long = 0L,
    ): ParsedJsonResponse {
        val startNs = System.nanoTime()
        var attempt = 0
        var emptyBodyRetries = 0
        while (true) {
            try {
                val remainingMs = if (totalTimeoutMs > 0L) {
                    val elapsedMs = (System.nanoTime() - startNs) / 1_000_000L
                    (totalTimeoutMs - elapsedMs).coerceAtLeast(1_000L)
                } else {
                    Long.MAX_VALUE
                }
                val effectiveTimeoutMs = when {
                    attemptTimeoutMs > 0L && totalTimeoutMs > 0L -> minOf(attemptTimeoutMs, remainingMs)
                    attemptTimeoutMs > 0L -> attemptTimeoutMs
                    totalTimeoutMs > 0L -> remainingMs
                    else -> 0L
                }
                val (parsed, retryDelayMs) = if (effectiveTimeoutMs > 0L) {
                    withTimeout(effectiveTimeoutMs) {
                        executeJsonGetOnce(
                            url = url,
                            label = label,
                            forceRefresh = forceRefresh,
                            isRetry = attempt > 0,
                            canRetry = attempt < MAX_TRANSIENT_RETRIES,
                        )
                    }
                } else {
                    executeJsonGetOnce(
                        url = url,
                        label = label,
                        forceRefresh = forceRefresh,
                        isRetry = attempt > 0,
                        canRetry = attempt < MAX_TRANSIENT_RETRIES,
                    )
                }
                if (parsed != null) return parsed
                val nextRetry = attempt + 1
                val delayMs = backoffDelayForAttempt(nextRetry, retryDelayMs)
                if (attempt >= MAX_TRANSIENT_RETRIES || !hasBudgetForRetry(startNs, delayMs, totalTimeoutMs)) {
                    throw IllegalStateException("$label transient failure after ${attempt + 1} attempts")
                }
                attempt = nextRetry
                delay(delayMs)
            } catch (te: TimeoutCancellationException) {
                val nextRetry = attempt + 1
                val delayMs = backoffDelayForAttempt(nextRetry)
                if (attempt < MAX_TRANSIENT_RETRIES && effectiveTimeoutAllowed(attemptTimeoutMs, totalTimeoutMs) && hasBudgetForRetry(startNs, delayMs, totalTimeoutMs)) {
                    attempt = nextRetry
                    delay(delayMs)
                    continue
                }
                throw te
            } catch (ce: CancellationException) {
                throw ce
            } catch (http: AddonHttpException) {
                throw http
            } catch (empty: TransientEmptyBodyException) {
                val nextRetry = attempt + 1
                val delayMs = backoffDelayForAttempt(nextRetry)
                if (emptyBodyRetries < 2 && attempt < MAX_TRANSIENT_RETRIES && hasBudgetForRetry(startNs, delayMs, totalTimeoutMs)) {
                    emptyBodyRetries += 1
                    attempt = nextRetry
                    delay(delayMs)
                    continue
                }
                throw empty
            } catch (env: TransientEnvelopeException) {
                val nextRetry = attempt + 1
                val delayMs = backoffDelayForAttempt(nextRetry)
                if (attempt < MAX_TRANSIENT_RETRIES && hasBudgetForRetry(startNs, delayMs, totalTimeoutMs)) {
                    attempt = nextRetry
                    delay(delayMs)
                    continue
                }
                throw env
            } catch (t: Throwable) {
                val nextRetry = attempt + 1
                val delayMs = backoffDelayForAttempt(nextRetry)
                if (attempt < MAX_TRANSIENT_RETRIES && isRetryableIoFailure(t) && hasBudgetForRetry(startNs, delayMs, totalTimeoutMs)) {
                    attempt = nextRetry
                    delay(delayMs)
                    continue
                }
                throw t
            }
        }
    }

    private fun effectiveTimeoutAllowed(attemptTimeoutMs: Long, totalTimeoutMs: Long): Boolean =
        attemptTimeoutMs > 0L || totalTimeoutMs > 0L

    private inline fun <T> suspendCatching(block: () -> T): Result<T> = try {
        Result.success(block())
    } catch (te: TimeoutCancellationException) {
        Result.failure(Exception("Addon timed out", te))
    } catch (ce: CancellationException) {
        throw ce
    } catch (t: Throwable) {
        Result.failure(t)
    }

    suspend fun fetchManifest(forceRefresh: Boolean = false): Result<AddonManifest> = suspendCatching {
        val clean = normalizeManifestUrl(manifestUrl)
        require(isSupportedAddonScheme(clean)) { "Addon manifest URL must start with http:// or https://" }
        val resp = fetchJsonResponse(
            clean,
            label = "Manifest",
            forceRefresh = forceRefresh,
            attemptTimeoutMs = MANIFEST_ATTEMPT_TIMEOUT_MS,
            totalTimeoutMs = MANIFEST_TOTAL_TIMEOUT_MS,
        )
        val root = resp.rootObject ?: throw IllegalArgumentException("Manifest must be a JSON object")
        parseManifestObject(root, manifestUrl = clean)
    }

    suspend fun fetchCatalog(
        type: String,
        catalogId: String,
        searchQuery: String? = null,
        genre: String? = null,
        skip: Int = 0,
        sourceId: String = rootUrl,
        sourceName: String = "",
        forceRefresh: Boolean = false,
    ): Result<List<MediaItem>> = suspendCatching {
        val extras = buildList {
            if (!searchQuery.isNullOrBlank()) {
                add("search=${encodeAddonPathSegment(searchQuery.trim())}")
            }
            if (!genre.isNullOrBlank()) {
                add("genre=${encodeAddonPathSegment(genre.trim())}")
            }
            if (skip > 0) {
                add("skip=$skip")
            }
        }
        val extraPath = if (extras.isNotEmpty()) "/${extras.joinToString("&")}" else ""
        val cleanType = normalizeAddonType(type)
        val cleanCatalogId = catalogId.trim()
        val encodedType = encodeAddonPathSegment(cleanType)
        val encodedCatalogId = encodeAddonPathSegment(cleanCatalogId)
        val url = buildUrl("catalog/$encodedType/$encodedCatalogId$extraPath.json")
        // Per-attempt timeout lets retries switch to a fresh socket if an earlier keep-alive stalls.
        val resp = fetchJsonResponse(
            url,
            label = "Catalog",
            forceRefresh = forceRefresh,
            attemptTimeoutMs = CATALOG_TIMEOUT_MS,
            totalTimeoutMs = CATALOG_TOTAL_TIMEOUT_MS,
        )
        val root = resp.rootObject ?: throw IllegalStateException("Malformed catalog JSON")
        parseCatalogObject(root, sourceId, sourceName, manifestUrl = manifestUrl)
    }

    suspend fun fetchMeta(
        type: String,
        id: String,
        sourceId: String = rootUrl,
        sourceName: String = "",
        forceRefresh: Boolean = false,
    ): Result<MediaItem> = suspendCatching {
        val cleanId = id.trim()
        val cleanType = normalizeAddonType(type, cleanId)
        val encodedType = encodeAddonPathSegment(cleanType)
        val encodedId = encodeAddonPathSegment(cleanId)
        val resp = fetchJsonResponse(
            buildUrl("meta/$encodedType/$encodedId.json"),
            label = "Meta",
            forceRefresh = forceRefresh,
            attemptTimeoutMs = META_TIMEOUT_MS,
            totalTimeoutMs = META_TOTAL_TIMEOUT_MS,
        )
        val root = resp.rootObject ?: throw IllegalStateException("Malformed meta JSON")
        parseMetaEnvelopeObject(root, sourceId, sourceName, manifestUrl = manifestUrl)
            ?: throw IllegalStateException("No metadata returned for $cleanId")
    }

    suspend fun fetchStreamBundle(
        type: String,
        id: String,
        addonName: String,
        providerId: String = rootUrl,
        forceRefresh: Boolean = false,
    ): Result<AddonStreamBundle> = suspendCatching {
        val cleanId = id.trim()
        val cleanType = normalizeAddonType(type, cleanId)
        val encodedType = encodeAddonPathSegment(cleanType)
        val encodedId = encodeAddonPathSegment(cleanId)
        val resp = fetchJsonResponse(
            buildUrl("stream/$encodedType/$encodedId.json"),
            label = "Stream",
            forceRefresh = forceRefresh,
            attemptTimeoutMs = STREAM_ATTEMPT_TIMEOUT_MS,
            totalTimeoutMs = STREAM_TOTAL_TIMEOUT_MS,
        )
        val root = resp.rootObject ?: throw IllegalStateException("Malformed stream JSON")
        parseStreamsObject(root, providerId, addonName, manifestUrl = manifestUrl)
    }

    suspend fun fetchStreams(
        type: String,
        id: String,
        addonName: String,
        providerId: String = rootUrl,
        forceRefresh: Boolean = false,
    ): Result<List<StreamCandidate>> =
        fetchStreamBundle(type, id, addonName, providerId, forceRefresh).map { it.directPlayable }

    suspend fun fetchSubtitles(
        type: String,
        id: String,
        filename: String? = null,
        videoSize: Long? = null,
        forceRefresh: Boolean = false,
    ): Result<List<AddonSubtitleDto>> = suspendCatching {
        val cleanId = id.trim()
        val cleanType = normalizeAddonType(type, cleanId)
        val encodedType = encodeAddonPathSegment(cleanType)
        val encodedId = encodeAddonPathSegment(cleanId)
        val extras = buildList {
            videoSize?.takeIf { it > 0L }?.let { add("videoSize=$it") }
            filename?.trim()?.takeIf { it.isNotEmpty() }?.let { add("filename=${encodeAddonPathSegment(it)}") }
        }
        val path = if (extras.isEmpty()) {
            "subtitles/$encodedType/$encodedId.json"
        } else {
            "subtitles/$encodedType/$encodedId/${extras.joinToString("&")}.json"
        }
        val resp = fetchJsonResponse(
            buildUrl(path),
            label = "Subtitles",
            forceRefresh = forceRefresh,
            attemptTimeoutMs = SUBTITLES_ATTEMPT_TIMEOUT_MS,
            totalTimeoutMs = SUBTITLES_TOTAL_TIMEOUT_MS,
        )
        val root = resp.rootObject ?: throw IllegalStateException("Malformed subtitles JSON")
        parseSubtitleListFromElement(root["subtitles"], manifestUrl = manifestUrl)
    }

    suspend fun runDiagnostics(): List<AddonDiagnosticStep> {
        val steps = mutableListOf<AddonDiagnosticStep>()
        val normalized = normalizeManifestUrl(manifestUrl)
        val isSupported = isSupportedAddonScheme(normalized)
        val isHttps = normalized.startsWith("https://", ignoreCase = true)
        steps += AddonDiagnosticStep(
            step = "HTTP(S) & Sandbox Gate",
            passed = isSupported,
            detail = when {
                isHttps -> "HTTPS verified; JSON-only parser active"
                isSupported -> "HTTP LAN/custom endpoint allowed; JSON-only parser active"
                else -> "Blocked: manifest URL must start with http:// or https://"
            },
        )
        if (!isSupported) return steps

        val manifest = fetchManifest(forceRefresh = true).getOrElse { err ->
            steps += AddonDiagnosticStep("Manifest Fetch", false, err.message ?: "Request failed")
            return steps
        }
        steps += AddonDiagnosticStep(
            step = "Manifest Fetch",
            passed = true,
            detail = "${manifest.name} v${manifest.version} (${manifest.catalogs.size} catalog(s), resources: ${manifest.resources.joinToString(", ")})",
        )

        val streamSpec = manifest.resourceSpecs.firstOrNull { it.name.equals("stream", ignoreCase = true) }
        if (streamSpec != null) {
            val prefixes = streamSpec.idPrefixes.ifEmpty { manifest.idPrefixes }
            val types = streamSpec.types.ifEmpty { manifest.types }
            val cfgNote = if (manifest.configurationRequired) " · Configuration required before streams return" else ""
            val p2pNote = if (manifest.isP2p) " · P2P/torrent addon (needs debrid or direct HTTP URLs)" else ""
            steps += AddonDiagnosticStep(
                step = "Stream Capability",
                passed = !manifest.configurationRequired,
                detail = "types=${types.ifEmpty { listOf("any") }.joinToString("/")} · prefixes=${prefixes.ifEmpty { listOf("any") }.joinToString("/")}$cfgNote$p2pNote",
            )
        }

        val firstCatalog = manifest.catalogs.firstOrNull { !it.requiresExtra() }
        if (firstCatalog != null) {
            val catalogResult = fetchCatalog(firstCatalog.type, firstCatalog.id, forceRefresh = true)
            steps += if (catalogResult.isSuccess) {
                val items = catalogResult.getOrDefault(emptyList())
                AddonDiagnosticStep("Catalog Probe", true, "Loaded ${items.size} items from ${firstCatalog.name}")
            } else {
                AddonDiagnosticStep("Catalog Probe", false, catalogResult.exceptionOrNull()?.message ?: "Failed")
            }
        }
        return steps
    }

    private fun AddonMetaDto.toMediaItem(sourceId: String, sourceName: String): MediaItem =
        parseMetaDto(this, sourceId, sourceName)

    companion object {
        const val DEFAULT_USER_AGENT = "MYTHOS-Android/1.8.23 (Stremio-Addon-Client)"
        private const val MAX_TRANSIENT_RETRIES = 2
        private const val TRANSIENT_IO_RETRY_DELAY_MS = 250L
        private val RETRY_BACKOFF_MS = longArrayOf(250L, 650L)
        private const val MIN_RETRY_REMAINING_BUDGET_MS = 2_000L
        private const val MAX_INLINE_RETRY_DELAY_MS = 1_500L
        private const val MAX_RETRY_AFTER_CAP_MS = 60_000L

        // Bounded per-attempt + total budgets (balanced between v1.8.15 snappiness and transient retries).
        private const val MANIFEST_ATTEMPT_TIMEOUT_MS = 8_000L
        private const val MANIFEST_TOTAL_TIMEOUT_MS = 18_000L
        private const val CATALOG_TIMEOUT_MS = 8_000L
        private const val CATALOG_TOTAL_TIMEOUT_MS = 20_000L
        private const val META_TIMEOUT_MS = 9_000L
        private const val META_TOTAL_TIMEOUT_MS = 22_000L
        private const val STREAM_ATTEMPT_TIMEOUT_MS = 14_000L
        private const val STREAM_TOTAL_TIMEOUT_MS = 28_000L
        private const val SUBTITLES_ATTEMPT_TIMEOUT_MS = 7_000L
        private const val SUBTITLES_TOTAL_TIMEOUT_MS = 15_000L

        /**
         * Preserves valid lowercase Stremio resource types (including `tv`, `movie`, `series`, `anime`)
         * while repairing uppercase/whitespace inputs before encoding into URL paths.
         */
        fun normalizeAddonType(rawType: String, mediaId: String = ""): String {
            val clean = rawType.trim().lowercase(Locale.ROOT)
            return if (clean.isNotEmpty()) clean else MetaCachePolicy.normalizeRouteMediaType("", mediaId)
        }

        fun parseRetryAfterMs(headerValue: String?): Long? {
            val clean = headerValue?.trim()?.takeIf { it.isNotEmpty() } ?: return null
            val seconds = clean.toLongOrNull() ?: return null
            if (seconds < 0L) return null
            return (seconds * 1_000L).coerceAtMost(MAX_RETRY_AFTER_CAP_MS)
        }

        fun isRetryableHttpStatus(statusCode: Int): Boolean =
            statusCode == 408 ||
                statusCode == 429 ||
                statusCode == 502 ||
                statusCode == 503 ||
                statusCode == 504 ||
                statusCode in 520..524

        /**
         * Returns the inline retry wait in milliseconds, or `null` when the caller should fail fast
         * (e.g. non-retryable HTTP code, or a `429` whose `Retry-After` exceeds [MAX_INLINE_RETRY_DELAY_MS]).
         */
        fun computeRetryDelayMs(statusCode: Int, retryAfterMs: Long?): Long? = when (statusCode) {
            429 -> {
                if (retryAfterMs != null && retryAfterMs > MAX_INLINE_RETRY_DELAY_MS) null
                else (retryAfterMs ?: 800L).coerceIn(300L, MAX_INLINE_RETRY_DELAY_MS)
            }
            408, 502, 503, 504, 520, 521, 522, 523, 524 -> TRANSIENT_IO_RETRY_DELAY_MS
            else -> null
        }

        fun isRetryableIoFailure(t: Throwable): Boolean = isTransientTransportFailure(t)
        private val idEpisodeRegex = Regex("""^.+?:(\d+):(\d+)$""")
        private val idSingleEpisodeRegex = Regex("""^(?:kitsu|mal|anilist|anidb):[^:]+:(\d+)$""", RegexOption.IGNORE_CASE)
        private val schemeRegex = Regex("""^[a-zA-Z][a-zA-Z0-9+.-]*://""")

        fun isSupportedAddonScheme(url: String): Boolean {
            val clean = url.trim()
            return clean.startsWith("https://", ignoreCase = true) ||
                clean.startsWith("http://", ignoreCase = true)
        }

        /**
         * Stable short hash used strictly to disambiguate multiple installed configs that share
         * the same `manifest.id` (e.g. two AIOStreams / Comet / Torrentio URLs).
         */
        fun resolveAddonInstanceId(
            manifestId: String,
            manifestUrl: String,
            existingIdByUrl: Map<String, String>,
            takenIds: Set<String>,
        ): String {
            existingIdByUrl[manifestUrl]?.let { return it }
            if (manifestId !in takenIds) return manifestId
            val digest = MessageDigest.getInstance("SHA-256")
                .digest(manifestUrl.toByteArray(Charsets.UTF_8))
            val suffix = buildString(10) {
                for (i in 0 until 5) {
                    val b = digest[i].toInt() and 0xFF
                    append(ADDON_URL_HEX[b shr 4])
                    append(ADDON_URL_HEX[b and 0x0F])
                }
            }.lowercase(Locale.ROOT)
            return "$manifestId::$suffix"
        }

        private fun encodeUnsafePathChars(path: String): String =
            path.replace("|", "%7C").replace(" ", "%20")

        fun normalizeManifestUrl(input: String): String {
            val withoutFrag = input.trim().substringBefore('#')
            val upgraded = when {
                withoutFrag.startsWith("stremio://", ignoreCase = true) ||
                    withoutFrag.startsWith("nuvio://", ignoreCase = true) ->
                    "https://" + withoutFrag.substringAfter("://")
                withoutFrag.isNotEmpty() && !schemeRegex.containsMatchIn(withoutFrag) ->
                    "https://$withoutFrag"
                else -> withoutFrag
            }
            val rawPathPart = upgraded.substringBefore('?').trimEnd('/')
            val pathPart = encodeUnsafePathChars(rawPathPart)
            val queryPart = if ('?' in upgraded) upgraded.substringAfter('?') else ""
            val manifestPath = if (pathPart.endsWith("/manifest.json", ignoreCase = true)) {
                pathPart
            } else {
                "$pathPart/manifest.json"
            }
            return if (queryPart.isNotBlank()) "$manifestPath?$queryPart" else manifestPath
        }

        private fun ensureJsonResponseBody(rawBody: String, contentType: ContentType?, label: String) {
            val head = rawBody.trimStart('\uFEFF', ' ', '\t', '\r', '\n')
            if (head.isEmpty()) {
                throw TransientEmptyBodyException("$label returned an empty response")
            }
            val isHtmlType = contentType?.let {
                it.contentType.equals("text", ignoreCase = true) && it.contentSubtype.equals("html", ignoreCase = true)
            } == true
            val headLower = head.take(160).lowercase(Locale.ROOT)
            if (
                isHtmlType ||
                headLower.startsWith("<!doctype html") ||
                headLower.startsWith("<html") ||
                headLower.startsWith("<head") ||
                headLower.startsWith("<?xml")
            ) {
                throw IllegalStateException("$label returned HTML instead of JSON (endpoint may be deprecated, blocked, or need /configure)")
            }
            if (!head.startsWith("{") && !head.startsWith("[")) {
                throw IllegalStateException("$label returned non-JSON content")
            }
            val tail = rawBody.trimEnd(' ', '\t', '\r', '\n')
            if (
                (head.startsWith("{") && !tail.endsWith("}")) ||
                (head.startsWith("[") && !tail.endsWith("]"))
            ) {
                throw TransientEmptyBodyException("$label returned a truncated JSON response")
            }
        }

        private const val ADDON_URL_HEX = "0123456789ABCDEF"

        /**
         * Exact Nuvio `AddonTransportUrls.encodeAddonPathSegment()`:
         * RFC 3986 path-segment encoding (`:` -> `%3A`, space -> `%20`, unreserved kept literal)
         * so strict Stremio v3 routers (Cloudflare/Nginx/Hono/Go) match `meta/`, `stream/`, `subtitles/`.
         */
        fun encodeAddonPathSegment(segment: String): String = buildString(segment.length) {
            segment.encodeToByteArray().forEach { byte ->
                val value = byte.toInt() and 0xFF
                val char = value.toChar()
                if (
                    char in 'a'..'z' ||
                    char in 'A'..'Z' ||
                    char in '0'..'9' ||
                    char == '-' ||
                    char == '_' ||
                    char == '.' ||
                    char == '~'
                ) {
                    append(char)
                } else {
                    append('%')
                    append(ADDON_URL_HEX[value shr 4])
                    append(ADDON_URL_HEX[value and 0x0F])
                }
            }
        }

        fun configureUrl(manifestUrl: String): String {
            val (rootPath, queryPart) = endpointParts(manifestUrl)
            val base = "$rootPath/configure"
            return if (queryPart.isNotBlank()) "$base?$queryPart" else base
        }

        fun endpointParts(manifestUrl: String): Pair<String, String> {
            val normalized = normalizeManifestUrl(manifestUrl)
            val pathPart = normalized.substringBefore('?')
            val queryPart = if ('?' in normalized) normalized.substringAfter('?') else ""
            val rootPath = if (pathPart.endsWith("/manifest.json", ignoreCase = true)) {
                pathPart.dropLast("/manifest.json".length)
            } else {
                pathPart
            }.trimEnd('/')
            return rootPath to queryPart
        }

        private fun String?.cleanHttpUrl(manifestUrl: String = ""): String? {
            val trimmed = this?.trim() ?: return null
            if (trimmed.isEmpty() || trimmed.equals("null", true) || trimmed.equals("false", true)) return null
            return when {
                trimmed.startsWith("https://", ignoreCase = true) || trimmed.startsWith("http://", ignoreCase = true) -> trimmed
                trimmed.startsWith("//") -> "https:$trimmed"
                trimmed.startsWith("data:", ignoreCase = true) -> null
                manifestUrl.isNotBlank() && !trimmed.contains("://") -> resolveAgainstManifest(trimmed, manifestUrl)
                else -> null
            }
        }

        private fun String?.cleanImageUrl(
            @Suppress("UNUSED_PARAMETER") unusedSize: String,
            manifestUrl: String = "",
        ): String? = cleanHttpUrl(manifestUrl)

        /**
         * Resolves TMDB-specific `*_path` JSON keys returned by user-installed TMDB addons
         * (e.g. `backdrop_path: "/abc.jpg"`, `still_path: "/ep.jpg"`, `profile_path: "/actor.jpg"`).
         * Makes zero API calls — purely turns a relative TMDB CDN path already supplied by the addon into HTTPS.
         */
        private fun String?.cleanTmdbPathOrUrl(size: String, manifestUrl: String = ""): String? {
            val trimmed = this?.trim() ?: return null
            if (trimmed.isEmpty() || trimmed.equals("null", true) || trimmed.equals("false", true)) return null
            if (trimmed.startsWith("https://", ignoreCase = true) || trimmed.startsWith("http://", ignoreCase = true)) {
                return trimmed
            }
            if (trimmed.startsWith("//")) return "https:$trimmed"
            if (trimmed.startsWith("/") && !trimmed.startsWith("//")) {
                return "https://image.tmdb.org/t/p/$size$trimmed"
            }
            return cleanHttpUrl(manifestUrl)
        }

        private fun JsonElement?.asTrimmedString(): String? = when (this) {
            is JsonPrimitive -> {
                if (this.isString) contentOrNull?.trim()?.takeIf { it.isNotEmpty() && !it.equals("null", true) }
                else {
                    val raw = contentOrNull?.trim()
                    raw?.takeIf { it.isNotEmpty() && !it.equals("null", true) && !it.equals("false", true) && !it.equals("true", true) }
                }
            }
            else -> null
        }

        private fun JsonElement?.asIntOrNull(): Int? =
            this.asTrimmedString()?.let { it.toIntOrNull() ?: it.toDoubleOrNull()?.toInt() }

        private fun JsonElement?.asFloatOrNull(): Float? =
            this.asTrimmedString()?.toFloatOrNull()?.takeIf { it.isFinite() }

        /**
         * Parses runtimes cleanly across formats addons return:
         * `148`, `"148"`, `"148 min"`, `"2h 28m"`, `"2 hr 28 min"`, `"1h"`, or arrays `[45, 50]`.
         */
        fun parseRuntimeMinutes(el: JsonElement?): Int? {
            if (el is JsonArray) {
                for (entry in el) {
                    parseRuntimeMinutes(entry)?.let { return it }
                }
                return null
            }
            val raw = el.asTrimmedString() ?: return null
            val hm = runtimeHmRegex.find(raw)
            if (hm != null) {
                val h = hm.groupValues[1].toIntOrNull() ?: 0
                val m = hm.groupValues[2].toIntOrNull() ?: 0
                val total = h * 60 + m
                return if (total > 0) total else null
            }
            val direct = digitsRegex.find(raw)?.value?.toIntOrNull()
            return direct?.takeIf { it in 1..1500 }
        }

        /**
         * Fault-tolerant Stremio v3 catalog JSON parser.
         * One malformed item in a 50-item page NEVER discards the rest of the catalog.
         */
        fun parseCatalogJson(
            rawJson: String,
            sourceId: String,
            sourceName: String = "",
            json: Json = Json { ignoreUnknownKeys = true; isLenient = true; coerceInputValues = true },
            manifestUrl: String = "",
        ): List<MediaItem> {
            ensureJsonResponseBody(rawJson, contentType = null, label = "Catalog")
            val root = runCatching { json.parseToJsonElement(rawJson) as? JsonObject }.getOrNull()
                ?: throw IllegalStateException("Malformed catalog JSON")
            return parseCatalogObject(root, sourceId, sourceName, manifestUrl = manifestUrl)
        }

        private fun parseCatalogObject(
            root: JsonObject,
            sourceId: String,
            sourceName: String = "",
            manifestUrl: String = "",
        ): List<MediaItem> {
            val metas = root["metas"] as? JsonArray ?: return emptyList()
            return metas.mapNotNull { el ->
                val obj = el as? JsonObject ?: return@mapNotNull null
                runCatching { parseMetaObject(obj, sourceId, sourceName, isCatalogPreview = true, manifestUrl = manifestUrl) }.getOrNull()
            }
        }

        /**
         * Fault-tolerant Stremio v3 `/meta/` JSON parser.
         * Never loses a valid backdrop, logo, cast list, or episode list because of a null field,
         * string-instead-of-array `genres`, `runtime` array, or one malformed entry in `videos[]`.
         */
        fun parseMetaEnvelopeJson(
            rawJson: String,
            sourceId: String,
            sourceName: String = "",
            json: Json = Json { ignoreUnknownKeys = true; isLenient = true; coerceInputValues = true },
            manifestUrl: String = "",
        ): MediaItem? {
            ensureJsonResponseBody(rawJson, contentType = null, label = "Meta")
            val root = runCatching { json.parseToJsonElement(rawJson) as? JsonObject }.getOrNull()
                ?: throw IllegalStateException("Malformed meta JSON")
            return parseMetaEnvelopeObject(root, sourceId, sourceName, manifestUrl = manifestUrl)
        }

        private fun parseMetaEnvelopeObject(
            root: JsonObject,
            sourceId: String,
            sourceName: String = "",
            manifestUrl: String = "",
        ): MediaItem? {
            val metaObj = extractMetaObject(root) ?: return null
            // Reject empty shell stubs returned with HTTP 200 (e.g. `{"meta":{"id":"tt99999999","type":"movie"}}`
            // or `{"meta":{"id":"tt99999999","type":"movie","name":"tt99999999"}}` with no body/artwork/videos).
            val parsedId = metaObj["id"].asTrimmedString()
            val rawName = metaObj["name"].asTrimmedString() ?: metaObj["title"].asTrimmedString()
            val hasName = !rawName.isNullOrBlank() && !rawName.equals(parsedId, ignoreCase = true)
            val hasBody = metaObj["poster"].asTrimmedString() != null ||
                metaObj["poster_path"].asTrimmedString() != null ||
                metaObj["background"].asTrimmedString() != null ||
                metaObj["backdrop_path"].asTrimmedString() != null ||
                metaObj["description"].asTrimmedString() != null ||
                metaObj["overview"].asTrimmedString() != null ||
                (metaObj["videos"] as? JsonArray)?.isNotEmpty() == true
            if (!hasName && !hasBody) return null
            return runCatching { parseMetaObject(metaObj, sourceId, sourceName, manifestUrl = manifestUrl) }.getOrNull()
        }

        /** Matches NuvioMobile-Enhanced: accepts `meta`, `data.meta`, `data`, or a bare meta object. */
        private fun extractMetaObject(root: JsonObject): JsonObject? {
            val data = root["data"] as? JsonObject
            return listOfNotNull(
                root["meta"] as? JsonObject,
                data?.get("meta") as? JsonObject,
                data?.takeIf { looksLikeMetaObject(it) },
                root.takeIf { looksLikeMetaObject(it) },
            ).firstOrNull()
        }

        private fun looksLikeMetaObject(obj: JsonObject): Boolean =
            obj["id"].asTrimmedString() != null &&
                obj["type"].asTrimmedString() != null &&
                (obj["name"].asTrimmedString() != null || obj["title"].asTrimmedString() != null)

        private fun parseLinksFromArray(el: JsonElement?): List<AddonLinkDto> {
            val arr = el as? JsonArray ?: return emptyList()
            return arr.mapNotNull { entry ->
                val obj = entry as? JsonObject ?: return@mapNotNull null
                val name = obj["name"].asTrimmedString() ?: return@mapNotNull null
                AddonLinkDto(
                    name = name,
                    category = obj["category"].asTrimmedString().orEmpty(),
                    url = obj["url"].asTrimmedString().orEmpty(),
                )
            }
        }

        private fun parseTrailerUrlFromJson(obj: JsonObject): String? {
            val streams = obj["trailerStreams"] as? JsonArray
            streams?.forEach { entry ->
                val ytId = (entry as? JsonObject)?.get("ytId").asTrimmedString()
                if (!ytId.isNullOrBlank()) return "https://www.youtube.com/watch?v=$ytId"
            }
            val trailers = obj["trailers"] as? JsonArray
            trailers?.forEach { entry ->
                val src = when (entry) {
                    is JsonObject -> entry["url"].asTrimmedString()
                        ?: entry["source"].asTrimmedString()
                        ?: entry["key"].asTrimmedString()
                        ?: entry["ytId"].asTrimmedString()
                    is JsonPrimitive -> entry.asTrimmedString()
                    else -> null
                } ?: return@forEach
                return if (src.startsWith("https://", true) || src.startsWith("http://", true)) src
                else "https://www.youtube.com/watch?v=$src"
            }
            return null
        }

        private fun parseEpisodeFromObject(
            vObj: JsonObject,
            seriesId: String,
            fallbackRuntime: Int?,
            manifestUrl: String = "",
        ): Episode? {
            val rawId = vObj["id"].asTrimmedString().orEmpty()
            var sNum = vObj["season"].asIntOrNull()
                ?: vObj["season_number"].asIntOrNull()
                ?: vObj["seasonNumber"].asIntOrNull()
            var eNum = vObj["number"].asIntOrNull()
                ?: vObj["episode"].asIntOrNull()
                ?: vObj["episode_number"].asIntOrNull()
                ?: vObj["episodeNumber"].asIntOrNull()
            if ((sNum == null || eNum == null || eNum <= 0) && rawId.isNotBlank()) {
                // Check single-episode anime prefixes (kitsu/mal/anilist/anidb:<id>:<ep>) FIRST so <id> is never mistaken for a season!
                val m1 = idSingleEpisodeRegex.matchEntire(rawId)
                if (m1 != null) {
                    if (sNum == null) sNum = 1
                    if (eNum == null || eNum <= 0) eNum = m1.groupValues[1].toIntOrNull()
                } else {
                    val m2 = idEpisodeRegex.matchEntire(rawId)
                    if (m2 != null) {
                        if (sNum == null) sNum = m2.groupValues[1].toIntOrNull()
                        if (eNum == null || eNum <= 0) eNum = m2.groupValues[2].toIntOrNull()
                    }
                }
            }
            val season = sNum?.takeIf { it >= 0 } ?: 1
            val epNum = eNum?.takeIf { it > 0 } ?: return null
            val epRuntime = parseRuntimeMinutes(vObj["runtime"])
                ?: parseRuntimeMinutes(vObj["duration"])
                ?: fallbackRuntime
                ?: 0
            val stillCandidates = listOfNotNull(
                vObj["thumbnail"].asTrimmedString().cleanImageUrl("w1280", manifestUrl),
                vObj["still"].asTrimmedString().cleanImageUrl("w1280", manifestUrl),
                vObj["still_path"].asTrimmedString().cleanTmdbPathOrUrl("w1280", manifestUrl),
                vObj["image"].asTrimmedString().cleanImageUrl("w1280", manifestUrl),
                vObj["backdrop"].asTrimmedString().cleanImageUrl("w1280", manifestUrl),
                vObj["background"].asTrimmedString().cleanImageUrl("w1280", manifestUrl),
                vObj["seasonPoster"].asTrimmedString().cleanImageUrl("w1280", manifestUrl),
                vObj["season_poster_path"].asTrimmedString().cleanTmdbPathOrUrl("w1280", manifestUrl),
            )
            val still = stillCandidates.firstOrNull { ArtworkPolicy.hasRealBackdrop(it) }
                ?: stillCandidates.firstOrNull { !ArtworkPolicy.isBrokenRpdbFreeBackdrop(it) }
            val epTitle = vObj["name"].asTrimmedString()
                ?: vObj["title"].asTrimmedString()
                ?: "Episode $epNum"
            val epOverview = vObj["overview"].asTrimmedString()
                ?: vObj["description"].asTrimmedString()
                ?: vObj["plot"].asTrimmedString()
                ?: vObj["summary"].asTrimmedString()
                ?: ""
            val airDate = (vObj["released"].asTrimmedString()
                ?: vObj["firstAired"].asTrimmedString()
                ?: vObj["airDate"].asTrimmedString()
                ?: vObj["air_date"].asTrimmedString())?.take(10).orEmpty()
            val rating = vObj["rating"].asFloatOrNull()
                ?: vObj["imdbRating"].asFloatOrNull()
                ?: vObj["vote_average"].asFloatOrNull()
                ?: 0f
            val epImdbId = (vObj["imdb_id"].asTrimmedString() ?: vObj["imdbId"].asTrimmedString())
                ?.takeIf { it.length > 2 && it.startsWith("tt", ignoreCase = true) }
            val epImdbSeason = vObj["imdbSeason"].asIntOrNull() ?: vObj["imdb_season"].asIntOrNull()
            val epImdbEpisode = vObj["imdbEpisode"].asIntOrNull() ?: vObj["imdb_episode"].asIntOrNull()
            val embeddedStreams = parseEmbeddedStreams(vObj["streams"], manifestUrl = manifestUrl)
            return Episode(
                id = rawId.ifBlank { "$seriesId:$season:$epNum" },
                seriesId = seriesId,
                seasonNumber = season,
                episodeNumber = epNum,
                title = epTitle,
                overview = epOverview,
                runtimeMinutes = epRuntime,
                airDate = airDate,
                rating = rating,
                stillUrl = still,
                imdbId = epImdbId,
                imdbSeason = epImdbSeason?.takeIf { it >= 0 },
                imdbEpisode = epImdbEpisode?.takeIf { it > 0 },
                embeddedStreams = embeddedStreams,
            )
        }

        private fun JsonElement?.asLongOrNull(): Long? =
            this.asTrimmedString()?.let { raw ->
                raw.toLongOrNull() ?: raw.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 }?.toLong()
            }

        private fun JsonElement?.asBooleanOrNull(): Boolean? = when (this) {
            is JsonPrimitive -> {
                val raw = contentOrNull?.trim()?.lowercase(Locale.ROOT)
                when (raw) {
                    "true", "1" -> true
                    "false", "0" -> false
                    else -> null
                }
            }
            else -> null
        }

        private fun JsonObject.toStringMap(): Map<String, String> =
            entries.mapNotNull { (key, value) ->
                val k = key.trim()
                val v = value.asTrimmedString()
                if (k.isNotEmpty() && v != null) k to v else null
            }.toMap()

        private fun parseSubtitleListFromElement(el: JsonElement?, manifestUrl: String = ""): List<AddonSubtitleDto> {
            val arr = el as? JsonArray ?: return emptyList()
            return arr.mapNotNull { entry ->
                val obj = entry as? JsonObject ?: return@mapNotNull null
                val url = obj["url"].asTrimmedString().cleanHttpUrl(manifestUrl) ?: return@mapNotNull null
                val lang = obj["lang"].asTrimmedString()
                    ?: obj["language"].asTrimmedString()
                    ?: obj["languageCode"].asTrimmedString()
                    ?: obj["locale"].asTrimmedString()
                    ?: "und"
                AddonSubtitleDto(
                    id = obj["id"].asTrimmedString(),
                    url = url,
                    lang = lang,
                    language = obj["language"].asTrimmedString(),
                    languageCode = obj["languageCode"].asTrimmedString(),
                    locale = obj["locale"].asTrimmedString(),
                    label = obj["label"].asTrimmedString() ?: obj["name"].asTrimmedString(),
                    subtitleFileName = obj["subtitleFileName"].asTrimmedString(),
                )
            }
        }

        /**
         * Fault-tolerant Stremio v3 subtitles JSON parser (exact Nuvio `AddonSubtitleLoader` pattern).
         * One malformed subtitle entry never discards the remaining valid subtitles.
         */
        fun parseSubtitlesJson(
            rawJson: String,
            json: Json = Json { ignoreUnknownKeys = true; isLenient = true; coerceInputValues = true },
            manifestUrl: String = "",
        ): List<AddonSubtitleDto> {
            ensureJsonResponseBody(rawJson, contentType = null, label = "Subtitles")
            val root = runCatching { json.parseToJsonElement(rawJson) as? JsonObject }.getOrNull()
                ?: throw IllegalStateException("Malformed subtitles JSON")
            return parseSubtitleListFromElement(root["subtitles"], manifestUrl = manifestUrl)
        }

        private fun parseStreamDtoFromObject(obj: JsonObject, manifestUrl: String = ""): AddonStreamDto? {
            val url = obj["url"].asTrimmedString()
            val externalUrl = obj["externalUrl"].asTrimmedString()
            val infoHash = obj["infoHash"].asTrimmedString()
            val ytId = obj["ytId"].asTrimmedString()
            if (url == null && externalUrl == null && infoHash == null && ytId == null) return null
            val hintsObj = obj["behaviorHints"] as? JsonObject
            val reqHeaders = ((hintsObj?.get("proxyHeaders") as? JsonObject)?.get("request") as? JsonObject)
                ?.toStringMap()
                .orEmpty()
            val directHeaders = (obj["headers"] as? JsonObject)?.toStringMap().orEmpty()
            return AddonStreamDto(
                id = obj["id"].asTrimmedString(),
                url = url,
                externalUrl = externalUrl,
                infoHash = infoHash,
                fileIdx = obj["fileIdx"].asIntOrNull(),
                ytId = ytId,
                title = obj["title"].asTrimmedString(),
                description = obj["description"].asTrimmedString(),
                name = obj["name"].asTrimmedString(),
                resolution = obj["resolution"].asTrimmedString(),
                headers = directHeaders,
                behaviorHints = hintsObj?.let { h ->
                    AddonStreamBehaviorHintsDto(
                        notWebReady = h["notWebReady"].asBooleanOrNull(),
                        bingeGroup = h["bingeGroup"].asTrimmedString(),
                        filename = h["filename"].asTrimmedString(),
                        videoSize = h["videoSize"].asLongOrNull(),
                        proxyHeaders = if (reqHeaders.isNotEmpty()) AddonProxyHeadersDto(request = reqHeaders) else null,
                    )
                },
                subtitles = parseSubtitleListFromElement(obj["subtitles"], manifestUrl = manifestUrl),
            )
        }

        private fun parseEmbeddedStreams(el: JsonElement?, manifestUrl: String = ""): List<StreamCandidate> {
            val arr = el as? JsonArray ?: return emptyList()
            val dtos = arr.mapNotNull { entry ->
                val obj = entry as? JsonObject ?: return@mapNotNull null
                runCatching { parseStreamDtoFromObject(obj, manifestUrl = manifestUrl) }.getOrNull()
            }
            if (dtos.isEmpty()) return emptyList()
            return parseStreamBundle(
                AddonStreamResponse(dtos),
                providerId = "embedded",
                addonName = "Embedded",
                manifestUrl = manifestUrl,
            ).directPlayable
        }

        /**
         * Fault-tolerant Stremio v3 `/stream/` JSON parser (exact Nuvio `StreamParser.parse()` pattern).
         * Parses each stream element independently so one malformed field (`videoSize: "1.5GB"`,
         * `fileIdx: "abc"`, `lang: null`, numeric header values, broken subtitle entry) NEVER
         * throws `SerializationException` and wipes out the addon's other valid streams!
         */
        fun parseStreamsJson(
            rawJson: String,
            providerId: String,
            addonName: String,
            json: Json = Json { ignoreUnknownKeys = true; isLenient = true; coerceInputValues = true },
            manifestUrl: String = "",
        ): AddonStreamBundle {
            ensureJsonResponseBody(rawJson, contentType = null, label = "Stream")
            val root = runCatching { json.parseToJsonElement(rawJson) as? JsonObject }.getOrNull()
                ?: throw IllegalStateException("Malformed stream JSON")
            return parseStreamsObject(root, providerId, addonName, manifestUrl = manifestUrl)
        }

        private fun parseStreamsObject(
            root: JsonObject,
            providerId: String,
            addonName: String,
            manifestUrl: String = "",
        ): AddonStreamBundle {
            val streamsArr = root["streams"] as? JsonArray ?: return AddonStreamBundle()
            val dtos = streamsArr.mapNotNull { entry ->
                val obj = entry as? JsonObject ?: return@mapNotNull null
                runCatching { parseStreamDtoFromObject(obj, manifestUrl = manifestUrl) }.getOrNull()
            }
            return parseStreamBundle(AddonStreamResponse(dtos), providerId, addonName, manifestUrl = manifestUrl)
        }

        private fun groupAndDedupeSeasons(episodes: List<Episode>): List<Season> {
            if (episodes.isEmpty()) return emptyList()
            return episodes
                .groupBy { it.seasonNumber }
                .entries
                // Keep regular seasons 1..N first, Specials (Season 0) cleanly at the end
                .sortedBy { if (it.key == 0) Int.MAX_VALUE else it.key }
                .map { (seasonNum, eps) ->
                    val deduped = eps.groupBy { it.episodeNumber }.values.map { dupes ->
                        dupes.maxByOrNull { ep ->
                            (if (!ep.stillUrl.isNullOrBlank()) 4 else 0) +
                                (if (ep.overview.isNotBlank()) 3 else 0) +
                                (if (ep.title != "Episode ${ep.episodeNumber}") 2 else 0) +
                                (if (ep.runtimeMinutes > 0) 1 else 0) +
                                (if (ep.airDate.isNotBlank()) 1 else 0)
                        } ?: dupes.first()
                    }.sortedBy { it.episodeNumber }
                    Season(
                        number = seasonNum,
                        title = if (seasonNum == 0) "Specials" else "Season $seasonNum",
                        episodes = deduped,
                    )
                }
        }

        fun parseMetaObject(
            obj: JsonObject,
            sourceId: String,
            sourceName: String = "",
            isCatalogPreview: Boolean = false,
            manifestUrl: String = "",
        ): MediaItem {
            val id = obj["id"].asTrimmedString() ?: throw IllegalArgumentException("Meta missing id")
            val name = obj["name"].asTrimmedString() ?: obj["title"].asTrimmedString() ?: id
            val type = obj["type"].asTrimmedString() ?: "movie"
            val animeType = obj["animeType"].asTrimmedString()
            val hasAnimeIdPrefix = id.startsWith("kitsu:", ignoreCase = true) ||
                id.startsWith("mal:", ignoreCase = true) ||
                id.startsWith("anilist:", ignoreCase = true) ||
                id.startsWith("anidb:", ignoreCase = true)
            val isMovie = type.equals("movie", ignoreCase = true) || animeType.equals("movie", ignoreCase = true)
            val isSeries = type.equals("series", ignoreCase = true) || type.equals("tv", ignoreCase = true)
            // Kitsu returns `type: "series"` with `animeType: "TV"` (or `kitsu_id` on IMDb-bridged responses).
            val hasAnimeMarker = !animeType.isNullOrBlank() || hasAnimeIdPrefix || obj["kitsu_id"] != null
            val isAnime = type.equals("anime", ignoreCase = true) || (hasAnimeMarker && !isMovie)
            val rawYear = obj["releaseInfo"].asTrimmedString()
                ?: obj["year"].asTrimmedString()
                ?: obj["released"].asTrimmedString()
            val parsedYear = rawYear?.let { yearRegex.find(it)?.value?.toIntOrNull() } ?: 0
            val parsedRuntime = parseRuntimeMinutes(obj["runtime"]) ?: parseRuntimeMinutes(obj["duration"])
            val parsedRating = obj["imdbRating"].asFloatOrNull() ?: obj["rating"].asFloatOrNull() ?: 0f

            val cleanPoster = obj["poster"].asTrimmedString().cleanImageUrl("w780", manifestUrl)
                ?: obj["poster_path"].asTrimmedString().cleanTmdbPathOrUrl("w780", manifestUrl)
            val extrasObj = obj["app_extras"] as? JsonObject
            val arrayBackdrops = buildList {
                listOf("backgrounds", "backdrops").forEach { key ->
                    (obj[key] as? JsonArray)?.forEach { entry ->
                        val rawUrl = when (entry) {
                            is JsonPrimitive -> entry.asTrimmedString().cleanImageUrl("w1280", manifestUrl)
                            is JsonObject -> entry["url"].asTrimmedString().cleanImageUrl("w1280", manifestUrl)
                                ?: entry["file_path"].asTrimmedString().cleanTmdbPathOrUrl("w1280", manifestUrl)
                                ?: entry["src"].asTrimmedString().cleanImageUrl("w1280", manifestUrl)
                            else -> null
                        }
                        rawUrl?.let { add(it) }
                    }
                }
            }
            val bgCandidates = listOfNotNull(
                obj["background"].asTrimmedString().cleanImageUrl("w1280", manifestUrl),
                obj["background_image"].asTrimmedString().cleanImageUrl("w1280", manifestUrl),
                obj["backgroundImage"].asTrimmedString().cleanImageUrl("w1280", manifestUrl),
                obj["landscapePoster"].asTrimmedString().cleanImageUrl("w1280", manifestUrl),
                obj["landscape_poster"].asTrimmedString().cleanImageUrl("w1280", manifestUrl),
                obj["landscape"].asTrimmedString().cleanImageUrl("w1280", manifestUrl),
                obj["backdrop"].asTrimmedString().cleanImageUrl("w1280", manifestUrl),
                obj["backdropUrl"].asTrimmedString().cleanImageUrl("w1280", manifestUrl),
                obj["backdrop_url"].asTrimmedString().cleanImageUrl("w1280", manifestUrl),
                obj["backdrop_path"].asTrimmedString().cleanTmdbPathOrUrl("w1280", manifestUrl),
                obj["fanart"].asTrimmedString().cleanImageUrl("w1280", manifestUrl),
                obj["fanart_url"].asTrimmedString().cleanImageUrl("w1280", manifestUrl),
                obj["banner"].asTrimmedString().cleanImageUrl("w1280", manifestUrl),
                obj["bannerImage"].asTrimmedString().cleanImageUrl("w1280", manifestUrl),
                extrasObj?.get("background").asTrimmedString().cleanImageUrl("w1280", manifestUrl),
                extrasObj?.get("backdrop").asTrimmedString().cleanImageUrl("w1280", manifestUrl),
                extrasObj?.get("backdropUrl").asTrimmedString().cleanImageUrl("w1280", manifestUrl),
                extrasObj?.get("bannerImage").asTrimmedString().cleanImageUrl("w1280", manifestUrl),
            ) + arrayBackdrops
            // Strictly keep `backdropUrl` honest (`null` when missing, poster-like, or RPDB free-tier 403)
            // for BOTH catalog previews AND /meta/ responses so caches, Home, Discover, Details, and Player
            // always try real landscape backdrops first and touch `posterUrl` strictly as the last resort.
            val cleanBg = bgCandidates.firstOrNull { ArtworkPolicy.hasRealBackdrop(it, cleanPoster) }
                ?.takeIf { !(isCatalogPreview && it.isBlank()) }
            val cleanLogo = obj["logo"].asTrimmedString().cleanImageUrl("w500", manifestUrl)
                ?: obj["logo_path"].asTrimmedString().cleanTmdbPathOrUrl("w500", manifestUrl)
                ?: obj["clearlogo"].asTrimmedString().cleanImageUrl("w500", manifestUrl)
            val parsedShape = PosterShape.fromRaw(obj["posterShape"].asTrimmedString())

            val links = parseLinksFromArray(obj["links"])
            val linkGenres = links.filter { it.category.equals("genres", true) || it.category.equals("genre", true) }.map { it.name }
            val mergedGenres = (extractStringList(obj["genres"]) + extractStringList(obj["genre"]) + linkGenres)
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .distinctBy { it.lowercase() }
                .take(8)

            val linkDirectors = links.filter { it.category.equals("director", true) || it.category.equals("directors", true) }.map { it.name }
            val directors = (extractStringList(obj["director"]) + extractStringList(extrasObj?.get("directors")) + linkDirectors)
                .map { it.trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase() }.take(6)

            val linkWriters = links.filter {
                it.category.equals("writer", true) ||
                    it.category.equals("writers", true) ||
                    it.category.equals("screenplay", true)
            }.map { it.name }
            val writers = (extractStringList(obj["writer"]) + extractStringList(obj["writers"]) + extractStringList(extrasObj?.get("writers")) + linkWriters)
                .map { it.trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase() }.take(6)

            val certification = (
                obj["ageRating"].asTrimmedString()
                    ?: extrasObj?.get("certificationLocal").asTrimmedString()
                    ?: extrasObj?.get("certification").asTrimmedString()
                    ?: obj["certification"].asTrimmedString()
                    ?: extrasObj?.get("ageRating").asTrimmedString()
                ).orEmpty()
            val country = extractStringList(obj["country"]).take(3).joinToString(", ")
            val lang = extractStringList(obj["language"]).firstOrNull().orEmpty()
            val origTitle = (obj["originalTitle"].asTrimmedString() ?: obj["originalName"].asTrimmedString())
                ?.takeIf { !it.equals(name, true) }
            val imdbId = (obj["imdb_id"].asTrimmedString() ?: obj["imdbId"].asTrimmedString())
                ?.takeIf { it.length > 2 && it.startsWith("tt", ignoreCase = true) }
                ?: id.takeIf { it.length > 2 && it.startsWith("tt", ignoreCase = true) }?.substringBefore(':')
            val behaviorHints = obj["behaviorHints"] as? JsonObject
            val defaultVideoId = behaviorHints?.get("defaultVideoId").asTrimmedString()

            val videosArr = obj["videos"] as? JsonArray
            val parsedEpisodes = videosArr?.mapNotNull { entry ->
                val vObj = entry as? JsonObject ?: return@mapNotNull null
                runCatching { parseEpisodeFromObject(vObj, id, parsedRuntime, manifestUrl = manifestUrl) }.getOrNull()
            }.orEmpty()

            return MediaItem(
                id = id,
                title = name,
                imdbId = imdbId,
                defaultVideoId = defaultVideoId,
                originalTitle = origTitle,
                tagline = obj["tagline"].asTrimmedString().orEmpty(),
                overview = (obj["description"].asTrimmedString() ?: obj["overview"].asTrimmedString()).orEmpty(),
                kind = when {
                    isAnime -> MediaKind.ANIME
                    isSeries -> MediaKind.SERIES
                    else -> MediaKind.MOVIE
                },
                year = parsedYear,
                runtimeMinutes = parsedRuntime,
                rating = parsedRating,
                ageRating = certification,
                genres = mergedGenres,
                language = lang,
                backdropUrl = cleanBg,
                posterUrl = cleanPoster,
                posterShape = parsedShape,
                logoUrl = cleanLogo,
                trailerUrl = parseTrailerUrlFromJson(obj),
                cast = extractCastList(obj["cast"], obj["app_extras"], links, manifestUrl = manifestUrl),
                directors = directors,
                writers = writers,
                status = obj["status"].asTrimmedString().orEmpty(),
                country = country,
                awards = obj["awards"].asTrimmedString().orEmpty(),
                sourceName = sourceName.trim(),
                seasons = groupAndDedupeSeasons(parsedEpisodes),
                sourceId = sourceId,
            )
        }

        private fun extractStringList(el: JsonElement?): List<String> = when (el) {
            is JsonPrimitive -> el.asTrimmedString()
                ?.split(",")
                ?.map { it.trim() }
                ?.filter { it.isNotEmpty() }
                .orEmpty()
            is JsonArray -> el.mapNotNull { item ->
                when (item) {
                    is JsonPrimitive -> item.asTrimmedString()
                    is JsonObject -> item["name"].asTrimmedString()
                    else -> null
                }
            }
            else -> emptyList()
        }

        private fun extractCastList(
            castEl: JsonElement?,
            appExtras: JsonElement?,
            links: List<AddonLinkDto>,
            manifestUrl: String = "",
        ): List<CastMember> {
            val out = LinkedHashMap<String, CastMember>()
            fun addMember(name: String?, role: String?, avatar: String?) {
                val clean = name?.trim()?.takeIf { it.isNotEmpty() } ?: return
                val key = clean.lowercase()
                val cleanAvatar = avatar.cleanHttpUrl(manifestUrl)
                val cleanRole = role?.trim().orEmpty()
                val existing = out[key]
                if (existing == null) {
                    out[key] = CastMember(name = clean, role = cleanRole, avatarUrl = cleanAvatar)
                } else {
                    out[key] = existing.copy(
                        role = existing.role.ifBlank { cleanRole },
                        avatarUrl = existing.avatarUrl ?: cleanAvatar,
                    )
                }
            }
            // Prefer app_extras.cast (TMDB Addon / AIOMetadata) which carries real headshots + character roles!
            val extrasCast = (appExtras as? JsonObject)?.get("cast")
            if (extrasCast is JsonArray) {
                extrasCast.forEach { el ->
                    val obj = el as? JsonObject ?: return@forEach
                    addMember(
                        name = obj["name"].asTrimmedString(),
                        role = obj["character"].asTrimmedString() ?: obj["role"].asTrimmedString(),
                        avatar = obj["photo"].asTrimmedString()
                            ?: obj["image"].asTrimmedString()
                            ?: obj["avatar"].asTrimmedString()
                            ?: obj["profile_path"].asTrimmedString().cleanTmdbPathOrUrl("w342", manifestUrl),
                    )
                }
            }
            when (castEl) {
                is JsonArray -> castEl.forEach { el ->
                    when (el) {
                        is JsonPrimitive -> addMember(el.asTrimmedString(), null, null)
                        is JsonObject -> addMember(
                            name = el["name"].asTrimmedString(),
                            role = el["character"].asTrimmedString() ?: el["role"].asTrimmedString(),
                            avatar = el["photo"].asTrimmedString() ?: el["image"].asTrimmedString() ?: el["avatar"].asTrimmedString(),
                        )
                        else -> Unit
                    }
                }
                is JsonPrimitive -> extractStringList(castEl).forEach { addMember(it, null, null) }
                else -> Unit
            }
            links.filter {
                it.category.equals("cast", true) ||
                    it.category.equals("actor", true) ||
                    it.category.equals("actors", true)
            }.forEach { addMember(it.name, null, null) }
            return out.values.take(16)
        }

        private fun extractTrailerUrl(meta: AddonMetaDto): String? {
            meta.trailerStreams.firstNotNullOfOrNull { it.ytId?.trim()?.takeIf { id -> id.isNotEmpty() } }?.let { ytId ->
                return "https://www.youtube.com/watch?v=$ytId"
            }
            meta.trailers.firstNotNullOfOrNull { t ->
                val src = t.source?.trim()?.takeIf { it.isNotEmpty() } ?: return@firstNotNullOfOrNull null
                when {
                    src.startsWith("https://", ignoreCase = true) || src.startsWith("http://", ignoreCase = true) -> src
                    else -> "https://www.youtube.com/watch?v=$src"
                }
            }?.let { return it }
            return null
        }

        fun parseMetaDto(dto: AddonMetaDto, sourceId: String, sourceName: String = ""): MediaItem {
            val isSeries = dto.type.equals("series", ignoreCase = true) || dto.type.equals("tv", ignoreCase = true)
            val isAnime = dto.type.equals("anime", ignoreCase = true)
            val rawYear = dto.releaseInfo.asTrimmedString() ?: dto.year.asTrimmedString()
            val parsedYear = rawYear?.let { yearRegex.find(it)?.value?.toIntOrNull() } ?: 0
            val parsedRuntime = parseRuntimeMinutes(dto.runtime)
            val parsedRating = dto.imdbRating.asFloatOrNull() ?: 0f

            val cleanPoster = dto.poster.cleanHttpUrl()
            val cleanBg = dto.background.cleanHttpUrl()?.takeIf { ArtworkPolicy.hasRealBackdrop(it, cleanPoster) }
            val cleanLogo = dto.logo.cleanHttpUrl()
            val parsedShape = PosterShape.fromRaw(dto.posterShape)

            val linkGenres = dto.links.filter { it.category.equals("genres", true) || it.category.equals("genre", true) }.map { it.name }
            val mergedGenres = (dto.genres + dto.genre + linkGenres)
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .distinctBy { it.lowercase() }
                .take(8)

            val linkDirectors = dto.links.filter { it.category.equals("director", true) || it.category.equals("directors", true) }.map { it.name }
            val directors = (extractStringList(dto.director) + linkDirectors)
                .map { it.trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase() }.take(6)

            val linkWriters = dto.links.filter { it.category.equals("writer", true) || it.category.equals("writers", true) }.map { it.name }
            val writers = (extractStringList(dto.writer) + extractStringList(dto.writers) + linkWriters)
                .map { it.trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase() }.take(6)

            val certification = (dto.certification ?: dto.ageRating)
                ?.trim()?.takeIf { it.isNotEmpty() }.orEmpty()
            val country = extractStringList(dto.country).take(3).joinToString(", ")
            val lang = extractStringList(dto.language).firstOrNull().orEmpty()
            val origTitle = (dto.originalTitle ?: dto.originalName)?.trim()?.takeIf { it.isNotEmpty() && !it.equals(dto.name, true) }

            val groupedSeasons = if (dto.videos.isNotEmpty()) {
                dto.videos
                    .mapNotNull { v ->
                        val sNum = v.season.asIntOrNull()?.takeIf { it >= 0 } ?: 1
                        val eNum = v.number.asIntOrNull()?.takeIf { it > 0 }
                            ?: v.episode.asIntOrNull()?.takeIf { it > 0 }
                            ?: return@mapNotNull null
                        val epRuntime = parseRuntimeMinutes(v.runtime) ?: parsedRuntime ?: 0
                        Episode(
                            id = v.id.trim().ifBlank { "${dto.id}:$sNum:$eNum" },
                            seriesId = dto.id,
                            seasonNumber = sNum,
                            episodeNumber = eNum,
                            title = v.name?.trim()?.takeIf { it.isNotEmpty() }
                                ?: v.title?.trim()?.takeIf { it.isNotEmpty() }
                                ?: "Episode $eNum",
                            overview = v.overview?.trim()?.takeIf { it.isNotEmpty() }
                                ?: v.description?.trim()?.takeIf { it.isNotEmpty() }
                                ?: "",
                            runtimeMinutes = epRuntime,
                            airDate = (v.released ?: v.firstAired)?.trim()?.take(10).orEmpty(),
                            rating = v.rating.asFloatOrNull() ?: 0f,
                            stillUrl = v.thumbnail.cleanHttpUrl(),
                        )
                    }
                    .groupBy { it.seasonNumber }
                    .entries
                    // Keep regular seasons 1..N first, Specials (Season 0) cleanly at the end
                    .sortedBy { if (it.key == 0) Int.MAX_VALUE else it.key }
                    .map { (seasonNum, eps) ->
                        val deduped = eps.groupBy { it.episodeNumber }.values.map { dupes ->
                            dupes.maxByOrNull { ep ->
                                (if (!ep.stillUrl.isNullOrBlank()) 4 else 0) +
                                    (if (ep.overview.isNotBlank()) 3 else 0) +
                                    (if (ep.title != "Episode ${ep.episodeNumber}") 2 else 0) +
                                    (if (ep.runtimeMinutes > 0) 1 else 0)
                            } ?: dupes.first()
                        }.sortedBy { it.episodeNumber }
                        Season(
                            number = seasonNum,
                            title = if (seasonNum == 0) "Specials" else "Season $seasonNum",
                            episodes = deduped,
                        )
                    }
            } else {
                emptyList()
            }

            return MediaItem(
                id = dto.id,
                title = dto.name.trim(),
                originalTitle = origTitle,
                tagline = dto.tagline?.trim().orEmpty(),
                overview = dto.description.trim(),
                kind = when {
                    isAnime -> MediaKind.ANIME
                    isSeries -> MediaKind.SERIES
                    else -> MediaKind.MOVIE
                },
                year = parsedYear,
                runtimeMinutes = parsedRuntime,
                rating = parsedRating,
                ageRating = certification,
                genres = mergedGenres,
                language = lang,
                backdropUrl = cleanBg,
                posterUrl = cleanPoster,
                posterShape = parsedShape,
                logoUrl = cleanLogo,
                trailerUrl = extractTrailerUrl(dto),
                cast = extractCastList(dto.cast, dto.app_extras, dto.links),
                directors = directors,
                writers = writers,
                status = dto.status?.trim().orEmpty(),
                country = country,
                awards = dto.awards?.trim().orEmpty(),
                sourceName = sourceName.trim(),
                seasons = groupedSeasons,
                sourceId = sourceId,
            )
        }

        private fun resolveAgainstManifest(raw: String?, manifestUrl: String): String? {
            val clean = raw?.trim()?.takeIf { it.isNotEmpty() && !it.equals("null", true) } ?: return null
            if (clean.startsWith("https://", true) || clean.startsWith("http://", true) || clean.startsWith("data:", true)) {
                return clean
            }
            if (clean.startsWith("//")) return "https:$clean"
            if (manifestUrl.isBlank()) return clean
            val manifestBase = manifestUrl.substringBefore("?").substringBeforeLast('/', "")
            return if (clean.startsWith('/')) {
                val schemeAndHost = if (manifestBase.contains("://")) {
                    val scheme = manifestBase.substringBefore("://")
                    val host = manifestBase.substringAfter("://").substringBefore("/")
                    "$scheme://$host"
                } else {
                    manifestBase
                }
                "$schemeAndHost$clean"
            } else {
                "$manifestBase/$clean"
            }
        }

        fun parseManifestJson(
            rawJson: String,
            json: Json = Json { ignoreUnknownKeys = true; isLenient = true; coerceInputValues = true },
            manifestUrl: String = "",
        ): AddonManifest {
            ensureJsonResponseBody(rawJson, contentType = null, label = "Manifest")
            val root = json.parseToJsonElement(rawJson) as? JsonObject
                ?: throw IllegalArgumentException("Manifest must be a JSON object")
            return parseManifestObject(root, manifestUrl = manifestUrl)
        }

        private fun parseManifestObject(
            root: JsonObject,
            manifestUrl: String = "",
        ): AddonManifest {
            fun JsonObject.strList(key: String): List<String> =
                (this[key] as? JsonArray)
                    ?.mapNotNull { el -> (el as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() && !it.equals("null", true) } }
                    .orEmpty()

            val manifestId = root["id"].asTrimmedString()
                ?: if (root["short_name"] != null || root["start_url"] != null) {
                    throw IllegalArgumentException("URL points to a website PWA manifest, not a Stremio addon manifest (configure the addon first)")
                } else {
                    throw IllegalArgumentException("Manifest missing required field: id")
                }
            val manifestName = root["name"].asTrimmedString()
                ?: throw IllegalArgumentException("Manifest missing required field: name")
            val manifestVersion = root["version"].asTrimmedString() ?: "1.0.0"
            val defaultTypes = root.strList("types")
            val defaultPrefixes = root.strList("idPrefixes")

            val specs = (root["resources"] as? JsonArray)?.mapNotNull { el ->
                when (el) {
                    is JsonPrimitive -> el.asTrimmedString()?.let {
                        AddonResourceSpec(name = it, types = defaultTypes, idPrefixes = defaultPrefixes)
                    }
                    is JsonObject -> {
                        val name = el["name"].asTrimmedString() ?: return@mapNotNull null
                        val types = el.strList("types").ifEmpty { defaultTypes }
                        val prefixes = el.strList("idPrefixes").ifEmpty { defaultPrefixes }
                        AddonResourceSpec(name = name, types = types, idPrefixes = prefixes)
                    }
                    else -> null
                }
            }.orEmpty()

            val seenCatalogKeys = HashSet<String>()
            val catalogSpecs = (root["catalogs"] as? JsonArray)?.mapNotNull { el ->
                val c = el as? JsonObject ?: return@mapNotNull null
                val cId = c["id"].asTrimmedString() ?: return@mapNotNull null
                val cType = c["type"].asTrimmedString() ?: return@mapNotNull null
                if (!seenCatalogKeys.add("${cType.lowercase(Locale.ROOT)}::$cId")) return@mapNotNull null
                val cName = c["name"].asTrimmedString() ?: cId
                val extraByName = LinkedHashMap<String, AddonCatalogExtra>()
                val topLevelGenres = c.strList("genres").distinctBy { it.lowercase(Locale.ROOT) }
                val extraRequiredList = c.strList("extraRequired")
                val extraSupportedList = c.strList("extraSupported")
                (c["extra"] as? JsonArray)?.forEach { eEl ->
                    val e = eEl as? JsonObject ?: return@forEach
                    val rawName = e["name"].asTrimmedString() ?: return@forEach
                    val key = rawName.lowercase(Locale.ROOT)
                    val opts = e.strList("options").distinctBy { it.lowercase(Locale.ROOT) }
                    val mergedOpts = if (key == "genre" && opts.isEmpty()) topLevelGenres else opts
                    val isReq = (e["isRequired"].asBooleanOrNull() == true) ||
                        extraRequiredList.any { it.equals(rawName, true) }
                    val defaultVal = (e["default"] as? JsonPrimitive)
                        ?.takeIf { it.isString || it.contentOrNull?.lowercase(Locale.ROOT) !in setOf("true", "false", "null") }
                        ?.contentOrNull
                        ?.trim()
                        ?.takeIf { it.isNotEmpty() }
                    extraByName[key] = AddonCatalogExtra(
                        name = rawName,
                        isRequired = isReq,
                        options = mergedOpts,
                        defaultValue = defaultVal,
                    )
                }
                (extraSupportedList + extraRequiredList).forEach { rawName ->
                    val key = rawName.lowercase(Locale.ROOT)
                    if (key.isEmpty()) return@forEach
                    val isReq = extraRequiredList.any { it.equals(rawName, true) }
                    val existing = extraByName[key]
                    if (existing == null) {
                        extraByName[key] = AddonCatalogExtra(
                            name = rawName,
                            isRequired = isReq,
                            options = if (key == "genre") topLevelGenres else emptyList(),
                        )
                    } else if (isReq && !existing.isRequired) {
                        extraByName[key] = existing.copy(isRequired = true)
                    }
                }
                if ("genre" !in extraByName && topLevelGenres.isNotEmpty()) {
                    extraByName["genre"] = AddonCatalogExtra(
                        name = "genre",
                        isRequired = false,
                        options = topLevelGenres,
                    )
                }
                AddonCatalogSpec(
                    id = cId,
                    type = cType,
                    name = cName,
                    extra = extraByName.values.toList(),
                    showInHome = c["showInHome"].asBooleanOrNull(),
                )
            }.orEmpty()

            val hints = root["behaviorHints"] as? JsonObject
            return AddonManifest(
                id = manifestId,
                name = manifestName,
                version = manifestVersion,
                description = root["description"].asTrimmedString().orEmpty(),
                logo = resolveAgainstManifest(root["logo"].asTrimmedString(), manifestUrl),
                background = resolveAgainstManifest(root["background"].asTrimmedString(), manifestUrl),
                configurable = hints?.get("configurable").asBooleanOrNull() == true,
                configurationRequired = hints?.get("configurationRequired").asBooleanOrNull() == true,
                isP2p = hints?.get("p2p").asBooleanOrNull() == true,
                resources = specs.map { it.name }.distinct(),
                resourceSpecs = specs,
                types = defaultTypes,
                idPrefixes = defaultPrefixes,
                catalogs = catalogSpecs,
            )
        }

        fun parseStreamBundle(
            resp: AddonStreamResponse,
            providerId: String,
            addonName: String,
            manifestUrl: String = "",
        ): AddonStreamBundle {
            val playable = mutableListOf<StreamCandidate>()
            val external = mutableListOf<AddonExternalLink>()
            val skipped = mutableListOf<String>()

            for ((idx, dto) in resp.streams.withIndex()) {
                val rawName = dto.name?.trim().orEmpty()
                val rawDesc = (dto.description?.takeIf { it.isNotBlank() } ?: dto.title)?.trim().orEmpty()
                val displayTitle = listOfNotNull(
                    rawName.takeIf { it.isNotEmpty() },
                    rawDesc.takeIf { it.isNotEmpty() },
                ).joinToString(" · ").ifBlank { "Stream ${idx + 1}" }
                val streamUrl = dto.url.cleanHttpUrl(manifestUrl)
                val extUrl = dto.externalUrl.cleanHttpUrl(manifestUrl)
                when {
                    !streamUrl.isNullOrBlank() -> {
                        val reqHeaders = dto.headers + dto.behaviorHints?.proxyHeaders?.request.orEmpty()
                        val filename = dto.behaviorHints?.filename.orEmpty()
                        val inspect = "$displayTitle $filename ${dto.resolution.orEmpty()}"
                        val streamSubs = dto.subtitles.mapNotNull { sub ->
                            val subUrl = sub.url.cleanHttpUrl(manifestUrl) ?: return@mapNotNull null
                            val resolvedLang = sub.lang.trim()
                                .takeIf { it.isNotEmpty() && !it.equals("und", ignoreCase = true) }
                                ?: sub.language?.trim()?.takeIf { it.isNotEmpty() }
                                ?: sub.languageCode?.trim()?.takeIf { it.isNotEmpty() }
                                ?: sub.locale?.trim()?.takeIf { it.isNotEmpty() }
                                ?: "und"
                            val resolvedLabel = sub.subtitleFileName?.trim()?.takeIf { it.isNotEmpty() }
                                ?: sub.label?.trim()?.takeIf { it.isNotEmpty() }
                                ?: sub.language?.trim()?.takeIf { it.isNotEmpty() }
                                ?: resolvedLang.uppercase(Locale.ROOT)
                            app.mythos.core.model.StreamSubtitle(
                                url = subUrl,
                                lang = resolvedLang,
                                label = resolvedLabel,
                            )
                        }.distinctBy { it.url }
                        playable += StreamCandidate(
                            id = "${providerId}_${idx}_${(dto.id ?: streamUrl).hashCode()}",
                            url = streamUrl,
                            title = displayTitle,
                            providerId = providerId,
                            providerName = addonName,
                            addonDisplayName = rawName,
                            rawDescription = rawDesc,
                            filename = filename,
                            resolution = parseResolution(inspect),
                            hdr = parseHdr(inspect),
                            codec = parseCodec(inspect),
                            audioLayout = parseAudioLayout(inspect),
                            audioLanguages = parseAudioLanguages(inspect),
                            releaseType = parseReleaseType(inspect, streamUrl),
                            fileSizeBytes = parseFileSizeBytes(inspect) ?: dto.behaviorHints?.videoSize?.takeIf { it > 0L },
                            headers = reqHeaders,
                            subtitles = streamSubs,
                        )
                    }
                    !extUrl.isNullOrBlank() -> {
                        external += AddonExternalLink(
                            name = dto.name ?: addonName,
                            label = dto.description ?: dto.title ?: extUrl,
                            externalUrl = extUrl,
                        )
                    }
                    !dto.infoHash.isNullOrBlank() -> skipped += dto.infoHash
                }
            }
            return AddonStreamBundle(playable, external, skipped)
        }

        private val runtimeHmRegex = Regex("""(\d+)\s*h(?:ours?|rs?)?(?:\s*(\d+)\s*m)?""", RegexOption.IGNORE_CASE)
        private val digitsRegex = Regex("""\d+""")
        private val yearRegex = Regex("""\b(19|20)\d{2}\b""")

        private val res4kRegex = Regex("""\b(2160[pi]?|4k|uhd)\b""", RegexOption.IGNORE_CASE)
        private val res1080Regex = Regex("""\b(1080[pi]?|fhd)\b""", RegexOption.IGNORE_CASE)
        private val res720Regex = Regex("""\b720[pi]?\b""", RegexOption.IGNORE_CASE)
        private val res480Regex = Regex("""\b(480[pi]?|360[pi]?)\b""", RegexOption.IGNORE_CASE)

        private val hdrDvRegex = Regex("""dolby\s*vision|\bdv\b|\bdovi\b""", RegexOption.IGNORE_CASE)
        private val hdrRegex = Regex("""\bhdr\b""", RegexOption.IGNORE_CASE)
        private val hdrHlgRegex = Regex("""\bhlg\b""", RegexOption.IGNORE_CASE)

        private val codecAv1Regex = Regex("""\bav1\b""", RegexOption.IGNORE_CASE)
        private val codecHevcRegex = Regex("""\bhevc\b|\bx265\b|\bh\.?265\b""", RegexOption.IGNORE_CASE)
        private val codecVp9Regex = Regex("""\bvp9\b""", RegexOption.IGNORE_CASE)
        private val codecH264Regex = Regex("""\bavc\b|\bx264\b|\bh\.?264\b""", RegexOption.IGNORE_CASE)

        private val mediaExtRegex = Regex("""\.(ts|m2ts|mkv|mp4|avi|webm|m3u8|mpd)\b""", RegexOption.IGNORE_CASE)
        private val relRemuxRegex = Regex("""\bremux\b""", RegexOption.IGNORE_CASE)
        private val relBlurayRegex = Regex("""\bblu-?ray\b|\bbdrip\b|\bbrrip\b""", RegexOption.IGNORE_CASE)
        private val relWebDlRegex = Regex("""\bweb-?dl\b|\bwebdl\b""", RegexOption.IGNORE_CASE)
        private val relWebRipRegex = Regex("""\bweb-?rip\b|\bwebrip\b|\bhdtv\b""", RegexOption.IGNORE_CASE)
        private val relCamRegex = Regex("""\b(hdcam|camrip|cam\.rip|\[cam\])\b""", RegexOption.IGNORE_CASE)
        private val relTsRegex = Regex("""\b(telesync|hdts|ts\.rip|\[ts\])\b""", RegexOption.IGNORE_CASE)

        private val multiAudioRegex = Regex("""\b(multi|dual[\s.-]?audio)\b""", RegexOption.IGNORE_CASE)
        private val audioLangChecks = listOf(
            "en" to Regex("""\b(eng|english)\b""", RegexOption.IGNORE_CASE),
            "bn" to Regex("""\b(ben|bangla|bengali)\b""", RegexOption.IGNORE_CASE),
            "hi" to Regex("""\b(hin|hindi)\b""", RegexOption.IGNORE_CASE),
            "ja" to Regex("""\b(jpn|jap|japanese)\b""", RegexOption.IGNORE_CASE),
            "ko" to Regex("""\b(kor|korean)\b""", RegexOption.IGNORE_CASE),
            "es" to Regex("""\b(esp|spa|spanish|latino)\b""", RegexOption.IGNORE_CASE),
            "fr" to Regex("""\b(fre|fra|french)\b""", RegexOption.IGNORE_CASE),
            "de" to Regex("""\b(ger|deu|german)\b""", RegexOption.IGNORE_CASE),
            "it" to Regex("""\b(ita|italian)\b""", RegexOption.IGNORE_CASE),
            "ar" to Regex("""\b(ara|arabic)\b""", RegexOption.IGNORE_CASE),
        )

        private fun parseResolution(text: String): VideoResolution = when {
            res4kRegex.containsMatchIn(text) -> VideoResolution.UHD_4K
            res1080Regex.containsMatchIn(text) -> VideoResolution.FHD_1080
            res720Regex.containsMatchIn(text) -> VideoResolution.HD_720
            res480Regex.containsMatchIn(text) -> VideoResolution.SD_480
            else -> VideoResolution.UNKNOWN
        }

        private fun parseHdr(text: String): HdrFormat = when {
            hdrDvRegex.containsMatchIn(text) -> HdrFormat.DOLBY_VISION
            text.contains("hdr10+", true) || text.contains("hdr10plus", true) -> HdrFormat.HDR10_PLUS
            text.contains("hdr10", true) || hdrRegex.containsMatchIn(text) -> HdrFormat.HDR10
            hdrHlgRegex.containsMatchIn(text) -> HdrFormat.HLG
            else -> HdrFormat.SDR
        }

        private fun parseCodec(text: String): VideoCodec = when {
            codecAv1Regex.containsMatchIn(text) -> VideoCodec.AV1
            codecHevcRegex.containsMatchIn(text) -> VideoCodec.HEVC
            codecVp9Regex.containsMatchIn(text) -> VideoCodec.VP9
            codecH264Regex.containsMatchIn(text) -> VideoCodec.H264
            else -> VideoCodec.UNKNOWN
        }

        private fun parseReleaseType(text: String, url: String): SourceReleaseType {
            // Strip MPEG-TS / media extensions so ".ts" streams are never misclassified as Telesync CAM!
            val sanitized = text.replace(mediaExtRegex, "")
            val cleanUrl = url.substringBefore('?')
            return when {
                cleanUrl.endsWith(".m3u8", true) || cleanUrl.endsWith(".mpd", true) -> SourceReleaseType.HLS_ADAPTIVE
                relRemuxRegex.containsMatchIn(sanitized) -> SourceReleaseType.REMUX
                relBlurayRegex.containsMatchIn(sanitized) -> SourceReleaseType.BLURAY
                relWebDlRegex.containsMatchIn(sanitized) -> SourceReleaseType.WEB_DL
                relWebRipRegex.containsMatchIn(sanitized) -> SourceReleaseType.WEB_RIP
                relCamRegex.containsMatchIn(sanitized) -> SourceReleaseType.CAM
                relTsRegex.containsMatchIn(sanitized) -> SourceReleaseType.TS
                else -> SourceReleaseType.WEB_DL
            }
        }

        private fun parseAudioLayout(text: String): String = when {
            text.contains("atmos", true) -> "Atmos"
            text.contains("7.1") -> "7.1"
            text.contains("5.1") -> "5.1"
            text.contains("2.0") || text.contains("stereo", true) -> "2.0"
            else -> "Stereo"
        }

        private fun parseAudioLanguages(text: String): List<String> {
            val found = mutableListOf<String>()
            audioLangChecks.forEach { (code, rx) -> if (rx.containsMatchIn(text)) found += code }
            if (multiAudioRegex.containsMatchIn(text)) {
                if ("en" !in found) found += "en"
                if (found.size == 1) found += "multi"
            }
            return found.distinct()
        }

        private val sizeRegex = Regex("""(\d+(?:\.\d+)?)\s*(gb|gib|mb|mib)\b""", RegexOption.IGNORE_CASE)
        private fun parseFileSizeBytes(text: String): Long? {
            val m = sizeRegex.find(text) ?: return null
            val value = m.groupValues[1].toDoubleOrNull() ?: return null
            val unit = m.groupValues[2].lowercase(Locale.ROOT)
            return if (unit.startsWith("g")) (value * 1024 * 1024 * 1024).toLong()
            else (value * 1024 * 1024).toLong()
        }
    }
}
