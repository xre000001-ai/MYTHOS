package app.mythos.core.sources.remote

import app.mythos.core.model.CatalogOrganizer
import app.mythos.core.model.CastMember
import app.mythos.core.model.CollectionTmdbSourceType
import app.mythos.core.model.MediaItem
import app.mythos.core.model.MediaKind
import app.mythos.core.model.MythosCollectionTmdbSource
import app.mythos.core.model.NuvioCollectionCodec
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import io.ktor.http.isSuccess
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

data class TmdbCompanyBadge(
    val id: Long = 0L,
    val name: String,
    val logoUrl: String? = null,
    val originCountry: String = "",
)

data class TmdbEnrichment(
    val tmdbId: Long,
    val imdbId: String? = null,
    val meta: MediaItem,
    val recommendations: List<MediaItem> = emptyList(),
    val collectionTitle: String = "",
    val collectionItems: List<MediaItem> = emptyList(),
    val collectionId: Long? = null,
    val studios: List<String> = emptyList(),
    val networks: List<String> = emptyList(),
    val studioBadges: List<TmdbCompanyBadge> = emptyList(),
    val networkBadges: List<TmdbCompanyBadge> = emptyList(),
    val artworkUrls: List<String> = emptyList(),
    val seasonPosters: List<Pair<Int, String>> = emptyList(),
)

/**
 * Pure JSON parsing & normalization helpers for TMDB API v3/v4 responses.
 */
object TmdbParser {
    private const val IMAGE_W780 = "https://image.tmdb.org/t/p/w780"
    private const val IMAGE_W500 = "https://image.tmdb.org/t/p/w500"
    private const val IMAGE_W342 = "https://image.tmdb.org/t/p/w342"
    private const val IMAGE_W1280 = "https://image.tmdb.org/t/p/w1280"
    private const val IMAGE_ORIGINAL = "https://image.tmdb.org/t/p/original"

    const val MAX_RECOMMENDATIONS = 20

    private val movieGenres = mapOf(
        28 to "Action", 12 to "Adventure", 16 to "Animation", 35 to "Comedy",
        80 to "Crime", 99 to "Documentary", 18 to "Drama", 10751 to "Family",
        14 to "Fantasy", 36 to "History", 27 to "Horror", 10402 to "Music",
        9648 to "Mystery", 10749 to "Romance", 878 to "Sci-Fi", 10770 to "TV Movie",
        53 to "Thriller", 10752 to "War", 37 to "Western",
    )

    private val tvGenres = mapOf(
        10759 to "Action & Adventure", 16 to "Animation", 35 to "Comedy", 80 to "Crime",
        99 to "Documentary", 18 to "Drama", 10751 to "Family", 10762 to "Kids",
        9648 to "Mystery", 10763 to "News", 10764 to "Reality", 10765 to "Sci-Fi & Fantasy",
        10766 to "Soap", 10767 to "Talk", 10768 to "War & Politics", 37 to "Western",
    )

    /**
     * Auto-detect TMDB v4 Read Access Token (JWT) vs classic v3 API key.
     */
    fun isBearerToken(apiKey: String): Boolean {
        val trimmed = apiKey.trim()
        return trimmed.count { it == '.' } >= 2 && trimmed.length > 40
    }

    fun isReleased(dateStr: String?, todayIso: String): Boolean {
        val clean = dateStr?.trim().orEmpty()
        if (clean.length < 10) return false
        return clean.take(10) <= todayIso
    }

    fun parseYear(dateStr: String?): Int =
        dateStr?.trim()?.take(4)?.toIntOrNull() ?: 0

    fun imageUrl(path: String?, size: String = IMAGE_W780): String? {
        val clean = path?.trim().orEmpty()
        if (clean.isEmpty() || clean.equals("null", true)) return null
        return if (CatalogOrganizer.isHttpUrl(clean)) clean else "$size$clean"
    }

    fun extractTmdbIdFromFindResponse(obj: JsonObject, isSeries: Boolean): Long? {
        val primaryKey = if (isSeries) "tv_results" else "movie_results"
        val fallbackKey = if (isSeries) "movie_results" else "tv_results"
        val primary = (obj[primaryKey] as? JsonArray)?.firstOrNull() as? JsonObject
        val fallback = (obj[fallbackKey] as? JsonArray)?.firstOrNull() as? JsonObject
        return (primary ?: fallback)?.long("id")
    }

    fun extractTmdbIdFromSearchResponse(obj: JsonObject, preferredYear: Int): Long? {
        val results = (obj["results"] as? JsonArray)?.mapNotNull { it as? JsonObject } ?: return null
        if (results.isEmpty()) return null
        val exactYear = if (preferredYear > 1900) {
            results.firstOrNull {
                val d = it.str("release_date") ?: it.str("first_air_date")
                parseYear(d) == preferredYear
            }
        } else {
            null
        }
        return (exactYear ?: results.first()).long("id")
    }

    fun parseDetails(
        obj: JsonObject,
        mediaType: String,
        requestedId: String,
        todayIso: String = LocalDate.now().toString(),
    ): TmdbEnrichment? {
        val tmdbId = obj.long("id") ?: return null
        val isSeries = mediaType.equals("series", true) || mediaType.equals("tv", true) || mediaType.equals("anime", true)
        val title = (if (isSeries) obj.str("name") else obj.str("title"))
            ?: obj.str("title")
            ?: obj.str("name")
            ?: return null
        val originalTitle = (if (isSeries) obj.str("original_name") else obj.str("original_title"))
            ?.takeIf { it.isNotBlank() && !it.equals(title, ignoreCase = true) }
        val dateStr = if (isSeries) obj.str("first_air_date") else obj.str("release_date")
        val runtime = if (isSeries) {
            (obj["episode_run_time"] as? JsonArray)
                ?.firstOrNull()
                ?.let { (it as? JsonPrimitive)?.intOrNull }
                ?.takeIf { it > 0 }
                ?: (obj["last_episode_to_air"] as? JsonObject)?.int("runtime")?.takeIf { it > 0 }
        } else {
            obj.int("runtime")?.takeIf { it > 0 }
        }

        val genres = (obj["genres"] as? JsonArray)?.mapNotNull { el ->
            (el as? JsonObject)?.str("name")?.takeIf { it.isNotBlank() }
        }.orEmpty()

        val countries = (obj["production_countries"] as? JsonArray)?.mapNotNull { el ->
            (el as? JsonObject)?.str("name")?.takeIf { it.isNotBlank() }
        }.orEmpty()

        val credits = obj["credits"] as? JsonObject
        val cast = (credits?.get("cast") as? JsonArray)?.mapNotNull { el ->
            val m = el as? JsonObject ?: return@mapNotNull null
            val name = m.str("name")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            CastMember(
                name = name,
                role = m.str("character").orEmpty(),
                avatarUrl = imageUrl(m.str("profile_path"), IMAGE_W342),
            )
        }?.take(16).orEmpty()

        val crew = (credits?.get("crew") as? JsonArray)?.mapNotNull { it as? JsonObject }.orEmpty()
        val directors = if (isSeries) {
            (obj["created_by"] as? JsonArray)?.mapNotNull { (it as? JsonObject)?.str("name") }.orEmpty()
                .ifEmpty {
                    crew.filter { it.str("job").equals("Director", true) }
                        .mapNotNull { it.str("name") }
                        .distinct()
                }
        } else {
            crew.filter { it.str("job").equals("Director", true) }
                .mapNotNull { it.str("name") }
                .distinct()
        }.take(4)

        val writers = crew.filter {
            val job = it.str("job").orEmpty()
            job.equals("Screenplay", true) || job.equals("Writer", true) || job.equals("Story", true)
        }.mapNotNull { it.str("name") }.distinct().take(5)

        val trailerUrl = extractTrailerUrl(obj["videos"] as? JsonObject)
        val logoUrl = extractLogoUrl(obj["images"] as? JsonObject)
        val externalIds = obj["external_ids"] as? JsonObject
        val imdbId = (externalIds?.str("imdb_id") ?: obj.str("imdb_id"))
            ?.takeIf { it.length > 2 && it.startsWith("tt", ignoreCase = true) }

        val collectionObj = obj["belongs_to_collection"] as? JsonObject
        val collectionId = collectionObj?.long("id")
        val collectionName = collectionObj?.str("name").orEmpty()

        val studioBadges = (obj["production_companies"] as? JsonArray)?.mapNotNull { el ->
            val o = el as? JsonObject ?: return@mapNotNull null
            val name = o.str("name")?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            TmdbCompanyBadge(
                id = o.long("id") ?: 0L,
                name = name,
                logoUrl = imageUrl(o.str("logo_path"), IMAGE_W500),
                originCountry = o.str("origin_country").orEmpty(),
            )
        }?.distinctBy { it.name.lowercase() }?.take(12).orEmpty()
        val studios = studioBadges.map { it.name }

        val networkBadges = (obj["networks"] as? JsonArray)?.mapNotNull { el ->
            val o = el as? JsonObject ?: return@mapNotNull null
            val name = o.str("name")?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            TmdbCompanyBadge(
                id = o.long("id") ?: 0L,
                name = name,
                logoUrl = imageUrl(o.str("logo_path"), IMAGE_W500),
                originCountry = o.str("origin_country").orEmpty(),
            )
        }?.distinctBy { it.name.lowercase() }?.take(10).orEmpty()
        val networks = networkBadges.map { it.name }

        val artworkUrls = ((obj["images"] as? JsonObject)?.get("backdrops") as? JsonArray)
            ?.mapNotNull { el -> imageUrl((el as? JsonObject)?.str("file_path"), IMAGE_W1280) }
            ?.distinct()
            ?.take(12)
            .orEmpty()

        // Keep Specials (season_number == 0) and place them cleanly at the end after regular seasons 1..N.
        val seasonPosters = (obj["seasons"] as? JsonArray)?.mapNotNull { el ->
            val s = el as? JsonObject ?: return@mapNotNull null
            val num = s.int("season_number") ?: return@mapNotNull null
            if (num < 0) return@mapNotNull null
            val poster = imageUrl(s.str("poster_path"), IMAGE_W780) ?: return@mapNotNull null
            num to poster
        }?.distinctBy { it.first }
            ?.sortedBy { if (it.first == 0) Int.MAX_VALUE else it.first }
            .orEmpty()

        val recommendations = parseRecommendations(
            results = (obj["recommendations"] as? JsonObject)?.get("results") as? JsonArray,
            mediaType = if (isSeries) "series" else "movie",
            todayIso = todayIso,
            limit = MAX_RECOMMENDATIONS,
        ).filterNot { it.id == "tmdb:$tmdbId" }

        val meta = MediaItem(
            id = imdbId ?: requestedId,
            imdbId = imdbId,
            title = title,
            originalTitle = originalTitle,
            tagline = obj.str("tagline").orEmpty(),
            overview = obj.str("overview").orEmpty(),
            kind = when {
                mediaType.equals("anime", true) -> MediaKind.ANIME
                isSeries -> MediaKind.SERIES
                else -> MediaKind.MOVIE
            },
            year = parseYear(dateStr),
            runtimeMinutes = runtime,
            rating = (obj.double("vote_average") ?: 0.0).toFloat(),
            ageRating = "",
            genres = genres,
            language = obj.str("original_language").orEmpty().ifBlank { "en" },
            backdropUrl = imageUrl(obj.str("backdrop_path"), IMAGE_W1280),
            posterUrl = imageUrl(obj.str("poster_path"), IMAGE_W780),
            logoUrl = logoUrl,
            trailerUrl = trailerUrl,
            cast = cast,
            directors = directors,
            writers = writers,
            status = obj.str("status").orEmpty(),
            country = countries.joinToString(", "),
            sourceName = "TMDB",
        )

        return TmdbEnrichment(
            tmdbId = tmdbId,
            imdbId = imdbId,
            meta = meta,
            recommendations = recommendations,
            collectionTitle = collectionName,
            collectionId = collectionId,
            studios = studios,
            networks = networks,
            studioBadges = studioBadges,
            networkBadges = networkBadges,
            artworkUrls = artworkUrls,
            seasonPosters = seasonPosters,
        )
    }

    fun parseRecommendations(
        results: JsonArray?,
        mediaType: String,
        todayIso: String,
        limit: Int = MAX_RECOMMENDATIONS,
        allowBackdropFallback: Boolean = false,
    ): List<MediaItem> {
        if (results == null) return emptyList()
        val isDefaultSeries = mediaType.equals("series", true) || mediaType.equals("tv", true) || mediaType.equals("anime", true)
        return results.mapNotNull { el ->
            val o = el as? JsonObject ?: return@mapNotNull null
            val id = o.long("id") ?: return@mapNotNull null
            val itemMediaType = o.str("media_type")
            val isSeries = when {
                itemMediaType.equals("tv", true) -> true
                itemMediaType.equals("movie", true) -> false
                else -> isDefaultSeries
            }
            val dateStr = if (isSeries) o.str("first_air_date") else o.str("release_date")
            if (!isReleased(dateStr, todayIso)) return@mapNotNull null
            val title = (if (isSeries) o.str("name") else o.str("title"))
                ?: o.str("title")
                ?: o.str("name")
                ?: (if (isSeries) o.str("original_name") else o.str("original_title"))
                ?: o.str("original_title")
                ?: o.str("original_name")
                ?: return@mapNotNull null
            val backdrop = imageUrl(o.str("backdrop_path"), IMAGE_W1280)
            // The fallback has to be parenthesised: `?: if (..) a else null ?: return` binds the
            // second elvis to the else branch, so a title with neither poster nor backdrop was
            // kept with a null poster instead of being skipped.
            val poster = imageUrl(o.str("poster_path"), IMAGE_W780)
                ?: (if (allowBackdropFallback) backdrop else null)
                ?: return@mapNotNull null
            val genreMap = if (isSeries) tvGenres else movieGenres
            val genres = (o["genre_ids"] as? JsonArray)?.mapNotNull { g ->
                (g as? JsonPrimitive)?.intOrNull?.let { genreMap[it] }
            }.orEmpty()
            MediaItem(
                id = "tmdb:$id",
                title = title,
                overview = o.str("overview").orEmpty(),
                kind = if (isSeries) MediaKind.SERIES else MediaKind.MOVIE,
                year = parseYear(dateStr),
                rating = (o.double("vote_average") ?: 0.0).toFloat(),
                ageRating = "",
                genres = genres,
                posterUrl = poster,
                backdropUrl = backdrop,
                sourceName = "TMDB",
            )
        }.take(limit)
    }

    fun sortJsonArray(
        results: JsonArray?,
        sortBy: String,
        isDefaultSeries: Boolean,
    ): JsonArray? {
        if (results == null) return null
        val key = sortBy.trim().lowercase()
        if (key.isBlank() || key == "original") return results
        val objects = results.mapNotNull { it as? JsonObject }
        val sorted = when (key) {
            "popularity.desc" -> objects.sortedByDescending { it.double("popularity") ?: 0.0 }
            "popularity.asc" -> objects.sortedBy { it.double("popularity") ?: Double.MAX_VALUE }
            "vote_count.desc" -> objects.sortedByDescending { it.long("vote_count") ?: 0L }
            "vote_count.asc" -> objects.sortedBy { it.long("vote_count") ?: Long.MAX_VALUE }
            "vote_average.desc" -> objects.sortedByDescending { it.double("vote_average") ?: 0.0 }
            "vote_average.asc" -> objects.sortedBy { it.double("vote_average") ?: Double.MAX_VALUE }
            "primary_release_date.desc", "first_air_date.desc", "release_date.desc" ->
                objects.sortedByDescending { o ->
                    val isTv = o.str("media_type")?.equals("tv", true) ?: isDefaultSeries
                    (if (isTv) o.str("first_air_date") else o.str("release_date"))
                        ?: o.str("release_date")
                        ?: o.str("first_air_date")
                        ?: ""
                }
            "primary_release_date.asc", "first_air_date.asc", "release_date.asc" ->
                objects.sortedBy { o ->
                    val isTv = o.str("media_type")?.equals("tv", true) ?: isDefaultSeries
                    val d = (if (isTv) o.str("first_air_date") else o.str("release_date"))
                        ?: o.str("release_date")
                        ?: o.str("first_air_date")
                        ?: ""
                    d.ifBlank { "9999-99-99" }
                }
            "title.asc" -> objects.sortedBy {
                (it.str("title") ?: it.str("name") ?: it.str("original_title") ?: it.str("original_name") ?: "").lowercase()
            }
            "title.desc" -> objects.sortedByDescending {
                (it.str("title") ?: it.str("name") ?: it.str("original_title") ?: it.str("original_name") ?: "").lowercase()
            }
            else -> objects
        }
        return JsonArray(sorted)
    }

    fun parseCollection(
        obj: JsonObject,
        todayIso: String = LocalDate.now().toString(),
        allowBackdropFallback: Boolean = false,
    ): Pair<String, List<MediaItem>> {
        val name = obj.str("name").orEmpty()
        val parts = (obj["parts"] as? JsonArray)?.mapNotNull { el ->
            val o = el as? JsonObject ?: return@mapNotNull null
            val id = o.long("id") ?: return@mapNotNull null
            val dateStr = o.str("release_date")
            if (!isReleased(dateStr, todayIso)) return@mapNotNull null
            val title = o.str("title") ?: o.str("original_title") ?: return@mapNotNull null
            val backdrop = imageUrl(o.str("backdrop_path"), IMAGE_W1280)
            // The fallback has to be parenthesised: `?: if (..) a else null ?: return` binds the
            // second elvis to the else branch, so a title with neither poster nor backdrop was
            // kept with a null poster instead of being skipped.
            val poster = imageUrl(o.str("poster_path"), IMAGE_W780)
                ?: (if (allowBackdropFallback) backdrop else null)
                ?: return@mapNotNull null
            MediaItem(
                id = "tmdb:$id",
                title = title,
                overview = o.str("overview").orEmpty(),
                kind = MediaKind.MOVIE,
                year = parseYear(dateStr),
                rating = (o.double("vote_average") ?: 0.0).toFloat(),
                ageRating = "",
                posterUrl = poster,
                backdropUrl = backdrop,
                sourceName = "TMDB",
            )
        }?.sortedBy { if (it.year > 0) it.year else Int.MAX_VALUE }.orEmpty()
        return name to parts
    }

    private fun extractTrailerUrl(videosObj: JsonObject?): String? {
        val list = (videosObj?.get("results") as? JsonArray)?.mapNotNull { it as? JsonObject } ?: return null
        val yt = list.filter { it.str("site").equals("YouTube", true) && !it.str("key").isNullOrBlank() }
        val chosen = yt.firstOrNull { it.str("type").equals("Trailer", true) && it["official"].boolOrFalse() }
            ?: yt.firstOrNull { it.str("type").equals("Trailer", true) }
            ?: yt.firstOrNull { it.str("type").equals("Teaser", true) }
            ?: return null
        return "https://www.youtube.com/watch?v=${chosen.str("key")}"
    }

    private fun extractLogoUrl(imagesObj: JsonObject?): String? {
        val logos = (imagesObj?.get("logos") as? JsonArray)?.mapNotNull { it as? JsonObject } ?: return null
        val chosen = logos.firstOrNull { it.str("iso_639_1") == "en" }
            ?: logos.firstOrNull { it.str("iso_639_1").isNullOrBlank() }
            ?: logos.firstOrNull()
            ?: return null
        val path = chosen.str("file_path") ?: return null
        return imageUrl(path, IMAGE_ORIGINAL)
    }

    private fun JsonObject.str(key: String): String? =
        (this[key] as? JsonPrimitive)?.contentOrNull?.takeIf { !it.equals("null", true) && it.isNotBlank() }

    private fun JsonObject.long(key: String): Long? =
        (this[key] as? JsonPrimitive)?.longOrNull

    private fun JsonObject.int(key: String): Int? =
        (this[key] as? JsonPrimitive)?.intOrNull

    private fun JsonObject.double(key: String): Double? =
        (this[key] as? JsonPrimitive)?.doubleOrNull

    private fun JsonElement?.boolOrFalse(): Boolean =
        (this as? JsonPrimitive)?.contentOrNull.equals("true", ignoreCase = true)
}

/**
 * BYO-key TMDB API v3/v4 client (zero bundled keys or secrets).
 * Mirrors NuvioMobile-Enhanced's enrichment model:
 * - Resolves IMDb (`tt...`), `tmdb:...`, or title+year to a TMDB ID
 * - Enriches metadata non-destructively (caller merges via `MetaMerger.merge`)
 * - Fetches "More Like This" recommendations (up to 20, unreleased filtered out)
 * - Fetches movie franchise collections (ordered chronologically)
 * - 5s timeout per request + bounded in-memory caches
 */
@Singleton
class TmdbClient @Inject constructor(
    private val httpClient: HttpClient,
) {
    private val baseUrl = "https://api.themoviedb.org/3"
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    private val lock = Any()
    private val enrichmentCache = object : LinkedHashMap<String, TmdbEnrichment>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, TmdbEnrichment>?): Boolean = size > 60
    }
    private val collectionCache = object : LinkedHashMap<String, Pair<String, List<MediaItem>>>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Pair<String, List<MediaItem>>>?): Boolean = size > 32
    }
    private data class CachedIdEntry(val tmdbId: Long, val expiresAtNs: Long)

    private val resolvedIdCache = object : LinkedHashMap<String, CachedIdEntry>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CachedIdEntry>?): Boolean = size > 80
    }

    private data class CachedTopEntry(val items: List<MediaItem>, val expiresAtNs: Long)

    private val topCatalogCache = object : LinkedHashMap<String, CachedTopEntry>(8, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CachedTopEntry>?): Boolean = size > 8
    }

    /**
     * Fetches a curated, high-resolution "Top" catalog directly from TMDB
     * (Weekly Trending + Top Rated, strictly released titles with official w780 posters & w1280 backdrops).
     */
    suspend fun fetchTopCatalog(
        typeFilter: String?,
        apiKey: String,
    ): List<MediaItem> {
        val key = apiKey.trim()
        if (key.isBlank()) return emptyList()
        val scopeKey = typeFilter?.trim()?.lowercase().orEmpty().ifBlank { "all" }
        val now = System.nanoTime()
        synchronized(lock) {
            topCatalogCache[scopeKey]?.takeIf { it.expiresAtNs > now }?.let { return it.items }
        }
        val todayIso = LocalDate.now().toString()
        val combined = coroutineScope {
            val trendingPath = when (scopeKey) {
                "movie" -> "/trending/movie/week"
                "series", "tv" -> "/trending/tv/week"
                else -> "/trending/all/week"
            }
            val topPath = when (scopeKey) {
                "series", "tv" -> "/tv/top_rated"
                else -> "/movie/top_rated"
            }
            val trendingJob = async { getJsonObject(trendingPath, key) }
            val topJob = async { getJsonObject(topPath, key) }
            val defaultType = if (scopeKey == "series" || scopeKey == "tv") "series" else "movie"
            val trending = TmdbParser.parseRecommendations(
                results = trendingJob.await()?.get("results") as? JsonArray,
                mediaType = defaultType,
                todayIso = todayIso,
                limit = 20,
            )
            val topRated = TmdbParser.parseRecommendations(
                results = topJob.await()?.get("results") as? JsonArray,
                mediaType = defaultType,
                todayIso = todayIso,
                limit = 16,
            )
            (trending + topRated)
                .filter { !it.posterUrl.isNullOrBlank() && !it.backdropUrl.isNullOrBlank() && !app.mythos.core.model.ArtworkPolicy.isSameImage(it.posterUrl, it.backdropUrl) }
                .distinctBy { it.id }
                .take(20)
        }
        if (combined.isNotEmpty()) {
            synchronized(lock) {
                topCatalogCache[scopeKey] = CachedTopEntry(combined, System.nanoTime() + 15L * 60L * 1_000_000_000L)
            }
        }
        return combined
    }

    /**
     * Fetches an opt-in upgraded TMDB preset catalog (Trending, Top Rated, Popular, In Theaters, On The Air).
     * Strictly cached for 15 minutes and filters out unreleased items.
     */
    suspend fun fetchUpgradedCatalog(
        preset: app.mythos.core.model.UpgradedCatalogPreset,
        apiKey: String,
    ): List<MediaItem> {
        val key = apiKey.trim()
        if (key.isBlank()) return emptyList()
        val cacheKey = preset.key
        val now = System.nanoTime()
        synchronized(lock) {
            topCatalogCache[cacheKey]?.takeIf { it.expiresAtNs > now }?.let { return it.items }
        }
        val todayIso = LocalDate.now().toString()
        val defaultType = if (preset.typeScope == "series") "series" else "movie"
        val obj = getJsonObject(preset.tmdbPath, key) ?: return emptyList()
        val items = TmdbParser.parseRecommendations(
            results = obj["results"] as? JsonArray,
            mediaType = defaultType,
            todayIso = todayIso,
            limit = 20,
        ).distinctBy { it.id }
        if (items.isNotEmpty()) {
            synchronized(lock) {
                topCatalogCache[cacheKey] = CachedTopEntry(items, System.nanoTime() + 15L * 60L * 1_000_000_000L)
            }
        }
        return items
    }

    /**
     * Convenience wrapper delegating to [fetchCollectionSourcePage] (single source of truth).
     */
    suspend fun fetchCollectionSource(
        source: MythosCollectionTmdbSource,
        apiKey: String,
    ): List<MediaItem> = fetchCollectionSourcePage(source = source, apiKey = apiKey, page = 1).items

    /**
     * Fetches a user-defined custom TMDB catalog by List ID, Collection ID, or Movie/TV Genre ID.
     */
    suspend fun fetchCustomCatalog(
        spec: app.mythos.core.model.CustomCatalogSpec,
        apiKey: String,
    ): List<MediaItem> {
        val key = apiKey.trim()
        val id = spec.tmdbId.trim()
        if (key.isBlank() || id.isBlank() || !id.all(Char::isDigit)) return emptyList()
        val cacheKey = spec.railKey
        val now = System.nanoTime()
        synchronized(lock) {
            topCatalogCache[cacheKey]?.takeIf { it.expiresAtNs > now }?.let { return it.items }
        }
        val todayIso = LocalDate.now().toString()
        val items = when (spec.kind) {
            app.mythos.core.model.CustomCatalogKind.LIST -> {
                val obj = getJsonObject("/list/$id", key) ?: return emptyList()
                TmdbParser.parseRecommendations(
                    results = obj["items"] as? JsonArray,
                    mediaType = "movie",
                    todayIso = todayIso,
                    limit = 20,
                )
            }
            app.mythos.core.model.CustomCatalogKind.COLLECTION -> {
                val obj = getJsonObject("/collection/$id", key) ?: return emptyList()
                TmdbParser.parseCollection(obj, todayIso).second
            }
            app.mythos.core.model.CustomCatalogKind.GENRE_MOVIE -> {
                val obj = getJsonObject(
                    path = "/discover/movie",
                    apiKey = key,
                    params = mapOf("with_genres" to id, "sort_by" to "popularity.desc"),
                ) ?: return emptyList()
                TmdbParser.parseRecommendations(
                    results = obj["results"] as? JsonArray,
                    mediaType = "movie",
                    todayIso = todayIso,
                    limit = 20,
                )
            }
            app.mythos.core.model.CustomCatalogKind.GENRE_TV -> {
                val obj = getJsonObject(
                    path = "/discover/tv",
                    apiKey = key,
                    params = mapOf("with_genres" to id, "sort_by" to "popularity.desc"),
                ) ?: return emptyList()
                TmdbParser.parseRecommendations(
                    results = obj["results"] as? JsonArray,
                    mediaType = "series",
                    todayIso = todayIso,
                    limit = 20,
                )
            }
        }.distinctBy { it.id }
        if (items.isNotEmpty()) {
            synchronized(lock) {
                topCatalogCache[cacheKey] = CachedTopEntry(items, System.nanoTime() + 15L * 60L * 1_000_000_000L)
            }
        }
        return items
    }

    suspend fun fetchEnrichment(
        rawId: String,
        mediaType: String,
        title: String,
        year: Int,
        apiKey: String,
        preferredLanguage: String = "en-US",
        originalTitleLanguage: Boolean = false,
    ): TmdbEnrichment? {
        val key = apiKey.trim()
        if (key.isBlank()) return null

        val lang = preferredLanguage.trim().ifBlank { "en-US" }
        val langShort = lang.substringBefore('-').lowercase().ifBlank { "en" }
        val isSeries = mediaType.equals("series", true) || mediaType.equals("tv", true) || mediaType.equals("anime", true)
        val kindPath = if (isSeries) "tv" else "movie"
        val cacheKey = "$kindPath::${rawId.trim().lowercase()}::$lang::$originalTitleLanguage"

        synchronized(lock) { enrichmentCache[cacheKey]?.let { return it } }

        val now = System.nanoTime()
        val cachedEntry = synchronized(lock) { resolvedIdCache[cacheKey] }
        val tmdbId = if (cachedEntry != null && cachedEntry.expiresAtNs > now) {
            if (cachedEntry.tmdbId <= 0L) return null else cachedEntry.tmdbId
        } else {
            val resolved = resolveTmdbId(rawId, isSeries, title, year, key)
            val ttlNs = if (resolved != null && resolved > 0L) 30L * 60L * 1_000_000_000L else 60L * 1_000_000_000L
            synchronized(lock) {
                resolvedIdCache[cacheKey] = CachedIdEntry(resolved ?: -1L, System.nanoTime() + ttlNs)
            }
            val resolvedTmdbId = resolved ?: return null
            resolvedTmdbId
        }
        val detailJson = getJsonObject(
            path = "/$kindPath/$tmdbId",
            apiKey = key,
            params = mapOf(
                "language" to lang,
                "append_to_response" to "credits,videos,recommendations,images,external_ids",
                "include_image_language" to "$langShort,en,null",
            ),
        ) ?: return null

        val todayIso = LocalDate.now().toString()
        val rawParsed = TmdbParser.parseDetails(detailJson, mediaType, rawId, todayIso) ?: return null
        val parsed = if (originalTitleLanguage) {
            val origField = if (isSeries) "original_name" else "original_title"
            val orig = (detailJson[origField] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
                ?: rawParsed.meta.originalTitle?.takeIf { it.isNotBlank() }
            if (orig != null) rawParsed.copy(meta = rawParsed.meta.copy(title = orig)) else rawParsed
        } else {
            rawParsed
        }

        val (colTitle, colItems) = if (!isSeries && parsed.collectionId != null) {
            fetchCollection(parsed.collectionId, key, todayIso, lang)
        } else {
            "" to emptyList()
        }

        val enriched = parsed.copy(
            collectionTitle = colTitle.ifBlank { parsed.collectionTitle },
            collectionItems = colItems,
        )
        synchronized(lock) { enrichmentCache[cacheKey] = enriched }
        return enriched
    }

    private suspend fun fetchCollection(
        collectionId: Long,
        apiKey: String,
        todayIso: String,
        language: String = "en-US",
    ): Pair<String, List<MediaItem>> {
        val cKey = "$collectionId::$language"
        synchronized(lock) { collectionCache[cKey]?.let { return it } }
        val obj = getJsonObject("/collection/$collectionId", apiKey, mapOf("language" to language)) ?: return "" to emptyList()
        val parsed = TmdbParser.parseCollection(obj, todayIso)
        if (parsed.second.isNotEmpty()) {
            synchronized(lock) { collectionCache[cKey] = parsed }
        }
        return parsed
    }

    suspend fun resolveTmdbIdPublic(
        rawId: String,
        isSeries: Boolean,
        title: String,
        year: Int,
        apiKey: String,
    ): Long? = if (apiKey.isBlank()) null else resolveTmdbId(rawId, isSeries, title, year, apiKey.trim())

    private suspend fun resolveTmdbId(
        rawId: String,
        isSeries: Boolean,
        title: String,
        year: Int,
        apiKey: String,
    ): Long? {
        val clean = rawId.trim()
        if (clean.startsWith("tmdb:", ignoreCase = true)) {
            return clean.split(':').drop(1)
                .firstOrNull { it.isNotEmpty() && it.all(Char::isDigit) }
                ?.toLongOrNull()
        }
        val imdbBase = clean.substringBefore(':')
        if (imdbBase.length > 2 && imdbBase.startsWith("tt", ignoreCase = true) && imdbBase.drop(2).all { it.isDigit() }) {
            val found = getJsonObject(
                path = "/find/$imdbBase",
                apiKey = apiKey,
                params = mapOf("external_source" to "imdb_id"),
            )
            found?.let { obj ->
                TmdbParser.extractTmdbIdFromFindResponse(obj, isSeries)?.let { return it }
            }
        }
        if (title.isBlank() || title == rawId) return null
        val kindPath = if (isSeries) "tv" else "movie"
        val searchObj = getJsonObject(
            path = "/search/$kindPath",
            apiKey = apiKey,
            params = buildMap {
                put("query", title)
                if (year > 1900) {
                    put(if (isSeries) "first_air_date_year" else "year", year.toString())
                }
            },
        ) ?: return null
        return TmdbParser.extractTmdbIdFromSearchResponse(searchObj, year)
    }

    private suspend fun getJsonObject(
        path: String,
        apiKey: String,
        params: Map<String, String> = emptyMap(),
    ): JsonObject? = withTimeoutOrNull(8_000L) {
        try {
            val useBearer = TmdbParser.isBearerToken(apiKey)
            val cleanPath = if (path.startsWith("/")) path else "/$path"
            val response = httpClient.get("$baseUrl$cleanPath") {
                header("Accept", "application/json")
                if (useBearer) {
                    header("Authorization", "Bearer $apiKey")
                } else {
                    parameter("api_key", apiKey)
                }
                params.forEach { (k, v) -> parameter(k, v) }
            }
            if (!response.status.isSuccess()) return@withTimeoutOrNull null
            json.parseToJsonElement(response.bodyAsText()) as? JsonObject
        } catch (ce: kotlinx.coroutines.CancellationException) {
            throw ce
        } catch (_: Throwable) {
            null
        }
    }

    data class TmdbCollectionSourcePage(
        val items: List<MediaItem> = emptyList(),
        val nextPage: Int? = null,
        val resolvedTitle: String? = null,
        val errorMessage: String? = null,
    )

    data class TmdbSourceMetadata(
        val title: String,
        val coverImageUrl: String? = null,
    )

    /**
     * Exact NuvioMobile-Enhanced `TmdbCollectionSourceResolver.importMetadata`.
     */
    suspend fun fetchReviews(
        apiKey: String,
        mediaType: String,
        tmdbId: Long,
        maxItems: Int = 6,
    ): List<Pair<String, String>> = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty() || tmdbId <= 0L) return@withContext emptyList()
        val endpoint = if (mediaType.equals("series", true) || mediaType.equals("tv", true) || mediaType.equals("anime", true)) {
            "/tv/$tmdbId/reviews"
        } else {
            "/movie/$tmdbId/reviews"
        }
        val root = getJsonObject(cleanKey, endpoint) ?: return@withContext emptyList()
        val results = root["results"] as? kotlinx.serialization.json.JsonArray ?: return@withContext emptyList()
        return@withContext results.take(maxItems.coerceIn(1, 15)).mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            val author = (obj["author"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty().ifBlank { "Reviewer" }
            val content = (obj["content"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
                .replace(Regex("""\s+"""), " ")
                .take(420)
            if (content.isBlank()) null else (author to content)
        }
    }

    suspend fun fetchTmdbSourceMetadata(
        type: CollectionTmdbSourceType,
        rawValue: String,
        apiKey: String,
        language: String = "en-US",
    ): TmdbSourceMetadata? {
        if (apiKey.isBlank()) return null
        val id = NuvioCollectionCodec.parseTmdbId(rawValue) ?: return null
        val path = when (type) {
            CollectionTmdbSourceType.PUBLIC_LIST -> "/list/$id"
            CollectionTmdbSourceType.COLLECTION -> "/collection/$id"
            CollectionTmdbSourceType.PRODUCTION -> "/company/$id"
            CollectionTmdbSourceType.NETWORK -> "/network/$id"
            CollectionTmdbSourceType.PERSON, CollectionTmdbSourceType.DIRECTOR -> "/person/$id"
            CollectionTmdbSourceType.CUSTOM -> return null
        }
        val obj = getJsonObject(path, apiKey, mapOf("language" to language)) ?: return null
        val title = (obj["name"] as? JsonPrimitive)?.contentOrNull
            ?: (obj["title"] as? JsonPrimitive)?.contentOrNull
            ?: return null
        val imgPath = (obj["poster_path"] as? JsonPrimitive)?.contentOrNull
            ?: (obj["logo_path"] as? JsonPrimitive)?.contentOrNull
            ?: (obj["profile_path"] as? JsonPrimitive)?.contentOrNull
            ?: (obj["backdrop_path"] as? JsonPrimitive)?.contentOrNull
        return TmdbSourceMetadata(
            title = title.trim(),
            coverImageUrl = imgPath?.takeIf { it.isNotBlank() }?.let { "https://image.tmdb.org/t/p/w780$it" },
        )
    }

    /**
     * Exact NuvioMobile-Enhanced `TmdbCollectionSourceResolver` supporting
     * LIST, COLLECTION, COMPANY, NETWORK, DISCOVER (all 18 filters!), PERSON, DIRECTOR,
     * mediaType, raw-JSON sortBy (including popularity.desc & vote_count.desc), and pagination.
     */
    suspend fun fetchCollectionSourcePage(
        source: MythosCollectionTmdbSource,
        apiKey: String,
        page: Int = 1,
        hideUnreleased: Boolean = false,
        language: String = "en-US",
    ): TmdbCollectionSourcePage {
        val cleanKey = apiKey.trim()
        if (cleanKey.isBlank()) {
            return TmdbCollectionSourcePage(errorMessage = "Add a TMDB API key in Settings > Integrations to load TMDB sources.")
        }
        val safePage = page.coerceAtLeast(1)
        val cutoffIso = if (hideUnreleased) LocalDate.now().toString() else "9999-12-31"
        val defaultMediaType = when {
            source.type == CollectionTmdbSourceType.NETWORK -> "tv"
            source.mediaType.equals("tv", true) || source.mediaType.equals("series", true) -> "tv"
            else -> "movie"
        }
        val isTv = defaultMediaType == "tv"

        return when (source.type) {
            CollectionTmdbSourceType.PUBLIC_LIST -> {
                val id = NuvioCollectionCodec.parseTmdbId(source.value)
                    ?: return TmdbCollectionSourcePage(errorMessage = "Invalid TMDB list ID/URL: ${source.value}")
                val obj = getJsonObject("/list/$id", cleanKey, mapOf("language" to language, "page" to safePage.toString()))
                    ?: return TmdbCollectionSourcePage(errorMessage = "Could not load TMDB list #$id.")
                val listName = (obj["name"] as? JsonPrimitive)?.contentOrNull
                val itemsArr = (obj["items"] as? JsonArray) ?: (obj["results"] as? JsonArray)
                val sortedArr = TmdbParser.sortJsonArray(itemsArr, source.sortBy, isDefaultSeries = isTv)
                val parsed = TmdbParser.parseRecommendations(
                    results = sortedArr,
                    mediaType = defaultMediaType,
                    todayIso = cutoffIso,
                    limit = 120,
                    allowBackdropFallback = true,
                )
                val totalPages = (obj["total_pages"] as? JsonPrimitive)?.intOrNull ?: 1
                TmdbCollectionSourcePage(
                    items = parsed,
                    nextPage = if (safePage < totalPages && parsed.isNotEmpty()) safePage + 1 else null,
                    resolvedTitle = listName,
                )
            }

            CollectionTmdbSourceType.COLLECTION -> {
                val id = NuvioCollectionCodec.parseTmdbId(source.value)
                    ?: return TmdbCollectionSourcePage(errorMessage = "Invalid TMDB collection ID/URL: ${source.value}")
                val obj = getJsonObject("/collection/$id", cleanKey, mapOf("language" to language))
                    ?: return TmdbCollectionSourcePage(errorMessage = "Could not load TMDB collection #$id.")
                val colName = (obj["name"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
                val effectiveSort = source.sortBy.trim()
                val parsed = if (effectiveSort.isNotBlank() && !effectiveSort.equals("original", true)) {
                    val sortedParts = TmdbParser.sortJsonArray(obj["parts"] as? JsonArray, effectiveSort, isDefaultSeries = false)
                    TmdbParser.parseRecommendations(
                        results = sortedParts,
                        mediaType = "movie",
                        todayIso = cutoffIso,
                        limit = 120,
                        allowBackdropFallback = true,
                    )
                } else {
                    TmdbParser.parseCollection(obj, cutoffIso, allowBackdropFallback = true).second
                }
                TmdbCollectionSourcePage(
                    items = parsed,
                    nextPage = null,
                    resolvedTitle = colName,
                )
            }

            CollectionTmdbSourceType.PRODUCTION,
            CollectionTmdbSourceType.NETWORK,
            CollectionTmdbSourceType.CUSTOM,
            -> {
                if (source.type != CollectionTmdbSourceType.CUSTOM && NuvioCollectionCodec.parseTmdbId(source.value) == null) {
                    return TmdbCollectionSourcePage(errorMessage = "Invalid TMDB ID/URL: ${source.value}")
                }
                val params = NuvioCollectionCodec.buildDiscoverParams(source, defaultMediaType, language, safePage)
                val path = if (isTv) "/discover/tv" else "/discover/movie"
                val obj = getJsonObject(path, cleanKey, params)
                    ?: return TmdbCollectionSourcePage(errorMessage = "TMDB discover request failed.")
                val parsed = TmdbParser.parseRecommendations(
                    results = obj["results"] as? JsonArray,
                    mediaType = defaultMediaType,
                    todayIso = cutoffIso,
                    limit = 60,
                    allowBackdropFallback = true,
                )
                val totalPages = (obj["total_pages"] as? JsonPrimitive)?.intOrNull ?: 1
                TmdbCollectionSourcePage(
                    items = parsed,
                    nextPage = if (safePage < totalPages && parsed.isNotEmpty()) safePage + 1 else null,
                )
            }

            CollectionTmdbSourceType.PERSON,
            CollectionTmdbSourceType.DIRECTOR,
            -> {
                val id = NuvioCollectionCodec.parseTmdbId(source.value)
                    ?: return TmdbCollectionSourcePage(errorMessage = "Invalid TMDB person ID/URL: ${source.value}")
                val obj = getJsonObject("/person/$id/combined_credits", cleanKey, mapOf("language" to language))
                    ?: return TmdbCollectionSourcePage(errorMessage = "Could not load credits for TMDB person #$id.")
                val rawArr = if (source.type == CollectionTmdbSourceType.DIRECTOR) {
                    val crew = (obj["crew"] as? JsonArray).orEmpty().filter { el ->
                        val o = el as? JsonObject ?: return@filter false
                        val job = (o["job"] as? JsonPrimitive)?.contentOrNull.orEmpty()
                        job.equals("Director", ignoreCase = true)
                    }
                    JsonArray(crew)
                } else {
                    obj["cast"] as? JsonArray
                }
                val wantMedia = source.mediaType.trim().lowercase()
                val filteredArr = if (wantMedia == "movie" || wantMedia == "tv") {
                    JsonArray(
                        rawArr.orEmpty().filter { el ->
                            val mt = ((el as? JsonObject)?.get("media_type") as? JsonPrimitive)?.contentOrNull.orEmpty()
                            mt.isBlank() || mt.equals(wantMedia, ignoreCase = true)
                        },
                    )
                } else rawArr
                val sortedArr = TmdbParser.sortJsonArray(
                    filteredArr,
                    source.sortBy.ifBlank { "popularity.desc" },
                    isDefaultSeries = isTv,
                )
                val parsed = TmdbParser.parseRecommendations(
                    results = sortedArr,
                    mediaType = defaultMediaType,
                    todayIso = cutoffIso,
                    limit = 120,
                    allowBackdropFallback = true,
                ).distinctBy { "${it.kind.name}:${it.id}" }
                TmdbCollectionSourcePage(
                    items = parsed,
                    nextPage = null,
                )
            }
        }
    }
}
