package app.mythos.image

import java.net.InetAddress
import java.net.Socket
import javax.net.SocketFactory

/**
 * Exact NuvioTV `NoDelaySocketFactory` port:
 * Turns off Nagle's algorithm (`TCP_NODELAY`) so the first image request on a new TLS
 * connection does not stall an extra round trip waiting for the server ACK.
 */
object NoDelaySocketFactory : SocketFactory() {
    private val delegate: SocketFactory = getDefault()

    override fun createSocket(): Socket = delegate.createSocket().noDelay()

    override fun createSocket(host: String?, port: Int): Socket =
        delegate.createSocket(host, port).noDelay()

    override fun createSocket(
        host: String?,
        port: Int,
        localHost: InetAddress?,
        localPort: Int,
    ): Socket = delegate.createSocket(host, port, localHost, localPort).noDelay()

    override fun createSocket(host: InetAddress?, port: Int): Socket =
        delegate.createSocket(host, port).noDelay()

    override fun createSocket(
        address: InetAddress?,
        port: Int,
        localAddress: InetAddress?,
        localPort: Int,
    ): Socket = delegate.createSocket(address, port, localAddress, localPort).noDelay()

    private fun Socket.noDelay(): Socket = apply { runCatching { tcpNoDelay = true } }
}
