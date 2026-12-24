package app.mythos.data

import android.content.Context
import app.mythos.core.model.NuvioExtendedSettings
import app.mythos.core.sources.remote.CustomStreamBadgeRules
import app.mythos.core.sources.remote.ParsedBadgePack
import app.mythos.core.sources.remote.StreamBadgeGroup
import app.mythos.core.sources.remote.StreamBadgeRule
import java.util.concurrent.ConcurrentHashMap

data class CachedBadgePackEntry(
    val url: String,
    val json: String,
    val timestampMs: Long,
    val pack: ParsedBadgePack,
    val compiledPack: CustomStreamBadgeRules.CompiledBadgePack = CustomStreamBadgeRules.precompileRules(pack.rules),
)

/**
 * Shared multi-pack cache (`mythos_badge_rules`) supporting up to 3 independent Nuvio HTTPS badge packs
 * with backward compatibility for the legacy single-URL keys (`url`, `json`, `ts`), in-memory parsed
 * pack caching, and precompiled regex bundles so large community packs (~200 KB) render on frame #0
 * with zero Main-thread jank.
 */
object BadgePackCache {
    private const val PREFS_NAME = "mythos_badge_rules"
    private const val STALE_MS = 6L * 3_600_000L

    private val parsedMemCache = ConcurrentHashMap<String, CachedBadgePackEntry>()

    /**
     * Zero-I/O RAM lookup for already-parsed badge pack rules so Screens can display badges
     * on frame #0 without waiting for a coroutine hop or SharedPreferences read.
     */
    fun peekMemoryCachedRules(rawUrls: List<String>): List<StreamBadgeRule> {
        if (rawUrls.isEmpty()) return emptyList()
        val out = ArrayList<StreamBadgeRule>()
        for (rawUrl in rawUrls) {
            val url = CustomStreamBadgeRules.normalizePackUrl(rawUrl)
            if (!CustomStreamBadgeRules.isSafeRuleUrl(url)) continue
            val key = CustomStreamBadgeRules.packCacheKey(url)
            parsedMemCache[key]?.takeIf { it.url == url }?.let { out.addAll(it.pack.rules) }
        }
        return out
    }

    /**
     * Pre-loads and pre-compiles all configured badge packs off the Main thread (e.g. at app launch).
     */
    fun warmAllCached(context: Context, ext: NuvioExtendedSettings) {
        val urls = CustomStreamBadgeRules.effectivePackUrls(ext.streamBadgeRuleUrl, ext.streamBadgeRuleUrls)
        for (url in urls) {
            loadCachedPack(context, url)
        }
    }

    fun loadCachedPack(context: Context, rawUrl: String): CachedBadgePackEntry? {
        val url = CustomStreamBadgeRules.normalizePackUrl(rawUrl)
        if (!CustomStreamBadgeRules.isSafeRuleUrl(url)) return null
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val key = CustomStreamBadgeRules.packCacheKey(url)
        val storedTs = if (prefs.contains("ts_$key")) {
            prefs.getLong("ts_$key", 0L)
        } else {
            prefs.getLong("ts", 0L)
        }
        val storedJson = prefs.getString("json_$key", null)
            ?: if (prefs.getString("url", null)?.let { CustomStreamBadgeRules.normalizePackUrl(it) } == url) {
                prefs.getString("json", null)
            } else null
        if (storedJson.isNullOrBlank()) {
            parsedMemCache.remove(key)
            return null
        }
        parsedMemCache[key]?.let { cached ->
            if (cached.url == url && cached.timestampMs == storedTs && cached.json.length == storedJson.length) {
                return cached
            }
        }
        val parsed = CustomStreamBadgeRules.parsePack(storedJson)
        val entry = CachedBadgePackEntry(
            url = url,
            json = storedJson,
            timestampMs = storedTs,
            pack = parsed,
            compiledPack = CustomStreamBadgeRules.precompileRules(parsed.rules),
        )
        parsedMemCache[key] = entry
        return entry
    }

    fun isStale(entry: CachedBadgePackEntry?, nowMs: Long = System.currentTimeMillis()): Boolean =
        entry == null || (nowMs - entry.timestampMs) > STALE_MS

    fun savePack(context: Context, rawUrl: String, rawJson: String, nowMs: Long = System.currentTimeMillis()) {
        val url = CustomStreamBadgeRules.normalizePackUrl(rawUrl)
        if (!CustomStreamBadgeRules.isSafeRuleUrl(url) || rawJson.isBlank()) return
        val key = CustomStreamBadgeRules.packCacheKey(url)
        val parsed = CustomStreamBadgeRules.parsePack(rawJson)
        val entry = CachedBadgePackEntry(
            url = url,
            json = rawJson,
            timestampMs = nowMs,
            pack = parsed,
            compiledPack = CustomStreamBadgeRules.precompileRules(parsed.rules),
        )
        parsedMemCache[key] = entry
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString("url_$key", url)
            .putString("json_$key", rawJson)
            .putLong("ts_$key", nowMs)
            // Keep legacy single-pack mirror updated for downgrade safety.
            .putString("url", url)
            .putString("json", rawJson)
            .putLong("ts", nowMs)
            .apply()
    }

    fun removePack(context: Context, rawUrl: String) {
        val url = CustomStreamBadgeRules.normalizePackUrl(rawUrl)
        val key = CustomStreamBadgeRules.packCacheKey(url)
        parsedMemCache.remove(key)
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val editor = prefs.edit()
            .remove("url_$key")
            .remove("json_$key")
            .remove("ts_$key")
        if (prefs.getString("url", null)?.let { CustomStreamBadgeRules.normalizePackUrl(it) } == url) {
            editor.remove("url").remove("json").remove("ts")
        }
        editor.apply()
    }

    fun loadAllCached(
        context: Context,
        ext: NuvioExtendedSettings,
    ): List<CachedBadgePackEntry> {
        val urls = CustomStreamBadgeRules.effectivePackUrls(ext.streamBadgeRuleUrl, ext.streamBadgeRuleUrls)
        return urls.mapNotNull { loadCachedPack(context, it) }
    }

    fun mergedRules(
        context: Context,
        ext: NuvioExtendedSettings,
    ): Pair<List<StreamBadgeGroup>, List<StreamBadgeRule>> {
        val inline = CustomStreamBadgeRules.decodeUserRules(ext.customBadgeRulesJson)
        val packs = loadAllCached(context, ext)
        val groups = CustomStreamBadgeRules.mergeGroups(*packs.map { it.pack.groups }.toTypedArray())
        val remoteRules = packs.flatMap { it.pack.rules }
        val disabledSet = ext.streamBadgeDisabledRemoteIds.toSet()
        val merged = CustomStreamBadgeRules.mergeRules(inline, remoteRules, disabledSet)
        return groups to merged
    }
}
