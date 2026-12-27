package app.mythos.core.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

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
    val supportsGenre: Boolean = false,
    val requiresGenreOnly: Boolean = false,
    val genres: List<String> = emptyList(),
    val defaultGenre: String? = null,
    val manifestId: String = "",
)

@Serializable
data class CatalogOrganizationConfig(
    val orderedKeys: List<String> = emptyList(),
    val hiddenKeys: Set<String> = emptySet(),
    val customNames: Map<String, String> = emptyMap(),
    val showTopTenRail: Boolean = true,
    val heroBackdropsOnly: Boolean = false,
    val maxItemsPerRail: Int = 0, // 0 = All, otherwise 10 / 15 / 20
    /**
     * Catalogs whose row is drawn without a heading. The row itself stays — this is for people who
     * know what the row is and want the wall of posters to start at the top of the screen.
     */
    val hiddenTitleKeys: Set<String> = emptySet(),
    /** Catalogs whose *card labels* — the show name under each poster — are turned off. */
    val hiddenLabelKeys: Set<String> = emptySet(),
    /**
     * The catalogs the hero billboard is built from. Empty keeps the old behaviour: the app scores
     * everything it has. More than one is allowed — several catalogs can feed the billboard.
     */
    val heroSourceKeys: Set<String> = emptySet(),
    /** How many titles the billboard rotates through. */
    val heroItemLimit: Int = 6,
    /** Seconds each title stays on screen when the billboard advances by itself. */
    val heroAdvanceSeconds: Int = 5,
)

@Serializable
enum class SearchGroupingMode(val label: String) {
    UNIFIED("Unified"),
    PER_ADDON("Per Addon"),
}

@Serializable
enum class DiscoverLayoutMode(val label: String) {
    ROWS("Browse Rows"),
    GRID("Catalog Grid"),
}

@Serializable
enum class CustomCatalogKind(val label: String, val hint: String) {
    LIST("TMDB List", "List ID (e.g. 8269967)"),
    COLLECTION("Collection", "Collection ID (e.g. 131296)"),
    GENRE_MOVIE("Movie Genre", "Genre ID (e.g. 878 = Sci-Fi)"),
    GENRE_TV("Series Genre", "Genre ID (e.g. 10765 = Sci-Fi)"),
}

@Serializable
data class CustomCatalogSpec(
    val id: String,
    val name: String,
    val kind: CustomCatalogKind,
    val tmdbId: String,
) {
    val railKey: String get() = "tmdb_custom::${kind.name.lowercase()}::${tmdbId.trim()}"
}

enum class UpgradedCatalogPreset(
    val key: String,
    val title: String,
    val typeScope: String, // "all" | "movie" | "series"
    val tmdbPath: String,
    val subtitle: String,
) {
    TRENDING_ALL(
        key = "tmdb_up::all::trending_week",
        title = "Trending This Week",
        typeScope = "all",
        tmdbPath = "/trending/all/week",
        subtitle = "TMDB · Upgraded",
    ),
    TOP_MOVIES(
        key = "tmdb_up::movie::top_rated",
        title = "Top Rated Movies",
        typeScope = "movie",
        tmdbPath = "/movie/top_rated",
        subtitle = "TMDB · Upgraded",
    ),
    TOP_SERIES(
        key = "tmdb_up::series::top_rated",
        title = "Top Rated Series",
        typeScope = "series",
        tmdbPath = "/tv/top_rated",
        subtitle = "TMDB · Upgraded",
    ),
    POPULAR_MOVIES(
        key = "tmdb_up::movie::popular",
        title = "Popular Movies",
        typeScope = "movie",
        tmdbPath = "/movie/popular",
        subtitle = "TMDB · Upgraded",
    ),
    POPULAR_SERIES(
        key = "tmdb_up::series::popular",
        title = "Popular Series",
        typeScope = "series",
        tmdbPath = "/tv/popular",
        subtitle = "TMDB · Upgraded",
    ),
    IN_THEATERS(
        key = "tmdb_up::movie::now_playing",
        title = "In Theaters",
        typeScope = "movie",
        tmdbPath = "/movie/now_playing",
        subtitle = "TMDB · Upgraded",
    ),
    ON_THE_AIR(
        key = "tmdb_up::series::on_the_air",
        title = "On The Air",
        typeScope = "series",
        tmdbPath = "/tv/on_the_air",
        subtitle = "TMDB · Upgraded",
    ),
}

/**
 * Pure, deterministic rules for organizing, reordering, hiding, and renaming
 * addon catalogs across Home and Discover, plus recent search history management.
 */
object CatalogOrganizer {

    private val codec = Json {
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = false
    }

    const val DEFAULT_HERO_ITEMS = 6
    const val DEFAULT_HERO_SECONDS = 5
    const val MAX_HERO_ITEMS = 12
    const val MAX_HERO_SECONDS = 20

    const val MYTHOS_TOP_ADDON_ID = "mythos"
    const val MYTHOS_TOP_CATALOG_ID = "top"
    const val MYTHOS_TOP_KEY = "mythos::all::top"

    fun topCatalogRef(): CatalogRef = CatalogRef(
        key = MYTHOS_TOP_KEY,
        addonId = MYTHOS_TOP_ADDON_ID,
        addonName = "MYTHOS",
        catalogId = MYTHOS_TOP_CATALOG_ID,
        type = "all",
        originalName = "Top",
        requiresExtra = false,
        supportsSearch = false,
    )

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
        val (active, inactive) = splitMaterializedOrder(allKeys, config.orderedKeys)
        val idx = active.indexOf(key)
        if (idx <= 0) return config
        val next = active.toMutableList()
        val tmp = next[idx - 1]
        next[idx - 1] = next[idx]
        next[idx] = tmp
        return config.copy(orderedKeys = next + inactive)
    }

    fun moveDown(allKeys: List<String>, key: String, config: CatalogOrganizationConfig): CatalogOrganizationConfig {
        val (active, inactive) = splitMaterializedOrder(allKeys, config.orderedKeys)
        val idx = active.indexOf(key)
        if (idx !in 0 until active.lastIndex) return config
        val next = active.toMutableList()
        val tmp = next[idx + 1]
        next[idx + 1] = next[idx]
        next[idx] = tmp
        return config.copy(orderedKeys = next + inactive)
    }

    fun moveToTop(allKeys: List<String>, key: String, config: CatalogOrganizationConfig): CatalogOrganizationConfig {
        val (active, inactive) = splitMaterializedOrder(allKeys, config.orderedKeys)
        val idx = active.indexOf(key)
        if (idx <= 0) return config
        val next = active.toMutableList()
        next.removeAt(idx)
        next.add(0, key)
        return config.copy(orderedKeys = next + inactive)
    }

    fun moveToBottom(allKeys: List<String>, key: String, config: CatalogOrganizationConfig): CatalogOrganizationConfig {
        val (active, inactive) = splitMaterializedOrder(allKeys, config.orderedKeys)
        val idx = active.indexOf(key)
        if (idx !in 0 until active.lastIndex) return config
        val next = active.toMutableList()
        next.removeAt(idx)
        next.add(key)
        return config.copy(orderedKeys = next + inactive)
    }

    fun showAll(allKeys: List<String>, config: CatalogOrganizationConfig): CatalogOrganizationConfig =
        config.copy(hiddenKeys = config.hiddenKeys - allKeys.toSet())

    fun hideAll(allKeys: List<String>, config: CatalogOrganizationConfig): CatalogOrganizationConfig =
        config.copy(hiddenKeys = config.hiddenKeys + allKeys.toSet())

    fun addRecentSearch(existing: List<String>, query: String, maxCount: Int = MAX_RECENT_SEARCHES): List<String> {
        val clean = query.trim().replace(WHITESPACE_REGEX, " ")
        if (clean.length < 2) return existing.take(maxCount)
        val withoutDup = existing.filterNot { it.equals(clean, ignoreCase = true) }
        return (listOf(clean) + withoutDup).take(maxCount)
    }

    fun removeRecentSearch(existing: List<String>, query: String): List<String> =
        existing.filterNot { it.equals(query.trim(), ignoreCase = true) }

    fun encodeRecentSearches(items: List<String>): String =
        runCatching { codec.encodeToString(items.take(MAX_RECENT_SEARCHES)) }.getOrDefault("")

    fun decodeRecentSearches(raw: String?): List<String> {
        val clean = raw?.trim().orEmpty()
        if (clean.isEmpty()) return emptyList()
        return runCatching {
            codec.decodeFromString<List<String>>(clean)
                .map { it.trim().replace(WHITESPACE_REGEX, " ") }
                .filter { it.length >= 2 }
                .distinctBy { it.lowercase() }
                .take(MAX_RECENT_SEARCHES)
        }.getOrDefault(emptyList())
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
        config.copy(
            orderedKeys = emptyList(),
            hiddenKeys = emptySet(),
            customNames = emptyMap(),
            hiddenTitleKeys = emptySet(),
            hiddenLabelKeys = emptySet(),
            heroSourceKeys = emptySet(),
            heroItemLimit = DEFAULT_HERO_ITEMS,
            heroAdvanceSeconds = DEFAULT_HERO_SECONDS,
        )

    /** A row's heading is on unless that catalog was muted. Rails with no catalog behind them
     *  (Continue Watching) always keep theirs. */
    fun titleShown(key: String, config: CatalogOrganizationConfig): Boolean =
        key.isBlank() || key !in config.hiddenTitleKeys

    /** The show name under a poster is on unless that catalog muted it. Rails with no catalog keep
     *  theirs, same rule as the heading. */
    fun labelShown(key: String, config: CatalogOrganizationConfig): Boolean =
        key.isBlank() || key !in config.hiddenLabelKeys

    /** Every row heading on or off in one press — the bulk counterpart of [toggleTitle]. */
    fun setAllTitles(keys: List<String>, on: Boolean, config: CatalogOrganizationConfig): CatalogOrganizationConfig {
        val scope = keys.filter { it.isNotBlank() }.toSet()
        return config.copy(
            hiddenTitleKeys = if (on) config.hiddenTitleKeys - scope else config.hiddenTitleKeys + scope,
        )
    }

    /** Every poster name under every card in these catalogs on or off at once. */
    fun setAllLabels(keys: List<String>, on: Boolean, config: CatalogOrganizationConfig): CatalogOrganizationConfig {
        val scope = keys.filter { it.isNotBlank() }.toSet()
        return config.copy(
            hiddenLabelKeys = if (on) config.hiddenLabelKeys - scope else config.hiddenLabelKeys + scope,
        )
    }

    /** Put every catalog in the hero pool, or empty it back to automatic selection. */
    fun setAllHeroSources(keys: List<String>, on: Boolean, config: CatalogOrganizationConfig): CatalogOrganizationConfig {
        val scope = keys.filter { it.isNotBlank() }.toSet()
        return config.copy(heroSourceKeys = if (on) scope else emptySet())
    }

    fun toggleLabel(key: String, config: CatalogOrganizationConfig): CatalogOrganizationConfig =
        config.copy(
            hiddenLabelKeys = if (key in config.hiddenLabelKeys) {
                config.hiddenLabelKeys - key
            } else {
                config.hiddenLabelKeys + key
            },
        )

    fun toggleTitle(key: String, config: CatalogOrganizationConfig): CatalogOrganizationConfig =
        config.copy(
            hiddenTitleKeys = if (key in config.hiddenTitleKeys) {
                config.hiddenTitleKeys - key
            } else {
                config.hiddenTitleKeys + key
            },
        )

    /** One catalog feeds the hero. Asking for the one already chosen hands the choice back to the
     *  app rather than to nothing. */
    /** Adds or removes one catalog from the hero pool. Adding a second one does not drop the first. */
    fun toggleHeroSource(key: String, config: CatalogOrganizationConfig): CatalogOrganizationConfig {
        val clean = key.trim()
        if (clean.isEmpty()) return config.copy(heroSourceKeys = emptySet())
        val next = if (clean in config.heroSourceKeys) config.heroSourceKeys - clean else config.heroSourceKeys + clean
        return config.copy(heroSourceKeys = next)
    }

    fun clearHeroSources(config: CatalogOrganizationConfig): CatalogOrganizationConfig =
        config.copy(heroSourceKeys = emptySet())

    /** The chosen hero catalogs, normalised. Empty means automatic selection. */
    fun heroSources(config: CatalogOrganizationConfig): Set<String> =
        config.heroSourceKeys.map { it.trim() }.filter { it.isNotEmpty() }.toSet()

    fun heroItemLimit(config: CatalogOrganizationConfig): Int = clampHeroItems(config.heroItemLimit)

    fun heroAdvanceSeconds(config: CatalogOrganizationConfig): Int = clampHeroSeconds(config.heroAdvanceSeconds)

    fun clampHeroItems(raw: Int): Int = raw.coerceIn(1, MAX_HERO_ITEMS)

    fun clampHeroSeconds(raw: Int): Int = raw.coerceIn(3, MAX_HERO_SECONDS)

    /** "Trending" + "series" reads as "Trending Series" — one line, no addon name in the heading. */
    fun typeLabel(type: String): String = when (type.lowercase()) {
        "movie", "movies" -> "Movies"
        "series", "show", "tv" -> "Series"
        "anime" -> "Anime"
        "channel" -> "Channels"
        else -> type.replaceFirstChar { it.uppercase() }
    }

    /**
     * The one-line catalog heading: catalog name followed by what it holds.
     *
     * Addons name their own catalogs freely ("Trending", "Netflix Movies", "Popular Series"), so the
     * type is only appended when the name does not already say it — otherwise the row would read
     * "Netflix Movies Movies".
     */
    fun catalogHeading(name: String, type: String): String {
        val clean = name.trim()
        val label = typeLabel(type)
        if (clean.isEmpty()) return label
        // The last word is what matters: "Netflix Movies", "Trending Shows", "Popular TV". Singular,
        // plural and the addon's own wording all count as already saying it.
        val lastWord = clean.lowercase()
            .substringAfterLast(' ')
            .trim('.', ',', '·', '-', ':', '/', '&')
        val saysIt = lastWord == label.lowercase() || lastWord in setOf(
            "movie", "movies", "film", "films",
            "show", "shows", "serie", "series", "tv",
            "anime", "channel", "channels",
        )
        return if (saysIt) clean else "$clean $label"
    }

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
            // The hero source was a single key before it became a set. A config written by an older
            // build must keep the catalog the user chose instead of quietly falling back to automatic.
            val legacyHero = runCatching {
                Json.parseToJsonElement(clean).jsonObject["heroSourceKey"]?.jsonPrimitive?.contentOrNull
            }.getOrNull()?.trim().orEmpty()
            decoded.copy(
                orderedKeys = decoded.orderedKeys.distinct(),
                maxItemsPerRail = clampMaxItems(decoded.maxItemsPerRail),
                heroSourceKeys = if (decoded.heroSourceKeys.isEmpty() && legacyHero.isNotEmpty()) {
                    setOf(legacyHero)
                } else {
                    decoded.heroSourceKeys
                },
                heroItemLimit = clampHeroItems(decoded.heroItemLimit),
                heroAdvanceSeconds = clampHeroSeconds(decoded.heroAdvanceSeconds),
            )
        }.getOrDefault(CatalogOrganizationConfig())
    }

    /**
     * Preserves keys belonging to temporarily disabled addons so reordering active
     * catalogs never discards a user's saved position for disabled addons.
     */
    private fun splitMaterializedOrder(
        allKeys: List<String>,
        existingOrder: List<String>,
    ): Pair<List<String>, List<String>> {
        val distinctAll = allKeys.distinct()
        val validSet = distinctAll.toSet()
        val keptActive = existingOrder.filter { it in validSet }.distinct()
        val missingActive = distinctAll.filter { it !in keptActive }
        val preservedInactive = existingOrder.filter { it !in validSet }.distinct()
        return (keptActive + missingActive) to preservedInactive
    }

    private const val MAX_RECENT_SEARCHES = 12
    private val WHITESPACE_REGEX = Regex("\\s+")
}
