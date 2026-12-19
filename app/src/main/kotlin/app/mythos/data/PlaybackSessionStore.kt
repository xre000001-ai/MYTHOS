package app.mythos.data

import app.mythos.core.player.ExternalSubtitleInput
import javax.inject.Inject
import javax.inject.Singleton

data class ActivePlaybackSession(
    val title: String,
    val streamUrl: String,
    val headers: Map<String, String> = emptyMap(),
    val subtitles: List<ExternalSubtitleInput> = emptyList(),
    val mediaId: String = "",
    val mediaType: String = "movie",
    val episodeKey: String = "main",
    val startPositionMs: Long = 0L,
    val providerName: String = "",
    val streamLabel: String = "",
)

/**
 * In-memory handoff store for the active playback session.
 * Prevents Navigation route truncation/encoding failures on long signed CDN URLs,
 * multi-header proxy maps, and external subtitle lists.
 */
@Singleton
class PlaybackSessionStore @Inject constructor() {
    @Volatile
    var current: ActivePlaybackSession? = null
}
