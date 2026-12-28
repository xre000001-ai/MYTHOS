package app.mythos.core.player

/**
 * Byte-level cleanup for the XML manifests the other formats use — DASH (`<MPD>`) and
 * SmoothStreaming (`<SmoothStreamingMedia>`).
 *
 * The HLS pipeline gets [HlsPlaylistRepair]; these formats had nothing, even though the same hosts
 * produce the same damage: a UTF-8 BOM or NUL padding in front of `<?xml`, leading whitespace, or a
 * chunk of junk/HTML in front of the document. An XML pull parser fails on all of them, and the
 * player reports a parse error for a manifest that is otherwise perfect.
 *
 * Pure and total: returns `null` when the body needs nothing, or is not a manifest at all.
 */
object ManifestXmlCleanup {

    private val ROOTS = listOf("<?xml", "<MPD", "<SmoothStreamingMedia", "<!--")

    /**
     * The cleaned manifest, or `null` when [body] is already clean or is not an XML manifest.
     */
    fun clean(body: String): String? {
        if (body.isEmpty()) return null

        val stripped = body.replace("\uFEFF", "").replace("\u0000", "")
        var text = stripped.trimStart()

        if (!startsWithRoot(text)) {
            val cut = firstRootOffset(text)
            if (cut < 0) return null
            text = text.substring(cut)
        }
        // Never hand back a rewrite unless a real document root is in front of us: a binary
        // fragment (SmoothStreaming `/Fragments(...)`, an fMP4 chunk) also contains NULs, and
        // stripping those would corrupt it.
        if (!startsWithRoot(text)) return null
        return text.takeIf { it != body }
    }

    private fun startsWithRoot(text: String): Boolean =
        ROOTS.any { text.startsWith(it, ignoreCase = true) }

    /** Offset of the first `<` that looks like the start of a document, or -1. */
    private fun firstRootOffset(text: String): Int {
        var index = text.indexOf('<')
        while (index >= 0) {
            if (ROOTS.any { text.regionMatches(index, it, 0, it.length, ignoreCase = true) }) return index
            index = text.indexOf('<', index + 1)
        }
        return -1
    }

    /** Whether a URL or its response MIME looks like a DASH/SmoothStreaming manifest. */
    fun looksLikeXmlManifest(url: String, contentType: String?): Boolean {
        val path = url.trim().lowercase().substringBefore('#').substringBefore('?')
        if (path.endsWith(".mpd") || path.endsWith(".ism") || path.endsWith(".isml") ||
            path.endsWith(".f4m") || path.contains(".ism/manifest") ||
            path.contains(".isml/manifest") || path.contains(".ism/qualitylevels") ||
            path.contains(".isml/qualitylevels")
        ) {
            return true
        }
        val ct = contentType.orEmpty().lowercase()
        return ct.contains("dash+xml") || ct.contains("ms-sstr") || ct.contains("sstr")
    }
}
