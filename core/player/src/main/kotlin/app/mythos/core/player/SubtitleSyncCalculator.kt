package app.mythos.core.player

/**
 * Sync-by-Ear subtitle offset calculator.
 * User taps "Heard" when dialogue speaks and "Saw" when the matching subtitle renders,
 * in either order; returns the corrected subtitle offset delta in milliseconds.
 */
class SubtitleSyncCalculator {
    private var heardTimestampMs: Long? = null
    private var sawTimestampMs: Long? = null

    fun markHeard(nowMs: Long): Long? {
        heardTimestampMs = nowMs
        return computeIfReady()
    }

    fun markSaw(nowMs: Long): Long? {
        sawTimestampMs = nowMs
        return computeIfReady()
    }

    fun reset() {
        heardTimestampMs = null
        sawTimestampMs = null
    }

    private fun computeIfReady(): Long? {
        val heard = heardTimestampMs ?: return null
        val saw = sawTimestampMs ?: return null
        val delta = heard - saw
        reset()
        return delta.coerceIn(-30_000L, 30_000L)
    }
}
