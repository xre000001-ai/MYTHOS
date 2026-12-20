package app.mythos.core.network

import app.mythos.core.model.DohProvider
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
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
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

/**
 * Runtime-switchable DNS-over-HTTPS router shared by Ktor, Coil, and Media3 ExoPlayer.
 * - 5-minute thread-safe DNS TTL cache eliminates redundant lookups across rapid poster/API bursts.
 * - Hard-coded bootstrap IPs avoid chicken-and-egg DNS stalls when connecting to DoH providers.
 * - 60-second failure circuit breaker auto-falls back to system DNS when DoH is blocked or slow.
 */
@Singleton
object DynamicDohResolver : Dns {
    private const val DNS_CACHE_TTL_NS = 5L * 60L * 1_000_000_000L
    private const val DOH_COOLDOWN_NS = 60L * 1_000_000_000L
    private const val MAX_CACHE_ENTRIES = 256

    private data class CachedDnsEntry(val addresses: List<InetAddress>, val expiresAtNs: Long)

    @Volatile
    private var activeProvider: DohProvider = DohProvider.SYSTEM

    @Volatile
    private var activeDelegate: Dns = Dns.SYSTEM

    @Volatile
    private var dohBypassUntilNs: Long = 0L

    private val dnsCache = ConcurrentHashMap<String, CachedDnsEntry>()

    private val bootstrapClient = OkHttpClient.Builder()
        .connectionPool(ConnectionPool(4, 5, TimeUnit.MINUTES))
        .connectTimeout(3, TimeUnit.SECONDS)
        .readTimeout(3, TimeUnit.SECONDS)
        .callTimeout(3, TimeUnit.SECONDS)
        .retryOnConnectionFailure(false)
        .build()

    private fun bootstrapHostsFor(provider: DohProvider): List<InetAddress> = runCatching {
        when (provider) {
            DohProvider.CLOUDFLARE -> listOf(InetAddress.getByName("1.1.1.1"), InetAddress.getByName("1.0.0.1"))
            DohProvider.QUAD9 -> listOf(InetAddress.getByName("9.9.9.9"), InetAddress.getByName("149.112.112.112"))
            DohProvider.ADGUARD -> listOf(InetAddress.getByName("94.140.14.14"), InetAddress.getByName("94.140.15.15"))
            DohProvider.SYSTEM -> emptyList()
        }
    }.getOrDefault(emptyList())

    fun setProvider(provider: DohProvider) {
        if (provider == activeProvider) return
        activeProvider = provider
        dohBypassUntilNs = 0L
        dnsCache.clear()
        activeDelegate = if (provider == DohProvider.SYSTEM || provider.endpointUrl.isBlank()) {
            Dns.SYSTEM
        } else {
            runCatching {
                val builder = DnsOverHttps.Builder()
                    .client(bootstrapClient)
                    .url(provider.endpointUrl.toHttpUrl())
                val hosts = bootstrapHostsFor(provider)
                if (hosts.isNotEmpty()) {
                    builder.bootstrapDnsHosts(hosts)
                }
                builder.build()
            }.getOrDefault(Dns.SYSTEM)
        }
    }

    override fun lookup(hostname: String): List<InetAddress> {
        val now = System.nanoTime()
        val key = hostname.lowercase()
        dnsCache[key]?.let { hit ->
            if (hit.expiresAtNs > now && hit.addresses.isNotEmpty()) return hit.addresses
        }
        val delegate = activeDelegate
        val resolved = if (delegate === Dns.SYSTEM || now < dohBypassUntilNs) {
            Dns.SYSTEM.lookup(hostname)
        } else {
            runCatching { delegate.lookup(hostname) }.getOrElse {
                dohBypassUntilNs = System.nanoTime() + DOH_COOLDOWN_NS
                Dns.SYSTEM.lookup(hostname)
            }
        }
        if (resolved.isNotEmpty()) {
            if (dnsCache.size > MAX_CACHE_ENTRIES) dnsCache.clear()
            dnsCache[key] = CachedDnsEntry(resolved, System.nanoTime() + DNS_CACHE_TTL_NS)
        }
        return resolved
    }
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
            maxRequests = 96
            maxRequestsPerHost = 24
        }
        return OkHttpClient.Builder()
            .dns(DynamicDohResolver)
            .dispatcher(dispatcher)
            .connectionPool(ConnectionPool(20, 5, TimeUnit.MINUTES))
            .retryOnConnectionFailure(true)
            .connectTimeout(7, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .writeTimeout(12, TimeUnit.SECONDS)
            .callTimeout(18, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    @Provides
    @Singleton
    fun provideHttpClient(okHttpClient: OkHttpClient, json: Json): HttpClient = HttpClient(OkHttp) {
        engine {
            preconfigured = okHttpClient
        }
        install(HttpTimeout) {
            connectTimeoutMillis = 7_000L
            socketTimeoutMillis = 12_000L
            requestTimeoutMillis = 15_000L
        }
        install(ContentNegotiation) {
            json(json)
        }
    }
}
