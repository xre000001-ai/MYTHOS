package app.mythos.core.model

import kotlinx.serialization.Serializable

@Serializable
enum class AddonStreamRetryMode(val label: String) {
    /** Single normal fetch (default). */
    OFF("Off"),

    /** Start attempt #1 at t=0, wait delaySeconds, then fire attempt #2 and show only attempt #2's result. */
    AFTER_DELAY("After delay"),

    /** Wait until attempt #1 finishes, discard its result, immediately run attempt #2, and show only attempt #2's result. */
    AFTER_FIRST_RESPONSE("After 1st response"),
}

@Serializable
data class AddonStreamRetryConfig(
    val mode: AddonStreamRetryMode = AddonStreamRetryMode.OFF,
    val delaySeconds: Int = DEFAULT_DELAY_SECONDS,
) {
    val isEnabled: Boolean get() = mode != AddonStreamRetryMode.OFF
    val clampedDelaySeconds: Int get() = delaySeconds.coerceIn(MIN_DELAY_SECONDS, MAX_DELAY_SECONDS)

    fun badgeLabel(): String = when (mode) {
        AddonStreamRetryMode.OFF -> ""
        AddonStreamRetryMode.AFTER_DELAY -> "RETRY ${clampedDelaySeconds}s"
        AddonStreamRetryMode.AFTER_FIRST_RESPONSE -> "RETRY 1ST"
    }

    companion object {
        const val MIN_DELAY_SECONDS = 1
        const val MAX_DELAY_SECONDS = 30
        const val DEFAULT_DELAY_SECONDS = 5
    }
}
