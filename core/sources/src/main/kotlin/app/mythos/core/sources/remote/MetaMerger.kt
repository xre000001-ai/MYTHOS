package app.mythos.core.sources.remote

import app.mythos.core.model.ArtworkPolicy
import app.mythos.core.model.CastMember
import app.mythos.core.model.Episode
import app.mythos.core.model.MediaItem
import app.mythos.core.model.PosterShape
import app.mythos.core.model.Season
import java.util.Locale

/**
 * Pure-Kotlin metadata richness scorer & multi-addon merger.
 * Ensures sparse responses (e.g., catalog summary cards or minimal meta addons)
 * NEVER wipe out rich artwork, logos, taglines, cast headshots, directors, writers,
 * trailers, certifications, or episode stills returned by other installed addons.
 */
object MetaMerger {

    fun scoreRichness(item: MediaItem): Int {
        var score = 0
        val bg = item.backdropUrl?.takeIf { it.isNotBlank() }
        val isDistinctBg = ArtworkPolicy.hasRealBackdrop(bg, item.posterUrl)
        if (isDistinctBg) score += 20
        val poster = item.posterUrl?.takeIf { it.isNotBlank() }
        val isDistinctPoster = poster != null && !ArtworkPolicy.isLikelyBackdropUrl(poster, if (isDistinctBg) bg else null)
        if (isDistinctPoster) score += 14
        else if (poster != null) score += 4
        if (!item.logoUrl.isNullOrBlank()) score += 18
        if (item.overview.isNotBlank()) score += (item.overview.length / 25).coerceIn(4, 24)
        if (item.tagline.isNotBlank()) score += 6
        if (!item.originalTitle.isNullOrBlank()) score += 4
        if (item.year > 0) score += 5
        if ((item.runtimeMinutes ?: 0) > 0) score += 5
        if (item.ageRating.isNotBlank()) score += 5
        if (item.status.isNotBlank()) score += 4
        if (item.country.isNotBlank()) score += 3
        if (item.awards.isNotBlank()) score += 4
        if (!item.trailerUrl.isNullOrBlank()) score += 8
        score += (item.genres.size * 2).coerceAtMost(10)
        score += (item.directors.size * 3).coerceAtMost(9)
        score += (item.writers.size * 2).coerceAtMost(6)
        score += (item.cast.size * 2).coerceAtMost(16)
        score += (item.cast.count { !it.avatarUrl.isNullOrBlank() } * 3).coerceAtMost(24)
        val eps = item.seasons.flatMap { it.episodes }
        score += eps.size.coerceAtMost(40)
        score += eps.count { !it.stillUrl.isNullOrBlank() }.coerceAtMost(20)
        score += eps.count { it.overview.isNotBlank() }.coerceAtMost(15)
        return score
    }

    fun mergeAll(items: List<MediaItem>): MediaItem? {
        val clean = items.filter { it.id.isNotBlank() }
        if (clean.isEmpty()) return null
        val sorted = clean.sortedByDescending { scoreRichness(it) }
        return sorted.drop(1).fold(sorted.first()) { acc, next -> merge(acc, next) }
    }

    fun isGenericEpisodeTitle(title: String, episodeNumber: Int): Boolean {
        val clean = title.trim()
        if (clean.isEmpty()) return true
        return clean.equals("Episode $episodeNumber", ignoreCase = true) ||
            clean.equals("Ep $episodeNumber", ignoreCase = true) ||
            clean.equals("Ep. $episodeNumber", ignoreCase = true) ||
            clean.equals("TBA", ignoreCase = true) ||
            clean.equals("TBD", ignoreCase = true) ||
            clean.equals("Untitled", ignoreCase = true)
    }

    /**
     * Returns true when a fetched `/meta/` response is missing important artwork or episode info
     * that another already-installed addon may supply in parallel.
     */
    fun needsEnrichment(item: MediaItem, isSeriesLike: Boolean): Boolean {
        if (!ArtworkPolicy.hasRealBackdrop(item.backdropUrl, item.posterUrl)) return true
        if (item.logoUrl.isNullOrBlank()) return true
        if (item.overview.isBlank()) return true
        if (item.cast.isEmpty() || item.cast.all { it.avatarUrl.isNullOrBlank() }) return true
        if (isSeriesLike && item.kind != app.mythos.core.model.MediaKind.MOVIE) {
            val eps = item.seasons.flatMap { it.episodes }
            if (eps.isEmpty()) return true
            val missingAnyDetail = eps.any { ep ->
                ep.stillUrl.isNullOrBlank() ||
                    !ArtworkPolicy.hasRealBackdrop(ep.stillUrl, item.posterUrl) ||
                    ep.overview.isBlank() ||
                    ep.airDate.isBlank() ||
                    ep.runtimeMinutes <= 0 ||
                    isGenericEpisodeTitle(ep.title, ep.episodeNumber)
            }
            if (missingAnyDetail) return true
        }
        return false
    }

    fun merge(primary: MediaItem, secondary: MediaItem): MediaItem {
        // Validate each addon's backdrop strictly against its OWN poster (so a buggy secondary addon
        // copying a backdrop into its poster field never disqualifies primary's genuine backdrop!).
        val pDistinctBackdrop = primary.backdropUrl?.takeIf {
            ArtworkPolicy.hasRealBackdrop(it, primary.posterUrl)
        }
        val sDistinctBackdrop = secondary.backdropUrl?.takeIf {
            ArtworkPolicy.hasRealBackdrop(it, secondary.posterUrl)
        }
        // Keep `backdropUrl` strictly honest: `null` when neither item carries a real landscape backdrop.
        val bestBackdrop = pDistinctBackdrop ?: sDistinctBackdrop

        val pDistinctPoster = primary.posterUrl?.takeIf {
            it.isNotBlank() && !ArtworkPolicy.isLikelyBackdropUrl(it, bestBackdrop)
        }
        val sDistinctPoster = secondary.posterUrl?.takeIf {
            it.isNotBlank() && !ArtworkPolicy.isLikelyBackdropUrl(it, bestBackdrop)
        }
        val bestPoster = pDistinctPoster
            ?: sDistinctPoster
            ?: primary.posterUrl?.takeIf { it.isNotBlank() }
            ?: secondary.posterUrl?.takeIf { it.isNotBlank() }

        val bestShape = when {
            primary.posterShape != PosterShape.POSTER -> primary.posterShape
            secondary.posterShape != PosterShape.POSTER -> secondary.posterShape
            else -> PosterShape.POSTER
        }

        val bestOverview = when {
            primary.overview.length >= secondary.overview.length -> primary.overview
            else -> secondary.overview
        }

        val combinedSources = listOf(primary.sourceName, secondary.sourceName)
            .flatMap { it.split(" · ") }
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("http", ignoreCase = true) }
            .distinct()
            .joinToString(" · ")

        return primary.copy(
            title = primary.title.takeIf { it.isNotBlank() && it != primary.id } ?: secondary.title,
            imdbId = primary.imdbId?.takeIf { it.isNotBlank() } ?: secondary.imdbId?.takeIf { it.isNotBlank() },
            defaultVideoId = primary.defaultVideoId?.takeIf { it.isNotBlank() } ?: secondary.defaultVideoId?.takeIf { it.isNotBlank() },
            originalTitle = primary.originalTitle?.takeIf { it.isNotBlank() } ?: secondary.originalTitle?.takeIf { it.isNotBlank() },
            tagline = primary.tagline.ifBlank { secondary.tagline },
            overview = bestOverview,
            year = if (primary.year > 0) primary.year else secondary.year,
            runtimeMinutes = primary.runtimeMinutes?.takeIf { it > 0 } ?: secondary.runtimeMinutes?.takeIf { it > 0 },
            rating = if (primary.rating > 0f) primary.rating else secondary.rating,
            ageRating = primary.ageRating.ifBlank { secondary.ageRating },
            genres = (primary.genres + secondary.genres).map { it.trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase(Locale.ROOT) }.take(8),
            language = primary.language.takeIf { it.isNotBlank() && it != "en" } ?: secondary.language.ifBlank { primary.language },
            backdropUrl = bestBackdrop,
            posterUrl = bestPoster,
            posterShape = bestShape,
            logoUrl = primary.logoUrl?.takeIf { it.isNotBlank() } ?: secondary.logoUrl?.takeIf { it.isNotBlank() },
            trailerUrl = primary.trailerUrl?.takeIf { it.isNotBlank() } ?: secondary.trailerUrl?.takeIf { it.isNotBlank() },
            cast = mergeCast(primary.cast, secondary.cast),
            directors = (primary.directors + secondary.directors).map { it.trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase(Locale.ROOT) }.take(6),
            writers = (primary.writers + secondary.writers).map { it.trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase(Locale.ROOT) }.take(6),
            status = primary.status.ifBlank { secondary.status },
            country = primary.country.ifBlank { secondary.country },
            awards = primary.awards.ifBlank { secondary.awards },
            sourceName = combinedSources,
            seasons = mergeSeasons(primary.seasons, secondary.seasons, bestPoster),
        )
    }

    /**
     * Nuvio-faithful priority merge: preserves EVERY valid field supplied by [primary]
     * (the user's higher-priority installed addon), filling only missing/empty/broken fields
     * and enriching cast headshots/roles from [secondary] (fallback addon or optional TMDB key).
     */
    fun mergePreservePrimary(primary: MediaItem, secondary: MediaItem): MediaItem {
        val pBackdrop = primary.backdropUrl?.takeIf {
            ArtworkPolicy.hasRealBackdrop(it, primary.posterUrl)
        }
        val sBackdrop = secondary.backdropUrl?.takeIf {
            ArtworkPolicy.hasRealBackdrop(it, secondary.posterUrl)
        }
        val bestBackdrop = pBackdrop ?: sBackdrop
        val bestPoster = primary.posterUrl?.takeIf { it.isNotBlank() }
            ?: secondary.posterUrl?.takeIf { it.isNotBlank() && !ArtworkPolicy.isLikelyBackdropUrl(it, bestBackdrop) }
        val combinedSources = listOf(primary.sourceName, secondary.sourceName)
            .flatMap { it.split(" · ") }
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("http", ignoreCase = true) }
            .distinct()
            .joinToString(" · ")
        return primary.copy(
            title = primary.title.takeIf { it.isNotBlank() && it != primary.id } ?: secondary.title,
            imdbId = primary.imdbId?.takeIf { it.isNotBlank() } ?: secondary.imdbId?.takeIf { it.isNotBlank() },
            defaultVideoId = primary.defaultVideoId?.takeIf { it.isNotBlank() } ?: secondary.defaultVideoId?.takeIf { it.isNotBlank() },
            originalTitle = primary.originalTitle?.takeIf { it.isNotBlank() } ?: secondary.originalTitle?.takeIf { it.isNotBlank() },
            tagline = primary.tagline.ifBlank { secondary.tagline },
            overview = primary.overview.ifBlank { secondary.overview },
            year = if (primary.year > 0) primary.year else secondary.year,
            runtimeMinutes = primary.runtimeMinutes?.takeIf { it > 0 } ?: secondary.runtimeMinutes?.takeIf { it > 0 },
            rating = if (primary.rating > 0f) primary.rating else secondary.rating,
            ageRating = primary.ageRating.ifBlank { secondary.ageRating },
            genres = primary.genres.ifEmpty { secondary.genres },
            language = primary.language.ifBlank { secondary.language },
            backdropUrl = bestBackdrop,
            posterUrl = bestPoster,
            posterShape = if (primary.posterShape != PosterShape.POSTER) primary.posterShape else secondary.posterShape,
            logoUrl = primary.logoUrl?.takeIf { it.isNotBlank() } ?: secondary.logoUrl?.takeIf { it.isNotBlank() },
            trailerUrl = primary.trailerUrl?.takeIf { it.isNotBlank() } ?: secondary.trailerUrl?.takeIf { it.isNotBlank() },
            cast = mergeCast(primary.cast, secondary.cast),
            directors = primary.directors.ifEmpty { secondary.directors },
            writers = primary.writers.ifEmpty { secondary.writers },
            status = primary.status.ifBlank { secondary.status },
            country = primary.country.ifBlank { secondary.country },
            awards = primary.awards.ifBlank { secondary.awards },
            sourceName = combinedSources,
            // Always merge seasons/episodes field-by-field so sparse episode stubs from addon #1
            // get enriched with missing stills, overviews, titles, air dates, runtimes, ratings & IDs from addon #2.
            seasons = mergeSeasons(primary.seasons, secondary.seasons, bestPoster),
        )
    }

    private fun mergeCast(primary: List<CastMember>, secondary: List<CastMember>): List<CastMember> {
        val map = LinkedHashMap<String, CastMember>()
        for (member in primary + secondary) {
            val cleanName = member.name.trim()
            if (cleanName.isBlank()) continue
            val key = cleanName.lowercase(Locale.ROOT)
            val existing = map[key]
            if (existing == null) {
                map[key] = member.copy(name = cleanName)
            } else {
                val betterRole = when {
                    existing.role.isNotBlank() && !existing.role.equals("Cast", true) -> existing.role
                    member.role.isNotBlank() && !member.role.equals("Cast", true) -> member.role
                    else -> existing.role.ifBlank { member.role }
                }
                map[key] = existing.copy(
                    role = betterRole,
                    avatarUrl = existing.avatarUrl?.takeIf { it.isNotBlank() } ?: member.avatarUrl?.takeIf { it.isNotBlank() },
                )
            }
        }
        return map.values.take(16)
    }

    private fun mergeSeasons(
        primary: List<Season>,
        secondary: List<Season>,
        seriesPosterUrl: String? = null,
    ): List<Season> {
        if (primary.isEmpty()) return secondary
        if (secondary.isEmpty()) return primary
        val epMap = LinkedHashMap<Pair<Int, Int>, Episode>()
        val titleMap = LinkedHashMap<Int, String>()
        for (season in primary + secondary) {
            if (season.number !in titleMap || titleMap[season.number].isNullOrBlank()) {
                titleMap[season.number] = season.title.ifBlank { if (season.number == 0) "Specials" else "Season ${season.number}" }
            }
            for (ep in season.episodes) {
                val key = season.number to ep.episodeNumber
                val existing = epMap[key]
                if (existing == null) {
                    epMap[key] = ep.copy(seasonNumber = season.number)
                } else {
                    val bestTitle = when {
                        !isGenericEpisodeTitle(existing.title, ep.episodeNumber) -> existing.title
                        !isGenericEpisodeTitle(ep.title, ep.episodeNumber) -> ep.title
                        else -> existing.title.ifBlank { ep.title }
                    }
                    val bestStill = existing.stillUrl?.takeIf { ArtworkPolicy.hasRealBackdrop(it, seriesPosterUrl) }
                        ?: ep.stillUrl?.takeIf { ArtworkPolicy.hasRealBackdrop(it, seriesPosterUrl) }
                        ?: existing.stillUrl?.takeIf {
                            it.isNotBlank() &&
                                !ArtworkPolicy.isBrokenRpdbFreeBackdrop(it) &&
                                !ArtworkPolicy.isSameImage(it, seriesPosterUrl)
                        }
                        ?: ep.stillUrl?.takeIf {
                            it.isNotBlank() &&
                                !ArtworkPolicy.isBrokenRpdbFreeBackdrop(it) &&
                                !ArtworkPolicy.isSameImage(it, seriesPosterUrl)
                        }
                    epMap[key] = existing.copy(
                        id = existing.id.ifBlank { ep.id },
                        title = bestTitle,
                        overview = if (existing.overview.length >= ep.overview.length) existing.overview else ep.overview,
                        runtimeMinutes = if (existing.runtimeMinutes > 0) existing.runtimeMinutes else ep.runtimeMinutes,
                        airDate = existing.airDate.ifBlank { ep.airDate },
                        rating = if (existing.rating > 0f) existing.rating else ep.rating,
                        stillUrl = bestStill,
                        introStartSec = existing.introStartSec ?: ep.introStartSec,
                        introEndSec = existing.introEndSec ?: ep.introEndSec,
                        recapEndSec = existing.recapEndSec ?: ep.recapEndSec,
                        outroStartSec = existing.outroStartSec ?: ep.outroStartSec,
                        imdbId = existing.imdbId?.takeIf { it.isNotBlank() } ?: ep.imdbId?.takeIf { it.isNotBlank() },
                        imdbSeason = existing.imdbSeason ?: ep.imdbSeason,
                        imdbEpisode = existing.imdbEpisode ?: ep.imdbEpisode,
                        embeddedStreams = if (existing.embeddedStreams.isNotEmpty()) existing.embeddedStreams else ep.embeddedStreams,
                    )
                }
            }
        }
        return epMap.entries
            .groupBy { it.key.first }
            .entries
            // Keep regular seasons 1..N first and Specials (Season 0) cleanly at the end
            .sortedBy { if (it.key == 0) Int.MAX_VALUE else it.key }
            .map { (sNum, entries) ->
                Season(
                    number = sNum,
                    title = titleMap[sNum] ?: if (sNum == 0) "Specials" else "Season $sNum",
                    episodes = entries.map { it.value }.sortedBy { it.episodeNumber },
                )
            }
    }
}
