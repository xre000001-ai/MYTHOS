package app.mythos

import android.app.PictureInPictureParams
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.util.Rational
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.mythos.core.designsystem.theme.MythosTheme
import app.mythos.core.network.DynamicDohResolver
import app.mythos.core.preferences.MythosAppPreferences
import app.mythos.core.preferences.MythosPreferencesRepository
import app.mythos.data.InstalledAddonRepository
import app.mythos.ui.navigation.MythosNavHost
import coil3.SingletonImageLoader
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.onEach
import javax.inject.Inject

sealed interface PlayerKeyCommand {
    data object TogglePlayPause : PlayerKeyCommand
    data class SeekDelta(val deltaMs: Long) : PlayerKeyCommand
    data class VolumeStep(val deltaPercent: Int) : PlayerKeyCommand
    data object ExitPlayer : PlayerKeyCommand
}

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject lateinit var preferencesRepository: MythosPreferencesRepository
    @Inject lateinit var addonRepository: InstalledAddonRepository
    val keyCommands = MutableSharedFlow<PlayerKeyCommand>(extraBufferCapacity = 8)
    @Volatile var isPlayerActive: Boolean = false
    @Volatile var autoPipEnabled: Boolean = true
    @Volatile var seekStepMs: Long = 10_000L
    @Volatile private var prefsLoaded: Boolean = false
    private val inPipModeState = mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        val splashDeadlineMs = android.os.SystemClock.elapsedRealtime() + 600L
        splashScreen.setKeepOnScreenCondition {
            !prefsLoaded && android.os.SystemClock.elapsedRealtime() < splashDeadlineMs
        }
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)

        val prefsFlow = preferencesRepository.preferences.onEach { loaded ->
            // Apply DoH provider BEFORE Home fires its first catalog burst to avoid mid-flight dnsCache.clear().
            DynamicDohResolver.setProvider(loaded.dohProvider)
            prefsLoaded = true
        }
        setContent {
            val prefs by prefsFlow.collectAsStateWithLifecycle(initialValue = MythosAppPreferences())
            val inPipMode by inPipModeState
            LaunchedEffect(prefs.dohProvider) {
                DynamicDohResolver.setProvider(prefs.dohProvider)
            }
            LaunchedEffect(prefs.player.autoPipOnMinimize) {
                autoPipEnabled = prefs.player.autoPipOnMinimize
                syncPipParams()
            }
            LaunchedEffect(prefs.player.doubleTapSeekSec) {
                seekStepMs = prefs.player.doubleTapSeekSec.coerceIn(5, 60) * 1_000L
            }
            MythosTheme(
                accentTheme = prefs.accentTheme,
                glassIntensity = prefs.glassIntensity,
                dynamicBackgroundEnabled = prefs.dynamicBackground,
                catalogAccentUnderline = prefs.catalogAccentUnderline,
            ) {
                MythosNavHost(
                    prefs = prefs,
                    isInPipMode = inPipMode,
                    onEnterPip = ::enterMythosPip,
                    onPlayerActiveChanged = { active ->
                        isPlayerActive = active
                        syncPipParams()
                    },
                )
            }
        }
    }

    override fun onDestroy() {
        val exitingApp = isFinishing && !isChangingConfigurations
        super.onDestroy()
        if (exitingApp) {
            runCatching { SingletonImageLoader.get(applicationContext).memoryCache?.clear() }
            runCatching { addonRepository.clearResponseCaches() }
            MythosApplication.purgePersistentCachesAsync(applicationContext)
        }
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        inPipModeState.value = isInPictureInPictureMode
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S && isPlayerActive && autoPipEnabled) {
            enterMythosPip()
        }
    }

    private fun buildPipParams(): PictureInPictureParams {
        val hintRect = Rect()
        val hasHint = window?.decorView?.getGlobalVisibleRect(hintRect) == true && !hintRect.isEmpty
        return PictureInPictureParams.Builder()
            .setAspectRatio(Rational(16, 9))
            .apply {
                if (hasHint) {
                    setSourceRectHint(hintRect)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    setAutoEnterEnabled(isPlayerActive && autoPipEnabled)
                }
            }
            .build()
    }

    private fun syncPipParams() {
        runCatching { setPictureInPictureParams(buildPipParams()) }
    }

    fun enterMythosPip() {
        runCatching { enterPictureInPictureMode(buildPipParams()) }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (isPlayerActive) {
            val command = when (keyCode) {
                KeyEvent.KEYCODE_SPACE, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> PlayerKeyCommand.TogglePlayPause
                KeyEvent.KEYCODE_DPAD_RIGHT -> PlayerKeyCommand.SeekDelta(seekStepMs)
                KeyEvent.KEYCODE_DPAD_LEFT -> PlayerKeyCommand.SeekDelta(-seekStepMs)
                KeyEvent.KEYCODE_DPAD_UP -> PlayerKeyCommand.VolumeStep(10)
                KeyEvent.KEYCODE_DPAD_DOWN -> PlayerKeyCommand.VolumeStep(-10)
                KeyEvent.KEYCODE_ESCAPE -> PlayerKeyCommand.ExitPlayer
                else -> null
            }
            if (command != null) {
                if (event != null && event.repeatCount > 0 && (command is PlayerKeyCommand.TogglePlayPause || command is PlayerKeyCommand.ExitPlayer)) {
                    return true
                }
                keyCommands.tryEmit(command)
                return true
            }
        }
        return super.onKeyDown(keyCode, event)
    }
}
