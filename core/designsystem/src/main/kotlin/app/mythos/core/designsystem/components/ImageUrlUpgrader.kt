package app.mythos.core.designsystem.components

/**
 * Pure-Kotlin CDN image URL upgrader.
 * Prevents low-resolution thumbnails from being stretched across phones, tablets, and OLED heroes.
 */
object ImageUrlUpgrader {

    private val metahubSmallOrMedRegex = Regex(
        """(https?://images\.metahub\.space/(?:poster|background|logo)/)(?:small|medium)/""",
        RegexOption.IGNORE_CASE,
    )

    private val tmdbSizeRegex = Regex(
        """(https?://image\.tmdb\.org/t/p/)(?:w\d+|original)/""",
        RegexOption.IGNORE_CASE,
    )

    private val tmdbWidthRegex = Regex("""/w(\d+)/""")

    private val amazonHostRegex = Regex(
        """https?://m\.media-amazon\.com/images/""",
        RegexOption.IGNORE_CASE,
    )

    private val amazonWidthRegex = Regex(
        """_V1_.*?(?:_?(?:SX|UX|UY)(\d+))[^/]*?\.(jpe?g|png|webp)$""",
        RegexOption.IGNORE_CASE,
    )

    /**
     * Upgrades known movie/TV CDN URLs (Metahub/Cinemeta, TMDB, IMDb/Amazon) to crisp high-resolution variants.
     * Leaves signed URLs, query parameters, and unknown CDNs completely untouched.
     */
    fun upgrade(
        url: String?,
        preferHighResBackdrop: Boolean = false,
        preferOriginalBackdrop: Boolean = false,
    ): String? {
        val trimmed = url?.trim()?.takeIf { it.isNotEmpty() } ?: return null

        // Stremio / Cinemeta Metahub: /poster|background|logo/small|medium/ -> /large/
        if (metahubSmallOrMedRegex.containsMatchIn(trimmed)) {
            return metahubSmallOrMedRegex.replaceFirst(trimmed, "$1large/")
        }

        // TMDB: upgrade low widths -> w780 for posters, w1280 for landscape cards, original for full-bleed heroes
        val tmdbMatch = tmdbSizeRegex.find(trimmed)
        if (tmdbMatch != null) {
            val lower = trimmed.lowercase()
            if ("/original/" in lower) return trimmed
            val currentWidth = tmdbWidthRegex.find(lower)?.groupValues?.get(1)?.toIntOrNull() ?: 0
            if (preferHighResBackdrop && preferOriginalBackdrop) {
                return tmdbSizeRegex.replaceFirst(trimmed, "$1original/")
            }
            val targetSize = if (preferHighResBackdrop) "w1280" else "w780"
            val minDesired = if (preferHighResBackdrop) 1280 else 780
            if (currentWidth in 1 until minDesired) {
                return tmdbSizeRegex.replaceFirst(trimmed, "$1$targetSize/")
            }
        }

        // IMDb / Amazon media CDN: upgrade tiny _V1_SX300 / _V1_UX182 posters & backdrops to sharp HD
        if (amazonHostRegex.containsMatchIn(trimmed) && '?' !in trimmed) {
            val match = amazonWidthRegex.find(trimmed)
            if (match != null) {
                val width = match.groupValues[1].toIntOrNull() ?: 0
                val ext = match.groupValues[2]
                val desired = if (preferHighResBackdrop) 1280 else 960
                if (width in 1 until desired) {
                    return trimmed.replaceRange(match.range, "_V1_SX${desired}_.$ext")
                }
            }
        }

        return trimmed
    }
}
