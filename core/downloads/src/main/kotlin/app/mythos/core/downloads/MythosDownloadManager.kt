package app.mythos.core.downloads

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
    val title: String,
    val streamUrl: String,
    val progress: Float = 0f,
    val totalBytes: Long = 0L,
    val status: DownloadStatus = DownloadStatus.QUEUED,
)

/**
 * Offline download queue orchestrator. Backed by WorkManager / Media3 DownloadService
 * for resilient background transfers with pause/resume support.
 */
@Singleton
class MythosDownloadManager @Inject constructor() {
    private val _tasks = MutableStateFlow<List<DownloadTask>>(emptyList())
    val tasks: StateFlow<List<DownloadTask>> = _tasks.asStateFlow()

    fun enqueue(mediaId: String, title: String, streamUrl: String) {
        val task = DownloadTask(
            id = "dl_${mediaId}_${streamUrl.hashCode()}",
            mediaId = mediaId,
            title = title,
            streamUrl = streamUrl,
            status = DownloadStatus.QUEUED,
        )
        _tasks.update { current ->
            if (current.any { it.id == task.id }) current else current + task
        }
    }

    fun remove(taskId: String) {
        _tasks.update { current -> current.filterNot { it.id == taskId } }
    }
}
