package app.mythos.core.sources.livetv

import app.mythos.core.model.CatalogOrganizer
import app.mythos.core.model.LiveChannel
import app.mythos.core.model.LiveSourceConfig
import app.mythos.core.network.isRetryableHttpStatus
import app.mythos.core.network.isTransientTransportFailure
import app.mythos.core.sources.remote.RetryPolicy
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.net.URLEncoder
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
data class XtreamStreamDto(
    @SerialName("stream_id") val streamId: JsonElement? = null,
    val name: String = "",
    @SerialName("stream_icon") val streamIcon: String? = null,
    @SerialName("epg_channel_id") val epgChannelId: String? = null,
    @SerialName("category_id") val categoryId: JsonElement? = null,
)

@Serializable
data class XtreamCategoryDto(
    @SerialName("category_id") val categoryId: JsonElement? = null,
    @SerialName("category_name") val categoryName: String = "",
)

/**
 * Neutral Xtream Codes API client for user-configured IPTV servers.
 * URL-encodes credentials, tolerates text/html JSON responses, handles string/int IDs,
 * and gracefully falls back if category endpoint is restricted.
 */
@Singleton
class XtreamClient @Inject constructor(
    private val httpClient: HttpClient,
) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true; coerceInputValues = true }

    suspend fun fetchLiveChannels(config: LiveSourceConfig.XtreamServer): Result<List<LiveChannel>> = try {
        val base = config.serverUrl.trimEnd('/')
        val encUser = URLEncoder.encode(config.username, "UTF-8").replace("+", "%20")
        val encPass = URLEncoder.encode(config.password, "UTF-8").replace("+", "%20")

        val (categories, rawText) = coroutineScope {
            val catDeferred = async {
                try {
                    val catText = fetchActionText(base, config.username, config.password, "get_live_categories", allowEmpty = true)
                        ?: return@async emptyMap()
                    json.decodeFromString<List<XtreamCategoryDto>>(catText)
                        .mapNotNull { dto ->
                            val cid = (dto.categoryId as? JsonPrimitive)?.contentOrNull ?: return@mapNotNull null
                            cid to dto.categoryName
                        }.toMap()
                } catch (ce: CancellationException) {
                    throw ce
                } catch (_: Throwable) {
                    emptyMap()
                }
            }
            val streamsDeferred = async {
                fetchActionText(base, config.username, config.password, "get_live_streams", allowEmpty = false)
                    .orEmpty()
                    .trim()
            }
            val text = streamsDeferred.await()
            val cats = catDeferred.await()
            cats to text
        }
        require(rawText.startsWith("[")) { "Invalid Xtream credentials or unexpected response." }
        val streams = json.decodeFromString<List<XtreamStreamDto>>(rawText)

        Result.success(
            streams.mapIndexedNotNull { index, dto ->
                val sid = (dto.streamId as? JsonPrimitive)?.contentOrNull ?: return@mapIndexedNotNull null
                val catId = (dto.categoryId as? JsonPrimitive)?.contentOrNull
                LiveChannel(
                    id = "${config.id}_$sid",
                    name = dto.name.ifBlank { "Stream $sid" },
                    streamUrl = "$base/live/$encUser/$encPass/$sid.m3u8",
                    logoUrl = dto.streamIcon?.takeIf { CatalogOrganizer.isHttpUrl(it) },
                    groupTitle = catId?.let { categories[it] } ?: "Live",
                    tvgId = dto.epgChannelId?.takeIf { it.isNotBlank() },
                    sourceId = config.id,
                    number = index + 1,
                )
            },
        )
    } catch (ce: CancellationException) {
        throw ce
    } catch (t: Throwable) {
        Result.failure(t)
    }

    private suspend fun fetchActionText(
        base: String,
        username: String,
        password: String,
        action: String,
        allowEmpty: Boolean,
    ): String? {
        val backoffMs = longArrayOf(300L, 700L, 1_400L, 2_400L, 3_800L)
        repeat(6) { attempt ->
            try {
                val resp = httpClient.get("$base/player_api.php") {
                    parameter("username", username)
                    parameter("password", password)
                    parameter("action", action)
                }
                if (resp.status.isSuccess()) {
                    return resp.bodyAsText()
                }
                val code = resp.status.value
                if (!isRetryableHttpStatus(code) || attempt == 5) {
                    if (allowEmpty) return null
                    error("Xtream HTTP $code")
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                if (attempt == 5 || !isTransientTransportFailure(t)) {
                    if (allowEmpty) return null
                    throw t
                }
            }
            delay(RetryPolicy.jitterDelayMs(backoffMs[attempt]))
        }
        return null
    }

    fun xmltvUrl(config: LiveSourceConfig.XtreamServer): String {
        val base = config.serverUrl.trimEnd('/')
        val encUser = URLEncoder.encode(config.username, "UTF-8").replace("+", "%20")
        val encPass = URLEncoder.encode(config.password, "UTF-8").replace("+", "%20")
        return "$base/xmltv.php?username=$encUser&password=$encPass"
    }
}
