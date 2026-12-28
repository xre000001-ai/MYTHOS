package app.mythos.core.player

import android.net.Uri
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import java.io.ByteArrayOutputStream

/**
 * Gives DASH and SmoothStreaming manifests the same byte-level repair HLS playlists get from
 * [HlsParameterSetInitDataSource] / [HlsPlaylistRepair]: [ManifestXmlCleanup] strips a UTF-8 BOM,
 * NUL padding, leading whitespace, or junk in front of the document root.
 *
 * Only manifest documents are touched — `.mpd` / `.ism` / `.isml` / `QualityLevels(...)` — and only
 * when the body round-trips through UTF-8, so segments and binary fragments pass through byte for
 * byte. A body larger than [MAX_MANIFEST_BYTES] is served as read and then streamed, never
 * rewritten.
 */
@OptIn(UnstableApi::class)
internal class ManifestXmlCleanupDataSource(
    private val upstream: DataSource
) : DataSource {

    /** Body read up front and served before the live stream, or null when streaming plainly. */
    private var head: ByteArray? = null
    private var headPosition = 0

    override fun addTransferListener(transferListener: TransferListener) {
        upstream.addTransferListener(transferListener)
    }

    override fun open(dataSpec: DataSpec): Long {
        head = null
        headPosition = 0
        val length = upstream.open(dataSpec)
        if (dataSpec.position != 0L) return length
        if (!ManifestXmlCleanup.looksLikeXmlManifest(dataSpec.uri.toString(), contentType(upstream.responseHeaders))) {
            return length
        }

        val body = ByteArrayOutputStream()
        val chunk = ByteArray(16 * 1024)
        try {
            while (body.size() < MAX_MANIFEST_BYTES) {
                val read = upstream.read(chunk, 0, minOf(chunk.size, MAX_MANIFEST_BYTES - body.size()))
                if (read == C.RESULT_END_OF_INPUT) break
                body.write(chunk, 0, read)
            }
        } catch (e: java.io.IOException) {
            if (body.size() == 0) throw e
            Log.w(TAG, "Manifest read stopped early at ${body.size()} bytes", e)
        }
        val raw = body.toByteArray()
        if (raw.isEmpty()) return length

        // Round-trip check: only text can be rewritten, anything else is served as it arrived.
        val text = raw.toString(Charsets.UTF_8)
        val isText = text.toByteArray(Charsets.UTF_8).contentEquals(raw)
        val cleaned = if (isText) ManifestXmlCleanup.clean(text) else null
        if (cleaned != null) Log.i(TAG, "Cleaned a malformed XML manifest at ${dataSpec.uri}")
        val served = cleaned?.toByteArray(Charsets.UTF_8) ?: raw
        head = served
        // Report the served size only when the whole document was read; a capped read continues
        // streaming, so the length stays whatever the upstream said (-1 when unknown).
        return if (raw.size < MAX_MANIFEST_BYTES && length != C.LENGTH_UNSET.toLong()) {
            served.size.toLong()
        } else {
            length
        }
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        val pending = head
        if (pending != null) {
            if (length == 0) return 0
            val remaining = pending.size - headPosition
            if (remaining > 0) {
                val count = minOf(length, remaining)
                pending.copyInto(buffer, offset, headPosition, headPosition + count)
                headPosition += count
                return count
            }
            head = null
        }
        return upstream.read(buffer, offset, length)
    }

    override fun getUri(): Uri? = upstream.uri

    override fun getResponseHeaders(): Map<String, List<String>> = upstream.responseHeaders

    override fun close() {
        head = null
        headPosition = 0
        upstream.close()
    }

    class Factory(private val upstreamFactory: DataSource.Factory) : DataSource.Factory {
        override fun createDataSource(): DataSource =
            ManifestXmlCleanupDataSource(upstreamFactory.createDataSource())
    }

    private companion object {
        private const val TAG = "ManifestXmlCleanup"
        private const val MAX_MANIFEST_BYTES = 4 * 1024 * 1024

        fun contentType(headers: Map<String, List<String>>): String? =
            headers.entries.firstOrNull { it.key.equals("Content-Type", ignoreCase = true) }
                ?.value
                ?.firstOrNull()
    }
}
