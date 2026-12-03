package com.mozammil.verieon.data.innertube

import android.content.Context
import com.mozammil.verieon.data.local.PreferencesStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.security.KeyFactory
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.util.Base64
import javax.inject.Inject
import javax.inject.Singleton

/**
 * One InnerTube client identity (Slice F, ARCHITECTURE.md §6.1.1).
 *
 * The /player fallback chain is data now, not hardcoded constants:
 * identities live in a bundled `clients.json` (the fallback of last
 * resort) and in a remote copy that can be hot-fixed without a new
 * APK. The fields mirror what [InnerTubeClient] sends per client —
 * name, version, numeric id, User-Agent, host, and the per-client
 * context extras (music endpoint, screen, OS, device model, UA in
 * context, embed URL).
 *
 * Own code only — these identities are the ones REA-verified against
 * Echo's public behaviour (technique only, no Echo/InnerTubeX code).
 */
data class ClientIdentity(
    val name: String,
    val version: String,
    val numericId: String,
    val userAgent: String,
    val host: String,
    val musicEndpoint: Boolean = false,
    val screen: String? = null,
    val osName: String? = null,
    val deviceModel: String? = null,
    val includeUserAgentInContext: Boolean = false,
    val embedUrl: String? = null,
)

/** Update info carried inside the remote config document (§12.1). */
data class UpdateInfo(
    val versionCode: Int,
    val versionName: String,
    val apkUrl: String,
    val notes: String,
    // Update popup (1 Dec 2026): the human label ("Hotfix 7") and
    // the changelog lines shown in the popup. Defaulted so older
    // call sites (tests, bundled config) keep compiling.
    val versionLabel: String = "",
    val changelog: List<String> = emptyList(),
)

/** A parsed client-config document (bundled or remote). */
data class ClientConfigDocument(
    val version: Int,
    val updatedAt: String?,
    val clients: List<ClientIdentity>,
    val update: UpdateInfo?,
)

/** Where the active client list came from (shown in Diagnostics). */
enum class ClientConfigSource {
    BUNDLED, REMOTE, CACHED
}

/**
 * The built-in chain (Slice F) — byte-for-byte the identities the
 * resolver has used since Stage 1, in the verified order
 * (ARCHITECTURE.md §6.1). This is the fallback of last resort: the
 * bundled `assets/clients.json` carries the same list, and any
 * failure reading it falls back here, so playback can never break
 * because a config file is missing.
 */
object BuiltInClients {
    val WEB_REMIX = ClientIdentity(
        name = "WEB_REMIX",
        version = "1.20250101.00.00",
        numericId = "67",
        userAgent = "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:140.0) " +
            "Gecko/20100101 Firefox/140.0",
        host = "music.youtube.com",
        musicEndpoint = true,
    )
    val DEFAULT: List<ClientIdentity> = listOf(
        ClientIdentity(
            name = "VISIONOS",
            version = "1.02",
            numericId = "101",
            userAgent = "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) " +
                "AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.0 Safari/605.1.15",
            host = "music.youtube.com",
            musicEndpoint = true,
            osName = "visionOS",
            deviceModel = "RealityDevice17,1",
        ),
        ClientIdentity(
            name = "ANDROID_VR",
            version = "1.65.10",
            numericId = "28",
            userAgent = "Mozilla/5.0 (Linux; Android 12; Quest 3) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) OculusBrowser/25.0.0.0.0",
            host = "music.youtube.com",
            musicEndpoint = true,
            includeUserAgentInContext = true,
        ),
        ClientIdentity(
            name = "IOS_PRODUCER",
            version = "0.10",
            numericId = "92",
            userAgent = "com.google.ios.youtubeproducer/0.10 " +
                "(iPhone16,2; U; CPU iOS 18_6_2 like Mac OS X)",
            host = "www.youtube.com",
        ),
        ClientIdentity(
            name = "TVHTML5",
            version = "5.20260707",
            numericId = "7",
            userAgent = "Mozilla/5.0 (ChromiumStylePlatform) Cobalt/Version",
            host = "www.youtube.com",
        ),
        ClientIdentity(
            name = "ANDROID",
            version = "19.09.37",
            numericId = "3",
            userAgent = "com.google.android.youtube/19.09.37 " +
                "(Linux; U; Android 14; en_US; Pixel 8)",
            host = "www.youtube.com",
        ),
        ClientIdentity(
            name = "TVHTML5_SIMPLY_EMBEDDED_PLAYER",
            version = "2.0",
            numericId = "75",
            userAgent = "Mozilla/5.0 (ChromiumStylePlatform) Cobalt/Version",
            host = "music.youtube.com",
            musicEndpoint = true,
            screen = "EMBED",
            embedUrl = "https://www.reddit.com/",
        ),
        WEB_REMIX,
    )
}

/**
 * Strict parsing + signature verification for client-config
 * documents (Slice F, §6.1.1 + Claude review). Pure functions —
 * unit-tested on the JVM, no Android framework except
 * `java.util.Base64` (available on device from API 26, our min SDK).
 *
 * Validation before use: strict schema check; hosts must be on the
 * allowlist; max 12 entries; duplicate names rejected. Anything
 * invalid → the remote file is ignored and the last good cached
 * copy (then the bundled one) is kept.
 *
 * Signing: the remote `clients.json` is signed with ECDSA P-256;
 * the public key is bundled in the APK
 * (`assets/clients_pubkey.pem`); an unsigned or badly-signed remote
 * file is rejected like any invalid one. The signature is a
 * detached base64 DER signature over the raw file bytes, fetched
 * from `<config-url>.sig`. Sign with:
 * `openssl dgst -sha256 -sign <private-key>.pem -out clients.json.sig clients.json`
 * (private key lives in `~/workspace/echo-music-recreation/keys/`,
 * never in git, never in the app).
 */
object ClientConfigParser {
    /** Hosts a client identity is ever allowed to talk to. */
    val ALLOWED_HOSTS = setOf(
        "music.youtube.com",
        "www.youtube.com",
        "youtubei.googleapis.com",
    )
    const val MAX_CLIENTS = 12

    /** Parse + validate a config document. Failure carries the reason. */
    fun parseDocument(jsonText: String): Result<ClientConfigDocument> =
        runCatching {
            val root = JSONObject(jsonText)
            val version = root.optInt("version", 1)
            require(version >= 1) { "config version must be >= 1" }
            val updatedAt = root.optString("updatedAt").takeIf { it.isNotBlank() }
            val clientsArray = root.optJSONArray("clients")
                ?: throw IllegalArgumentException("config has no 'clients' array")
            require(clientsArray.length() in 1..MAX_CLIENTS) {
                "config must list 1..$MAX_CLIENTS clients, found ${clientsArray.length()}"
            }
            val clients = (0 until clientsArray.length()).map { i ->
                parseClient(clientsArray.optJSONObject(i)
                    ?: throw IllegalArgumentException("client #$i is not an object"))
            }
            val names = clients.map { it.name }
            require(names.size == names.toSet().size) {
                "config lists a client name twice: ${names.groupBy { it }.filter { it.value.size > 1 }.keys}"
            }
            val update = root.optJSONObject("update")?.let { parseUpdate(it) }
            ClientConfigDocument(version, updatedAt, clients, update)
        }

    private fun parseClient(obj: JSONObject): ClientIdentity {
        fun required(field: String): String =
            obj.optString(field).takeIf { it.isNotBlank() }
                ?: throw IllegalArgumentException("client is missing '$field'")
        val name = required("name")
        val version = required("version")
        val numericId = required("numericId")
        require(numericId.all { it.isDigit() }) {
            "client $name: numericId must be digits, got '$numericId'"
        }
        val userAgent = required("userAgent")
        val host = required("host")
        require(host in ALLOWED_HOSTS) {
            "client $name: host '$host' is not on the allowlist"
        }
        val embedUrl = obj.optString("embedUrl").takeIf { it.isNotBlank() }
        if (embedUrl != null) {
            require(embedUrl.startsWith("https://")) {
                "client $name: embedUrl must be https"
            }
        }
        return ClientIdentity(
            name = name,
            version = version,
            numericId = numericId,
            userAgent = userAgent,
            host = host,
            musicEndpoint = obj.optBoolean("musicEndpoint", false),
            screen = obj.optString("screen").takeIf { it.isNotBlank() },
            osName = obj.optString("osName").takeIf { it.isNotBlank() },
            deviceModel = obj.optString("deviceModel").takeIf { it.isNotBlank() },
            includeUserAgentInContext = obj.optBoolean("includeUserAgentInContext", false),
            embedUrl = embedUrl,
        )
    }

    private fun parseUpdate(obj: JSONObject): UpdateInfo {
        val versionCode = obj.optInt("versionCode", -1)
        require(versionCode > 0) { "update.versionCode must be > 0" }
        val versionName = obj.optString("versionName").takeIf { it.isNotBlank() }
            ?: throw IllegalArgumentException("update is missing 'versionName'")
        val apkUrl = obj.optString("apkUrl").takeIf { it.isNotBlank() }
            ?: throw IllegalArgumentException("update is missing 'apkUrl'")
        require(apkUrl.startsWith("https://")) {
            "update.apkUrl must be https"
        }
        return UpdateInfo(
            versionCode = versionCode,
            versionName = versionName,
            apkUrl = apkUrl,
            notes = obj.optString("notes").orEmpty(),
        )
    }

    /**
     * Verify a detached ECDSA P-256 signature (DER, base64) over
     * [payload] against a PEM SPKI public key. Returns false for any
     * malformed input — never throws.
     */
    fun verifySignature(
        payload: ByteArray,
        signatureBase64: String,
        publicKeyPem: String,
    ): Boolean {
        return try {
            val pemBody = publicKeyPem.lines()
                .filter { !it.startsWith("-----") && it.isNotBlank() }
                .joinToString("")
            val keyBytes = Base64.getMimeDecoder().decode(pemBody)
            val publicKey = KeyFactory.getInstance("EC")
                .generatePublic(X509EncodedKeySpec(keyBytes))
            val signatureBytes = Base64.getMimeDecoder().decode(signatureBase64.trim())
            val verifier = Signature.getInstance("SHA256withECDSA")
            verifier.initVerify(publicKey)
            verifier.update(payload)
            verifier.verify(signatureBytes)
        } catch (_: Exception) {
            false
        }
    }
}

/** Counts consecutive playback failures; trips rollback at N. Pure. */
class PlaybackFailureTracker(private val threshold: Int = 3) {
    private var consecutiveFailures = 0

    fun recordSuccess() {
        consecutiveFailures = 0
    }

    /**
     * Record one failed resolve. Returns true exactly when the
     * threshold is reached (the caller rolls back to the bundled
     * config and the counter resets).
     */
    fun recordFailure(): Boolean {
        consecutiveFailures++
        return if (consecutiveFailures >= threshold) {
            consecutiveFailures = 0
            true
        } else {
            false
        }
    }

    fun failures(): Int = consecutiveFailures
}

/** Source of the /player client chain (never empty). */
interface ClientConfigProvider {
    fun currentClients(): List<ClientIdentity>
    fun currentSource(): ClientConfigSource
    fun currentUpdate(): UpdateInfo?

    /** A resolve succeeded — the active config is good. No-op by default. */
    fun recordPlaybackSuccess() {}

    /**
     * A resolve failed outright. No-op by default; the remote
     * implementation counts consecutive failures and rolls back to
     * the bundled config after N (see [RemoteClientConfig]).
     */
    fun recordPlaybackFailure() {}
}

/**
 * Bundled + remote client config (Slice F, §6.1.1).
 *
 * - Bundled `assets/clients.json` is the fallback of last resort
 *   (identical to [BuiltInClients.DEFAULT]).
 * - The remote copy is fetched at most once per 6 h from
 *   [DEFAULT_CONFIG_URL], verified (schema + ECDSA P-256 signature
 *   against the bundled public key) before use, and cached as the
 *   last good copy in DataStore. Any failure keeps the previous
 *   state — the app never ends up with no client list.
 * - Rollback: after [ROLLBACK_AFTER_FAILURES] consecutive playback
 *   failures while a remote/cached config is active, the bundled
 *   config is restored automatically.
 * - Toggle `remote_client_config` (default ON; one-line disclosure
 *   in Diagnostics; §6.5). Off means bundled only.
 *
 * The remote host is TBD at deploy time: the repo is private, so
 * the config cannot be a raw URL of it (that needs a token).
 * Per §6.1.1 the host is a tiny separate public repo/gist or a
 * Cloudflare Worker under a neutral name — not an obvious public
 * repo (DMCA/takedown visibility). Until it is set,
 * [DEFAULT_CONFIG_URL] is blank and the remote path is a no-op:
 * the app runs on the bundled config, exactly as before.
 */
@Singleton
class RemoteClientConfig @Inject constructor(
    @ApplicationContext private val context: Context,
    private val okHttp: OkHttpClient,
    private val preferencesStore: PreferencesStore,
) : ClientConfigProvider {

    companion object {
        /** TBD — host to be set at deploy time (see class doc). */
        const val DEFAULT_CONFIG_URL = ""
        const val FETCH_INTERVAL_MS = 6L * 60 * 60 * 1000
        const val ROLLBACK_AFTER_FAILURES = 3
        private const val BUNDLED_ASSET = "clients.json"
        private const val PUBLIC_KEY_ASSET = "clients_pubkey.pem"
    }

    sealed class RefreshResult {
        /** No remote URL configured yet — bundled config stays. */
        object NotConfigured : RefreshResult()
        /** Remote config is off in settings — bundled only. */
        object Disabled : RefreshResult()
        /** Remote copy fetched + verified; now active. */
        data class Updated(val source: ClientConfigSource) : RefreshResult()
        /** Fetch/verify/parse failed; previous config kept. */
        data class Failed(val reason: String) : RefreshResult()
    }

    private data class State(
        val clients: List<ClientIdentity>,
        val source: ClientConfigSource,
        val updatedAt: String?,
        val fetchedAtMs: Long?,
        val update: UpdateInfo?,
    )

    @Volatile
    private var state: State = State(
        clients = loadBundled(),
        source = ClientConfigSource.BUNDLED,
        updatedAt = null,
        fetchedAtMs = null,
        update = null,
    )

    @Volatile
    private var lastFetchAttemptMs = 0L
    private val failureTracker = PlaybackFailureTracker(ROLLBACK_AFTER_FAILURES)

    /** Bundled asset, or the built-in chain if the asset is unreadable. */
    private fun loadBundled(): List<ClientIdentity> =
        runCatching {
            context.assets.open(BUNDLED_ASSET).bufferedReader().use { reader ->
                ClientConfigParser.parseDocument(reader.readText()).getOrThrow().clients
            }
        }.getOrDefault(BuiltInClients.DEFAULT)

    /** Load the last good cached remote copy (if any), then refresh. */
    suspend fun initialize() {
        if (!runCatching { preferencesStore.remoteClientConfigEnabled.first() }
                .getOrDefault(true)
        ) return
        runCatching { preferencesStore.remoteClientsJson.first() }
            .getOrNull()
            ?.takeIf { it.isNotBlank() }
            ?.let { cached ->
                ClientConfigParser.parseDocument(cached).getOrNull()?.let { doc ->
                    state = State(
                        clients = doc.clients,
                        source = ClientConfigSource.CACHED,
                        updatedAt = doc.updatedAt,
                        fetchedAtMs = runCatching {
                            preferencesStore.remoteConfigFetchedAt.first()
                        }.getOrNull(),
                        update = doc.update,
                    )
                }
            }
        refreshIfStale()
    }

    /** Fetch the remote copy if the 6 h interval has passed. */
    suspend fun refreshIfStale() {
        if (System.currentTimeMillis() - lastFetchAttemptMs < FETCH_INTERVAL_MS) return
        refreshNow()
    }

    /** Fetch + verify the remote copy now, whatever the interval. */
    suspend fun refreshNow(): RefreshResult = withContext(Dispatchers.IO) {
        if (!runCatching { preferencesStore.remoteClientConfigEnabled.first() }
                .getOrDefault(true)
        ) return@withContext RefreshResult.Disabled
        val url = DEFAULT_CONFIG_URL
        if (url.isBlank()) return@withContext RefreshResult.NotConfigured
        lastFetchAttemptMs = System.currentTimeMillis()
        try {
            val payload = fetchBytes(url)
                ?: return@withContext RefreshResult.Failed("Empty response from $url")
            val signature = fetchBytes("$url.sig")
                ?.decodeToString()
                ?: return@withContext RefreshResult.Failed("No signature file at $url.sig")
            val publicKeyPem = context.assets.open(PUBLIC_KEY_ASSET)
                .bufferedReader().use { it.readText() }
            if (!ClientConfigParser.verifySignature(payload, signature, publicKeyPem)) {
                return@withContext RefreshResult.Failed("Bad signature — remote file rejected")
            }
            val doc = ClientConfigParser.parseDocument(payload.decodeToString()).getOrElse {
                return@withContext RefreshResult.Failed("Invalid remote config: ${it.message}")
            }
            preferencesStore.setRemoteClientsJson(payload.decodeToString())
            preferencesStore.setRemoteConfigFetchedAt(System.currentTimeMillis())
            state = State(
                clients = doc.clients,
                source = ClientConfigSource.REMOTE,
                updatedAt = doc.updatedAt,
                fetchedAtMs = System.currentTimeMillis(),
                update = doc.update,
            )
            failureTracker.recordSuccess()
            RefreshResult.Updated(ClientConfigSource.REMOTE)
        } catch (e: Exception) {
            RefreshResult.Failed(e.message ?: e.javaClass.simpleName)
        }
    }

    private fun fetchBytes(url: String): ByteArray? {
        val request = Request.Builder().url(url).get().build()
        okHttp.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("HTTP ${response.code} from $url")
            }
            return response.body?.bytes()
        }
    }

    /** A resolve succeeded — the active config is good. */
    override fun recordPlaybackSuccess() = failureTracker.recordSuccess()

    /**
     * A resolve failed outright. After N consecutive failures on a
     * remote/cached config, roll back to the bundled config.
     * Returns true when a rollback happened.
     */
    override fun recordPlaybackFailure() {
        if (!failureTracker.recordFailure()) return
        if (state.source == ClientConfigSource.BUNDLED) return
        state = State(
            clients = loadBundled(),
            source = ClientConfigSource.BUNDLED,
            updatedAt = null,
            fetchedAtMs = null,
            update = null,
        )
    }

    override fun currentClients(): List<ClientIdentity> = state.clients

    override fun currentSource(): ClientConfigSource = state.source

    override fun currentUpdate(): UpdateInfo? = state.update

    /** Human-readable config state for Diagnostics. */
    fun describeState(): String {
        val base = when (state.source) {
            ClientConfigSource.BUNDLED -> "Bundled config"
            ClientConfigSource.REMOTE -> "Remote config"
            ClientConfigSource.CACHED -> "Cached remote config"
        }
        val whenPart = state.updatedAt?.let { " (updated $it)" }.orEmpty()
        return "$base — ${state.clients.size} clients$whenPart"
    }
}
