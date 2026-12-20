package app.mythos.core.designsystem.components

/**
 * Pure-Kotlin CDN image URL upgrader.
 * Prevents low-resolution thumbnails from being stretched across landscape heroes / tablets.
 */
object ImageUrlUpgrader {

    private val metahubSmallOrMedRegex = Regex(
        """(https?://images\.metahub\.space/(?:poster|background)/)(?:small|medium)/""",
        RegexOption.IGNORE_CASE,
    )

    private val tmdbSizeRegex = Regex(
        """(https?://image\.tmdb\.org/t/p/)(?:w\d+|original)/""",
        RegexOption.IGNORE_CASE,
    )

    private val tmdbWidthRegex = Regex("""/w(\d+)/""")

    /**
     * Upgrades known movie/TV CDN URLs (Metahub/Cinemeta & TMDB) to crisp high-resolution variants.
     * Leaves signed URLs, query parameters, and unknown CDNs completely untouched.
     */
    fun upgrade(url: String?, preferHighResBackdrop: Boolean = false): String? {
        val trimmed = url?.trim()?.takeIf { it.isNotEmpty() } ?: return null

        // Stremio / Cinemeta Metahub: /poster/small|medium/ or /background/small|medium/ -> /large/
        if (metahubSmallOrMedRegex.containsMatchIn(trimmed)) {
            return metahubSmallOrMedRegex.replaceFirst(trimmed, "$1large/")
        }

        // TMDB: upgrade low widths (w92..w500) -> w1280 for backdrops/heroes or w780 for posters/cards
        val tmdbMatch = tmdbSizeRegex.find(trimmed)
        if (tmdbMatch != null) {
            val lower = trimmed.lowercase()
            if ("/original/" in lower) return trimmed
            val currentWidth = tmdbWidthRegex.find(lower)?.groupValues?.get(1)?.toIntOrNull() ?: 0
            val targetSize = if (preferHighResBackdrop) "w1280" else "w780"
            val minDesired = if (preferHighResBackdrop) 1280 else 780
            if (currentWidth in 1 until minDesired) {
                return tmdbSizeRegex.replaceFirst(trimmed, "$1$targetSize/")
            }
        }

        return trimmed
    }
}
