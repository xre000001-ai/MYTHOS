package app.mythos.core.player

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.core.app.NotificationCompat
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
    private val mainHandler = Handler(Looper.getMainLooper())
    private val emptySessionCheck = Runnable { dropIfNothingIsLoaded() }

    override fun onCreate() {
        super.onCreate()
        // Foreground first, everything else after. `startForegroundService()` gives the service a
        // hard deadline (about five seconds) to call `startForeground()`, and Media3 only does that
        // itself once it has a notification to post - which it only builds when it sees playback
        // events. Building the player and the session on the main thread of a slow device can eat
        // that whole window, and if the session ends up bound to a player that is not playing,
        // Media3 never posts at all: the system then kills the process with
        // RemoteServiceException("Context.startForegroundService() did not then call
        // Service.startForeground()"). Claiming the slot with a placeholder notification satisfies
        // the deadline immediately; Media3 replaces it as soon as it has the real one.
        claimForegroundImmediately()

        // Creating the player or the session can throw (a decoder or codec failure, a released
        // engine, a bad stored preference). On a service's main thread that is an uncaught
        // exception and the whole app dies - the user sees a crash while the screen still shows a
        // loading player. Give the service up quietly instead: there is nothing to control.
        val player = runCatching { playerController.getOrCreatePlayer() }.getOrNull()
        if (player == null) {
            stopSelf()
            return
        }
        mediaSession = runCatching { MediaSession.Builder(this, player).build() }.getOrNull()
        if (mediaSession == null) {
            stopSelf()
            return
        }
        serviceScope.launch {
            // This scope has no exception handler of its own, so anything thrown inside the
            // collector would reach the default uncaught-exception handler and take the app down.
            // Swapping a player into a session is exactly the kind of call that can throw when the
            // engine is torn down mid-swap.
            runCatching {
                playerController.playerFlow.filterNotNull().collect { activePlayer ->
                    val session = mediaSession ?: return@collect
                    if (session.player !== activePlayer) {
                        session.player = activePlayer
                    }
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
        // The placeholder keeps the process legal, but it must not sit there for ever: if nothing
        // was ever loaded into the player, the service has no reason to run.
        mainHandler.removeCallbacks(emptySessionCheck)
        mainHandler.postDelayed(emptySessionCheck, EMPTY_SESSION_GRACE_MS)
        return result
    }

    override fun onDestroy() {
        mainHandler.removeCallbacks(emptySessionCheck)
        serviceScope.cancel()
        mediaSession?.release()
        mediaSession = null
        super.onDestroy()
    }

    private fun dropIfNothingIsLoaded() {
        if (mediaSession?.player?.currentMediaItem == null) {
            stopSelf()
        }
    }

    /**
     * Puts the service into the foreground with a low-priority placeholder notification, raising
     * nothing visible above the real media notification that Media3 publishes moments later.
     */
    private fun claimForegroundImmediately() {
        runCatching {
            val manager = getSystemService(NotificationManager::class.java) ?: return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                manager.getNotificationChannel(CHANNEL_ID) == null
            ) {
                manager.createNotificationChannel(
                    NotificationChannel(
                        CHANNEL_ID,
                        "Playback",
                        NotificationManager.IMPORTANCE_LOW,
                    ).apply {
                        description = "Playback controls and now playing"
                        setShowBadge(false)
                    },
                )
            }
            val appLabel = runCatching { applicationInfo.loadLabel(packageManager).toString() }
                .getOrDefault("MYTHOS")
            val notification = NotificationCompat.Builder(this, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_media_play)
                .setContentTitle(appLabel)
                .setContentText("Preparing playback")
                .setOngoing(true)
                .setSilent(true)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .build()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    PLACEHOLDER_NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK,
                )
            } else {
                startForeground(PLACEHOLDER_NOTIFICATION_ID, notification)
            }
        }
    }

    private companion object {
        const val CHANNEL_ID = "mythos_playback"
        const val PLACEHOLDER_NOTIFICATION_ID = 0x4D59
        const val EMPTY_SESSION_GRACE_MS = 10_000L
    }
}
