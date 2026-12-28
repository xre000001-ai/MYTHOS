package app.mythos.core.sources.ranking

import android.app.ActivityManager
import android.content.Context
import android.media.MediaCodecList
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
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
    @param:ApplicationContext private val context: Context,
) {
    private data class StaticDeviceSpecs(
        val totalRamMb: Int,
        val supportsHevcMain10: Boolean,
        val supportsAv1Hardware: Boolean,
        val supportedHdrFormats: Set<HdrFormat>,
    )

    // Cache Binder-heavy MediaCodecList / MemoryInfo / HDR queries once per process instead of per search keystroke.
    private val staticSpecs: StaticDeviceSpecs by lazy {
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
        StaticDeviceSpecs(
            totalRamMb = totalRamMb,
            supportsHevcMain10 = hwHevc,
            supportsAv1Hardware = hwAv1,
            supportedHdrFormats = detectHdrFormats(),
        )
    }

    fun probe(
        preferredLanguages: List<String> = listOf(Locale.getDefault().language),
        maxResolutionCap: VideoResolution = VideoResolution.UHD_4K,
        saveDataOnCellular: Boolean = true,
    ): DeviceCapabilities {
        val metrics = context.resources.displayMetrics
        val specs = staticSpecs

        return DeviceCapabilities(
            screenWidthPx = metrics.widthPixels,
            screenHeightPx = metrics.heightPixels,
            totalRamMb = specs.totalRamMb,
            supportsHevcMain10 = specs.supportsHevcMain10,
            supportsAv1Hardware = specs.supportsAv1Hardware,
            supportedHdrFormats = specs.supportedHdrFormats,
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

    /**
     * The HDR types this screen reports.
     *
     * Android 14 moved the answer onto the current display mode; the old
     * [Display.HdrCapabilities.getSupportedHdrTypes] call is still correct on older devices and is
     * what every pre-14 build must use. Both are read here so a stream is not offered as HDR on a
     * panel that cannot show it, which is the bug this probe exists to prevent.
     */
    @Suppress("DEPRECATION")
    private fun Display?.supportedHdrTypesOrNull(): IntArray? {
        val screen = this ?: return null
        if (android.os.Build.VERSION.SDK_INT >= 34) {
            runCatching { screen.mode.supportedHdrTypes }
                .getOrNull()
                ?.takeIf { it.isNotEmpty() }
                ?.let { return it }
        }
        return runCatching { screen.hdrCapabilities?.supportedHdrTypes }
            .getOrNull()
            ?.takeIf { it.isNotEmpty() }
    }

    private fun detectHdrFormats(): Set<HdrFormat> {
        val display = if (android.os.Build.VERSION.SDK_INT >= 30) {
            runCatching { context.display }.getOrNull()
        } else {
            @Suppress("DEPRECATION")
            (context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager)?.defaultDisplay
        }
        val types = display.supportedHdrTypesOrNull() ?: return emptySet()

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
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return NetworkType.OFFLINE
        val active = cm.activeNetwork ?: return NetworkType.OFFLINE
        val caps = cm.getNetworkCapabilities(active) ?: return NetworkType.OFFLINE
        return when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> NetworkType.ETHERNET
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> NetworkType.CELLULAR
            cm.isActiveNetworkMetered -> NetworkType.CELLULAR
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> NetworkType.WIFI
            else -> NetworkType.WIFI
        }
    }
}
