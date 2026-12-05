package app.flowpulse.core.domain.usecase

import app.flowpulse.core.domain.model.ConnectorStatus
import app.flowpulse.core.domain.model.DiscoveredLanPeer
import app.flowpulse.core.domain.port.ConnectorGateway
import app.flowpulse.core.domain.port.LanDiscoveryPort
import kotlinx.coroutines.flow.Flow

public class ObserveConnectorStatusUseCase(private val gateway: ConnectorGateway) {
    public operator fun invoke(): Flow<ConnectorStatus> = gateway.observeStatus()
}

public class ObserveLanPeersUseCase(private val discovery: LanDiscoveryPort) {
    public operator fun invoke(): Flow<List<DiscoveredLanPeer>> = discovery.observePeers()
}

public class StartPairingUseCase(private val gateway: ConnectorGateway) {
    public suspend operator fun invoke(relayUrl: String): Result<Unit> = gateway.startPairing(relayUrl)
}

public class PairLanPeerUseCase(private val gateway: ConnectorGateway) {
    public suspend operator fun invoke(peer: DiscoveredLanPeer): Result<Unit> = gateway.pairLanPeer(peer)
}

public class UnpairConnectorUseCase(private val gateway: ConnectorGateway) {
    public suspend operator fun invoke(): Result<Unit> = gateway.unpair()
}

public class IngestRelayPushUseCase(private val gateway: ConnectorGateway) {
    public suspend operator fun invoke(id: String, nonceB64: String, ciphertextB64: String): Result<Boolean> =
        gateway.ingestPushPayload(id, nonceB64, ciphertextB64)
}

public class UpdateRelayPushTokenUseCase(private val gateway: ConnectorGateway) {
    public suspend operator fun invoke(platform: String, token: String): Result<Unit> =
        gateway.updatePushToken(platform, token)
}
