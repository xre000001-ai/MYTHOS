package app.mythos.core.sources.remote

import app.mythos.core.model.MediaItem
import app.mythos.core.model.MediaKind
import app.mythos.core.model.SourceReleaseType
import app.mythos.core.model.StreamCandidate
import app.mythos.core.model.VideoResolution
import app.mythos.core.network.isRetryableHttpStatus
import app.mythos.core.network.isTransientTransportFailure
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.net.URLEncoder

@Serializable
private data class JellyfinItemsResponse(
    @SerialName("Items") val items: List<JellyfinItemDto> = emptyList(),
)

@Serializable
private data class JellyfinItemDto(
    @SerialName("Id") val id: String,
    @SerialName("Name") val name: String,
    @SerialName("Overview") val overview: String = "",
    @SerialName("Type") val type: String = "Movie",
    @SerialName("ProductionYear") val year: Int = 0,
    @SerialName("CommunityRating") val rating: Float = 0f,
    @SerialName("RunTimeTicks") val runtimeTicks: Long? = null,
    @SerialName("Genres") val genres: List<String> = emptyList(),
)

/**
 * Self-hosted Jellyfin REST client (bring your own server URL + API token).
 * Uses lenient text decoding and direct static playback URLs so reverse proxies
 * with non-standard Content-Type headers still work reliably.
 */
class JellyfinClient(
    private val httpClient: HttpClient,
    private val sourceId: String,
    private val serverUrl: String,
    private val userId: String,
    private val accessToken: String,
    private val json: Json = Json { ignoreUnknownKeys = true; isLenient = true; coerceInputValues = true },
) {
    private val base = serverUrl.trimEnd('/')

    suspend fun fetchLibrary(searchTerm: String? = null, limit: Int = 60): Result<List<MediaItem>> = try {
        val encUserId = URLEncoder.encode(userId, "UTF-8").replace("+", "%20")
        val backoffMs = longArrayOf(300L, 700L, 1_400L, 2_400L, 3_800L)
        var rawText: String? = null
        repeat(6) { attempt ->
            if (rawText != null) return@repeat
            try {
                val resp = httpClient.get("$base/Users/$encUserId/Items") {
                    header("X-Emby-Token", accessToken)
                    parameter("IncludeItemTypes", "Movie,Series")
                    parameter("Recursive", true)
                    parameter("Fields", "Overview,Genres,RunTimeTicks")
                    parameter("Limit", limit)
                    if (!searchTerm.isNullOrBlank()) parameter("SearchTerm", searchTerm)
                }
                if (resp.status.isSuccess()) {
                    rawText = resp.bodyAsText()
                } else {
                    val code = resp.status.value
                    if (!isRetryableHttpStatus(code) || attempt == 5) {
                        error("Jellyfin HTTP $code")
                    }
                    delay(RetryPolicy.jitterDelayMs(backoffMs[attempt]))
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                if (attempt == 5 || !isTransientTransportFailure(t)) throw t
                delay(RetryPolicy.jitterDelayMs(backoffMs[attempt]))
            }
        }
        val parsed = json.decodeFromString<JellyfinItemsResponse>(rawText ?: error("Jellyfin returned empty response"))

        Result.success(
            parsed.items.map { dto ->
                MediaItem(
                    id = dto.id,
                    title = dto.name,
                    overview = dto.overview,
                    kind = if (dto.type == "Series") MediaKind.SERIES else MediaKind.MOVIE,
                    year = dto.year,
                    rating = dto.rating,
                    runtimeMinutes = dto.runtimeTicks?.let { (it / 600_000_000L).toInt() },
                    genres = dto.genres,
                    posterUrl = "$base/Items/${dto.id}/Images/Primary",
                    backdropUrl = "$base/Items/${dto.id}/Images/Backdrop",
                    sourceId = sourceId,
                )
            },
        )
    } catch (ce: CancellationException) {
        throw ce
    } catch (t: Throwable) {
        Result.failure(t)
    }

    fun directStreamCandidate(itemId: String, title: String): StreamCandidate {
        val encodedToken = URLEncoder.encode(accessToken, "UTF-8").replace("+", "%20")
        return StreamCandidate(
            id = "jf_$itemId",
            url = "$base/Videos/$itemId/stream?static=true&api_key=$encodedToken",
            title = "$title — Jellyfin Direct",
            providerId = sourceId,
            providerName = "Jellyfin",
            resolution = VideoResolution.UNKNOWN,
            releaseType = SourceReleaseType.LOCAL,
            headers = mapOf("X-Emby-Token" to accessToken),
        )
    }
}
