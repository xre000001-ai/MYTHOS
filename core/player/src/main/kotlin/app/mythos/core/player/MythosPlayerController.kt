package app.mythos.core.player

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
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
    val subLabel: String = "",
    val groupIndex: Int = -1,
    val trackIndex: Int = -1,
    val widthPx: Int = 0,
    val heightPx: Int = 0,
    val bitrateKbps: Int = 0,
    val isSupported: Boolean = true,
    val isSelected: Boolean = false,
    val isAuto: Boolean = false,
)

data class TrackOption(
    val id: String,
    val label: String,
    val subLabel: String = "",
    val groupIndex: Int = -1,
    val trackIndex: Int = -1,
    val isOff: Boolean = false,
    val isSelected: Boolean = false,
    val isSupported: Boolean = true,
)

data class ExternalSubtitleInput(
    val url: String,
    val language: String,
    val label: String,
)

/**
 * Production Media3 ExoPlayer controller powering MYTHOS playback:
 * - Accurate multi-bitrate HLS/DASH/MP4 quality override (by exact group+track index + support check)
 * - Full Audio & Subtitle track selection (embedded + external SRT/VTT/ASS)
 * - Custom HTTP headers per stream (Referer / User-Agent / Origin / Cookie)
 * - Live playback state (buffering, playing, ended, real error messages)
 * - Real Audio DSP (LoudnessEnhancer >100% + Night Mode DynamicsProcessing)
 * - Playback speed, resize safety, live telemetry snapshot, decoder fallback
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
    private var currentQualityId: String = "auto"
    private var lastUrl: String = ""
    private var lastHeaders: Map<String, String> = emptyMap()
    private var lastSubtitles: List<ExternalSubtitleInput> = emptyList()
    private var decoderFallbackEnabled: Boolean = true
    private var currentSpeed: Float = 1.0f

    private val _playbackInfo = MutableStateFlow(PlaybackInfoSnapshot())
    val playbackInfo: StateFlow<PlaybackInfoSnapshot> = _playbackInfo.asStateFlow()

    private val _availableQualities = MutableStateFlow<List<QualityOption>>(emptyList())
    val availableQualities: StateFlow<List<QualityOption>> = _availableQualities.asStateFlow()

    private val _audioTracks = MutableStateFlow<List<TrackOption>>(emptyList())
    val audioTracks: StateFlow<List<TrackOption>> = _audioTracks.asStateFlow()

    private val _subtitleTracks = MutableStateFlow<List<TrackOption>>(emptyList())
    val subtitleTracks: StateFlow<List<TrackOption>> = _subtitleTracks.asStateFlow()

    private val _isBuffering = MutableStateFlow(true)
    val isBuffering: StateFlow<Boolean> = _isBuffering.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private val _endedNaturally = MutableStateFlow(false)
    val endedNaturally: StateFlow<Boolean> = _endedNaturally.asStateFlow()

    private val _selectedSpeed = MutableStateFlow(1.0f)
    val selectedSpeed: StateFlow<Float> = _selectedSpeed.asStateFlow()

    fun getOrCreatePlayer(headers: Map<String, String> = emptyMap()): ExoPlayer {
        if (headers.isNotEmpty()) {
            dataSourceFactory.setDefaultRequestProperties(headers)
        }
        exoPlayer?.let { return it }

        val renderersFactory = DefaultRenderersFactory(context)
            .setEnableDecoderFallback(decoderFallbackEnabled)
            .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)

        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(15_000, 90_000, 2_000, 4_500)
            .build()

        val player = ExoPlayer.Builder(context, renderersFactory)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
            .setTrackSelector(trackSelector)
            .setLoadControl(loadControl)
            .setSeekBackIncrementMs(10_000L)
            .setSeekForwardIncrementMs(10_000L)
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

            override fun onPlaybackStateChanged(playbackState: Int) {
                _isBuffering.value = playbackState == Player.STATE_BUFFERING
                _endedNaturally.value = playbackState == Player.STATE_ENDED
                if (playbackState == Player.STATE_READY) {
                    _errorMessage.value = null
                    dsp.attachToSession(player.audioSessionId)
                    refreshTracks(player.currentTracks)
                    refreshPlaybackInfo()
                }
            }

            override fun onTracksChanged(tracks: Tracks) {
                refreshTracks(tracks)
                refreshPlaybackInfo()
            }

            override fun onPlayerError(error: PlaybackException) {
                _isBuffering.value = false
                val cause = error.cause?.message?.take(120)
                _errorMessage.value = buildString {
                    append(error.errorCodeName)
                    if (!cause.isNullOrBlank()) {
                        append(": ")
                        append(cause)
                    }
                }
            }
        })

        exoPlayer = player
        return player
    }

    fun loadStream(
        url: String,
        startPositionMs: Long = 0L,
        headers: Map<String, String> = emptyMap(),
        subtitles: List<ExternalSubtitleInput> = emptyList(),
        initialSpeed: Float = 1.0f,
    ) {
        lastUrl = url
        lastHeaders = headers
        lastSubtitles = subtitles
        currentQualityId = "auto"
        currentSpeed = initialSpeed.coerceIn(0.25f, 3.0f)
        _selectedSpeed.value = currentSpeed
        _errorMessage.value = null
        _endedNaturally.value = false
        _isBuffering.value = true
        _availableQualities.value = emptyList()
        _audioTracks.value = emptyList()
        _subtitleTracks.value = emptyList()

        dataSourceFactory.setDefaultRequestProperties(headers)
        // Reset previous track overrides so the new stream starts cleanly on Auto
        trackSelector.setParameters(
            trackSelector.buildUponParameters()
                .clearOverrides()
                .clearVideoSizeConstraints()
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false),
        )

        val player = getOrCreatePlayer(headers)
        val subConfigs = subtitles.mapNotNull { sub ->
            if (!sub.url.startsWith("http")) return@mapNotNull null
            MediaItem.SubtitleConfiguration.Builder(Uri.parse(sub.url))
                .setMimeType(guessSubtitleMime(sub.url))
                .setLanguage(sub.language)
                .setLabel(sub.label.ifBlank { sub.language.uppercase() })
                .build()
        }

        val mediaItem = MediaItem.Builder()
            .setUri(url)
            .setSubtitleConfigurations(subConfigs)
            .build()

        player.setMediaItem(mediaItem)
        player.playbackParameters = PlaybackParameters(currentSpeed)
        player.prepare()
        if (startPositionMs > 0L) player.seekTo(startPositionMs)
        player.playWhenReady = true
    }

    fun retry() {
        if (lastUrl.isBlank()) return
        val pos = exoPlayer?.currentPosition?.coerceAtLeast(0L) ?: 0L
        loadStream(lastUrl, pos, lastHeaders, lastSubtitles, currentSpeed)
    }

    fun selectQuality(option: QualityOption) {
        val player = exoPlayer ?: return
        val builder = trackSelector.buildUponParameters()
        builder.clearOverridesOfType(C.TRACK_TYPE_VIDEO)
        builder.clearVideoSizeConstraints()

        if (option.isAuto) {
            currentQualityId = "auto"
        } else {
            val videoGroups = player.currentTracks.groups.filter { it.type == C.TRACK_TYPE_VIDEO }
            val targetGroup = videoGroups.getOrNull(option.groupIndex)
            if (targetGroup != null && option.trackIndex in 0 until targetGroup.length) {
                builder.setOverrideForType(TrackSelectionOverride(targetGroup.mediaTrackGroup, option.trackIndex))
                currentQualityId = option.id
            } else if (option.heightPx > 0) {
                builder.setMaxVideoSize(Int.MAX_VALUE, option.heightPx)
                currentQualityId = option.id
            }
        }
        trackSelector.setParameters(builder)
        refreshTracks(player.currentTracks)
    }

    fun selectAudioTrack(option: TrackOption) {
        val player = exoPlayer ?: return
        val builder = trackSelector.buildUponParameters()
        builder.clearOverridesOfType(C.TRACK_TYPE_AUDIO)
        val audioGroups = player.currentTracks.groups.filter { it.type == C.TRACK_TYPE_AUDIO }
        val group = audioGroups.getOrNull(option.groupIndex)
        if (group != null && option.trackIndex in 0 until group.length) {
            builder.setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, option.trackIndex))
        }
        trackSelector.setParameters(builder)
        refreshTracks(player.currentTracks)
    }

    fun selectSubtitleTrack(option: TrackOption) {
        val player = exoPlayer ?: return
        val builder = trackSelector.buildUponParameters()
        builder.clearOverridesOfType(C.TRACK_TYPE_TEXT)
        if (option.isOff) {
            builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
        } else {
            builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
            val textGroups = player.currentTracks.groups.filter { it.type == C.TRACK_TYPE_TEXT }
            val group = textGroups.getOrNull(option.groupIndex)
            if (group != null && option.trackIndex in 0 until group.length) {
                builder.setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, option.trackIndex))
            }
        }
        trackSelector.setParameters(builder)
        refreshTracks(player.currentTracks)
    }

    fun setPlaybackSpeed(speed: Float) {
        currentSpeed = speed.coerceIn(0.25f, 3.0f)
        _selectedSpeed.value = currentSpeed
        exoPlayer?.playbackParameters = PlaybackParameters(currentSpeed)
    }

    fun setNightMode(level: NightModeLevel) {
        exoPlayer?.let { dsp.attachToSession(it.audioSessionId) }
        dsp.applyNightMode(level)
    }

    fun setVolumeBoost(percent: Int) {
        exoPlayer?.let { dsp.attachToSession(it.audioSessionId) }
        dsp.applyVolumeBoost(percent)
    }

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

    fun refreshPlaybackInfo() {
        val player = exoPlayer ?: return
        val vFormat = player.videoFormat
        val aFormat = player.audioFormat
        val counters = player.videoDecoderCounters
        val dropped = counters?.droppedBufferCount ?: 0
        val bufferedSec = ((player.bufferedPosition - player.currentPosition).coerceAtLeast(0L)) / 1000f
        val bitrateKbps = (((vFormat?.bitrate ?: 0).coerceAtLeast(0)) + ((aFormat?.bitrate ?: 0).coerceAtLeast(0))) / 1000
        _playbackInfo.value = PlaybackInfoSnapshot(
            videoCodec = vFormat?.sampleMimeType ?: "—",
            audioCodec = aFormat?.sampleMimeType ?: "—",
            resolution = if (vFormat != null && vFormat.width > 0) "${vFormat.width}×${vFormat.height}" else "—",
            fps = vFormat?.frameRate?.takeIf { it > 0f } ?: 0f,
            bitrateKbps = bitrateKbps,
            droppedFrames = dropped,
            bufferAheadSec = bufferedSec,
            isHardwareDecoded = decoderFallbackEnabled,
        )
    }

    private fun refreshTracks(tracks: Tracks) {
        // 1. Video qualities — preserve distinct bitrates & exact indices!
        val videoGroups = tracks.groups.filter { it.type == C.TRACK_TYPE_VIDEO }
        val qList = mutableListOf(
            QualityOption(
                id = "auto",
                label = "Auto (Adaptive)",
                subLabel = "Best for current network",
                isAuto = true,
                isSelected = currentQualityId == "auto",
            ),
        )
        videoGroups.forEachIndexed { gIdx, group ->
            for (tIdx in 0 until group.length) {
                val f = group.getTrackFormat(tIdx)
                val supported = group.isTrackSupported(tIdx)
                val kbps = if (f.bitrate > 0) f.bitrate / 1000 else 0
                val fpsLabel = if (f.frameRate > 0f) " · ${f.frameRate.toInt()}fps" else ""
                val codecShort = f.sampleMimeType?.substringAfter("/")?.uppercase().orEmpty()
                val heightLabel = if (f.height > 0) "${f.height}p" else "Video ${tIdx + 1}"
                val id = "v_${gIdx}_${tIdx}"
                qList += QualityOption(
                    id = id,
                    label = heightLabel + if (kbps > 0) " · ${"%.1f".format(kbps / 1000f)} Mbps" else "",
                    subLabel = buildString {
                        if (f.width > 0 && f.height > 0) append("${f.width}×${f.height}")
                        if (codecShort.isNotBlank()) append(" · $codecShort")
                        append(fpsLabel)
                        if (!supported) append(" · Unsupported")
                    }.trimStart(' ', '·'),
                    groupIndex = gIdx,
                    trackIndex = tIdx,
                    widthPx = f.width,
                    heightPx = f.height,
                    bitrateKbps = kbps,
                    isSupported = supported,
                    isSelected = currentQualityId == id,
                )
            }
        }
        _availableQualities.value = qList.sortedWith(
            compareByDescending<QualityOption> { it.isAuto }
                .thenByDescending { it.heightPx }
                .thenByDescending { it.bitrateKbps },
        )

        // 2. Audio tracks
        val audioGroups = tracks.groups.filter { it.type == C.TRACK_TYPE_AUDIO }
        val aList = mutableListOf<TrackOption>()
        audioGroups.forEachIndexed { gIdx, group ->
            for (tIdx in 0 until group.length) {
                val f = group.getTrackFormat(tIdx)
                val lang = f.language?.uppercase()?.ifBlank { null } ?: "Track ${aList.size + 1}"
                val ch = if (f.channelCount > 0) "${f.channelCount}ch" else ""
                val codec = f.sampleMimeType?.substringAfter("/")?.uppercase().orEmpty()
                aList += TrackOption(
                    id = "a_${gIdx}_${tIdx}",
                    label = f.label ?: lang,
                    subLabel = listOf(lang, ch, codec).filter { it.isNotBlank() }.joinToString(" · "),
                    groupIndex = gIdx,
                    trackIndex = tIdx,
                    isSelected = group.isTrackSelected(tIdx),
                    isSupported = group.isTrackSupported(tIdx),
                )
            }
        }
        _audioTracks.value = aList

        // 3. Subtitle / Text tracks
        val textGroups = tracks.groups.filter { it.type == C.TRACK_TYPE_TEXT }
        val anyTextSelected = textGroups.any { it.isSelected }
        val sList = mutableListOf(
            TrackOption(
                id = "sub_off",
                label = "Off",
                subLabel = "Disable subtitles",
                isOff = true,
                isSelected = !anyTextSelected,
            ),
        )
        textGroups.forEachIndexed { gIdx, group ->
            for (tIdx in 0 until group.length) {
                val f = group.getTrackFormat(tIdx)
                val lang = f.language?.uppercase().orEmpty()
                sList += TrackOption(
                    id = "s_${gIdx}_${tIdx}",
                    label = f.label ?: lang.ifBlank { "Subtitle ${sList.size}" },
                    subLabel = listOf(lang, f.sampleMimeType?.substringAfter("/")?.uppercase().orEmpty())
                        .filter { it.isNotBlank() }.joinToString(" · "),
                    groupIndex = gIdx,
                    trackIndex = tIdx,
                    isSelected = group.isTrackSelected(tIdx),
                    isSupported = group.isTrackSupported(tIdx),
                )
            }
        }
        _subtitleTracks.value = sList
    }

    private fun guessSubtitleMime(url: String): String = when {
        url.contains(".vtt", true) -> MimeTypes.TEXT_VTT
        url.contains(".ass", true) || url.contains(".ssa", true) -> MimeTypes.TEXT_SSA
        url.contains(".ttml", true) || url.contains(".xml", true) -> MimeTypes.APPLICATION_TTML
        else -> MimeTypes.APPLICATION_SUBRIP
    }

    fun release() {
        dsp.release()
        exoPlayer?.release()
        exoPlayer = null
        currentQualityId = "auto"
        _availableQualities.value = emptyList()
        _audioTracks.value = emptyList()
        _subtitleTracks.value = emptyList()
        _errorMessage.value = null
        _isBuffering.value = false
    }
}
