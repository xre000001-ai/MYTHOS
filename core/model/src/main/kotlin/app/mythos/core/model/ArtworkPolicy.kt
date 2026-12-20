package app.mythos.core.model

/**
 * Shared artwork hygiene helpers used across parsing, metadata merging, Hero selection,
 * Stream Glass sheets, Continue Watching, Episodes, and Player overlays so portrait posters
 * are NEVER mistakenly promoted as widescreen backdrops when a real landscape backdrop exists.
 */
object ArtworkPolicy {
    private val imdbIdRegex = Regex("""(tt\d{5,10})""", RegexOption.IGNORE_CASE)
    private val tmdbAssetRegex = Regex(
        """https?://image\.tmdb\.org/t/p/(?:w\d+|original)/([^/?#]+)""",
        RegexOption.IGNORE_CASE,
    )
    private val amazonAssetRegex = Regex(
        """https?://m\.media-amazon\.com/images/M/([^._/?#]+)""",
        RegexOption.IGNORE_CASE,
    )

    fun extractImdbId(mediaId: String?): String? {
        val raw = mediaId?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return imdbIdRegex.find(raw)?.groupValues?.get(1)?.lowercase()
    }

    /**
     * Canonical image identity for CDNs that serve the exact same image at different widths
     * (e.g. TMDB `/w500/abc.jpg` vs `/w1280/abc.jpg`, Amazon `MV5Babc._V1_SX300.jpg` vs `SX1280`).
     * Distinct Metahub `/poster/` vs `/background/` paths intentionally stay unmapped so they never collide.
     */
    fun canonicalAssetKey(url: String?): String? {
        val clean = url?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        tmdbAssetRegex.find(clean)?.let { m ->
            return "tmdb:${m.groupValues[1].lowercase()}"
        }
        amazonAssetRegex.find(clean)?.let { m ->
            return "amazon:${m.groupValues[1].lowercase()}"
        }
        return null
    }

    fun isSameImage(urlA: String?, urlB: String?): Boolean {
        val a = urlA?.trim()?.takeIf { it.isNotEmpty() } ?: return false
        val b = urlB?.trim()?.takeIf { it.isNotEmpty() } ?: return false
        if (a.equals(b, ignoreCase = true)) return true
        val keyA = canonicalAssetKey(a) ?: return false
        val keyB = canonicalAssetKey(b) ?: return false
        return keyA == keyB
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
        if (isSameImage(clean, posterUrl)) return true
        val lower = clean.lowercase()
        return "/poster/" in lower ||
            "/posters/" in lower ||
            "/poster-" in lower ||
            "/poster_" in lower ||
            "/poster." in lower ||
            "_poster." in lower ||
            "-poster." in lower ||
            "poster-default" in lower ||
            "poster_images" in lower ||
            "poster_path" in lower
    }

    fun isLikelyBackdropUrl(url: String?, backdropUrl: String? = null): Boolean {
        val clean = url?.trim()?.takeIf { it.isNotEmpty() } ?: return false
        if (isSameImage(clean, backdropUrl)) return true
        val lower = clean.lowercase()
        return "/background/" in lower ||
            "/backgrounds/" in lower ||
            "/backdrop/" in lower ||
            "/backdrops/" in lower ||
            "/backdrop_" in lower ||
            "_backdrop." in lower ||
            "-backdrop." in lower ||
            "backdrop-default" in lower ||
            "moviebackground" in lower ||
            "showbackground" in lower ||
            "/fanart/" in lower ||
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

    /**
     * True for Metahub `/background/medium/` URLs which already serve crisp 1280x720–1920x1080
     * JPEGs (117–751 KB), avoiding 3–10x heavier 4K `/large/` downloads on compact tiles & sheets.
     */
    fun isMetahubMediumBackdrop(url: String?): Boolean {
        val lower = url?.trim()?.lowercase() ?: return false
        return ("images.metahub.space/background/medium/" in lower || "live.metahub.space/background/medium/" in lower)
    }
}
