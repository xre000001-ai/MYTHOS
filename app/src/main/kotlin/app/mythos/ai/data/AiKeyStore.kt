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
 * Stores provider API keys encrypted with a non-exportable AndroidKeyStore key.
 *
 * Why not the DataStore preferences the rest of the app uses: those values end up in the settings
 * backup JSON on export, and a key is not a preference. Keeping the secrets in their own encrypted
 * store means "export settings" can never leak a key even if someone forgets a strip-list entry.
 *
 * The payload format per provider is `base64(iv) + ":" + base64(ciphertext)`; a blank value means
 * "no key". Losing the KeyStore key (factory reset, key invalidation) simply drops the values, and
 * the user re-pastes their key — nothing else in the app depends on them.
 */
@Singleton
class AiKeyStore @Inject constructor(
    @ApplicationContext private val context: Context,
) {

    private companion object {
        const val PREFS = "mythos_ai_keys_v1"
        const val KEYSTORE = "AndroidKeyStore"
        const val ALIAS = "mythos_ai_key_v1"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV_BYTES = 12
        const val TAG_BITS = 128
    }

    private val prefs by lazy { context.getSharedPreferences(PREFS, Context.MODE_PRIVATE) }

    /** Cached so the UI can render "key set / not set" without touching the KeyStore every frame. */
    private val cache = mutableMapOf<String, String>()

    fun has(providerId: String): Boolean = get(providerId).isNotBlank()

    fun get(providerId: String): String {
        cache[providerId]?.let { return it }
        val stored = prefs.getString(providerId, null) ?: return "".also { cache[providerId] = it }
        val plain = decrypt(stored)
        cache[providerId] = plain
        return plain
    }

    /** Blank input clears the stored key. Returns false only when the KeyStore itself failed. */
    fun put(providerId: String, value: String): Boolean {
        val trimmed = value.trim()
        if (trimmed.isEmpty()) {
            prefs.edit().remove(providerId).apply()
            cache[providerId] = ""
            return true
        }
        val encrypted = encrypt(trimmed) ?: return false
        prefs.edit().putString(providerId, encrypted).apply()
        cache[providerId] = trimmed
        return true
    }

    fun clear(providerId: String) {
        prefs.edit().remove(providerId).apply()
        cache[providerId] = ""
    }

    fun configuredProviders(): Set<String> = prefs.all.keys.filter { !prefs.getString(it, null).isNullOrBlank() }.toSet()

    // --- crypto ---------------------------------------------------------------------------

    private fun secretKey(): SecretKey? = runCatching {
        val keyStore = KeyStore.getInstance(KEYSTORE).apply { load(null) }
        (keyStore.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry)?.secretKey ?: createKey()
    }.getOrNull()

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
    }.getOrNull()

    private fun encrypt(plain: String): String? = runCatching {
        val key = secretKey() ?: return null
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val iv = cipher.iv
        require(iv.size == IV_BYTES)
        val body = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        Base64.encodeToString(iv, Base64.NO_WRAP) + ":" + Base64.encodeToString(body, Base64.NO_WRAP)
    }.getOrNull()

    private fun decrypt(stored: String): String = runCatching {
        val (ivPart, bodyPart) = stored.split(":", limit = 2).takeIf { it.size == 2 } ?: return ""
        val key = secretKey() ?: return ""
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(
            Cipher.DECRYPT_MODE,
            key,
            GCMParameterSpec(TAG_BITS, Base64.decode(ivPart, Base64.NO_WRAP)),
        )
        String(cipher.doFinal(Base64.decode(bodyPart, Base64.NO_WRAP)), Charsets.UTF_8)
    }.getOrDefault("")
}
