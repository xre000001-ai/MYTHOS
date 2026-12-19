package app.mythos.core.designsystem.components

/**
 * Pure-Kotlin CDN image URL upgrader & framing classifier.
 * Prevents low-resolution thumbnails from being stretched across landscape heroes / tablets,
 * and flags portrait artwork placed inside wide landscape viewports so callers can fit cleanly
 * instead of over-zooming & chopping off the top.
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
            val currentWidth = Regex("""/w(\d+)/""").find(lower)?.groupValues?.get(1)?.toIntOrNull() ?: 0
            val targetSize = if (preferHighResBackdrop) "w1280" else "w780"
            val minDesired = if (preferHighResBackdrop) 1280 else 780
            if (currentWidth in 1 until minDesired) {
                return tmdbSizeRegex.replaceFirst(trimmed, "$1$targetSize/")
            }
        }

        return trimmed
    }

    /**
     * Returns true when an image with natural size (imgW x imgH) should be rendered with
     * ContentScale.Fit over an ambient backdrop rather than hyper-zoomed ContentScale.Crop.
     *
     * Protects two cases users see in landscape:
     * 1. Portrait poster (ratio ~0.67) inside a landscape container (ratio >= 1.25) -> avoids 2.6x-4.2x zoom!
     * 2. Extreme aspect mismatch (containerRatio / imageRatio > maxCropRatio) -> avoids slicing off heads/titles!
     */
    fun shouldFitInsteadOfCrop(
        imageWidth: Int,
        imageHeight: Int,
        containerWidth: Int,
        containerHeight: Int,
        maxCropRatio: Float = 2.0f,
    ): Boolean {
        if (imageWidth <= 0 || imageHeight <= 0 || containerWidth <= 0 || containerHeight <= 0) {
            return false
        }
        val imgRatio = imageWidth.toFloat() / imageHeight.toFloat()
        val boxRatio = containerWidth.toFloat() / containerHeight.toFloat()
        val isPortraitInLandscape = imgRatio < 1.12f && boxRatio >= 1.22f
        if (isPortraitInLandscape) return true
        val distortion = if (boxRatio > imgRatio) boxRatio / imgRatio else imgRatio / boxRatio
        return distortion > maxCropRatio
    }

    /**
     * Returns true when an image URL clearly points to a portrait poster path (before bitmap loads).
     */
    fun looksLikePosterUrl(url: String?): Boolean {
        val lower = url?.lowercase() ?: return false
        return "/poster/" in lower && "/background/" !in lower
    }
}
