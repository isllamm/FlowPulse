package app.flowpulse.core.domain.model

import kotlin.time.Instant

public enum class ConnectorError { NetworkUnavailable, PairingExpired, RelayRejected }

/**
 * A FlowPulse CLI daemon discovered on the same Wi-Fi via mDNS (`_flowpulse._tcp.`),
 * carrying the laptop's TLS certificate SHA-256 pin and X25519 public key for 1-tap pairing.
 */
public data class DiscoveredLanPeer(
    val id: String,
    val hostName: String,
    val hostAddress: String,
    val port: Int,
    val certSha256: String,
    val publicKey: String,
) {
    public val baseUrl: String get() = "https://$hostAddress:$port"
}

/** Pairing and connection state for the Tier 2 laptop Git CLI connector (plan §8). */
public sealed interface ConnectorStatus {
    public data object Disconnected : ConnectorStatus

    public data class WaitingForLaptop(
        val code: String,
        val qrPayload: String,
        val relayUrl: String,
        val expiresAt: Instant,
    ) : ConnectorStatus

    public data class Paired(
        val relayUrl: String,
        val tokenPreview: String,
        val pairedAt: Instant,
        val lastSignalAt: Instant? = null,
        val isLan: Boolean = false,
        val peerName: String? = null,
    ) : ConnectorStatus

    public data class Error(val reason: ConnectorError, val relayUrl: String) : ConnectorStatus
}
