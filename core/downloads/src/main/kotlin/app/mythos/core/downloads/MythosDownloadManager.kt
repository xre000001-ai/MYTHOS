package app.mythos.core.downloads

import android.app.DownloadManager
import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import javax.inject.Inject
import javax.inject.Singleton

enum class DownloadStatus { QUEUED, DOWNLOADING, PAUSED, COMPLETED, FAILED }

data class DownloadTask(
    val id: String,
    val mediaId: String,
    val episodeKey: String = "main",
    val title: String,
    val streamUrl: String,
    val systemDownloadId: Long = -1L,
    val progress: Float = 0f,
    val totalBytes: Long = 0L,
    val status: DownloadStatus = DownloadStatus.QUEUED,
)

/**
 * Offline download queue orchestrator with persistent DownloadManager ID registry so
 * Smart Downloads (auto-next & auto-delete watched) survive app restarts cleanly.
 */
@Singleton
class MythosDownloadManager @Inject constructor() {
    private val _tasks = MutableStateFlow<List<DownloadTask>>(emptyList())
    val tasks: StateFlow<List<DownloadTask>> = _tasks.asStateFlow()

    fun enqueue(
        mediaId: String,
        title: String,
        streamUrl: String,
        episodeKey: String = "main",
        systemDownloadId: Long = -1L,
    ) {
        val task = DownloadTask(
            id = "dl_${mediaId}_${episodeKey}_${streamUrl.hashCode()}",
            mediaId = mediaId,
            episodeKey = episodeKey,
            title = title,
            streamUrl = streamUrl,
            systemDownloadId = systemDownloadId,
            status = DownloadStatus.QUEUED,
        )
        _tasks.update { current ->
            if (current.any { it.id == task.id }) current else current + task
        }
    }

    fun remove(taskId: String) {
        _tasks.update { current -> current.filterNot { it.id == taskId } }
    }

    companion object {
        private const val REGISTRY_PREFS = "mythos_downloads_registry"

        private fun registryKey(mediaId: String, episodeKey: String): String =
            "dl_${mediaId.trim()}_${episodeKey.trim().ifBlank { "main" }}"

        fun recordSystemDownload(
            context: Context,
            mediaId: String,
            episodeKey: String,
            systemDownloadId: Long,
        ) {
            if (mediaId.isBlank() || systemDownloadId <= 0L) return
            context.getSharedPreferences(REGISTRY_PREFS, Context.MODE_PRIVATE)
                .edit()
                .putLong(registryKey(mediaId, episodeKey), systemDownloadId)
                .apply()
        }

        fun getRecordedDownloadId(
            context: Context,
            mediaId: String,
            episodeKey: String,
        ): Long {
            if (mediaId.isBlank()) return -1L
            return context.getSharedPreferences(REGISTRY_PREFS, Context.MODE_PRIVATE)
                .getLong(registryKey(mediaId, episodeKey), -1L)
        }

        fun removeWatchedDownload(
            context: Context,
            mediaId: String,
            episodeKey: String,
        ): Boolean {
            val id = getRecordedDownloadId(context, mediaId, episodeKey)
            if (id <= 0L) return false
            val removed = runCatching {
                val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager
                dm?.remove(id) ?: 0
            }.getOrDefault(0)
            context.getSharedPreferences(REGISTRY_PREFS, Context.MODE_PRIVATE)
                .edit()
                .remove(registryKey(mediaId, episodeKey))
                .apply()
            return removed > 0
        }
    }
}
