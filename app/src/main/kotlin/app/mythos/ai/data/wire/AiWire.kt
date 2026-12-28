package app.mythos.ai.data.wire

import app.mythos.ai.domain.AiEvent
import app.mythos.ai.domain.AiModelInfo
import app.mythos.ai.domain.AiProtocol
import app.mythos.ai.domain.AiProviderSpec
import app.mythos.ai.domain.AiToolSpec
import app.mythos.ai.domain.ChatTurn
import okhttp3.Request
import org.json.JSONObject

/**
 * Everything protocol specific lives behind this interface: how a chat request is shaped, how a
 * streamed chunk is parsed, and how the provider's model list is read.
 *
 * The HTTP plumbing (client, timeouts, logging, error mapping) is protocol agnostic and lives in
 * AiHttp, so adding a provider means adding a [AiProviderSpec] entry — and only if it speaks a new
 * protocol, one more wire.
 */
interface AiWire {

    val protocol: AiProtocol

    /**
     * [maxOutput] is how many tokens the answer may run to, taken from the model's own advertised
     * ceiling. 0 means "we do not know it" — each wire then either omits the field (the provider
     * applies the model's real maximum) or sends its own safe default.
     */
    fun chatRequest(
        spec: AiProviderSpec,
        base: String,
        apiKey: String,
        model: String,
        system: String,
        turns: List<ChatTurn>,
        maxOutput: Int = 0,
        /**
         * Ask the provider to run its **own** web search for this turn. Only providers whose API
         * has such a tool honour it (Gemini's `google_search`, Anthropic's `web_search`); the
         * others ignore it, and the caller falls back to the app's own research.
         */
        grounded: Boolean = false,
        /**
         * Tools the model may call. Empty means a plain turn. A wire whose provider cannot express
         * tools ignores the list rather than failing the request.
         */
        tools: List<AiToolSpec> = emptyList(),
    ): Request

    fun modelsRequest(spec: AiProviderSpec, base: String, apiKey: String): Request

    /** One `data:` payload -> an event, or null when the chunk carries no text. */
    fun parseChunk(payload: String): AiEvent?

    /** For gateways that ignore `stream:true` and hand back a single JSON body. */
    fun extractWholeBody(body: String): String

    fun parseModels(raw: String): List<AiModelInfo>
}

object AiWires {
    fun of(protocol: AiProtocol): AiWire = when (protocol) {
        AiProtocol.OPENAI -> OpenAiWire
        AiProtocol.GEMINI -> GeminiWire
        AiProtocol.ANTHROPIC -> AnthropicWire
    }
}

internal const val USER_AGENT = "MYTHOS-Android"
internal const val ANTHROPIC_VERSION = "2023-06-01"

/**
 * Reads a JSON array of strings, tolerating absence. Provider replies differ: Groq publishes
 * input_modalities/output_modalities, OpenAI omits them, gateways send null.
 */
internal fun JSONObject.stringList(key: String): List<String> {
    val array = optJSONArray(key) ?: return emptyList()
    val out = mutableListOf<String>()
    for (i in 0 until array.length()) {
        // optString(i) renders JSONObject.NULL as "null", which then appeared as a modality.
        val value = (array.opt(i) as? String)?.trim().orEmpty()
        if (value.isNotEmpty()) out.add(value.lowercase())
    }
    return out
}

/** First non-zero int out of [keys], for providers that rename the same field per model family. */
internal fun JSONObject.firstInt(vararg keys: String): Int {
    for (key in keys) {
        val value = optInt(key, 0)
        if (value > 0) return value
    }
    return 0
}

/**
 * Parses a Go-style duration as the rate-limit headers use it: "14m24s", "667ms", "1s", "20ms",
 * or a bare number of seconds. Returns null rather than 0 so "unknown" and "zero" stay different.
 */
internal fun parseDurationSeconds(raw: String?): Long? {
    val text = raw?.trim().orEmpty()
    if (text.isEmpty()) return null
    if (text.all { it.isDigit() }) return text.toLongOrNull()
    var totalMs = 0.0
    var index = 0
    while (index < text.length) {
        val numberStart = index
        while (index < text.length && (text[index].isDigit() || text[index] == '.')) index++
        val number = text.substring(numberStart, index).toDoubleOrNull() ?: return null
        val unitStart = index
        while (index < text.length && !text[index].isDigit()) index++
        when (text.substring(unitStart, index).trim()) {
            "ms" -> totalMs += number
            "s" -> totalMs += number * 1000
            "m" -> totalMs += number * 60_000
            "h" -> totalMs += number * 3_600_000
            else -> return null
        }
    }
    return (totalMs / 1000.0).toLong()
}
