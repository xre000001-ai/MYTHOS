package app.mythos.ui.player

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.mythos.core.database.WatchProgressDao
import app.mythos.core.database.WatchProgressEntity
import app.mythos.core.model.DecoderMode
import app.mythos.core.model.NightModeLevel
import app.mythos.core.model.PlaybackInfoSnapshot
import app.mythos.core.player.ExternalSubtitleInput
import app.mythos.core.player.MythosPlayerController
import app.mythos.core.player.QualityOption
import app.mythos.core.player.TrackOption
import app.mythos.core.preferences.MythosPreferencesRepository
import app.mythos.data.ActivePlaybackSession
import app.mythos.data.PlaybackSessionStore
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class PlayerViewModel @Inject constructor(
    val controller: MythosPlayerController,
    private val sessionStore: PlaybackSessionStore,
    private val watchProgressDao: WatchProgressDao,
    private val prefsRepo: MythosPreferencesRepository,
) : ViewModel() {

    private val persistScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val session: ActivePlaybackSession? get() = sessionStore.current

    val playerFlow = controller.playerFlow
    val decoderMode: StateFlow<DecoderMode> = controller.decoderMode
    val decoderNotice: StateFlow<String?> = controller.decoderNotice
    val ffmpegAvailable: Boolean get() = controller.ffmpegAvailable
    val ffmpegVersion: String get() = controller.ffmpegVersion

    val playbackInfo: StateFlow<PlaybackInfoSnapshot> = controller.playbackInfo
    val availableQualities: StateFlow<List<QualityOption>> = controller.availableQualities
    val audioTracks: StateFlow<List<TrackOption>> = controller.audioTracks
    val subtitleTracks: StateFlow<List<TrackOption>> = controller.subtitleTracks
    val isBuffering: StateFlow<Boolean> = controller.isBuffering
    val errorMessage: StateFlow<String?> = controller.errorMessage
    val endedNaturally: StateFlow<Boolean> = controller.endedNaturally
    val selectedSpeed: StateFlow<Float> = controller.selectedSpeed

    fun startActiveSession(
        initialSpeed: Float,
        preferredAudioLanguage: String,
        preferredSubtitleLanguage: String,
        decoderMode: DecoderMode,
    ) {
        val s = sessionStore.current ?: return
        controller.loadStream(
            url = s.streamUrl,
            startPositionMs = s.startPositionMs,
            headers = s.headers,
            subtitles = s.subtitles,
            initialSpeed = initialSpeed,
            preferredAudioLanguage = preferredAudioLanguage,
            preferredSubtitleLanguage = preferredSubtitleLanguage,
            decoderMode = decoderMode,
        )
    }

    fun switchDecoderMode(mode: DecoderMode, persist: Boolean = true) {
        controller.switchDecoderMode(mode)
        if (persist) {
            viewModelScope.launch { prefsRepo.setDecoderMode(mode) }
        }
    }

    fun clearDecoderNotice() = controller.clearDecoderNotice()

    fun retry() = controller.retry()
    fun refreshInfo() = controller.refreshPlaybackInfo()
    fun setVolumeBoost(percent: Int) = controller.setVolumeBoost(percent)
    fun setNightMode(level: NightModeLevel) = controller.setNightMode(level)
    fun selectQuality(option: QualityOption) = controller.selectQuality(option)
    fun selectAudio(option: TrackOption) = controller.selectAudioTrack(option)
    fun selectSubtitle(option: TrackOption) = controller.selectSubtitleTrack(option)
    fun setSpeed(speed: Float) = controller.setPlaybackSpeed(speed)

    fun addExternalSubtitle(url: String, label: String = "External") {
        val clean = url.trim()
        if (clean.isBlank()) return
        controller.addExternalSubtitleAtRuntime(
            ExternalSubtitleInput(url = clean, language = "und", label = label.ifBlank { "External" }),
        )
    }

    fun applySubtitleOffset(offsetMs: Long, onResult: (Int) -> Unit) {
        viewModelScope.launch {
            val count = controller.applyExternalSubtitleOffset(offsetMs)
            onResult(count)
        }
    }

    fun saveProgress(
        profileId: String,
        positionMs: Long,
        durationMs: Long,
        thresholdPercent: Int,
        ended: Boolean,
        privateViewing: Boolean,
    ) {
        if (privateViewing) return
        val s = sessionStore.current ?: return
        if (s.mediaId.isBlank() || s.mediaType == "live") return
        val watched = controller.shouldMarkWatched(positionMs, durationMs, thresholdPercent, ended, privateViewing)
        // Use persistScope so the final resume point survives ViewModel.onCleared() cancelling viewModelScope.
        persistScope.launch {
            watchProgressDao.upsert(
                WatchProgressEntity(
                    profileId = profileId.ifBlank { "default" },
                    mediaId = s.mediaId,
                    episodeKey = s.episodeKey,
                    positionMs = positionMs.coerceAtLeast(0L),
                    durationMs = durationMs.coerceAtLeast(0L),
                    updatedAtEpochMs = System.currentTimeMillis(),
                    isWatched = watched,
                    lastStreamUrl = s.streamUrl,
                    genreTag = s.mediaType,
                ),
            )
        }
    }

    override fun onCleared() {
        super.onCleared()
        controller.stopPlayback()
    }
}
