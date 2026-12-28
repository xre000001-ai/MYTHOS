@file:androidx.annotation.OptIn(UnstableApi::class)

package app.mythos.core.player

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.ParserException
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener

/**
 * Media3 [DataSource] wrapper for HLS playback that transparently unwraps PNG-disguised
 * MPEG-TS segments (both `tsDa` ancillary-chunk PNGs used by Cinejoy Polaris / Vidzee Peak /
 * Vidrock Nova and classic post-`IEND` appended MPEG-TS) into clean `video/mp2t` byte streams.
 *
 * Also fails fast with a clear [ParserException] if a CDN (e.g. ByteDance/TikTok ImageX `png2webp`)
 * replaces a video segment with a tiny WebP image containing zero video bytes.
 */
internal class PngTsUnwrapDataSource(
    private val upstream: DataSource,
) : DataSource {

    class Factory(
        private val upstreamFactory: DataSource.Factory,
    ) : DataSource.Factory {
        override fun createDataSource(): DataSource =
            PngTsUnwrapDataSource(upstreamFactory.createDataSource())
    }

    private var chunkStream: PngTsChunkStream? = null
    private var cachedHeaders: Map<String, List<String>> = emptyMap()

    override fun addTransferListener(transferListener: TransferListener) {
        upstream.addTransferListener(transferListener)
    }

    override fun open(dataSpec: DataSpec): Long {
        chunkStream = null
        cachedHeaders = emptyMap()

        val upstreamLen = upstream.open(dataSpec)
        val headers = upstream.responseHeaders
        val contentType = headerValue(headers, "content-type")
        val imagexFmt = headerValue(headers, "imagex-fmt")
        val url = (upstream.uri ?: dataSpec.uri).toString()

        if (!PngTsChunkStream.shouldInspectSegment(url, contentType, imagexFmt, dataSpec.position)) {
            cachedHeaders = headers
            return upstreamLen
        }

        val reportedLength = if (upstreamLen != C.LENGTH_UNSET.toLong()) {
            upstreamLen
        } else {
            headerValue(headers, "content-length")?.toLongOrNull() ?: -1L
        }

        val stream = PngTsChunkStream(
            readUpstream = { buf, off, len ->
                val n = upstream.read(buf, off, len)
                if (n == C.RESULT_END_OF_INPUT) -1 else n
            },
            contentLength = reportedLength,
            contentType = contentType,
            imagexFmt = imagexFmt,
            strictHlsSegment = true,
        )
        try {
            stream.open()
        } catch (e: PngUnwrapException) {
            runCatching { upstream.close() }
            throw ParserException.createForMalformedContainer(e.message, e)
        }

        chunkStream = stream
        return when {
            stream.unwrappedAny -> {
                cachedHeaders = rewriteHeadersToMedia(headers, stream.detectedMimeType, dropContentLength = true)
                C.LENGTH_UNSET.toLong()
            }
            stream.sniffedMediaMimeType != null -> {
                cachedHeaders = rewriteHeadersToMedia(headers, stream.sniffedMediaMimeType!!, dropContentLength = false)
                upstreamLen
            }
            else -> {
                cachedHeaders = headers
                upstreamLen
            }
        }
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        val stream = chunkStream ?: return upstream.read(buffer, offset, length)
        return try {
            val n = stream.read(buffer, offset, length)
            if (n < 0) C.RESULT_END_OF_INPUT else n
        } catch (e: PngUnwrapException) {
            throw ParserException.createForMalformedContainer(e.message, e)
        }
    }

    override fun getUri(): Uri? = upstream.uri

    override fun getResponseHeaders(): Map<String, List<String>> =
        if (cachedHeaders.isNotEmpty()) cachedHeaders else upstream.responseHeaders

    override fun close() {
        // Close upstream first: if it throws, our own state must still describe the open stream
        // so a retry path can close it again instead of leaking it.
        try {
            upstream.close()
        } finally {
            chunkStream = null
            cachedHeaders = emptyMap()
        }
    }

    private fun headerValue(headers: Map<String, List<String>>, nameLower: String): String? {
        for ((k, values) in headers) {
            if (k.equals(nameLower, ignoreCase = true)) {
                return values.firstOrNull()
            }
        }
        return null
    }

    private fun rewriteHeadersToMedia(
        headers: Map<String, List<String>>,
        mimeType: String,
        dropContentLength: Boolean,
    ): Map<String, List<String>> {
        val updated = LinkedHashMap<String, List<String>>(headers.size + 1)
        for ((k, v) in headers) {
            when {
                k.equals("content-type", ignoreCase = true) -> continue
                dropContentLength && k.equals("content-length", ignoreCase = true) -> continue
                else -> updated[k] = v
            }
        }
        updated["Content-Type"] = listOf(mimeType)
        return updated
    }
}
