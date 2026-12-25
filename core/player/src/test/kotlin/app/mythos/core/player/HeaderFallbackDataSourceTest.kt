@file:androidx.annotation.OptIn(UnstableApi::class)

package app.mythos.core.player

import android.net.Uri
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import java.io.IOException
import java.io.InterruptedIOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Tests for [HeaderFallbackDataSource]: the policy's header set is tried first, the other set is
 * retried exactly once on an HTTP response error, non-HTTP failures do not fall back, and both
 * delegates are closed.
 *
 * The fallback is driven through [HeaderFallbackDataSource.runWithFallback] so the tests never have
 * to build a [DataSpec]: that needs an `android.net.Uri`, and JVM unit tests run against the stubbed
 * android.jar where `Uri.parse` / `Uri.EMPTY` are unavailable.
 */
class HeaderFallbackDataSourceTest {

    /** Exposes the open() work without a [DataSpec], which the JVM stub cannot construct. */
    private interface Openable {
        fun openForTest(): Long
    }

    private class FakeDataSource(
        private val failWith: HttpDataSource.InvalidResponseCodeException? = null,
        private val body: ByteArray = "payload".toByteArray(),
    ) : BaseDataSource(/* isNetwork = */ true), Openable {
        var openCount = 0
        var closeCount = 0
        private var position = 0

        override fun open(dataSpec: DataSpec): Long = openForTest()

        override fun openForTest(): Long {
            openCount++
            failWith?.let { throw it }
            return body.size.toLong()
        }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
            if (position >= body.size) return -1
            val count = minOf(length, body.size - position)
            body.copyInto(buffer, offset, position, position + count)
            position += count
            return count
        }

        override fun getUri(): Uri? = null

        override fun close() {
            closeCount++
        }
    }

    private class FailingDataSource(
        private val failure: IOException,
    ) : BaseDataSource(/* isNetwork = */ true), Openable {
        var openCount = 0
        var closeCount = 0

        override fun open(dataSpec: DataSpec): Long = openForTest()

        override fun openForTest(): Long {
            openCount++
            throw failure
        }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int =
            throw IOException("unreachable")

        override fun getUri(): Uri? = null

        override fun close() {
            closeCount++
        }
    }

    private fun rejected(code: Int) = HttpDataSource.InvalidResponseCodeException(
        code,
        "rejected $code",
        IOException("http $code"),
        emptyMap(),
        null,
        null,
    )

    private fun HeaderFallbackDataSource.openOnce(): Long =
        runWithFallback { (it as Openable).openForTest() }

    @Test
    fun `primary success never touches alternate`() {
        val primary = FakeDataSource()
        val alternate = FakeDataSource(failWith = rejected(404))
        val source = HeaderFallbackDataSource(primary, alternate)

        assertEquals("payload".length.toLong(), source.openOnce())

        val buffer = ByteArray(64)
        assertTrue(source.read(buffer, 0, buffer.size) > 0)
        assertEquals("payload", String(buffer, 0, "payload".length))
        source.close()

        assertEquals(1, primary.openCount)
        assertEquals(0, alternate.openCount)
        assertEquals(1, primary.closeCount)
        assertEquals(1, alternate.closeCount)
    }

    @Test
    fun `http error on primary falls back to alternate once`() {
        val primary = FakeDataSource(failWith = rejected(404))
        val alternate = FakeDataSource()
        val source = HeaderFallbackDataSource(primary, alternate)

        assertEquals("payload".length.toLong(), source.openOnce())

        val buffer = ByteArray(64)
        assertEquals("payload".length, source.read(buffer, 0, buffer.size))
        source.close()

        assertEquals(1, primary.openCount)
        assertEquals(1, alternate.openCount)
        // The rejected primary is closed before switching; close() must still be safe afterwards.
        assertEquals(1, primary.closeCount)
        assertEquals(1, alternate.closeCount)
    }

    @Test
    fun `http error on primary and alternate surfaces the alternate error`() {
        val primary = FakeDataSource(failWith = rejected(404))
        val alternate = FakeDataSource(failWith = rejected(403))
        val source = HeaderFallbackDataSource(primary, alternate)

        val thrown = assertThrows(HttpDataSource.InvalidResponseCodeException::class.java) {
            source.openOnce()
        }
        assertEquals(403, thrown.responseCode)
        assertEquals(1, primary.openCount)
        assertEquals(1, alternate.openCount)
    }

    @Test
    fun `non-http failure does not fall back`() {
        val primary = FailingDataSource(InterruptedIOException("timeout"))
        val alternate = FakeDataSource()
        val source = HeaderFallbackDataSource(primary, alternate)

        assertThrows(InterruptedIOException::class.java) { source.openOnce() }
        assertEquals(1, primary.openCount)
        assertEquals(0, alternate.openCount)
    }

    @Test
    fun `uri and headers before open report the primary without opening anything`() {
        val primary = FakeDataSource()
        val alternate = FakeDataSource()
        val source = HeaderFallbackDataSource(primary, alternate)

        // ExoPlayer queries these before open(); they must not force an open.
        assertNull(source.getUri())
        assertEquals(emptyMap<String, List<String>>(), source.getResponseHeaders())
        assertEquals(0, primary.openCount)
        assertEquals(0, alternate.openCount)
    }
}
