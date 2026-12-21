package app.mythos.core.designsystem.components

import coil3.Extras

/**
 * Shared Coil request keys for NuvioTV-style global fallback interception and
 * flicker-free in-place retry without tearing down Compose `AsyncImage` nodes.
 */
object MythosImageExtras {
    /** Newline-separated fallback URLs consumed by `ArtworkFallbackInterceptor` on `ErrorResult`. */
    const val FALLBACK_URLS_KEY = "mythos_artwork_fallbacks"

    /** Internal retry nonce: incrementing this re-triggers Coil in place while keeping `key(url)` stable. */
    val retryAttemptKey = Extras.Key<Int>(default = 0)

    fun encodeFallbacks(urls: List<String>, excludeUrl: String? = null): String? {
        val cleaned = urls
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.equals(excludeUrl?.trim(), ignoreCase = true) }
            .distinct()
        return cleaned.takeIf { it.isNotEmpty() }?.joinToString("\n")
    }
}
