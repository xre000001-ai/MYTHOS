package app.mythos

import android.app.PictureInPictureParams
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.util.Rational
import android.view.KeyEvent
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.mythos.core.designsystem.components.mythosDockClearance
import app.mythos.core.designsystem.theme.MythosTheme
import app.mythos.core.network.DynamicDohResolver
import app.mythos.core.preferences.MythosAppPreferences
import app.mythos.core.preferences.MythosPreferencesRepository
import app.mythos.ui.navigation.MythosNavHost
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
            // Apply DoH provider & image-only TLS fallback policy BEFORE Home fires its first burst.
            DynamicDohResolver.setProvider(loaded.dohProvider)
            MythosApplication.allowUnverifiedImageTls = loaded.allowUnverifiedImageTls
            prefsLoaded = true
        }
        setContent {
            val prefs by prefsFlow.collectAsStateWithLifecycle(initialValue = MythosAppPreferences())
            val inPipMode by inPipModeState
            LaunchedEffect(prefs.dohProvider) {
                DynamicDohResolver.setProvider(prefs.dohProvider)
            }
            LaunchedEffect(prefs.allowUnverifiedImageTls) {
                MythosApplication.allowUnverifiedImageTls = prefs.allowUnverifiedImageTls
            }
            LaunchedEffect(prefs.player.autoPipOnMinimize) {
                autoPipEnabled = prefs.player.autoPipOnMinimize
                syncPipParams()
            }
            LaunchedEffect(prefs.player.doubleTapSeekSec) {
                seekStepMs = prefs.player.doubleTapSeekSec.coerceIn(5, 60) * 1_000L
            }
            LaunchedEffect(prefs.extended.appLanguage) {
                runCatching {
                    java.util.Locale.setDefault(java.util.Locale.forLanguageTag(prefs.extended.appLanguage.code))
                }
            }
            // Warm cached custom stream badge packs + compiled regexes off the Main thread on app launch
            // so StreamsScreen renders custom badges on frame #0 with zero delay.
            LaunchedEffect(prefs.extended.streamBadgeRuleUrl, prefs.extended.streamBadgeRuleUrls) {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                    app.mythos.data.BadgePackCache.warmAllCached(this@MainActivity.applicationContext, prefs.extended)
                }
            }
            MythosTheme(
                accentTheme = prefs.accentTheme,
                backgroundMode = prefs.backgroundMode,
                glassIntensity = prefs.glassIntensity,
                dynamicBackgroundEnabled = prefs.dynamicBackground,
                catalogAccentUnderline = prefs.catalogAccentUnderline,
                appFont = prefs.extended.appFont,
                appLanguage = prefs.extended.appLanguage,
                // The dock is tunable, so the room every list leaves for it is measured from those
                // settings instead of being a 132dp guess that a tall bar quietly outgrew.
                dockClearance = mythosDockClearance(
                    pillHeight = prefs.extended.navDockHeightDp.dp,
                    orbSize = prefs.extended.navOrbSizeDp.dp,
                    orbLift = prefs.extended.navOrbLiftDp.dp,
                ),
            ) {
                var pendingCrashLog by remember {
                    mutableStateOf(MythosCrashLog.readPendingCrash(this@MainActivity))
                }
                MythosNavHost(
                    prefs = prefs,
                    isInPipMode = inPipMode,
                    onEnterPip = ::enterMythosPip,
                    onPlayerActiveChanged = { active ->
                        isPlayerActive = active
                        syncPipParams()
                    },
                )
                pendingCrashLog?.let { report ->
                    AlertDialog(
                        onDismissRequest = {
                            MythosCrashLog.clearPendingCrash(this@MainActivity)
                            pendingCrashLog = null
                        },
                        title = { Text("Last Crash Log") },
                        text = {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 320.dp)
                                    .verticalScroll(rememberScrollState()),
                            ) {
                                SelectionContainer {
                                    Text(
                                        text = report,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 11.sp,
                                        lineHeight = 15.sp,
                                    )
                                }
                            }
                        },
                        confirmButton = {
                            TextButton(
                                onClick = {
                                    runCatching {
                                        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                        cm?.setPrimaryClip(ClipData.newPlainText("MYTHOS Crash Log", report))
                                        Toast.makeText(this@MainActivity, "Crash log copied", Toast.LENGTH_SHORT).show()
                                    }
                                },
                            ) { Text("Copy") }
                        },
                        dismissButton = {
                            TextButton(
                                onClick = {
                                    MythosCrashLog.clearPendingCrash(this@MainActivity)
                                    pendingCrashLog = null
                                },
                            ) { Text("Dismiss") }
                        },
                    )
                }
            }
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
