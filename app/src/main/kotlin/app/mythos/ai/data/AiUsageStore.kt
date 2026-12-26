package app.mythos.ai.data

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Counts how many requests this device has made **today**, per provider and per key slot.
 *
 * Two keys of the same provider have separate quotas, so one counter per provider could never tell
 * the user which key was spent. Entries are stored as `PROVIDER#slot:count` in one string per day
 * (slot -1 means "provider total only", used by callers that do not know the slot).
 *
 * Local counters cannot be authoritative about server-side accounting — Groq, for instance, reports
 * the real remaining quota in response headers and resets it in short windows — so these numbers are
 * labelled as "this device" in the UI.
 */
@Singleton
class AiUsageStore @Inject constructor(
    @ApplicationContext context: Context,
) {

    private val prefs = context.getSharedPreferences("mythos_ai_usage_v1", Context.MODE_PRIVATE)
    private val formatter = SimpleDateFormat("yyyy-MM-dd", Locale.US)

    private fun todayKey(): String = "u_" + formatter.format(Date())

    private fun entryKey(providerId: String, slot: Int): String = "$providerId#$slot"

    private fun parseToday(): LinkedHashMap<String, Int> {
        val counts = LinkedHashMap<String, Int>()
        prefs.getString(todayKey(), "").orEmpty().split(',').forEach { entry ->
            if (entry.isBlank()) return@forEach
            val separator = entry.lastIndexOf(':')
            if (separator <= 0) return@forEach
            val name = entry.substring(0, separator)
            val value = entry.substring(separator + 1).toIntOrNull() ?: return@forEach
            if (name.isNotBlank()) counts[name] = value
        }
        return counts
    }

    /** Requests made today with every key of [providerId] (never double counts the total row). */
    fun usedToday(providerId: String): Int {
        val counts = parseToday()
        val perKey = counts.filterKeys { it.startsWith("$providerId#") }.values.sum()
        return if (perKey > 0) perKey else counts[providerId] ?: 0
    }

    /** Requests made today with the key in [slot]. */
    fun usedTodayFor(providerId: String, slot: Int): Int = parseToday()[entryKey(providerId, slot)] ?: 0

    /**
     * Every request made today. Sums only the per-key rows: each request writes both a per-key row
     * and a provider total, so adding everything counted every request twice.
     */
    fun totalToday(): Int = parseToday()
        .filterKeys { it.contains('#') }
        .values
        .sum()

    fun record(providerId: String, slot: Int = -1) {
        val key = todayKey()
        val counts = parseToday()
        // Keep the provider total as well, so a provider-wide limit still has a number to show.
        counts[providerId] = (counts[providerId] ?: 0) + 1
        if (slot >= 0) {
            val name = entryKey(providerId, slot)
            counts[name] = (counts[name] ?: 0) + 1
        }
        prefs.edit()
            .putString(key, counts.entries.joinToString(",") { "${it.key}:${it.value}" })
            .apply()
        prune()
    }

    /**
     * A removed key changes what "slot 1" means: the store rewrites the remaining keys into slots
     * 0..n-1, so the counters have to move with them or key A's usage would be shown against key B.
     */
    fun remapAfterRemoval(providerId: String, removedSlot: Int) {
        val counts = parseToday()
        if (counts.isEmpty()) return
        val prefix = "$providerId#"
        val rewritten = LinkedHashMap<String, Int>()
        counts.forEach { (name, value) ->
            if (!name.startsWith(prefix)) {
                rewritten[name] = value
                return@forEach
            }
            val slot = name.removePrefix(prefix).toIntOrNull()
            when {
                slot == null -> rewritten[name] = value
                slot == removedSlot -> Unit
                slot > removedSlot -> rewritten["$prefix${slot - 1}"] = value
                else -> rewritten[name] = value
            }
        }
        val total = rewritten.filterKeys { it.startsWith(prefix) }.values.sum()
        rewritten[providerId] = total
        prefs.edit()
            .putString(todayKey(), rewritten.entries.joinToString(",") { "${it.key}:${it.value}" })
            .apply()
    }

    fun clear() {
        prefs.edit().clear().apply()
    }

    /** Keeps at most the last 7 days of counters (keys sort as yyyy-MM-dd). */
    private fun prune() {
        val keep = prefs.all.keys.filter { it.startsWith("u_") }.sorted().takeLast(7).toSet()
        val editor = prefs.edit()
        prefs.all.keys.filter { it.startsWith("u_") && it !in keep }.forEach { editor.remove(it) }
        editor.apply()
    }
}
