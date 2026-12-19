package app.mythos.core.player

import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Background / PiP MediaSessionService keeping playback controls synced with
 * Android lock screen, Bluetooth headsets, and system Picture-in-Picture actions,
 * including seamless rebinding when ExoPlayer rebuilds for FFmpeg software decoding.
 */
@AndroidEntryPoint
class MythosMediaSessionService : MediaSessionService() {

    @Inject lateinit var playerController: MythosPlayerController
    private var mediaSession: MediaSession? = null
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onCreate() {
        super.onCreate()
        val player = playerController.getOrCreatePlayer()
        mediaSession = MediaSession.Builder(this, player).build()
        serviceScope.launch {
            playerController.playerFlow.filterNotNull().collect { activePlayer ->
                val session = mediaSession ?: return@collect
                if (session.player !== activePlayer) {
                    session.player = activePlayer
                }
            }
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    override fun onDestroy() {
        serviceScope.cancel()
        mediaSession?.release()
        mediaSession = null
        super.onDestroy()
    }
}
