package app.mythos.image

import app.mythos.core.designsystem.components.MythosImageExtras
import coil3.intercept.Interceptor
import coil3.request.ErrorResult
import coil3.request.ImageResult

/**
 * Exact NuvioTV `CustomPosterFallbackInterceptor` pattern generalized for backdrops, logos,
 * posters, and cast avatars:
 * - Intercepts failed image loads (`ErrorResult`) globally inside the Coil pipeline so Compose
 *   never needs to tear down `AsyncImage` or flash a blank frame during URL fallback.
 * - Consumes explicit caller-supplied fallback URLs (`MythosImageExtras.FALLBACK_URLS_KEY`),
 *   AND synthesizes safe CDN fallbacks for common Cinemeta/Metahub/TMDB failure patterns
 *   (e.g. Metahub `/large/` 404 -> `/medium/`, `images.metahub.space` -> `live.metahub.space`,
 *   TMDB `/original/` -> `/w1280/` -> `/w780/`).
 */
class ArtworkFallbackInterceptor : Interceptor {

    companion object {
        private const val TRIED_URLS_KEY = "mythos_artwork_tried"
        private const val MAX_FALLBACK_HOPS = 4

        private val metahubLargeRegex = Regex(
            """(https?://(?:images|live)\.metahub\.space/(?:poster|background|logo)/)large/""",
            RegexOption.IGNORE_CASE,
        )
        private val metahubImagesHostRegex = Regex(
            """^(https?://)images\.metahub\.space/""",
            RegexOption.IGNORE_CASE,
        )
        private val tmdbSizeRegex = Regex(
            """(https?://image\.tmdb\.org/t/p/)(original|w1280|w780)/""",
            RegexOption.IGNORE_CASE,
        )
    }

    override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
        var currentChain = chain
        var result = currentChain.proceed()
        var hops = 0

        while (result is ErrorResult && hops < MAX_FALLBACK_HOPS) {
            val request = currentChain.request
            val currentUrl = (request.data as? String)?.trim().orEmpty()
            if (currentUrl.isEmpty()) return result

            val alreadyTried = request.memoryCacheKeyExtras[TRIED_URLS_KEY]
                ?.split('\n')
                ?.map { it.trim() }
                ?.filter { it.isNotEmpty() }
                ?.toMutableSet()
                ?: mutableSetOf()
            alreadyTried.add(currentUrl)

            val explicitQueue = request.memoryCacheKeyExtras[MythosImageExtras.FALLBACK_URLS_KEY]
                ?.split('\n')
                ?.map { it.trim() }
                ?.filter { it.isNotEmpty() && it !in alreadyTried }
                .orEmpty()

            val nextUrl = explicitQueue.firstOrNull()
                ?: deriveCdnFallback(currentUrl, alreadyTried)
                ?: return result

            val remainingQueue = explicitQueue.dropWhile { it == nextUrl }.filter { it != nextUrl }
            val nextExtras = request.memoryCacheKeyExtras.toMutableMap().apply {
                remove(MythosImageExtras.FALLBACK_URLS_KEY)
                if (remainingQueue.isNotEmpty()) {
                    put(MythosImageExtras.FALLBACK_URLS_KEY, remainingQueue.joinToString("\n"))
                }
                put(TRIED_URLS_KEY, (alreadyTried + nextUrl).joinToString("\n"))
            }

            val fallbackRequest = request.newBuilder()
                .data(nextUrl)
                .memoryCacheKey(null as String?)
                .diskCacheKey(null)
                .memoryCacheKeyExtras(nextExtras)
                .build()

            currentChain = currentChain.withRequest(fallbackRequest)
            result = currentChain.proceed()
            hops += 1
        }

        return result
    }

    private fun deriveCdnFallback(url: String, tried: Set<String>): String? {
        // 1. Metahub /large/ frequently returns 404 for older/niche titles while /medium/ returns 200.
        if (metahubLargeRegex.containsMatchIn(url)) {
            val medium = metahubLargeRegex.replaceFirst(url, "$1medium/")
            if (medium != url && medium !in tried) return medium
        }
        // 2. Alternate Cinemeta Metahub host if images.metahub.space fails.
        if (metahubImagesHostRegex.containsMatchIn(url)) {
            val live = metahubImagesHostRegex.replaceFirst(url, "$1live.metahub.space/")
            if (live != url && live !in tried) return live
        }
        // 3. Step down TMDB oversized variants on 404/error.
        val tmdbMatch = tmdbSizeRegex.find(url)
        if (tmdbMatch != null) {
            val size = tmdbMatch.groupValues[2].lowercase()
            val nextSize = when (size) {
                "original" -> "w1280"
                "w1280" -> "w780"
                else -> null
            }
            if (nextSize != null) {
                val stepped = tmdbSizeRegex.replaceFirst(url, "$1$nextSize/")
                if (stepped != url && stepped !in tried) return stepped
            }
        }
        return null
    }
}
