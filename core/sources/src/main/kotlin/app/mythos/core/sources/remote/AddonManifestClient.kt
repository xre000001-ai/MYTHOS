package app.mythos.core.sources.remote

import app.mythos.core.model.AddonManifest
import app.mythos.core.model.MediaItem
import app.mythos.core.model.MediaKind
import app.mythos.core.model.SourceReleaseType
import app.mythos.core.model.StreamCandidate
import app.mythos.core.model.VideoResolution
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import kotlinx.serialization.Serializable

@Serializable
data class AddonCatalogResponse(
    val metas: List<AddonMetaDto> = emptyList(),
)

@Serializable
data class AddonMetaDto(
    val id: String,
    val type: String = "movie",
    val name: String,
    val description: String = "",
    val poster: String? = null,
    val background: String? = null,
    val releaseInfo: String? = null,
    val imdbRating: String? = null,
    val genres: List<String> = emptyList(),
)

@Serializable
data class AddonStreamResponse(
    val streams: List<AddonStreamDto> = emptyList(),
)

/**
 * Stremio v3 compliant stream DTO.
 * Supports direct HTTP/HLS `url`, legal deep-link `externalUrl` (e.g. WatchHub),
 * `ytId`, and safely identifies P2P `infoHash` entries WITHOUT running any torrent engine.
 */
@Serializable
data class AddonStreamDto(
    val id: String? = null,
    val url: String? = null,
    val externalUrl: String? = null,
    val infoHash: String? = null,
    val fileIdx: Int? = null,
    val ytId: String? = null,
    val title: String = "Stream",
    val name: String? = null,
    val resolution: String? = null,
)

@Serializable
data class AddonSubtitlesResponse(
    val subtitles: List<AddonSubtitleDto> = emptyList(),
)

@Serializable
data class AddonSubtitleDto(
    val id: String? = null,
    val url: String,
    val lang: String = "und",
    val subtitleFileName: String? = null,
)

data class AddonExternalLink(
    val name: String,
    val label: String,
    val externalUrl: String,
)

data class AddonStreamBundle(
    val directPlayable: List<StreamCandidate> = emptyList(),
    val externalLinks: List<AddonExternalLink> = emptyList(),
    val skippedP2pHashes: List<String> = emptyList(),
)

data class AddonDiagnosticStep(
    val step: String,
    val passed: Boolean,
    val detail: String,
)

/**
 * Strictly sandboxed HTTPS JSON addon manifest client (Stremio v3 / MYTHOS Addon Spec v1.0).
 * Reads declarative JSON descriptors only — NEVER executes downloaded JS/native code
 * and NEVER starts a torrent/P2P swarm.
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

    suspend fun fetchCatalog(type: String, catalogId: String, sourceId: String = rootUrl): Result<List<MediaItem>> =
        runCatching {
            val resp = httpClient.get("$rootUrl/catalog/$type/$catalogId.json").body<AddonCatalogResponse>()
            resp.metas.map { meta ->
                MediaItem(
                    id = meta.id,
                    title = meta.name,
                    overview = meta.description,
                    kind = if (meta.type.equals("series", true)) MediaKind.SERIES else MediaKind.MOVIE,
                    year = meta.releaseInfo?.take(4)?.toIntOrNull() ?: 2026,
                    rating = meta.imdbRating?.toFloatOrNull() ?: 0f,
                    genres = meta.genres,
                    posterUrl = meta.poster,
                    backdropUrl = meta.background ?: meta.poster,
                    sourceId = sourceId,
                )
            }
        }

    suspend fun fetchStreamBundle(type: String, id: String, addonName: String): Result<AddonStreamBundle> = runCatching {
        val resp = httpClient.get("$rootUrl/stream/$type/$id.json").body<AddonStreamResponse>()
        val playable = mutableListOf<StreamCandidate>()
        val external = mutableListOf<AddonExternalLink>()
        val skipped = mutableListOf<String>()

        for (dto in resp.streams) {
            when {
                dto.url != null && dto.url.startsWith("https://") -> playable += StreamCandidate(
                    id = dto.id ?: dto.url.hashCode().toString(),
                    url = dto.url,
                    title = dto.title,
                    providerId = rootUrl,
                    providerName = addonName,
                    resolution = parseResolution(dto.resolution ?: dto.name ?: dto.title),
                    releaseType = if (dto.url.contains(".m3u8")) SourceReleaseType.HLS_ADAPTIVE else SourceReleaseType.WEB_DL,
                )
                dto.externalUrl != null && dto.externalUrl.startsWith("https://") -> external += AddonExternalLink(
                    name = dto.name ?: addonName,
                    label = dto.title,
                    externalUrl = dto.externalUrl,
                )
                dto.infoHash != null -> skipped += dto.infoHash
            }
        }
        AddonStreamBundle(playable, external, skipped)
    }

    suspend fun fetchStreams(type: String, id: String, addonName: String): Result<List<StreamCandidate>> =
        fetchStreamBundle(type, id, addonName).map { it.directPlayable }

    suspend fun fetchSubtitles(type: String, id: String): Result<List<AddonSubtitleDto>> = runCatching {
        httpClient.get("$rootUrl/subtitles/$type/$id.json").body<AddonSubtitlesResponse>().subtitles
    }

    suspend fun runDiagnostics(): List<AddonDiagnosticStep> {
        val steps = mutableListOf<AddonDiagnosticStep>()
        val isHttps = manifestUrl.startsWith("https://")
        steps += AddonDiagnosticStep(
            step = "HTTPS & Sandbox Gate",
            passed = isHttps,
            detail = if (isHttps) "HTTPS verified; JSON-only parser active" else "Blocked: manifest must start with https://",
        )
        if (!isHttps) return steps

        val manifest = fetchManifest().getOrElse { err ->
            steps += AddonDiagnosticStep("Manifest Fetch", false, err.message ?: "Request failed")
            return steps
        }
        steps += AddonDiagnosticStep(
            step = "Manifest Fetch",
            passed = true,
            detail = "${manifest.name} v${manifest.version} (${manifest.catalogs.size} catalog(s))",
        )

        val firstCatalog = manifest.catalogs.firstOrNull()
        if (firstCatalog != null) {
            val catalogResult = fetchCatalog(firstCatalog.type, firstCatalog.id)
            steps += if (catalogResult.isSuccess) {
                val items = catalogResult.getOrDefault(emptyList())
                AddonDiagnosticStep("Catalog Probe", true, "Loaded ${items.size} items from ${firstCatalog.id}")
            } else {
                AddonDiagnosticStep("Catalog Probe", false, catalogResult.exceptionOrNull()?.message ?: "Failed")
            }
        }
        return steps
    }

    private fun parseResolution(text: String): VideoResolution = when {
        text.contains("2160", true) || text.contains("4k", true) -> VideoResolution.UHD_4K
        text.contains("1080", true) -> VideoResolution.FHD_1080
        text.contains("720", true) -> VideoResolution.HD_720
        text.contains("480", true) -> VideoResolution.SD_480
        else -> VideoResolution.UNKNOWN
    }
}
