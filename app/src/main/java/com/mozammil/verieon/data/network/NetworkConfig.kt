package com.mozammil.verieon.data.network

import com.mozammil.verieon.model.IpVersion
import com.mozammil.verieon.model.ProxySettings
import com.mozammil.verieon.model.ProxyType
import okhttp3.Authenticator
import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.Route
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.ProxySelector
import java.net.SocketAddress
import java.net.URI
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Live network settings (Slice F, R-NET + R-PROXY). One volatile
 * holder so OkHttp's [Dns]/[ProxySelector]/[Authenticator] — which
 * are fixed at client-build time — always see the current values.
 * The values are synced from DataStore by [NetworkSettingsSync]
 * (started in MainViewModel); until the first sync they are the
 * defaults (Auto IP, no proxy), which is exactly the old behaviour.
 */
@Singleton
class NetworkConfig @Inject constructor() {
    @Volatile var ipVersion: IpVersion = IpVersion.AUTO
    @Volatile var proxy: ProxySettings = ProxySettings()
}

/**
 * IP-version DNS filter (Slice F, R-NET — ARCHITECTURE.md §9.5).
 * AUTO delegates to the system resolver unchanged; IPv4/IPv6 keep
 * only addresses of that family. A broken IPv6 network that blocks
 * playback is the use case — force IPv4 and the same hosts resolve
 * over v4.
 */
class IpVersionDns(
    private val config: NetworkConfig,
    private val delegate: Dns = Dns.SYSTEM,
) : Dns {
    override fun lookup(hostname: String): List<InetAddress> {
        val addresses = delegate.lookup(hostname)
        return when (config.ipVersion) {
            IpVersion.AUTO -> addresses
            IpVersion.IPV4 -> addresses.filterIsInstance<Inet4Address>()
                .ifEmpty { addresses }
            IpVersion.IPV6 -> addresses.filterIsInstance<Inet6Address>()
                .ifEmpty { addresses }
        }
    }
}

/**
 * Proxy selector (Slice F, R-PROXY — ARCHITECTURE.md §9.5). Disabled
 * (or unusable: no host) → direct connection, exactly as before.
 * Enabled → the configured HTTP or SOCKS proxy for every request.
 * Localhost is never proxied (the player never needs it, and a
 * proxy loop would break local playback outright).
 */
class OctaveProxySelector(
    private val config: NetworkConfig,
) : ProxySelector() {
    override fun select(uri: URI?): List<Proxy> {
        val proxySettings = config.proxy
        if (!proxySettings.isUsable) return listOf(Proxy.NO_PROXY)
        val host = uri?.host.orEmpty()
        if (host == "localhost" || host == "127.0.0.1" || host == "::1") {
            return listOf(Proxy.NO_PROXY)
        }
        val type = when (proxySettings.type) {
            ProxyType.HTTP -> Proxy.Type.HTTP
            ProxyType.SOCKS -> Proxy.Type.SOCKS
        }
        return listOf(
            // createUnresolved: no DNS lookup at select() time — the
            // proxy host is resolved when OkHttp actually connects.
            // (new InetSocketAddress(host, port) resolves eagerly and
            // its toString() then depends on whether the host resolved.)
            Proxy(type, InetSocketAddress.createUnresolved(proxySettings.host, proxySettings.port)),
        )
    }

    override fun connectFailed(uri: URI?, sa: SocketAddress?, ioe: java.io.IOException?) {
        // Nothing to do — the failure surfaces on the request itself.
    }
}

/**
 * Proxy authenticator (R-PROXY): supplies the configured username /
 * password to a proxy that asks for them, and only to the proxy
 * (never to the origin server). No credentials configured → no
 * auth header is sent.
 */
class OctaveProxyAuthenticator(
    private val config: NetworkConfig,
) : Authenticator {
    override fun authenticate(route: Route?, response: Response): Request? {
        val proxySettings = config.proxy
        if (!proxySettings.isUsable) return null
        if (proxySettings.username.isBlank()) return null
        // One attempt only — a second 407 means the credentials are
        // wrong; looping would hammer the proxy.
        if (response.request.header("Proxy-Authorization") != null) return null
        val credentials = okhttp3.Credentials.basic(
            proxySettings.username,
            proxySettings.password,
        )
        return response.request.newBuilder()
            .header("Proxy-Authorization", credentials)
            .build()
    }
}

/**
 * Proxy "Test connection" (Slice F, R-PROXY, T17). Builds a
 * short-timeout client that uses ONLY the configured proxy and
 * issues one request to YouTube Music. Any HTTP answer at all means
 * the proxy works (the test checks the proxy, not the service);
 * only a transport failure is a failure. Reports in plain words.
 */
object ProxyTester {
    suspend fun testConnection(
        baseClient: OkHttpClient,
        settings: ProxySettings,
    ): String = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        if (!settings.isUsable) {
            return@withContext "No proxy set — turn the proxy on and " +
                "fill in the host first."
        }
        try {
            val type = when (settings.type) {
                ProxyType.HTTP -> Proxy.Type.HTTP
                ProxyType.SOCKS -> Proxy.Type.SOCKS
            }
            val client = baseClient.newBuilder()
                .proxy(Proxy(type, InetSocketAddress(settings.host, settings.port)))
                .proxyAuthenticator { _, response ->
                    if (settings.username.isBlank()) return@proxyAuthenticator null
                    if (response.request.header("Proxy-Authorization") != null) null
                    else response.request.newBuilder()
                        .header(
                            "Proxy-Authorization",
                            okhttp3.Credentials.basic(
                                settings.username, settings.password,
                            ),
                        )
                        .build()
                }
                .connectTimeout(10, java.util.concurrent.TimeUnit.SECONDS)
                .readTimeout(10, java.util.concurrent.TimeUnit.SECONDS)
                .build()
            val request = Request.Builder()
                .url("https://music.youtube.com/")
                .head()
                .build()
            client.newCall(request).execute().use { response ->
                "Proxy works — reached YouTube Music (HTTP ${response.code})."
            }
        } catch (e: Exception) {
            "Proxy failed — ${e.message ?: "could not connect"}. " +
                "Check the host, port and credentials."
        }
    }
}
