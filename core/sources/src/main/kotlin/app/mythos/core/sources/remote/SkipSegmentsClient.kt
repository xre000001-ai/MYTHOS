package app.mythos.core.sources.remote

import app.mythos.core.model.SkipInterval
import app.mythos.core.model.SkipIntervalRules
import app.mythos.core.model.SkipSegmentType
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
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
        animeSkipEnabled: Boolean = false,
        animeSkipClientId: String = "",
        introDbApiKey: String = "",
        preferredAnimeSource: String = "IMDB",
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

        val animePref = preferredAnimeSource.trim().uppercase()
        val preferAnimeDb = animePref == "MAL" || animePref == "KITSU"
        val durBucket = if (durationMs > 0L) durationMs / 60_000L else 0L
        val keySuffix = "${if (animeSkipEnabled && animeSkipClientId.isNotBlank()) ":as1" else ""}${if (introDbApiKey.isNotBlank()) ":idb1" else ""}:$animePref"
        val cacheKey = if (isMovie) {
            "movie:${imdbId ?: tmdbId ?: kitsuId ?: directMalId}:$durBucket$keySuffix"
        } else {
            "tv:${imdbId ?: tmdbId ?: kitsuId ?: directMalId}:S${seasonNumber ?: 0}E${episodeNumber ?: 0}:$durBucket$keySuffix"
        }
        cache[cacheKey]?.let { return@coroutineScope it }

        val theIntroDbJob = async {
            if ((imdbId != null || tmdbId != null) && (isMovie || (seasonNumber != null && episodeNumber != null))) {
                fetchFromTheIntroDb(imdbId = imdbId, tmdbId = tmdbId, isMovie = isMovie, season = seasonNumber, episode = episodeNumber, durationMs = durationMs)
            } else emptyList()
        }
        val introDbJob = async {
            if (imdbId != null && (isMovie || (seasonNumber != null && episodeNumber != null))) {
                fetchFromIntroDb(imdbId = imdbId, isMovie = isMovie, season = seasonNumber, episode = episodeNumber, apiKey = introDbApiKey)
            } else emptyList()
        }
        val aniSkipJob = async {
            val ep = episodeNumber ?: return@async emptyList()
            if (isMovie) return@async emptyList()
            val malId = when (animePref) {
                "KITSU" -> kitsuId?.let { resolveKitsuToMal(it) }
                    ?: directMalId
                    ?: imdbId?.let { if ((seasonNumber ?: 1) == 1) resolveImdbToMal(it) else null }
                else -> directMalId
                    ?: kitsuId?.let { resolveKitsuToMal(it) }
                    ?: imdbId?.let { if ((seasonNumber ?: 1) == 1) resolveImdbToMal(it) else null }
            }
            val fromAniSkip = if (malId != null) fetchFromAniSkip(malId, ep) else emptyList()
            if (fromAniSkip.isNotEmpty() || !animeSkipEnabled || animeSkipClientId.isBlank() || malId == null) {
                fromAniSkip
            } else {
                fetchFromAnimeSkip(malId, ep, animeSkipClientId)
            }
        }

        val theIntroDb = theIntroDbJob.await()
        val introDb = introDbJob.await()
        val hasPrimaryIntro = (theIntroDb + introDb).any { it.type == SkipSegmentType.INTRO }
        val aniSkip = if (hasPrimaryIntro && !preferAnimeDb && directMalId == null && kitsuId == null) {
            aniSkipJob.cancel()
            emptyList()
        } else {
            aniSkipJob.await()
        }

        val merged = if (preferAnimeDb && aniSkip.isNotEmpty()) {
            SkipIntervalRules.mergeByPriority(
                theIntroDb = aniSkip,
                introDb = theIntroDb,
                aniSkip = introDb,
                isMovie = isMovie,
            )
        } else {
            SkipIntervalRules.mergeByPriority(
                theIntroDb = theIntroDb,
                introDb = introDb,
                aniSkip = aniSkip,
                isMovie = isMovie,
            )
        }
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
    ): List<SkipInterval> = withTimeoutOrNull(4_500L) {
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
        apiKey: String = "",
    ): List<SkipInterval> = withTimeoutOrNull(4_500L) {
        val url = if (isMovie) {
            "https://api.introdb.app/segments?imdb_id=$imdbId&is_movie=true"
        } else {
            "https://api.introdb.app/segments?imdb_id=$imdbId&season=$season&episode=$episode"
        }
        fetchJsonText(url, bearerOrKey = apiKey.takeIf { it.isNotBlank() })?.let { parseIntroDbResponse(it, json, isMovie) }
    }.orEmpty()

    private suspend fun fetchFromAniSkip(
        malId: String,
        episode: Int,
    ): List<SkipInterval> = withTimeoutOrNull(3_500L) {
        val url = "https://api.aniskip.com/v2/skip-times/$malId/$episode?types=op&types=ed&types=recap&types=mixed-op&types=mixed-ed&episodeLength=0"
        fetchJsonText(url)?.let { parseAniSkipResponse(it, json) }
    }.orEmpty()

    private suspend fun resolveImdbToMal(imdbId: String): String? {
        val key = "imdb:$imdbId"
        malIdCache[key]?.let { return it.takeUnless { v -> v == NONE_MARKER } }
        val resolved = withTimeoutOrNull(3_000L) {
            val text = fetchJsonText("https://arm.haglund.dev/api/v2/imdb?id=$imdbId&include=myanimelist") ?: return@withTimeoutOrNull null
            runCatching {
                json.decodeFromString<List<ArmIdEntry>>(text).firstOrNull()?.myanimelist?.toString()
            }.getOrNull()
        }
        if (malIdCache.size > MAX_CACHE_ENTRIES) malIdCache.clear()
        malIdCache[key] = resolved ?: NONE_MARKER
        return resolved
    }

    private suspend fun resolveKitsuToMal(kitsuId: String): String? {
        val key = "kitsu:$kitsuId"
        malIdCache[key]?.let { return it.takeUnless { v -> v == NONE_MARKER } }
        val resolved = withTimeoutOrNull(3_000L) {
            val text = fetchJsonText("https://arm.haglund.dev/api/v2/ids?source=kitsu&id=$kitsuId&include=myanimelist") ?: return@withTimeoutOrNull null
            runCatching {
                json.decodeFromString<ArmIdEntry>(text).myanimelist?.toString()
            }.getOrNull()
        }
        if (malIdCache.size > MAX_CACHE_ENTRIES) malIdCache.clear()
        malIdCache[key] = resolved ?: NONE_MARKER
        return resolved
    }

    private suspend fun fetchFromAnimeSkip(
        malId: String,
        episode: Int,
        clientId: String,
    ): List<SkipInterval> = withTimeoutOrNull(3_500L) {
        val query = """{"query":"query{findShowsByExternalId(service:MYANIMELIST,serviceId:\"$malId\"){episodes{number timestamps{at type{name}}}}}"}"""
        try {
            val resp = httpClient.post("https://api.anime-skip.com/graphql") {
                header("X-Client-ID", clientId.trim())
                contentType(ContentType.Application.Json)
                setBody(query)
            }
            if (!resp.status.isSuccess()) return@withTimeoutOrNull emptyList()
            parseAnimeSkipGraphQl(resp.bodyAsText(), episode, json)
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            emptyList()
        }
    }.orEmpty()

    suspend fun submitIntroDbSegment(
        imdbId: String,
        season: Int?,
        episode: Int?,
        segmentType: String,
        startSec: Double,
        endSec: Double,
        apiKey: String,
    ): Boolean = withTimeoutOrNull(6_000L) {
        val cleanImdb = IMDB_REGEX.find(imdbId.trim())?.value ?: return@withTimeoutOrNull false
        val cleanType = segmentType.trim().lowercase()
        if (cleanType !in ALLOWED_INTRO_DB_TYPES || apiKey.isBlank() || !startSec.isFinite() || !endSec.isFinite() || startSec < 0.0 || endSec <= startSec) {
            return@withTimeoutOrNull false
        }
        runCatching {
            val payload = buildString {
                append("""{"imdb_id":"$cleanImdb","type":"$cleanType","start_sec":$startSec,"end_sec":$endSec""")
                if (season != null && episode != null && season >= 0 && episode >= 0) {
                    append(""","season":$season,"episode":$episode""")
                }
                append("}")
            }
            val resp = httpClient.post("https://api.introdb.app/submit") {
                header("Authorization", "Bearer ${apiKey.trim()}")
                contentType(ContentType.Application.Json)
                setBody(payload)
            }
            resp.status.isSuccess()
        }.getOrDefault(false)
    } ?: false

    private suspend fun fetchJsonText(url: String, bearerOrKey: String? = null): String? = try {
        val resp = httpClient.get(url) {
            if (!bearerOrKey.isNullOrBlank()) {
                header("Authorization", "Bearer ${bearerOrKey.trim()}")
            }
        }
        if (!resp.status.isSuccess()) null else resp.bodyAsText()
    } catch (ce: CancellationException) {
        throw ce
    } catch (_: Throwable) {
        null
    }

    companion object {
        private const val MAX_CACHE_ENTRIES = 200
        private const val NONE_MARKER = "__none__"
        private val IMDB_REGEX = Regex("""tt\d{7,9}""")
        private val ALLOWED_INTRO_DB_TYPES = setOf("intro", "recap", "outro", "credits", "preview")

        internal fun parseAnimeSkipGraphQl(
            raw: String,
            episodeNumber: Int,
            json: Json,
        ): List<SkipInterval> = runCatching {
            val dto = json.decodeFromString<AnimeSkipGraphQlResponse>(raw)
            val ep = dto.data?.findShowsByExternalId
                ?.flatMap { it.episodes }
                ?.firstOrNull { it.number?.toDoubleOrNull()?.toInt() == episodeNumber }
                ?: return@runCatching emptyList()
            val sorted = ep.timestamps.sortedBy { it.at }
            buildList {
                sorted.forEachIndexed { idx, ts ->
                    val name = ts.type?.name.orEmpty().lowercase()
                    val segType = when {
                        name.contains("intro") || name == "opening" -> SkipSegmentType.INTRO
                        name.contains("recap") -> SkipSegmentType.RECAP
                        name.contains("credits") || name.contains("outro") || name == "ending" -> SkipSegmentType.OUTRO
                        name.contains("preview") -> SkipSegmentType.PREVIEW
                        else -> null
                    } ?: return@forEachIndexed
                    val nextAt = sorted.getOrNull(idx + 1)?.at ?: return@forEachIndexed
                    val startMs = (ts.at * 1000.0).toLong().coerceAtLeast(0L)
                    val endMs = (nextAt * 1000.0).toLong()
                    if (endMs > startMs + 5_000L) {
                        add(SkipInterval(startMs, endMs, segType, "animeskip"))
                    }
                }
            }
        }.getOrDefault(emptyList())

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

@Serializable
private data class AnimeSkipGraphQlResponse(
    val data: AnimeSkipData? = null,
)

@Serializable
private data class AnimeSkipData(
    val findShowsByExternalId: List<AnimeSkipShow> = emptyList(),
)

@Serializable
private data class AnimeSkipShow(
    val episodes: List<AnimeSkipEpisode> = emptyList(),
)

@Serializable
private data class AnimeSkipEpisode(
    val number: String? = null,
    val timestamps: List<AnimeSkipTimestamp> = emptyList(),
)

@Serializable
private data class AnimeSkipTimestamp(
    val at: Double = 0.0,
    val type: AnimeSkipType? = null,
)

@Serializable
private data class AnimeSkipType(
    val name: String = "",
)
