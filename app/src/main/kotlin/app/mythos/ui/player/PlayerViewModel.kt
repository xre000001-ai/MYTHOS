package app.mythos.ui.player

import androidx.lifecycle.ViewModel
import app.mythos.core.model.NightModeLevel
import app.mythos.core.model.PlaybackInfoSnapshot
import app.mythos.core.player.MythosPlayerController
import app.mythos.core.player.QualityOption
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject

@HiltViewModel
class PlayerViewModel @Inject constructor(
    val controller: MythosPlayerController,
) : ViewModel() {

    val playbackInfo: StateFlow<PlaybackInfoSnapshot> = controller.playbackInfo
    val availableQualities: StateFlow<List<QualityOption>> = controller.availableQualities

    fun startStream(url: String, headers: Map<String, String> = emptyMap()) {
        controller.loadStream(url = url, headers = headers)
    }

    fun setVolumeBoost(percent: Int) = controller.setVolumeBoost(percent)
    fun setNightMode(level: NightModeLevel) = controller.setNightMode(level)
    fun selectQuality(option: QualityOption) = controller.selectQuality(option)

    override fun onCleared() {
        super.onCleared()
        controller.release()
    }
}
