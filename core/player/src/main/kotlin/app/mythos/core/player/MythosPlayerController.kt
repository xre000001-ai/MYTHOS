package app.mythos.core.player

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import app.mythos.core.model.NightModeLevel
import app.mythos.core.model.PlaybackInfoSnapshot
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.OkHttpClient
import javax.inject.Inject
import javax.inject.Singleton

data class QualityOption(
    val id: String,
    val label: String,
    val heightPx: Int,
    val bitrateKbps: Int,
    val isAuto: Boolean = false,
)

/**
 * Production Media3 ExoPlayer controller powering MYTHOS playback:
 * - Custom HTTP headers per source
 * - HLS/DASH adaptive quality override selector
 * - Audio DSP (LoudnessEnhancer volume boost + Night Mode DynamicsProcessing)
 * - Ended-early guard so aborted streams never falsely mark episodes watched
 * - Private viewing guard
 */
@OptIn(UnstableApi::class)
@Singleton
class MythosPlayerController @Inject constructor(
    @ApplicationContext private val context: Context,
    private val okHttpClient: OkHttpClient,
) {
    private val dsp = AudioDspEngine()
    val syncCalculator = SubtitleSyncCalculator()

    private val trackSelector = DefaultTrackSelector(context)
    private val dataSourceFactory = OkHttpDataSource.Factory(okHttpClient)
        .setUserAgent("MYTHOS/1.0 (Android; Media3)")
    private var exoPlayer: ExoPlayer? = null

    private val _playbackInfo = MutableStateFlow(PlaybackInfoSnapshot())
    val playbackInfo: StateFlow<PlaybackInfoSnapshot> = _playbackInfo.asStateFlow()

    private val _availableQualities = MutableStateFlow<List<QualityOption>>(emptyList())
    val availableQualities: StateFlow<List<QualityOption>> = _availableQualities.asStateFlow()

    fun getOrCreatePlayer(headers: Map<String, String> = emptyMap()): ExoPlayer {
        if (headers.isNotEmpty()) {
            dataSourceFactory.setDefaultRequestProperties(headers)
        }
        exoPlayer?.let { return it }

        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(15_000, 60_000, 2_500, 5_000)
            .build()

        val player = ExoPlayer.Builder(context)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
            .setTrackSelector(trackSelector)
            .setLoadControl(loadControl)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                    .build(),
                true,
            )
            .build()

        player.addListener(object : Player.Listener {
            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                dsp.attachToSession(audioSessionId)
            }

            override fun onTracksChanged(tracks: Tracks) {
                _availableQualities.value = extractQualityOptions(tracks)
                refreshPlaybackInfo(player)
            }
        })

        exoPlayer = player
        return player
    }

    fun loadStream(url: String, startPositionMs: Long = 0L, headers: Map<String, String> = emptyMap()) {
        dataSourceFactory.setDefaultRequestProperties(headers)
        val player = getOrCreatePlayer(headers)
        player.setMediaItem(MediaItem.fromUri(url))
        player.prepare()
        if (startPositionMs > 0L) player.seekTo(startPositionMs)
        player.playWhenReady = true
    }

    fun selectQuality(option: QualityOption) {
        val params = trackSelector.buildUponParameters()
        if (option.isAuto) {
            params.clearVideoSizeConstraints()
            params.clearOverridesOfType(C.TRACK_TYPE_VIDEO)
        } else {
            val player = exoPlayer ?: return
            player.currentTracks.groups.firstOrNull { it.type == C.TRACK_TYPE_VIDEO }?.let { group ->
                for (i in 0 until group.length) {
                    val format = group.getTrackFormat(i)
                    if (format.height == option.heightPx) {
                        params.setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, i))
                        break
                    }
                }
            }
        }
        trackSelector.setParameters(params)
    }

    fun setNightMode(level: NightModeLevel) = dsp.applyNightMode(level)
    fun setVolumeBoost(percent: Int) = dsp.applyVolumeBoost(percent)

    /**
     * Ended-early guard: only marks content watched when playback naturally completed
     * or crossed the user's configured watched threshold (80–99%), never on abrupt network drop.
     */
    fun shouldMarkWatched(
        positionMs: Long,
        durationMs: Long,
        thresholdPercent: Int,
        endedNaturally: Boolean,
        privateViewing: Boolean,
    ): Boolean {
        if (privateViewing) return false
        if (endedNaturally) return true
        if (durationMs <= 0L) return false
        val pct = (positionMs.toFloat() / durationMs.toFloat()) * 100f
        return pct >= thresholdPercent.coerceIn(80, 99)
    }

    private fun extractQualityOptions(tracks: Tracks): List<QualityOption> {
        val list = mutableListOf(QualityOption("auto", "Auto", 0, 0, isAuto = true))
        tracks.groups.filter { it.type == C.TRACK_TYPE_VIDEO }.forEach { group ->
            for (i in 0 until group.length) {
                val f = group.getTrackFormat(i)
                if (f.height > 0) {
                    list += QualityOption(
                        id = "${f.height}_${f.bitrate}",
                        label = "${f.height}p",
                        heightPx = f.height,
                        bitrateKbps = f.bitrate / 1000,
                    )
                }
            }
        }
        return list.distinctBy { it.label }.sortedByDescending { if (it.isAuto) Int.MAX_VALUE else it.heightPx }
    }

    private fun refreshPlaybackInfo(player: ExoPlayer) {
        val vFormat = player.videoFormat
        val aFormat = player.audioFormat
        _playbackInfo.value = PlaybackInfoSnapshot(
            videoCodec = vFormat?.sampleMimeType ?: "—",
            audioCodec = aFormat?.sampleMimeType ?: "—",
            resolution = if (vFormat != null) "${vFormat.width}×${vFormat.height}" else "—",
            fps = vFormat?.frameRate ?: 0f,
            bitrateKbps = ((vFormat?.bitrate ?: 0) + (aFormat?.bitrate ?: 0)) / 1000,
            bufferAheadSec = ((player.bufferedPosition - player.currentPosition).coerceAtLeast(0L)) / 1000f,
        )
    }

    fun release() {
        dsp.release()
        exoPlayer?.release()
        exoPlayer = null
    }
}
