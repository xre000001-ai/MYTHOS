package app.mythos.core.sources.remote

import app.mythos.core.model.MediaItem
import app.mythos.core.model.MediaKind
import app.mythos.core.model.SourceReleaseType
import app.mythos.core.model.StreamCandidate
import app.mythos.core.model.VideoResolution
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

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
    @SerialName("ProductionYear") val year: Int = 2026,
    @SerialName("CommunityRating") val rating: Float = 0f,
    @SerialName("RunTimeTicks") val runtimeTicks: Long? = null,
    @SerialName("Genres") val genres: List<String> = emptyList(),
)

/**
 * Self-hosted Jellyfin REST client (bring your own server URL + API token).
 */
class JellyfinClient(
    private val httpClient: HttpClient,
    private val sourceId: String,
    private val serverUrl: String,
    private val userId: String,
    private val accessToken: String,
) {
    private val base = serverUrl.trimEnd('/')

    suspend fun fetchLibrary(searchTerm: String? = null, limit: Int = 60): Result<List<MediaItem>> = runCatching {
        val resp = httpClient.get("$base/Users/$userId/Items") {
            header("X-Emby-Token", accessToken)
            parameter("IncludeItemTypes", "Movie,Series")
            parameter("Recursive", true)
            parameter("Fields", "Overview,Genres,RunTimeTicks")
            parameter("Limit", limit)
            if (!searchTerm.isNullOrBlank()) parameter("SearchTerm", searchTerm)
        }.body<JellyfinItemsResponse>()

        resp.items.map { dto ->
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
        }
    }

    fun directStreamCandidate(itemId: String, title: String): StreamCandidate = StreamCandidate(
        id = "jf_$itemId",
        url = "$base/Videos/$itemId/master.m3u8?api_key=$accessToken",
        title = "$title — Jellyfin Direct HLS",
        providerId = sourceId,
        providerName = "Jellyfin",
        resolution = VideoResolution.FHD_1080,
        releaseType = SourceReleaseType.HLS_ADAPTIVE,
        headers = mapOf("X-Emby-Token" to accessToken),
    )
}
