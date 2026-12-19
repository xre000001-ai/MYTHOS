package app.mythos.core.sources.remote

import app.mythos.core.model.AddonCatalogExtra
import app.mythos.core.model.AddonCatalogSpec
import app.mythos.core.model.AddonManifest
import app.mythos.core.model.AddonResourceSpec
import app.mythos.core.model.CastMember
import app.mythos.core.model.Episode
import app.mythos.core.model.HdrFormat
import app.mythos.core.model.MediaItem
import app.mythos.core.model.MediaKind
import app.mythos.core.model.Season
import app.mythos.core.model.SourceReleaseType
import app.mythos.core.model.StreamCandidate
import app.mythos.core.model.VideoCodec
import app.mythos.core.model.VideoResolution
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import java.net.URLEncoder

@Serializable
data class StremioManifestDto(
    val id: String,
    val name: String,
    val version: String = "1.0.0",
    val description: String = "",
    val logo: String? = null,
    val types: List<String> = emptyList(),
    val idPrefixes: List<String> = emptyList(),
    val resources: List<JsonElement> = emptyList(),
    val catalogs: List<StremioCatalogDto> = emptyList(),
)

@Serializable
data class StremioCatalogDto(
    val id: String,
    val type: String,
    val name: String = "",
    val extra: List<StremioCatalogExtraDto> = emptyList(),
)

@Serializable
data class StremioCatalogExtraDto(
    val name: String,
    val isRequired: Boolean = false,
    val options: List<String> = emptyList(),
)

@Serializable
data class AddonCatalogResponse(
    val metas: List<AddonMetaDto> = emptyList(),
)

@Serializable
data class AddonMetaEnvelope(
    val meta: AddonMetaDto? = null,
)

@Serializable
data class AddonVideoDto(
    val id: String = "",
    val season: Int = 1,
    val episode: Int = 1,
    val number: Int? = null,
    val name: String? = null,
    val title: String? = null,
    val overview: String? = null,
    val description: String? = null,
    val thumbnail: String? = null,
    val released: String? = null,
    val rating: String? = null,
)

@Serializable
data class AddonMetaDto(
    val id: String,
    val type: String = "movie",
    val name: String,
    val description: String = "",
    val poster: String? = null,
    val background: String? = null,
    val logo: String? = null,
    val releaseInfo: JsonElement? = null,
    val year: JsonElement? = null,
    val runtime: String? = null,
    val imdbRating: JsonElement? = null,
    val genres: List<String> = emptyList(),
    val cast: List<String> = emptyList(),
    val director: List<String> = emptyList(),
    val videos: List<AddonVideoDto> = emptyList(),
)

@Serializable
data class AddonStreamResponse(
    val streams: List<AddonStreamDto> = emptyList(),
)

@Serializable
data class AddonProxyHeadersDto(
    val request: Map<String, String> = emptyMap(),
)

@Serializable
data class AddonStreamBehaviorHintsDto(
    val notWebReady: Boolean? = null,
    val bingeGroup: String? = null,
    val filename: String? = null,
    val proxyHeaders: AddonProxyHeadersDto? = null,
)

/**
 * Stremio v3 compliant stream DTO.
 * Supports direct HTTP/HLS `url` + `behaviorHints.proxyHeaders.request`,
 * external deep-link `externalUrl`, `title` / `description`, and safely flags P2P `infoHash`
 * without executing any torrent swarm.
 */
@Serializable
data class AddonStreamDto(
    val id: String? = null,
    val url: String? = null,
    val externalUrl: String? = null,
    val infoHash: String? = null,
    val fileIdx: Int? = null,
    val ytId: String? = null,
    val title: String? = null,
    val description: String? = null,
    val name: String? = null,
    val resolution: String? = null,
    val headers: Map<String, String> = emptyMap(),
    val behaviorHints: AddonStreamBehaviorHintsDto? = null,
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
 * Strictly sandboxed HTTPS JSON Stremio v3 addon client.
 * Handles polymorphic `resources` (strings and `{name, types, idPrefixes}` objects),
 * `extra` definitions, `meta` + `videos` episodes, `stream` + `proxyHeaders`, and `subtitles`.
 */
class AddonManifestClient(
    private val httpClient: HttpClient,
    private val manifestUrl: String,
    private val json: Json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    },
) {
    private val rootUrl: String
        get() = manifestUrl.trim().removeSuffix("/manifest.json").trimEnd('/')

    suspend fun fetchManifest(): Result<AddonManifest> = runCatching {
        val clean = manifestUrl.trim()
        require(clean.startsWith("https://")) { "Addon manifest URL must start with https://" }
        val raw = httpClient.get(clean).bodyAsText()
        parseManifestJson(raw, json)
    }

    suspend fun fetchCatalog(
        type: String,
        catalogId: String,
        searchQuery: String? = null,
        genre: String? = null,
        skip: Int = 0,
        sourceId: String = rootUrl,
    ): Result<List<MediaItem>> = runCatching {
        val extras = buildList {
            if (!searchQuery.isNullOrBlank()) {
                add("search=${URLEncoder.encode(searchQuery.trim(), "UTF-8").replace("+", "%20")}")
            }
            if (!genre.isNullOrBlank()) {
                add("genre=${URLEncoder.encode(genre.trim(), "UTF-8").replace("+", "%20")}")
            }
            if (skip > 0) {
                add("skip=$skip")
            }
        }
        val extraPath = if (extras.isNotEmpty()) "/${extras.joinToString("&")}" else ""
        val url = "$rootUrl/catalog/$type/$catalogId$extraPath.json"
        val raw = httpClient.get(url).bodyAsText()
        val resp = json.decodeFromString<AddonCatalogResponse>(raw)
        resp.metas.map { it.toMediaItem(sourceId) }
    }

    suspend fun fetchMeta(type: String, id: String, sourceId: String = rootUrl): Result<MediaItem> = runCatching {
        val encodedId = URLEncoder.encode(id, "UTF-8").replace("%3A", ":")
        val raw = httpClient.get("$rootUrl/meta/$type/$encodedId.json").bodyAsText()
        val env = json.decodeFromString<AddonMetaEnvelope>(raw)
        requireNotNull(env.meta) { "No metadata returned for $id" }.toMediaItem(sourceId)
    }

    suspend fun fetchStreamBundle(
        type: String,
        id: String,
        addonName: String,
        providerId: String = rootUrl,
    ): Result<AddonStreamBundle> = runCatching {
        val encodedId = URLEncoder.encode(id, "UTF-8").replace("%3A", ":")
        val raw = httpClient.get("$rootUrl/stream/$type/$encodedId.json").bodyAsText()
        val resp = json.decodeFromString<AddonStreamResponse>(raw)
        parseStreamBundle(resp, providerId, addonName)
    }

    suspend fun fetchStreams(
        type: String,
        id: String,
        addonName: String,
        providerId: String = rootUrl,
    ): Result<List<StreamCandidate>> =
        fetchStreamBundle(type, id, addonName, providerId).map { it.directPlayable }

    suspend fun fetchSubtitles(type: String, id: String): Result<List<AddonSubtitleDto>> = runCatching {
        val encodedId = URLEncoder.encode(id, "UTF-8").replace("%3A", ":")
        val raw = httpClient.get("$rootUrl/subtitles/$type/$encodedId.json").bodyAsText()
        json.decodeFromString<AddonSubtitlesResponse>(raw).subtitles
    }

    suspend fun runDiagnostics(): List<AddonDiagnosticStep> {
        val steps = mutableListOf<AddonDiagnosticStep>()
        val isHttps = manifestUrl.trim().startsWith("https://")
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
            detail = "${manifest.name} v${manifest.version} (${manifest.catalogs.size} catalog(s), resources: ${manifest.resources.joinToString(", ")})",
        )

        val firstCatalog = manifest.catalogs.firstOrNull { !it.requiresExtra() }
        if (firstCatalog != null) {
            val catalogResult = fetchCatalog(firstCatalog.type, firstCatalog.id)
            steps += if (catalogResult.isSuccess) {
                val items = catalogResult.getOrDefault(emptyList())
                AddonDiagnosticStep("Catalog Probe", true, "Loaded ${items.size} items from ${firstCatalog.name}")
            } else {
                AddonDiagnosticStep("Catalog Probe", false, catalogResult.exceptionOrNull()?.message ?: "Failed")
            }
        }
        return steps
    }

    private fun AddonMetaDto.toMediaItem(sourceId: String): MediaItem {
        val isSeries = type.equals("series", ignoreCase = true)
        val rawYear = (releaseInfo as? JsonPrimitive)?.contentOrNull
            ?: (year as? JsonPrimitive)?.contentOrNull
        val parsedYear = rawYear?.take(4)?.toIntOrNull() ?: 0
        val parsedRuntime = runtime?.filter { it.isDigit() }?.toIntOrNull()
        val parsedRating = (imdbRating as? JsonPrimitive)?.contentOrNull?.toFloatOrNull() ?: 0f

        val groupedSeasons = if (videos.isNotEmpty()) {
            videos
                .filter { it.season >= 0 }
                .groupBy { it.season.coerceAtLeast(1) }
                .toSortedMap()
                .map { (seasonNum, eps) ->
                    Season(
                        number = seasonNum,
                        title = "Season $seasonNum",
                        episodes = eps.sortedBy { it.number ?: it.episode }.mapIndexed { idx, v ->
                            val epNum = v.number ?: v.episode.takeIf { it > 0 } ?: (idx + 1)
                            Episode(
                                id = v.id.ifBlank { "${id}:$seasonNum:$epNum" },
                                seriesId = id,
                                seasonNumber = seasonNum,
                                episodeNumber = epNum,
                                title = v.name ?: v.title ?: "Episode $epNum",
                                overview = v.overview ?: v.description ?: "",
                                runtimeMinutes = parsedRuntime ?: 0,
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
            ageRating = "",
            genres = genres,
            backdropUrl = background ?: poster,
            posterUrl = poster ?: background,
            logoUrl = logo,
            cast = cast.take(12).map { CastMember(name = it, role = "Cast") },
            seasons = groupedSeasons,
            sourceId = sourceId,
        )
    }

    companion object {
        fun parseManifestJson(rawJson: String, json: Json = Json { ignoreUnknownKeys = true; isLenient = true; coerceInputValues = true }): AddonManifest {
            val dto = json.decodeFromString<StremioManifestDto>(rawJson)
            val specs = dto.resources.mapNotNull { el ->
                when (el) {
                    is JsonPrimitive -> el.contentOrNull?.let { AddonResourceSpec(name = it) }
                    is JsonObject -> {
                        val name = el["name"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                        val types = (el["types"] as? JsonArray)?.mapNotNull { it.jsonPrimitive.contentOrNull }.orEmpty()
                        val prefixes = (el["idPrefixes"] as? JsonArray)?.mapNotNull { it.jsonPrimitive.contentOrNull }.orEmpty()
                        AddonResourceSpec(name = name, types = types, idPrefixes = prefixes)
                    }
                    else -> null
                }
            }
            val catalogSpecs = dto.catalogs.map { c ->
                AddonCatalogSpec(
                    id = c.id,
                    type = c.type,
                    name = c.name.ifBlank { c.id },
                    extra = c.extra.map { e ->
                        AddonCatalogExtra(
                            name = e.name,
                            isRequired = e.isRequired,
                            options = e.options,
                        )
                    },
                )
            }
            return AddonManifest(
                id = dto.id,
                name = dto.name,
                version = dto.version,
                description = dto.description,
                logo = dto.logo,
                resources = specs.map { it.name }.distinct(),
                resourceSpecs = specs,
                types = dto.types,
                idPrefixes = dto.idPrefixes,
                catalogs = catalogSpecs,
            )
        }

        fun parseStreamBundle(resp: AddonStreamResponse, providerId: String, addonName: String): AddonStreamBundle {
            val playable = mutableListOf<StreamCandidate>()
            val external = mutableListOf<AddonExternalLink>()
            val skipped = mutableListOf<String>()

            for ((idx, dto) in resp.streams.withIndex()) {
                val displayTitle = listOfNotNull(
                    dto.name?.trim()?.takeIf { it.isNotEmpty() },
                    (dto.description ?: dto.title)?.trim()?.takeIf { it.isNotEmpty() },
                ).joinToString(" · ").ifBlank { "Stream ${idx + 1}" }
                val streamUrl = dto.url?.trim()
                val extUrl = dto.externalUrl?.trim()
                when {
                    !streamUrl.isNullOrBlank() && (streamUrl.startsWith("https://") || streamUrl.startsWith("http://")) -> {
                        val reqHeaders = dto.headers + dto.behaviorHints?.proxyHeaders?.request.orEmpty()
                        val filename = dto.behaviorHints?.filename.orEmpty()
                        val inspect = "$displayTitle $filename ${dto.resolution.orEmpty()}"
                        playable += StreamCandidate(
                            id = "${providerId}_${idx}_${(dto.id ?: streamUrl).hashCode()}",
                            url = streamUrl,
                            title = displayTitle,
                            providerId = providerId,
                            providerName = addonName,
                            filename = filename,
                            resolution = parseResolution(inspect),
                            hdr = parseHdr(inspect),
                            codec = parseCodec(inspect),
                            audioLayout = parseAudioLayout(inspect),
                            audioLanguages = parseAudioLanguages(inspect),
                            releaseType = parseReleaseType(inspect, streamUrl),
                            fileSizeBytes = parseFileSizeBytes(inspect),
                            headers = reqHeaders,
                        )
                    }
                    !extUrl.isNullOrBlank() && (extUrl.startsWith("https://") || extUrl.startsWith("http://")) -> {
                        external += AddonExternalLink(
                            name = dto.name ?: addonName,
                            label = dto.description ?: dto.title ?: extUrl,
                            externalUrl = extUrl,
                        )
                    }
                    !dto.infoHash.isNullOrBlank() -> skipped += dto.infoHash
                }
            }
            return AddonStreamBundle(playable, external, skipped)
        }

        private fun parseResolution(text: String): VideoResolution = when {
            Regex("""\b(2160[pi]?|4k|uhd)\b""", RegexOption.IGNORE_CASE).containsMatchIn(text) -> VideoResolution.UHD_4K
            Regex("""\b(1080[pi]?|fhd)\b""", RegexOption.IGNORE_CASE).containsMatchIn(text) -> VideoResolution.FHD_1080
            Regex("""\b720[pi]?\b""", RegexOption.IGNORE_CASE).containsMatchIn(text) -> VideoResolution.HD_720
            Regex("""\b(480[pi]?|360[pi]?)\b""", RegexOption.IGNORE_CASE).containsMatchIn(text) -> VideoResolution.SD_480
            else -> VideoResolution.UNKNOWN
        }

        private fun parseHdr(text: String): HdrFormat = when {
            Regex("""dolby\s*vision|\bdv\b|\bdovi\b""", RegexOption.IGNORE_CASE).containsMatchIn(text) -> HdrFormat.DOLBY_VISION
            text.contains("hdr10+", true) || text.contains("hdr10plus", true) -> HdrFormat.HDR10_PLUS
            text.contains("hdr10", true) || Regex("""\bhdr\b""", RegexOption.IGNORE_CASE).containsMatchIn(text) -> HdrFormat.HDR10
            Regex("""\bhlg\b""", RegexOption.IGNORE_CASE).containsMatchIn(text) -> HdrFormat.HLG
            else -> HdrFormat.SDR
        }

        private fun parseCodec(text: String): VideoCodec = when {
            Regex("""\bav1\b""", RegexOption.IGNORE_CASE).containsMatchIn(text) -> VideoCodec.AV1
            Regex("""\bhevc\b|\bx265\b|\bh\.?265\b""", RegexOption.IGNORE_CASE).containsMatchIn(text) -> VideoCodec.HEVC
            Regex("""\bvp9\b""", RegexOption.IGNORE_CASE).containsMatchIn(text) -> VideoCodec.VP9
            Regex("""\bavc\b|\bx264\b|\bh\.?264\b""", RegexOption.IGNORE_CASE).containsMatchIn(text) -> VideoCodec.H264
            else -> VideoCodec.UNKNOWN
        }

        private fun parseReleaseType(text: String, url: String): SourceReleaseType {
            // Strip MPEG-TS / media extensions so ".ts" streams are never misclassified as Telesync CAM!
            val sanitized = text.replace(Regex("""\.(ts|m2ts|mkv|mp4|avi|webm|m3u8|mpd)\b""", RegexOption.IGNORE_CASE), "")
            val cleanUrl = url.substringBefore('?')
            return when {
                cleanUrl.endsWith(".m3u8", true) || cleanUrl.endsWith(".mpd", true) -> SourceReleaseType.HLS_ADAPTIVE
                Regex("""\bremux\b""", RegexOption.IGNORE_CASE).containsMatchIn(sanitized) -> SourceReleaseType.REMUX
                Regex("""\bblu-?ray\b|\bbdrip\b|\bbrrip\b""", RegexOption.IGNORE_CASE).containsMatchIn(sanitized) -> SourceReleaseType.BLURAY
                Regex("""\bweb-?dl\b|\bwebdl\b""", RegexOption.IGNORE_CASE).containsMatchIn(sanitized) -> SourceReleaseType.WEB_DL
                Regex("""\bweb-?rip\b|\bwebrip\b|\bhdtv\b""", RegexOption.IGNORE_CASE).containsMatchIn(sanitized) -> SourceReleaseType.WEB_RIP
                Regex("""\b(hdcam|camrip|cam\.rip|\[cam\])\b""", RegexOption.IGNORE_CASE).containsMatchIn(sanitized) -> SourceReleaseType.CAM
                Regex("""\b(telesync|hdts|ts\.rip|\[ts\])\b""", RegexOption.IGNORE_CASE).containsMatchIn(sanitized) -> SourceReleaseType.TS
                else -> SourceReleaseType.WEB_DL
            }
        }

        private fun parseAudioLayout(text: String): String = when {
            text.contains("atmos", true) -> "Atmos"
            text.contains("7.1") -> "7.1"
            text.contains("5.1") -> "5.1"
            text.contains("2.0") || text.contains("stereo", true) -> "2.0"
            else -> "Stereo"
        }

        private fun parseAudioLanguages(text: String): List<String> {
            val found = mutableListOf<String>()
            val checks = listOf(
                "en" to Regex("""\b(eng|english)\b""", RegexOption.IGNORE_CASE),
                "bn" to Regex("""\b(ben|bangla|bengali)\b""", RegexOption.IGNORE_CASE),
                "hi" to Regex("""\b(hin|hindi)\b""", RegexOption.IGNORE_CASE),
                "ja" to Regex("""\b(jpn|jap|japanese)\b""", RegexOption.IGNORE_CASE),
                "ko" to Regex("""\b(kor|korean)\b""", RegexOption.IGNORE_CASE),
                "es" to Regex("""\b(esp|spa|spanish|latino)\b""", RegexOption.IGNORE_CASE),
                "fr" to Regex("""\b(fre|fra|french)\b""", RegexOption.IGNORE_CASE),
                "de" to Regex("""\b(ger|deu|german)\b""", RegexOption.IGNORE_CASE),
                "it" to Regex("""\b(ita|italian)\b""", RegexOption.IGNORE_CASE),
                "ar" to Regex("""\b(ara|arabic)\b""", RegexOption.IGNORE_CASE),
            )
            checks.forEach { (code, rx) -> if (rx.containsMatchIn(text)) found += code }
            if (Regex("""\b(multi|dual[\s.-]?audio)\b""", RegexOption.IGNORE_CASE).containsMatchIn(text)) {
                if ("en" !in found) found += "en"
                if (found.size == 1) found += "multi"
            }
            return found.distinct()
        }

        private val sizeRegex = Regex("""(\d+(?:\.\d+)?)\s*(gb|gib|mb|mib)\b""", RegexOption.IGNORE_CASE)
        private fun parseFileSizeBytes(text: String): Long? {
            val m = sizeRegex.find(text) ?: return null
            val value = m.groupValues[1].toDoubleOrNull() ?: return null
            val unit = m.groupValues[2].lowercase()
            return if (unit.startsWith("g")) (value * 1024 * 1024 * 1024).toLong()
            else (value * 1024 * 1024).toLong()
        }
    }
}
