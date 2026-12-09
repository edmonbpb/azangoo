package com.azangoo.adhan.util

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities

/**
 * Whether the phone is on a network right now.
 *
 * Read for one purpose: a screen that would open a link must not offer it offline. Any failure -
 * a missing service, a revoked permission, a ROM that answers oddly - reads as offline, so the
 * caller shows its own offline message instead of crashing on a null.
 */
object Connectivity {

    /** False on any failure, including a missing ACCESS_NETWORK_STATE grant. */
    fun isOnline(context: Context): Boolean = runCatching {
        val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return@runCatching false
        val network = manager.activeNetwork ?: return@runCatching false
        val caps = manager.getNetworkCapabilities(network) ?: return@runCatching false
        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }.getOrDefault(false)
}
