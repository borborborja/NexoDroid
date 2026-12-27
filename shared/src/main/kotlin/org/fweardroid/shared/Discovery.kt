@file:Suppress("DEPRECATION")
package org.fweardroid.shared

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import org.fweardroid.core.*
import java.io.Closeable

private const val SERVICE = "_fweardroid._tcp."

fun register(context: Context, pin: String, port: Int): Closeable {
    val nsd = context.getSystemService(NsdManager::class.java)
    val registration = object : NsdManager.RegistrationListener {
        override fun onRegistrationFailed(info: NsdServiceInfo, error: Int) = Unit
        override fun onServiceRegistered(info: NsdServiceInfo) = Unit
        override fun onServiceUnregistered(info: NsdServiceInfo) = Unit
        override fun onUnregistrationFailed(info: NsdServiceInfo, error: Int) = Unit
    }
    val service = NsdServiceInfo().apply {
        serviceType = SERVICE
        serviceName = "FWD-${pin.take(16)}"
        this.port = port
    }
    runCatching { nsd.registerService(service, NsdManager.PROTOCOL_DNS_SD, registration) }
    return Closeable { runCatching { nsd.unregisterService(registration) } }
}

/** Discovery is just an address hint. The TLS peer must always match the saved certificate. */
fun discover(context: Context, type: String = SERVICE, onFound: (String, Endpoint) -> Unit): Closeable {
    val nsd = context.getSystemService(NsdManager::class.java)
    val multicast = context.applicationContext.getSystemService(WifiManager::class.java)
        ?.createMulticastLock("fwd:nsd")
    runCatching { multicast?.acquire() }
    val listener = object : NsdManager.DiscoveryListener {
        private val waiting = ArrayDeque<NsdServiceInfo>()
        private var resolving = false
        @Synchronized fun next() {
            if (resolving || waiting.isEmpty()) return
            resolving = true
            val resolver = object : NsdManager.ResolveListener {
                override fun onResolveFailed(info: NsdServiceInfo, error: Int) = finished()
                override fun onServiceResolved(info: NsdServiceInfo) {
                    runCatching {
                        val address = info.host?.hostAddress ?: return@runCatching
                        onFound(info.serviceName, Endpoint(address, info.port).checkLocal())
                    }
                    finished()
                }
            }
            runCatching { nsd.resolveService(waiting.removeFirst(), resolver) }.onFailure { finished() }
        }
        @Synchronized fun finished() {
            resolving = false
            next()
        }
        @Synchronized override fun onServiceFound(info: NsdServiceInfo) {
            if (waiting.size < 20) waiting.addLast(info)
            next()
        }
        override fun onStartDiscoveryFailed(type: String, error: Int) = Unit
        override fun onStopDiscoveryFailed(type: String, error: Int) = Unit
        override fun onDiscoveryStarted(type: String) = Unit
        override fun onDiscoveryStopped(type: String) = Unit
        override fun onServiceLost(info: NsdServiceInfo) = Unit
    }
    runCatching { nsd.discoverServices(type, NsdManager.PROTOCOL_DNS_SD, listener) }
    return Closeable {
        runCatching { nsd.stopServiceDiscovery(listener) }
        runCatching { if (multicast?.isHeld == true) multicast.release() }
    }
}
