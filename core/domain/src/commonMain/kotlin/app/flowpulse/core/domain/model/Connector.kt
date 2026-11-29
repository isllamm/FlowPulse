package app.flowpulse.core.domain.model

import kotlin.time.Instant

public enum class ConnectorError { NetworkUnavailable, PairingExpired, RelayRejected }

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
    ) : ConnectorStatus

    public data class Error(val reason: ConnectorError, val relayUrl: String) : ConnectorStatus
}
