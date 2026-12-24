package app.mythos.core.sources.remote

import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import io.ktor.http.isSuccess
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

data class ExternalRatingBadge(
    val source: String,
    val label: String,
    val scoreText: String,
)

/**
 * Lightweight cached client for user-supplied BYO ratings APIs (MDBList & OMDb).
 * Zero calls are issued unless the user configures their own API key.
 */
@Singleton
class ExternalRatingsClient @Inject constructor(
    private val httpClient: HttpClient,
    private val json: Json,
) {
    private val mdbCache = ConcurrentHashMap<String, List<ExternalRatingBadge>>()
    private val omdbCache = ConcurrentHashMap<String, List<ExternalRatingBadge>>()

    suspend fun fetchMdbListRatings(
        imdbId: String,
        apiKey: String,
    ): List<ExternalRatingBadge> {
        val cleanId = imdbId.trim().substringBefore(':')
        val cleanKey = apiKey.trim()
        if (!cleanId.startsWith("tt", ignoreCase = true) || cleanKey.isBlank()) return emptyList()
        val key = "$cleanId:${cleanKey.hashCode()}"
        mdbCache[key]?.let { return it }
        val result = withTimeoutOrNull(5_000L) {
            try {
                val resp = httpClient.get("https://api.mdblist.com/") {
                    parameter("apikey", cleanKey)
                    parameter("i", cleanId)
                }
                if (!resp.status.isSuccess()) return@withTimeoutOrNull emptyList()
                parseMdbListRatings(resp.bodyAsText(), json)
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (_: Throwable) {
                emptyList()
            }
        }.orEmpty()
        if (result.isNotEmpty()) {
            if (mdbCache.size > 120) mdbCache.clear()
            mdbCache[key] = result
        }
        return result
    }

    suspend fun fetchOmdbRatings(
        imdbId: String,
        apiKey: String,
    ): List<ExternalRatingBadge> {
        val cleanId = imdbId.trim().substringBefore(':')
        val cleanKey = apiKey.trim()
        if (!cleanId.startsWith("tt", ignoreCase = true) || cleanKey.isBlank()) return emptyList()
        val key = "$cleanId:${cleanKey.hashCode()}"
        omdbCache[key]?.let { return it }
        val result = withTimeoutOrNull(5_000L) {
            try {
                val resp = httpClient.get("https://www.omdbapi.com/") {
                    parameter("apikey", cleanKey)
                    parameter("i", cleanId)
                }
                if (!resp.status.isSuccess()) return@withTimeoutOrNull emptyList()
                parseOmdbRatings(resp.bodyAsText(), json)
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (_: Throwable) {
                emptyList()
            }
        }.orEmpty()
        if (result.isNotEmpty()) {
            if (omdbCache.size > 120) omdbCache.clear()
            omdbCache[key] = result
        }
        return result
    }

    companion object {
        internal fun parseMdbListRatings(raw: String, json: Json): List<ExternalRatingBadge> = runCatching {
            val obj = json.parseToJsonElement(raw).jsonObject
            val arr = obj["ratings"] as? JsonArray ?: return@runCatching emptyList()
            arr.mapNotNull { el ->
                val item = el as? JsonObject ?: return@mapNotNull null
                val source = (item["source"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
                val valNum = (item["value"] as? JsonPrimitive)?.doubleOrNull ?: return@mapNotNull null
                if (valNum <= 0.0 || source.isBlank()) return@mapNotNull null
                val (label, score) = when (source.lowercase()) {
                    "imdb" -> "IMDb" to String.format(java.util.Locale.US, "%.1f", valNum)
                    "tomatoes" -> "RT" to "${valNum.toInt()}%"
                    "tomatoesaudience" -> "Popcorn" to "${valNum.toInt()}%"
                    "metacritic" -> "MC" to "${valNum.toInt()}"
                    "trakt" -> "Trakt" to "${valNum.toInt()}%"
                    "letterboxd" -> "LB" to String.format(java.util.Locale.US, "%.1f", valNum)
                    "tmdb" -> "TMDB" to "${valNum.toInt()}%"
                    else -> source.uppercase() to if (valNum <= 10.0) String.format(java.util.Locale.US, "%.1f", valNum) else "${valNum.toInt()}"
                }
                ExternalRatingBadge(source = source.lowercase(), label = label, scoreText = score)
            }
        }.getOrDefault(emptyList())

        internal fun parseOmdbRatings(raw: String, json: Json): List<ExternalRatingBadge> = runCatching {
            val obj = json.parseToJsonElement(raw).jsonObject
            if ((obj["Response"] as? JsonPrimitive)?.contentOrNull.equals("False", ignoreCase = true)) {
                return@runCatching emptyList()
            }
            val out = mutableListOf<ExternalRatingBadge>()
            val imdb = (obj["imdbRating"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
            if (imdb.isNotBlank() && !imdb.equals("N/A", true)) {
                out += ExternalRatingBadge("imdb", "IMDb", imdb)
            }
            val arr = obj["Ratings"] as? JsonArray
            arr?.forEach { el ->
                val item = el as? JsonObject ?: return@forEach
                val src = (item["Source"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
                val v = (item["Value"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
                if (v.isBlank() || v.equals("N/A", true)) return@forEach
                when {
                    src.contains("Rotten Tomatoes", true) -> out += ExternalRatingBadge("tomatoes", "RT", v)
                    src.contains("Metacritic", true) -> out += ExternalRatingBadge("metacritic", "MC", v.substringBefore('/'))
                }
            }
            out.distinctBy { it.source }
        }.getOrDefault(emptyList())
    }
}
