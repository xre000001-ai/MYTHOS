package app.mythos

import android.app.Application
import android.content.Context
import app.mythos.core.network.MythosConnectionPools
import app.mythos.core.network.TransientRetryInterceptor
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.memory.MemoryCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.CachePolicy
import coil3.request.allowRgb565
import coil3.request.crossfade
import dagger.hilt.android.HiltAndroidApp
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okio.Path.Companion.toOkioPath
import java.io.File
import java.util.concurrent.TimeUnit
import javax.inject.Inject

@HiltAndroidApp
class MythosApplication : Application(), SingletonImageLoader.Factory {

    @Inject lateinit var okHttpClient: OkHttpClient

    override fun onCreate() {
        super.onCreate()
        // Metadata cache is strictly session-only: purge any legacy persisted metadata files on startup
        // while preserving Coil's image disk cache and non-meta HTTP cache.
        purgePersistentMetadataCachesAsync(this)
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader {
        // Dedicated Dispatcher AND isolated ConnectionPool prevent slow addon image proxies
        // (e.g. Xperience /art/) from causing TCP/HTTP2 head-of-line blocking on /catalog/ or /meta/ JSON,
        // while keeping high enough per-host concurrency so hero backdrops & logos never starve behind posters.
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
        val imageClient = okHttpClient.newBuilder()
            .cache(null)
            .connectionPool(imagePool)
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .callTimeout(45, TimeUnit.SECONDS)
            .pingInterval(20, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .addInterceptor(imageHeaderInterceptor)
            .addInterceptor(TransientRetryInterceptor(maxRetries = 5))
            .dispatcher(
                Dispatcher().apply {
                    maxRequests = 64
                    maxRequestsPerHost = 12
                },
            )
            .build()
        return ImageLoader.Builder(context)
            .components {
                add(OkHttpNetworkFetcherFactory(callFactory = { imageClient }))
            }
            .memoryCache {
                MemoryCache.Builder()
                    // 15% cap prevents 256MB Android ART heap OOM during Hero + Video playback.
                    .maxSizePercent(context, 0.15)
                    .build()
            }
            .memoryCachePolicy(CachePolicy.ENABLED)
            // Keep Coil disk cache enabled (150 MB) so backdrops, logos, posters, and stills stay fast & reliable.
            .diskCache {
                DiskCache.Builder()
                    .directory(File(context.cacheDir, "mythos_image_cache").toOkioPath())
                    .maxSizeBytes(150L * 1024L * 1024L)
                    .build()
            }
            .diskCachePolicy(CachePolicy.ENABLED)
            .networkCachePolicy(CachePolicy.ENABLED)
            // Full 32-bit ARGB_8888 prevents 16-bit RGB_565 banding on dark cinematic posters, backdrops, and OLED displays.
            .allowRgb565(false)
            // Disable global crossfade so rapid flinging across 60/90/120Hz LazyRows/Grids recycles frames cleanly.
            .crossfade(false)
            .build()
    }

    companion object {
        private const val IMAGE_USER_AGENT = "MYTHOS/1.8.20 (Android; OkHttp)"
        private const val IMAGE_ACCEPT_HEADER = "image/avif,image/webp,image/png,image/jpeg,image/*;q=0.8,*/*;q=0.5"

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
