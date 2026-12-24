package app.mythos.core.player.mpv

import `is`.xyz.mpv.MPVNode

/**
 * Direct port of NuvioTV's MpvPlaybackFailure (GPL-3.0).
 * Only explicit libmpv errors trigger fallback; EOF, stop and playlist redirects do not.
 */
internal fun mpvPlaybackFailure(event: MPVNode): String? {
    if (event["reason"]?.asString() != "error") return null
    return event["error"]?.asString()?.takeIf { it.isNotBlank() } ?: "libmpv playback failed"
}
