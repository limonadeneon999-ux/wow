package com.orbit.pedometer.ui.map

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember

/** Vrai si une connexion facturée ou non est disponible pour charger des tuiles. */
fun isOnline(context: Context): Boolean {
    val manager = context.getSystemService(ConnectivityManager::class.java) ?: return false
    val network = manager.activeNetwork ?: return false
    val capabilities = manager.getNetworkCapabilities(network) ?: return false
    return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
}

/**
 * État réseau observé en direct : si la connexion revient pendant une marche,
 * la carte remplace le radar sans qu'il faille quitter l'écran.
 */
@Composable
fun rememberOnlineState(context: Context): State<Boolean> {
    val state = remember { mutableStateOf(isOnline(context)) }
    DisposableEffect(context) {
        val manager = context.getSystemService(ConnectivityManager::class.java)
        if (manager == null) {
            onDispose { }
        } else {
            val callback =
                object : ConnectivityManager.NetworkCallback() {
                    override fun onAvailable(network: Network) {
                        state.value = true
                    }

                    override fun onLost(network: Network) {
                        state.value = isOnline(context)
                    }

                    override fun onCapabilitiesChanged(
                        network: Network,
                        capabilities: NetworkCapabilities,
                    ) {
                        state.value =
                            capabilities
                                .hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                    }
                }
            runCatching { manager.registerDefaultNetworkCallback(callback) }
            onDispose { runCatching { manager.unregisterNetworkCallback(callback) } }
        }
    }
    return state
}
