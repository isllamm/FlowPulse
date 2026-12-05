package app.flowpulse.core.platform

import app.flowpulse.core.domain.model.DiscoveredLanPeer
import app.flowpulse.core.domain.port.LanDiscoveryPort
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.ObjCSignatureOverride
import kotlinx.cinterop.UByteVar
import kotlinx.cinterop.get
import kotlinx.cinterop.pointed
import kotlinx.cinterop.ptr
import kotlinx.cinterop.reinterpret
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import platform.Foundation.NSData
import platform.Foundation.NSNetService
import platform.Foundation.NSNetServiceBrowser
import platform.Foundation.NSNetServiceBrowserDelegateProtocol
import platform.Foundation.NSNetServiceDelegateProtocol
import platform.Foundation.NSRunLoop
import platform.Foundation.NSRunLoopCommonModes
import platform.Foundation.NSString
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.create
import platform.darwin.NSObject
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue
import platform.posix.AF_INET
import platform.posix.sockaddr
import platform.posix.sockaddr_in

/**
 * Discovers FlowPulse laptop CLI daemons broadcasting `_flowpulse._tcp.` on the same Wi-Fi
 * via Apple's [NSNetServiceBrowser]. Runs browser callbacks on the main run loop.
 */
@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
internal class IosLanDiscovery : LanDiscoveryPort {

    override fun observePeers(): Flow<List<DiscoveredLanPeer>> = callbackFlow {
        val resolving = linkedMapOf<String, NSNetService>()
        val resolvedPeers = linkedMapOf<String, DiscoveredLanPeer>()
        val serviceDelegates = linkedMapOf<String, NSNetServiceDelegateProtocol>()

        fun emitSnapshot() {
            trySend(
                resolvedPeers.values
                    .distinctBy { it.id }
                    .sortedWith(compareBy({ it.hostName.lowercase() }, { it.id })),
            )
        }

        fun keyFor(service: NSNetService): String =
            "${service.name}|${service.type}|${service.domain}"

        fun decodeTxt(data: NSData?): Map<String, String> {
            val txtData = data ?: return emptyMap()
            val dict = NSNetService.dictionaryFromTXTRecordData(txtData)
            val result = mutableMapOf<String, String>()
            for ((k, v) in dict) {
                val keyStr = k as? String ?: continue
                val valData = v as? NSData ?: continue
                val str = NSString.create(data = valData, encoding = NSUTF8StringEncoding)?.toString() ?: continue
                result[keyStr] = str
            }
            return result
        }

        fun extractIpv4(service: NSNetService): String? {
            val addresses = service.addresses ?: return null
            for (item in addresses) {
                val addrData = item as? NSData ?: continue
                val bytes = addrData.bytes ?: continue
                val sa = bytes.reinterpret<sockaddr>()
                if (sa.pointed.sa_family.toInt() == AF_INET) {
                    val sin = bytes.reinterpret<sockaddr_in>()
                    val octets = sin.pointed.sin_addr.ptr.reinterpret<UByteVar>()
                    val host = "${octets[0]}.${octets[1]}.${octets[2]}.${octets[3]}"
                    if (host != "0.0.0.0" && host != "127.0.0.1") return host
                }
            }
            return null
        }

        val browser = NSNetServiceBrowser()
        val browserDelegate = object : NSObject(), NSNetServiceBrowserDelegateProtocol {
            @ObjCSignatureOverride
            override fun netServiceBrowser(
                browser: NSNetServiceBrowser,
                didFindService: NSNetService,
                moreComing: Boolean,
            ) {
                val key = keyFor(didFindService)
                val svcDelegate = object : NSObject(), NSNetServiceDelegateProtocol {
                    override fun netServiceDidResolveAddress(sender: NSNetService) {
                        val txt = decodeTxt(sender.TXTRecordData())
                        val id = txt["id"]?.trim()?.takeIf { it.isNotEmpty() } ?: return
                        val hostName = txt["host"]?.trim()?.takeIf { it.isNotEmpty() } ?: sender.name
                        val fp = txt["fp"]?.trim()?.takeIf { it.isNotEmpty() } ?: return
                        val pub = txt["pub"]?.trim()?.takeIf { it.isNotEmpty() } ?: return
                        val port = sender.port.toInt().takeIf { it > 0 } ?: return
                        val address = extractIpv4(sender) ?: return
                        resolvedPeers[key] = DiscoveredLanPeer(
                            id = id,
                            hostName = hostName,
                            hostAddress = address,
                            port = port,
                            certSha256 = fp,
                            publicKey = pub,
                        )
                        emitSnapshot()
                    }

                    override fun netService(sender: NSNetService, didNotResolve: Map<Any?, *>) = Unit
                }
                resolving[key] = didFindService
                serviceDelegates[key] = svcDelegate
                didFindService.delegate = svcDelegate
                didFindService.scheduleInRunLoop(NSRunLoop.mainRunLoop, forMode = NSRunLoopCommonModes)
                didFindService.resolveWithTimeout(5.0)
            }

            @ObjCSignatureOverride
            override fun netServiceBrowser(
                browser: NSNetServiceBrowser,
                didRemoveService: NSNetService,
                moreComing: Boolean,
            ) {
                val key = keyFor(didRemoveService)
                resolving.remove(key)?.stop()
                serviceDelegates.remove(key)
                if (resolvedPeers.remove(key) != null) emitSnapshot()
            }

            override fun netServiceBrowser(browser: NSNetServiceBrowser, didNotSearch: Map<Any?, *>) {
                trySend(emptyList())
            }
        }

        dispatch_async(dispatch_get_main_queue()) {
            browser.delegate = browserDelegate
            browser.scheduleInRunLoop(NSRunLoop.mainRunLoop, forMode = NSRunLoopCommonModes)
            browser.searchForServicesOfType(SERVICE_TYPE, inDomain = LOCAL_DOMAIN)
        }

        awaitClose {
            dispatch_async(dispatch_get_main_queue()) {
                browser.stop()
                browser.delegate = null
                resolving.values.forEach {
                    it.stop()
                    it.delegate = null
                }
                resolving.clear()
                serviceDelegates.clear()
                resolvedPeers.clear()
            }
        }
    }

    private companion object {
        const val SERVICE_TYPE = "_flowpulse._tcp."
        const val LOCAL_DOMAIN = "local."
    }
}
