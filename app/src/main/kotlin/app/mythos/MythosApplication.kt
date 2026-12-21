package app.mythos

import android.app.Application
import app.mythos.core.network.MythosConnectionPools
import app.mythos.core.network.TransientRetryInterceptor
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.memory.MemoryCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.allowRgb565
import coil3.request.crossfade
import dagger.hilt.android.HiltAndroidApp
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import okio.Path.Companion.toOkioPath
import java.io.File
import java.util.concurrent.TimeUnit
import javax.inject.Inject

@HiltAndroidApp
class MythosApplication : Application(), SingletonImageLoader.Factory {

    @Inject lateinit var okHttpClient: OkHttpClient

    override fun newImageLoader(context: PlatformContext): ImageLoader {
        // Dedicated Dispatcher AND isolated ConnectionPool prevent uncached addon image proxies
        // (e.g. Xperience /art/) from causing TCP/HTTP2 head-of-line blocking on /catalog/ or /meta/ JSON,
        // while still sharing DynamicDohResolver and registering in MythosConnectionPools for Refresh resets.
        val imagePool = MythosConnectionPools.registerImagePool(ConnectionPool(8, 2, TimeUnit.MINUTES))
        val imageClient = okHttpClient.newBuilder()
            .cache(null)
            .connectionPool(imagePool)
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .callTimeout(40, TimeUnit.SECONDS)
            .addInterceptor(TransientRetryInterceptor(maxRetries = 4))
            .dispatcher(
                Dispatcher().apply {
                    maxRequests = 24
                    // Cap per-host image downloads at 4 so uncached addon image proxies (e.g. Xperience /art/)
                    // cannot overwhelm an origin while JSON traffic flows on its own API ConnectionPool.
                    maxRequestsPerHost = 4
                },
            )
            .build()
        return ImageLoader.Builder(context)
            .components {
                add(OkHttpNetworkFetcherFactory(callFactory = { imageClient }))
            }
            .memoryCache {
                MemoryCache.Builder()
                    // 15% cap prevents 256MB Android ART heap OOM during Hero + Video playback (matches Nuvio PR #7).
                    .maxSizePercent(context, 0.15)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(File(context.cacheDir, "mythos_image_cache").toOkioPath())
                    .maxSizeBytes(150L * 1024L * 1024L)
                    .build()
            }
            // Full 32-bit ARGB_8888 prevents 16-bit RGB_565 banding on dark cinematic posters, backdrops, and OLED displays.
            .allowRgb565(false)
            // Disable global crossfade so rapid flinging across 60/90/120Hz LazyRows/Grids recycles frames cleanly.
            .crossfade(false)
            .build()
    }
}
