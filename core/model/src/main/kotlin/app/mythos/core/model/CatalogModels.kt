package app.mythos.core.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class CatalogRef(
    val key: String,
    val addonId: String,
    val addonName: String,
    val catalogId: String,
    val type: String,
    val originalName: String,
    val requiresExtra: Boolean = false,
    val supportsSearch: Boolean = false,
)

@Serializable
data class CatalogOrganizationConfig(
    val orderedKeys: List<String> = emptyList(),
    val hiddenKeys: Set<String> = emptySet(),
    val customNames: Map<String, String> = emptyMap(),
    val showTopTenRail: Boolean = true,
    val heroBackdropsOnly: Boolean = false,
    val maxItemsPerRail: Int = 0, // 0 = All, otherwise 10 / 15 / 20
)

/**
 * Pure, deterministic rules for organizing, reordering, hiding, and renaming
 * addon catalogs across Home and Discover.
 */
object CatalogOrganizer {

    private val codec = Json {
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = false
    }

    fun keyOf(addonId: String, type: String, catalogId: String): String =
        "${addonId.trim()}::${type.trim().lowercase()}::${catalogId.trim()}"

    fun isHttpUrl(raw: String?): Boolean {
        val clean = raw?.trim().orEmpty()
        return clean.startsWith("http://", ignoreCase = true) ||
            clean.startsWith("https://", ignoreCase = true)
    }

    fun sortAndFilter(
        refs: List<CatalogRef>,
        config: CatalogOrganizationConfig,
        includeHidden: Boolean = false,
    ): List<CatalogRef> {
        if (refs.isEmpty()) return emptyList()
        val deduped = refs.distinctBy { it.key }
        val orderRank = HashMap<String, Int>(config.orderedKeys.size)
        config.orderedKeys.forEachIndexed { idx, key ->
            orderRank.putIfAbsent(key, idx)
        }
        val filtered = if (includeHidden) deduped else deduped.filter { it.key !in config.hiddenKeys }
        val withIndex = filtered.withIndex().toList()
        return withIndex
            .sortedWith(
                compareBy<IndexedValue<CatalogRef>> { iv -> orderRank[iv.value.key] ?: Int.MAX_VALUE }
                    .thenBy { it.index },
            )
            .map { it.value }
    }

    fun resolveTitle(ref: CatalogRef, config: CatalogOrganizationConfig): String =
        config.customNames[ref.key]?.trim()?.takeIf { it.isNotEmpty() } ?: ref.originalName

    fun resolveTitle(key: String, fallbackName: String, config: CatalogOrganizationConfig): String =
        config.customNames[key]?.trim()?.takeIf { it.isNotEmpty() } ?: fallbackName

    fun moveUp(allKeys: List<String>, key: String, config: CatalogOrganizationConfig): CatalogOrganizationConfig {
        val order = materializeOrder(allKeys, config.orderedKeys)
        val idx = order.indexOf(key)
        if (idx <= 0) return config
        val next = order.toMutableList()
        val tmp = next[idx - 1]
        next[idx - 1] = next[idx]
        next[idx] = tmp
        return config.copy(orderedKeys = next)
    }

    fun moveDown(allKeys: List<String>, key: String, config: CatalogOrganizationConfig): CatalogOrganizationConfig {
        val order = materializeOrder(allKeys, config.orderedKeys)
        val idx = order.indexOf(key)
        if (idx !in 0 until order.lastIndex) return config
        val next = order.toMutableList()
        val tmp = next[idx + 1]
        next[idx + 1] = next[idx]
        next[idx] = tmp
        return config.copy(orderedKeys = next)
    }

    fun toggleVisible(key: String, config: CatalogOrganizationConfig): CatalogOrganizationConfig {
        val nextHidden = if (key in config.hiddenKeys) {
            config.hiddenKeys - key
        } else {
            config.hiddenKeys + key
        }
        return config.copy(hiddenKeys = nextHidden)
    }

    fun rename(key: String, newName: String, config: CatalogOrganizationConfig): CatalogOrganizationConfig {
        val clean = newName.trim()
        val nextNames = if (clean.isEmpty()) {
            config.customNames - key
        } else {
            config.customNames + (key to clean.take(64))
        }
        return config.copy(customNames = nextNames)
    }

    fun resetOrganization(config: CatalogOrganizationConfig): CatalogOrganizationConfig =
        config.copy(orderedKeys = emptyList(), hiddenKeys = emptySet(), customNames = emptyMap())

    fun clampMaxItems(raw: Int): Int = when {
        raw <= 0 -> 0
        raw < 5 -> 5
        raw > 50 -> 50
        else -> raw
    }

    fun encode(config: CatalogOrganizationConfig): String =
        runCatching { codec.encodeToString(config) }.getOrDefault("")

    fun decode(raw: String?): CatalogOrganizationConfig {
        val clean = raw?.trim().orEmpty()
        if (clean.isEmpty()) return CatalogOrganizationConfig()
        return runCatching {
            val decoded = codec.decodeFromString<CatalogOrganizationConfig>(clean)
            decoded.copy(
                orderedKeys = decoded.orderedKeys.distinct(),
                maxItemsPerRail = clampMaxItems(decoded.maxItemsPerRail),
            )
        }.getOrDefault(CatalogOrganizationConfig())
    }

    private fun materializeOrder(allKeys: List<String>, existingOrder: List<String>): List<String> {
        val distinctAll = allKeys.distinct()
        val validSet = distinctAll.toSet()
        val kept = existingOrder.filter { it in validSet }.distinct()
        val missing = distinctAll.filter { it !in kept }
        return kept + missing
    }
}
