package com.mozammil.verieon.ui.admin

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mozammil.verieon.data.backend.AdminContent
import com.mozammil.verieon.data.backend.AdminStats
import com.mozammil.verieon.data.backend.BackendException
import com.mozammil.verieon.data.backend.VerieonBackend
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject
import javax.inject.Inject

/**
 * In-app admin panel (integrations, 30 Nov 2026) — the same admin
 * API the web dashboard uses (the `/admin/api` endpoints, API.md
 * §6). The owner signs in at runtime; no credential is ever hardcoded or
 * stored in the app. The session is a cookie the server sets
 * (7-day TTL); it lives in PreferencesStore on this device only.
 */
@HiltViewModel
class AdminViewModel @Inject constructor(
    private val backend: VerieonBackend,
) : ViewModel() {

    enum class Tab { STATS, CONTENT, SETTINGS }

    private val _tab = MutableStateFlow(Tab.STATS)
    val tab: StateFlow<Tab> = _tab.asStateFlow()

    private val _username = MutableStateFlow<String?>(null)
    val username: StateFlow<String?> = _username.asStateFlow()

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    private val _stats = MutableStateFlow<AdminStats?>(null)
    val stats: StateFlow<AdminStats?> = _stats.asStateFlow()

    private val _content = MutableStateFlow<AdminContent?>(null)
    val content: StateFlow<AdminContent?> = _content.asStateFlow()

    init {
        // A stored session means "already signed in" — verify it
        // before showing the login form.
        viewModelScope.launch {
            runCatching { backend.adminMe() }
                .onSuccess { name ->
                    _username.value = name
                    refresh()
                }
                .onFailure { /* not signed in — login form shows */ }
        }
    }

    fun setTab(tab: Tab) {
        _tab.value = tab
    }

    private fun friendlyError(e: Throwable): String = when (e) {
        is BackendException -> when (e.code) {
            "unauthorized" -> "Wrong username or password."
            else -> e.message ?: "Couldn't reach the server."
        }
        else -> e.message ?: "Couldn't reach the server."
    }

    fun login(username: String, password: String) {
        if (_busy.value) return
        _busy.value = true
        _error.value = null
        viewModelScope.launch {
            runCatching { backend.adminLogin(username, password) }
                .onSuccess {
                    _username.value = username
                    refresh()
                }
                .onFailure { _error.value = friendlyError(it) }
            _busy.value = false
        }
    }

    fun logout() {
        viewModelScope.launch {
            runCatching { backend.adminLogout() }
            _username.value = null
            _stats.value = null
            _content.value = null
        }
    }

    fun refresh() {
        if (_username.value == null) return
        viewModelScope.launch {
            runCatching { backend.adminStats(30) }
                .onSuccess { _stats.value = it }
                .onFailure { _error.value = friendlyError(it) }
            runCatching { backend.adminContent() }
                .onSuccess { _content.value = it }
                .onFailure { _error.value = friendlyError(it) }
        }
    }

    fun deleteBanner(id: Long) = mutate { backend.adminDeleteBanner(id) }
    fun deleteFeatured(id: Long) = mutate { backend.adminDeleteFeatured(id) }
    fun deleteAnnouncement(id: Long) = mutate { backend.adminDeleteAnnouncement(id) }

    fun addBanner(title: String, subtitle: String) = mutate {
        backend.adminCreateBanner(JSONObject().apply {
            put("title", title)
            put("subtitle", subtitle)
            put("actionType", "none")
            put("isActive", true)
        })
    }

    fun addFeatured(videoId: String, title: String, artist: String) = mutate {
        backend.adminCreateFeatured(JSONObject().apply {
            put("videoId", videoId)
            put("title", title)
            put("artist", artist)
            put("isActive", true)
        })
    }

    fun addAnnouncement(title: String, body: String, level: String) = mutate {
        backend.adminCreateAnnouncement(JSONObject().apply {
            put("title", title)
            put("body", body)
            put("level", level)
            put("isActive", true)
        })
    }

    fun setSetting(key: String, value: Any) = mutate {
        backend.adminPutSetting(key, value)
    }

    private fun mutate(block: suspend () -> Unit) {
        viewModelScope.launch {
            runCatching { block() }
                .onSuccess { refresh() }
                .onFailure { _error.value = friendlyError(it) }
        }
    }

    fun clearError() {
        _error.value = null
    }
}
