package app.mythos.ai.data

import android.content.Context
import app.mythos.ai.data.wire.NON_CHAT_MARKERS
import app.mythos.ai.domain.AiProviderSpec
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The device-side model catalogue.
 *
 * Every list here came from the provider's own `/models` endpoint and is cached, so the picker opens
 * instantly on the next launch instead of showing an empty sheet while a request spins. A cache is
 * considered stale after [TTL_MS] and is refreshed in the background the next time the panel opens.
 *
 * Nothing secret is persisted: only model ids and the timestamp of the fetch.
 */
@Singleton
class AiModelCatalog @Inject constructor(
    @ApplicationContext context: Context,
) {

    private companion object {
        const val PREFS = "mythos_ai_catalog_v1"
        const val TTL_MS = 12L * 60L * 60L * 1000L
        const val SEPARATOR = "\n"
    }

    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val memory = HashMap<String, List<String>>()
    private val stamps = HashMap<String, Long>()
    private val lock = Any()

    init {
        preload()
    }

    private fun preload() {
        prefs.all.forEach { (key, value) ->
            when {
                key.startsWith("ids_") -> {
                    val ids = (value as? String).orEmpty().split(SEPARATOR).filter { it.isNotBlank() }
                    if (ids.isNotEmpty()) memory[key.removePrefix("ids_")] = ids
                }
                key.startsWith("at_") -> (value as? Long)?.let { stamps[key.removePrefix("at_")] = it }
            }
        }
    }

    fun models(spec: AiProviderSpec): List<String> = synchronized(lock) {
        memory[spec.id].orEmpty().ifEmpty { spec.suggestedModels }
    }

    /** True when the provider answered at least once, so suggestions are not mistaken for live data. */
    fun isLive(spec: AiProviderSpec): Boolean = synchronized(lock) { memory[spec.id]?.isNotEmpty() == true }

    fun fetchedAt(spec: AiProviderSpec): Long = synchronized(lock) { stamps[spec.id] ?: 0L }

    fun isStale(spec: AiProviderSpec): Boolean = synchronized(lock) {
        val at = stamps[spec.id] ?: return true
        System.currentTimeMillis() - at > TTL_MS
    }

    fun store(spec: AiProviderSpec, ids: List<String>) {
        val curated = curate(spec, ids)
        if (curated.isEmpty()) return
        synchronized(lock) {
            memory[spec.id] = curated
            stamps[spec.id] = System.currentTimeMillis()
        }
        prefs.edit()
            .putString("ids_${spec.id}", curated.joinToString(SEPARATOR))
            .putLong("at_${spec.id}", System.currentTimeMillis())
            .apply()
    }

    fun clear(spec: AiProviderSpec) {
        synchronized(lock) {
            memory.remove(spec.id)
            stamps.remove(spec.id)
        }
        prefs.edit().remove("ids_${spec.id}").remove("at_${spec.id}").apply()
    }

    fun clearAll() {
        synchronized(lock) {
            memory.clear()
            stamps.clear()
        }
        prefs.edit().clear().apply()
    }

    /**
     * Drops the ids that can never chat (speech, embeddings, moderation, image models) and floats the
     * family the provider defaults to to the top, so the first entry is always a sane choice.
     */
    fun curate(spec: AiProviderSpec, ids: List<String>): List<String> {
        val preferred = spec.defaultModel.substringBeforeLast('-').ifBlank { spec.defaultModel }
        return ids
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .filterNot { id -> NON_CHAT_MARKERS.any { id.lowercase().contains(it) } }
            .sortedWith(
                compareByDescending<String> {
                    preferred.isNotBlank() && it.startsWith(preferred, ignoreCase = true)
                }.thenBy { it.lowercase() },
            )
    }
}
