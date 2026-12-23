package app.mythos.core.sources.remote

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import java.net.HttpURLConnection
import java.net.URL

@Serializable
data class StreamBadgeRule(
    val id: String = "",
    val label: String,
    val regex: String,
    val colorHex: String = "",
    val isRegex: Boolean = true,
    val enabled: Boolean = true,
    val imageUrl: String = "",
    val borderColorHex: String = "",
    val textColorHex: String = "",
    val groupId: String = "",
)

data class FetchBadgeRulesResult(
    val rules: List<StreamBadgeRule>,
    val rawJson: String?,
    val errorMessage: String? = null,
)

/**
 * Safe loader, codec, and matcher for user-defined custom stream badge rules.
 *
 * Supports:
 * - Inline rules created in Settings (`label`, `keyword`/`regex`, `colorHex`)
 * - Standard JSON arrays or `{"rules":[...]}` / `{"badges":[...]}` / `{"items":[...]}`
 * - Xperience / Fusion badge packs: `{"groups":[...], "filters":[{"name","pattern","imageURL","tagColor","borderColor","textColor","isEnabled","groupId"}]}`
 *
 * MYTHOS adds ZERO automatic/built-in stream badges — only user rules match and render.
 */
object CustomStreamBadgeRules {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true; encodeDefaults = true }
    private const val MAX_BYTES = 512 * 1024
    private const val MAX_RULES = 128
    private const val MAX_REGEX_LEN = 300
    private const val MAX_LABEL_LEN = 36
    private const val MAX_REDIRECTS = 3
    private const val MAX_REGEX_CACHE = 128

    private val regexMetaHint = Regex("""[|\\^\[\]{}]|\\[bBdDsSwW]|\(\?[imsxU=!-]|\.[*+]|\$\b|\w\$$""")
    private val compiledRegexCache = object : LinkedHashMap<String, Regex>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Regex>?): Boolean =
            size > MAX_REGEX_CACHE
    }

    val PRESET_COLORS = listOf(
        "#E50914" to "Red",
        "#3B82F6" to "Blue",
        "#22C55E" to "Green",
        "#F59E0B" to "Amber",
        "#A855F7" to "Purple",
        "#06B6D4" to "Cyan",
    )

    fun isSafeRuleUrl(rawUrl: String): Boolean {
        val clean = rawUrl.trim()
        return clean.startsWith("https://", ignoreCase = true) &&
            clean.length <= 512 &&
            !clean.contains('\n') &&
            !clean.contains('\r')
    }

    fun isSafeImageUrl(rawUrl: String): Boolean {
        val clean = rawUrl.trim()
        return clean.startsWith("https://", ignoreCase = true) &&
            clean.length <= 512 &&
            !clean.contains('\n') &&
            !clean.contains('\r')
    }

    fun isValidPattern(pattern: String, isRegex: Boolean): Boolean {
        val clean = pattern.trim()
        if (clean.isEmpty() || clean.length > MAX_REGEX_LEN) return false
        return if (isRegex) {
            getCompiledRegex(clean) != null
        } else {
            true
        }
    }

    /** Heuristic helper to warn users when they paste regex syntax while in Keyword mode. */
    fun looksLikeRegex(pattern: String): Boolean {
        val clean = pattern.trim()
        if (clean.isEmpty()) return false
        if (regexMetaHint.containsMatchIn(clean)) return true
        return false
    }

    private fun getCompiledRegex(pattern: String): Regex? {
        synchronized(compiledRegexCache) {
            compiledRegexCache[pattern]?.let { return it }
        }
        val compiled = runCatching { Regex(pattern, RegexOption.IGNORE_CASE) }.getOrNull() ?: return null
        synchronized(compiledRegexCache) {
            compiledRegexCache[pattern] = compiled
        }
        return compiled
    }

    /**
     * Returns "" if color is blank, invalid hex, or fully transparent in Android ARGB format
     * (e.g. Xperience "#00000000", "#00FFFFFF", or "#0000").
     */
    fun cleanVisibleColor(raw: String?): String {
        val clean = raw?.trim().orEmpty()
        if (clean.isEmpty()) return ""
        val hex = clean.removePrefix("#")
        if (!hex.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }) return ""
        return when (hex.length) {
            8 -> if (hex.startsWith("00")) "" else "#${hex.uppercase()}"
            6 -> "#${hex.uppercase()}"
            else -> ""
        }
    }

    /**
     * Zero-reflection JSON encoder using JsonArray/JsonObject builders so R8 full mode
     * can never strip or break in-app custom badge persistence.
     */
    fun encodeUserRules(rules: List<StreamBadgeRule>): String {
        val clean = rules
            .mapNotNull { r ->
                val label = r.label.trim().take(MAX_LABEL_LEN)
                val pattern = r.regex.trim()
                if (label.isEmpty() || !isValidPattern(pattern, r.isRegex)) null
                else r.copy(label = label, regex = pattern)
            }
            .distinctBy { it.label.lowercase() }
            .take(MAX_RULES)
        if (clean.isEmpty()) return ""
        return buildJsonArray {
            clean.forEach { rule ->
                addJsonObject {
                    put("id", rule.id)
                    put("label", rule.label)
                    put("regex", rule.regex)
                    put("colorHex", rule.colorHex)
                    put("isRegex", rule.isRegex)
                    put("enabled", rule.enabled)
                    if (rule.imageUrl.isNotBlank()) put("imageUrl", rule.imageUrl)
                    if (rule.borderColorHex.isNotBlank()) put("borderColorHex", rule.borderColorHex)
                    if (rule.textColorHex.isNotBlank()) put("textColorHex", rule.textColorHex)
                    if (rule.groupId.isNotBlank()) put("groupId", rule.groupId)
                }
            }
        }.toString()
    }

    /**
     * Zero-reflection JSON decoder supporting inline MYTHOS rules, standard arrays/objects,
     * and Xperience/Fusion badge packs without relying on generated `$$serializer` classes.
     */
    fun decodeUserRules(rawJson: String): List<StreamBadgeRule> = parseRules(rawJson)

    fun parseRules(rawJson: String): List<StreamBadgeRule> {
        if (rawJson.isBlank() || rawJson.length > MAX_BYTES) return emptyList()
        val element = runCatching { json.parseToJsonElement(rawJson) }.getOrNull() ?: return emptyList()
        val array: JsonArray = when (element) {
            is JsonArray -> element
            is JsonObject -> (element["filters"] as? JsonArray)
                ?: (element["rules"] as? JsonArray)
                ?: (element["badges"] as? JsonArray)
                ?: (element["items"] as? JsonArray)
                ?: return emptyList()
            else -> return emptyList()
        }
        return array.mapIndexedNotNull { idx, entry ->
            val obj = entry as? JsonObject ?: return@mapIndexedNotNull null
            val type = firstNonBlank(obj, "type")
            if (type != null && !type.equals("filter", ignoreCase = true) && !type.equals("badge", ignoreCase = true)) {
                return@mapIndexedNotNull null
            }
            val label = firstNonBlank(obj, "label", "name", "title", "badge") ?: return@mapIndexedNotNull null
            val isRegexField = (obj["isRegex"] as? JsonPrimitive)?.booleanOrNull
            val keywordPattern = firstNonBlank(obj, "keyword", "contains")
            val regexPattern = firstNonBlank(obj, "regex", "pattern", "match")
            val pattern = regexPattern ?: keywordPattern ?: return@mapIndexedNotNull null
            val isRegex = isRegexField ?: (regexPattern != null)
            if (label.length > MAX_LABEL_LEN || !isValidPattern(pattern, isRegex)) return@mapIndexedNotNull null
            val tagColor = cleanVisibleColor(firstNonBlank(obj, "colorHex", "tagColor", "color", "hex", "bgColor"))
            val borderColor = cleanVisibleColor(firstNonBlank(obj, "borderColorHex", "borderColor"))
            val textColor = cleanVisibleColor(firstNonBlank(obj, "textColorHex", "textColor"))
            val imageUrlRaw = firstNonBlank(obj, "imageURL", "imageUrl", "image", "iconURL", "iconUrl", "icon").orEmpty()
            val imageUrl = if (isSafeImageUrl(imageUrlRaw)) imageUrlRaw else ""
            val groupId = firstNonBlank(obj, "groupId", "group").orEmpty()
            val id = firstNonBlank(obj, "id") ?: "r_${idx}_${label.lowercase().hashCode()}"
            val enabled = (obj["isEnabled"] as? JsonPrimitive)?.booleanOrNull
                ?: (obj["enabled"] as? JsonPrimitive)?.booleanOrNull
                ?: true
            StreamBadgeRule(
                id = id,
                label = label,
                regex = pattern,
                colorHex = tagColor,
                isRegex = isRegex,
                enabled = enabled,
                imageUrl = imageUrl,
                borderColorHex = borderColor,
                textColorHex = textColor,
                groupId = groupId,
            )
        }.distinctBy { it.label.lowercase() }.take(MAX_RULES)
    }

    fun mergeRules(inlineRules: List<StreamBadgeRule>, remoteRules: List<StreamBadgeRule>): List<StreamBadgeRule> {
        if (inlineRules.isEmpty()) return remoteRules.filter { it.enabled }.take(MAX_RULES)
        if (remoteRules.isEmpty()) return inlineRules.filter { it.enabled }.take(MAX_RULES)
        return (inlineRules + remoteRules)
            .filter { it.enabled }
            .distinctBy { it.label.lowercase() }
            .take(MAX_RULES)
    }

    fun matchRules(haystack: String, rules: List<StreamBadgeRule>, maxMatches: Int = 12): List<StreamBadgeRule> {
        if (haystack.isBlank() || rules.isEmpty()) return emptyList()
        // Flatten newlines so lookahead patterns like `^(?=.*2160p)(?!.*1080p)` work on multi-line Stremio stream descriptions.
        val normalized = haystack.replace('\r', ' ').replace('\n', ' ')
        val out = ArrayList<StreamBadgeRule>(maxMatches.coerceAtLeast(1))
        for (rule in rules) {
            if (!rule.enabled) continue
            val matched = if (rule.isRegex) {
                val compiled = getCompiledRegex(rule.regex)
                if (compiled != null) {
                    runCatching { compiled.containsMatchIn(normalized) }.getOrDefault(false)
                } else {
                    false
                }
            } else {
                normalized.contains(rule.regex, ignoreCase = true)
            }
            if (matched) {
                out.add(rule)
                if (out.size >= maxMatches) break
            }
        }
        return out
    }

    fun matchLabels(haystack: String, rules: List<StreamBadgeRule>, maxMatches: Int = 12): List<String> =
        matchRules(haystack, rules, maxMatches).map { it.label }

    suspend fun fetchRawJson(url: String): String? = fetchRulesWithDiagnostics(url).rawJson

    suspend fun fetchRulesWithDiagnostics(url: String): FetchBadgeRulesResult = withContext(Dispatchers.IO) {
        var currentUrl = url.trim()
        if (!isSafeRuleUrl(currentUrl)) {
            return@withContext FetchBadgeRulesResult(
                rules = emptyList(),
                rawJson = null,
                errorMessage = "URL must start with https://",
            )
        }
        var lastError: String? = null
        repeat(MAX_REDIRECTS + 1) {
            val res = runCatching {
                val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 8_000
                    readTimeout = 8_000
                    instanceFollowRedirects = false
                    setRequestProperty("Accept", "application/json, text/plain;q=0.8")
                    setRequestProperty("User-Agent", "MYTHOS/1.8.52")
                }
                try {
                    val code = conn.responseCode
                    if (code in listOf(301, 302, 303, 307, 308)) {
                        val next = conn.getHeaderField("Location")?.trim().orEmpty()
                        val resolved = if (next.startsWith("http", ignoreCase = true)) next else URL(URL(currentUrl), next).toString()
                        if (!isSafeRuleUrl(resolved)) {
                            return@runCatching Triple(null, null, "Blocked non-HTTPS redirect")
                        }
                        return@runCatching Triple(null, resolved, null)
                    }
                    if (code !in 200..299) {
                        return@runCatching Triple(null, null, "Server returned HTTP $code")
                    }
                    val body = conn.inputStream.bufferedReader().use { reader ->
                        val buf = StringBuilder()
                        val chunk = CharArray(4096)
                        var read: Int
                        while (reader.read(chunk).also { read = it } != -1) {
                            buf.append(chunk, 0, read)
                            if (buf.length > MAX_BYTES) {
                                return@runCatching Triple(null, null, "Rules file exceeds 512 KB limit")
                            }
                        }
                        buf.toString()
                    }
                    Triple(body, null, null)
                } finally {
                    conn.disconnect()
                }
            }.getOrElse { err ->
                return@withContext FetchBadgeRulesResult(
                    rules = emptyList(),
                    rawJson = null,
                    errorMessage = err.message ?: "Network error",
                )
            }
            val (body, redirectTo, errMsg) = res
            if (redirectTo != null) {
                currentUrl = redirectTo
                return@repeat
            }
            if (errMsg != null) {
                lastError = errMsg
                return@withContext FetchBadgeRulesResult(emptyList(), null, lastError)
            }
            val raw = body.orEmpty()
            val parsed = parseRules(raw)
            if (parsed.isEmpty()) {
                return@withContext FetchBadgeRulesResult(
                    rules = emptyList(),
                    rawJson = raw,
                    errorMessage = "JSON loaded, but no valid badge rules were found.",
                )
            }
            return@withContext FetchBadgeRulesResult(rules = parsed, rawJson = raw, errorMessage = null)
        }
        FetchBadgeRulesResult(emptyList(), null, lastError ?: "Too many redirects")
    }

    private fun firstNonBlank(obj: JsonObject, vararg keys: String): String? {
        for (key in keys) {
            val v = (obj[key] as? JsonPrimitive)?.contentOrNull?.trim()
            if (!v.isNullOrEmpty()) return v
        }
        return null
    }
}
