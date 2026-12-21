package app.mythos

import android.app.ActivityManager
import android.app.Application
import android.content.Context
import android.os.Build
import app.mythos.core.network.DynamicDohResolver
import app.mythos.core.network.MythosConnectionPools
import app.mythos.core.network.isRetryableHttpStatus
import app.mythos.core.network.isTransientTransportFailure
import app.mythos.image.ArtworkFallbackInterceptor
import app.mythos.image.NoDelaySocketFactory
import app.mythos.image.StaleWhileRevalidateCacheStrategy
import app.mythos.image.imageConnectivityChecker
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.annotation.ExperimentalCoilApi
import coil3.bitmapFactoryMaxParallelism
import coil3.disk.DiskCache
import coil3.gif.AnimatedImageDecoder
import coil3.gif.GifDecoder
import coil3.memory.MemoryCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.CachePolicy
import coil3.request.allowHardware
import coil3.request.allowRgb565
import coil3.request.crossfade
import coil3.size.Precision
import coil3.svg.SvgDecoder
import dagger.hilt.android.HiltAndroidApp
import okhttp3.CacheControl
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Response
import okio.Path.Companion.toOkioPath
import java.io.File
import java.io.IOException
import java.net.SocketTimeoutException
import java.util.concurrent.TimeUnit

@HiltAndroidApp
class MythosApplication : Application(), SingletonImageLoader.Factory {

    override fun onCreate() {
        super.onCreate()
        // Metadata cache is strictly session-only: purge any legacy persisted metadata files on startup
        // while preserving Coil's image disk cache and non-meta HTTP cache.
        purgePersistentMetadataCachesAsync(this)
    }

    @OptIn(ExperimentalCoilApi::class)
    override fun newImageLoader(context: PlatformContext): ImageLoader {
        // Standalone image OkHttpClient matching official NuvioTV:
        // - Does NOT inherit API client's MetaNoCache* interceptors or pingInterval.
        // - Disables Nagle's algorithm (NoDelaySocketFactory) for faster first-frame TLS requests.
        // - Uses IPv4-first DynamicDohResolver so broken dual-stack IPv6 routes never stall.
        // - Fast timeouts + compact non-evicting retry so a single bad poster NEVER drops healthy
        //   HTTP/2 sockets for hero backdrops & logos or hangs for minutes before fallback runs.
        val imagePool = MythosConnectionPools.registerImagePool(ConnectionPool(16, 2, TimeUnit.MINUTES))
        val imageHeaderInterceptor = Interceptor { chain ->
            val req = chain.request()
            val builder = req.newBuilder()
            if (req.header("User-Agent") == null) {
                builder.header("User-Agent", IMAGE_USER_AGENT)
            }
            if (req.header("Accept") == null) {
                builder.header("Accept", IMAGE_ACCEPT_HEADER)
            }
            chain.proceed(builder.build())
        }
        val imageClient = OkHttpClient.Builder()
            .cache(null)
            .dns(DynamicDohResolver)
            .socketFactory(NoDelaySocketFactory)
            .connectionPool(imagePool)
            .dispatcher(
                Dispatcher().apply {
                    maxRequests = 32
                    maxRequestsPerHost = 16
                },
            )
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .writeTimeout(10, TimeUnit.SECONDS)
            .callTimeout(18, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .followRedirects(true)
            .followSslRedirects(true)
            .addInterceptor(imageHeaderInterceptor)
            .addInterceptor(ImageRetryInterceptor(maxRetries = 2))
            .build()

        val imageLoaderRef: () -> ImageLoader = { SingletonImageLoader.get(this) }

        return ImageLoader.Builder(context)
            .components {
                add(ArtworkFallbackInterceptor())
                if (Build.VERSION.SDK_INT >= 28) {
                    add(AnimatedImageDecoder.Factory())
                } else {
                    add(GifDecoder.Factory())
                }
                add(SvgDecoder.Factory())
                add(
                    OkHttpNetworkFetcherFactory(
                        callFactory = { imageClient },
                        cacheStrategy = {
                            StaleWhileRevalidateCacheStrategy(
                                revalidationClient = { imageClient },
                                imageLoaderProvider = imageLoaderRef,
                            )
                        },
                        connectivityChecker = ::imageConnectivityChecker,
                    ),
                )
            }
            .memoryCache {
                // Exact NuvioTV RAM-tiered MemoryCache sizing (avoids evicting hero backdrops/logos on modern phones).
                val activityManager = getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
                val memoryInfo = ActivityManager.MemoryInfo()
                activityManager?.getMemoryInfo(memoryInfo)
                val totalRamMb = memoryInfo.totalMem / (1024L * 1024L)
                val cachePercent = when {
                    totalRamMb in 1L..2048L -> 0.15
                    totalRamMb in 2049L..3072L -> 0.20
                    else -> 0.25
                }
                MemoryCache.Builder()
                    .maxSizePercent(context, cachePercent)
                    .build()
            }
            .memoryCachePolicy(CachePolicy.ENABLED)
            // Exact NuvioTV 200 MB disk cache for backdrops, title graphics, posters, and stills.
            .diskCache {
                DiskCache.Builder()
                    .directory(File(context.cacheDir, "mythos_image_cache").toOkioPath())
                    .maxSizeBytes(200L * 1024L * 1024L)
                    .build()
            }
            .diskCachePolicy(CachePolicy.ENABLED)
            .networkCachePolicy(CachePolicy.ENABLED)
            .precision(Precision.INEXACT)
            // Exact NuvioTV: software ARGB_8888 avoids GPU/blur/scrim glitches & black frames on Android 10-14 devices.
            .allowHardware(false)
            .allowRgb565(false)
            // Exact NuvioTV: cap parallel decodes so bursts of row posters never starve hero backdrop & logo decodes.
            .bitmapFactoryMaxParallelism(4)
            .crossfade(false)
            .build()
    }

    /**
     * Compact, non-evicting retry interceptor tailored for Coil images (NuvioTV parity):
     * - Never calls `pool.evictAll()` (so one dead URL never aborts healthy backdrop/logo downloads).
     * - Fails fast on HTTP 400/401/403/404/410, NXDOMAIN, and cert errors so `ArtworkFallbackInterceptor`
     *   immediately switches to alternate URLs (`/medium/`, `live.metahub.space`, `/w1280/`, poster).
     * - Gives transient HTTP codes, HTTP-200 non-image/0-byte bodies, and socket timeouts quick retries.
     */
    private class ImageRetryInterceptor(
        private val maxRetries: Int = 2,
    ) : Interceptor {
        override fun intercept(chain: Interceptor.Chain): Response {
            val baseRequest = chain.request()
            val call = chain.call()
            var attempt = 0
            while (true) {
                val req = if (attempt > 0) {
                    baseRequest.newBuilder()
                        .cacheControl(CacheControl.FORCE_NETWORK)
                        .build()
                } else {
                    baseRequest
                }
                val attemptChain = if (attempt > 0) {
                    chain
                        .withConnectTimeout(4, TimeUnit.SECONDS)
                        .withReadTimeout(6, TimeUnit.SECONDS)
                } else {
                    chain
                }
                var response: Response? = null
                try {
                    response = attemptChain.proceed(req)
                    val code = response.code
                    val badImageBody = code == 200 && isInvalidImageResponse(response)
                    val shouldRetry = attempt < maxRetries && !call.isCanceled() &&
                        (badImageBody || (code != 429 && isRetryableHttpStatus(code)) || isShortRetry429(code, response))
                    if (!shouldRetry) return response
                    response.close()
                    if (!sleepInterruptibly(call, jitteredDelay(RETRY_DELAYS_MS.getOrElse(attempt) { 800L }))) {
                        throw IOException("Canceled during image retry")
                    }
                    attempt += 1
                } catch (e: SocketTimeoutException) {
                    response?.close()
                    if (call.isCanceled() || attempt >= maxRetries) throw e
                    if (!sleepInterruptibly(call, jitteredDelay(RETRY_DELAYS_MS.getOrElse(attempt) { 600L }))) throw e
                    attempt += 1
                } catch (e: IOException) {
                    response?.close()
                    if (call.isCanceled() || attempt >= maxRetries || !isTransientTransportFailure(e)) {
                        throw e
                    }
                    if (!sleepInterruptibly(call, jitteredDelay(RETRY_DELAYS_MS.getOrElse(attempt) { 800L }))) throw e
                    attempt += 1
                }
            }
        }

        private fun isShortRetry429(code: Int, response: Response): Boolean {
            if (code != 429) return false
            val retryAfterSec = response.header("Retry-After")?.trim()?.toLongOrNull() ?: return true
            return retryAfterSec in 0L..2L
        }

        private fun isInvalidImageResponse(response: Response): Boolean {
            val contentType = response.header("Content-Type")?.trim()?.lowercase().orEmpty()
            if (contentType.startsWith("text/html") ||
                contentType.startsWith("text/plain") ||
                contentType.startsWith("application/json") ||
                contentType.startsWith("application/xml") ||
                contentType.startsWith("text/xml")
            ) {
                return true
            }
            val contentLength = response.header("Content-Length")?.trim()?.toLongOrNull()
            return contentLength == 0L
        }

        private fun jitteredDelay(baseMs: Long): Long {
            val factor = 0.85 + Math.random() * 0.30
            return (baseMs * factor).toLong().coerceAtLeast(150L)
        }

        private fun sleepInterruptibly(call: okhttp3.Call, delayMs: Long): Boolean {
            var remaining = delayMs
            while (remaining > 0L) {
                if (call.isCanceled()) return false
                val slice = minOf(remaining, 50L)
                try {
                    Thread.sleep(slice)
                } catch (_: InterruptedException) {
                    Thread.currentThread().interrupt()
                    return false
                }
                remaining -= slice
            }
            return !call.isCanceled()
        }

        private companion object {
            val RETRY_DELAYS_MS = longArrayOf(300L, 800L)
        }
    }

    companion object {
        private const val IMAGE_USER_AGENT = "MYTHOS/1.8.21 (Android; OkHttp)"
        private const val IMAGE_ACCEPT_HEADER =
            "image/avif,image/webp,image/svg+xml,image/png,image/jpeg,image/*;q=0.8,*/*;q=0.5"

        fun purgePersistentMetadataCachesAsync(context: Context) {
            val appContext = context.applicationContext
            Thread({ purgePersistentMetadataCaches(appContext) }, "mythos-meta-purge").apply {
                isDaemon = true
                start()
            }
        }

        fun purgePersistentMetadataCaches(context: Context) {
            runCatching {
                context.cacheDir.listFiles { file ->
                    file.name.startsWith("mythos_home_snapshot")
                }?.forEach { it.deleteRecursively() }
            }
            runCatching {
                val filesDir = context.filesDir
                listOf(
                    "mythos_origin_addons.json",
                    "mythos_origin_addons.json.tmp",
                ).forEach { name ->
                    val target = File(filesDir, name)
                    if (target.exists()) target.delete()
                }
            }
        }

        fun purgePersistentCaches(context: Context) {
            purgePersistentMetadataCaches(context)
            runCatching {
                val cacheDir = context.cacheDir
                listOf(
                    "mythos_http_cache",
                    "mythos_image_cache",
                    "mythos_subs",
                    "image_cache",
                ).forEach { name ->
                    val target = File(cacheDir, name)
                    if (target.exists()) target.deleteRecursively()
                }
                cacheDir.listFiles { file ->
                    file.name.contains("image_cache")
                }?.forEach { it.deleteRecursively() }
            }
        }
    }
}
