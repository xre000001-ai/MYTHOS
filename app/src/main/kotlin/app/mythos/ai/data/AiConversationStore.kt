package app.mythos.ai.data

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import org.json.JSONArray
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton

/** One persisted message: role, text, and the error text when that turn failed. */
data class StoredMessage(
    val role: String,
    val text: String,
    val error: String? = null,
)

/** A saved conversation. [title] is derived from the first user message. */
data class StoredConversation(
    val id: Long,
    val title: String,
    val updatedAt: Long,
    val providerId: String,
    val model: String,
    val messages: List<StoredMessage>,
) {
    val preview: String get() = messages.lastOrNull { it.role == "user" }?.text.orEmpty()
}

/**
 * Conversations on disk, so closing the panel does not lose the thread.
 *
 * Kept as JSON in its own preference file: small, atomic, and it never touches the settings backup —
 * a chat transcript is not a preference, and a user's questions should not be exported with toggles.
 */
@Singleton
class AiConversationStore @Inject constructor(
    @ApplicationContext context: Context,
) {

    private companion object {
        const val PREFS = "mythos_ai_chats_v1"
        const val KEY = "conversations"
        // 25 conversations and 120 messages were the app's own walls: a heavy user hit them in a
        // week and lost the oldest chats to a silent trim. These are storage guards, not features,
        // so they are now high enough that nobody meets them by accident.
        const val MAX_CONVERSATIONS = 500
        const val MAX_MESSAGES = 2_000
    }

    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val cache = mutableListOf<StoredConversation>()

    init {
        load()
    }

    fun all(): List<StoredConversation> = cache.sortedByDescending { it.updatedAt }

    fun find(id: Long): StoredConversation? = cache.firstOrNull { it.id == id }

    fun save(conversation: StoredConversation) {
        val trimmed = conversation.copy(
            messages = conversation.messages.takeLast(MAX_MESSAGES),
            updatedAt = System.currentTimeMillis(),
        )
        val index = cache.indexOfFirst { it.id == trimmed.id }
        if (index >= 0) cache[index] = trimmed else cache.add(trimmed)
        while (cache.size > MAX_CONVERSATIONS) {
            cache.removeAt(cache.minByOrNull { it.updatedAt }?.let { cache.indexOf(it) } ?: 0)
        }
        persist()
    }

    fun delete(id: Long) {
        cache.removeAll { it.id == id }
        persist()
    }

    fun clear() {
        cache.clear()
        persist()
    }

    private fun load() {
        cache.clear()
        val raw = prefs.getString(KEY, null) ?: return
        runCatching {
            val array = JSONArray(raw)
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val messages = mutableListOf<StoredMessage>()
                val messageArray = obj.optJSONArray("messages") ?: JSONArray()
                for (j in 0 until messageArray.length()) {
                    val message = messageArray.optJSONObject(j) ?: continue
                    messages.add(
                        StoredMessage(
                            role = message.optString("role", "user"),
                            text = message.optString("text"),
                            error = message.optString("error").takeIf { it.isNotBlank() },
                        ),
                    )
                }
                cache.add(
                    StoredConversation(
                        id = obj.optLong("id"),
                        title = obj.optString("title"),
                        updatedAt = obj.optLong("updatedAt"),
                        providerId = obj.optString("providerId"),
                        model = obj.optString("model"),
                        messages = messages,
                    ),
                )
            }
        }
    }

    private fun persist() {
        runCatching {
            val array = JSONArray()
            cache.forEach { conversation ->
                val messages = JSONArray()
                conversation.messages.forEach { message ->
                    messages.put(
                        JSONObject()
                            .put("role", message.role)
                            .put("text", message.text)
                            .put("error", message.error.orEmpty()),
                    )
                }
                array.put(
                    JSONObject()
                        .put("id", conversation.id)
                        .put("title", conversation.title)
                        .put("updatedAt", conversation.updatedAt)
                        .put("providerId", conversation.providerId)
                        .put("model", conversation.model)
                        .put("messages", messages),
                )
            }
            prefs.edit().putString(KEY, array.toString()).apply()
        }
    }
}
