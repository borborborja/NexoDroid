package org.fweardroid.receiver

import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import org.fweardroid.core.Platform
import java.io.Closeable

/**
 * Wear OS can route internet access through the paired phone over Bluetooth.
 * An incoming LAN link needs a direct Wi-Fi address. Release the request with
 * the listener and leave Android in charge of the default route and the VPN.
 */
internal fun Context.watchLan(platform: Platform, changed: () -> Unit): Closeable {
    val manager = getSystemService(ConnectivityManager::class.java)
    val request = NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
        .apply { if (platform == Platform.TV) addTransportType(NetworkCapabilities.TRANSPORT_ETHERNET) }.build()
    val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onLinkPropertiesChanged(network: Network, properties: LinkProperties) = changed()
        override fun onLost(network: Network) = changed()
    }
    runCatching {
        if (platform == Platform.WEAR) manager.requestNetwork(request, callback)
        else manager.registerNetworkCallback(request, callback)
    }
    return Closeable { runCatching { manager.unregisterNetworkCallback(callback) } }
}
