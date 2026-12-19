package app.mythos.core.sources.remote

import app.mythos.core.model.CastMember
import app.mythos.core.model.Episode
import app.mythos.core.model.MediaItem
import app.mythos.core.model.MediaKind
import app.mythos.core.model.Season
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import kotlinx.serialization.Serializable
import java.net.URLEncoder
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
data class CinemetaCatalogResponse(
    val metas: List<CinemetaMetaDto> = emptyList(),
)

@Serializable
data class CinemetaMetaEnvelope(
    val meta: CinemetaMetaDto? = null,
)

@Serializable
data class CinemetaVideoDto(
    val id: String = "",
    val season: Int = 1,
    val episode: Int = 1,
    val name: String? = null,
    val title: String? = null,
    val overview: String? = null,
    val description: String? = null,
    val thumbnail: String? = null,
    val released: String? = null,
    val rating: String? = null,
)

@Serializable
data class CinemetaMetaDto(
    val id: String,
    val type: String = "movie",
    val name: String,
    val description: String = "",
    val poster: String? = null,
    val background: String? = null,
    val logo: String? = null,
    val releaseInfo: String? = null,
    val year: String? = null,
    val runtime: String? = null,
    val imdbRating: String? = null,
    val genres: List<String> = emptyList(),
    val cast: List<String> = emptyList(),
    val director: List<String> = emptyList(),
    val country: String? = null,
    val videos: List<CinemetaVideoDto> = emptyList(),
)

/**
 * Live Stremio v3 Cinemeta + official legal companion repositories:
 * - Cinemeta (https://v3-cinemeta.strem.io) — real movie & series catalogs, search, episodes, cast, Metahub posters
 * - WatchHub (https://watchhub.strem.io) — official legal streaming deep links (externalUrl)
 * - OpenSubtitles v3 (https://opensubtitles-v3.strem.io) — multi-language SRT tracks
 */
@Singleton
class CinemetaRepository @Inject constructor(
    private val httpClient: HttpClient,
) {
    private val cinemetaBase = "https://v3-cinemeta.strem.io"
    private val watchHubBase = "https://watchhub.strem.io"
    private val openSubsBase = "https://opensubtitles-v3.strem.io"

    suspend fun fetchPopularMovies(): Result<List<MediaItem>> =
        fetchCatalog("movie", "top")

    suspend fun fetchPopularSeries(): Result<List<MediaItem>> =
        fetchCatalog("series", "top")

    suspend fun fetchFeaturedMovies(): Result<List<MediaItem>> =
        fetchCatalog("movie", "imdbRating")

    suspend fun fetchFeaturedSeries(): Result<List<MediaItem>> =
        fetchCatalog("series", "imdbRating")

    suspend fun fetchCatalog(type: String, catalogId: String): Result<List<MediaItem>> = runCatching {
        val resp = httpClient.get("$cinemetaBase/catalog/$type/$catalogId.json")
            .body<CinemetaCatalogResponse>()
        resp.metas.take(24).map { it.toMediaItem() }
    }

    suspend fun search(query: String): Result<List<MediaItem>> = runCatching {
        val encoded = URLEncoder.encode(query.trim(), "UTF-8")
        if (encoded.isBlank()) return@runCatching emptyList()
        val movies = runCatching {
            httpClient.get("$cinemetaBase/catalog/movie/top/search=$encoded.json")
                .body<CinemetaCatalogResponse>().metas
        }.getOrDefault(emptyList())
        val series = runCatching {
            httpClient.get("$cinemetaBase/catalog/series/top/search=$encoded.json")
                .body<CinemetaCatalogResponse>().metas
        }.getOrDefault(emptyList())
        (movies.take(15) + series.take(15)).map { it.toMediaItem() }
    }

    suspend fun fetchMeta(type: String, id: String): Result<MediaItem> = runCatching {
        val cleanType = if (type.equals("series", true)) "series" else "movie"
        val envelope = httpClient.get("$cinemetaBase/meta/$cleanType/$id.json")
            .body<CinemetaMetaEnvelope>()
        requireNotNull(envelope.meta) { "Metadata not found for $id" }.toMediaItem()
    }

    suspend fun fetchLegalWatchLinks(type: String, id: String): Result<List<AddonExternalLink>> = runCatching {
        val cleanType = if (type.equals("series", true)) "series" else "movie"
        val client = AddonManifestClient(httpClient, "$watchHubBase/manifest.json")
        client.fetchStreamBundle(cleanType, id, "WatchHub").getOrThrow().externalLinks
    }

    suspend fun fetchSubtitles(type: String, id: String): Result<List<AddonSubtitleDto>> = runCatching {
        val cleanType = if (type.equals("series", true)) "series" else "movie"
        val resp = httpClient.get("$openSubsBase/subtitles/$cleanType/$id.json")
            .body<AddonSubtitlesResponse>()
        resp.subtitles.take(20)
    }

    private fun CinemetaMetaDto.toMediaItem(): MediaItem {
        val isSeries = type.equals("series", ignoreCase = true)
        val parsedYear = (releaseInfo ?: year)?.take(4)?.toIntOrNull() ?: 2026
        val parsedRuntime = runtime?.filter { it.isDigit() }?.toIntOrNull()
        val parsedRating = imdbRating?.toFloatOrNull() ?: 0f

        val groupedSeasons = if (videos.isNotEmpty()) {
            videos
                .filter { it.season > 0 }
                .groupBy { it.season }
                .toSortedMap()
                .map { (seasonNum, eps) ->
                    Season(
                        number = seasonNum,
                        title = "Season $seasonNum",
                        episodes = eps.sortedBy { it.episode }.map { v ->
                            Episode(
                                id = v.id.ifBlank { "${id}_s${seasonNum}e${v.episode}" },
                                seriesId = id,
                                seasonNumber = seasonNum,
                                episodeNumber = v.episode,
                                title = v.name ?: v.title ?: "Episode ${v.episode}",
                                overview = v.overview ?: v.description ?: "",
                                runtimeMinutes = parsedRuntime ?: 45,
                                airDate = v.released?.take(10) ?: "",
                                rating = v.rating?.toFloatOrNull() ?: 0f,
                                stillUrl = v.thumbnail,
                            )
                        },
                    )
                }
        } else {
            emptyList()
        }

        return MediaItem(
            id = id,
            title = name,
            overview = description,
            kind = if (isSeries) MediaKind.SERIES else MediaKind.MOVIE,
            year = parsedYear,
            runtimeMinutes = parsedRuntime,
            rating = parsedRating,
            ageRating = if (isSeries) "TV-MA" else "PG-13",
            genres = genres,
            backdropUrl = background ?: poster,
            posterUrl = poster,
            logoUrl = logo,
            dominantHex = "#E50914",
            cast = cast.take(12).map { CastMember(name = it, role = "Cast") },
            seasons = groupedSeasons,
            sourceId = "cinemeta",
            hdrTags = listOf("HD", "4K"),
            audioTags = listOf("5.1"),
        )
    }
}
