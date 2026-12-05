package app.flowpulse.core.domain.port

import app.flowpulse.core.domain.model.ConnectorStatus
import app.flowpulse.core.domain.model.DiscoveredLanPeer
import kotlinx.coroutines.flow.Flow

/** Discovers FlowPulse laptop CLI daemons on the local Wi-Fi network via mDNS/DNS-SD. */
public interface LanDiscoveryPort {
    public fun observePeers(): Flow<List<DiscoveredLanPeer>>
}

/**
 * Manages E2E-encrypted pairing and push/pull delivery with the stateless laptop relay or local LAN daemon (plan §8).
 * Implementations never throw; errors are returned in [Result] or [ConnectorStatus.Error] (LSP).
 */
public interface ConnectorGateway {
    public fun observeStatus(): Flow<ConnectorStatus>
    public suspend fun startPairing(relayUrl: String): Result<Unit>
    public suspend fun pairLanPeer(peer: DiscoveredLanPeer): Result<Unit> =
        Result.failure(UnsupportedOperationException("LAN pairing not supported"))
    public suspend fun unpair(): Result<Unit>
    /** Decrypts an E2E-encrypted event delivered by APNs / FCM push. Returns `true` if accepted. */
    public suspend fun ingestPushPayload(id: String, nonceB64: String, ciphertextB64: String): Result<Boolean>
    /** Registers or refreshes the device's APNs / FCM push token with the relay (plan §14 Phase 10). */
    public suspend fun updatePushToken(platform: String, token: String): Result<Unit> = Result.success(Unit)
}
