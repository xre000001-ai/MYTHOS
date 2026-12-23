package app.mythos.core.sources.remote

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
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
)

data class FetchBadgeRulesResult(
    val rules: List<StreamBadgeRule>,
    val rawJson: String?,
    val errorMessage: String? = null,
)

/**
 * Safe loader, codec, and matcher for user-defined custom stream badge rules.
 *
 * MYTHOS adds ZERO automatic/built-in stream badges — only rules created inline by the user
 * or imported from an HTTPS JSON URL are matched and rendered on stream cards & player HUD.
 */
object CustomStreamBadgeRules {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true; encodeDefaults = true }
    private const val MAX_BYTES = 128 * 1024
    private const val MAX_RULES = 48
    private const val MAX_REGEX_LEN = 120
    private const val MAX_LABEL_LEN = 24
    private const val MAX_REDIRECTS = 3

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

    fun isValidPattern(pattern: String, isRegex: Boolean): Boolean {
        val clean = pattern.trim()
        if (clean.isEmpty() || clean.length > MAX_REGEX_LEN) return false
        return if (isRegex) {
            runCatching { Regex(clean, RegexOption.IGNORE_CASE) }.isSuccess
        } else {
            true
        }
    }

    fun encodeUserRules(rules: List<StreamBadgeRule>): String {
        val clean = rules
            .filter { it.label.isNotBlank() && isValidPattern(it.regex, it.isRegex) }
            .take(MAX_RULES)
        if (clean.isEmpty()) return ""
        return runCatching {
            json.encodeToString(ListSerializer(StreamBadgeRule.serializer()), clean)
        }.getOrDefault("")
    }

    fun decodeUserRules(rawJson: String): List<StreamBadgeRule> {
        if (rawJson.isBlank()) return emptyList()
        return runCatching {
            json.decodeFromString(ListSerializer(StreamBadgeRule.serializer()), rawJson)
                .filter { it.label.isNotBlank() && it.label.length <= MAX_LABEL_LEN && isValidPattern(it.regex, it.isRegex) }
                .take(MAX_RULES)
        }.getOrElse {
            parseRules(rawJson)
        }
    }

    fun parseRules(rawJson: String): List<StreamBadgeRule> {
        if (rawJson.isBlank() || rawJson.length > MAX_BYTES) return emptyList()
        val element = runCatching { json.parseToJsonElement(rawJson) }.getOrNull() ?: return emptyList()
        val array: JsonArray = when (element) {
            is JsonArray -> element
            is JsonObject -> (element["rules"] as? JsonArray)
                ?: (element["badges"] as? JsonArray)
                ?: (element["items"] as? JsonArray)
                ?: return emptyList()
            else -> return emptyList()
        }
        return array.mapIndexedNotNull { idx, entry ->
            val obj = entry as? JsonObject ?: return@mapIndexedNotNull null
            val label = firstNonBlank(obj, "label", "name", "title", "badge") ?: return@mapIndexedNotNull null
            val isRegexField = (obj["isRegex"] as? JsonPrimitive)?.booleanOrNull
            val keywordPattern = firstNonBlank(obj, "keyword", "contains")
            val regexPattern = firstNonBlank(obj, "regex", "pattern", "match")
            val pattern = regexPattern ?: keywordPattern ?: return@mapIndexedNotNull null
            val isRegex = isRegexField ?: (regexPattern != null)
            if (label.length > MAX_LABEL_LEN || !isValidPattern(pattern, isRegex)) return@mapIndexedNotNull null
            val color = firstNonBlank(obj, "colorHex", "color", "hex", "bgColor").orEmpty()
            val id = firstNonBlank(obj, "id") ?: "r_${idx}_${label.lowercase().hashCode()}"
            val enabled = (obj["enabled"] as? JsonPrimitive)?.booleanOrNull ?: true
            StreamBadgeRule(
                id = id,
                label = label,
                regex = pattern,
                colorHex = color,
                isRegex = isRegex,
                enabled = enabled,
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

    fun matchRules(haystack: String, rules: List<StreamBadgeRule>, maxMatches: Int = 8): List<StreamBadgeRule> {
        if (haystack.isBlank() || rules.isEmpty()) return emptyList()
        val out = ArrayList<StreamBadgeRule>(maxMatches.coerceAtLeast(1))
        for (rule in rules) {
            if (!rule.enabled) continue
            val matched = if (rule.isRegex) {
                runCatching { Regex(rule.regex, RegexOption.IGNORE_CASE).containsMatchIn(haystack) }
                    .getOrDefault(false)
            } else {
                haystack.contains(rule.regex, ignoreCase = true)
            }
            if (matched) {
                out.add(rule)
                if (out.size >= maxMatches) break
            }
        }
        return out
    }

    fun matchLabels(haystack: String, rules: List<StreamBadgeRule>, maxMatches: Int = 8): List<String> =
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
                    connectTimeout = 6_000
                    readTimeout = 6_000
                    instanceFollowRedirects = false
                    setRequestProperty("Accept", "application/json, text/plain;q=0.8")
                    setRequestProperty("User-Agent", "MYTHOS/1.8.51")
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
                                return@runCatching Triple(null, null, "Rules file exceeds 128 KB limit")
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
