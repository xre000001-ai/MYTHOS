@file:androidx.annotation.OptIn(UnstableApi::class)

package app.mythos.core.player

import android.net.Uri
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.TransferListener
import java.io.IOException

/**
 * Opens with [primary] and retries exactly once with [alternate] when the primary is rejected
 * with an HTTP response error (401/403/404/...).
 *
 * Sidecar subtitles are the motivating case.
 * [StreamPlaybackPolicy.shouldUseVideoHeadersForSubtitle] sends the stream's headers only to
 * subtitles on the exact video host, so cross-host subtitle CDNs (OpenSubtitles, SubDL, ...) get
 * clean headers and cannot be broken by a stray Referer. But stream-owned CDNs put subtitles on a
 * different host than the manifest (Cinejoy serves both from lightspeed.st / nebula.bright67.online)
 * and answer 404 without the stream's Referer/Origin, which ExoPlayer surfaces as
 * `ERROR_CODE_IO_BAD_HTTP_STATUS` and kills playback.
 *
 * Trying the policy's choice first and the other header set only on an HTTP error keeps both cases
 * working: nothing that succeeds today changes, and nothing that answers 4xx today stays broken.
 */
internal class HeaderFallbackDataSource(
    private val primary: DataSource,
    private val alternate: DataSource,
    /**
     * Last resort, used only when both header sets above are answered with an HTTP error -- e.g. a
     * CDN that rejects the app user agent even with the right Referer/Origin but accepts a browser
     * one. Null keeps the original two-way behaviour.
     */
    private val lastResort: DataSource? = null,
) : DataSource {

    private var active: DataSource = primary

    override fun addTransferListener(transferListener: TransferListener) {
        primary.addTransferListener(transferListener)
        alternate.addTransferListener(transferListener)
        lastResort?.addTransferListener(transferListener)
    }

    override fun open(dataSpec: DataSpec): Long = runWithFallback { it.open(dataSpec) }

    /**
     * Retry seam: runs [attempt] against the primary, and exactly once against the alternate when
     * the primary fails with an HTTP response error. Kept separate from [open] so unit tests can
     * drive the fallback without constructing an `android.net.Uri`-backed [DataSpec] (JVM unit
     * tests run against the stubbed android.jar, where `Uri.parse` is unavailable).
     */
    internal fun runWithFallback(attempt: (DataSource) -> Long): Long {
        active = primary
        return try {
            attempt(primary)
        } catch (_: HttpDataSource.InvalidResponseCodeException) {
            runCatching { primary.close() }
            active = alternate
            try {
                attempt(alternate)
            } catch (alternateFailure: HttpDataSource.InvalidResponseCodeException) {
                val rescue = lastResort ?: throw alternateFailure
                runCatching { alternate.close() }
                active = rescue
                attempt(rescue)
            }
        }
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int =
        active.read(buffer, offset, length)

    override fun getUri(): Uri? = active.uri

    override fun getResponseHeaders(): Map<String, List<String>> = active.responseHeaders

    override fun close() {
        var firstFailure: IOException? = null
        for (dataSource in listOf(primary, alternate)) {
            try {
                dataSource.close()
            } catch (e: IOException) {
                if (firstFailure == null) firstFailure = e
            }
        }
        firstFailure?.let { throw it }
    }
}
