package app.mythos.core.designsystem.components

/**
 * Pure passthrough helper — returns the exact image URL supplied by the addon untouched
 * (Stremio / Nuvio strict addon-only parity: zero URL rewriting, zero guessing CDN variants).
 */
object ImageUrlUpgrader {
    fun upgrade(
        url: String?,
        @Suppress("UNUSED_PARAMETER") preferHighResBackdrop: Boolean = false,
        @Suppress("UNUSED_PARAMETER") preferOriginalBackdrop: Boolean = false,
    ): String? = url?.trim()?.takeIf { it.isNotEmpty() }
}
