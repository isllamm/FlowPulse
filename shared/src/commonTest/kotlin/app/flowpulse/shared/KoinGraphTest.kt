package app.flowpulse.shared

import app.flowpulse.core.domain.port.FlowSignalSource
import app.flowpulse.core.domain.port.LanDiscoveryPort
import app.flowpulse.core.domain.usecase.IngestRelayPushUseCase
import app.flowpulse.core.domain.usecase.LogWaterFromGlanceUseCase
import app.flowpulse.core.domain.usecase.ObserveLanPeersUseCase
import app.flowpulse.core.domain.usecase.PairLanPeerUseCase
import app.flowpulse.core.domain.usecase.SyncGlanceSurfacesUseCase
import app.flowpulse.core.domain.usecase.TogglePauseFromGlanceUseCase
import app.flowpulse.core.domain.usecase.TrackWorkSessionUseCase
import app.flowpulse.core.domain.usecase.UndoLastWaterFromGlanceUseCase
import app.flowpulse.feature.connector.ConnectorStore
import app.flowpulse.feature.flowsession.FlowStore
import app.flowpulse.feature.hydration.HydrationStore
import app.flowpulse.feature.insights.InsightsStore
import app.flowpulse.feature.rituals.RitualsStore
import io.kotest.matchers.ints.shouldBeGreaterThanOrEqual
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.koin.dsl.koinApplication
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test

@OptIn(ExperimentalCoroutinesApi::class)
class KoinGraphTest {
    @BeforeTest fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @AfterTest fun tearDown() = Dispatchers.resetMain()

    @Test fun `every store, sync use case and connector resolves from appModules`() {
        val app = koinApplication { modules(appModules) }
        val koin = app.koin
        try {
            koin.getAll<FlowSignalSource>().size shouldBeGreaterThanOrEqual 3 // InApp + Calendar + GitRelay
            koin.get<AppStore>()
            koin.get<FlowStore>()
            koin.get<HydrationStore>()
            koin.get<RitualsStore>()
            koin.get<InsightsStore>()
            koin.get<ConnectorStore>()
            koin.get<SyncGlanceSurfacesUseCase>()
            koin.get<LogWaterFromGlanceUseCase>()
            koin.get<UndoLastWaterFromGlanceUseCase>()
            koin.get<TogglePauseFromGlanceUseCase>()
            koin.get<TrackWorkSessionUseCase>()
            koin.get<IngestRelayPushUseCase>()
            koin.get<LanDiscoveryPort>()
            koin.get<ObserveLanPeersUseCase>()
            koin.get<PairLanPeerUseCase>()
        } finally {
            koin.get<CoroutineScope>(AppScope).cancel()
            app.close()
        }
    }
}
