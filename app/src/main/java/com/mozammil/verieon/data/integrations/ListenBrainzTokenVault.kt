package com.mozammil.verieon.data.integrations

import android.util.Base64
import com.mozammil.verieon.data.local.PreferencesStore
import kotlinx.coroutines.flow.first
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton

/**
 * ListenBrainz token vault (Integrations leftover, 1 Dec 2026).
 *
 * The user's ListenBrainz token is a credential: it must never sit
 * in plain text in the app's settings file. It is encrypted with an
 * AES/GCM key held in the Android Keystore (the key material never
 * leaves the Keystore) and only the ciphertext — Base64(IV ||
 * ciphertext), IV prepended — is stored in DataStore via
 * [PreferencesStore]. No new dependency: the Keystore is platform
 * API, so this adds zero bytes to the APK (the 25 MiB cap is tight).
 *
 * If the Keystore is unavailable or a stored token can no longer be
 * decrypted (e.g. the key was invalidated), reads return null and
 * the ListenBrainz screen says so honestly ("token unreadable —
 * save it again") instead of failing silently.
 */
@Singleton
class ListenBrainzTokenVault @Inject constructor(
    private val preferencesStore: PreferencesStore,
) {
    companion object {
        private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        private const val KEY_ALIAS = "verieon_listenbrainz_token"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_TAG_BITS = 128
        private const val IV_BYTES = 12
    }

    /** Encrypt [token] and store only the ciphertext. */
    suspend fun saveToken(token: String): Result<Unit> {
        val encoded = runCatching { encrypt(token) }
            .getOrElse { return Result.failure(it) }
        preferencesStore.setListenBrainzTokenCiphertext(encoded)
        return Result.success(Unit)
    }

    /** The stored token, or null when none is saved / unreadable. */
    suspend fun readToken(): String? {
        val encoded = preferencesStore.listenBrainzTokenCiphertext.first()
            ?: return null
        return runCatching { decrypt(encoded) }.getOrNull()
    }

    /** Forget the token (ciphertext + cached username), for Disconnect. */
    suspend fun clearToken() {
        preferencesStore.setListenBrainzTokenCiphertext(null)
        preferencesStore.setListenBrainzUsername(null)
    }

    private fun encrypt(plain: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val iv = cipher.iv
        val ciphertext = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        val combined = ByteArray(iv.size + ciphertext.size)
        iv.copyInto(combined)
        ciphertext.copyInto(combined, iv.size)
        return Base64.encodeToString(combined, Base64.NO_WRAP)
    }

    private fun decrypt(encoded: String): String {
        val combined = Base64.decode(encoded, Base64.NO_WRAP)
        require(combined.size > IV_BYTES) { "Stored token is too short." }
        val iv = combined.copyOfRange(0, IV_BYTES)
        val ciphertext = combined.copyOfRange(IV_BYTES, combined.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(
            Cipher.DECRYPT_MODE,
            getOrCreateKey(),
            GCMParameterSpec(GCM_TAG_BITS, iv),
        )
        return String(cipher.doFinal(ciphertext), Charsets.UTF_8)
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        val existing = runCatching {
            keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        }.getOrNull()
        if (existing != null) return existing
        val generator = KeyGenerator.getInstance(
            android.security.keystore.KeyProperties.KEY_ALGORITHM_AES,
            KEYSTORE_PROVIDER,
        )
        val spec = android.security.keystore.KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            android.security.keystore.KeyProperties.PURPOSE_ENCRYPT or
                android.security.keystore.KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(android.security.keystore.KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(
                android.security.keystore.KeyProperties.ENCRYPTION_PADDING_NONE,
            )
            .setRandomizedEncryptionRequired(true)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }
}
