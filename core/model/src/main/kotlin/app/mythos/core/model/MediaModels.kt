package app.mythos.core.model

import kotlinx.serialization.Serializable

@Serializable
enum class MediaKind {
    MOVIE,
    SERIES,
    ANIME,
    DOCUMENTARY,
    LOCAL_FILE,
}

@Serializable
enum class PosterShape {
    POSTER,
    LANDSCAPE,
    SQUARE,
    ;

    companion object {
        fun fromRaw(raw: String?): PosterShape = when (raw?.trim()?.lowercase()) {
            "landscape", "wide", "backdrop", "16:9" -> LANDSCAPE
            "square", "1:1" -> SQUARE
            else -> POSTER
        }
    }
}

@Serializable
data class MediaItem(
    val id: String,
    val title: String,
    val imdbId: String? = null,
    val defaultVideoId: String? = null,
    val originalTitle: String? = null,
    val tagline: String = "",
    val overview: String = "",
    val kind: MediaKind = MediaKind.MOVIE,
    val year: Int = 0,
    val runtimeMinutes: Int? = null,
    val rating: Float = 0f,
    val ageRating: String = "",
    val genres: List<String> = emptyList(),
    val language: String = "",
    val backdropUrl: String? = null,
    val posterUrl: String? = null,
    val posterShape: PosterShape = PosterShape.POSTER,
    val logoUrl: String? = null,
    val trailerUrl: String? = null,
    val dominantHex: String = "#D8B46C",
    val secondaryHex: String = "#14161D",
    val cast: List<CastMember> = emptyList(),
    val directors: List<String> = emptyList(),
    val writers: List<String> = emptyList(),
    val status: String = "",
    val country: String = "",
    val awards: String = "",
    val sourceName: String = "",
    val seasons: List<Season> = emptyList(),
    val budgetUsd: Long? = null,
    val revenueUsd: Long? = null,
    val sourceId: String = "local",
    val hdrTags: List<String> = emptyList(),
    val audioTags: List<String> = emptyList(),
    val resumeProgress: Float = 0f,
    val nextUpLabel: String? = null,
    val isInLibrary: Boolean = false,
    val userRating: Int? = null,
    val rawAddonType: String = "",
)

/**
 * Preserves the Stremio addon's original `type` when it is `"tv"` so live-TV / sports addons
 * (which return `{"meta":null}` for `/meta/series/...`) receive `/meta/tv/...` and `/stream/tv/...`.
 */
fun MediaItem.routeMediaType(): String = when {
    rawAddonType.equals("tv", ignoreCase = true) -> "tv"
    kind == MediaKind.ANIME -> "anime"
    kind == MediaKind.SERIES -> "series"
    else -> "movie"
}

@Serializable
data class CastMember(
    val name: String,
    val role: String,
    val avatarUrl: String? = null,
)

@Serializable
data class Season(
    val number: Int,
    val title: String,
    val episodes: List<Episode>,
)

@Serializable
data class Episode(
    val id: String,
    val seriesId: String,
    val seasonNumber: Int,
    val episodeNumber: Int,
    val title: String,
    val overview: String,
    val runtimeMinutes: Int,
    val airDate: String,
    val rating: Float = 0f,
    val stillUrl: String? = null,
    val watchedProgress: Float = 0f,
    val introStartSec: Int? = null,
    val introEndSec: Int? = null,
    val recapEndSec: Int? = null,
    val outroStartSec: Int? = null,
    val imdbId: String? = null,
    val imdbSeason: Int? = null,
    val imdbEpisode: Int? = null,
    val embeddedStreams: List<StreamCandidate> = emptyList(),
)

@Serializable
enum class EpisodeSortOrder {
    EPISODE_ASC,
    EPISODE_DESC,
    HIGHEST_RATED,
    NEWEST_AIRED,
    UNWATCHED_FIRST,
}

@Serializable
data class CatalogRail(
    val id: String,
    val title: String,
    val subtitle: String? = null,
    val style: RailStyle = RailStyle.POSTER,
    val posterShape: PosterShape = PosterShape.POSTER,
    val items: List<MediaItem>,
    /**
     * The catalog this rail came from, as `CatalogOrganizer.keyOf(...)`, or blank for a rail the app
     * invents itself (Continue Watching, the TMDB presets). Per-catalog settings — title on or off,
     * and which catalog feeds the hero — are stored against this key.
     */
    val sourceKey: String = "",
)

@Serializable
enum class RailStyle {
    CONTINUE_WATCHING,
    POSTER,
    WIDE_SHOWCASE,
    TOP_RANKED,
}
