package app.mythos.core.player.mpv

import java.util.Locale

/**
 * Direct port of NuvioTV's MpvHi10pFallback (GPL-3.0).
 * Detects H.264 10-bit (Hi10P) streams where MediaCodec hardware decoders glitch,
 * allowing MPV to switch to `vo=gpu-next` + `hwdec=no` software decoding.
 */
internal fun mpvPlaybackHintsIndicateHi10p(vararg hints: String?): Boolean =
    // The markers that make a Hi10P stream are spread across the hints: the title usually says
    // "10-bit" while the file name says "x264". Checking each hint on its own (the old `.any`)
    // missed exactly that pair.
    hints.filterNotNull().joinToString(" ").indicatesH264Hi10p()

private fun String.indicatesH264Hi10p(): Boolean {
    val value = lowercase(Locale.US)
    val tenBit = value.contains("10bit") || value.contains("10-bit") || value.contains("10 bit")
    val h264 = value.contains("x264") || value.contains("h264") ||
        value.contains("h.264") || value.contains("avc")
    val hevc = value.contains("x265") || value.contains("h265") ||
        value.contains("h.265") || value.contains("hevc")
    return value.contains("hi10") || (tenBit && h264 && !hevc)
}
