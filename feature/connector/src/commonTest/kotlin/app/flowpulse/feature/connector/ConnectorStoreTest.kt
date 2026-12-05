package app.flowpulse.feature.connector

import app.cash.turbine.test
import app.flowpulse.core.domain.model.Boundary
import app.flowpulse.core.domain.model.ConnectorStatus
import app.flowpulse.core.domain.model.DiscoveredLanPeer
import app.flowpulse.core.domain.model.WorkstationSignal
import app.flowpulse.core.domain.usecase.ObserveConnectorStatusUseCase
import app.flowpulse.core.domain.usecase.ObserveLanPeersUseCase
import app.flowpulse.core.domain.usecase.PairLanPeerUseCase
import app.flowpulse.core.domain.usecase.SendSignalUseCase
import app.flowpulse.core.domain.usecase.StartPairingUseCase
import app.flowpulse.core.domain.usecase.UnpairConnectorUseCase
import app.flowpulse.core.testing.FakeConnectorGateway
import app.flowpulse.core.testing.FakeLanDiscovery
import app.flowpulse.core.testing.FakeSignalSource
import app.flowpulse.core.testing.FakeTimeSource
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.time.Duration.Companion.minutes

@OptIn(ExperimentalCoroutinesApi::class)
class ConnectorStoreTest {
    private val gateway = FakeConnectorGateway()
    private val discovery = FakeLanDiscovery()
    private val signals = FakeSignalSource()
    private val time = FakeTimeSource()
    private lateinit var store: ConnectorStore

    @BeforeTest fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        store = ConnectorStore(
            observeStatus = ObserveConnectorStatusUseCase(gateway),
            startPairing = StartPairingUseCase(gateway),
            unpair = UnpairConnectorUseCase(gateway),
            send = SendSignalUseCase(signals),
            time = time,
            observeLanPeers = ObserveLanPeersUseCase(discovery),
            pairLanPeer = PairLanPeerUseCase(gateway),
        )
    }

    @AfterTest fun tearDown() = Dispatchers.resetMain()

    @Test fun `start pairing passes edited relay URL and unpair resets status`() = runTest {
        store.state.test {
            awaitItem().status shouldBe ConnectorStatus.Disconnected
            store.onIntent(ConnectorIntent.SetRelayUrl("https://relay.flowpulse.app"))
            awaitItem().relayUrl shouldBe "https://relay.flowpulse.app"

            store.onIntent(ConnectorIntent.StartPairing)
            gateway.lastStartedRelay shouldBe "https://relay.flowpulse.app"

            val waiting = ConnectorStatus.WaitingForLaptop(
                code = "7Q4K-29MX",
                qrPayload = "flowpulse://pair?relay=https%3A%2F%2Frelay.flowpulse.app&code=7Q4K-29MX&pub=abc",
                relayUrl = "https://relay.flowpulse.app",
                expiresAt = time.now + 10.minutes,
            )
            gateway.state.value = waiting
            awaitItem().status shouldBe waiting

            store.onIntent(ConnectorIntent.Unpair)
            gateway.unpairCalls shouldBe 1
            awaitItem().status shouldBe ConnectorStatus.Disconnected
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test fun `simulate commit emits boundary signal`() = runTest {
        store.onIntent(ConnectorIntent.Simulate(SimulatedEvent.Commit))
        signals.sent shouldBe listOf(WorkstationSignal.BoundaryOpened(Boundary.Commit, time.now))
    }

    @Test fun `QR encoder builds valid finder patterns for full pairing URI`() {
        val uri = "flowpulse://pair?relay=https%3A%2F%2Frelay.flowpulse.app&code=7Q4K-29MX&pub=8520f0098930a754748b7ddcb43ef75a0dbf3a0d26381af4eba4a98eaa9b4e6a"
        val matrix = QrEncoder.encode(uri)
        // Version 8 -> 8*4 + 17 = 49x49 modules
        matrix.size shouldBe 49
        // Top-left, top-right and bottom-left 7x7 finder corners must be dark
        matrix[0][0] shouldBe true
        matrix[0][6] shouldBe true
        matrix[6][0] shouldBe true
        matrix[3][3] shouldBe true
        matrix[0][matrix.lastIndex] shouldBe true
        matrix[matrix.lastIndex][0] shouldBe true
    }

    @Test fun `QR encoder returns null safely when relay URL exceeds 271 UTF-8 bytes`() {
        val exactMax = "a".repeat(QrEncoder.MAX_UTF8_BYTES)
        (QrEncoder.encodeOrNull(exactMax) != null) shouldBe true

        val tooLong = "flowpulse://pair?relay=https://very-long-domain.example.com/" + "x".repeat(260)
        QrEncoder.encodeOrNull(tooLong) shouldBe null
    }

    @Test fun `observes same Wi-Fi LAN peers and triggers 1-tap pairing`() = runTest {
        val peer = DiscoveredLanPeer(
            id = "peer-1",
            hostName = "Islam-MacBook",
            hostAddress = "192.168.1.40",
            port = 8741,
            certSha256 = "cert-pin",
            publicKey = "cli-pub",
        )
        store.state.test {
            awaitItem().lanPeers shouldBe emptyList()
            discovery.peers.value = listOf(peer)
            awaitItem().lanPeers shouldBe listOf(peer)

            store.onIntent(ConnectorIntent.PairLan(peer))
            gateway.lastPairedLanPeer shouldBe peer

            store.onIntent(ConnectorIntent.ToggleCloudRelay)
            awaitItem().showCloudRelay shouldBe true
            cancelAndIgnoreRemainingEvents()
        }
    }
}
