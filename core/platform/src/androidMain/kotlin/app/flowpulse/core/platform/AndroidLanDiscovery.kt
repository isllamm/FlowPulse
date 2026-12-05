package app.flowpulse.core.platform

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import app.flowpulse.core.domain.model.DiscoveredLanPeer
import app.flowpulse.core.domain.port.LanDiscoveryPort
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import java.net.Inet4Address
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executor
import kotlin.coroutines.resume

/**
 * Discovers FlowPulse laptop daemons broadcasting `_flowpulse._tcp.` over mDNS on the same Wi-Fi.
 * Uses Android's built-in [NsdManager] (no extra permission prompt required).
 */
internal class AndroidLanDiscovery(private val context: Context) : LanDiscoveryPort {

    override fun observePeers(): Flow<List<DiscoveredLanPeer>> = callbackFlow {
        val nsd = context.getSystemService(Context.NSD_SERVICE) as? NsdManager
        if (nsd == null) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }

        val wifi = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        val multicastLock = runCatching {
            wifi?.createMulticastLock("flowpulse-mdns")?.apply {
                setReferenceCounted(false)
                acquire()
            }
        }.getOrNull()

        val peersByServiceName = ConcurrentHashMap<String, DiscoveredLanPeer>()
        val activeCallbacks = ConcurrentHashMap<String, Any>()
        val resolveQueue = Channel<NsdServiceInfo>(Channel.UNLIMITED)

        fun emitSnapshot() {
            trySend(
                peersByServiceName.values
                    .distinctBy { it.id }
                    .sortedWith(compareBy({ it.hostName.lowercase() }, { it.id })),
            )
        }

        fun toPeer(info: NsdServiceInfo): DiscoveredLanPeer? {
            val txt = info.attributes
            val id = txt["id"]?.decodeToString()?.trim()?.takeIf { it.isNotEmpty() } ?: return null
            val hostName = txt["host"]?.decodeToString()?.trim()?.takeIf { it.isNotEmpty() }
                ?: info.serviceName
            val fp = txt["fp"]?.decodeToString()?.trim()?.takeIf { it.isNotEmpty() } ?: return null
            val pub = txt["pub"]?.decodeToString()?.trim()?.takeIf { it.isNotEmpty() } ?: return null
            val port = info.port.takeIf { it > 0 } ?: return null
            val address = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                info.hostAddresses.firstOrNull { it is Inet4Address && !it.isLoopbackAddress }?.hostAddress
                    ?: info.hostAddresses.firstOrNull { !it.isLoopbackAddress }?.hostAddress
            } else {
                @Suppress("DEPRECATION")
                info.host?.let { host ->
                    if (host is Inet4Address && !host.isLoopbackAddress) host.hostAddress
                    else if (!host.isLoopbackAddress) host.hostAddress
                    else null
                }
            } ?: return null
            return DiscoveredLanPeer(
                id = id,
                hostName = hostName,
                hostAddress = address,
                port = port,
                certSha256 = fp,
                publicKey = pub,
            )
        }

        val resolverJob = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            launch(Dispatchers.IO) {
                for (service in resolveQueue) {
                    val resolved = suspendCancellableCoroutine<NsdServiceInfo?> { cont ->
                        @Suppress("DEPRECATION")
                        nsd.resolveService(
                            service,
                            object : NsdManager.ResolveListener {
                                override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                                    if (cont.isActive) cont.resume(null)
                                }

                                override fun onServiceResolved(serviceInfo: NsdServiceInfo) {
                                    if (cont.isActive) cont.resume(serviceInfo)
                                }
                            },
                        )
                    }
                    val peer = resolved?.let(::toPeer)
                    if (peer != null) {
                        peersByServiceName[service.serviceName] = peer
                        emitSnapshot()
                    }
                }
            }
        } else {
            null
        }

        val discoveryListener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(regType: String) {
                emitSnapshot()
            }

            override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    val executor = Executor { r -> r.run() }
                    val cb = object : NsdManager.ServiceInfoCallback {
                        override fun onServiceInfoCallbackRegistrationFailed(errorCode: Int) = Unit

                        override fun onServiceUpdated(updated: NsdServiceInfo) {
                            val peer = toPeer(updated) ?: return
                            peersByServiceName[updated.serviceName] = peer
                            emitSnapshot()
                        }

                        override fun onServiceLost() {
                            peersByServiceName.remove(serviceInfo.serviceName)
                            emitSnapshot()
                        }

                        override fun onServiceInfoCallbackUnregistered() = Unit
                    }
                    activeCallbacks.put(serviceInfo.serviceName, cb)?.let { old ->
                        runCatching {
                            @Suppress("UNCHECKED_CAST")
                            nsd.unregisterServiceInfoCallback(old as NsdManager.ServiceInfoCallback)
                        }
                    }
                    runCatching { nsd.registerServiceInfoCallback(serviceInfo, executor, cb) }
                } else {
                    resolveQueue.trySend(serviceInfo)
                }
            }

            override fun onServiceLost(serviceInfo: NsdServiceInfo) {
                peersByServiceName.remove(serviceInfo.serviceName)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    (activeCallbacks.remove(serviceInfo.serviceName) as? NsdManager.ServiceInfoCallback)?.let { cb ->
                        runCatching { nsd.unregisterServiceInfoCallback(cb) }
                    }
                }
                emitSnapshot()
            }

            override fun onDiscoveryStopped(serviceType: String) = Unit

            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                trySend(emptyList())
            }

            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) = Unit
        }

        runCatching { nsd.discoverServices(SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, discoveryListener) }
            .onFailure { trySend(emptyList()) }

        awaitClose {
            resolveQueue.close()
            resolverJob?.cancel()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                activeCallbacks.values.forEach { cb ->
                    runCatching { nsd.unregisterServiceInfoCallback(cb as NsdManager.ServiceInfoCallback) }
                }
                activeCallbacks.clear()
            }
            runCatching { nsd.stopServiceDiscovery(discoveryListener) }
            runCatching { if (multicastLock?.isHeld == true) multicastLock.release() }
        }
    }

    private companion object {
        const val SERVICE_TYPE = "_flowpulse._tcp."
    }
}
