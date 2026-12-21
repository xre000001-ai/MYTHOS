package app.mythos.core.sources.remote

import app.mythos.core.model.ArtworkPolicy
import app.mythos.core.model.MediaItem
import app.mythos.core.model.MediaKind
import java.util.Locale

/**
 * Pure-Kotlin metadata quality, caching, and route-type normalization policy.
 * Shared across `InstalledAddonRepository`, `DetailsViewModel`, `MythosNavHost`, and unit tests
 * so incomplete, stub, poster-as-backdrop, or errored metadata is never served as complete cache.
 */
object MetaCachePolicy {

    const val COMPLETE_TTL_NS: Long = 30L * 60L * 1_000_000_000L
    const val PARTIAL_TTL_NS: Long = 3L * 60L * 1_000_000_000L

    private val seriesEpisodeIdRegex = Regex("""^.+?:\d+:\d+$""")
    private val animePrefixRegex = Regex("""^(kitsu|mal|anilist|anidb):""", RegexOption.IGNORE_CASE)

    fun isSeriesLikeType(type: String): Boolean {
        val clean = type.trim().lowercase(Locale.ROOT)
        return clean == "series" || clean == "anime" || clean == "tv"
    }

    /**
     * Canonicalizes media types from UI routes, Room history (`genreTag`), or Library entries
     * into valid lowercase Stremio v3 path segments (`movie`, `series`, `anime`, `tv`).
     */
    fun normalizeRouteMediaType(rawType: String, mediaId: String = "", episodeKey: String = ""): String {
        val clean = rawType.trim().lowercase(Locale.ROOT)
        return when (clean) {
            "movie", "film" -> "movie"
            "series", "tv", "show" -> "series"
            "anime" -> "anime"
            else -> when {
                animePrefixRegex.containsMatchIn(mediaId.trim()) -> "anime"
                (episodeKey.isNotBlank() && episodeKey != "main") ||
                    seriesEpisodeIdRegex.matches(mediaId.trim()) -> "series"
                else -> "movie"
            }
        }
    }

    fun hasRealTitle(item: MediaItem): Boolean =
        item.title.isNotBlank() && !item.title.equals(item.id, ignoreCase = true)

    fun hasDistinctBackdrop(item: MediaItem): Boolean =
        ArtworkPolicy.hasRealBackdrop(item.backdropUrl, item.posterUrl)

    fun hasPoster(item: MediaItem): Boolean =
        !item.posterUrl.isNullOrBlank()

    fun hasOverview(item: MediaItem): Boolean =
        item.overview.isNotBlank()

    fun hasLogo(item: MediaItem): Boolean =
        !item.logoUrl.isNullOrBlank()

    fun hasRequiredEpisodes(type: String, item: MediaItem): Boolean {
        if (!isSeriesLikeType(type) || item.kind == MediaKind.MOVIE) return true
        return item.seasons.any { it.episodes.isNotEmpty() }
    }

    fun hasCompleteEpisodeData(type: String, item: MediaItem): Boolean {
        if (!isSeriesLikeType(type) || item.kind == MediaKind.MOVIE) return true
        if (!hasRequiredEpisodes(type, item)) return false
        return item.seasons.all { it.episodes.isNotEmpty() } &&
            item.seasons.any { season ->
                season.episodes.any { it.title.isNotBlank() || it.overview.isNotBlank() }
            }
    }

    /**
     * Strict richness check used by `HedgedMetaResolver` to stop hedging early only when
     * the item has a real title, distinct widescreen backdrop, poster, overview, clearlogo,
     * and (for series/anime) usable episode data.
     */
    fun isRich(type: String, item: MediaItem): Boolean =
        hasRealTitle(item) &&
            hasDistinctBackdrop(item) &&
            hasPoster(item) &&
            hasOverview(item) &&
            hasLogo(item) &&
            hasRequiredEpisodes(type, item)

    /**
     * True when metadata is missing any core field required for a clean Details screen.
     * Used to keep incomplete responses out of long-lived cache and surface addon warnings.
     */
    fun isIncomplete(type: String, item: MediaItem): Boolean =
        !hasRealTitle(item) ||
            !hasDistinctBackdrop(item) ||
            !hasPoster(item) ||
            !hasOverview(item) ||
            !hasCompleteEpisodeData(type, item)

    /**
     * True when an item is an empty shell stub that should not even enter the in-memory `itemCache`.
     */
    fun isEmptyStub(item: MediaItem): Boolean =
        !hasRealTitle(item) &&
            !hasPoster(item) &&
            !hasDistinctBackdrop(item) &&
            !hasOverview(item) &&
            item.seasons.none { it.episodes.isNotEmpty() }

    /**
     * Returns the cache TTL in nanoseconds, or `null` when the outcome MUST NOT be cached:
     * - Missing real title, distinct backdrop, or required episodes -> `null` (never cache).
     * - Any addon error occurred while metadata is incomplete or missing logo -> `null` (retry fresh next open).
     * - Complete, error-free metadata with logo -> `COMPLETE_TTL_NS` (30 min).
     * - Complete, error-free metadata missing only optional logo -> `PARTIAL_TTL_NS` (3 min).
     * - Error-free metadata that has title + real backdrop + required episodes -> `PARTIAL_TTL_NS` (3 min).
     */
    fun classifyCacheTtlNs(type: String, item: MediaItem, errorCount: Int): Long? {
        if (!hasRealTitle(item) || !hasDistinctBackdrop(item) || !hasRequiredEpisodes(type, item)) {
            return null
        }
        val incomplete = isIncomplete(type, item)
        if (errorCount > 0 && (incomplete || !hasLogo(item))) {
            return null
        }
        return if (!incomplete && hasLogo(item)) COMPLETE_TTL_NS else PARTIAL_TTL_NS
    }

    /**
     * Defense-in-depth guard on `metaCache` reads: rejects poisoned entries that should be
     * evicted and refetched rather than displayed.
     */
    fun shouldServeCached(type: String, item: MediaItem?, errorCount: Int): Boolean {
        if (item == null) return false
        return classifyCacheTtlNs(type, item, errorCount) != null
    }
}
