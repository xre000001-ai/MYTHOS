package app.mythos.ai.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import dagger.hilt.android.qualifiers.ApplicationContext
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Where provider API keys live.
 *
 * Three rules this class has to keep:
 *
 * 1. **A key is never silently lost.** Android Keystore encryption is preferred, but a device with a
 *    broken or invalidated keystore must not refuse the write — it falls back to this app's private
 *    preference file and reports [SecurityLevel.APP_PRIVATE] so the UI can say so.
 * 2. **A provider can hold several keys.** Slots are stored per provider (`id#0`, `id#1`, …) so one
 *    provider can carry a pool: when a key runs into its quota the next one is used, and the user
 *    keeps chatting. [get] always returns the first slot, which is the active key.
 * 3. **Who has a key is observable.** [configured] is a flow, so the orb does not have to be rebuilt
 *    to notice a key that was saved in Settings on another screen — the bug that made the panel say
 *    "no provider connected" while Settings clearly showed a saved key.
 */
@Singleton
class AiKeyStore @Inject constructor(
    @param:ApplicationContext private val context: Context,
) {

    enum class SecurityLevel { KEYSTORE, APP_PRIVATE }

    companion object {
        const val PREFS = "mythos_ai_keys_v1"
        const val PLAIN_PREFS = "mythos_ai_keys_plain_v1"
        const val KEYSTORE = "AndroidKeyStore"
        const val ALIAS = "mythos_ai_key_v1"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV_BYTES = 12
        const val TAG_BITS = 128
        const val SLOT = "#"
        const val ACTIVE = "#active"

        /** Sanity cap so a broken caller cannot fill the prefs file. */
        // Slots are numbered, so 8 was an arbitrary wall. 32 keys on one provider is past every
        // real use (a personal key, a work key, a few projects) and still bounds the prefs file.
        const val MAX_KEYS_PER_PROVIDER = 32
    }

    private val prefs by lazy { context.getSharedPreferences(PREFS, Context.MODE_PRIVATE) }
    private val plainPrefs by lazy { context.getSharedPreferences(PLAIN_PREFS, Context.MODE_PRIVATE) }

    /** slot -> cleartext, so the UI can render without touching the KeyStore on every frame. */
    private val cache = HashMap<String, String>()

    /** Last reason a keystore operation failed, for the diagnostics line. */
    @Volatile
    var lastProblem: String? = null
        private set

    private val _configured = MutableStateFlow<Set<String>>(emptySet())

    /** Provider ids that currently hold at least one readable key. */
    val configured: StateFlow<Set<String>> = _configured.asStateFlow()

    init {
        _configured.value = readConfigured()
    }

    // --- reading ---------------------------------------------------------------------------

    /**
     * All keys of a provider in slot order — the order the settings rows are drawn in.
     *
     * This used to float the last-good key to the front, which made every index the UI held point
     * at a different key than the one on screen: with two keys, "remove the second row" could
     * delete the first one. Rotation now lives in [attemptOrder], where only the engine sees it.
     */
    fun keys(providerId: String): List<String> =
        slots(providerId).mapNotNull { slot -> slotValue(providerId, slot) }

    /**
     * The same pool, the key that worked last first. Starting from the last good key is what stops
     * an exhausted key from burning one request every time the user sends a message.
     */
    fun attemptOrder(providerId: String): List<String> {
        val all = keys(providerId)
        if (all.size <= 1) return all
        val active = activeSlot(providerId)
        return all.drop(active) + all.take(active)
    }

    /** Slot index of [value] in [keys], or 0 when it is not there. */
    fun slotOf(providerId: String, value: String): Int =
        keys(providerId).indexOf(value).coerceAtLeast(0)

    /** Remembers [value] as the key to try first from now on. */
    fun promoteKey(providerId: String, value: String) {
        if (value.isBlank()) return
        val ordered = slots(providerId).mapNotNull { slot -> slotValue(providerId, slot) }
        val ordinal = ordered.indexOf(value)
        if (ordinal < 0) return
        if (ordinal == activeSlot(providerId)) return
        prefs.edit().putInt(providerId + ACTIVE, ordinal).apply()
    }

    /** Slot of the key that worked last — the one the engine tries first and the one the UI marks. */
    fun activeSlot(providerId: String): Int {
        val count = keys(providerId).size
        if (count == 0) return 0
        return prefs.getInt(providerId + ACTIVE, 0).coerceIn(0, count - 1)
    }

    fun keyCount(providerId: String): Int = keys(providerId).size

    /** The key a request should use right now. */
    fun get(providerId: String): String = attemptOrder(providerId).firstOrNull().orEmpty()

    fun getAt(providerId: String, index: Int): String = keys(providerId).getOrNull(index).orEmpty()

    fun has(providerId: String): Boolean = keys(providerId).isNotEmpty()

    fun configuredProviders(): Set<String> = _configured.value

    /** Whether this provider's active key is keystore-encrypted, so the UI can be honest about it. */
    /**
     * KEYSTORE only when **every** stored slot of this provider is encrypted. It used to look at
     * slot 0 alone, so one plaintext key in slot 2 made the UI claim "saved in the keystore" for
     * the whole pool.
     */
    fun securityLevel(providerId: String): SecurityLevel {
        val allSlots = slots(providerId)
        if (allSlots.isEmpty()) return SecurityLevel.APP_PRIVATE
        val encryptedEverywhere = allSlots.all { slot ->
            prefs.getString(slotName(providerId, slot), null) != null ||
                (slot == 0 && prefs.getString(providerId, null) != null)
        }
        return if (encryptedEverywhere) SecurityLevel.KEYSTORE else SecurityLevel.APP_PRIVATE
    }

    // --- writing ---------------------------------------------------------------------------

    /**
     * Appends a key to the provider's pool. Returns false when nothing was stored, so the caller can
     * say why instead of clearing the user's field and pretending it worked.
     */
    fun addKey(providerId: String, value: String): Boolean {
        val trimmed = value.trim()
        if (trimmed.isEmpty()) return false

        val existing = keys(providerId)
        if (existing.size >= MAX_KEYS_PER_PROVIDER) return false
        // Adding a key that is already there would waste a slot.
        if (existing.any { it == trimmed }) return false

        // The next free slot, not the count: with slots {0, 2} a count of 2 would overwrite slot 2.
        val index = (slots(providerId).maxOrNull() ?: -1) + 1
        writeSlot(providerId, index, trimmed)
        publishConfigured()
        return true
    }

    /** Replaces the key at [index]; a blank value removes that slot. */
    fun replaceKey(providerId: String, index: Int, value: String): Boolean {
        val trimmed = value.trim()
        if (trimmed.isEmpty()) return removeKeyAt(providerId, index)

        val existing = keys(providerId).toMutableList()
        if (index !in existing.indices) return addKey(providerId, trimmed)
        existing[index] = trimmed
        for (slot in slots(providerId)) removeSlot(providerId, slot)
        existing.forEachIndexed { i, key -> writeSlot(providerId, i, key) }
        publishConfigured()
        return true
    }

    /**
     * Backwards-compatible single-key write: replaces slot 0 when the provider already has a key,
     * otherwise adds one. Blank clears every slot of that provider.
     */
    fun put(providerId: String, value: String): Boolean {
        val trimmed = value.trim()
        if (trimmed.isEmpty()) {
            clear(providerId)
            return true
        }
        if (has(providerId)) return replaceKey(providerId, 0, trimmed)
        return addKey(providerId, trimmed)
    }

    fun removeKeyAt(providerId: String, index: Int): Boolean {
        val existing = keys(providerId).toMutableList()
        if (index !in existing.indices) return false
        // Removing row 2 of 3 used to reset "in use" to row 0, so the key the engine had just
        // proven was demoted for no reason. The active key is remembered by value, not by row.
        val activeKey = existing.getOrNull(activeSlot(providerId))
        existing.removeAt(index)
        for (slot in slots(providerId)) removeSlot(providerId, slot)
        existing.forEachIndexed { i, key -> writeSlot(providerId, i, key) }
        val editor = prefs.edit()
        val newActive = existing.indexOf(activeKey)
        if (newActive > 0) editor.putInt(providerId + ACTIVE, newActive) else editor.remove(providerId + ACTIVE)
        editor.apply()
        publishConfigured()
        return true
    }

    fun clear(providerId: String) {
        slots(providerId).forEach { slot -> removeSlot(providerId, slot) }
        removeSlot(providerId, -1) // legacy single-key entry
        prefs.edit().remove(providerId + ACTIVE).apply()
        publishConfigured()
    }

    // --- slots -----------------------------------------------------------------------------

    private fun slotName(providerId: String, index: Int) = "$providerId$SLOT$index"

    /**
     * Slot indices that exist for this provider, in order. The legacy single-key entry
     * (`providerId` with no suffix) counts as slot 0 so keys stored by older builds keep working.
     */
    private fun slots(providerId: String): List<Int> {
        val fromPrefs = prefs.all.keys
            .mapNotNull { name ->
                if (name.startsWith("$providerId$SLOT")) name.substringAfterLast(SLOT).toIntOrNull() else null
            }
        val fromPlain = plainPrefs.all.keys
            .mapNotNull { name ->
                if (name.startsWith("$providerId$SLOT")) name.substringAfterLast(SLOT).toIntOrNull() else null
            }
        val legacy = if (prefs.contains(providerId) || plainPrefs.contains(providerId)) 0 else null
        return (fromPrefs + fromPlain + listOfNotNull(legacy)).distinct().sorted()
    }

    private fun slotValue(providerId: String, index: Int): String? {
        val name = slotName(providerId, index)
        val cacheKey = "$providerId$SLOT$index"
        cache[cacheKey]?.let { if (it.isNotBlank()) return it }

        val encrypted = prefs.getString(name, null)
            ?: if (index == 0) prefs.getString(providerId, null) else null
        if (encrypted != null) {
            val plain = decrypt(encrypted)
            if (plain.isNotBlank()) {
                cache[cacheKey] = plain
                return plain
            }
            // Ciphertext we can no longer read (keystore key rotated): drop it rather than spin.
            prefs.edit().remove(name).apply()
        }

        val plain = plainPrefs.getString(name, null)
            ?: if (index == 0) plainPrefs.getString(providerId, null) else null
        if (plain.isNullOrBlank()) return null
        cache[cacheKey] = plain
        return plain
    }

    private fun writeSlot(providerId: String, index: Int, value: String) {
        val name = slotName(providerId, index)
        val encrypted = encrypt(value)
        if (encrypted != null) {
            prefs.edit().putString(name, encrypted).apply()
            plainPrefs.edit().remove(name).apply()
        } else {
            // Fallback: keep the key, never pretend the save failed.
            plainPrefs.edit().putString(name, value).apply()
            prefs.edit().remove(name).apply()
        }
        cache["$providerId$SLOT$index"] = value
        // The legacy slot has been superseded by the numbered one.
        if (index == 0) {
            prefs.edit().remove(providerId).apply()
            plainPrefs.edit().remove(providerId).apply()
        }
    }

    private fun removeSlot(providerId: String, slot: Int) {
        if (slot < 0) {
            prefs.edit().remove(providerId).apply()
            plainPrefs.edit().remove(providerId).apply()
            cache.remove(providerId)
            return
        }
        val name = slotName(providerId, slot)
        prefs.edit().remove(name).apply()
        plainPrefs.edit().remove(name).apply()
        cache.remove("$providerId$SLOT$slot")
        if (slot == 0) {
            prefs.edit().remove(providerId).apply()
            plainPrefs.edit().remove(providerId).apply()
        }
    }

    private fun readConfigured(): Set<String> {
        val ids = (prefs.all.keys + plainPrefs.all.keys)
            .map { name -> if (name.contains(SLOT)) name.substringBefore(SLOT) else name }
            .distinct()
        return ids.filter { has(it) }.toSet()
    }

    private fun publishConfigured() {
        _configured.value = readConfigured()
    }

    // --- crypto ---------------------------------------------------------------------------

    private fun secretKey(): SecretKey? = runCatching {
        val keyStore = KeyStore.getInstance(KEYSTORE).apply { load(null) }
        (keyStore.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry)?.secretKey ?: createKey()
    }.onFailure { lastProblem = "keystore: ${it.javaClass.simpleName}: ${it.message}" }.getOrNull()

    private fun createKey(): SecretKey? = runCatching {
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(
                ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build(),
        )
        generator.generateKey()
    }.onFailure { lastProblem = "keygen: ${it.javaClass.simpleName}: ${it.message}" }.getOrNull()

    private fun encrypt(plain: String): String? = runCatching {
        val key = secretKey() ?: return null
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val iv = cipher.iv
        if (iv.size != IV_BYTES) return null
        val body = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        Base64.encodeToString(iv, Base64.NO_WRAP) + ":" + Base64.encodeToString(body, Base64.NO_WRAP)
    }.onFailure { lastProblem = "encrypt: ${it.javaClass.simpleName}: ${it.message}" }.getOrNull()

    private fun decrypt(stored: String): String {
        return runCatching {
            val parts = stored.split(":", limit = 2)
            if (parts.size != 2) return ""
            val key = secretKey() ?: return ""
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(
                Cipher.DECRYPT_MODE,
                key,
                GCMParameterSpec(TAG_BITS, Base64.decode(parts[0], Base64.NO_WRAP)),
            )
            String(cipher.doFinal(Base64.decode(parts[1], Base64.NO_WRAP)), Charsets.UTF_8)
        }.onFailure { lastProblem = "decrypt: ${it.javaClass.simpleName}: ${it.message}" }.getOrDefault("")
    }
}
