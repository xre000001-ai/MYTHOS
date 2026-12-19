package app.mythos.core.network

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
data class TmdbSearchResponse(
    val results: List<TmdbTitleDto> = emptyList(),
)

@Serializable
data class TmdbTitleDto(
    val id: Int,
    val title: String? = null,
    val name: String? = null,
    @SerialName("original_title") val originalTitle: String? = null,
    val overview: String = "",
    @SerialName("poster_path") val posterPath: String? = null,
    @SerialName("backdrop_path") val backdropPath: String? = null,
    @SerialName("vote_average") val voteAverage: Float = 0f,
    @SerialName("release_date") val releaseDate: String? = null,
    @SerialName("first_air_date") val firstAirDate: String? = null,
)

/**
 * Neutral TMDB v3 metadata enrichment client.
 * Requires the user to provide their own TMDB API key in Settings — zero bundled keys.
 */
@Singleton
class TmdbClient @Inject constructor(
    private val client: HttpClient,
) {
    suspend fun searchMulti(apiKey: String, query: String, language: String = "en-US"): Result<List<TmdbTitleDto>> =
        runCatching {
            require(apiKey.isNotBlank()) { "TMDB API key not configured. Add one in Settings → Trackers." }
            client.get("https://api.themoviedb.org/3/search/multi") {
                parameter("api_key", apiKey)
                parameter("query", query)
                parameter("language", language)
                parameter("include_adult", false)
            }.body<TmdbSearchResponse>().results
        }

    companion object {
        fun imageUrl(path: String?, size: String = "w780"): String? =
            path?.takeIf { it.isNotBlank() }?.let { "https://image.tmdb.org/t/p/$size$it" }

        fun backdropUrl(path: String?): String? = imageUrl(path, size = "w1280")
    }
}
