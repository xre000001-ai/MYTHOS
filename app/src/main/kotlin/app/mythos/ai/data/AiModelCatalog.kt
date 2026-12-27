package app.mythos.ai.data

import android.content.Context
import app.mythos.ai.domain.AiModelInfo
import app.mythos.ai.domain.AiProviderSpec
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The device-side model catalogue.
 *
 * Every record here came from the provider's own `/models` endpoint, fetched with the user's key —
 * including the per-model details (context window, output budget, modalities, features) that Groq
 * and Gemini publish. Nothing is invented: a provider that publishes nothing but ids gets records
 * with just an id, and the UI hides the fields it does not have.
 *
 * The cache exists so the picker opens instantly instead of showing an empty sheet while a request
 * spins. It is considered stale after [TTL_MS] and refreshed in the background the next time the
 * panel opens. Only model ids and numbers are persisted — never a key.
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
    private val memory = HashMap<String, List<AiModelInfo>>()
    private val stamps = HashMap<String, Long>()
    private val lock = Any()

    init {
        preload()
    }

    private fun preload() {
        val loaded = HashMap<String, List<AiModelInfo>>()
        prefs.all.forEach { (key, value) ->
            when {
                key.startsWith("meta_") -> {
                    val providerId = key.removePrefix("meta_")
                    val infos = (value as? String).orEmpty()
                        .split(SEPARATOR)
                        .mapNotNull { AiModelInfo.decode(it) }
                    if (infos.isNotEmpty()) loaded[providerId] = infos
                }
                key.startsWith("ids_") -> {
                    // Cache written by an older build: ids only, no details.
                    val providerId = key.removePrefix("ids_")
                    if (loaded[providerId] == null) {
                        val ids = (value as? String).orEmpty()
                            .split(SEPARATOR)
                            .filter { it.isNotBlank() }
                        if (ids.isNotEmpty()) loaded[providerId] = ids.map { AiModelInfo(it) }
                    }
                }
                key.startsWith("at_") -> (value as? Long)?.let { stamps[key.removePrefix("at_")] = it }
            }
        }
        memory.putAll(loaded)
    }

    /** Ids only, for the places that just need a list of names. Falls back to built-in hints. */
    /**
     * The models this app can actually send a message to.
     *
     * The catalogue keeps every model the provider returned — an image or embedding model is a real
     * thing with a real price — but every list the UI and the ladder read goes through here, and a
     * model that cannot answer a chat turn is not a choice in a chat picker. That was the whole of
     * "the tool models cannot chat": they were offered, chosen, and silent.
     */
    fun models(spec: AiProviderSpec): List<String> = synchronized(lock) {
        val all = memory[spec.id].orEmpty()
        if (all.isEmpty()) return spec.suggestedModels
        val chat = all.filter { it.isTextChat }.map { it.id }
        chat.ifEmpty { all.map { it.id } }
    }

    /** The provider's own records, empty until it has answered once. */
    fun infos(spec: AiProviderSpec): List<AiModelInfo> = synchronized(lock) {
        memory[spec.id].orEmpty()
    }

    fun info(spec: AiProviderSpec, modelId: String): AiModelInfo? = synchronized(lock) {
        memory[spec.id]?.firstOrNull { it.id == modelId }
    }

    /** True when the provider answered at least once, so suggestions are not mistaken for live data. */
    fun isLive(spec: AiProviderSpec): Boolean = synchronized(lock) { memory[spec.id]?.isNotEmpty() == true }

    fun fetchedAt(spec: AiProviderSpec): Long = synchronized(lock) { stamps[spec.id] ?: 0L }

    fun isStale(spec: AiProviderSpec): Boolean = synchronized(lock) {
        val at = stamps[spec.id] ?: return true
        System.currentTimeMillis() - at > TTL_MS
    }

    fun store(spec: AiProviderSpec, infos: List<AiModelInfo>) {
        val curated = curate(spec, infos)
        if (curated.isEmpty()) return
        val now = System.currentTimeMillis()
        synchronized(lock) {
            memory[spec.id] = curated
            stamps[spec.id] = now
        }
        prefs.edit()
            .putString("ids_${spec.id}", curated.joinToString(SEPARATOR) { it.id })
            .putString("meta_${spec.id}", curated.joinToString(SEPARATOR) { it.encode() })
            .putLong("at_${spec.id}", now)
            .apply()
    }

    fun clear(spec: AiProviderSpec) {
        synchronized(lock) {
            memory.remove(spec.id)
            stamps.remove(spec.id)
        }
        prefs.edit()
            .remove("ids_${spec.id}")
            .remove("meta_${spec.id}")
            .remove("at_${spec.id}")
            .apply()
    }

    fun clearAll() {
        synchronized(lock) {
            memory.clear()
            stamps.clear()
        }
        prefs.edit().clear().apply()
    }

    /**
     * Keeps every model the provider returned with this key — grouped, never filtered. Chat models
     * come first, then image, audio, embedding and classifier ones, so the picker offers the whole
     * live catalogue; the family the provider defaults to floats to the top, exact default first.
     */
    fun curate(spec: AiProviderSpec, infos: List<AiModelInfo>): List<AiModelInfo> {
        val preferred = spec.defaultModel.substringBeforeLast('-').ifBlank { spec.defaultModel }
        // Nothing is thrown away any more. Image, audio, embedding and classifier models are kept
        // and grouped after the chat models, so the picker offers everything the provider returned
        // with this key — grouped, not censored.
        return infos
            .filter { it.id.isNotBlank() }
            .distinctBy { it.id }
            .sortedWith(
                compareBy<AiModelInfo> { it.kind.ordinal }
                    .thenByDescending { it.id.equals(spec.defaultModel, ignoreCase = true) }
                    .thenByDescending { preferred.isNotBlank() && it.id.startsWith(preferred, ignoreCase = true) }
                    .thenBy { it.id.lowercase() },
            )
    }
}
