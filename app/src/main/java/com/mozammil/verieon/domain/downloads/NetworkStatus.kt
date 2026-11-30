package com.mozammil.verieon.domain.downloads

import android.content.Context
import android.net.ConnectivityManager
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

    /** On Wi-Fi right now (metered or not — Wi-Fi is what the setting asks for). */
    fun isWifi(): Boolean =
        capabilities()?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
}
