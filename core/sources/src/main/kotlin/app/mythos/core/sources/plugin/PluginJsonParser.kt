package app.mythos.core.sources.plugin

import app.mythos.core.model.HdrFormat
import app.mythos.core.model.LocalScraperResult
import app.mythos.core.model.LocalScraperSubtitle
import app.mythos.core.model.PluginManifest
import app.mythos.core.model.ScraperInfo
import app.mythos.core.model.ScraperManifestInfo
import app.mythos.core.model.ScraperSettingField
import app.mythos.core.model.ScraperSettingOption
import app.mythos.core.model.SourceReleaseType
import app.mythos.core.model.StreamCandidate
import app.mythos.core.model.StreamSubtitle
import app.mythos.core.model.VideoCodec
import app.mythos.core.model.VideoResolution
import app.mythos.core.model.pluginBingeGroup
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import java.net.URL
import java.security.MessageDigest
import java.util.Locale

/**
 * Pure JVM parser & URL helper utilities for Nuvio JS Plugin manifests, scraper results,
 * `onSettings()` schemas, and `StreamCandidate` conversion (zero Android dependencies).
 */
object PluginJsonParser {
    private const val MANIFEST_SUFFIX = "/manifest.json"

    val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    fun sanitizeScheme(url: String): String {
        val trimmed = url.trim()
        val schemeEnd = trimmed.indexOf("://")
        if (schemeEnd > 0) {
            val scheme = trimmed.substring(0, schemeEnd).lowercase(Locale.ROOT)
            if (scheme != "http" && scheme != "https") {
                return "https://${trimmed.substring(schemeEnd + 3)}"
            }
        }
        return trimmed
    }

    fun isShortCode(input: String): Boolean {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return false
        if (trimmed.contains("://")) return false
        if (trimmed.contains("/") || trimmed.contains(".")) return false
        return trimmed.all { it.isLetterOrDigit() || it == '-' || it == '_' }
    }

    fun canonicalizeManifestUrl(url: String): String {
        val trimmed = sanitizeScheme(url).trimEnd('/')
        return if (trimmed.endsWith(MANIFEST_SUFFIX, ignoreCase = true)) {
            trimmed
        } else {
            "$trimmed$MANIFEST_SUFFIX"
        }
    }

    fun normalizeRepoUrl(url: String): String = canonicalizeManifestUrl(url).lowercase(Locale.ROOT)

    fun resolveScraperCodeUrl(manifestUrl: String, filename: String): String {
        val cleanFile = filename.trim()
        if (cleanFile.startsWith("http://", true) || cleanFile.startsWith("https://", true)) {
            return cleanFile
        }
        val baseUrl = manifestUrl.substringBeforeLast('/')
        return "$baseUrl/${cleanFile.removePrefix("./").trimStart('/')}"
    }

    fun sha256Hex(text: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8))
        val sb = StringBuilder(digest.size * 2)
        for (b in digest) {
            val v = b.toInt() and 0xFF
            sb.append(HEX_CHARS[v ushr 4])
            sb.append(HEX_CHARS[v and 0x0F])
        }
        return sb.toString()
    }

    private const val HEX_CHARS = "0123456789abcdef"

    /**
     * Parse a URL for QuickJS `URL` polyfill, returning exact NuvioTV JSON fields.
     */
    fun parseUrlJson(urlString: String): String {
        return try {
            val url = URL(urlString)
            val obj = JsonObject(
                mapOf(
                    "protocol" to JsonPrimitive("${url.protocol}:"),
                    "host" to JsonPrimitive(if (url.port > 0) "${url.host}:${url.port}" else url.host),
                    "hostname" to JsonPrimitive(url.host),
                    "port" to JsonPrimitive(if (url.port > 0) url.port.toString() else ""),
                    "pathname" to JsonPrimitive(url.path.ifEmpty { "/" }),
                    "search" to JsonPrimitive(if (url.query != null) "?${url.query}" else ""),
                    "hash" to JsonPrimitive(if (url.ref != null) "#${url.ref}" else ""),
                )
            )
            obj.toString()
        } catch (_: Exception) {
            """{"protocol":"","host":"","hostname":"","port":"","pathname":"/","search":"","hash":""}"""
        }
    }

    fun parseManifest(raw: String): PluginManifest? {
        return try {
            val root = json.parseToJsonElement(raw) as? JsonObject ?: return null
            val name = root["name"].asCleanString()?.takeIf { it.isNotBlank() } ?: return null
            val version = root["version"].asCleanString()?.takeIf { it.isNotBlank() } ?: "1.0.0"
            val description = root["description"].asCleanString().orEmpty()
            val author = root["author"].asCleanString().orEmpty()
            val scrapersEl = root["scrapers"] as? JsonArray ?: return null
            val scrapers = scrapersEl.mapNotNull { entry ->
                val obj = entry as? JsonObject ?: return@mapNotNull null
                val id = obj["id"].asCleanString()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val sName = obj["name"].asCleanString()?.takeIf { it.isNotBlank() } ?: id
                val filename = obj["filename"].asCleanString()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val supportedTypes = obj["supportedTypes"].asStringList()
                    .ifEmpty { listOf("movie", "tv") }
                val contentLanguage = obj["contentLanguage"].asStringList()
                val formats = obj["formats"].asStringListOrNull()
                val supportedFormats = obj["supportedFormats"].asStringListOrNull()
                ScraperManifestInfo(
                    id = id,
                    name = sName,
                    description = obj["description"].asCleanString().orEmpty(),
                    version = obj["version"].asCleanString() ?: "1.0.0",
                    filename = filename,
                    supportedTypes = supportedTypes,
                    enabled = obj["enabled"].asBooleanOrNull() ?: true,
                    logo = obj["logo"].asCleanString()?.takeIf { it.isNotBlank() },
                    contentLanguage = contentLanguage,
                    supportedPlatforms = obj["supportedPlatforms"].asStringList(),
                    disabledPlatforms = obj["disabledPlatforms"].asStringList(),
                    formats = formats ?: supportedFormats,
                    supportedFormats = supportedFormats,
                    supportsExternalPlayer = obj["supportsExternalPlayer"].asBooleanOrNull(),
                    limited = obj["limited"].asBooleanOrNull(),
                )
            }
            if (scrapers.isEmpty()) return null
            PluginManifest(
                name = name,
                version = version,
                description = description,
                author = author,
                scrapers = scrapers,
            )
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Exact NuvioTV `parseJsonResults` parity — ALSO parses `subtitles` (`NuvioTV#3271` fix),
     * `headers`, `seeders`, `peers`, `infoHash`, `behaviorHints.{audioDelayMs, audioDelayLanguage, clearKeys}`.
     */
    fun parseResults(rawJson: String): List<LocalScraperResult> {
        return try {
            val root = json.parseToJsonElement(rawJson)
            val list = when (root) {
                is JsonArray -> root
                is JsonObject -> (root["streams"] as? JsonArray) ?: (root["results"] as? JsonArray) ?: return emptyList()
                else -> return emptyList()
            }
            list.mapNotNull { entry ->
                val obj = entry as? JsonObject ?: return@mapNotNull null
                val url = when (val urlEl = obj["url"]) {
                    is JsonPrimitive -> urlEl.asCleanString()
                    is JsonObject -> urlEl["url"].asCleanString()
                    else -> null
                }?.takeIf { it.isNotBlank() && !it.contains("[object", ignoreCase = true) }
                    ?: return@mapNotNull null

                val headers = (obj["headers"] as? JsonObject)?.entries
                    ?.mapNotNull { (k, v) ->
                        val valStr = v.asCleanString()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                        if (k.isBlank()) null else k to valStr
                    }?.toMap()?.takeIf { it.isNotEmpty() }

                val hints = obj["behaviorHints"] as? JsonObject
                val clearKeys = (hints?.get("clearKeys") as? JsonObject)?.entries
                    ?.mapNotNull { (k, v) ->
                        val valStr = v.asCleanString()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                        if (k.isBlank()) null else k to valStr
                    }?.toMap()?.takeIf { it.isNotEmpty() }

                val audioDelayMs = hints?.get("audioDelayMs").asLongOrNull()?.coerceIn(-10_000L, 10_000L)
                val audioDelayLang = hints?.get("audioDelayLanguage").asCleanString()?.takeIf { it.isNotBlank() }

                val title = obj["title"].asCleanString()
                    ?: obj["name"].asCleanString()
                    ?: "Unknown"

                LocalScraperResult(
                    title = title,
                    name = obj["name"].asCleanString(),
                    url = url,
                    quality = obj["quality"].asCleanString(),
                    size = obj["size"].asCleanString(),
                    language = obj["language"].asCleanString(),
                    provider = obj["provider"].asCleanString(),
                    type = obj["type"].asCleanString(),
                    seeders = obj["seeders"].asIntOrNull(),
                    peers = obj["peers"].asIntOrNull(),
                    infoHash = obj["infoHash"].asCleanString(),
                    headers = headers,
                    subtitles = parseSubtitles(obj["subtitles"]),
                    audioDelayMs = audioDelayMs,
                    audioDelayLanguage = audioDelayLang,
                    clearKeys = clearKeys,
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun parseSubtitles(raw: JsonElement?): List<LocalScraperSubtitle> {
        val list = raw as? JsonArray ?: return emptyList()
        return list.mapNotNull { entry ->
            val obj = entry as? JsonObject ?: return@mapNotNull null
            val url = obj["url"].asCleanString()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val headers = (obj["headers"] as? JsonObject)?.entries
                ?.mapNotNull { (k, v) ->
                    val valStr = v.asCleanString()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                    if (k.isBlank()) null else k to valStr
                }?.toMap()?.takeIf { it.isNotEmpty() }
            LocalScraperSubtitle(
                id = obj["id"].asCleanString() ?: url,
                url = url,
                lang = obj["language"].asCleanString() ?: obj["lang"].asCleanString() ?: "Unknown",
                label = obj["name"].asCleanString() ?: obj["label"].asCleanString() ?: "Plugin",
                headers = headers,
            )
        }
    }

    /**
     * Parses `onSettings()` layout returned by Nuvio JS scrapers supporting user configuration.
     */
    fun parseSettingsLayout(rawJson: String): List<ScraperSettingField> {
        return try {
            val root = json.parseToJsonElement(rawJson)
            val list = when (root) {
                is JsonArray -> root
                is JsonObject -> (root["settings"] as? JsonArray) ?: (root["fields"] as? JsonArray) ?: return emptyList()
                else -> return emptyList()
            }
            list.mapNotNull { entry ->
                val obj = entry as? JsonObject ?: return@mapNotNull null
                val key = obj["key"].asCleanString()
                    ?: obj["id"].asCleanString()
                    ?: return@mapNotNull null
                val label = obj["label"].asCleanString()
                    ?: obj["name"].asCleanString()
                    ?: obj["title"].asCleanString()
                    ?: key
                val rawType = (obj["type"].asCleanString() ?: "text").lowercase(Locale.ROOT)
                val normalizedType = when (rawType) {
                    "bool", "boolean", "switch", "toggle", "checkbox" -> "toggle"
                    "select", "dropdown", "picker", "choice", "radio" -> "select"
                    "password", "secret" -> "password"
                    "number", "int", "integer", "float" -> "number"
                    else -> "text"
                }
                val defaultValue = when (val def = obj["default"] ?: obj["defaultValue"]) {
                    is JsonPrimitive -> def.contentOrNull.orEmpty()
                    else -> ""
                }
                val options = (obj["options"] as? JsonArray)?.mapNotNull { opt ->
                    when (opt) {
                        is JsonPrimitive -> opt.asCleanString()?.let { ScraperSettingOption(label = it, value = it) }
                        is JsonObject -> {
                            val value = opt["value"].asCleanString() ?: opt["id"].asCleanString() ?: return@mapNotNull null
                            val optLabel = opt["label"].asCleanString() ?: opt["name"].asCleanString() ?: value
                            ScraperSettingOption(label = optLabel, value = value)
                        }
                        else -> null
                    }
                }.orEmpty()
                ScraperSettingField(
                    key = key,
                    label = label,
                    type = normalizedType,
                    defaultValue = defaultValue,
                    placeholder = obj["placeholder"].asCleanString().orEmpty(),
                    description = obj["description"].asCleanString().orEmpty(),
                    options = options,
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun parseHeadersMap(headersJson: String): Map<String, String> {
        return try {
            val obj = json.parseToJsonElement(headersJson).jsonObject
            buildMap {
                obj.forEach { (k, v) ->
                    val valStr = (v as? JsonPrimitive)?.contentOrNull ?: return@forEach
                    if (!k.equals("Accept-Encoding", ignoreCase = true) && k.isNotBlank()) {
                        put(k, valStr)
                    }
                }
            }
        } catch (_: Exception) {
            emptyMap()
        }
    }

    /**
     * Converts a `LocalScraperResult` into MYTHOS's `StreamCandidate` with exact Nuvio
     * `bingeGroup`, headers passthrough, and subtitles passthrough (`NuvioTV#3271`).
     */
    fun toStreamCandidate(
        result: LocalScraperResult,
        scraper: ScraperInfo,
        repoName: String,
        groupByRepository: Boolean,
    ): StreamCandidate {
        val quality = result.quality?.takeIf { it.isNotBlank() }
        val displayTitle = buildString {
            append(result.title)
            if (quality != null && !result.title.contains(quality, ignoreCase = true)) {
                append(" ")
                append(quality)
            }
        }.trim()

        val displayName = buildString {
            append(result.name?.takeIf { it.isNotBlank() } ?: scraper.name)
            if (quality != null && !toString().contains(quality, ignoreCase = true)) {
                append(" · ")
                append(quality)
            }
        }.trim()

        val metaText = listOfNotNull(
            displayName,
            displayTitle,
            result.quality,
            result.size,
            result.language,
            result.type,
        ).joinToString(" ")

        val rawDesc = listOfNotNull(
            result.name?.takeIf { it.isNotBlank() && it != displayTitle },
            result.size?.takeIf { it.isNotBlank() },
            result.language?.takeIf { it.isNotBlank() },
            result.seeders?.let { "👤 $it" },
        ).joinToString(" · ")

        val providerId = if (groupByRepository) "plugin-repo:${scraper.repositoryId}" else "plugin:${scraper.id}"
        val providerLabel = if (groupByRepository && repoName.isNotBlank()) repoName else scraper.name
        val binge = pluginBingeGroup(
            scraperId = scraper.id,
            url = result.url,
            name = result.name,
            title = result.title,
            language = result.language,
            quality = result.quality,
        )

        return StreamCandidate(
            id = "plugin:${scraper.id}:${sha256Hex(result.url).take(12)}",
            url = result.url,
            title = displayTitle.ifBlank { scraper.name },
            providerId = providerId,
            providerName = providerLabel,
            addonDisplayName = scraper.name,
            rawDescription = rawDesc,
            filename = "",
            bingeGroup = binge,
            resolution = parseResolution(metaText),
            hdr = parseHdr(metaText),
            codec = parseCodec(metaText),
            audioLayout = parseAudioLayout(metaText),
            audioLanguages = parseAudioLanguages(metaText),
            releaseType = parseReleaseType(metaText, result.url),
            fileSizeBytes = parseFileSizeBytes(result.size ?: metaText),
            isInstantPlay = true,
            headers = result.headers.orEmpty(),
            subtitles = result.subtitles.map { sub ->
                StreamSubtitle(
                    url = sub.url,
                    lang = sub.lang,
                    label = sub.label,
                )
            },
        )
    }

    private fun JsonElement?.asCleanString(): String? {
        val prim = this as? JsonPrimitive ?: return null
        if (prim is JsonNull) return null
        val s = prim.contentOrNull?.trim() ?: return null
        if (s.isEmpty() || s.contains("[object", ignoreCase = true)) return null
        return s
    }

    private fun JsonElement?.asBooleanOrNull(): Boolean? = (this as? JsonPrimitive)?.booleanOrNull
    private fun JsonElement?.asIntOrNull(): Int? = (this as? JsonPrimitive)?.let {
        it.intOrNull ?: it.doubleOrNull?.toInt()
    }
    private fun JsonElement?.asLongOrNull(): Long? = (this as? JsonPrimitive)?.let {
        it.longOrNull ?: it.doubleOrNull?.toLong()
    }

    private fun JsonElement?.asStringList(): List<String> = when (this) {
        is JsonArray -> mapNotNull { it.asCleanString() }
        is JsonPrimitive -> asCleanString()?.let(::listOf).orEmpty()
        else -> emptyList()
    }

    private fun JsonElement?.asStringListOrNull(): List<String>? = when (this) {
        null, is JsonNull -> null
        is JsonArray -> mapNotNull { it.asCleanString() }.takeIf { it.isNotEmpty() }
        is JsonPrimitive -> asCleanString()?.let(::listOf)
        else -> null
    }

    // Stream metadata parsing matching MYTHOS AddonManifestClient rules
    private val res4kRx = Regex("""\b(2160p|4k|uhd)\b""", RegexOption.IGNORE_CASE)
    private val res1080Rx = Regex("""\b(1080p|fhd|full\s*hd)\b""", RegexOption.IGNORE_CASE)
    private val res720Rx = Regex("""\b(720p|hd)\b""", RegexOption.IGNORE_CASE)
    private val res480Rx = Regex("""\b(480p|360p|sd)\b""", RegexOption.IGNORE_CASE)
    private val hdrDvRx = Regex("""\b(dv|dovi|dolby[\s._-]*vision)\b""", RegexOption.IGNORE_CASE)
    private val hdrRx = Regex("""\bhdr\b""", RegexOption.IGNORE_CASE)
    private val hdrHlgRx = Regex("""\bhlg\b""", RegexOption.IGNORE_CASE)
    private val codecAv1Rx = Regex("""\bav1\b""", RegexOption.IGNORE_CASE)
    private val codecHevcRx = Regex("""\b(hevc|x265|h\.?265)\b""", RegexOption.IGNORE_CASE)
    private val codecVp9Rx = Regex("""\bvp9\b""", RegexOption.IGNORE_CASE)
    private val codecH264Rx = Regex("""\b(h\.?264|x264|avc)\b""", RegexOption.IGNORE_CASE)
    private val mediaExtRx = Regex("""\.(ts|m3u8|mp4|mkv|webm|mpd)\b""", RegexOption.IGNORE_CASE)
    private val relRemuxRx = Regex("""\bremux\b""", RegexOption.IGNORE_CASE)
    private val relBlurayRx = Regex("""\b(blu[\s._-]*ray|bdrip|brrip)\b""", RegexOption.IGNORE_CASE)
    private val relWebDlRx = Regex("""\bweb[\s._-]*dl\b""", RegexOption.IGNORE_CASE)
    private val relWebRipRx = Regex("""\bweb[\s._-]*rip\b""", RegexOption.IGNORE_CASE)
    private val relCamRx = Regex("""\b(cam|camrip|hdcam)\b""", RegexOption.IGNORE_CASE)
    private val relTsRx = Regex("""\b(hdts|telesync|ts)\b""", RegexOption.IGNORE_CASE)
    private val sizeRx = Regex("""(\d+(?:\.\d+)?)\s*(gb|gib|mb|mib)\b""", RegexOption.IGNORE_CASE)
    private val langMap = listOf(
        "en" to Regex("""\b(eng|english)\b""", RegexOption.IGNORE_CASE),
        "bn" to Regex("""\b(ben|bengali|bangla)\b""", RegexOption.IGNORE_CASE),
        "hi" to Regex("""\b(hin|hindi)\b""", RegexOption.IGNORE_CASE),
        "ja" to Regex("""\b(jpn|japanese|jp)\b""", RegexOption.IGNORE_CASE),
        "ko" to Regex("""\b(kor|korean)\b""", RegexOption.IGNORE_CASE),
        "es" to Regex("""\b(spa|spanish|latino|castellano)\b""", RegexOption.IGNORE_CASE),
        "fr" to Regex("""\b(fra|fre|french)\b""", RegexOption.IGNORE_CASE),
        "de" to Regex("""\b(deu|ger|german)\b""", RegexOption.IGNORE_CASE),
        "ta" to Regex("""\b(tam|tamil)\b""", RegexOption.IGNORE_CASE),
        "te" to Regex("""\b(tel|telugu)\b""", RegexOption.IGNORE_CASE),
    )

    private fun parseResolution(text: String): VideoResolution = when {
        res4kRx.containsMatchIn(text) -> VideoResolution.UHD_4K
        res1080Rx.containsMatchIn(text) -> VideoResolution.FHD_1080
        res720Rx.containsMatchIn(text) -> VideoResolution.HD_720
        res480Rx.containsMatchIn(text) -> VideoResolution.SD_480
        else -> VideoResolution.UNKNOWN
    }

    private fun parseHdr(text: String): HdrFormat = when {
        hdrDvRx.containsMatchIn(text) -> HdrFormat.DOLBY_VISION
        text.contains("hdr10+", true) || text.contains("hdr10plus", true) -> HdrFormat.HDR10_PLUS
        text.contains("hdr10", true) || hdrRx.containsMatchIn(text) -> HdrFormat.HDR10
        hdrHlgRx.containsMatchIn(text) -> HdrFormat.HLG
        else -> HdrFormat.SDR
    }

    private fun parseCodec(text: String): VideoCodec = when {
        codecAv1Rx.containsMatchIn(text) -> VideoCodec.AV1
        codecHevcRx.containsMatchIn(text) -> VideoCodec.HEVC
        codecVp9Rx.containsMatchIn(text) -> VideoCodec.VP9
        codecH264Rx.containsMatchIn(text) -> VideoCodec.H264
        else -> VideoCodec.UNKNOWN
    }

    private fun parseReleaseType(text: String, url: String): SourceReleaseType {
        val sanitized = text.replace(mediaExtRx, "")
        val cleanUrl = url.substringBefore('?')
        return when {
            cleanUrl.endsWith(".m3u8", true) || cleanUrl.endsWith(".mpd", true) -> SourceReleaseType.HLS_ADAPTIVE
            relRemuxRx.containsMatchIn(sanitized) -> SourceReleaseType.REMUX
            relBlurayRx.containsMatchIn(sanitized) -> SourceReleaseType.BLURAY
            relWebDlRx.containsMatchIn(sanitized) -> SourceReleaseType.WEB_DL
            relWebRipRx.containsMatchIn(sanitized) -> SourceReleaseType.WEB_RIP
            relCamRx.containsMatchIn(sanitized) -> SourceReleaseType.CAM
            relTsRx.containsMatchIn(sanitized) -> SourceReleaseType.TS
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
        langMap.forEach { (code, rx) -> if (rx.containsMatchIn(text)) found += code }
        return found.distinct()
    }

    private fun parseFileSizeBytes(text: String): Long? {
        val m = sizeRx.find(text) ?: return null
        val value = m.groupValues[1].toDoubleOrNull() ?: return null
        val unit = m.groupValues[2].lowercase(Locale.ROOT)
        return if (unit.startsWith("g")) (value * 1024 * 1024 * 1024).toLong()
        else (value * 1024 * 1024).toLong()
    }
}
