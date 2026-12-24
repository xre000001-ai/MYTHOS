package app.mythos.core.player

import okhttp3.Dns
import java.net.Inet4Address
import java.net.InetAddress

/**
 * Exact NuvioTV port: orders resolved IPv4 (Inet4Address) ahead of IPv6 (Inet6Address)
 * to avoid 60s stalls on networks with broken IPv6 routing.
 */
class IPv4FirstDns(private val delegate: Dns = Dns.SYSTEM) : Dns {
    override fun lookup(hostname: String): List<InetAddress> {
        val addresses = delegate.lookup(hostname)
        return addresses.sortedBy { if (it is Inet4Address) 0 else 1 }
    }
}
