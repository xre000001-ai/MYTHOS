package app.mythos.core.sources.remote

import app.mythos.core.network.isRetryableHttpStatus
import app.mythos.core.network.isTransientTransportFailure
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
data class TraktDeviceCodeRequest(
    @SerialName("client_id") val clientId: String,
)

@Serializable
data class TraktIdsDto(
    val imdb: String,
)

@Serializable
data class TraktMovieRefDto(
    val ids: TraktIdsDto,
)

@Serializable
data class TraktScrobblePauseRequest(
    val movie: TraktMovieRefDto,
    val progress: Float,
)

@Serializable
data class TraktDeviceCodeResponse(
    @SerialName("device_code") val deviceCode: String,
    @SerialName("user_code") val userCode: String,
    @SerialName("verification_url") val verificationUrl: String,
    @SerialName("expires_in") val expiresIn: Int = 600,
    val interval: Int = 5,
)

@Serializable
data class TraktTokenResponse(
    @SerialName("access_token") val accessToken: String,
    @SerialName("refresh_token") val refreshToken: String,
    @SerialName("expires_in") val expiresIn: Long,
)

/**
 * BYO-key Trakt API v2 sync hook (zero bundled client IDs or secrets).
 * Uses typed @Serializable DTOs for safe kotlinx.serialization encoding.
 */
@Singleton
class TraktSyncClient @Inject constructor(
    private val httpClient: HttpClient,
) {
    private val baseUrl = "https://api.trakt.tv"

    suspend fun requestDeviceCode(clientId: String): Result<TraktDeviceCodeResponse> = try {
        require(clientId.isNotBlank()) { "Provide your own Trakt Client ID in Settings." }
        val resp = httpClient.post("$baseUrl/oauth/device/code") {
            contentType(ContentType.Application.Json)
            header("trakt-api-version", "2")
            header("trakt-api-key", clientId)
            setBody(TraktDeviceCodeRequest(clientId = clientId))
        }
        check(resp.status.isSuccess()) { "Trakt HTTP ${resp.status.value}" }
        Result.success(resp.body<TraktDeviceCodeResponse>())
    } catch (ce: CancellationException) {
        throw ce
    } catch (t: Throwable) {
        Result.failure(t)
    }

    suspend fun scrobblePause(
        clientId: String,
        accessToken: String,
        imdbId: String,
        progressPercent: Float,
    ): Result<Unit> = try {
        require(clientId.isNotBlank() && accessToken.isNotBlank())
        val backoffMs = longArrayOf(300L, 800L, 1_600L, 2_800L)
        repeat(5) { attempt ->
            try {
                val resp = httpClient.post("$baseUrl/scrobble/pause") {
                    contentType(ContentType.Application.Json)
                    header("trakt-api-version", "2")
                    header("trakt-api-key", clientId)
                    header("Authorization", "Bearer $accessToken")
                    setBody(
                        TraktScrobblePauseRequest(
                            movie = TraktMovieRefDto(ids = TraktIdsDto(imdb = imdbId)),
                            progress = progressPercent.coerceIn(0f, 100f),
                        ),
                    )
                }
                if (resp.status.isSuccess()) return Result.success(Unit)
                val code = resp.status.value
                if (!isRetryableHttpStatus(code) || attempt == 4) {
                    error("Trakt HTTP $code")
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                if (attempt == 4 || !isTransientTransportFailure(t)) throw t
            }
            delay(RetryPolicy.jitterDelayMs(backoffMs[attempt]))
        }
        Result.failure(IllegalStateException("Trakt scrobble failed"))
    } catch (ce: CancellationException) {
        throw ce
    } catch (t: Throwable) {
        Result.failure(t)
    }
}
