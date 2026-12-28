package app.mythos.ui.player

import android.content.Context
import android.content.Intent
import androidx.core.net.toUri
import app.mythos.core.model.SkipInterval
import app.mythos.core.player.ExternalSubtitleInput
import org.json.JSONArray
import org.json.JSONObject

/**
 * Shared external player intent builder supporting VLC, MX Player, Just Player, Nova,
 * and standard Android VIDEO intents — forwards headers, subtitles, resume position,
 * and optional skip segments cleanly.
 */
object ExternalPlayerLauncher {
    fun launch(
        context: Context,
        streamUrl: String,
        title: String,
        headers: Map<String, String> = emptyMap(),
        subtitles: List<ExternalSubtitleInput> = emptyList(),
        positionMs: Long = 0L,
        skipIntervals: List<SkipInterval> = emptyList(),
        externalPackage: String? = null,
        forwardSubtitles: Boolean = true,
        sendSkipSegments: Boolean = false,
    ): Boolean {
        if (streamUrl.isBlank()) return false
        return runCatching {
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(streamUrl.toUri(), "video/*")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                putExtra("title", title)
                if (positionMs > 1_000L) {
                    putExtra("position", positionMs.coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
                    putExtra("from_start", false)
                }
                if (headers.isNotEmpty()) {
                    putExtra("headers", headers.entries.flatMap { listOf(it.key, it.value) }.toTypedArray())
                }
                if (forwardSubtitles && subtitles.isNotEmpty()) {
                    val uris = subtitles.mapNotNull { runCatching { it.url.trim().toUri() }.getOrNull() }
                    if (uris.isNotEmpty()) {
                        putExtra("subs", uris.toTypedArray())
                        putExtra("subs.name", subtitles.map { it.label.ifBlank { it.language.uppercase() } }.toTypedArray())
                        putExtra("subs.filename", subtitles.map { it.label.ifBlank { it.language } }.toTypedArray())
                        putExtra("subtitles_location", uris.first().toString())
                    }
                }
                if (sendSkipSegments && skipIntervals.isNotEmpty()) {
                    val arr = JSONArray()
                    skipIntervals.forEach { seg ->
                        arr.put(
                            JSONObject()
                                .put("type", seg.type.name.lowercase())
                                .put("start_ms", seg.startMs)
                                .put("end_ms", seg.endMs)
                                .put("source", seg.provider),
                        )
                    }
                    putExtra("skip_segments", arr.toString())
                }
                externalPackage?.takeIf { it.isNotBlank() }?.let { pkg -> setPackage(pkg) }
            }
            // `Intent.createChooser` returns a brand-new intent: flags set on the inner intent do
            // not travel with it, so a non-Activity context (the player holds the application
            // context) needs NEW_TASK here as well or the chooser throws.
            val needsNewTask = context !is android.app.Activity
            if (externalPackage.isNullOrBlank()) {
                val chooser = Intent.createChooser(intent, "Open in external player")
                if (needsNewTask) chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(chooser)
            } else {
                if (needsNewTask) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
            }
            true
        }.getOrElse {
            runCatching {
                val fallback = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(streamUrl.toUri(), "video/*")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    putExtra("title", title)
                }
                val chooser = Intent.createChooser(fallback, "Open in external player")
                chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(chooser)
                true
            }.getOrDefault(false)
        }
    }
}
