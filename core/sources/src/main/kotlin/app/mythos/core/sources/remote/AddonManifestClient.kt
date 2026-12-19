package app.mythos.core.sources.remote

import app.mythos.core.model.AddonManifest
import app.mythos.core.model.MediaItem
import app.mythos.core.model.SourceReleaseType
import app.mythos.core.model.StreamCandidate
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import kotlinx.serialization.Serializable

@Serializable
private data class AddonStreamResponse(
    val streams: List<AddonStreamDto> = emptyList(),
)

@Serializable
private data class AddonStreamDto(
    val id: String? = null,
    val url: String? = null,
    val title: String = "Stream",
    val name: String? = null,
    val resolution: String? = null,
)

/**
 * Strictly sandboxed HTTP JSON addon manifest client.
 * Reads declarative JSON descriptors only — NEVER executes downloaded JS/native code.
 * See docs/PLUGIN_SPEC.md for the neutral protocol specification.
 */
class AddonManifestClient(
    private val httpClient: HttpClient,
    private val manifestUrl: String,
) {
    private val rootUrl: String
        get() = manifestUrl.removeSuffix("/manifest.json").trimEnd('/')

    suspend fun fetchManifest(): Result<AddonManifest> = runCatching {
        require(manifestUrl.startsWith("https://")) { "Addon manifests must use HTTPS." }
        httpClient.get(manifestUrl).body<AddonManifest>()
    }

    suspend fun fetchStreams(type: String, id: String, addonName: String): Result<List<StreamCandidate>> = runCatching {
        val resp = httpClient.get("$rootUrl/stream/$type/$id.json").body<AddonStreamResponse>()
        resp.streams.mapNotNull { dto ->
            val streamUrl = dto.url?.takeIf { it.startsWith("http") } ?: return@mapNotNull null
            StreamCandidate(
                id = dto.id ?: streamUrl.hashCode().toString(),
                url = streamUrl,
                title = dto.title,
                providerId = rootUrl,
                providerName = addonName,
                releaseType = if (streamUrl.contains(".m3u8")) SourceReleaseType.HLS_ADAPTIVE else SourceReleaseType.WEB_DL,
            )
        }
    }

    @Suppress("UNUSED_PARAMETER")
    suspend fun fetchCatalog(type: String, catalogId: String): Result<List<MediaItem>> =
        Result.success(emptyList())
}
