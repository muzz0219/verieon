package com.mozammil.verieon.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mozammil.verieon.data.integrations.ListenBrainzClient
import com.mozammil.verieon.data.integrations.ListenBrainzPendingCodec
import com.mozammil.verieon.data.integrations.ListenBrainzTokenVault
import com.mozammil.verieon.data.local.PreferencesStore
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** What the ListenBrainz screen shows for the connection state. */
sealed interface ListenBrainzStatus {
    /** No token saved yet. */
    data object NotConnected : ListenBrainzStatus

    /** A token check is in flight. */
    data object Checking : ListenBrainzStatus

    /** Token valid — the account name ListenBrainz returned. */
    data class Connected(val username: String) : ListenBrainzStatus

    /** The saved token was refused by ListenBrainz. */
    data object InvalidToken : ListenBrainzStatus

    /** ListenBrainz could not be reached at all. */
    data class Unreachable(val message: String) : ListenBrainzStatus
}

/**
 * ListenBrainz screen state (Integrations leftover, 1 Dec 2026 —
 * Echo settings #331–332: Enable ListenBrainz + ListenBrainz token).
 *
 * The token is verified against ListenBrainz before it is kept:
 * saving runs `GET /1/validate-token`, and only a valid token is
 * encrypted into the vault. The screen never shows the token back
 * — only the account name ListenBrainz returned for it.
 */
@HiltViewModel
class ListenBrainzViewModel @Inject constructor(
    private val preferencesStore: PreferencesStore,
    private val tokenVault: ListenBrainzTokenVault,
    private val listenBrainzClient: ListenBrainzClient,
) : ViewModel() {

    val enabled: StateFlow<Boolean> = preferencesStore.listenBrainzEnabled.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = false,
    )

    val lastScrobble: StateFlow<String> =
        preferencesStore.listenBrainzLastScrobble.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = "",
        )

    val lastError: StateFlow<String?> =
        preferencesStore.listenBrainzLastError.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = null,
        )

    val scrobbleCount: StateFlow<Int> =
        preferencesStore.listenBrainzScrobbleCount.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = 0,
        )

    /** Listens queued while offline, waiting to be sent. */
    val pendingCount: StateFlow<Int> = preferencesStore.listenBrainzPending
        .map { ListenBrainzPendingCodec.decode(it).size }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = 0,
        )

    private val _status =
        MutableStateFlow<ListenBrainzStatus>(ListenBrainzStatus.NotConnected)
    val status: StateFlow<ListenBrainzStatus> = _status

    init {
        // A saved token means "connected as …" from the last check
        // until proven otherwise; re-check in the background so a
        // revoked token surfaces instead of sitting stale.
        viewModelScope.launch {
            val username = preferencesStore.listenBrainzUsername.first()
            val hasToken = tokenVault.readToken() != null
            if (!hasToken) {
                _status.value = ListenBrainzStatus.NotConnected
            } else if (username != null) {
                _status.value = ListenBrainzStatus.Connected(username)
                refreshStatus()
            } else {
                refreshStatus()
            }
        }
    }

    fun setEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesStore.setListenBrainzEnabled(enabled)
        }
    }

    /** Verify [rawToken] with ListenBrainz, then keep it encrypted. */
    fun saveToken(rawToken: String) {
        val token = rawToken.trim()
        if (token.isEmpty()) {
            _status.value = ListenBrainzStatus.InvalidToken
            return
        }
        _status.value = ListenBrainzStatus.Checking
        viewModelScope.launch {
            val result = listenBrainzClient.validateToken(token)
            result.onSuccess { username ->
                tokenVault.saveToken(token).onSuccess {
                    preferencesStore.setListenBrainzUsername(username)
                    preferencesStore.setListenBrainzLastError(null)
                    _status.value = ListenBrainzStatus.Connected(username)
                }.onFailure {
                    _status.value = ListenBrainzStatus.Unreachable(
                        "The token is valid but this phone could not " +
                            "store it securely. Try again.",
                    )
                }
            }.onFailure { error ->
                val message = error.message.orEmpty()
                val next: ListenBrainzStatus =
                    if (message.contains("not valid", ignoreCase = true)) {
                        ListenBrainzStatus.InvalidToken
                    } else {
                        ListenBrainzStatus.Unreachable(message)
                    }
                _status.value = next
            }
        }
    }

    /** Re-check the saved token against ListenBrainz. */
    fun refreshStatus() {
        viewModelScope.launch {
            val token = tokenVault.readToken()
            if (token.isNullOrBlank()) {
                _status.value = ListenBrainzStatus.NotConnected
                return@launch
            }
            _status.value = ListenBrainzStatus.Checking
            val result = listenBrainzClient.validateToken(token)
            result.onSuccess { username ->
                preferencesStore.setListenBrainzUsername(username)
                _status.value = ListenBrainzStatus.Connected(username)
            }.onFailure { error ->
                val message = error.message.orEmpty()
                // One assignment: the nested "cached username"
                // branch must not sit inside the outer if's else
                // block, or the outer if's type becomes Any.
                val next: ListenBrainzStatus =
                    if (message.contains("not valid", ignoreCase = true)) {
                        ListenBrainzStatus.InvalidToken
                    } else {
                        // Unreachable keeps the cached username on
                        // screen: the token may be fine, the network
                        // is not.
                        val cached =
                            preferencesStore.listenBrainzUsername.first()
                        if (cached != null) {
                            ListenBrainzStatus.Connected(cached)
                        } else {
                            ListenBrainzStatus.Unreachable(message)
                        }
                    }
                _status.value = next
            }
        }
    }

    /** Forget the token and turn scrobbling off. */
    fun disconnect() {
        viewModelScope.launch {
            tokenVault.clearToken()
            preferencesStore.setListenBrainzEnabled(false)
            preferencesStore.setListenBrainzLastError(null)
            _status.value = ListenBrainzStatus.NotConnected
        }
    }
}
