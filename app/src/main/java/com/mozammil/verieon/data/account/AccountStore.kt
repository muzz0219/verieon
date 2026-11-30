package com.mozammil.verieon.data.account

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Encrypted on-device storage for accounts and their tokens
 * (fix/account-system). AndroidX EncryptedSharedPreferences
 * (Tink AES-256-GCM, key in the Android Keystore) — the only place
 * a token is ever persisted. Tokens are never written to the plain
 * DataStore, never logged, and never appear in a URL.
 *
 * Fallback: if the encrypted store cannot be created on a device
 * (Keystore failure, missing provider), the store falls back to a
 * plain SharedPreferences file and [storageEncrypted] is false —
 * the Account screen then shows an honest "tokens are stored
 * unencrypted on this device" warning instead of pretending
 * otherwise. The app never crashes over storage.
 */
@Singleton
class AccountStore @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    companion object {
        private const val TAG = "VerieonAccount"
        private const val ENCRYPTED_NAME = "verieon_accounts_enc"
        private const val PLAIN_NAME = "verieon_accounts_plain"
        private const val KEY_ACCOUNTS_JSON = "accounts_json"
        private const val KEY_ACTIVE_ID = "active_account_id"
    }

    private val prefs: SharedPreferences

    /** False only when the encrypted store failed and plain storage is in use. */
    val storageEncrypted: Boolean

    private val _accountsFlow = MutableStateFlow(readAccounts())
    val accountsFlow: Flow<List<Account>> = _accountsFlow.asStateFlow()

    private val _activeIdFlow = MutableStateFlow(readActiveId())
    val activeIdFlow: Flow<String?> = _activeIdFlow.asStateFlow()

    init {
        var encrypted: SharedPreferences? = null
        try {
            val masterKey = MasterKey.Builder(context)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()
            encrypted = EncryptedSharedPreferences.create(
                context,
                ENCRYPTED_NAME,
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
            )
        } catch (e: Exception) {
            // Never crash the app over the keystore; fall back and say so.
            Log.w(TAG, "Encrypted store unavailable, using plain storage", e)
        }
        storageEncrypted = encrypted != null
        prefs = encrypted
            ?: context.getSharedPreferences(PLAIN_NAME, Context.MODE_PRIVATE)
    }

    fun readAccounts(): List<Account> =
        Account.decodeList(prefs.getString(KEY_ACCOUNTS_JSON, null))

    fun readActiveId(): String? =
        prefs.getString(KEY_ACTIVE_ID, null)?.takeIf { it.isNotBlank() }

    /** Persist the whole account list (tokens included) and publish it. */
    fun saveAccounts(accounts: List<Account>) {
        prefs.edit().putString(KEY_ACCOUNTS_JSON, Account.encodeList(accounts)).apply()
        _accountsFlow.value = accounts
    }

    fun saveActiveId(id: String?) {
        if (id == null) {
            prefs.edit().remove(KEY_ACTIVE_ID).apply()
        } else {
            prefs.edit().putString(KEY_ACTIVE_ID, id).apply()
        }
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
