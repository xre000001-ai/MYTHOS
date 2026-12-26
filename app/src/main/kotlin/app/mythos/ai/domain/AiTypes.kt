package app.mythos.ai.domain

/** One turn of the conversation. [role] is "user" or "assistant". */
data class ChatTurn(val role: String, val text: String) {
    val isUser: Boolean get() = role == "user"
}

/** Everything the chat engine can emit while answering. */
sealed interface AiEvent {
    /** Which provider + model is actually answering this turn (may change after a failover). */
    data class Route(val providerId: String, val model: String) : AiEvent

    /** A provider gave up and the engine moved on. [reason] is human readable, already in English. */
    data class Failover(val fromProvider: String, val toProvider: String, val reason: String) : AiEvent

    data class Delta(val text: String) : AiEvent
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

/** One callable model as the provider itself described it. */
data class AiModel(
    val id: String,
    val providerId: String,
    val fetchedAtMs: Long = 0L,
) {
    /** Cheap presentation hint: reasoning/vision/lite families get a badge in the switcher. */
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
