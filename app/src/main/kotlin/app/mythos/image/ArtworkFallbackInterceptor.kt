package app.mythos.image

import android.util.Log
import app.mythos.core.designsystem.components.MythosImageExtras
import coil3.intercept.Interceptor
import coil3.request.ErrorResult
import coil3.request.ImageResult
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import javax.net.ssl.SSLException

/**
 * Resilient Coil image fallback pipeline (matching official NuvioTV's CustomPosterFallbackInterceptor
 * + official NuvioTV/NuvioMobile's Cloudflare-backed `wsrv.nl` image CDN proxy pattern):
 * - Intercepts failed image loads (`ErrorResult`) without blank Compose flashes.
 * - Consumes caller-supplied fallback URLs (`MythosImageExtras.FALLBACK_URLS_KEY`).
 * - Rewrites Metahub `/large/` -> `/medium/`, `images.metahub.space` -> `live.metahub.space`,
 *   TMDB `/original/` -> `/w1280/` -> `/w780/`.
 * - When a known public artwork CDN (such as `image.tmdb.org` on BunnyCDN) is blocked or throws
 *   ConnectException / SocketTimeoutException / SSLException on the user's ISP, seamlessly routes
 *   that public image through Cloudflare-backed `wsrv.nl` (official NuvioTV/NuvioMobile pattern)
 *   and remembers the blocked host for 10 minutes so subsequent posters/backdrops/logos/cast load
 *   instantly without waiting on repeated timeouts.
 * - Never proxies private/LAN URLs, URLs with query params/tokens, or SVG files through `wsrv.nl`.
 */
class ArtworkFallbackInterceptor : Interceptor {

    companion object {
        private const val TRIED_URLS_KEY = "mythos_artwork_tried"
        private const val MAX_FALLBACK_HOPS = 3
        private const val BLOCKED_HOST_TTL_NS = 10L * 60L * 1_000_000_000L

        private val blockedHosts = ConcurrentHashMap<String, Long>()

        private val PROXY_ELIGIBLE_HOSTS = setOf(
            "image.tmdb.org",
            "images.tmdb.org",
            "media.themoviedb.org",
            "images.metahub.space",
            "live.metahub.space",
            "m.media-amazon.com",
            "image.myanimelist.net",
            "cdn.myanimelist.net",
            "media.kitsu.io",
            "artworks.thetvdb.com",
            "assets.fanart.tv",
        )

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

        fun clearBlockedHosts() {
            blockedHosts.clear()
        }

        private val httpStatusRegex = Regex("""\bHTTP\s+(\d{3})\b""", RegexOption.IGNORE_CASE)

        private fun isNetworkOrTlsFailure(t: Throwable): Boolean {
            var cur: Throwable? = t
            repeat(4) {
                when (cur) {
                    null -> return false
                    is ConnectException,
                    is SocketTimeoutException,
                    is UnknownHostException,
                    is SSLException -> return true
                }
                cur = cur?.cause
            }
            return false
        }

        private fun extractHttpStatusCode(t: Throwable): Int? {
            var cur: Throwable? = t
            repeat(4) {
                if (cur == null) return null
                runCatching {
                    val responseObj = cur!!.javaClass.getMethod("getResponse").invoke(cur)
                    val code = responseObj?.javaClass?.getMethod("getCode")?.invoke(responseObj) as? Int
                    if (code != null && code in 100..599) return code
                }
                val m = httpStatusRegex.find(cur!!.message.orEmpty())
                if (m != null) {
                    return m.groupValues[1].toIntOrNull()
                }
                cur = cur?.cause
            }
            return null
        }

        private fun isMissingOrDecodeFailure(t: Throwable): Boolean {
            val status = extractHttpStatusCode(t)
            if (status != null) {
                return status == 403 || status == 404 || status == 410 || status == 415
            }
            var cur: Throwable? = t
            repeat(4) {
                if (cur == null) return false
                val name = cur!!.javaClass.simpleName.lowercase()
                val msg = cur!!.message.orEmpty().lowercase()
                if ("decode" in name || "decode" in msg || "bitmap" in msg || "unrecognized" in msg) {
                    return true
                }
                cur = cur?.cause
            }
            return false
        }

        private fun extractHost(url: String): String? {
            val afterScheme = url.substringAfter("://", "")
            if (afterScheme.isEmpty()) return null
            val authority = afterScheme.substringBefore('/').substringBefore('?').substringBefore('#')
            if (authority.isEmpty() || '@' in authority) return null
            return authority.substringBefore(':').lowercase()
        }

        private fun isProxyEligible(url: String): Boolean {
            if (!url.startsWith("https://", ignoreCase = true)) return false
            if ('?' in url || '#' in url) return false
            if (url.lowercase().endsWith(".svg")) return false
            val host = extractHost(url) ?: return false
            return host in PROXY_ELIGIBLE_HOSTS
        }

        private fun toCloudflareProxyUrl(url: String): String {
            val encoded = URLEncoder.encode(url, "UTF-8")
            val lower = url.lowercase()
            val isLossyOrExtensionlessPhoto = lower.endsWith(".jpg") ||
                lower.endsWith(".jpeg") ||
                ("metahub.space/" in lower && ("/background/" in lower || "/poster/" in lower) && !lower.endsWith(".png") && !lower.endsWith(".webp"))
            return if (isLossyOrExtensionlessPhoto) {
                "https://wsrv.nl/?url=$encoded&q=95"
            } else {
                "https://wsrv.nl/?url=$encoded"
            }
        }
    }

    override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
        var currentChain = chain
        val initialUrl = (currentChain.request.data as? String)?.trim().orEmpty()
        val initialHost = if (initialUrl.isNotEmpty()) extractHost(initialUrl) else null
        val now = System.nanoTime()

        // Fast-path: if this public CDN host recently failed with a network/TLS block on the current
        // network, route straight through Cloudflare `wsrv.nl` to avoid stalling every image on timeouts.
        if (initialHost != null && isProxyEligible(initialUrl)) {
            val blockedUntil = blockedHosts[initialHost]
            if (blockedUntil != null && blockedUntil > now) {
                val proxied = toCloudflareProxyUrl(initialUrl)
                val nextExtras = currentChain.request.memoryCacheKeyExtras.toMutableMap().apply {
                    put(TRIED_URLS_KEY, "$initialUrl\n$proxied")
                }
                val fastReq = currentChain.request.newBuilder()
                    .data(proxied)
                    .memoryCacheKey(null as String?)
                    .diskCacheKey(null)
                    .memoryCacheKeyExtras(nextExtras)
                    .build()
                currentChain = currentChain.withRequest(fastReq)
            } else if (blockedUntil != null) {
                blockedHosts.remove(initialHost)
            }
        }

        var result = currentChain.proceed()
        var hops = 0

        while (result is ErrorResult && hops < MAX_FALLBACK_HOPS) {
            val request = currentChain.request
            val currentUrl = (request.data as? String)?.trim().orEmpty()
            if (currentUrl.isEmpty()) return result

            val failedHost = extractHost(currentUrl)
            val isNetOrTls = isNetworkOrTlsFailure(result.throwable)
            if (isNetOrTls && failedHost != null && failedHost in PROXY_ELIGIBLE_HOSTS) {
                blockedHosts[failedHost] = System.nanoTime() + BLOCKED_HOST_TTL_NS
            }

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

            val allowSizeDowngrade = isMissingOrDecodeFailure(result.throwable)
            val nextUrl = when {
                // On ISP/network/TLS blocks or transient HTTP errors (5xx/429/408), keep FULL original quality
                // via Cloudflare `wsrv.nl` instead of stepping down resolution on the addon URL.
                (isNetOrTls || !allowSizeDowngrade) && isProxyEligible(currentUrl) -> {
                    val proxied = toCloudflareProxyUrl(currentUrl)
                    if (proxied !in alreadyTried) {
                        proxied
                    } else if (explicitQueue.isNotEmpty()) {
                        explicitQueue.first()
                    } else {
                        deriveCdnFallback(currentUrl, alreadyTried, allowSizeDowngrade = false)
                    }
                }
                explicitQueue.isNotEmpty() -> explicitQueue.first()
                else -> deriveCdnFallback(currentUrl, alreadyTried, allowSizeDowngrade = allowSizeDowngrade)
            } ?: run {
                Log.w("MythosImg", "Image load failed (exhausted): $currentUrl -> ${result.throwable.javaClass.simpleName}: ${result.throwable.message}")
                return result
            }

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

    private fun deriveCdnFallback(
        url: String,
        tried: Set<String>,
        allowSizeDowngrade: Boolean,
    ): String? {
        if (metahubImagesHostRegex.containsMatchIn(url)) {
            val live = metahubImagesHostRegex.replaceFirst(url, "$1live.metahub.space/")
            if (live != url && live !in tried) return live
        }
        if (allowSizeDowngrade) {
            if (metahubLargeRegex.containsMatchIn(url)) {
                val medium = metahubLargeRegex.replaceFirst(url, "$1medium/")
                if (medium != url && medium !in tried) return medium
            }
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
        }
        if (isProxyEligible(url)) {
            val proxied = toCloudflareProxyUrl(url)
            if (proxied != url && proxied !in tried) return proxied
        }
        return null
    }
}
