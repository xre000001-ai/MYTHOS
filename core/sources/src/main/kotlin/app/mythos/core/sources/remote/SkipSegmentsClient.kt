package app.mythos.core.sources.remote

import app.mythos.core.model.SkipInterval
import app.mythos.core.model.SkipIntervalRules
import app.mythos.core.model.SkipSegmentType
import app.mythos.core.network.isRetryableHttpStatus
import app.mythos.core.network.isTransientTransportFailure
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Fetches real intro, recap, outro, movie-credits, and post-credits timestamps from
 * public zero-auth community databases (same multi-source strategy as NuvioMobile-Enhanced):
 *  1. TheIntroDB v4 (https://api.theintrodb.org/v4/media) — IMDb / TMDB, TV + Movies
 *  2. IntroDB.app   (https://api.introdb.app/segments)    — IMDb, TV + Movies
 *  3. ARM + AniSkip v2 (https://arm.haglund.dev + https://api.aniskip.com/v2) — Anime OP/ED/Recap
 */
@Singleton
class SkipSegmentsClient @Inject constructor(
    private val httpClient: HttpClient,
    private val json: Json,
) {
    private val cache = ConcurrentHashMap<String, List<SkipInterval>>()
    private val malIdCache = ConcurrentHashMap<String, String>()

    suspend fun fetchSegments(
        mediaId: String,
        mediaType: String,
        seasonNumber: Int?,
        episodeNumber: Int?,
        durationMs: Long = 0L,
    ): List<SkipInterval> = coroutineScope {
        val cleanId = mediaId.trim()
        if (cleanId.isBlank() || mediaType.equals("live", ignoreCase = true)) {
            return@coroutineScope emptyList()
        }
        val isMovie = mediaType.equals("movie", ignoreCase = true) ||
            (seasonNumber == null && episodeNumber == null && !cleanId.startsWith("kitsu:", true) && !cleanId.startsWith("mal:", true))

        val imdbId = IMDB_REGEX.find(cleanId)?.value
        val tmdbId = when {
            cleanId.startsWith("tmdb:", ignoreCase = true) ->
                cleanId.substringAfter(':').substringBefore(':').takeIf { it.all(Char::isDigit) }
            else -> null
        }
        val kitsuId = when {
            cleanId.startsWith("kitsu:", ignoreCase = true) ->
                cleanId.substringAfter(':').substringBefore(':').takeIf { it.all(Char::isDigit) }
            else -> null
        }
        val directMalId = when {
            cleanId.startsWith("mal:", ignoreCase = true) ->
                cleanId.substringAfter(':').substringBefore(':').takeIf { it.all(Char::isDigit) }
            else -> null
        }

        if (imdbId == null && tmdbId == null && kitsuId == null && directMalId == null) {
            return@coroutineScope emptyList()
        }

        val durBucket = if (durationMs > 0L) durationMs / 60_000L else 0L
        val baseKey = if (isMovie) {
            "movie:${imdbId ?: tmdbId ?: kitsuId ?: directMalId}"
        } else {
            "tv:${imdbId ?: tmdbId ?: kitsuId ?: directMalId}:S${seasonNumber ?: 0}E${episodeNumber ?: 0}"
        }
        val cacheKey = "$baseKey:$durBucket"
        cache[cacheKey]?.let { return@coroutineScope it }
        // Reuse non-empty segments fetched before player duration resolved (`durBucket = 0`) to avoid double-fetching.
        if (durBucket > 0L) {
            cache["$baseKey:0"]?.takeIf { it.isNotEmpty() }?.let { cached ->
                cache[cacheKey] = cached
                return@coroutineScope cached
            }
        }

        val theIntroDbJob = async {
            if ((imdbId != null || tmdbId != null) && (isMovie || (seasonNumber != null && episodeNumber != null))) {
                fetchFromTheIntroDb(imdbId = imdbId, tmdbId = tmdbId, isMovie = isMovie, season = seasonNumber, episode = episodeNumber, durationMs = durationMs)
            } else emptyList()
        }
        val introDbJob = async {
            if (imdbId != null && (isMovie || (seasonNumber != null && episodeNumber != null))) {
                fetchFromIntroDb(imdbId = imdbId, isMovie = isMovie, season = seasonNumber, episode = episodeNumber)
            } else emptyList()
        }
        val aniSkipJob = async {
            val ep = episodeNumber ?: return@async emptyList()
            if (isMovie) return@async emptyList()
            val malId = directMalId
                ?: kitsuId?.let { resolveKitsuToMal(it) }
                ?: imdbId?.let { if ((seasonNumber ?: 1) == 1) resolveImdbToMal(it) else null }
            if (malId != null) fetchFromAniSkip(malId, ep) else emptyList()
        }

        val theIntroDb = theIntroDbJob.await()
        val introDb = introDbJob.await()
        val hasPrimaryIntro = (theIntroDb + introDb).any { it.type == SkipSegmentType.INTRO }
        val aniSkip = if (hasPrimaryIntro && directMalId == null && kitsuId == null) {
            aniSkipJob.cancel()
            emptyList()
        } else {
            aniSkipJob.await()
        }

        val merged = SkipIntervalRules.mergeByPriority(
            theIntroDb = theIntroDb,
            introDb = introDb,
            aniSkip = aniSkip,
            isMovie = isMovie,
        )
        // Only cache definitive results or empty when duration is known (so open-ended credits resolve properly later).
        if (merged.isNotEmpty() || durationMs > 0L) {
            if (cache.size > MAX_CACHE_ENTRIES) cache.clear()
            cache[cacheKey] = merged
        }
        merged
    }

    private suspend fun fetchFromTheIntroDb(
        imdbId: String?,
        tmdbId: String?,
        isMovie: Boolean,
        season: Int?,
        episode: Int?,
        durationMs: Long,
    ): List<SkipInterval> = withTimeoutOrNull(8_000L) {
        val params = buildList {
            if (imdbId != null) add("imdb_id=$imdbId")
            else if (tmdbId != null) add("tmdb_id=$tmdbId")
            if (!isMovie && season != null && episode != null) {
                add("season=$season")
                add("episode=$episode")
            }
            if (durationMs > 0L) add("duration_ms=$durationMs")
        }.joinToString("&")
        val url = "https://api.theintrodb.org/v4/media?$params"
        fetchJsonText(url)?.let { parseTheIntroDbResponse(it, json, durationMs) }
    }.orEmpty()

    private suspend fun fetchFromIntroDb(
        imdbId: String,
        isMovie: Boolean,
        season: Int?,
        episode: Int?,
    ): List<SkipInterval> = withTimeoutOrNull(8_000L) {
        val url = if (isMovie) {
            "https://api.introdb.app/segments?imdb_id=$imdbId&is_movie=true"
        } else {
            "https://api.introdb.app/segments?imdb_id=$imdbId&season=$season&episode=$episode"
        }
        fetchJsonText(url)?.let { parseIntroDbResponse(it, json, isMovie) }
    }.orEmpty()

    private suspend fun fetchFromAniSkip(
        malId: String,
        episode: Int,
    ): List<SkipInterval> = withTimeoutOrNull(7_000L) {
        val url = "https://api.aniskip.com/v2/skip-times/$malId/$episode?types=op&types=ed&types=recap&types=mixed-op&types=mixed-ed&episodeLength=0"
        fetchJsonText(url)?.let { parseAniSkipResponse(it, json) }
    }.orEmpty()

    private suspend fun resolveImdbToMal(imdbId: String): String? {
        val key = "imdb:$imdbId"
        malIdCache[key]?.let { return it.takeUnless { v -> v == NONE_MARKER } }
        var transientFailure = false
        val resolved = withTimeoutOrNull(9_000L) {
            when (val res = fetchJsonOutcome("https://arm.haglund.dev/api/v2/imdb?id=$imdbId&include=myanimelist")) {
                is FetchOutcome.Ok -> runCatching {
                    json.decodeFromString<List<ArmIdEntry>>(res.text).firstOrNull()?.myanimelist?.toString()
                }.getOrNull()
                FetchOutcome.ConfirmedMissing -> null
                FetchOutcome.TransientFailure -> {
                    transientFailure = true
                    null
                }
            }
        } ?: run {
            transientFailure = true
            null
        }
        if (resolved != null) {
            if (malIdCache.size > MAX_CACHE_ENTRIES) malIdCache.clear()
            malIdCache[key] = resolved
        } else if (!transientFailure) {
            if (malIdCache.size > MAX_CACHE_ENTRIES) malIdCache.clear()
            malIdCache[key] = NONE_MARKER
        }
        return resolved
    }

    private suspend fun resolveKitsuToMal(kitsuId: String): String? {
        val key = "kitsu:$kitsuId"
        malIdCache[key]?.let { return it.takeUnless { v -> v == NONE_MARKER } }
        var transientFailure = false
        val resolved = withTimeoutOrNull(9_000L) {
            when (val res = fetchJsonOutcome("https://arm.haglund.dev/api/v2/ids?source=kitsu&id=$kitsuId&include=myanimelist")) {
                is FetchOutcome.Ok -> runCatching {
                    json.decodeFromString<ArmIdEntry>(res.text).myanimelist?.toString()
                }.getOrNull()
                FetchOutcome.ConfirmedMissing -> null
                FetchOutcome.TransientFailure -> {
                    transientFailure = true
                    null
                }
            }
        } ?: run {
            transientFailure = true
            null
        }
        if (resolved != null) {
            if (malIdCache.size > MAX_CACHE_ENTRIES) malIdCache.clear()
            malIdCache[key] = resolved
        } else if (!transientFailure) {
            if (malIdCache.size > MAX_CACHE_ENTRIES) malIdCache.clear()
            malIdCache[key] = NONE_MARKER
        }
        return resolved
    }

    private sealed interface FetchOutcome {
        data class Ok(val text: String) : FetchOutcome
        data object ConfirmedMissing : FetchOutcome
        data object TransientFailure : FetchOutcome
    }

    private suspend fun fetchJsonText(url: String): String? =
        (fetchJsonOutcome(url) as? FetchOutcome.Ok)?.text

    private suspend fun fetchJsonOutcome(url: String): FetchOutcome {
        val backoffMs = longArrayOf(250L, 650L, 1_400L)
        repeat(4) { attempt ->
            try {
                val resp = httpClient.get(url)
                if (resp.status.isSuccess()) {
                    return FetchOutcome.Ok(resp.bodyAsText())
                }
                val code = resp.status.value
                if (!isRetryableHttpStatus(code)) {
                    return if (code == 404 || code == 410 || code == 400) {
                        FetchOutcome.ConfirmedMissing
                    } else {
                        FetchOutcome.TransientFailure
                    }
                }
                if (attempt == 3) return FetchOutcome.TransientFailure
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                if (attempt == 3 || !isTransientTransportFailure(t)) {
                    return FetchOutcome.TransientFailure
                }
            }
            delay(RetryPolicy.jitterDelayMs(backoffMs[attempt]))
        }
        return FetchOutcome.TransientFailure
    }

    companion object {
        private const val MAX_CACHE_ENTRIES = 200
        private const val NONE_MARKER = "__none__"
        private val IMDB_REGEX = Regex("""tt\d{7,9}""")

        internal fun parseTheIntroDbResponse(
            raw: String,
            json: Json,
            durationMs: Long = 0L,
        ): List<SkipInterval> = runCatching {
            val dto = json.decodeFromString<TheIntroDbResponse>(raw)
            val fallbackEnd = if (durationMs > 0L) durationMs else Long.MAX_VALUE / 2L
            buildList {
                dto.intro.firstOrNull()?.toInterval(SkipSegmentType.INTRO, fallbackEnd, "theintrodb")?.let(::add)
                dto.recap.firstOrNull()?.toInterval(SkipSegmentType.RECAP, fallbackEnd, "theintrodb")?.let(::add)
                dto.credits.firstOrNull()?.toInterval(
                    if (dto.type.equals("movie", ignoreCase = true)) SkipSegmentType.MOVIE_CREDITS else SkipSegmentType.OUTRO,
                    fallbackEnd,
                    "theintrodb",
                )?.let(::add)
                dto.preview.firstOrNull()?.toInterval(SkipSegmentType.PREVIEW, fallbackEnd, "theintrodb")?.let(::add)
            }
        }.getOrDefault(emptyList())

        internal fun parseIntroDbResponse(
            raw: String,
            json: Json,
            isMovie: Boolean,
        ): List<SkipInterval> = runCatching {
            val dto = json.decodeFromString<IntroDbResponse>(raw)
            val credits = dto.outro?.toInterval(
                if (isMovie) SkipSegmentType.MOVIE_CREDITS else SkipSegmentType.OUTRO,
                "introdb",
            )
            val postCredits = dto.postCredits?.toInterval(SkipSegmentType.POST_CREDITS, "introdb")
            buildList {
                dto.intro?.toInterval(SkipSegmentType.INTRO, "introdb")?.let(::add)
                dto.recap?.toInterval(SkipSegmentType.RECAP, "introdb")?.let(::add)
                if (credits != null && postCredits != null && postCredits.startMs < credits.endMs && postCredits.endMs > credits.startMs) {
                    val trimmed = credits.copy(endMs = postCredits.startMs)
                    if (trimmed.endMs > trimmed.startMs + 2_000L) add(trimmed)
                } else {
                    credits?.let(::add)
                }
                postCredits?.let(::add)
            }
        }.getOrDefault(emptyList())

        internal fun parseAniSkipResponse(
            raw: String,
            json: Json,
        ): List<SkipInterval> = runCatching {
            val dto = json.decodeFromString<AniSkipResponse>(raw)
            if (!dto.found) return@runCatching emptyList()
            dto.results.orEmpty().mapNotNull { item ->
                val startMs = (item.interval.startTime * 1_000.0).toLong()
                val endMs = (item.interval.endTime * 1_000.0).toLong()
                if (startMs < 0L || endMs <= startMs + 2_000L) return@mapNotNull null
                val type = when (item.skipType.trim().lowercase()) {
                    "op", "mixed-op" -> SkipSegmentType.INTRO
                    "ed", "mixed-ed" -> SkipSegmentType.OUTRO
                    "recap" -> SkipSegmentType.RECAP
                    else -> return@mapNotNull null
                }
                SkipInterval(startMs, endMs, type, "aniskip")
            }
        }.getOrDefault(emptyList())

        private fun TheIntroDbSegment.toInterval(
            type: SkipSegmentType,
            fallbackEndMs: Long,
            provider: String,
        ): SkipInterval? {
            val s = (startMs ?: 0L).coerceAtLeast(0L)
            val e = endMs ?: fallbackEndMs
            if (e <= s + 2_000L) return null
            return SkipInterval(s, e, type, provider)
        }

        private fun IntroDbSegment.toInterval(
            type: SkipSegmentType,
            provider: String,
        ): SkipInterval? {
            val s = startMs ?: startSec?.let { (it * 1_000.0).toLong() } ?: return null
            val e = endMs ?: endSec?.let { (it * 1_000.0).toLong() } ?: return null
            if (s < 0L || e <= s + 2_000L) return null
            return SkipInterval(s, e, type, provider)
        }
    }
}

@Serializable
private data class TheIntroDbResponse(
    val type: String? = null,
    val intro: List<TheIntroDbSegment> = emptyList(),
    val recap: List<TheIntroDbSegment> = emptyList(),
    val credits: List<TheIntroDbSegment> = emptyList(),
    val preview: List<TheIntroDbSegment> = emptyList(),
)

@Serializable
private data class TheIntroDbSegment(
    @SerialName("start_ms") val startMs: Long? = null,
    @SerialName("end_ms") val endMs: Long? = null,
)

@Serializable
private data class IntroDbResponse(
    val intro: IntroDbSegment? = null,
    val recap: IntroDbSegment? = null,
    val outro: IntroDbSegment? = null,
    @SerialName("post_credits") val postCredits: IntroDbSegment? = null,
)

@Serializable
private data class IntroDbSegment(
    @SerialName("start_sec") val startSec: Double? = null,
    @SerialName("end_sec") val endSec: Double? = null,
    @SerialName("start_ms") val startMs: Long? = null,
    @SerialName("end_ms") val endMs: Long? = null,
)

@Serializable
private data class AniSkipResponse(
    val found: Boolean = false,
    val results: List<AniSkipItem>? = null,
)

@Serializable
private data class AniSkipItem(
    val interval: AniSkipInterval,
    @SerialName("skipType") val skipType: String,
)

@Serializable
private data class AniSkipInterval(
    @SerialName("startTime") val startTime: Double,
    @SerialName("endTime") val endTime: Double,
)

@Serializable
private data class ArmIdEntry(
    val myanimelist: Int? = null,
)
