package app.mythos.image

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import coil3.PlatformContext
import coil3.annotation.ExperimentalCoilApi
import coil3.network.ConnectivityChecker

/**
 * Exact NuvioTV `ImageConnectivity` port:
 * Coil's default ConnectivityChecker only checks [NetworkCapabilities.NET_CAPABILITY_INTERNET]
 * on the active network. A Private DNS / AdGuard / WARP / VPN transport often omits that
 * capability, causing Coil to force `only-if-cached` and OkHttp to fail with HTTP 504 on every
 * uncached backdrop, logo, and poster. Treat VPN transports as online while keeping genuine
 * offline states offline so misses fail immediately instead of occupying the image dispatcher.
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
internal fun imageConnectivityChecker(context: PlatformContext): ConnectivityChecker {
    val manager = (context as? Context)?.getSystemService(ConnectivityManager::class.java)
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
