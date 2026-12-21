package app.mythos.image

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import app.mythos.core.network.DynamicDohResolver
import app.mythos.core.network.MythosConnectionPools
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * Watches real Android transport transitions (Wi-Fi <-> Mobile Data, VPN toggle, Ethernet).
 * Intentionally ignores raw `networkHandle` flaps (mesh roaming, cellular tower handoffs,
 * captive-portal re-checks) and transient `onLost` blips so healthy in-flight addon/image/video
 * sockets are never aborted mid-request. Only flushes stale DNS and evicts pools (debounced 10s,
 * off the callback thread) when the actual transport bitmask changes.
 */
object NetworkChangeMonitor {
    private const val FLUSH_DEBOUNCE_NS = 10L * 1_000_000_000L
    private val registered = AtomicBoolean(false)
    private val lastTransportMask = AtomicLong(-1L)
    private val lastFlushNs = AtomicLong(0L)

    private fun transportMaskOf(caps: NetworkCapabilities?): Long {
        if (caps == null) return 0L
        var mask = 0L
        if (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) mask = mask or 1L
        if (caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) mask = mask or 2L
        if (caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) mask = mask or 4L
        if (caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) mask = mask or 8L
        if (caps.hasTransport(NetworkCapabilities.TRANSPORT_BLUETOOTH)) mask = mask or 16L
        return mask
    }

    fun register(context: Context) {
        if (!registered.compareAndSet(false, true)) return
        val cm = context.applicationContext.getSystemService(ConnectivityManager::class.java) ?: return
        runCatching {
            cm.activeNetwork?.let { active ->
                val initialMask = transportMaskOf(cm.getNetworkCapabilities(active))
                if (initialMask != 0L) lastTransportMask.set(initialMask)
            }
            cm.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                    val newMask = transportMaskOf(caps)
                    if (newMask == 0L) return
                    val prev = lastTransportMask.getAndSet(newMask)
                    if (prev != -1L && prev != newMask) {
                        flushStaleNetworkStateAsync(resetDohCooldown = true)
                    }
                }

                override fun onLost(network: Network) {
                    // Do not evict pools or clear DNS on brief carrier/Wi-Fi blips; if the user
                    // actually switches transport (e.g. Wi-Fi <-> Mobile or VPN), onCapabilitiesChanged
                    // will fire with the new transport mask and trigger a debounced flush.
                }
            })
        }.onFailure {
            registered.set(false)
        }
    }

    private fun flushStaleNetworkStateAsync(resetDohCooldown: Boolean) {
        val now = System.nanoTime()
        val prev = lastFlushNs.get()
        if (prev != 0L && now - prev < FLUSH_DEBOUNCE_NS) return
        if (!lastFlushNs.compareAndSet(prev, now)) return
        Thread {
            runCatching {
                if (resetDohCooldown) DynamicDohResolver.clearCache()
                else DynamicDohResolver.clearCachePreserveCooldown()
            }
            runCatching { MythosConnectionPools.evictAll(force = false) }
        }.apply {
            name = "mythos-net-flush"
            isDaemon = true
            start()
        }
    }
}
