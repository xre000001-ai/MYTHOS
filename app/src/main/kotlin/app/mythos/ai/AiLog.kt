package app.mythos.ai

import java.text.SimpleDateFormat
import java.util.Collections
import java.util.Date
import java.util.Locale

/**
 * A tiny in-memory ring buffer of what the AI layer actually did: which URL it called, what HTTP
 * status came back, how long it took, and the first characters of the body or the exception.
 *
 * It exists because "it doesn't work" is unanswerable without evidence. The Diagnostics card in the
 * panel prints these lines, and the user can copy them in one tap. Nothing secret goes in here —
 * API keys are never logged, only host + path + status.
 */
object AiLog {

    private const val MAX_LINES = 1_500
    private val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.US)
    private val lines: MutableList<String> = Collections.synchronizedList(mutableListOf())

    /**
     * Provider error bodies end up in this buffer verbatim, and a few of them quote the credential
     * back at you ("Incorrect API key provided: sk-abc…xyz"). The rule is that nothing secret is
     * logged, so anything shaped like a key is masked before it is stored — the point of the line
     * survives, the key does not.
     */
    private val secretPattern = Regex(
        """(gsk_|sk-[A-Za-z0-9]|sk-proj-|xai-|AIza|hf_|or-|[0-9a-fA-F]{32}\.)[A-Za-z0-9_\-.]{6,}""",
    )

    internal fun mask(text: String): String = secretPattern.replace(text) { match ->
        val value = match.value
        val head = value.take(6)
        head + "…" + "•".repeat(6)
    }

    fun add(line: String) {
        val stamp = timeFormat.format(Date())
        val safe = mask(line)
        synchronized(lines) {
            lines.add("$stamp  $safe")
            while (lines.size > MAX_LINES) lines.removeAt(0)
        }
    }

    /** Newest first, the way the Diagnostics card reads best. */
    fun snapshot(): List<String> = synchronized(lines) { lines.toList().reversed() }

    fun clear() {
        synchronized(lines) { lines.clear() }
    }

    fun hasContent(): Boolean = synchronized(lines) { lines.isNotEmpty() }
}
