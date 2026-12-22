package app.mythos

import android.annotation.SuppressLint
import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.os.Build
import android.util.Log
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
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import okio.Path.Companion.toOkioPath
import java.io.File
import java.net.SocketTimeoutException
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLHandshakeException
import javax.net.ssl.SSLPeerUnverifiedException
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager

@HiltAndroidApp
class MythosApplication : Application(), SingletonImageLoader.Factory {

    companion object {
        @Volatile
        var allowUnverifiedImageTls: Boolean = true

        private val SENSITIVE_QUERY_KEYS = setOf(
            "api_key",
            "apikey",
            "token",
            "access_token",
            "password",
            "auth",
            "secret",
            "key",
            "sig",
            "signature",
        )
    }

    @Inject lateinit var okHttpClient: OkHttpClient

    @Volatile private var lastNetwork: Network? = null

    /**
     * Isolated, credential-free fallback client strictly for Coil image GETs (posters/backdrops/logos/cast)
     * when BOTH strict TLS verification AND encrypted DoH recovery (`1.1.1.1` / `8.8.8.8` / `9.9.9.9`) fail
     * with SSLPeerUnverifiedException / SSLHandshakeException (e.g. ISP/proxy middlebox or broken SNI).
     * Never used for APIs, TMDB API keys, Trakt, AniList, WebDAV, Jellyfin, or authenticated endpoints.
     */
    private val imageTlsFallbackClient: OkHttpClient by lazy { createImageTlsFallbackClient() }

    @SuppressLint("TrustAllX509TrustManager", "CustomX509TrustManager", "BadHostnameVerifier")
    private fun createImageTlsFallbackClient(): OkHttpClient {
        val trustAll = object : X509TrustManager {
            override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) = Unit
            override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) = Unit
            override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
        }
        val sslContext = SSLContext.getInstance("TLS").apply {
            init(null, arrayOf<TrustManager>(trustAll), SecureRandom())
        }
        return OkHttpClient.Builder()
            .cache(null)
            .dns(DynamicDohResolver)
            .dispatcher(
                Dispatcher().apply {
                    maxRequests = 16
                    maxRequestsPerHost = 8
                },
            )
            .sslSocketFactory(sslContext.socketFactory, trustAll)
            .hostnameVerifier { _, _ -> true }
            .followRedirects(true)
            .followSslRedirects(true)
            .retryOnConnectionFailure(true)
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .callTimeout(25, TimeUnit.SECONDS)
            .build()
    }

    private fun isSafePublicImageRequest(request: Request): Boolean {
        if (!request.method.equals("GET", ignoreCase = true)) return false
        if (!request.url.scheme.equals("https", ignoreCase = true)) return false
        if (request.header("Authorization") != null || request.header("Cookie") != null) return false
        return request.url.queryParameterNames.none { it.lowercase() in SENSITIVE_QUERY_KEYS }
    }

    private fun stripSensitiveHeadersForFallback(request: Request): Request {
        val builder = Request.Builder().url(request.url).get()
        request.header("Accept")?.let { builder.header("Accept", it) }
        request.header("User-Agent")?.let { builder.header("User-Agent", it) }
        return builder.build()
    }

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
        // Dedicated Dispatcher on v1.8.15's proven okHttpClient so poster bursts never starve addon/meta JSON
        // while keeping the warm ConnectionPool, DynamicDohResolver, and SslHostRecoveryInterceptor.
        // Disable OkHttp disk cache here so Coil's 200MB DiskCache handles images and the 50MB HTTP
        // disk cache stays strictly reserved for addon manifest/catalog/meta/subtitle JSON.
        val imageTlsFallbackInterceptor = Interceptor { chain ->
            val req = chain.request()
            try {
                chain.proceed(req)
            } catch (err: SSLPeerUnverifiedException) {
                if (!allowUnverifiedImageTls || !isSafePublicImageRequest(req)) throw err
                Log.w("MythosTls", "Image-only TLS fallback for ${req.url.host}: ${err.message}")
                imageTlsFallbackClient.newCall(stripSensitiveHeadersForFallback(req)).execute()
            } catch (err: SSLHandshakeException) {
                if (!allowUnverifiedImageTls || !isSafePublicImageRequest(req)) throw err
                Log.w("MythosTls", "Image-only TLS fallback for ${req.url.host}: ${err.message}")
                imageTlsFallbackClient.newCall(stripSensitiveHeadersForFallback(req)).execute()
            }
        }
        val imageClientBuilder = okHttpClient.newBuilder()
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
        // Place image-only TLS fallback OUTERMOST so strict TLS + SslHostRecoveryInterceptor DoH retry
        // always run first before ever invoking the credential-free image fallback client.
        imageClientBuilder.interceptors().add(0, imageTlsFallbackInterceptor)
        val imageClient = imageClientBuilder.build()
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
