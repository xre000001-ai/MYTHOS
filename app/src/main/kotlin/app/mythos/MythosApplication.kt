package app.mythos

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.os.Build
import app.mythos.core.network.DynamicDohResolver
import app.mythos.image.ArtworkFallbackInterceptor
import app.mythos.image.StaleWhileRevalidateCacheStrategy
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.annotation.ExperimentalCoilApi
import coil3.disk.DiskCache
import coil3.gif.AnimatedImageDecoder
import coil3.gif.GifDecoder
import coil3.memory.MemoryCache
import coil3.network.ConnectivityChecker
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.allowHardware
import coil3.request.allowRgb565
import coil3.request.crossfade
import coil3.svg.SvgDecoder
import dagger.hilt.android.HiltAndroidApp
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import okio.Path.Companion.toOkioPath
import java.io.File
import java.net.SocketTimeoutException
import java.util.concurrent.TimeUnit
import javax.inject.Inject

@HiltAndroidApp
class MythosApplication : Application(), SingletonImageLoader.Factory {

    @Inject lateinit var okHttpClient: OkHttpClient

    @Volatile private var lastNetwork: Network? = null

    override fun onCreate() {
        super.onCreate()
        // Flush stale DNS cache only when the default Network handle actually switches (Wi-Fi <-> Mobile <-> VPN),
        // without evicting healthy live ConnectionPool sockets.
        runCatching {
            val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            cm?.registerDefaultNetworkCallback(
                object : ConnectivityManager.NetworkCallback() {
                    override fun onAvailable(network: Network) {
                        val prev = lastNetwork
                        lastNetwork = network
                        if (prev != null && prev != network) {
                            DynamicDohResolver.clearCache()
                        }
                    }

                    override fun onLost(network: Network) {
                        if (lastNetwork == network) {
                            DynamicDohResolver.clearCache()
                        }
                    }
                },
            )
        }
    }

    @OptIn(ExperimentalCoilApi::class)
    override fun newImageLoader(context: PlatformContext): ImageLoader {
        // Dedicated Dispatcher on v1.8.15's proven okHttpClient (default SocketFactory, no H2
        // pingInterval, no NetworkChangeMonitor) so poster bursts never starve addon/meta JSON
        // while keeping the warm ConnectionPool and DynamicDohResolver.
        // Disable OkHttp disk cache here so Coil's 150MB DiskCache handles images and the 40MB HTTP
        // disk cache stays strictly reserved for addon manifest/catalog/meta/subtitle JSON.
        val imageClient = okHttpClient.newBuilder()
            .cache(null)
            .dispatcher(
                Dispatcher().apply {
                    maxRequests = 32
                    maxRequestsPerHost = 16
                },
            )
            // Official NuvioTV 1-time SocketTimeoutException retry for flaky mobile/CDN image loads.
            .addInterceptor { chain ->
                try {
                    chain.proceed(chain.request())
                } catch (_: SocketTimeoutException) {
                    chain.withConnectTimeout(10, TimeUnit.SECONDS)
                        .withReadTimeout(15, TimeUnit.SECONDS)
                        .proceed(chain.request())
                }
            }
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
                        // Never emit phantom HTTP 504 only-if-cached on app resume / VPN / Private DNS flaps
                        // where ConnectivityManager.getNetworkCapabilities() briefly returns null.
                        connectivityChecker = { ConnectivityChecker.ONLINE },
                    ),
                )
            }
            .memoryCache {
                MemoryCache.Builder()
                    // Keep v1.8.15 OOM-safe 15% cap during Hero + Video playback.
                    .maxSizePercent(context, 0.15)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(File(context.cacheDir, "mythos_image_cache").toOkioPath())
                    // Match official NuvioTV 200 MB image disk cache.
                    .maxSizeBytes(200L * 1024L * 1024L)
                    .build()
            }
            // Keep hardware bitmaps enabled (v1.8.15 OOM-safe baseline) and 32-bit ARGB_8888 quality.
            .allowHardware(true)
            .allowRgb565(false)
            // Disable global crossfade so rapid flinging across 60/90/120Hz LazyRows/Grids recycles frames cleanly.
            .crossfade(false)
            .build()
    }
}
