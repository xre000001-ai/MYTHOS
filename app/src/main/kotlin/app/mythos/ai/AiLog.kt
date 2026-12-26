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

    private const val MAX_LINES = 140
    private val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.US)
    private val lines: MutableList<String> = Collections.synchronizedList(mutableListOf())

    fun add(line: String) {
        val stamp = timeFormat.format(Date())
        synchronized(lines) {
            lines.add("$stamp  $line")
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
