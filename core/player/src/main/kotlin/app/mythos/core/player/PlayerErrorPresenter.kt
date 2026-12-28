package app.mythos.core.player

/**
 * Turns the controller's technical failure text (`ERROR_CODE_…  ·  SomeException: …`) into the two
 * things the error screen actually needs: a title a person can read, and advice that tells them
 * which button to press. The technical text stays available underneath — it is what makes a bug
 * report useful — but it is never the headline.
 *
 * Pure and total: unknown inputs fall through to a neutral summary instead of an empty string.
 */
object PlayerErrorPresenter {

    enum class Kind { SOURCE_BROKEN, ACCESS, NOT_FOUND, RATE_LIMITED, SERVER, NETWORK, DECODER, FORMAT, LIVE_WINDOW, UNKNOWN }

    /**
     * @param title headline, e.g. "Access denied (HTTP 403)"
     * @param hint one actionable sentence
     * @param kind what went wrong, so the caller can put the right button first
     * @param retryWorthwhile false when the same request cannot succeed again (a broken or expired
     *   source), true when it is transient (network, 5xx, decoder hiccup)
     */
    data class Advice(
        val title: String,
        val hint: String,
        val kind: Kind,
        val retryWorthwhile: Boolean,
    )

    fun summarize(message: String?): Advice {
        val text = message.orEmpty()
        val lower = text.lowercase()

        // The disguised-segment case is already spelled out by the controller; keep it first.
        if (lower.contains("png2webp") || lower.contains("replaced by a 72 b image")) {
            return Advice(
                title = "This source is broken",
                hint = "The CDN replaces the video with a placeholder image, so nothing on this device can play it. Pick another source.",
                kind = Kind.SOURCE_BROKEN,
                retryWorthwhile = false,
            )
        }
        httpStatus(lower)?.let { code ->
            return when {
                code == 401 || code == 403 -> Advice(
                    title = "Access denied (HTTP $code)",
                    hint = "The link or its token was refused. Retry once for a fresh token, then switch HTTP transport or pick another source.",
                    kind = Kind.ACCESS,
                    retryWorthwhile = true,
                )
                code == 404 || code == 410 -> Advice(
                    title = "Not found (HTTP $code)",
                    hint = "The file is gone from the server. Pick another source.",
                    kind = Kind.NOT_FOUND,
                    retryWorthwhile = false,
                )
                code == 429 -> Advice(
                    title = "Rate limited (HTTP $code)",
                    hint = "The server is throttling this device. Wait a moment, then retry or pick another source.",
                    kind = Kind.RATE_LIMITED,
                    retryWorthwhile = true,
                )
                code in 500..599 -> Advice(
                    title = "Server error (HTTP $code)",
                    hint = "The host failed on its side. Retry, or pick another source if it keeps happening.",
                    kind = Kind.SERVER,
                    retryWorthwhile = true,
                )
                else -> Advice(
                    title = "Request failed (HTTP $code)",
                    hint = "The server refused the request. Retry, switch HTTP transport, or pick another source.",
                    kind = Kind.UNKNOWN,
                    retryWorthwhile = true,
                )
            }
        }
        if (lower.contains("behindlivwindow") || lower.contains("behind live window") ||
            lower.contains("past the live window")
        ) {
            return Advice(
                title = "Outside the live window",
                hint = "The stream has moved past this position. Reload the channel to jump back to live.",
                kind = Kind.LIVE_WINDOW,
                retryWorthwhile = true,
            )
        }
        // The MPV engine reports its own startup failures as plain sentences, not error codes: the
        // surface never appeared, libmpv never reported a frame, or it failed outright. Those are
        // engine problems, and the answer is the other engine — not "retry the same thing".
        if (lower.startsWith("mpv") || lower.contains("mpv surface") || lower.contains("libmpv")) {
            return Advice(
                title = "The MPV engine could not start",
                hint = "This build's alternative player failed to open the stream. Switch back to ExoPlayer, or open it in an external player.",
                kind = Kind.DECODER,
                retryWorthwhile = true,
            )
        }
        if (containsAny(
                lower,
                "unknownhost", "connectexception", "sockettimeout", "connecttimeout", "timeout",
                "network is unreachable", "no address associated", "sslhandshake", "sslpeerunverified",
                "connection reset", "unexpected end of stream", "broken pipe",
            )
        ) {
            return Advice(
                title = "Network problem",
                hint = "Check the connection, then retry. Switching HTTP transport also helps on some networks.",
                kind = Kind.NETWORK,
                retryWorthwhile = true,
            )
        }
        if (containsAny(lower, "decoder", "mediacodec", "codec init", "decoderexception", "omx", "c2.", "codec_error")) {
            return Advice(
                title = "This device cannot decode it",
                hint = "The video codec or its profile is beyond this device's hardware decoder. Try SW+ or switch to the MPV engine.",
                kind = Kind.DECODER,
                retryWorthwhile = true,
            )
        }
        if (containsAny(
                lower,
                "unrecognizedinputformat", "malformed", "parser_exception", "parserexception", "unsupported",
                "xmlpullparser", "extm3u", "container_unsupported",
            )
        ) {
            return Advice(
                title = "Unsupported or damaged stream",
                hint = "The container or manifest is not what the player expected. Try the MPV engine, or pick another source.",
                kind = Kind.FORMAT,
                retryWorthwhile = true,
            )
        }
        return Advice(
            title = "Playback failed",
            hint = "Retry, switch the engine, or open the stream in an external player.",
            kind = Kind.UNKNOWN,
            retryWorthwhile = true,
        )
    }

    /** First HTTP status code mentioned in the text, or null. */
    private fun httpStatus(lower: String): Int? {
        STATUS_PATTERN.findAll(lower).forEach { match ->
            val code = match.groupValues[1].toIntOrNull()
            if (code != null && code in 400..599) return code
        }
        return null
    }

    private fun containsAny(text: String, vararg needles: String): Boolean =
        needles.any { text.contains(it) }

    private val STATUS_PATTERN = Regex("""http[/ ]?\d?(?:\.\d)?[ :]*?(\d{3})\b""")
}
