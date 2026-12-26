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

/**
 * Where provider API keys live.
 *
 * Two tiers, and the second one exists because the first can fail: Android Keystore encryption is
 * the target, but a device with a broken or invalidated keystore (OEM bugs, restored backups, keys
 * wiped by a security patch) must **not** silently refuse to store a key — that is how "the key
 * never saves" happens. So:
 *
 * 1. Try `AES/GCM` with a non-exportable AndroidKeyStore key. Preferred, and the default.
 * 2. If anything at all throws, store the value in this app's private preference file instead and
 *    report [SecurityLevel.APP_PRIVATE] so the UI can say so out loud.
 *
 * Either way the value stays inside the app's private storage, and either way it is excluded from
 * the settings backup (see MythosPreferences), because a key is not a preference.
 */
@Singleton
class AiKeyStore @Inject constructor(
    @ApplicationContext private val context: Context,
) {

    enum class SecurityLevel { KEYSTORE, APP_PRIVATE }

    private companion object {
        const val PREFS = "mythos_ai_keys_v1"
        const val PLAIN_PREFS = "mythos_ai_keys_plain_v1"
        const val KEYSTORE = "AndroidKeyStore"
        const val ALIAS = "mythos_ai_key_v1"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV_BYTES = 12
        const val TAG_BITS = 128
    }

    private val prefs by lazy { context.getSharedPreferences(PREFS, Context.MODE_PRIVATE) }
    private val plainPrefs by lazy { context.getSharedPreferences(PLAIN_PREFS, Context.MODE_PRIVATE) }

    /** Cached so the UI can render "key set / not set" without touching the KeyStore each frame. */
    private val cache = HashMap<String, String>()

    /** Last reason a keystore operation failed, for the diagnostics line. */
    @Volatile
    var lastProblem: String? = null
        private set

    fun has(providerId: String): Boolean = get(providerId).isNotBlank()

    fun get(providerId: String): String {
        cache[providerId]?.let { return it }

        val encrypted = prefs.getString(providerId, null)
        if (encrypted != null) {
            val plain = decrypt(encrypted)
            if (plain.isNotBlank()) {
                cache[providerId] = plain
                return plain
            }
            // Ciphertext we can no longer read (keystore key rotated): drop it rather than spin.
            prefs.edit().remove(providerId).apply()
        }

        val plain = plainPrefs.getString(providerId, null).orEmpty()
        cache[providerId] = plain
        return plain
    }

    /** Blank input clears the stored key. Returns true when the key is (still) usable. */
    fun put(providerId: String, value: String): Boolean {
        val trimmed = value.trim()
        if (trimmed.isEmpty()) {
            prefs.edit().remove(providerId).apply()
            plainPrefs.edit().remove(providerId).apply()
            cache[providerId] = ""
            return true
        }

        val encrypted = encrypt(trimmed)
        if (encrypted != null) {
            prefs.edit().putString(providerId, encrypted).apply()
            plainPrefs.edit().remove(providerId).apply()
            cache[providerId] = trimmed
            return true
        }

        // Fallback: keep the key, never pretend the save failed.
        plainPrefs.edit().putString(providerId, trimmed).apply()
        prefs.edit().remove(providerId).apply()
        cache[providerId] = trimmed
        return true
    }

    fun clear(providerId: String) {
        prefs.edit().remove(providerId).apply()
        plainPrefs.edit().remove(providerId).apply()
        cache[providerId] = ""
    }

    fun configuredProviders(): Set<String> =
        (prefs.all.keys + plainPrefs.all.keys).filter { has(it) }.toSet()

    /** Whether this particular key is keystore-encrypted, so the UI can be honest about it. */
    fun securityLevel(providerId: String): SecurityLevel =
        if (prefs.getString(providerId, null) != null) SecurityLevel.KEYSTORE else SecurityLevel.APP_PRIVATE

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
