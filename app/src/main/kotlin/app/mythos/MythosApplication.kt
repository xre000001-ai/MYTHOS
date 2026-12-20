package app.mythos

import android.app.Application
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.memory.MemoryCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.allowRgb565
import coil3.request.crossfade
import dagger.hilt.android.HiltAndroidApp
import okhttp3.OkHttpClient
import okio.Path.Companion.toOkioPath
import java.io.File
import javax.inject.Inject

@HiltAndroidApp
class MythosApplication : Application(), SingletonImageLoader.Factory {

    @Inject lateinit var okHttpClient: OkHttpClient

    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            .components {
                add(OkHttpNetworkFetcherFactory(callFactory = { okHttpClient }))
            }
            .memoryCache {
                MemoryCache.Builder()
                    .maxSizePercent(context, 0.22)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(File(context.cacheDir, "mythos_image_cache").toOkioPath())
                    .maxSizeBytes(150L * 1024L * 1024L)
                    .build()
            }
            // RGB_565 cuts RAM ~50% on opaque posters/backdrops; transparent title logos stay ARGB_8888 automatically.
            .allowRgb565(true)
            // Disable global crossfade so rapid flinging across 60/90/120Hz LazyRows/Grids recycles frames cleanly.
            .crossfade(false)
            .build()
}
