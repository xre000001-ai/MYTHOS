package app.mythos.core.sources.livetv

import app.mythos.core.model.LiveChannel
import app.mythos.core.model.LiveSourceConfig
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
data class XtreamStreamDto(
    @SerialName("stream_id") val streamId: Int,
    val name: String = "",
    @SerialName("stream_icon") val streamIcon: String? = null,
    @SerialName("epg_channel_id") val epgChannelId: String? = null,
    @SerialName("category_id") val categoryId: String? = null,
)

@Serializable
data class XtreamCategoryDto(
    @SerialName("category_id") val categoryId: String,
    @SerialName("category_name") val categoryName: String,
)

/**
 * Neutral Xtream Codes API client for user-configured IPTV servers.
 */
@Singleton
class XtreamClient @Inject constructor(
    private val httpClient: HttpClient,
) {
    suspend fun fetchLiveChannels(config: LiveSourceConfig.XtreamServer): Result<List<LiveChannel>> = runCatching {
        val base = config.serverUrl.trimEnd('/')
        val categories = httpClient.get("$base/player_api.php") {
            parameter("username", config.username)
            parameter("password", config.password)
            parameter("action", "get_live_categories")
        }.body<List<XtreamCategoryDto>>().associate { it.categoryId to it.categoryName }

        val streams = httpClient.get("$base/player_api.php") {
            parameter("username", config.username)
            parameter("password", config.password)
            parameter("action", "get_live_streams")
        }.body<List<XtreamStreamDto>>()

        streams.mapIndexed { index, dto ->
            LiveChannel(
                id = "${config.id}_${dto.streamId}",
                name = dto.name.ifBlank { "Stream ${dto.streamId}" },
                streamUrl = "$base/live/${config.username}/${config.password}/${dto.streamId}.m3u8",
                logoUrl = dto.streamIcon?.takeIf { it.startsWith("http") },
                groupTitle = categories[dto.categoryId] ?: "Live",
                tvgId = dto.epgChannelId,
                sourceId = config.id,
                number = index + 1,
            )
        }
    }

    fun xmltvUrl(config: LiveSourceConfig.XtreamServer): String {
        val base = config.serverUrl.trimEnd('/')
        return "$base/xmltv.php?username=${config.username}&password=${config.password}"
    }
}
