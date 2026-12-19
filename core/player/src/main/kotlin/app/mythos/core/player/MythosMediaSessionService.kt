package app.mythos.core.player

import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * Background / PiP MediaSessionService keeping playback controls synced with
 * Android lock screen, Bluetooth headsets, and system Picture-in-Picture actions.
 */
@AndroidEntryPoint
class MythosMediaSessionService : MediaSessionService() {

    @Inject lateinit var playerController: MythosPlayerController
    private var mediaSession: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        val player = playerController.getOrCreatePlayer()
        mediaSession = MediaSession.Builder(this, player).build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    override fun onDestroy() {
        mediaSession?.release()
        mediaSession = null
        super.onDestroy()
    }
}
