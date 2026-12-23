package app.mythos.core.sources.remote

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.net.HttpURLConnection
import java.net.URL

data class StreamBadgeRule(
    val label: String,
    val regex: String,
    val colorHex: String = "",
)

/**
 * Safe HTTPS-only loader & parser for user-provided custom stream badge rules JSON.
 * Supports either a top-level array `[{"label":"Remux","regex":"remux"}]`
 * or an object `{"rules":[...]}`. Caps rule count, label length, and regex length.
 */
object CustomStreamBadgeRules {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private const val MAX_BYTES = 128 * 1024
    private const val MAX_RULES = 32
    private const val MAX_REGEX_LEN = 120
    private const val MAX_LABEL_LEN = 20

    fun isSafeRuleUrl(rawUrl: String): Boolean {
        val clean = rawUrl.trim()
        return clean.startsWith("https://", ignoreCase = true) && clean.length <= 512 && !clean.contains('\n')
    }

    fun parseRules(rawJson: String): List<StreamBadgeRule> {
        if (rawJson.isBlank() || rawJson.length > MAX_BYTES) return emptyList()
        val element = runCatching { json.parseToJsonElement(rawJson) }.getOrNull() ?: return emptyList()
        val array: JsonArray = when (element) {
            is JsonArray -> element
            is JsonObject -> (element["rules"] as? JsonArray) ?: (element["badges"] as? JsonArray) ?: return emptyList()
            else -> return emptyList()
        }
        return array.mapNotNull { entry ->
            val obj = entry as? JsonObject ?: return@mapNotNull null
            val label = (obj["label"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
                .ifBlank { (obj["name"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty() }
            val pattern = (obj["regex"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
                .ifBlank { (obj["pattern"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty() }
            if (label.isEmpty() || pattern.isEmpty()) return@mapNotNull null
            if (label.length > MAX_LABEL_LEN || pattern.length > MAX_REGEX_LEN) return@mapNotNull null
            // Reject invalid regexes early so matching never throws during stream rendering.
            if (runCatching { Regex(pattern, RegexOption.IGNORE_CASE) }.isFailure) return@mapNotNull null
            val color = (obj["color"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
            StreamBadgeRule(label = label, regex = pattern, colorHex = color)
        }.distinctBy { it.label.lowercase() }.take(MAX_RULES)
    }

    fun matchLabels(haystack: String, rules: List<StreamBadgeRule>, maxMatches: Int = 4): List<String> {
        if (haystack.isBlank() || rules.isEmpty()) return emptyList()
        val out = ArrayList<String>(maxMatches.coerceAtLeast(1))
        for (rule in rules) {
            val matched = runCatching {
                Regex(rule.regex, RegexOption.IGNORE_CASE).containsMatchIn(haystack)
            }.getOrDefault(false)
            if (matched) {
                out.add(rule.label)
                if (out.size >= maxMatches) break
            }
        }
        return out
    }

    suspend fun fetchRawJson(url: String): String? = withContext(Dispatchers.IO) {
        if (!isSafeRuleUrl(url)) return@withContext null
        runCatching {
            val conn = (URL(url.trim()).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 4_000
                readTimeout = 4_000
                instanceFollowRedirects = false
                setRequestProperty("Accept", "application/json")
            }
            try {
                if (conn.responseCode !in 200..299) return@runCatching null
                conn.inputStream.bufferedReader().use { reader ->
                    val buf = StringBuilder()
                    val chunk = CharArray(4096)
                    var read: Int
                    while (reader.read(chunk).also { read = it } != -1) {
                        buf.append(chunk, 0, read)
                        if (buf.length > MAX_BYTES) return@runCatching null
                    }
                    buf.toString()
                }
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }
}
