package com.cosmos.unreddit.util

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities

/**
 * Whether this app's traffic currently goes through a VPN (in a work profile, the
 * profile's VPN). Reddit refuses or limits many VPN addresses, so error messages say so.
 */
fun Context.isOnVpn(): Boolean = try {
    val manager = getSystemService(ConnectivityManager::class.java)
    manager?.getNetworkCapabilities(manager.activeNetwork)
        ?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true
} catch (e: SecurityException) {
    false
}
