package com.mozammil.verieon.ui.settings

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Message
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mozammil.verieon.data.integrations.AccountRepository
import com.mozammil.verieon.data.integrations.YtmSyncResult
import com.mozammil.verieon.diagnostics.CrashLog
import com.mozammil.verieon.ui.common.SkinWashBackground
import com.mozammil.verieon.ui.theme.DesignTokens
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import javax.inject.Inject

/**
 * YouTube Music sign-in in an in-app WebView (fix/ytm-webview-login,
 * 1 Dec 2026) — Echo's login, own code, nothing copied.
 *
 * Echo does NOT use OAuth for this: it opens Google sign-in inside
 * the app (`accounts.google.com/ServiceLogin?continue=music.youtube.com`)
 * and captures the session cookie when the page lands on
 * music.youtube.com. Verieon does the same: the user taps sign in,
 * Google opens inside the app, they sign in, the session is verified
 * against the signed-in liked-songs page and stored — no pasting, no
 * client ID, no Cloud project, no secret.
 *
 * The cookie-paste dialog ([YtmCookieDialog] in AccountScreen) stays
 * as "Advanced login" — the fallback when this WebView flow is
 * blocked. The dead Google OAuth button on the account-system screen
 * stays dormant; this flow is the working path.
 *
 * The cookie value is never logged. On success the WebView's history,
 * cache, form data and cookies are cleared — the stored session lives
 * in the encrypted PreferencesStore copy, not in the WebView jar.
 */
private const val YTM_SIGN_IN_URL =
    "https://accounts.google.com/ServiceLogin?continue=https%3A%2F%2Fmusic.youtube.com"
private const val YTM_HOME_URL = "https://music.youtube.com"

/** Cookie names that prove a signed-in YouTube session. */
private val YTM_SESSION_COOKIE_NAMES = listOf("SAPISID", "__Secure-3PSID", "LOGIN_INFO")

/** Hosts that stay inside the WebView; anything else opens in the browser. */
private val ALLOWED_HOSTS = listOf(
    "google.com",
    "youtube.com",
    "gstatic.com",
    "googleusercontent.com",
    "googleapis.com",
    "googlevideo.com",
    "g.co",
    // Google's country-code domains are NOT subdomains of google.com,
    // so a sign-in step routed through one (e.g. google.co.in for an
    // Indian IP) used to bounce the whole flow out to Chrome.
    "google.co.in",
    "google.co.uk",
    "google.de",
    "google.fr",
    "google.com.br",
    "google.com.au",
    "google.ca",
    "google.co.jp",
)

/** Visible for unit tests. */
internal fun hostAllowed(host: String?): Boolean {
    if (host.isNullOrBlank()) return false
    val h = host.lowercase(Locale.ROOT)
    return ALLOWED_HOSTS.any { h == it || h.endsWith(".$it") }
}

/**
 * Log a sign-in navigation for Diagnostics: host + scheme ONLY.
 * Never the query string, cookies, or tokens — a URL can carry a
 * session. Visible for unit tests.
 */
private fun logYtmEvent(context: Context, tag: String, url: Uri?) {
    val detail = if (url == null) {
        "url=<null>"
    } else {
        "scheme=${url.scheme} host=${url.host}"
    }
    CrashLog.recordEvent(context, tag, detail)
}

/**
 * The `browser_fallback_url` of an `intent://` URL, if it has one —
 * the page the link wants the browser to open when the target app
 * is not installed. Pure; visible for unit tests.
 */
internal fun intentFallbackUrl(url: Uri): String? {
    if (url.scheme?.lowercase(Locale.ROOT) != "intent") return null
    return runCatching {
        Intent.parseUri(url.toString(), Intent.URI_INTENT_SCHEME)
            .getStringExtra("browser_fallback_url")
    }.getOrNull()?.takeIf { it.isNotBlank() }
}

/**
 * The one decision point for both WebViews' shouldOverrideUrlLoading.
 * Returns true when the navigation was handled here.
 *
 * While the sign-in is still running, EVERY http(s) navigation stays
 * inside the WebView — Google routes sign-in steps through hosts the
 * allowlist never listed, and any one of them used to throw the whole
 * flow out to Chrome. Only once the session is captured (or for a
 * scheme the WebView genuinely cannot handle) does a navigation
 * leave the app.
 */
private fun handleOverrideUrlLoading(
    view: WebView?,
    url: Uri,
    context: Context,
    signingIn: Boolean,
): Boolean {
    val scheme = url.scheme?.lowercase(Locale.ROOT).orEmpty()
    // "Open in the YouTube Music app" prompts are intent:// links:
    // follow their browser fallback inside the WebView instead of
    // bouncing to Chrome; only fire the intent when there is none.
    if (scheme == "intent") {
        val fallback = intentFallbackUrl(url)
        if (!fallback.isNullOrBlank()) {
            CrashLog.recordEvent(
                context,
                "ytm_login_intent_fallback",
                "scheme=intent fallback-host=" +
                    runCatching { Uri.parse(fallback).host }.getOrNull(),
            )
            view?.loadUrl(fallback)
            return true
        }
        CrashLog.recordEvent(context, "ytm_login_escape", "scheme=intent host=<none>")
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, url)) }
        return true
    }
    if (signingIn && (scheme == "http" || scheme == "https")) {
        return false
    }
    if (!hostAllowed(url.host)) {
        CrashLog.recordEvent(
            context,
            "ytm_login_escape",
            "scheme=$scheme host=${url.host}",
        )
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, url)) }
        return true
    }
    return false
}

/**
 * Replays a main-frame GET without the WebView's `X-Requested-With`
 * header, so Google cannot fingerprint the embedded view. Only the
 * two sign-in-critical hosts, only GETs — POSTs (the password
 * submit) and every other request load normally. Any failure, and
 * any non-200 answer, returns null so the WebView loads the page
 * itself exactly as before.
 */
private fun stripRequestedWithHeader(request: WebResourceRequest): WebResourceResponse? {
    if (!request.isForMainFrame || request.method != "GET") return null
    val url = request.url ?: return null
    val host = url.host?.lowercase(Locale.ROOT) ?: return null
    if (host != "accounts.google.com" && host != "music.youtube.com" &&
        !host.endsWith(".accounts.google.com") && !host.endsWith(".music.youtube.com")
    ) {
        return null
    }
    return runCatching { replayWithoutRequestedWithHeader(request) }.getOrNull()
}

/**
 * The actual replay: follow up to 5 redirects by hand (a hop can
 * set session cookies that must reach the WebView jar before
 * following on), answer only a 200, and null for anything else so
 * the caller falls back to the WebView's default loading.
 */
private fun replayWithoutRequestedWithHeader(
    request: WebResourceRequest,
): WebResourceResponse? {
    val url = request.url ?: return null
    var current = URL(url.toString())
    var hops = 0
    while (hops <= 5) {
        val conn = (current.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            // Redirects by hand: a hop can set session cookies
            // that must reach the WebView jar before following on.
            instanceFollowRedirects = false
            connectTimeout = 15_000
            readTimeout = 30_000
            request.requestHeaders.forEach { (name, value) ->
                if (!name.equals("X-Requested-With", ignoreCase = true) &&
                    !name.equals("Accept-Encoding", ignoreCase = true)
                ) {
                    setRequestProperty(name, value)
                }
            }
            CookieManager.getInstance().getCookie(current.toString())?.let {
                setRequestProperty("Cookie", it)
            }
        }
        conn.headerFields["Set-Cookie"]?.forEach { raw ->
            runCatching {
                CookieManager.getInstance().setCookie(current.toString(), raw)
            }
        }
        val code = conn.responseCode
        if ((code == 301 || code == 302 || code == 303 || code == 307 || code == 308) &&
            hops < 5
        ) {
            val location = conn.getHeaderField("Location")
                ?: run { conn.disconnect(); return null }
            conn.disconnect()
            current = URL(current, location)
            hops++
            continue
        }
        if (code != 200) {
            conn.disconnect()
            return null
        }
        val contentType = conn.contentType ?: "text/html"
        val mimeType = contentType.substringBefore(";").trim().ifBlank { "text/html" }
        val charset = contentType.substringAfter("charset=", "").trim()
            .ifBlank { "UTF-8" }
        return WebResourceResponse(mimeType, charset, 200, "OK", emptyMap(), conn.inputStream)
    }
    return null
}

private fun isYtmHost(host: String?): Boolean {
    if (host.isNullOrBlank()) return false
    val h = host.lowercase(Locale.ROOT)
    return h == "music.youtube.com" || h.endsWith(".music.youtube.com") ||
        h == "youtube.com" || h.endsWith(".youtube.com")
}

private fun cookieHasSession(cookie: String?): Boolean =
    cookie != null && YTM_SESSION_COOKIE_NAMES.any { cookie.contains("$it=") }

enum class YtmLoginStatus { SIGNING_IN, VERIFYING, SUCCESS, FAILED }

data class YtmLoginUiState(
    val status: YtmLoginStatus = YtmLoginStatus.SIGNING_IN,
    val accountName: String? = null,
    val error: String? = null,
    /** A library sync is running right after a successful sign-in. */
    val syncing: Boolean = false,
    /** One-line outcome of that sync, once it finishes. */
    val syncMessage: String? = null,
)

@HiltViewModel
class YtmLoginViewModel @Inject constructor(
    private val accountRepository: AccountRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(YtmLoginUiState())
    val state: StateFlow<YtmLoginUiState> = _state.asStateFlow()

    // onPageFinished can fire more than once for one landing; the
    // session is handed to the repository exactly once per attempt.
    private var handled = false

    /**
     * Called when the WebView lands on music.youtube.com with a
     * signed-in session cookie. Verifies the cookie against the
     * signed-in liked-songs page ([AccountRepository.verifyAndSaveYtmCookie])
     * and stores it; then reads the account name best-effort.
     */
    fun onSessionCookie(cookie: String) {
        if (handled) return
        handled = true
        viewModelScope.launch {
            _state.value = YtmLoginUiState(status = YtmLoginStatus.VERIFYING)
            val ok = accountRepository.verifyAndSaveYtmCookie(cookie)
            if (!ok) {
                handled = false
                _state.value = YtmLoginUiState(
                    status = YtmLoginStatus.FAILED,
                    error = "YouTube did not accept that session — it may " +
                        "have expired already. Try signing in again.",
                )
                return@launch
            }
            val name = runCatching { accountRepository.ytmAccountName(cookie) }.getOrNull()
            _state.value = YtmLoginUiState(
                status = YtmLoginStatus.SUCCESS,
                accountName = name,
                syncing = true,
            )
            // Auto-sync once: a fresh sign-in used to show no
            // playlists until the user found the manual "Sync now"
            // button in Connected services. The sync toggles default
            // on, so this pulls liked songs + playlists straight away.
            val syncResult = runCatching { accountRepository.syncYouTubeMusic() }.getOrNull()
            _state.value = _state.value.copy(
                syncing = false,
                syncMessage = formatSyncMessage(syncResult),
            )
        }
    }

    private fun formatSyncMessage(result: YtmSyncResult?): String {
        if (result == null) {
            return "Signed in — open Connected services and tap Sync now " +
                "to bring in your playlists."
        }
        result.error?.let { return it }
        val parts = mutableListOf<String>()
        if (result.likedTotal > 0) {
            parts += "${result.likedAdded} of ${result.likedTotal} liked songs added"
        }
        if (result.playlistsCreated > 0 || result.playlistsUpdated > 0) {
            parts += "${result.playlistsCreated} playlists created, " +
                "${result.playlistsUpdated} updated " +
                "(${result.playlistTracksAdded} songs)"
        }
        if (result.failedPlaylists > 0) {
            parts += "${result.failedPlaylists} playlists could not be read"
        }
        if (parts.isEmpty()) return "Signed in — your library was already up to date."
        return "Library synced: " + parts.joinToString("; ") + "."
    }

    /** Back to the sign-in page after a failed attempt (fresh WebView). */
    fun resetToSignIn() {
        handled = false
        _state.value = YtmLoginUiState(status = YtmLoginStatus.SIGNING_IN)
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun YtmLoginScreen(
    onBack: () -> Unit,
    viewModel: YtmLoginViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsState()
    val context = LocalContext.current

    // 2FA / account-chooser popup WebView (created by onCreateWindow).
    var popupWebView by remember { mutableStateOf<WebView?>(null) }
    // Main WebView, for reloading it once a popup sign-in completes.
    var mainWebView by remember { mutableStateOf<WebView?>(null) }
    var loadProgress by remember { mutableIntStateOf(0) }

    fun closePopup() {
        popupWebView?.destroy()
        popupWebView = null
    }

    // On success the WebView's own traces are wiped — the stored
    // session lives in the encrypted PreferencesStore copy.
    LaunchedEffect(state.status) {
        if (state.status == YtmLoginStatus.SUCCESS) {
            mainWebView?.apply {
                clearHistory()
                clearCache(true)
                clearFormData()
            }
            CookieManager.getInstance().removeAllCookies(null)
            CookieManager.getInstance().flush()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        SkinWashBackground()
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.Filled.ArrowBack,
                        contentDescription = "Back",
                    )
                }
                Text(
                    text = "Sign in to YouTube Music",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Cancel",
                    )
                }
            }

            when (state.status) {
                YtmLoginStatus.SUCCESS -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CheckCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(64.dp),
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = state.accountName?.let { "Logged in as $it" }
                                ?: "YouTube Music connected",
                            style = MaterialTheme.typography.titleLarge,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        if (state.syncing) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(24.dp),
                                )
                                Text(
                                    text = "Syncing your library…",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        } else {
                            Text(
                                text = state.syncMessage
                                    ?: "Your liked songs and playlists are in your library now.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                        }
                        Spacer(modifier = Modifier.height(24.dp))
                        Button(onClick = onBack) { Text("Done") }
                    }
                }

                YtmLoginStatus.FAILED -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(
                            text = "Sign-in did not work",
                            style = MaterialTheme.typography.titleLarge,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = state.error
                                ?: "Something went wrong while signing in.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(modifier = Modifier.height(24.dp))
                        Button(onClick = { viewModel.resetToSignIn() }) {
                            Text("Try again")
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        TextButton(onClick = onBack) { Text("Cancel") }
                    }
                }

                YtmLoginStatus.SIGNING_IN,
                YtmLoginStatus.VERIFYING -> {
                    Text(
                        text = "Sign in with your Google account. Verieon " +
                            "never sees your password — the session stays " +
                            "on this phone.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(
                            horizontal = DesignTokens.ScreenPadding,
                            vertical = 4.dp,
                        ),
                    )
                    if (loadProgress in 1..99) {
                        LinearProgressIndicator(
                            progress = loadProgress / 100f,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    Box(modifier = Modifier.fillMaxSize()) {
                        AndroidView(
                            modifier = Modifier.fillMaxSize(),
                            factory = { ctx ->
                                WebView(ctx).apply {
                                    layoutParams = ViewGroup.LayoutParams(
                                        ViewGroup.LayoutParams.MATCH_PARENT,
                                        ViewGroup.LayoutParams.MATCH_PARENT,
                                    )
                                    val cookieManager = CookieManager.getInstance()
                                    cookieManager.setAcceptCookie(true)
                                    cookieManager.setAcceptThirdPartyCookies(this, true)
                                    settings.apply {
                                        javaScriptEnabled = true
                                        domStorageEnabled = true
                                        databaseEnabled = true
                                        setSupportMultipleWindows(true)
                                        javaScriptCanOpenWindowsAutomatically = true
                                        // Mask the embedded-view token:
                                        // Google sign-in / 2FA rejects
                                        // WebViews that advertise "; wv"
                                        // plus a Version token.
                                        userAgentString = userAgentString
                                            .replace("; wv", "")
                                            .replace(Regex("Version/\\S+"), "")
                                            .trim()
                                    }
                                    webViewClient = object : WebViewClient() {
                                        override fun shouldOverrideUrlLoading(
                                            view: WebView?,
                                            request: WebResourceRequest?,
                                        ): Boolean {
                                            val url = request?.url ?: return false
                                            val signingIn =
                                                viewModel.state.value.status ==
                                                    YtmLoginStatus.SIGNING_IN ||
                                                    viewModel.state.value.status ==
                                                    YtmLoginStatus.VERIFYING
                                            return handleOverrideUrlLoading(
                                                view,
                                                url,
                                                ctx,
                                                signingIn,
                                            )
                                        }

                                        override fun shouldInterceptRequest(
                                            view: WebView?,
                                            request: WebResourceRequest?,
                                        ): WebResourceResponse? {
                                            if (request == null) return null
                                            return stripRequestedWithHeader(request)
                                        }

                                        override fun onPageFinished(
                                            view: WebView?,
                                            url: String?,
                                        ) {
                                            super.onPageFinished(view, url)
                                            logYtmEvent(
                                                ctx,
                                                "ytm_login_page",
                                                runCatching { Uri.parse(url) }.getOrNull(),
                                            )
                                            if (!isYtmHost(
                                                    runCatching { Uri.parse(url).host }.getOrNull(),
                                                )
                                            ) {
                                                return
                                            }
                                            val cookie = CookieManager.getInstance()
                                                .getCookie(YTM_HOME_URL)
                                            if (cookieHasSession(cookie)) {
                                                viewModel.onSessionCookie(cookie)
                                            }
                                        }
                                    }
                                    webChromeClient = object : WebChromeClient() {
                                        override fun onProgressChanged(
                                            view: WebView?,
                                            newProgress: Int,
                                        ) {
                                            loadProgress = newProgress
                                        }

                                        override fun onCreateWindow(
                                            view: WebView?,
                                            isDialog: Boolean,
                                            isUserGesture: Boolean,
                                            resultMsg: Message?,
                                        ): Boolean {
                                            // 2FA / account-chooser popup:
                                            // show it in an overlay WebView
                                            // inside this screen.
                                            val popup = WebView(ctx).apply {
                                                layoutParams = ViewGroup.LayoutParams(
                                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                                )
                                                settings.apply {
                                                    javaScriptEnabled = true
                                                    domStorageEnabled = true
                                                    databaseEnabled = true
                                                    setSupportMultipleWindows(true)
                                                    javaScriptCanOpenWindowsAutomatically = true
                                                    userAgentString = userAgentString
                                                        .replace("; wv", "")
                                                        .replace(Regex("Version/\\S+"), "")
                                                        .trim()
                                                }
                                                webViewClient = object : WebViewClient() {
                                                    override fun shouldOverrideUrlLoading(
                                                        v: WebView?,
                                                        request: WebResourceRequest?,
                                                    ): Boolean {
                                                        val url = request?.url ?: return false
                                                        val signingIn =
                                                            viewModel.state.value.status ==
                                                                YtmLoginStatus.SIGNING_IN ||
                                                                viewModel.state.value.status ==
                                                                YtmLoginStatus.VERIFYING
                                                        return handleOverrideUrlLoading(
                                                            v,
                                                            url,
                                                            ctx,
                                                            signingIn,
                                                        )
                                                    }

                                                    override fun shouldInterceptRequest(
                                                        v: WebView?,
                                                        request: WebResourceRequest?,
                                                    ): WebResourceResponse? {
                                                        if (request == null) return null
                                                        return stripRequestedWithHeader(request)
                                                    }

                                                    override fun onPageFinished(
                                                        v: WebView?,
                                                        url: String?,
                                                    ) {
                                                        super.onPageFinished(v, url)
                                                        logYtmEvent(
                                                            ctx,
                                                            "ytm_login_page",
                                                            runCatching { Uri.parse(url) }.getOrNull(),
                                                        )
                                                        if (isYtmHost(
                                                                runCatching {
                                                                    Uri.parse(url).host
                                                                }.getOrNull(),
                                                            )
                                                        ) {
                                                            // Signed in inside the
                                                            // popup: close it and let
                                                            // the main WebView pick
                                                            // the session up.
                                                            closePopup()
                                                            mainWebView?.loadUrl(YTM_HOME_URL)
                                                        }
                                                    }
                                                }
                                            }
                                            if (resultMsg == null) return false
                                            val transport =
                                                resultMsg.obj as? WebView.WebViewTransport
                                            transport?.webView = popup
                                            resultMsg.sendToTarget()
                                            popupWebView = popup
                                            return true
                                        }

                                        override fun onCloseWindow(view: WebView?) {
                                            closePopup()
                                        }
                                    }
                                    // Fresh sign-in every time: no stale
                                    // session from an earlier attempt.
                                    cookieManager.removeAllCookies {
                                        loadUrl(YTM_SIGN_IN_URL)
                                    }
                                }
                            },
                            update = { webView -> mainWebView = webView },
                            onRelease = { webView -> webView.destroy() },
                        )
                        if (state.status == YtmLoginStatus.VERIFYING) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .align(Alignment.BottomCenter)
                                    .padding(16.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(24.dp),
                                    )
                                    Text(
                                        text = "Checking your YouTube Music session…",
                                        style = MaterialTheme.typography.bodyMedium,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // 2FA / account-chooser popup, rendered above the main WebView.
    popupWebView?.let { popup ->
        Dialog(onDismissRequest = { closePopup() }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    IconButton(onClick = { closePopup() }) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Close",
                        )
                    }
                }
                AndroidView(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(480.dp),
                    factory = { popup },
                    // The popup WebView is created by onCreateWindow
                    // and destroyed by closePopup — never here.
                    onRelease = { },
                )
            }
        }
    }
}
