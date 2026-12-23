package com.mozammil.verieon.data.account

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Encrypted on-device storage for accounts and their tokens
 * (fix/account-system). Values are AES-256-GCM encrypted with a
 * Keystore-held key ([KeystoreAesGcm]) and stored as Base64 in a
 * plain SharedPreferences file — the key never leaves the
 * Keystore. Tokens are never written to the plain DataStore,
 * never logged, and never appear in a URL.
 *
 * Fallback: if Keystore encryption cannot be used on a device
 * (Keystore failure), the store falls back to plain storage and
 * [storageEncrypted] is false — the Account screen then shows an
 * honest "tokens are stored unencrypted on this device" warning
 * instead of pretending otherwise. The app never crashes over
 * storage.
 */
@Singleton
class AccountStore @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    companion object {
        private const val TAG = "VerieonAccount"
        private const val PREFS_NAME = "verieon_accounts"
        private const val KEY_ACCOUNTS_JSON = "accounts_json_enc"
        private const val KEY_ACTIVE_ID = "active_account_id_enc"
    }

    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    /**
     * False only when Keystore encryption failed and plain storage
     * is in use. Probed once at startup by a real encrypt/decrypt
     * round-trip, so a device that cannot encrypt is detected
     * before any token is stored.
     */
    val storageEncrypted: Boolean = runCatching {
        KeystoreAesGcm.decrypt(KeystoreAesGcm.encrypt("verieon-account-probe")) ==
            "verieon-account-probe"
    }.onFailure {
        Log.w(TAG, "Keystore encryption unavailable, using plain storage", it)
    }.getOrDefault(false)

    private val _accountsFlow = MutableStateFlow(readAccounts())
    val accountsFlow: Flow<List<Account>> = _accountsFlow.asStateFlow()

    private val _activeIdFlow = MutableStateFlow(readActiveId())
    val activeIdFlow: Flow<String?> = _activeIdFlow.asStateFlow()

    private fun readString(key: String): String? {
        val raw = prefs.getString(key, null) ?: return null
        if (!storageEncrypted) return raw
        return runCatching { KeystoreAesGcm.decrypt(raw) }
            .onFailure { Log.w(TAG, "Could not decrypt stored value for $key", it) }
            .getOrNull()
    }

    private fun writeString(key: String, value: String?) {
        val editor = prefs.edit()
        if (value == null) {
            editor.remove(key)
        } else {
            if (storageEncrypted) {
                val encrypted = runCatching { KeystoreAesGcm.encrypt(value) }
                    .onFailure {
                        Log.w(TAG, "Encryption failed; not storing plaintext for $key", it)
                    }
                    .getOrNull()
                // Never fall back to plaintext once encryption is
                // expected: readString would try to decrypt it and
                // silently drop the account, and tokens would sit
                // unencrypted while the UI claims they are not.
                // Keep the previous stored value instead.
                if (encrypted == null) return
                editor.putString(key, encrypted)
            } else {
                editor.putString(key, value)
            }
        }
        editor.apply()
    }

    fun readAccounts(): List<Account> =
        Account.decodeList(readString(KEY_ACCOUNTS_JSON))

    fun readActiveId(): String? =
        readString(KEY_ACTIVE_ID)?.takeIf { it.isNotBlank() }

    /** Persist the whole account list (tokens included) and publish it. */
    fun saveAccounts(accounts: List<Account>) {
        writeString(KEY_ACCOUNTS_JSON, Account.encodeList(accounts))
        _accountsFlow.value = accounts
    }

    fun saveActiveId(id: String?) {
        writeString(KEY_ACTIVE_ID, id)
        _activeIdFlow.value = id
    }

    /** Remove every account and the active id (used by "log out of all"). */
    fun clearAll() {
        prefs.edit()
            .remove(KEY_ACCOUNTS_JSON)
            .remove(KEY_ACTIVE_ID)
            .apply()
        _accountsFlow.value = emptyList()
        _activeIdFlow.value = null
    }
}
