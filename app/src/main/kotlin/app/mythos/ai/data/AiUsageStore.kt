package app.mythos.ai.data

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Counts how many requests this device has made per provider **today**.
 *
 * Free tiers are now measured in requests per day (Groq 100, OpenRouter 50), so a plain local counter
 * is the most useful capability the panel can show: it tells you the headroom before a 429, without
 * pretending to be authoritative about server-side accounting.
 */
@Singleton
class AiUsageStore @Inject constructor(
    @ApplicationContext context: Context,
) {

    private val prefs = context.getSharedPreferences("mythos_ai_usage_v1", Context.MODE_PRIVATE)
    private val formatter = SimpleDateFormat("yyyy-MM-dd", Locale.US)

    private fun todayKey(): String = "u_" + formatter.format(Date())

    fun usedToday(providerId: String): Int {
        val raw = prefs.getString(todayKey(), "").orEmpty()
        if (raw.isBlank()) return 0
        return raw.split(',')
            .mapNotNull { entry ->
                val parts = entry.split(':')
                if (parts.size == 2 && parts[0] == providerId) parts[1].toIntOrNull() else null
            }
            .firstOrNull() ?: 0
    }

    fun totalToday(): Int {
        val raw = prefs.getString(todayKey(), "").orEmpty()
        if (raw.isBlank()) return 0
        return raw.split(',').sumOf { entry -> entry.split(':').getOrNull(1)?.toIntOrNull() ?: 0 }
    }

    fun record(providerId: String) {
        val key = todayKey()
        val counts = LinkedHashMap<String, Int>()
        prefs.getString(key, "").orEmpty().split(',').forEach { entry ->
            val parts = entry.split(':')
            if (parts.size == 2) {
                val value = parts[1].toIntOrNull() ?: return@forEach
                counts[parts[0]] = value
            }
        }
        counts[providerId] = (counts[providerId] ?: 0) + 1
        prefs.edit().putString(key, counts.entries.joinToString(",") { "${it.key}:${it.value}" }).apply()
        prune()
    }

    /** Keeps at most the last 7 days of counters. */
    private fun prune() {
        val keep = prefs.all.keys.filter { it.startsWith("u_") }.sorted().takeLast(7).toSet()
        val editor = prefs.edit()
        prefs.all.keys.filter { it.startsWith("u_") && it !in keep }.forEach { editor.remove(it) }
        editor.apply()
    }
}
