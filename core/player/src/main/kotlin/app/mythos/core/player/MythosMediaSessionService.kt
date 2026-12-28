package app.mythos.core.player

import android.content.Intent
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

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val result = super.onStartCommand(intent, flags, startId)
        // Started without a session (or before the controller had a player): drop the service now
        // instead of letting Android kill the process for not calling startForeground in time.
        if (mediaSession == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        return result
    }

    override fun onDestroy() {
        serviceScope.cancel()
        mediaSession?.release()
        mediaSession = null
        super.onDestroy()
    }
}
