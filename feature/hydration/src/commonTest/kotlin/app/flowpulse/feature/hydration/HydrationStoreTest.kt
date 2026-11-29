package app.flowpulse.feature.hydration

import app.cash.turbine.ReceiveTurbine
import app.cash.turbine.test
import app.cash.turbine.turbineScope
import app.flowpulse.core.domain.model.ml
import app.flowpulse.core.domain.usecase.LogCoffeeUseCase
import app.flowpulse.core.domain.usecase.LogWaterUseCase
import app.flowpulse.core.domain.usecase.ObserveTodayHydrationUseCase
import app.flowpulse.core.domain.usecase.UndoWaterLogUseCase
import app.flowpulse.core.domain.usecase.UpdateHydrationPrefsUseCase
import app.flowpulse.core.testing.FakeHealthGateway
import app.flowpulse.core.testing.FakeHydrationPrefs
import app.flowpulse.core.testing.FakeHydrationRepository
import app.flowpulse.core.testing.FakeTimeSource
import app.flowpulse.core.testing.RecordingFeedback
import app.flowpulse.core.testing.SequentialIds
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HydrationStoreTest {
    private val time = FakeTimeSource()
    private val repo = FakeHydrationRepository()
    private val prefs = FakeHydrationPrefs()
    private val feedback = RecordingFeedback()
    private val ids = SequentialIds()
    private lateinit var store: HydrationStore

    @BeforeTest fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        store = HydrationStore(
            observeToday = ObserveTodayHydrationUseCase(repo, prefs, time),
            logWater = LogWaterUseCase(repo, ids, time, FakeHealthGateway()),
            logCoffee = LogCoffeeUseCase(repo, ids, time),
            undoLog = UndoWaterLogUseCase(repo),
            updatePrefs = UpdateHydrationPrefsUseCase(prefs),
            haptics = feedback, chime = feedback, time = time,
        )
    }

    @AfterTest fun tearDown() = Dispatchers.resetMain()

    @Test fun `tap vessel updates state and sends splash + undo once`() = runTest {
        turbineScope {
            val states = store.state.testIn(backgroundScope)
            val effects = store.effects.testIn(backgroundScope)
            states.awaitLoaded().logged shouldBe 0.ml

            store.onIntent(HydrationIntent.TapVessel(VesselId.Glass))

            states.awaitItem().logged shouldBe 250.ml
            effects.awaitItem() shouldBe HydrationEffect.Splash(250.ml)
            effects.awaitItem().shouldBeInstanceOf<HydrationEffect.ShowUndo>()
            effects.expectNoEvents()
            feedback.events shouldBe listOf("haptic.light", "chime.droplet")
        }
    }

    @Test fun `coffee raises the goal, not the water`() = runTest {
        store.state.test {
            awaitLoaded()
            store.onIntent(HydrationIntent.LogCoffee)
            val s = awaitItem()
            s.logged shouldBe 0.ml
            s.totalGoal shouldBe 2_150.ml
        }
    }

    @Test fun `undo removes the log`() = runTest {
        store.state.test {
            awaitLoaded()
            store.onIntent(HydrationIntent.TapVessel(VesselId.Bottle))
            val logged = awaitItem()
            store.onIntent(HydrationIntent.Undo(logged.recentLogs.first().id))
            awaitItem().logged shouldBe 0.ml
        }
    }

    @Test fun `save error shows an error effect and no splash`() = runTest {
        repo.failWrites = true
        store.effects.test {
            store.onIntent(HydrationIntent.TapVessel(VesselId.Sip))
            awaitItem() shouldBe HydrationEffect.ShowSaveError
        }
    }

    @Test fun `toggles write preferences`() = runTest {
        store.state.test {
            awaitLoaded()
            store.onIntent(HydrationIntent.SetBundling(false))
            awaitItem().bundleWithEyeBreaks shouldBe false
        }
    }

    @Test fun `log from the lock screen appears without any intent`() = runTest {
        store.state.test {
            awaitLoaded()
            LogWaterUseCase(repo, ids, time, FakeHealthGateway())(250.ml, app.flowpulse.core.domain.model.LogSource.LockScreen)
            awaitItem().logged shouldBe 250.ml
        }
    }

    /** StateFlow may conflate the loading state away, so skip until loaded. */
    private suspend fun ReceiveTurbine<HydrationUiState>.awaitLoaded(): HydrationUiState {
        var s = awaitItem()
        while (s.isLoading) s = awaitItem()
        return s
    }
}
