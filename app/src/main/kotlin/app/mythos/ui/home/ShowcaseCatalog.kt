package app.mythos.ui.home

import app.mythos.core.model.CatalogRail
import app.mythos.core.model.Episode
import app.mythos.core.model.MediaItem
import app.mythos.core.model.MediaKind
import app.mythos.core.model.RailStyle
import app.mythos.core.model.Season

/**
 * Neutral original placeholder catalog shown only before the user adds their own
 * Jellyfin / WebDAV / Local / M3U / Addon sources. Contains zero copyrighted media.
 */
object ShowcaseCatalog {
    val solstice = MediaItem(
        id = "mythos-solstice",
        title = "ECLIPSE OF SOLSTICE",
        tagline = "Beyond the outer rim, silence has a pulse.",
        overview = "A deep-space cartographer discovers a gravitational ring transmitting acoustic echoes from a colony vanished sixty years ago.",
        kind = MediaKind.MOVIE,
        year = 2026,
        runtimeMinutes = 148,
        rating = 8.9f,
        ageRating = "PG-13",
        genres = listOf("Sci-Fi", "Mystery", "Drama"),
        dominantHex = "#C27C1E",
        hdrTags = listOf("DV", "HDR10+"),
        audioTags = listOf("ATMOS", "5.1"),
        resumeProgress = 0.62f,
    )

    val kurokaze = MediaItem(
        id = "mythos-kurokaze",
        title = "KUROKAZE NOCTURNE",
        tagline = "Every raindrop keeps a witness.",
        overview = "Along a rain-drenched nocturnal viaduct, an archival sound engineer traces a phantom broadcast linking three vanished musicians.",
        kind = MediaKind.SERIES,
        year = 2026,
        runtimeMinutes = 52,
        rating = 9.1f,
        ageRating = "TV-MA",
        genres = listOf("Noir", "Thriller"),
        dominantHex = "#2563EB",
        hdrTags = listOf("HDR10"),
        audioTags = listOf("5.1"),
        resumeProgress = 0.34f,
        nextUpLabel = "S1 · E4",
        seasons = listOf(
            Season(
                number = 1,
                title = "Season 1",
                episodes = listOf(
                    Episode("kz-1", "mythos-kurokaze", 1, 1, "Static on Track Four", "A warped tape surfaces inside a shuttered station.", 51, "2026-10-03", 8.7f, watchedProgress = 1f, introStartSec = 28, introEndSec = 82),
                    Episode("kz-2", "mythos-kurokaze", 1, 2, "Neon Glass", "Frequencies bounce off the harbor bridge at 2:14 AM.", 49, "2026-10-10", 8.9f, watchedProgress = 1f, introStartSec = 30, introEndSec = 85),
                    Episode("kz-3", "mythos-kurokaze", 1, 3, "Cobalt Echo", "The missing pianist leaves a cipher in sheet music.", 54, "2026-10-17", 9.2f, watchedProgress = 0.34f, introStartSec = 24, introEndSec = 78),
                    Episode("kz-4", "mythos-kurokaze", 1, 4, "Midnight Viaduct", "A final broadcast invites every listener to one rooftop.", 56, "2026-10-24", 9.4f, introStartSec = 22, introEndSec = 75),
                ),
            ),
        ),
    )

    val verdant = MediaItem(
        id = "mythos-verdant",
        title = "ABYSSAL LIGHT",
        tagline = "Five miles down, darkness learns to glow.",
        overview = "An intimate natural-history expedition following bioluminescent migrations across unexplored volcanic trenches.",
        kind = MediaKind.DOCUMENTARY,
        year = 2025,
        runtimeMinutes = 94,
        rating = 8.6f,
        ageRating = "G",
        genres = listOf("Documentary", "Nature"),
        dominantHex = "#0EA5E9",
        hdrTags = listOf("4K", "HDR10"),
        audioTags = listOf("5.1"),
    )

    val aether = MediaItem(
        id = "mythos-aether",
        title = "MONOLITH ZERO",
        year = 2026,
        rating = 8.4f,
        kind = MediaKind.MOVIE,
        genres = listOf("Sci-Fi"),
        overview = "Inside an Arctic glacier vault, seven monoliths keep perfect silence until the ice fractures.",
    )

    val drift = MediaItem(
        id = "mythos-drift",
        title = "TWILIGHT PASS",
        year = 2026,
        rating = 9.0f,
        kind = MediaKind.ANIME,
        genres = listOf("Anime", "Drama"),
        overview = "Two rival touge drivers chase one final sunrise above a sea of violet mountain clouds.",
    )

    val heroes = listOf(solstice, kurokaze, verdant)

    val rails = listOf(
        CatalogRail("cw", "Continue Watching", style = RailStyle.CONTINUE_WATCHING, items = listOf(solstice, kurokaze)),
        CatalogRail("trending", "Curated Showcase", style = RailStyle.POSTER, items = listOf(aether, drift, verdant, solstice, kurokaze)),
    )
}
