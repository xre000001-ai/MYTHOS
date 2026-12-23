package app.mythos.core.designsystem.components

/**
 * Pure-Kotlin CDN image URL upgrader.
 * Prevents low-resolution thumbnails from being stretched across phones, tablets, and OLED heroes.
 */
object ImageUrlUpgrader {

    private val metahubSmallOrMedRegex = Regex(
        """(https?://(?:images|live)\.metahub\.space/(?:poster|background|logo)/)(?:small|medium)/""",
        RegexOption.IGNORE_CASE,
    )

    private val kitsuSizeRegex = Regex(
        """(https?://media\.kitsu\.(?:io|app)/(?:anime|manga)/(?:poster|cover)_images/[^/?#]+/)(?:tiny|small|medium)\.(jpe?g|png|webp)""",
        RegexOption.IGNORE_CASE,
    )

    private val malThumbRegex = Regex(
        """(https?://cdn\.myanimelist\.net/images/(?:anime|manga)/\d+/\d+)t\.(jpe?g|png|webp)""",
        RegexOption.IGNORE_CASE,
    )

    private val tvdbThumbRegex = Regex(
        """(https?://artworks\.thetvdb\.com/banners/.+)_t\.(jpe?g|png|webp)""",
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

    private val amazonExplicitDirectiveRegex = Regex(
        """_V1_(?:.*_)?(?:CR|QL|FM)""",
        RegexOption.IGNORE_CASE,
    )

    private val preservedAddonHosts: Set<String> = setOf(
        "ratingposterdb.com",
        "api.ratingposterdb.com",
        "aioratings.com",
        "top-posters.com",
        "api.top-posters.com",
        "btttr.cc",
    )

    private fun extractLowerHost(url: String): String {
        val afterScheme = url.substringAfter("://", "")
        if (afterScheme.isEmpty()) return ""
        val authority = afterScheme.substringBefore('/').substringBefore('?').substringBefore('#')
        return authority.substringBefore(':').lowercase()
    }

    /**
     * Upgrades known low-resolution thumbnail URLs (Metahub/Cinemeta, TMDB, IMDb/Amazon, Kitsu, MAL, TVDB)
     * while strictly preserving addon-specified quality choices:
     * - Leaves URLs with query parameters or fragments (`?quality=`, `?w=`, `?size=`, `?sig=`, tokens) untouched.
     * - Leaves custom rating-poster addon hosts (RPDB, AIORatings, Top-Posters, Btttr) untouched.
     * - Leaves Amazon `_V1_` URLs with explicit crop/quality/format directives (`_CR`, `_QL`, `_FM`) untouched.
     * - Leaves TMDB poster URLs already at `>= w500` untouched so explicit addon quality choices aren't overwritten,
     *   and never downgrades any URL (`original`, `w1280`, `w780`, `/large/`, `SX>=960`).
     */
    fun upgrade(
        url: String?,
        preferHighResBackdrop: Boolean = false,
        preferOriginalBackdrop: Boolean = false,
    ): String? {
        val trimmed = url?.trim()?.takeIf { it.isNotEmpty() } ?: return null

        // Respect addon-supplied quality/size/signature query params & fragments completely.
        if ('?' in trimmed || '#' in trimmed) return trimmed

        // Respect custom poster/rating addon hosts verbatim (never overwrite overlays or configured quality).
        val host = extractLowerHost(trimmed)
        if (host.isNotEmpty() && preservedAddonHosts.any { host == it || host.endsWith(".$it") }) {
            return trimmed
        }

        // Stremio / Cinemeta Metahub (images + live): /poster|background|logo/small|medium/ -> /large/
        if (metahubSmallOrMedRegex.containsMatchIn(trimmed)) {
            return metahubSmallOrMedRegex.replaceFirst(trimmed, "$1large/")
        }

        // Kitsu anime/manga CDN: tiny|small|medium -> large
        if (kitsuSizeRegex.containsMatchIn(trimmed)) {
            return kitsuSizeRegex.replaceFirst(trimmed, "$1large.$2")
        }

        // MyAnimeList CDN: *t.jpg -> *l.jpg (large portrait poster)
        if (malThumbRegex.containsMatchIn(trimmed)) {
            return malThumbRegex.replaceFirst(trimmed, "$1l.$2")
        }

        // TheTVDB CDN: *_t.jpg thumbnail -> full resolution
        if (tvdbThumbRegex.containsMatchIn(trimmed)) {
            return tvdbThumbRegex.replaceFirst(trimmed, "$1.$2")
        }

        // TMDB: never downgrade; preserve addon-specified >=w500 posters; upgrade tiny thumbnails & backdrops/heroes.
        val tmdbMatch = tmdbSizeRegex.find(trimmed)
        if (tmdbMatch != null) {
            val lower = trimmed.lowercase()
            if ("/original/" in lower) return trimmed
            val currentWidth = tmdbWidthRegex.find(lower)?.groupValues?.get(1)?.toIntOrNull() ?: 0
            if (preferHighResBackdrop && preferOriginalBackdrop) {
                return tmdbSizeRegex.replaceFirst(trimmed, "$1original/")
            }
            if (!preferHighResBackdrop && currentWidth >= 500) {
                return trimmed
            }
            val targetSize = if (preferHighResBackdrop) "w1280" else "w780"
            val minDesired = if (preferHighResBackdrop) 1280 else 500
            if (currentWidth in 1 until minDesired) {
                return tmdbSizeRegex.replaceFirst(trimmed, "$1$targetSize/")
            }
        }

        // IMDb / Amazon media CDN: upgrade tiny _V1_SX300 / _V1_UX182 posters & backdrops unless explicit directives exist.
        if (amazonHostRegex.containsMatchIn(trimmed) && !amazonExplicitDirectiveRegex.containsMatchIn(trimmed)) {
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

    /**
     * Upgrades title logo / clearlogo URLs to crisp full resolution while keeping
     * Metahub `/logo/medium/` directly (verified byte-identical 800x310 PNG to `/logo/large/`,
     * avoiding unnecessary cache fragmentation or mobile 404 stalls).
     */
    fun upgradeLogo(url: String?): String? {
        val trimmed = url?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val lower = trimmed.lowercase()
        if ("images.metahub.space/logo/medium/" in lower || "live.metahub.space/logo/medium/" in lower) {
            return trimmed
        }
        return upgrade(
            trimmed,
            preferHighResBackdrop = true,
            preferOriginalBackdrop = true,
        )
    }
}
