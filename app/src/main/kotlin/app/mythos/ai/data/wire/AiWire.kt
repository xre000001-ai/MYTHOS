package app.mythos.ai.data.wire

import app.mythos.ai.domain.AiEvent
import app.mythos.ai.domain.AiProtocol
import app.mythos.ai.domain.AiProviderSpec
import app.mythos.ai.domain.ChatTurn
import okhttp3.Request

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

    fun chatRequest(
        spec: AiProviderSpec,
        base: String,
        apiKey: String,
        model: String,
        system: String,
        turns: List<ChatTurn>,
    ): Request

    fun modelsRequest(spec: AiProviderSpec, base: String, apiKey: String): Request

    /** One `data:` payload -> an event, or null when the chunk carries no text. */
    fun parseChunk(payload: String): AiEvent?

    /** For gateways that ignore `stream:true` and hand back a single JSON body. */
    fun extractWholeBody(body: String): String

    fun parseModels(raw: String): List<String>
}

object AiWires {
    fun of(protocol: AiProtocol): AiWire = when (protocol) {
        AiProtocol.OPENAI -> OpenAiWire
        AiProtocol.GEMINI -> GeminiWire
        AiProtocol.ANTHROPIC -> AnthropicWire
    }
}

internal const val USER_AGENT = "MYTHOS-Android/2.1.0"
internal const val ANTHROPIC_VERSION = "2026-10-21"

/** Model ids that are definitely not chat models, so they never clutter the picker. */
internal val NON_CHAT_MARKERS = listOf(
    "whisper", "orpheus", "guard", "embed", "tts", "dall-e", "moderation",
    "rerank", "stable-diffusion", "flux", "aqa", "imagen", "veo", "audio", "transcribe",
)
