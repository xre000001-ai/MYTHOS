package app.mythos.core.sources.ranking

import android.app.ActivityManager
import android.content.Context
import android.media.MediaCodecList
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.view.Display
import android.view.WindowManager
import app.mythos.core.model.DeviceCapabilities
import app.mythos.core.model.HdrFormat
import app.mythos.core.model.NetworkType
import app.mythos.core.model.VideoResolution
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DeviceCapabilityProbe @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    fun probe(
        preferredLanguages: List<String> = listOf(Locale.getDefault().language),
        maxResolutionCap: VideoResolution = VideoResolution.UHD_4K,
        saveDataOnCellular: Boolean = true,
    ): DeviceCapabilities {
        val metrics = context.resources.displayMetrics
        val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memInfo = ActivityManager.MemoryInfo().also(activityManager::getMemoryInfo)
        val totalRamMb = (memInfo.totalMem / (1024L * 1024L)).toInt()

        val codecs = MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.filter { !it.isEncoder }
        val hwHevc = codecs.any { info ->
            isHardwareAccelerated(info.name) && info.supportedTypes.any { it.equals("video/hevc", ignoreCase = true) }
        }
        val hwAv1 = codecs.any { info ->
            isHardwareAccelerated(info.name) && info.supportedTypes.any { it.equals("video/av01", ignoreCase = true) }
        }

        return DeviceCapabilities(
            screenWidthPx = metrics.widthPixels,
            screenHeightPx = metrics.heightPixels,
            totalRamMb = totalRamMb,
            supportsHevcMain10 = hwHevc,
            supportsAv1Hardware = hwAv1,
            supportedHdrFormats = detectHdrFormats(),
            networkType = detectNetworkType(),
            preferredAudioLanguages = preferredLanguages.filter { it.isNotBlank() }.ifEmpty { listOf("en") },
            maxResolutionCap = maxResolutionCap,
            saveDataOnCellular = saveDataOnCellular,
        )
    }

    private fun isHardwareAccelerated(codecName: String): Boolean {
        val lower = codecName.lowercase(Locale.ROOT)
        return !lower.startsWith("omx.google.") && !lower.startsWith("c2.android.")
    }

    @Suppress("DEPRECATION")
    private fun detectHdrFormats(): Set<HdrFormat> {
        val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val types = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            wm.defaultDisplay?.hdrCapabilities?.supportedHdrTypes
        } else {
            wm.defaultDisplay?.hdrCapabilities?.supportedHdrTypes
        } ?: return emptySet()

        return buildSet {
            types.forEach { type ->
                when (type) {
                    Display.HdrCapabilities.HDR_TYPE_DOLBY_VISION -> add(HdrFormat.DOLBY_VISION)
                    Display.HdrCapabilities.HDR_TYPE_HDR10 -> add(HdrFormat.HDR10)
                    Display.HdrCapabilities.HDR_TYPE_HDR10_PLUS -> add(HdrFormat.HDR10_PLUS)
                    Display.HdrCapabilities.HDR_TYPE_HLG -> add(HdrFormat.HLG)
                }
            }
        }
    }

    private fun detectNetworkType(): NetworkType {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val active = cm.activeNetwork ?: return NetworkType.OFFLINE
        val caps = cm.getNetworkCapabilities(active) ?: return NetworkType.OFFLINE
        return when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> NetworkType.ETHERNET
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> NetworkType.WIFI
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> NetworkType.CELLULAR
            else -> NetworkType.WIFI
        }
    }
}
