package app.mythos.ai.domain

/**
 * One turn of the conversation.
 *
 * A turn is one of three things, and which one it is decides how every wire serializes it:
 *
 * - a plain message — [role] is "user" or "assistant", [text] is the message;
 * - an assistant turn that **asked for tools** — [toolCalls] is what it asked for;
 * - the tools' reply — [role] is "assistant" for Gemini (which has no tool role) or "tool" for the
 *   OpenAI shape, and [toolResults] carries their answers.
 *
 * Tool support is the difference between an assistant that can only remember and one that can look
 * something up, so the shape is explicit rather than flattened into the text of a message.
 */
data class ChatTurn(
    val role: String,
    val text: String,
    val toolCalls: List<AiToolCall> = emptyList(),
    val toolResults: List<AiToolResult> = emptyList(),
) {
    val isUser: Boolean get() = role == "user"

    /** True when this turn exists only to carry tool plumbing, not prose. */
    val isToolTurn: Boolean get() = toolCalls.isNotEmpty() || toolResults.isNotEmpty()
}

/** One tool the model asked to run. [argumentsJson] is the provider's own JSON for the arguments. */
data class AiToolCall(
    val id: String,
    val name: String,
    val argumentsJson: String,
    /**
     * The provider's own opaque token for this call, replayed verbatim with the call.
     *
     * Gemini 3.x attaches a `thoughtSignature` to every `functionCall` and refuses the next request
     * with a 400 if the call comes back without it ("Function call is missing a thought_signature in
     * functionCall parts"). Measured against the live API — the call and its response cannot be sent
     * as a pair without carrying it. OpenAI-compatible providers send nothing here.
     */
    val signature: String? = null,
)

/** The answer handed back to the model for one [AiToolCall]. */
data class AiToolResult(val id: String, val name: String, val content: String)

/**
 * A tool this app offers to the model.
 *
 * [parametersJson] is a JSON Schema object; the model decides when to call it, the app decides what
 * it does. Nothing here is provider specific — each wire translates it into its own dialect.
 */
data class AiToolSpec(val name: String, val description: String, val parametersJson: String)

/** Everything the chat engine can emit while answering. */
sealed interface AiEvent {
    /** Which provider + model is actually answering this turn (may change after a failover). */
    data class Route(
        val providerId: String,
        val model: String,
        /** Slot of the key that is answering, so usage can be counted per key, not per provider. */
        val keySlot: Int = 0,
    ) : AiEvent

    /** A provider gave up and the engine moved on. [reason] is human readable, already in English. */
    data class Failover(val fromProvider: String, val toProvider: String, val reason: String) : AiEvent

    /**
     * What the provider itself said about this key's remaining quota, read from the response
     * headers of the request that just ran. Groq, OpenAI, OpenRouter and Anthropic all publish
     * these; Gemini publishes none, so no event is emitted for it rather than a guess.
     */
    data class Limits(val rateLimit: AiRateLimit) : AiEvent

    /**
     * The model the provider says it ran, read from the first streamed frame. Providers do remap
     * ids (aliases, dated snapshots), and a model's own claim about which version it is means
     * nothing — "ask it which model you are" is how a 3.5 selection gets described as 1.5.
     */
    data class Reported(
        val providerId: String,
        val model: String,
        /** The provider's build fingerprint for the deployment that answered, when it sends one. */
        val fingerprint: String? = null,
    ) : AiEvent

    data class Delta(val text: String) : AiEvent

    /**
     * The model thinking out loud, not the answer.
     *
     * Reasoning models (gpt-oss on Groq, DeepSeek R1, QwQ) stream their chain of thought in a
     * separate field. It used to be spliced into the reply, so an answer began with paragraphs of
     * the model arguing with itself — and with a built-in web search the thinking is long, because
     * it includes deciding what to search for. It is kept apart here: [AiHttp] uses it as the reply
     * only when nothing else was ever produced.
     */
    data class Thinking(val text: String) : AiEvent

    /**
     * A tool the model wants run. Emitted once per call, after the stream that carried it has been
     * assembled — the fragments themselves arrive as [ToolCallDelta].
     */
    data class ToolCall(val call: AiToolCall) : AiEvent

    /**
     * One fragment of a tool call, straight from a stream.
     *
     * Providers disagree on how a call arrives: Gemini sends the whole thing in one frame, OpenAI
     * streams the function name once and then the arguments in pieces, Anthropic opens a content
     * block, streams JSON into it and closes it. Keeping the fragments separate means the wires stay
     * stateless and the engine does the assembling, once, for all of them.
     */
    data class ToolCallDelta(
        val index: Int,
        val id: String?,
        val name: String?,
        val argumentsFragment: String?,
        /** See [AiToolCall.signature] — Gemini's `thoughtSignature`, when the frame carried one. */
        val signature: String? = null,
    ) : AiEvent
    data object Done : AiEvent
    data class Failure(val failure: AiFailure) : AiEvent
}

/**
 * A failure classified into the shapes the engine and the UI react to.
 *
 * The classification is what makes automatic failover possible: [AUTH], [QUOTA], [NETWORK] and
 * [SERVER] mean "this provider cannot answer right now, try the next one", while [MODEL] and
 * [CONFIG] mean "this provider is fine but this model is not, try a different model first".
 */
data class AiFailure(
    val kind: Kind,
    val message: String,
    val retryAfterSec: Long? = null,
) {
    enum class Kind {
        AUTH,
        QUOTA,
        MODEL,
        CONFIG,
        NETWORK,
        SERVER,
        UNKNOWN,
        ;

        /** True when switching to another provider is the right move. */
        val isProviderFatal: Boolean
            get() = this == AUTH || this == QUOTA || this == NETWORK || this == SERVER
    }
}

/** 131072 -> "131K", 65536 -> "65K", 1000000 -> "1M". Zero stays blank: no ceiling is shown. */
internal fun tokenLabel(n: Int): String = when {
    n >= 1_000_000 -> "${n / 1_000_000}M"
    n >= 1_000 -> "${n / 1_000}K"
    else -> ""
}

/**
 * One callable model, described by the provider itself.
 *
 * Everything except [id] comes from that provider's own `/models` reply, fetched with the user's
 * key — never from a table in this app. Groq, for example, returns context_window,
 * max_completion_tokens, input/output modalities, supported_features and pricing per model;
 * Gemini returns inputTokenLimit/outputTokenLimit; Anthropic returns display_name only. Fields a
 * provider does not publish stay at their defaults, and the UI hides what it does not have.
 */
/**
 * What a model does, decided from the provider's own `output_modalities` when it publishes them and
 * from the id when it does not. Never used to hide a model — only to group it and to know which
 * request shape to send.
 */
enum class ModelKind { TEXT, IMAGE, AUDIO, EMBED, OTHER }

data class AiModelInfo(
    val id: String,
    val label: String = "",
    val contextWindow: Int = 0,
    val maxOutput: Int = 0,
    val inputModalities: List<String> = emptyList(),
    val outputModalities: List<String> = emptyList(),
    val features: List<String> = emptyList(),
) {
    /**
     * What this model actually does.
     *
     * The catalogue used to delete everything that was not a text chat model before the picker
     * ever saw it — dall-e, gpt-image, imagen, flux, stable-diffusion, whisper, tts, embeddings,
     * moderation, rerank. That is why image models "did not work": they were not on the list, and
     * nothing in the AI layer could reach them. A model the provider returned is a model the user
     * paid for; deciding for them that it does not exist is the limitation, not a feature.
     */
    val kind: ModelKind
        get() {
            val out = outputModalities.map { it.lowercase() }
            val lower = id.lowercase()
            return when {
                out.any { it == "image" } || IMAGE_IDS.any { lower.contains(it) } -> ModelKind.IMAGE
                out.any { it == "audio" } || AUDIO_IDS.any { lower.contains(it) } -> ModelKind.AUDIO
                EMBED_IDS.any { lower.contains(it) } -> ModelKind.EMBED
                OTHER_IDS.any { lower.contains(it) } -> ModelKind.OTHER
                else -> ModelKind.TEXT
            }
        }

    /** Text-in, text-out: the only kind the chat ladder may use for a conversation. */
    val isTextChat: Boolean get() = kind == ModelKind.TEXT

    /** Context window as the app shows it ("131K"), or "" when the provider published none. */
    val contextLabel: String
        get() = tokenLabel(contextWindow)

    /**
     * One dim line under the model name with everything the provider's /models reply carried:
     * context, max output, modalities and up to two capabilities. Parts the provider did not
     * publish are dropped, so nothing here is invented.
     */
    val detailLine: String
        get() = buildList {
            contextLabel.takeIf { it.isNotEmpty() }?.let { add("%s ctx".format(it)) }
            tokenLabel(maxOutput).takeIf { it.isNotEmpty() }?.let { add("%s out".format(it)) }
            val input = inputModalities.joinToString("/")
            val output = outputModalities.joinToString("/")
            when {
                input.isNotEmpty() && output.isNotEmpty() && input != output -> add("%s\u2192%s".format(input, output))
                input.isNotEmpty() -> add(input)
                output.isNotEmpty() -> add(output)
            }
            if (features.isNotEmpty()) add(features.take(2).joinToString(", "))
        }.joinToString(" \u00b7 ")

    /** Presentation hint computed from the id, because providers rarely label a model's class. */
    val family: String
        get() {
            val lower = id.lowercase()
            return when {
                "vision" in lower -> "vision"
                "flash-lite" in lower || "20b" in lower || "mini" in lower || "nano" in lower -> "fast"
                "120b" in lower || "pro" in lower || "opus" in lower || "sonnet" in lower -> "strong"
                "code" in lower -> "code"
                else -> "chat"
            }
        }

    fun encode(): String = buildString {
        append(id.replace('\t', ' '))
        append('\t').append(contextWindow)
        append('\t').append(maxOutput)
        append('\t').append(label.replace('\t', ' '))
    }

    companion object {
        /**
         * Id fragments that identify a model's class. These are classification hints now, not a
         * filter: each one decides which group a model is listed under, and a model that matches
         * nothing keeps working as a chat model exactly as before.
         */
        private val IMAGE_IDS = listOf(
            "dall-e", "gpt-image", "imagen", "flux", "stable-diffusion", "sdxl", "kolors",
            "cogview", "recraft", "ideogram", "photon", "seedream", "playground-v",
            // Gemini names its image models after the word itself: gemini-2.5-flash-image,
            // gemini-2.0-flash-preview-image-generation.
            "-image", "image-generation",
        )
        private val AUDIO_IDS = listOf(
            "whisper", "tts", "orpheus", "audio", "transcribe", "speech", "voice",
        )
        private val EMBED_IDS = listOf("embed", "rerank", "aqa")
        // Video and safety models: listed, but not something a chat turn can use.
        private val OTHER_IDS = listOf("guard", "safeguard", "moderation", "classifier", "ocr", "veo", "sora")

        fun decode(line: String): AiModelInfo? {
            val parts = line.split('\t')
            val id = parts.firstOrNull()?.trim().orEmpty()
            if (id.isBlank()) return null
            return AiModelInfo(
                id = id,
                contextWindow = parts.getOrNull(1)?.toIntOrNull() ?: 0,
                maxOutput = parts.getOrNull(2)?.toIntOrNull() ?: 0,
                label = parts.getOrNull(3).orEmpty(),
            )
        }

        fun isChatId(id: String): Boolean = AiModelInfo(id).kind == ModelKind.TEXT
    }
}

/** Rolling health of a provider, kept in memory for the switcher's status dots. */
data class ProviderHealth(
    val providerId: String,
    val lastOkAtMs: Long = 0L,
    val lastFailure: String? = null,
    val lastFailureAtMs: Long = 0L,
) {
    val isHealthy: Boolean get() = lastOkAtMs > 0L && lastOkAtMs > lastFailureAtMs
    val hasFailed: Boolean get() = lastFailure != null && lastFailureAtMs > lastOkAtMs
}

/**
 * The provider's own accounting for one key, taken from response headers:
 *
 *   Groq / OpenAI   x-ratelimit-limit-requests, -remaining-requests, -reset-requests, -limit-tokens…
 *   Anthropic       anthropic-ratelimit-requests-limit, -remaining, -reset, -tokens-remaining…
 *   OpenRouter      x-ratelimit-limit, -remaining, -reset
 *
 * Everything is nullable because no provider publishes the full set, and showing a number a
 * provider did not send would be exactly the kind of invented detail this type exists to avoid.
 */
data class AiRateLimit(
    val providerId: String,
    val requestsLimit: Int? = null,
    val requestsRemaining: Int? = null,
    val tokensLimit: Int? = null,
    val tokensRemaining: Int? = null,
    val resetInSec: Long? = null,
    val atMs: Long = 0L,
    /** Pool slot of the key that produced these headers, so quota can be shown per key. */
    val keySlot: Int = -1,
) {
    val hasData: Boolean
        get() = requestsLimit != null || requestsRemaining != null ||
            tokensLimit != null || tokensRemaining != null

    /** How long until the window resets, counting from the moment the headers arrived. */
    fun resetRemainingSec(nowMs: Long = System.currentTimeMillis()): Long? {
        val reset = resetInSec ?: return null
        val elapsed = ((nowMs - atMs).coerceAtLeast(0L)) / 1000L
        return reset - elapsed
    }

    /** "99/100 requests left · resets 14m" — only the parts the provider actually sent. */
    fun summary(): String = buildString {
        val limit = requestsLimit
        val left = requestsRemaining
        when {
            left != null && limit != null -> append("$left/$limit requests left")
            left != null -> append("$left requests left")
            limit != null -> append("$limit requests per window")
        }
        if (tokensRemaining != null) {
            if (isNotEmpty()) append(" · ")
            append("${tokensRemaining} tokens left")
        }
        val reset = resetRemainingSec()
        if (reset != null) {
            if (isNotEmpty()) append(" · ")
            append(
                when {
                    reset >= 3600 -> "resets in ${reset / 3600}h"
                    reset >= 60 -> "resets in ${reset / 60}m"
                    reset > 0 -> "resets in ${reset}s"
                    else -> "window reset"
                },
            )
        }
    }
}
