package app.mythos.core.model

/**
 * Shared artwork hygiene helpers used across parsing, metadata merging, Hero selection,
 * Stream Glass sheets, and artwork rendering so portrait posters are NEVER mistakenly
 * promoted as widescreen backdrops when a real landscape backdrop exists.
 */
object ArtworkPolicy {
    private val imdbIdRegex = Regex("""(tt\d{5,10})""", RegexOption.IGNORE_CASE)

    fun extractImdbId(mediaId: String?): String? {
        val raw = mediaId?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return imdbIdRegex.find(raw)?.groupValues?.get(1)?.lowercase()
    }

    /**
     * RPDB free tier (`t0-free-rpdb`) returns HTTP 403 Forbidden for `backdrop-default`,
     * whereas paid keys or other addons return 200 OK.
     */
    fun isBrokenRpdbFreeBackdrop(url: String?): Boolean {
        val lower = url?.trim()?.lowercase() ?: return false
        return "api.ratingposterdb.com/t0-free-rpdb/" in lower && "backdrop-default" in lower
    }

    fun isLikelyPosterUrl(url: String?, posterUrl: String? = null): Boolean {
        val clean = url?.trim()?.takeIf { it.isNotEmpty() } ?: return true
        if (!posterUrl.isNullOrBlank() && clean.equals(posterUrl.trim(), ignoreCase = true)) return true
        val lower = clean.lowercase()
        return "/poster/" in lower ||
            "/posters/" in lower ||
            "/poster-" in lower ||
            "poster-default" in lower ||
            "poster_images" in lower ||
            "poster_path" in lower
    }

    fun isLikelyBackdropUrl(url: String?, backdropUrl: String? = null): Boolean {
        val clean = url?.trim()?.takeIf { it.isNotEmpty() } ?: return false
        if (!backdropUrl.isNullOrBlank() && clean.equals(backdropUrl.trim(), ignoreCase = true)) return true
        val lower = clean.lowercase()
        return "/background/" in lower ||
            "/backdrop/" in lower ||
            "/backdrops/" in lower ||
            "backdrop-default" in lower ||
            "cover_images" in lower
    }

    fun hasRealBackdrop(backdropUrl: String?, posterUrl: String? = null): Boolean {
        val clean = backdropUrl?.trim()?.takeIf { it.isNotEmpty() } ?: return false
        return !isLikelyPosterUrl(clean, posterUrl) && !isBrokenRpdbFreeBackdrop(clean)
    }

    /**
     * Fast `1280x720` Stremio/Metahub backdrop CDN fallback strictly for IMDb (`tt...`) titles
     * when the addon's own backdrop is missing, poster-like, portrait, or returns HTTP 403/404.
     * Always preferred over showing a portrait poster as a full-bleed Hero background.
     */
    fun metahubBackdropFallback(mediaId: String?): String? {
        val imdb = extractImdbId(mediaId) ?: return null
        return "https://images.metahub.space/background/medium/$imdb/img"
    }
}
