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
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

@Serializable
data class StreamBadgeGroup(
    val id: String,
    val name: String,
    val colorHex: String = "",
    val borderColorHex: String = "",
    val isExpanded: Boolean = true,
)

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
    val tagStyle: String = "",
    val caseSensitive: Boolean = false,
)

data class ParsedBadgePack(
    val groups: List<StreamBadgeGroup> = emptyList(),
    val rules: List<StreamBadgeRule> = emptyList(),
)

data class FetchBadgeRulesResult(
    val rules: List<StreamBadgeRule>,
    val rawJson: String?,
    val errorMessage: String? = null,
    val groups: List<StreamBadgeGroup> = emptyList(),
    val resolvedUrl: String? = null,
)

/**
 * Full Nuvio-parity loader, codec, and matcher for user-defined custom stream badge packs.
 *
 * Supports:
 * - Inline MYTHOS rules created in Settings (`label`, `keyword`/`regex`, `colorHex`, `tagStyle`, `groupId`, `imageUrl`)
 * - Up to 3 remote HTTPS JSON packs (with GitHub `blob/` -> `raw.githubusercontent.com` normalization)
 * - Official Nuvio / Xperience / Fusion badge packs:
 *   `{"groups":[{"id","name","color","borderColor","isExpanded"}], "filters":[{"type":"filter","id","groupId","name","pattern","imageURL","isEnabled","tagColor","tagStyle","borderColor","textColor"}]}`
 * - Standard JSON arrays or `{"rules":[...]}` / `{"badges":[...]}` / `{"items":[...]}`
 * - Per-group exclusivity (first match wins per `groupId`), `imageURL` deduplication, exact `#AARRGGBB` alpha parsing,
 *   multi-field matching (individual field OR joined whitespace-collapsed string), and ReDoS / StackOverflow guards.
 *
 * MYTHOS adds ZERO automatic/built-in stream badges — only user rules match and render.
 */
object CustomStreamBadgeRules {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true; encodeDefaults = true }
    private const val MAX_BYTES = 2 * 1024 * 1024 // 2 MB — accommodates full community Nuvio packs.
    private const val MAX_RULES = 600
    private const val MAX_GROUPS = 64
    private const val MAX_REGEX_LEN = 20_000 // Real Nuvio packs (cyrusir, BetterFormatter, skoruppa) ship 500 B–15 KB patterns.
    private const val MAX_LABEL_LEN = 64
    private const val MAX_REDIRECTS = 3
    private const val MAX_REGEX_CACHE = 512
    private const val MAX_HAYSTACK_MATCH_LEN = 8_192
    private const val REGEX_MATCH_DEADLINE_NS = 50_000_000L // 50 ms guard against runaway backtracking.
    const val MAX_PACK_URLS = 3

    private class RegexTimeoutException : RuntimeException()

    /**
     * CharSequence wrapper that aborts catastrophic `java.util.regex` backtracking after [deadlineNs].
     */
    private class DeadlineCharSequence(
        private val delegate: CharSequence,
        private val deadlineNs: Long,
    ) : CharSequence {
        private var steps = 0

        override val length: Int
            get() = delegate.length

        override fun get(index: Int): Char {
            if ((++steps and 0x3FFF) == 0 && System.nanoTime() > deadlineNs) {
                throw RegexTimeoutException()
            }
            return delegate[index]
        }

        override fun subSequence(startIndex: Int, endIndex: Int): CharSequence =
            DeadlineCharSequence(delegate.subSequence(startIndex, endIndex), deadlineNs)

        override fun toString(): String = delegate.toString()
    }

    private val whitespaceCollapse = Regex("""\s+""")
    private val regexMetaHint = Regex("""[|\\^\[\]{}]|\\[bBdDsSwW]|\(\?[imsxU=!-]|\.[*+]|\$\b|\w\$$""")
    private val leadingInlineFlagRegex = Regex("""^\(\?([imsxU]+)(?:-([imsxU]+))?\)""")
    private val leadingDisableFlagRegex = Regex("""^\(\?-([imsxU]+)\)""")
    // Rejects catastrophic nested quantifiers like (.+)+, (.*)*, (a+)+, (a|aa)+ while preserving valid lookaheads.
    private val catastrophicBacktrackRegex = Regex("""\((?!\?[=!<:])[^()]*[+*][^()]*\)\s*(?:[+*]|\{\d+,)""")
    private val githubBlobRegex = Regex("""^https://github\.com/([^/\s]+)/([^/\s]+)/blob/([^/\s]+)/(.+)$""", RegexOption.IGNORE_CASE)

    internal class CompiledRule(
        val regex: Regex,
        val needsPerFieldCheck: Boolean,
    )

    class CompiledBadgeEntry internal constructor(
        val rule: StreamBadgeRule,
        internal val compiled: CompiledRule?,
        internal val groupKey: String,
        internal val dedupKey: String,
        internal val needsDeadline: Boolean,
    )

    class CompiledBadgePack internal constructor(
        internal val packId: Long,
        val rules: List<StreamBadgeRule>,
        internal val entries: List<CompiledBadgeEntry>,
    )

    private const val MAX_MATCH_CACHE = 2_048

    private val nextPackId = AtomicLong(1L)
    private val compiledRegexCache = ConcurrentHashMap<String, CompiledRule>(256)
    private val matchResultCache = ConcurrentHashMap<String, List<StreamBadgeRule>>(256)
    private val compiledPackCache = java.util.WeakHashMap<List<StreamBadgeRule>, CompiledBadgePack>()

    val PRESET_COLORS = listOf(
        "#E50914" to "Red",
        "#3B82F6" to "Blue",
        "#22C55E" to "Green",
        "#F59E0B" to "Amber",
        "#A855F7" to "Purple",
        "#06B6D4" to "Cyan",
        "#EC4899" to "Pink",
        "#10B981" to "Emerald",
        "#EAB308" to "Gold",
        "#64748B" to "Slate",
    )

    val TAG_STYLES = listOf(
        "bordered" to "Bordered",
        "filled" to "Filled",
        "filled and bordered" to "Fill + Border",
        "none" to "Minimal",
    )

    /**
     * Converts GitHub web blob URLs into raw JSON URLs automatically (common Nuvio wiki pitfall).
     */
    fun normalizePackUrl(rawUrl: String): String {
        val clean = rawUrl.trim()
        val match = githubBlobRegex.matchEntire(clean) ?: return clean
        val (owner, repo, ref, path) = match.destructured
        return "https://raw.githubusercontent.com/$owner/$repo/$ref/$path"
    }

    /**
     * Returns up to [MAX_PACK_URLS] deduplicated safe HTTPS pack URLs combining the legacy single-URL slot
     * and the multi-pack list.
     */
    fun effectivePackUrls(legacyPrimary: String, packUrls: List<String>): List<String> {
        val combined = buildList {
            if (legacyPrimary.isNotBlank()) add(normalizePackUrl(legacyPrimary))
            packUrls.forEach { if (it.isNotBlank()) add(normalizePackUrl(it)) }
        }
        return combined
            .filter { isSafeRuleUrl(it) }
            .distinctBy { it.lowercase() }
            .take(MAX_PACK_URLS)
    }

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

    fun isValidPattern(pattern: String, isRegex: Boolean, caseSensitive: Boolean = false): Boolean {
        val clean = pattern.trim()
        if (clean.isEmpty() || clean.length > MAX_REGEX_LEN) return false
        return if (isRegex) {
            getCompiledRegex(clean, caseSensitive) != null
        } else {
            true
        }
    }

    /** Heuristic helper to warn users when they paste regex syntax while in Keyword mode. */
    fun looksLikeRegex(pattern: String): Boolean {
        val clean = pattern.trim()
        if (clean.isEmpty()) return false
        return regexMetaHint.containsMatchIn(clean)
    }

    /**
     * Normalizes Nuvio `tagStyle` strings into one of: `"filled"`, `"bordered"`, `"filled and bordered"`, `"none"`.
     */
    fun normalizeTagStyle(raw: String?): String {
        val clean = raw?.trim()?.lowercase()?.replace(whitespaceCollapse, " ").orEmpty()
        return when {
            clean.isEmpty() -> ""
            clean.contains("fill") && clean.contains("border") -> "filled and bordered"
            clean.contains("fill") && clean.contains("outline") -> "filled and bordered"
            clean == "filled" || clean == "solid" -> "filled"
            clean == "bordered" || clean == "outlined" || clean == "outline" -> "bordered"
            clean == "none" || clean == "minimal" || clean == "text" -> "none"
            else -> ""
        }
    }

    /**
     * True if [pattern] appears to contain catastrophic nested quantifiers likely to cause ReDoS.
     */
    fun hasNestedQuantifierRisk(pattern: String): Boolean =
        catastrophicBacktrackRegex.containsMatchIn(pattern)

    private fun getCompiledRule(pattern: String, caseSensitive: Boolean): CompiledRule? {
        if (pattern.length > MAX_REGEX_LEN) return null
        val cacheKey = "${if (caseSensitive) "CS" else "CI"}:$pattern"
        compiledRegexCache[cacheKey]?.let { return it }
        if (hasNestedQuantifierRisk(pattern)) return null
        val explicitDisableIgnoreCase = leadingDisableFlagRegex.find(pattern)?.groupValues?.get(1)?.contains('i') == true ||
            leadingInlineFlagRegex.find(pattern)?.groupValues?.get(2)?.contains('i') == true
        val explicitEnableIgnoreCase = leadingInlineFlagRegex.find(pattern)?.groupValues?.get(1)?.contains('i') == true
        val useIgnoreCase = when {
            explicitDisableIgnoreCase -> false
            explicitEnableIgnoreCase -> true
            else -> !caseSensitive
        }
        val options = if (useIgnoreCase) setOf(RegexOption.IGNORE_CASE) else emptySet()
        val compiled = try {
            Regex(pattern, options)
        } catch (_: Throwable) {
            null
        } ?: return null
        val needsPerField = pattern.contains('^') ||
            pattern.contains('$') ||
            pattern.contains("(?!") ||
            pattern.contains("(?<!")
        val entry = CompiledRule(regex = compiled, needsPerFieldCheck = needsPerField)
        if (compiledRegexCache.size >= MAX_REGEX_CACHE) {
            compiledRegexCache.clear()
            matchResultCache.clear()
        }
        compiledRegexCache[cacheKey] = entry
        return entry
    }

    private fun getCompiledRegex(pattern: String, caseSensitive: Boolean): Regex? =
        getCompiledRule(pattern, caseSensitive)?.regex

    /**
     * Returns "" if color is blank, invalid hex, or fully transparent in Android ARGB format
     * (e.g. Xperience "#00000000", "#00FFFFFF", or "#0000").
     * Preserves exact `#AARRGGBB` alpha digits and expands `#RGB` / `#ARGB`.
     */
    fun cleanVisibleColor(raw: String?): String {
        val clean = raw?.trim().orEmpty()
        if (clean.isEmpty()) return ""
        val hex = clean.removePrefix("#")
        if (!hex.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }) return ""
        return when (hex.length) {
            8 -> if (hex.startsWith("00")) "" else "#${hex.uppercase()}"
            6 -> "#${hex.uppercase()}"
            4 -> {
                if (hex[0] == '0') ""
                else {
                    val expanded = buildString(8) {
                        for (c in hex) { append(c); append(c) }
                    }
                    "#${expanded.uppercase()}"
                }
            }
            3 -> {
                val expanded = buildString(6) {
                    for (c in hex) { append(c); append(c) }
                }
                "#${expanded.uppercase()}"
            }
            else -> ""
        }
    }

    /**
     * Pure Kotlin ARGB parser returning `(argbLong, hasExplicitAlpha)` or null if invalid/transparent.
     */
    fun parseArgb(raw: String?): Pair<Long, Boolean>? {
        val clean = cleanVisibleColor(raw)
        if (clean.isEmpty()) return null
        val hex = clean.removePrefix("#")
        return when (hex.length) {
            8 -> hex.toLongOrNull(16)?.let { it to true }
            6 -> hex.toLongOrNull(16)?.let { (0xFF000000L or it) to false }
            else -> null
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
                if (label.isEmpty() || !isValidPattern(pattern, r.isRegex, r.caseSensitive)) null
                else r.copy(
                    label = label,
                    regex = pattern,
                    tagStyle = normalizeTagStyle(r.tagStyle),
                    colorHex = cleanVisibleColor(r.colorHex),
                    borderColorHex = cleanVisibleColor(r.borderColorHex),
                    textColorHex = cleanVisibleColor(r.textColorHex),
                    imageUrl = r.imageUrl.trim().takeIf { isSafeImageUrl(it) }.orEmpty(),
                    groupId = r.groupId.trim(),
                )
            }
            .distinctBy { ruleDedupKey(it) }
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
                    if (rule.tagStyle.isNotBlank()) put("tagStyle", rule.tagStyle)
                    if (rule.caseSensitive) put("caseSensitive", true)
                }
            }
        }.toString()
    }

    /**
     * Zero-reflection JSON decoder supporting inline MYTHOS rules, standard arrays/objects,
     * and Nuvio/Xperience/Fusion badge packs without relying on generated `$$serializer` classes.
     */
    fun decodeUserRules(rawJson: String): List<StreamBadgeRule> = parseRules(rawJson)

    fun parseRules(rawJson: String): List<StreamBadgeRule> = parsePack(rawJson).rules

    fun parsePack(rawJson: String): ParsedBadgePack {
        if (rawJson.isBlank() || rawJson.length > MAX_BYTES) return ParsedBadgePack()
        val element = runCatching { json.parseToJsonElement(rawJson) }.getOrNull() ?: return ParsedBadgePack()

        val groups = if (element is JsonObject) {
            (element["groups"] as? JsonArray)?.mapIndexedNotNull { idx, entry ->
                val obj = entry as? JsonObject ?: return@mapIndexedNotNull null
                val id = firstNonBlank(obj, "id", "groupId") ?: return@mapIndexedNotNull null
                val name = firstNonBlank(obj, "name", "title", "label") ?: id
                val color = cleanVisibleColor(firstNonBlank(obj, "color", "colorHex", "tagColor"))
                val border = cleanVisibleColor(firstNonBlank(obj, "borderColor", "borderColorHex"))
                val expanded = (obj["isExpanded"] as? JsonPrimitive)?.booleanOrNull ?: true
                StreamBadgeGroup(
                    id = id.take(64),
                    name = name.take(64),
                    colorHex = color,
                    borderColorHex = border,
                    isExpanded = expanded,
                )
            }?.distinctBy { it.id.lowercase() }?.take(MAX_GROUPS).orEmpty()
        } else {
            emptyList()
        }

        val array: JsonArray = when (element) {
            is JsonArray -> element
            is JsonObject -> (element["filters"] as? JsonArray)
                ?: (element["rules"] as? JsonArray)
                ?: (element["badges"] as? JsonArray)
                ?: (element["items"] as? JsonArray)
                ?: return ParsedBadgePack(groups = groups, rules = emptyList())
            else -> return ParsedBadgePack()
        }
        val rules = array.mapIndexedNotNull { idx, entry ->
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
            val caseSensitive = (obj["caseSensitive"] as? JsonPrimitive)?.booleanOrNull ?: false
            if (label.length > MAX_LABEL_LEN || !isValidPattern(pattern, isRegex, caseSensitive)) return@mapIndexedNotNull null
            val tagColor = cleanVisibleColor(firstNonBlank(obj, "colorHex", "tagColor", "color", "hex", "bgColor"))
            val borderColor = cleanVisibleColor(firstNonBlank(obj, "borderColorHex", "borderColor"))
            val textColor = cleanVisibleColor(firstNonBlank(obj, "textColorHex", "textColor"))
            val tagStyle = normalizeTagStyle(firstNonBlank(obj, "tagStyle", "style"))
            val imageUrlRaw = firstNonBlank(obj, "imageURL", "imageUrl", "image", "iconURL", "iconUrl", "icon").orEmpty()
            val imageUrl = if (isSafeImageUrl(imageUrlRaw)) imageUrlRaw else ""
            val groupId = firstNonBlank(obj, "groupId", "group").orEmpty()
            val id = firstNonBlank(obj, "id") ?: "r_${idx}_${groupId.lowercase().hashCode()}_${label.lowercase().hashCode()}"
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
                tagStyle = tagStyle,
                caseSensitive = caseSensitive,
            )
        // Deduplicate by exact Nuvio dedupeKey `(imageURL ?: name).lowercase()` so two rules with the
        // same label but distinct artwork/patterns are both preserved in the parsed pack.
        }.distinctBy { r ->
            val img = r.imageUrl.trim().lowercase()
            if (img.isNotEmpty()) "img:$img" else "${r.groupId.trim().lowercase()}|${r.label.trim().lowercase()}"
        }.take(MAX_RULES)
        return ParsedBadgePack(groups = groups, rules = rules)
    }

    private fun ruleDedupKey(rule: StreamBadgeRule): String {
        val groupKey = rule.groupId.trim().lowercase()
        val labelKey = rule.label.trim().lowercase()
        return if (groupKey.isEmpty()) labelKey else "$groupKey|$labelKey"
    }

    /**
     * Merges inline user rules (highest priority) ahead of remote pack rules while respecting
     * disabled remote rule IDs.
     */
    fun mergeRules(
        inlineRules: List<StreamBadgeRule>,
        remoteRules: List<StreamBadgeRule>,
        disabledRemoteIds: Set<String> = emptySet(),
    ): List<StreamBadgeRule> {
        val activeInline = inlineRules.filter { it.enabled }
        val activeRemote = remoteRules.filter { it.enabled && it.id !in disabledRemoteIds }
        if (activeInline.isEmpty()) return activeRemote.take(MAX_RULES)
        if (activeRemote.isEmpty()) return activeInline.take(MAX_RULES)
        return (activeInline + activeRemote)
            .distinctBy { ruleDedupKey(it) }
            .take(MAX_RULES)
    }

    /**
     * Merges groups from multiple badge packs preserving priority order.
     */
    fun mergeGroups(vararg groupLists: List<StreamBadgeGroup>): List<StreamBadgeGroup> {
        val out = LinkedHashMap<String, StreamBadgeGroup>()
        for (list in groupLists) {
            for (g in list) {
                val key = g.id.lowercase()
                if (key !in out) out[key] = g
            }
        }
        return out.values.take(MAX_GROUPS)
    }

    /**
     * Convenience matcher for a single combined string.
     */
    fun matchRules(
        haystack: String,
        rules: List<StreamBadgeRule>,
        maxMatches: Int = 12,
        exclusiveGroups: Boolean = false,
        disabledIds: Set<String> = emptySet(),
    ): List<StreamBadgeRule> {
        if (haystack.isBlank() || rules.isEmpty()) return emptyList()
        return matchRulesFields(
            fields = listOf(haystack),
            rules = rules,
            maxMatches = maxMatches,
            exclusiveGroups = exclusiveGroups,
            disabledIds = disabledIds,
        )
    }

    /**
     * Precompiles rules, regexes, group keys, and deduplication keys once so matching dozens of
     * stream cards avoids hashing full rule lists or repeating regex cache lookups per card.
     */
    fun precompileRules(rules: List<StreamBadgeRule>): CompiledBadgePack {
        if (rules.isEmpty()) {
            return CompiledBadgePack(packId = 0L, rules = emptyList(), entries = emptyList())
        }
        synchronized(compiledPackCache) {
            compiledPackCache[rules]?.let { cached ->
                if (cached.rules === rules) return cached
            }
        }
        val entries = ArrayList<CompiledBadgeEntry>(rules.size)
        for (rule in rules) {
            if (!rule.enabled) continue
            val compiled = if (rule.isRegex) getCompiledRule(rule.regex, rule.caseSensitive) ?: continue else null
            val groupKey = rule.groupId.trim().lowercase()
            val imageKey = rule.imageUrl.trim().lowercase()
            val dedupKey = if (imageKey.isNotEmpty()) "img:$imageKey" else "lbl:${rule.label.trim().lowercase()}"
            val needsDeadline = rule.isRegex && (
                rule.regex.length >= 64 ||
                    rule.regex.contains(".*") ||
                    rule.regex.contains(".+")
                )
            entries.add(
                CompiledBadgeEntry(
                    rule = rule,
                    compiled = compiled,
                    groupKey = groupKey,
                    dedupKey = dedupKey,
                    needsDeadline = needsDeadline,
                ),
            )
        }
        val pack = CompiledBadgePack(
            packId = nextPackId.getAndIncrement(),
            rules = rules,
            entries = entries,
        )
        synchronized(compiledPackCache) {
            if (compiledPackCache.size >= 32) compiledPackCache.clear()
            compiledPackCache[rules] = pack
        }
        return pack
    }

    /**
     * Fast-path multi-field matcher over a [CompiledBadgePack] using O(1) pack ID cache keys
     * instead of hashing every rule and regex string per stream card.
     */
    fun matchCompiledFields(
        fields: List<String>,
        pack: CompiledBadgePack,
        maxMatches: Int = 12,
        exclusiveGroups: Boolean = true,
        disabledIds: Set<String> = emptySet(),
    ): List<StreamBadgeRule> {
        if (fields.isEmpty() || pack.entries.isEmpty()) return emptyList()
        val limit = maxMatches.coerceIn(1, 32)
        val cleanFields = ArrayList<String>(fields.size)
        val seenFields = HashSet<String>(fields.size)
        for (raw in fields) {
            if (raw.isBlank()) continue
            val collapsed = raw.replace('\r', ' ').replace('\n', ' ').replace(whitespaceCollapse, " ").trim()
            if (collapsed.isEmpty()) continue
            val capped = if (collapsed.length > MAX_HAYSTACK_MATCH_LEN) collapsed.substring(0, MAX_HAYSTACK_MATCH_LEN) else collapsed
            if (seenFields.add(capped)) cleanFields.add(capped)
        }
        if (cleanFields.isEmpty()) return emptyList()
        val joined = if (cleanFields.size == 1) cleanFields[0]
        else cleanFields.joinToString(" ").let {
            if (it.length > MAX_HAYSTACK_MATCH_LEN) it.substring(0, MAX_HAYSTACK_MATCH_LEN) else it
        }
        val resultCacheKey = "${pack.packId}|$limit|$exclusiveGroups|${disabledIds.hashCode()}|$joined"
        matchResultCache[resultCacheKey]?.let { return it }

        val fullCandidates = if (cleanFields.size == 1) {
            listOf(joined)
        } else {
            val list = ArrayList<String>(cleanFields.size + 1)
            for (f in cleanFields) {
                if (f != joined) list.add(f)
            }
            list.add(joined)
            list
        }
        val joinedOnly = listOf(joined)

        val out = ArrayList<StreamBadgeRule>(limit)
        val usedGroups = if (exclusiveGroups) HashSet<String>() else null
        val usedKeys = HashSet<String>()
        val hasDisabled = disabledIds.isNotEmpty()

        for (entry in pack.entries) {
            val rule = entry.rule
            if (hasDisabled && rule.id in disabledIds) continue
            if (usedGroups != null && entry.groupKey.isNotEmpty() && entry.groupKey in usedGroups) continue
            if (entry.dedupKey in usedKeys) continue

            val matched = if (entry.compiled != null) {
                val candidates = if (entry.compiled.needsPerFieldCheck) fullCandidates else joinedOnly
                matchesCompiledRegex(entry.compiled.regex, candidates, entry.needsDeadline)
            } else {
                joined.contains(rule.regex, ignoreCase = !rule.caseSensitive)
            }
            if (matched) {
                out.add(rule)
                if (usedGroups != null && entry.groupKey.isNotEmpty()) usedGroups.add(entry.groupKey)
                usedKeys.add(entry.dedupKey)
                if (out.size >= limit) break
            }
        }
        if (matchResultCache.size >= MAX_MATCH_CACHE) {
            matchResultCache.clear()
        }
        matchResultCache[resultCacheKey] = out
        return out
    }

    /**
     * Full Nuvio-parity multi-field matcher:
     * - Collapses newlines and excessive whitespace in every field
     * - Tests each rule against every individual non-blank field AND the joined string
     * - Caps every candidate string to [MAX_HAYSTACK_MATCH_LEN] chars and guards against StackOverflowError
     * - Optional per-group exclusivity (`groupId`: first matching rule wins!)
     * - Always deduplicates identical `imageUrl` values so the same badge image never appears twice
     */
    fun matchRulesFields(
        fields: List<String>,
        rules: List<StreamBadgeRule>,
        maxMatches: Int = 12,
        exclusiveGroups: Boolean = true,
        disabledIds: Set<String> = emptySet(),
    ): List<StreamBadgeRule> {
        if (fields.isEmpty() || rules.isEmpty()) return emptyList()
        return matchCompiledFields(
            fields = fields,
            pack = precompileRules(rules),
            maxMatches = maxMatches,
            exclusiveGroups = exclusiveGroups,
            disabledIds = disabledIds,
        )
    }

    private fun matchesCompiledRegex(
        compiled: Regex,
        candidates: List<String>,
        needsDeadline: Boolean,
    ): Boolean {
        val deadlineNs = if (needsDeadline) System.nanoTime() + REGEX_MATCH_DEADLINE_NS else 0L
        for (text in candidates) {
            val hit = try {
                val target: CharSequence = if (needsDeadline) DeadlineCharSequence(text, deadlineNs) else text
                compiled.containsMatchIn(target)
            } catch (_: RegexTimeoutException) {
                false
            } catch (_: StackOverflowError) {
                false
            } catch (_: Exception) {
                false
            }
            if (hit) return true
        }
        return false
    }

    fun matchLabels(
        haystack: String,
        rules: List<StreamBadgeRule>,
        maxMatches: Int = 12,
        exclusiveGroups: Boolean = true,
        disabledIds: Set<String> = emptySet(),
    ): List<String> = matchRules(haystack, rules, maxMatches, exclusiveGroups, disabledIds).map { it.label }

    suspend fun fetchRawJson(url: String): String? = fetchRulesWithDiagnostics(url).rawJson

    suspend fun fetchRulesWithDiagnostics(url: String): FetchBadgeRulesResult = withContext(Dispatchers.IO) {
        var currentUrl = normalizePackUrl(url)
        if (!isSafeRuleUrl(currentUrl)) {
            return@withContext FetchBadgeRulesResult(
                rules = emptyList(),
                rawJson = null,
                errorMessage = "URL must start with https://",
            )
        }
        var lastError: String? = null
        repeat(MAX_REDIRECTS + 1) {
            val res = try {
                val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 8_000
                    readTimeout = 8_000
                    instanceFollowRedirects = false
                    setRequestProperty("Accept", "application/json, text/plain;q=0.8")
                    setRequestProperty("User-Agent", "MYTHOS/1.9.3")
                }
                try {
                    val code = conn.responseCode
                    if (code in listOf(301, 302, 303, 307, 308)) {
                        val next = conn.getHeaderField("Location")?.trim().orEmpty()
                        val resolved = if (next.startsWith("http", ignoreCase = true)) next else URL(URL(currentUrl), next).toString()
                        val normalized = normalizePackUrl(resolved)
                        if (!isSafeRuleUrl(normalized)) {
                            Triple(null, null, "Blocked non-HTTPS redirect")
                        } else {
                            Triple(null, normalized, null)
                        }
                    } else if (code !in 200..299) {
                        Triple(null, null, "Server returned HTTP $code")
                    } else {
                        var tooLarge = false
                        val body = conn.inputStream.bufferedReader().use { reader ->
                            val buf = StringBuilder()
                            val chunk = CharArray(4096)
                            var read: Int
                            while (reader.read(chunk).also { read = it } != -1) {
                                buf.append(chunk, 0, read)
                                if (buf.length > MAX_BYTES) {
                                    tooLarge = true
                                    break
                                }
                            }
                            buf.toString()
                        }
                        if (tooLarge) Triple(null, null, "Rules file exceeds 2 MB limit")
                        else Triple(body, null, null)
                    }
                } finally {
                    conn.disconnect()
                }
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (err: Throwable) {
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
            val pack = parsePack(raw)
            if (pack.rules.isEmpty()) {
                return@withContext FetchBadgeRulesResult(
                    rules = emptyList(),
                    rawJson = raw,
                    errorMessage = "JSON loaded, but no valid badge rules were found.",
                )
            }
            return@withContext FetchBadgeRulesResult(
                rules = pack.rules,
                rawJson = raw,
                errorMessage = null,
                groups = pack.groups,
                resolvedUrl = currentUrl,
            )
        }
        FetchBadgeRulesResult(emptyList(), null, lastError ?: "Too many redirects")
    }

    /**
     * Generates a stable cache key for storing each remote badge pack independently in SharedPreferences.
     */
    fun packCacheKey(normalizedUrl: String): String =
        Integer.toHexString(normalizedUrl.trim().lowercase().hashCode())

    private fun firstNonBlank(obj: JsonObject, vararg keys: String): String? {
        for (key in keys) {
            val v = (obj[key] as? JsonPrimitive)?.contentOrNull?.trim()
            if (!v.isNullOrEmpty()) return v
        }
        return null
    }
}
