package com.mozammil.verieon.data.network

import com.mozammil.verieon.model.IpVersion
import com.mozammil.verieon.model.ProxySettings
import com.mozammil.verieon.model.ProxyType
import kotlinx.coroutines.runBlocking
import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.URI

/**
 * Network settings tests (Slice F, R-NET + R-PROXY — ARCHITECTURE.md §9.5).
 * The DNS filter and proxy selector are pure and JVM-testable; the
 * proxy tester is only exercised for its no-network paths here
 * (the live path is a phone/CI check, not a unit test).
 */
class NetworkConfigTest {

    private fun fakeDns(vararg addresses: String) = object : Dns {
        override fun lookup(hostname: String): List<InetAddress> =
            addresses.map { InetAddress.getByName(it) }
    }

    @Test
    fun autoDnsPassesAddressesThroughUnchanged() {
        val config = NetworkConfig().apply { ipVersion = IpVersion.AUTO }
        val dns = IpVersionDns(config, fakeDns("93.184.216.34", "2606:2800:220:1:248:1893:25c8:1946"))
        assertEquals(2, dns.lookup("example.com").size)
    }

    @Test
    fun ipv4DnsKeepsOnlyV4Addresses() {
        val config = NetworkConfig().apply { ipVersion = IpVersion.IPV4 }
        val dns = IpVersionDns(config, fakeDns("93.184.216.34", "2606:2800:220:1:248:1893:25c8:1946"))
        val result = dns.lookup("example.com")
        assertEquals(1, result.size)
        assertEquals("93.184.216.34", result[0].hostAddress)
    }

    @Test
    fun ipv6DnsKeepsOnlyV6Addresses() {
        val config = NetworkConfig().apply { ipVersion = IpVersion.IPV6 }
        val dns = IpVersionDns(config, fakeDns("93.184.216.34", "2606:2800:220:1:248:1893:25c8:1946"))
        val result = dns.lookup("example.com")
        assertEquals(1, result.size)
        assertTrue(result[0].hostAddress.contains(":"))
    }

    @Test
    fun dnsFilterFallsBackToUnfilteredWhenFamilyIsEmpty() {
        val config = NetworkConfig().apply { ipVersion = IpVersion.IPV6 }
        val dns = IpVersionDns(config, fakeDns("93.184.216.34"))
        // No v6 address at all — return the v4 list rather than nothing.
        assertEquals(listOf("93.184.216.34"), dns.lookup("example.com").map { it.hostAddress })
    }

    @Test
    fun disabledProxyGoesDirect() {
        val config = NetworkConfig() // defaults: proxy disabled
        val selector = OctaveProxySelector(config)
        assertEquals(
            listOf(Proxy.NO_PROXY),
            selector.select(URI("https://music.youtube.com/")),
        )
    }

    @Test
    fun enabledProxyIsUsedForRemoteHosts() {
        val config = NetworkConfig().apply {
            proxy = ProxySettings(enabled = true, type = ProxyType.HTTP, host = "proxy.example.com", port = 8080)
        }
        val selector = OctaveProxySelector(config)
        val proxies = selector.select(URI("https://music.youtube.com/"))
        assertEquals(1, proxies.size)
        assertEquals(Proxy.Type.HTTP, proxies[0].type())
        // hostString, not address().toString(): an unresolved
        // InetSocketAddress renders as "host/<unresolved>:port",
        // so toString().substringBefore(":") is never the bare host.
        assertEquals(
            "proxy.example.com",
            (proxies[0].address() as InetSocketAddress).hostString,
        )
    }

    @Test
    fun localhostIsNeverProxied() {
        val config = NetworkConfig().apply {
            proxy = ProxySettings(enabled = true, type = ProxyType.SOCKS, host = "proxy.example.com", port = 1080)
        }
        val selector = OctaveProxySelector(config)
        assertEquals(listOf(Proxy.NO_PROXY), selector.select(URI("http://localhost:8080/")))
        assertEquals(listOf(Proxy.NO_PROXY), selector.select(URI("http://127.0.0.1/")))
    }

    @Test
    fun proxySettingsUsability() {
        assertTrue(ProxySettings(enabled = true, host = "proxy.example.com").isUsable)
        assertTrue(!ProxySettings(enabled = false, host = "proxy.example.com").isUsable)
        assertTrue(!ProxySettings(enabled = true, host = "").isUsable)
        assertTrue(!ProxySettings(enabled = true, host = "proxy.example.com", port = 0).isUsable)
        assertTrue(!ProxySettings(enabled = true, host = "proxy.example.com", port = 70000).isUsable)
    }

    private fun proxy407Response(request: Request) = Response.Builder()
        .request(request)
        .protocol(Protocol.HTTP_1_1)
        .code(407)
        .message("Proxy Authentication Required")
        .build()

    @Test
    fun authenticatorAddsProxyAuthorizationOnce() {
        val config = NetworkConfig().apply {
            proxy = ProxySettings(enabled = true, host = "proxy.example.com", username = "user", password = "secret")
        }
        val authenticator = OctaveProxyAuthenticator(config)
        val request = Request.Builder().url("https://music.youtube.com/").build()
        val authed = authenticator.authenticate(null, proxy407Response(request))
        val header = authed?.header("Proxy-Authorization")
        require(header != null)
        assertTrue(header.startsWith("Basic "))

        // A second 407 with the header already present must not loop.
        val second = authenticator.authenticate(null, proxy407Response(authed))
        assertNull(second)
    }

    @Test
    fun authenticatorStaysSilentWithoutCredentials() {
        val config = NetworkConfig().apply {
            proxy = ProxySettings(enabled = true, host = "proxy.example.com")
        }
        val authenticator = OctaveProxyAuthenticator(config)
        val request = Request.Builder().url("https://music.youtube.com/").build()
        assertNull(authenticator.authenticate(null, proxy407Response(request)))
    }

    @Test
    fun proxyTesterReportsUnusableProxyInPlainWords() = runBlocking {
        val result = ProxyTester.testConnection(OkHttpClient(), ProxySettings())
        assertTrue(result.startsWith("No proxy set"))
    }

    @Test
    fun proxyTesterReportsUnreachableProxyAsFailure() = runBlocking {
        // Nothing listens on localhost:1 — a fast, local-only failure.
        val result = ProxyTester.testConnection(
            OkHttpClient(),
            ProxySettings(enabled = true, host = "127.0.0.1", port = 1),
        )
        assertTrue(result.startsWith("Proxy failed"))
    }
}
