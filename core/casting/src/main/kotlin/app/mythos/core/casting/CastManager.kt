package app.mythos.core.casting

import android.content.Context
import android.content.Intent
import androidx.core.net.toUri
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

data class CastDevice(
    val id: String,
    val name: String,
    val protocol: CastProtocol,
)

enum class CastProtocol {
    GOOGLE_CAST,
    DLNA,
}

/**
 * Clean abstraction for Google Cast / DLNA playback plus external Android player handoff.
 */
@Singleton
class CastManager @Inject constructor(
    @param:ApplicationContext private val context: Context,
) {
    private val _discoveredDevices = MutableStateFlow<List<CastDevice>>(emptyList())
    val discoveredDevices: StateFlow<List<CastDevice>> = _discoveredDevices.asStateFlow()

    private val _activeDevice = MutableStateFlow<CastDevice?>(null)
    val activeDevice: StateFlow<CastDevice?> = _activeDevice.asStateFlow()

    fun openInExternalPlayer(url: String, title: String, targetPackage: String? = null) {
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(url.toUri(), "video/*")
            putExtra("title", title)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (!targetPackage.isNullOrBlank()) setPackage(targetPackage)
        }
        val chooser = if (targetPackage.isNullOrBlank()) {
            Intent.createChooser(intent, "Open with external player").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        } else {
            intent
        }
        runCatching { context.startActivity(chooser) }
    }

    fun disconnect() {
        _activeDevice.value = null
    }
}
