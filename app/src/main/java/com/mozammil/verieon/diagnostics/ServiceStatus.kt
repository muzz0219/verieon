package com.mozammil.verieon.diagnostics

import com.mozammil.verieon.data.innertube.ClientConfigSource
import com.mozammil.verieon.data.innertube.ClientConfigProvider
import com.mozammil.verieon.data.innertube.ResolutionRecord
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Service status (Slice F, R-STATUS — ARCHITECTURE.md §9.5, replaces
 * dropped settings #260, #298). InnerTube reachability, LRCLib
 * reachability, remote-config version, last successful resolve per
 * client — with a one-line summary at the top (T20): "All services
 * up" or "X is down". All local; nothing is uploaded.
 *
 * Reachability is a short-timeout GET to the service's base URL and
 * only answers "reachable" (2xx/3xx) vs "down" — it is not a health
 * check of any API, and it says so on screen.
 */
enum class ServiceState { UP, DOWN, UNKNOWN }

data class ServiceCheck(
    val name: String,
    val state: ServiceState,
    val detail: String,
)

data class ServiceStatus(
    val checks: List<ServiceCheck>,
    val summary: String,
)

object ServiceStatusChecker {
    /** Pure summary (T20) — unit-tested on the JVM. */
    fun summarize(checks: List<ServiceCheck>): String {
        val down = checks.filter { it.state == ServiceState.DOWN }
        if (down.isEmpty()) return "All services up"
        val names = down.joinToString(", ") { it.name }
        return if (down.size == 1) "$names is down" else "$names are down"
    }

    /**
     * Run every check. [probe] returns the HTTP status for a URL,
     * or null on any failure (transport, timeout, non-2xx/3xx is
     * still a status — the caller decides). The probe is injected
     * so tests can fake it; the app passes a short-timeout OkHttp GET.
     */
    suspend fun checkAll(
        probe: suspend (String) -> Int?,
        remoteConfig: ClientConfigProvider,
        resolutionHistory: () -> List<ResolutionRecord>,
    ): ServiceStatus {
        val checks = mutableListOf<ServiceCheck>()

        val innerTubeStatus = probe("https://music.youtube.com/")
        checks.add(
            ServiceCheck(
                name = "InnerTube (YouTube Music)",
                state = if (innerTubeStatus != null) ServiceState.UP else ServiceState.DOWN,
                detail = innerTubeStatus?.let { "Reachable (HTTP $it)" }
                    ?: "Unreachable — check your connection",
            ),
        )

        val lrclibStatus = probe("https://lrclib.net/")
        checks.add(
            ServiceCheck(
                name = "LRCLib (lyrics)",
                state = if (lrclibStatus != null) ServiceState.UP else ServiceState.DOWN,
                detail = lrclibStatus?.let { "Reachable (HTTP $it)" }
                    ?: "Unreachable — lyrics will fail until it is back",
            ),
        )

        val source = remoteConfig.currentSource()
        val update = remoteConfig.currentUpdate()
        checks.add(
            ServiceCheck(
                name = "Remote client config",
                state = when (source) {
                    ClientConfigSource.BUNDLED -> ServiceState.UNKNOWN
                    else -> ServiceState.UP
                },
                detail = when (source) {
                    ClientConfigSource.BUNDLED ->
                        "Bundled config in use (remote host not set up yet)"
                    ClientConfigSource.REMOTE ->
                        "Remote config active" +
                            (update?.let { " — update ${it.versionName} available" }.orEmpty())
                    ClientConfigSource.CACHED ->
                        "Cached remote config in use (last fetch failed)"
                },
            ),
        )

        val history = resolutionHistory()
        val timeFormat = SimpleDateFormat("dd MMM HH:mm", Locale.US)
        for (client in remoteConfig.currentClients()) {
            val lastWin = history.asReversed()
                .firstOrNull { it.winnerClient == client.name }
            checks.add(
                ServiceCheck(
                    name = "Resolve via ${client.name}",
                    state = if (lastWin != null) ServiceState.UP else ServiceState.UNKNOWN,
                    detail = lastWin?.let {
                        val format = it.winnerFormat
                        val whenText = timeFormat.format(Date(it.recordedAtMs))
                        "Last OK $whenText (${it.winnerPass}" +
                            (format?.let { f -> ", ${f.itag}" }.orEmpty()) + ")"
                    } ?: "Never resolved a song with this client yet",
                ),
            )
        }

        return ServiceStatus(checks, summarize(checks))
    }
}
