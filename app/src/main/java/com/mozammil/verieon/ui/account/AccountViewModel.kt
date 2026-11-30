package com.mozammil.verieon.ui.account

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mozammil.verieon.data.account.AccountRepository
import com.mozammil.verieon.data.account.AccountState
import com.mozammil.verieon.data.account.AccountStatus
import com.mozammil.verieon.data.account.GoogleAuthResult
import com.mozammil.verieon.data.account.GoogleOAuth
import com.mozammil.verieon.data.account.TokenSignInResult
import com.mozammil.verieon.data.account.YtmPlaylist
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Account screen state (fix/account-system). The screen never holds
 * a token itself — it only passes the pasted cookie to the
 * repository, which validates and stores it encrypted.
 */
@HiltViewModel
class AccountViewModel @Inject constructor(
    private val repository: AccountRepository,
) : ViewModel() {

    val state: StateFlow<AccountState> = repository.state

    val libraryPlaylists: StateFlow<List<YtmPlaylist>> = repository.libraryPlaylists

    val libraryPlaylistsError: StateFlow<String?> = repository.libraryPlaylistsError

    /** True when a Google OAuth client ID was baked into this build. */
    val googleConfigured: Boolean = GoogleOAuth.isConfigured

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    /** The Google consent URL to open in the browser, when a flow starts. */
    private val _googleAuthUrl = MutableStateFlow<String?>(null)
    val googleAuthUrl: StateFlow<String?> = _googleAuthUrl.asStateFlow()

    init {
        viewModelScope.launch {
            repository.googleAuthResult.collect { result ->
                _busy.value = false
                when (result) {
                    is GoogleAuthResult.Success ->
                        _message.value = "Signed in as ${result.displayName}."
                    is GoogleAuthResult.Failed ->
                        _message.value = result.message
                    GoogleAuthResult.Cancelled ->
                        _message.value = "Google sign-in was cancelled."
                }
            }
        }
    }

    fun clearMessage() {
        _message.value = null
    }

    fun consumeGoogleAuthUrl() {
        _googleAuthUrl.value = null
    }

    /** Start Google sign-in: returns the consent URL via [googleAuthUrl], or a setup message. */
    fun startGoogleSignIn() {
        val url = repository.startGoogleSignIn()
        if (url == null) {
            _message.value =
                "Google sign-in is not set up yet — follow the setup steps on this screen first."
        } else {
            _googleAuthUrl.value = url
        }
    }

    /** Advanced login: validate + store the pasted cookie. */
    fun signInWithToken(rawCookie: String) {
        viewModelScope.launch {
            _busy.value = true
            _message.value = null
            when (val result = repository.signInWithToken(rawCookie)) {
                is TokenSignInResult.SignedIn -> {
                    _message.value = if (result.account.status == AccountStatus.VERIFIED) {
                        "Signed in as ${result.account.displayName}."
                    } else {
                        "Cookie saved, but YouTube did not confirm the " +
                            "account name — the login is saved as " +
                            "unverified and will still be used for browse."
                    }
                }
                is TokenSignInResult.Invalid -> _message.value = result.message
            }
            _busy.value = false
        }
    }

    fun switchAccount(accountId: String) {
        repository.switchAccount(accountId)
        _message.value = "Switched account."
    }

    fun logout(accountId: String, clearLocalData: Boolean) {
        viewModelScope.launch {
            _busy.value = true
            repository.logout(accountId, clearLocalData)
            _message.value = if (clearLocalData) {
                "Logged out and cleared local library data."
            } else {
                "Logged out. Your library stays on this phone."
            }
            _busy.value = false
        }
    }

    fun setUseLoginForBrowse(enabled: Boolean) {
        viewModelScope.launch { repository.setUseLoginForBrowse(enabled) }
    }

    fun refreshPlaylists() {
        viewModelScope.launch {
            _busy.value = true
            repository.refreshLibraryPlaylists()
            _busy.value = false
        }
    }

    fun setPlaylistSelected(browseId: String, selected: Boolean) {
        viewModelScope.launch { repository.setPlaylistSelected(browseId, selected) }
    }
}
