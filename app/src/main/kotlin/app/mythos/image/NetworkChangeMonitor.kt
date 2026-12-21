package app.mythos.image

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import app.mythos.core.network.DynamicDohResolver
import app.mythos.core.network.MythosConnectionPools
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * Watches real Android default-network transitions (Wi-Fi <-> Mobile Data, VPN toggle, signal loss
 * and recovery). On any interface switch or reconnect, immediately clears stale DNS entries
 * (including any 60s DoH cooldown) and evicts half-open sockets from the old interface so API JSON,
 * backdrops/logos, and playback recover immediately instead of hanging until timeout.
 */
object NetworkChangeMonitor {
    private val registered = AtomicBoolean(false)
    private val lastNetworkHandle = AtomicLong(0L)
    private val hadNetworkLoss = AtomicBoolean(false)

    private val _reconnectEpoch = MutableStateFlow(0)
    val reconnectEpoch: StateFlow<Int> = _reconnectEpoch.asStateFlow()

    fun register(context: Context) {
        if (!registered.compareAndSet(false, true)) return
        val cm = context.applicationContext.getSystemService(ConnectivityManager::class.java) ?: return
        runCatching {
            cm.activeNetwork?.networkHandle?.let { lastNetworkHandle.set(it) }
            cm.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    val handle = network.networkHandle
                    val prev = lastNetworkHandle.getAndSet(handle)
                    val recovered = hadNetworkLoss.getAndSet(false)
                    if (prev != 0L && (prev != handle || recovered)) {
                        flushStaleNetworkState()
                    }
                }

                override fun onLost(network: Network) {
                    hadNetworkLoss.set(true)
                    runCatching { DynamicDohResolver.clearCache() }
                }

                override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                    val prev = lastNetworkHandle.get()
                    val handle = network.networkHandle
                    if (prev != 0L && prev != handle) {
                        lastNetworkHandle.set(handle)
                        hadNetworkLoss.set(false)
                        flushStaleNetworkState()
                    }
                }
            })
        }.onFailure {
            registered.set(false)
        }
    }

    private fun flushStaleNetworkState() {
        runCatching { DynamicDohResolver.clearCache() }
        runCatching { MythosConnectionPools.evictAll(force = true) }
        _reconnectEpoch.value += 1
    }
}
