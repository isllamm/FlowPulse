package app.flowpulse.core.data

import kotlin.concurrent.atomics.AtomicReference
import kotlin.concurrent.atomics.ExperimentalAtomicApi

/**
 * In-memory certificate fingerprint pins for local Wi-Fi peers (`host:port -> SHA-256 Base64URL`).
 * Allows Android `OkHttp` and iOS `Darwin` engines to trust self-signed LAN certificates strictly
 * when their DER SHA-256 matches the mDNS-advertised `fp` pin, while keeping system CA validation
 * untouched for every other HTTPS host.
 */
@OptIn(ExperimentalAtomicApi::class)
public object LanTlsPins {
    private val pins = AtomicReference<Map<String, String>>(emptyMap())

    public fun pin(host: String, port: Int, certSha256: String) {
        val key = key(host, port)
        while (true) {
            val current = pins.load()
            val updated = current + (key to certSha256)
            if (pins.compareAndSet(current, updated)) return
        }
    }

    public fun unpin(host: String, port: Int) {
        val key = key(host, port)
        while (true) {
            val current = pins.load()
            if (key !in current) return
            if (pins.compareAndSet(current, current - key)) return
        }
    }

    public fun expectedPin(host: String, port: Int): String? = pins.load()[key(host, port)]

    public fun matchesAnyPin(certSha256: String): Boolean = pins.load().containsValue(certSha256)

    public fun parseHostPort(baseUrl: String): Pair<String, Int>? {
        val withoutScheme = baseUrl.removePrefix("https://").substringBefore('/')
        val colon = withoutScheme.lastIndexOf(':')
        if (colon <= 0) return null
        val host = withoutScheme.substring(0, colon)
        val port = withoutScheme.substring(colon + 1).toIntOrNull() ?: return null
        return host to port
    }

    private fun key(host: String, port: Int): String = "$host:$port"
}
