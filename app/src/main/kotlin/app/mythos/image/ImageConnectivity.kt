package app.mythos.image

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import coil3.annotation.ExperimentalCoilApi
import coil3.network.ConnectivityChecker

/**
 * Verbatim port of official NuvioTV `ImageConnectivity.kt`:
 * Coil's default checker only inspects `NET_CAPABILITY_INTERNET` on the active network.
 * A DNS VPN can omit that capability, causing Coil to send `only-if-cached` and OkHttp to
 * return HTTP 504. Treat VPN transport as online; keep truly offline devices offline.
 */
internal fun imageNetworkIsOnline(
    activeNetworkPresent: Boolean,
    capabilitiesPresent: Boolean,
    hasInternet: Boolean,
    isVpn: Boolean,
): Boolean {
    if (!activeNetworkPresent || !capabilitiesPresent) return false
    return hasInternet || isVpn
}

@OptIn(ExperimentalCoilApi::class)
internal fun imageConnectivityChecker(context: Context): ConnectivityChecker {
    val manager = context.getSystemService(ConnectivityManager::class.java)
        ?: return ConnectivityChecker.ONLINE
    return ConnectivityChecker {
        runCatching { manager.imageNetworkIsOnline() }.getOrDefault(true)
    }
}

private fun ConnectivityManager.imageNetworkIsOnline(): Boolean {
    val network = activeNetwork
    val capabilities = network?.let { getNetworkCapabilities(it) }
    return imageNetworkIsOnline(
        activeNetworkPresent = network != null,
        capabilitiesPresent = capabilities != null,
        hasInternet = capabilities?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true,
        isVpn = capabilities?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true,
    )
}
