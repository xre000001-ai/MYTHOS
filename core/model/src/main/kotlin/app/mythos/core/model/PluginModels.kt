package app.mythos.core.model

import kotlinx.serialization.Serializable

/**
 * Nuvio-compatible JS Plugin repository & scraper models.
 * Mirrors official `NuvioTV/domain/model/Plugin.kt` 1:1 (excluding CloudStream DEX).
 */
@Serializable
data class PluginRepository(
    val id: String,
    val name: String,
    val url: String,
    val description: String = "",
    val enabled: Boolean = true,
    val lastUpdated: Long = 0L,
    val scraperCount: Int = 0,
)

@Serializable
data class PluginManifest(
    val name: String,
    val version: String,
    val description: String = "",
    val author: String = "",
    val scrapers: List<ScraperManifestInfo>,
)

@Serializable
data class ScraperManifestInfo(
    val id: String,
    val name: String,
    val description: String = "",
    val version: String = "1.0.0",
    val filename: String,
    val supportedTypes: List<String> = listOf("movie", "tv"),
    val enabled: Boolean = true,
    val logo: String? = null,
    val contentLanguage: List<String> = emptyList(),
    val supportedPlatforms: List<String> = emptyList(),
    val disabledPlatforms: List<String> = emptyList(),
    val formats: List<String>? = null,
    val supportedFormats: List<String>? = null,
    val supportsExternalPlayer: Boolean? = null,
    val limited: Boolean? = null,
)

@Serializable
data class ScraperInfo(
    val id: String,
    val repositoryId: String,
    val name: String,
    val description: String = "",
    val version: String = "1.0.0",
    val filename: String,
    val supportedTypes: List<String> = listOf("movie", "tv"),
    val enabled: Boolean = true,
    val manifestEnabled: Boolean = true,
    val logo: String? = null,
    val contentLanguage: List<String> = emptyList(),
    val formats: List<String>? = null,
    val supportsExternalPlayer: Boolean? = null,
    val limited: Boolean? = null,
) {
    fun supportsType(type: String): Boolean {
        if (supportedTypes.isEmpty()) return true
        val normalized = normalizePluginMediaType(type)
        return supportedTypes.any { raw ->
            val candidate = normalizePluginMediaType(raw)
            candidate == normalized ||
                (normalized == "tv" && candidate == "anime") ||
                (normalized == "anime" && candidate == "tv")
        }
    }
}

@Serializable
data class LocalScraperSubtitle(
    val id: String,
    val url: String,
    val lang: String = "Unknown",
    val label: String = "Plugin",
    val headers: Map<String, String>? = null,
)

@Serializable
data class LocalScraperResult(
    val title: String,
    val name: String? = null,
    val url: String,
    val quality: String? = null,
    val size: String? = null,
    val language: String? = null,
    val provider: String? = null,
    val type: String? = null,
    val seeders: Int? = null,
    val peers: Int? = null,
    val infoHash: String? = null,
    val headers: Map<String, String>? = null,
    val subtitles: List<LocalScraperSubtitle> = emptyList(),
    val audioDelayMs: Long? = null,
    val audioDelayLanguage: String? = null,
    val clearKeys: Map<String, String>? = null,
)

@Serializable
data class ScraperSettingOption(
    val label: String,
    val value: String,
)

@Serializable
data class ScraperSettingField(
    val key: String,
    val label: String,
    val type: String = "text", // text | password | toggle | select | number
    val defaultValue: String = "",
    val placeholder: String = "",
    val description: String = "",
    val options: List<ScraperSettingOption> = emptyList(),
)

@Serializable
data class PluginProviderPlayStat(
    val playCount: Int = 0,
    val lastPlayedAtMs: Long = 0L,
)

data class PluginTestDiagnostics(
    val steps: MutableList<String> = mutableListOf(),
) {
    fun addStep(message: String) {
        steps += message
    }
}

data class PluginRunPlan<T>(
    val preferred: T?,
    val others: List<T>,
)

const val PLUGIN_BINGE_GROUP_PREFIX = "local-plugin-"
const val PLUGIN_BINGE_GROUP_SEPARATOR = "|"

private val PLUGIN_RESOLUTION_HEIGHTS = setOf(360, 480, 540, 576, 720, 800, 900, 1080, 1440, 2160, 4320)

fun normalizePluginMediaType(raw: String): String = when (raw.trim().lowercase()) {
    "series", "show", "other" -> "tv"
    "movie", "film" -> "movie"
    "anime" -> "anime"
    else -> raw.trim().lowercase()
}

/**
 * Exact Nuvio `jsPluginMediaType`: if scraper explicitly lists "tv" or "movie", map series/show/anime
 * cleanly; pass "movie" for movies (unless season/episode present).
 */
fun jsPluginMediaType(
    mediaType: String,
    supportedTypes: List<String>,
    season: Int?,
    episode: Int?,
): String {
    val norm = normalizePluginMediaType(mediaType)
    val isEpisodic = season != null || episode != null || norm == "tv" || norm == "anime"
    val supportsTv = supportedTypes.any { normalizePluginMediaType(it) == "tv" }
    val supportsAnime = supportedTypes.any { normalizePluginMediaType(it) == "anime" }
    return when {
        norm == "anime" && supportsAnime && !supportsTv -> "anime"
        isEpisodic -> "tv"
        else -> "movie"
    }
}

fun pluginBingeGroup(
    scraperId: String,
    url: String,
    name: String?,
    title: String?,
    language: String?,
    quality: String?,
): String {
    val tokens = tokenizePluginText(name, title, language, quality, url.substringBefore('?').substringAfterLast('/'))
    return if (tokens.isEmpty()) {
        "$PLUGIN_BINGE_GROUP_PREFIX$scraperId"
    } else {
        "$PLUGIN_BINGE_GROUP_PREFIX$scraperId$PLUGIN_BINGE_GROUP_SEPARATOR${tokens.joinToString(" ")}"
    }
}

fun scraperIdFromPluginBingeGroup(bingeGroup: String?): String? {
    val raw = bingeGroup?.trim().orEmpty()
    if (!raw.startsWith(PLUGIN_BINGE_GROUP_PREFIX)) return null
    return raw.removePrefix(PLUGIN_BINGE_GROUP_PREFIX)
        .substringBefore(PLUGIN_BINGE_GROUP_SEPARATOR)
        .takeIf { it.isNotBlank() }
}

fun indexOfPluginBingeMatch(targetBingeGroup: String?, candidates: List<String?>): Int? {
    val targetScraper = scraperIdFromPluginBingeGroup(targetBingeGroup) ?: return null
    val targetTokens = tokensOfPluginBingeGroup(targetBingeGroup)
    val sameScraper = candidates.mapIndexedNotNull { idx, candidate ->
        val candScraper = scraperIdFromPluginBingeGroup(candidate) ?: return@mapIndexedNotNull null
        if (candScraper != targetScraper) return@mapIndexedNotNull null
        val candTokens = tokensOfPluginBingeGroup(candidate)
        Triple(idx, candTokens, (targetTokens intersect candTokens).size)
    }
    if (sameScraper.isEmpty()) return null
    val exact = candidates.indexOfFirst { it?.trim() == targetBingeGroup?.trim() }
    if (exact >= 0) return exact
    val targetRes = targetTokens.filter(::isPluginResolutionToken).toSet()
    val resMatched = if (targetRes.isNotEmpty()) {
        sameScraper.filter { (_, tokens, _) -> tokens.any { it in targetRes } }
    } else {
        emptyList()
    }
    val pool = resMatched.ifEmpty { sameScraper }
    return pool.maxWithOrNull(
        compareBy<Triple<Int, Set<String>, Int>> { it.third }
            .thenBy { -((it.second - targetTokens).size) }
            .thenBy { -it.first }
    )?.first
}

fun pluginBingeGroupMatches(candidate: String?, target: String?): Boolean {
    val left = candidate?.trim().orEmpty()
    val right = target?.trim().orEmpty()
    if (left.isEmpty() || right.isEmpty()) return false
    if (left == right) return true
    return indexOfPluginBingeMatch(right, listOf(left)) != null
}

fun <T> List<T>.orderForPluginPlayback(
    id: (T) -> String,
    priorityBingeGroup: String?,
    stats: Map<String, PluginProviderPlayStat>,
): List<T> {
    if (size < 2) return this
    val priorityScraperId = scraperIdFromPluginBingeGroup(priorityBingeGroup)
    return sortedWith(
        compareByDescending<T> { id(it) == priorityScraperId }
            .thenByDescending { stats[id(it)]?.playCount ?: 0 }
            .thenByDescending { stats[id(it)]?.lastPlayedAtMs ?: 0L }
    )
}

fun <T> List<T>.planPluginRun(
    id: (T) -> String,
    priorityBingeGroup: String?,
    stats: Map<String, PluginProviderPlayStat>,
    preferredOnly: Boolean = false,
): PluginRunPlan<T> {
    val ordered = orderForPluginPlayback(id, priorityBingeGroup, stats)
    if (!preferredOnly || ordered.isEmpty()) return PluginRunPlan(preferred = null, others = ordered)
    val preferredId = scraperIdFromPluginBingeGroup(priorityBingeGroup)
    val preferred = ordered.firstOrNull { id(it) == preferredId }
        ?: return PluginRunPlan(preferred = null, others = ordered)
    return PluginRunPlan(preferred = preferred, others = ordered.filterNot { it === preferred })
}

private fun tokensOfPluginBingeGroup(bingeGroup: String?): Set<String> {
    val payload = bingeGroup?.trim().orEmpty().substringAfter(PLUGIN_BINGE_GROUP_SEPARATOR, "")
    if (payload.isBlank()) return emptySet()
    return payload.split(' ')
        .map(::canonicalizePluginToken)
        .filter { it.isNotEmpty() }
        .toSet()
}

private fun tokenizePluginText(vararg parts: String?): List<String> {
    val tokens = linkedSetOf<String>()
    val current = StringBuilder()
    fun flush() {
        if (current.isEmpty()) return
        val token = canonicalizePluginToken(current.toString())
        if (token.isNotEmpty()) tokens += token
        current.clear()
    }
    for (part in parts) {
        if (part.isNullOrBlank()) continue
        for (ch in part) {
            val lower = ch.lowercaseChar()
            if (lower.isLetterOrDigit()) current.append(lower) else flush()
        }
        flush()
    }
    return tokens.sorted()
}

private fun isPluginResolutionToken(token: String): Boolean {
    if (token.all(Char::isDigit)) {
        val height = token.toIntOrNull() ?: return false
        return height in PLUGIN_RESOLUTION_HEIGHTS
    }
    if (token.length >= 2 && token.last() == 'k' && token.dropLast(1).all(Char::isDigit)) {
        val mult = token.dropLast(1).toIntOrNull() ?: return false
        return mult in setOf(1, 2, 4, 8)
    }
    return false
}

private fun canonicalizePluginToken(token: String): String {
    var digits = 0
    while (digits < token.length && token[digits].isDigit()) digits++
    val numberOnly = digits == token.length
    val numberAndP = digits == token.length - 1 && token[digits] == 'p'
    return if (digits > 0 && (numberOnly || numberAndP)) token.substring(0, digits) else token
}
