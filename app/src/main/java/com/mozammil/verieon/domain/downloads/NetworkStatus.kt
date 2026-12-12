package com.mozammil.verieon.domain.downloads

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Network state (Slice 2.3): downloads and the offline rule both need
 * to know whether the phone is online and whether it is on Wi-Fi.
 * Needs `ACCESS_NETWORK_STATE` (declared in the manifest).
 */
@Singleton
class NetworkStatus @Inject constructor(
    @ApplicationContext context: Context,
) {
    private val connectivityManager =
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    private fun capabilities(): NetworkCapabilities? {
        val network = connectivityManager.activeNetwork ?: return null
        return connectivityManager.getNetworkCapabilities(network)
    }

    /** Any usable internet connection. */
    fun isOnline(): Boolean =
        capabilities()?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true

    /**
     * Call [onAvailable] whenever a usable network (re)appears —
     * the download queue revives itself then instead of waiting
     * for a manual retry tap (12 Dec 2026). Singleton-lifetime
     * registration; failures are swallowed (queue still works
     * manually without it).
     */
    fun registerOnAvailable(onAvailable: () -> Unit) {
        runCatching {
            connectivityManager.registerDefaultNetworkCallback(
                object : ConnectivityManager.NetworkCallback() {
                    override fun onAvailable(network: Network) {
                        onAvailable()
                    }
                },
            )
        }
    }

    /** On Wi-Fi right now (metered or not — Wi-Fi is what the setting asks for). */
    fun isWifi(): Boolean =
        capabilities()?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
}
