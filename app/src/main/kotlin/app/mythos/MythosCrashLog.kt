package app.mythos

import android.content.Context
import android.os.Build
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Lightweight local crash log capture so device-only crashes can be copied cleanly
 * on the next app launch without any external telemetry or network calls.
 */
object MythosCrashLog {

    private const val FILE_NAME = "mythos_last_crash.txt"
    private const val MAX_CHARS = 16_000
    private val installed = AtomicBoolean(false)

    fun install(context: Context) {
        if (!installed.compareAndSet(false, true)) return
        val appContext = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching {
                val report = buildReport(thread.name, throwable)
                File(appContext.filesDir, FILE_NAME).writeText(report)
            }
            if (previous != null) {
                previous.uncaughtException(thread, throwable)
            }
        }
    }

    fun readPendingCrash(context: Context): String? = runCatching {
        val file = File(context.applicationContext.filesDir, FILE_NAME)
        if (!file.exists() || file.length() <= 0L) return null
        file.readText().takeIf { it.isNotBlank() }?.take(MAX_CHARS)
    }.getOrNull()

    fun clearPendingCrash(context: Context) {
        runCatching {
            val file = File(context.applicationContext.filesDir, FILE_NAME)
            if (file.exists()) file.delete()
        }
    }

    private fun buildReport(threadName: String, throwable: Throwable): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val header = buildString {
            appendLine("MYTHOS Crash Report")
            appendLine("Time: ${fmt.format(Date())}")
            appendLine("Version: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
            appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL}")
            appendLine("Android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
            appendLine("Thread: $threadName")
            appendLine("---")
        }
        return (header + throwable.stackTraceToString()).take(MAX_CHARS)
    }
}
