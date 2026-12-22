package com.orbit.pedometer.ui.map

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities

/** Vrai si une connexion facturée ou non est disponible pour charger des tuiles. */
fun isOnline(context: Context): Boolean {
    val manager = context.getSystemService(ConnectivityManager::class.java) ?: return false
    val network = manager.activeNetwork ?: return false
    val capabilities = manager.getNetworkCapabilities(network) ?: return false
    return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
}
