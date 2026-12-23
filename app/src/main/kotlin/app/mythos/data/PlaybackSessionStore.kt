package app.mythos.data

import app.mythos.core.model.NextEpisodeInfo
import app.mythos.core.player.ExternalSubtitleInput
import javax.inject.Inject
import javax.inject.Singleton

data class FallbackStreamCandidate(
    val url: String,
    val headers: Map<String, String> = emptyMap(),
    val providerName: String = "",
    val addonDisplayName: String = "",
    val streamLabel: String = "",
    val rawDescription: String = "",
    val bingeGroup: String = "",
    val subtitles: List<ExternalSubtitleInput> = emptyList(),
)

data class ActivePlaybackSession(
    val title: String,
    val streamUrl: String,
    val headers: Map<String, String> = emptyMap(),
    val subtitles: List<ExternalSubtitleInput> = emptyList(),
    val mediaId: String = "",
    val mediaType: String = "movie",
    val episodeKey: String = "main",
    val sourceAddonId: String = "",
    val startPositionMs: Long = 0L,
    val providerName: String = "",
    val streamLabel: String = "",
    val bingeGroup: String = "",
    val logoUrl: String? = null,
    val backdropUrl: String? = null,
    val posterUrl: String? = null,
    val overview: String = "",
    val releaseInfo: String = "",
    val seasonNumber: Int? = null,
    val episodeNumber: Int? = null,
    val episodeTitle: String? = null,
    val introStartSec: Int? = null,
    val introEndSec: Int? = null,
    val recapEndSec: Int? = null,
    val outroStartSec: Int? = null,
    val nextEpisode: NextEpisodeInfo? = null,
    val fallbackStreams: List<FallbackStreamCandidate> = emptyList(),
    val allSources: List<FallbackStreamCandidate> = emptyList(),
)

/**
 * In-memory handoff store for the active playback session.
 * Prevents Navigation route truncation/encoding failures on long signed CDN URLs,
 * multi-header proxy maps, external subtitle lists, and fallback source queues.
 */
@Singleton
class PlaybackSessionStore @Inject constructor() {
    @Volatile
    var current: ActivePlaybackSession? = null

    /** Tracks consecutive auto-played episodes for the "Still watching?" prompt. */
    @Volatile
    var consecutiveAutoPlayCount: Int = 0
}
