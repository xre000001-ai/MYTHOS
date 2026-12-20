package app.mythos.core.network

import app.mythos.core.model.DohProvider
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.Dns
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.dnsoverhttps.DnsOverHttps
import java.net.InetAddress
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

/**
 * Runtime-switchable DNS-over-HTTPS router shared by Ktor, Coil, and Media3 ExoPlayer.
 * Changes take effect immediately on new connections without restarting the app.
 */
@Singleton
object DynamicDohResolver : Dns {
    @Volatile
    private var activeProvider: DohProvider = DohProvider.SYSTEM

    @Volatile
    private var activeDelegate: Dns = Dns.SYSTEM

    private val bootstrapClient = OkHttpClient.Builder()
        .connectionPool(ConnectionPool(2, 1, TimeUnit.MINUTES))
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .build()

    fun setProvider(provider: DohProvider) {
        if (provider == activeProvider) return
        activeProvider = provider
        activeDelegate = if (provider == DohProvider.SYSTEM || provider.endpointUrl.isBlank()) {
            Dns.SYSTEM
        } else {
            runCatching {
                DnsOverHttps.Builder()
                    .client(bootstrapClient)
                    .url(provider.endpointUrl.toHttpUrl())
                    .build()
            }.getOrDefault(Dns.SYSTEM)
        }
    }

    override fun lookup(hostname: String): List<InetAddress> =
        runCatching { activeDelegate.lookup(hostname) }
            .getOrElse { Dns.SYSTEM.lookup(hostname) }
}

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {

    @Provides
    @Singleton
    fun provideJson(): Json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    @Provides
    @Singleton
    fun provideOkHttpClient(): OkHttpClient {
        val dispatcher = Dispatcher().apply {
            maxRequests = 64
            maxRequestsPerHost = 12
        }
        return OkHttpClient.Builder()
            .dns(DynamicDohResolver)
            .dispatcher(dispatcher)
            .connectionPool(ConnectionPool(10, 2, TimeUnit.MINUTES))
            .retryOnConnectionFailure(true)
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    @Provides
    @Singleton
    fun provideHttpClient(okHttpClient: OkHttpClient, json: Json): HttpClient = HttpClient(OkHttp) {
        engine {
            preconfigured = okHttpClient
        }
        install(ContentNegotiation) {
            json(json)
        }
    }
}
