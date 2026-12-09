package dev.cellguard.app.data.net

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat
import dev.cellguard.app.core.model.NetInfo
import dev.cellguard.app.core.model.Transport
import java.net.Inet4Address
import java.net.Inet6Address
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.isActive

/** Change notifications the monitor subscribes to, free of Android types. */
interface NetworkEvents {
    fun onChanged()
}

/**
 * Everything the monitor needs from Android. Kept behind an interface so the
 * subscription logic (failure, retry, recovery) can be exercised without a
 * device: a silent failure there would leave the app showing a stale network.
 */
interface NetworkBackend {
    /** True when the subscription was accepted. */
    fun register(events: NetworkEvents): Boolean

    fun unregister(events: NetworkEvents)

    fun snapshot(): NetInfo

    fun cellularInterfaces(): List<String>?
}

class NetworkMonitor internal constructor(private val backend: NetworkBackend) {

    constructor(context: Context) : this(AndroidNetworkBackend(context))

    fun snapshot(): NetInfo = runCatching { backend.snapshot() }
        .getOrElse { NetInfo(readFailed = true) }

    /**
     * Cellular interfaces currently known to Android.
     *
     * Returns null when the list could not be read: an unreadable list is not an
     * empty list, and pushing an empty list to the engine would silently remove
     * every rule. The caller must treat null as "unknown", never as "none".
     */
    fun cellularInterfaces(): List<String>? = runCatching { backend.cellularInterfaces() }
        .getOrNull()

    /**
     * Network changes, with explicit subscription failures.
     *
     * A refused registration is reported as [NetInfo.subscriptionFailed] instead
     * of being swallowed: without a subscription the app would never learn that
     * the network changed, so nothing it displays can be presented as current.
     * Registration is retried until it succeeds, and a successful retry emits a
     * fresh snapshot so the caller can recover.
     */
    fun observe(): Flow<NetInfo> = flow {
        while (currentCoroutineContext().isActive) {
            var failed = false
            callbackFlow {
                val events = object : NetworkEvents {
                    override fun onChanged() {
                        trySend(snapshot())
                    }
                }
                if (!backend.register(events)) {
                    failed = true
                    close()
                    return@callbackFlow
                }
                trySend(snapshot())
                awaitClose { runCatching { backend.unregister(events) } }
            }.collect { emit(it) }
            if (!failed) return@flow
            emit(NetInfo(subscriptionFailed = true))
            delay(RETRY_DELAY_MS)
        }
    }.distinctUntilChanged()

    companion object {
        /** Short enough to recover before the user notices, long enough not to spin. */
        const val RETRY_DELAY_MS = 5_000L
    }
}

private class AndroidNetworkBackend(private val context: Context) : NetworkBackend {

    private val connectivity: ConnectivityManager? =
        context.getSystemService(ConnectivityManager::class.java)
    private val telephony: TelephonyManager? =
        context.getSystemService(TelephonyManager::class.java)

    private val callbacks = mutableMapOf<NetworkEvents, ConnectivityManager.NetworkCallback>()

    override fun register(events: NetworkEvents): Boolean {
        val cm = connectivity ?: return false
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) = events.onChanged()
            override fun onLost(network: Network) = events.onChanged()
            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) =
                events.onChanged()

            override fun onLinkPropertiesChanged(network: Network, lp: LinkProperties) =
                events.onChanged()
        }
        // TooManyRequestsException, SecurityException or a dead system service:
        // the caller must know, and retry.
        val registered = runCatching {
            cm.registerNetworkCallback(NetworkRequest.Builder().build(), callback)
        }.isSuccess
        if (!registered) return false
        callbacks[events] = callback
        return true
    }

    override fun unregister(events: NetworkEvents) {
        val cm = connectivity ?: return
        val callback = callbacks.remove(events) ?: return
        runCatching { cm.unregisterNetworkCallback(callback) }
    }

    override fun snapshot(): NetInfo {
        val cm = connectivity ?: return NetInfo()
        val network = cm.activeNetwork ?: return NetInfo()
        val caps = cm.getNetworkCapabilities(network) ?: return NetInfo()
        val props = cm.getLinkProperties(network)
        val vpnActive = runCatching {
            cm.allNetworks.any { candidate ->
                cm.getNetworkCapabilities(candidate)
                    ?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true
            }
        }.getOrDefault(false)
        val transport = when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> Transport.CELLULAR
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> Transport.WIFI
            caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> Transport.VPN
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> Transport.ETHERNET
            caps.hasTransport(NetworkCapabilities.TRANSPORT_BLUETOOTH) -> Transport.BLUETOOTH
            else -> Transport.OTHER
        }
        return NetInfo(
            transport = transport,
            cellTech = if (transport == Transport.CELLULAR) cellularTech() else null,
            interfaceName = props?.interfaceName,
            ipv4 = props?.firstAddress(Inet4Address::class.java),
            ipv6 = props?.firstAddress(Inet6Address::class.java),
            operatorName = runCatching { telephony?.networkOperatorName?.takeIf { it.isNotBlank() } }
                .getOrNull(),
            vpnActive = vpnActive,
            validated = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED),
        )
    }

    override fun cellularInterfaces(): List<String>? {
        val cm = connectivity ?: return null
        return runCatching {
            val interfaces = mutableListOf<String>()
            for (network in cm.allNetworks) {
                // A network whose capabilities cannot be read may be the cellular
                // one: the list is then only partly known, which is not "no
                // interface" and must not be pushed as such.
                val caps = cm.getNetworkCapabilities(network) ?: return null
                if (!caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) continue
                if (caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) continue
                // Same for the link properties: a cellular network without an
                // interface name is a race, not an interface-less network.
                val name = cm.getLinkProperties(network)?.interfaceName ?: return null
                if (name.isNotBlank()) interfaces += name
            }
            interfaces.distinct()
        }.getOrNull()
    }

    private fun cellularTech(): String? = runCatching {
        // getDataNetworkType needs READ_BASIC_PHONE_STATE (normal, API 33+).
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_BASIC_PHONE_STATE,
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) return null
        @Suppress("DEPRECATION")
        when (telephony?.dataNetworkType) {
            TelephonyManager.NETWORK_TYPE_NR -> "5G"
            TelephonyManager.NETWORK_TYPE_LTE -> "LTE"
            TelephonyManager.NETWORK_TYPE_HSPAP,
            TelephonyManager.NETWORK_TYPE_HSPA,
            TelephonyManager.NETWORK_TYPE_HSDPA,
            TelephonyManager.NETWORK_TYPE_HSUPA,
            TelephonyManager.NETWORK_TYPE_UMTS -> "3G"
            TelephonyManager.NETWORK_TYPE_EDGE,
            TelephonyManager.NETWORK_TYPE_GPRS,
            TelephonyManager.NETWORK_TYPE_GSM -> "2G"
            TelephonyManager.NETWORK_TYPE_CDMA,
            TelephonyManager.NETWORK_TYPE_EVDO_0,
            TelephonyManager.NETWORK_TYPE_EVDO_A -> "3G"
            else -> null
        }
    }.getOrNull()

    private fun LinkProperties.firstAddress(type: Class<*>): String? =
        linkAddresses.map { it.address }.firstOrNull { type.isInstance(it) }?.hostAddress
}
