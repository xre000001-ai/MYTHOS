package app.mythos.core.player

import android.util.Log
import java.io.File
import java.net.InetAddress
import java.net.Socket
import javax.net.SocketFactory

/**
 * Exact NuvioTV port: disables Nagle's algorithm (`TCP_NODELAY`) so the first HTTP request
 * on a new TLS connection doesn't wait a full round-trip for handshake acknowledgement.
 */
object NoDelaySocketFactory : SocketFactory() {
    private val delegate: SocketFactory = getDefault()

    override fun createSocket(): Socket = delegate.createSocket().noDelay()

    override fun createSocket(host: String?, port: Int): Socket =
        delegate.createSocket(host, port).noDelay()

    override fun createSocket(host: String?, port: Int, localHost: InetAddress?, localPort: Int): Socket =
        delegate.createSocket(host, port, localHost, localPort).noDelay()

    override fun createSocket(host: InetAddress?, port: Int): Socket =
        delegate.createSocket(host, port).noDelay()

    override fun createSocket(address: InetAddress?, port: Int, localAddress: InetAddress?, localPort: Int): Socket =
        delegate.createSocket(address, port, localAddress, localPort).noDelay()

    private fun Socket.noDelay(): Socket = apply { runCatching { tcpNoDelay = true } }
}

/**
 * Exact NuvioTV port: asks for a fixed 8 MB receive buffer on playback sockets only when the
 * device grants more than its own `tcp_rmem` auto-tuning ceiling.
 */
internal object ReceiveWindow {
    private const val TAG = "ReceiveWindow"
    const val REQUEST_BYTES = 8 * 1024 * 1024
    const val UNKNOWN_CEILING_MIN_GRANT = 2 * REQUEST_BYTES

    val bytes: Int by lazy { decide(::grantFor, ::readTuningCeiling) }

    internal fun decide(grant: (Int) -> Int, ceiling: () -> Int?): Int {
        val granted = runCatching { grant(REQUEST_BYTES) }.getOrDefault(0)
        val tuningMax = ceiling()
        val ask = shouldAsk(granted, tuningMax)
        runCatching {
            Log.i(
                TAG,
                "RECEIVE_WINDOW: requestedKb=${REQUEST_BYTES / 1024} grantedKb=${granted / 1024} " +
                    "tuningMaxKb=${tuningMax?.let { it / 1024 } ?: "-"} used=$ask",
            )
        }
        return if (ask) REQUEST_BYTES else 0
    }

    fun shouldAsk(grantedBytes: Int, tuningCeilingBytes: Int?): Boolean =
        if (tuningCeilingBytes != null) grantedBytes > tuningCeilingBytes else grantedBytes >= UNKNOWN_CEILING_MIN_GRANT

    private fun grantFor(bytes: Int): Int = Socket().use {
        it.receiveBufferSize = bytes
        it.receiveBufferSize
    }

    private fun readTuningCeiling(): Int? = runCatching {
        File("/proc/sys/net/ipv4/tcp_rmem").readText().trim().split(Regex("\\s+")).last().toInt()
    }.getOrNull()
}

/** [NoDelaySocketFactory] plus the kernel-checked playback receive window from [ReceiveWindow]. */
object PlaybackSocketFactory : SocketFactory() {
    private val delegate: SocketFactory = NoDelaySocketFactory

    override fun createSocket(): Socket = delegate.createSocket().window()

    // Every real connection goes through one of these overloads, so the window has to be applied
    // here too: it used to be set only on the no-argument overload, which nothing calls.
    override fun createSocket(host: String?, port: Int): Socket = delegate.createSocket(host, port).window()

    override fun createSocket(host: String?, port: Int, localHost: InetAddress?, localPort: Int): Socket =
        delegate.createSocket(host, port, localHost, localPort).window()

    override fun createSocket(host: InetAddress?, port: Int): Socket = delegate.createSocket(host, port).window()

    override fun createSocket(address: InetAddress?, port: Int, localAddress: InetAddress?, localPort: Int): Socket =
        delegate.createSocket(address, port, localAddress, localPort).window()

    private fun Socket.window(): Socket = apply {
        val bytes = ReceiveWindow.bytes
        if (bytes > 0) runCatching { receiveBufferSize = bytes }
    }
}
