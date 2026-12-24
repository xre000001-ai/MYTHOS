package app.mythos.image

import coil3.ImageLoader
import coil3.annotation.ExperimentalCoilApi
import coil3.network.CacheStrategy
import coil3.network.NetworkHeaders
import coil3.network.NetworkRequest
import coil3.network.NetworkResponse
import coil3.network.cachecontrol.CacheControlCacheStrategy
import coil3.request.Options
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.ConcurrentHashMap

/**
 * Exact NuvioTV `StaleWhileRevalidateCacheStrategy` port (Coil 3.0.4):
 * - Fresh disk cache -> serve immediately.
 * - Stale disk cache (valid 2xx image, not `no-store`) -> serve immediately with zero blank flash,
 *   and quietly revalidate in the background on a dedicated dispatcher ONLY when ETag or
 *   Last-Modified is present (10-minute cooldown).
 * - Never caches non-2xx, 0-byte, or non-image bodies (e.g. HTML error pages / JSON envelopes).
 * - Background 200 OK evicts cache entries ONLY when ETag or Last-Modified actually changed.
 */
@OptIn(ExperimentalCoilApi::class)
class StaleWhileRevalidateCacheStrategy(
    private val revalidationClient: () -> OkHttpClient,
    private val imageLoaderProvider: () -> ImageLoader,
) : CacheStrategy {

    companion object {
        private const val REVALIDATION_COOLDOWN_MS = 10L * 60L * 1_000L
        private const val REVALIDATION_MAX_REQUESTS = 8
        private val revalidatingUrls = ConcurrentHashMap.newKeySet<String>()
        private val revalidatedAt = ConcurrentHashMap<String, Long>()
    }

    private val revalidationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val delegate = CacheControlCacheStrategy()
    private val revalidationDispatcher = Dispatcher().apply {
        maxRequests = REVALIDATION_MAX_REQUESTS
        maxRequestsPerHost = REVALIDATION_MAX_REQUESTS
    }

    @Volatile
    private var quietClient: OkHttpClient? = null

    override suspend fun read(
        cacheResponse: NetworkResponse,
        networkRequest: NetworkRequest,
        options: Options,
    ): CacheStrategy.ReadResult {
        if (!isValidCachedImageResponse(cacheResponse.code, cacheResponse.headers)) {
            return CacheStrategy.ReadResult(networkRequest)
        }
        val delegateResult = delegate.read(cacheResponse, networkRequest, options)
        if (delegateResult.response != null) return delegateResult

        val cacheControl = cacheResponse.headers["cache-control"]?.lowercase().orEmpty()
        if ("no-store" in cacheControl) {
            return delegateResult
        }

        if (cachedResponseCanRevalidate(
                cacheResponse.headers["etag"],
                cacheResponse.headers["last-modified"],
            )
        ) {
            val url = networkRequest.url
            val lastRevalidated = revalidatedAt[url]
            val now = System.currentTimeMillis()
            if (lastRevalidated == null || (now - lastRevalidated) > REVALIDATION_COOLDOWN_MS) {
                scheduleBackgroundRevalidation(url, cacheResponse)
            }
        }
        return CacheStrategy.ReadResult(cacheResponse)
    }

    override suspend fun write(
        cacheResponse: NetworkResponse?,
        networkRequest: NetworkRequest,
        networkResponse: NetworkResponse,
        options: Options,
    ): CacheStrategy.WriteResult {
        if (!isValidCachedImageResponse(networkResponse.code, networkResponse.headers)) {
            return CacheStrategy.WriteResult.DISABLED
        }
        return delegate.write(cacheResponse, networkRequest, networkResponse, options)
    }

    private fun quietRevalidationClient(): OkHttpClient {
        quietClient?.let { return it }
        return synchronized(this) {
            quietClient ?: revalidationClient().newBuilder()
                .dispatcher(revalidationDispatcher)
                .build()
                .also { quietClient = it }
        }
    }

    private fun scheduleBackgroundRevalidation(url: String, cachedResponse: NetworkResponse) {
        if (!revalidatingUrls.add(url)) return

        revalidationScope.launch {
            try {
                val requestBuilder = Request.Builder().url(url)
                cachedResponse.headers["etag"]?.let {
                    requestBuilder.addHeader("If-None-Match", it)
                }
                cachedResponse.headers["last-modified"]?.let {
                    requestBuilder.addHeader("If-Modified-Since", it)
                }

                quietRevalidationClient().newCall(requestBuilder.build()).execute().use { response ->
                    if (classifyRevalidationResponse(
                            cachedEtag = cachedResponse.headers["etag"],
                            cachedLastModified = cachedResponse.headers["last-modified"],
                            responseCode = response.code,
                            responseEtag = response.header("ETag"),
                            responseLastModified = response.header("Last-Modified"),
                        ) == StaleRevalidationResult.Changed
                    ) {
                        evictFromDiskCache(url)
                        evictFromMemoryCache(url)
                    }
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
            } finally {
                revalidatingUrls.remove(url)
                revalidatedAt[url] = System.currentTimeMillis()
            }
        }
    }

    private fun evictFromMemoryCache(url: String) {
        runCatching {
            val memoryCache = imageLoaderProvider().memoryCache ?: return
            memoryCache.keys
                .filter { it.key.contains(url) }
                .forEach { memoryCache.remove(it) }
        }
    }

    private fun evictFromDiskCache(url: String) {
        runCatching {
            val diskCache = imageLoaderProvider().diskCache ?: return
            val exists = diskCache.openSnapshot(url)?.use { true } == true
            if (exists) diskCache.remove(url)
        }
    }
}

internal fun isValidCachedImageResponse(code: Int, headers: NetworkHeaders): Boolean {
    if (code !in 200..299) return false
    val contentType = headers["content-type"]?.trim()?.lowercase().orEmpty()
    if (contentType.startsWith("text/html") ||
        contentType.startsWith("text/plain") ||
        contentType.startsWith("application/json") ||
        contentType.startsWith("application/xml") ||
        contentType.startsWith("text/xml")
    ) {
        return false
    }
    val contentLength = headers["content-length"]?.trim()?.toLongOrNull()
    return contentLength != 0L
}

internal fun cachedResponseCanRevalidate(etag: String?, lastModified: String?): Boolean =
    !etag.isNullOrBlank() || !lastModified.isNullOrBlank()

internal enum class StaleRevalidationResult {
    Unchanged,
    Changed,
}

internal fun classifyRevalidationResponse(
    cachedEtag: String?,
    cachedLastModified: String?,
    responseCode: Int,
    responseEtag: String?,
    responseLastModified: String?,
): StaleRevalidationResult {
    if (responseCode == 304 || responseCode !in 200..299) {
        return StaleRevalidationResult.Unchanged
    }
    val cachedTag = cachedEtag?.takeIf { it.isNotBlank() }
    val newTag = responseEtag?.takeIf { it.isNotBlank() }
    if (cachedTag != null && newTag != null) {
        return if (cachedTag == newTag) {
            StaleRevalidationResult.Unchanged
        } else {
            StaleRevalidationResult.Changed
        }
    }
    val cachedModified = cachedLastModified?.takeIf { it.isNotBlank() }
    val newModified = responseLastModified?.takeIf { it.isNotBlank() }
    if (cachedTag == null && cachedModified != null && newModified != null) {
        return if (cachedModified == newModified) {
            StaleRevalidationResult.Unchanged
        } else {
            StaleRevalidationResult.Changed
        }
    }
    return StaleRevalidationResult.Unchanged
}
