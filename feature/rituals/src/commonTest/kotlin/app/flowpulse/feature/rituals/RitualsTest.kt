package app.flowpulse.feature.rituals

import app.cash.turbine.test
import app.flowpulse.core.domain.model.Boundary
import app.flowpulse.core.domain.model.RitualKind
import app.flowpulse.core.domain.model.WorkstationSignal
import app.flowpulse.core.domain.model.ml
import app.flowpulse.core.domain.usecase.CompleteRitualUseCase
import app.flowpulse.core.domain.usecase.LogWaterUseCase
import app.flowpulse.core.testing.FakeHealthGateway
import app.flowpulse.core.testing.FakeHydrationRepository
import app.flowpulse.core.testing.FakeRitualRepository
import app.flowpulse.core.testing.FakeSignalSource
import app.flowpulse.core.testing.FakeTimeSource
import app.flowpulse.core.testing.RecordingFeedback
import app.flowpulse.core.testing.SequentialIds
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test

@OptIn(ExperimentalCoroutinesApi::class)
class RitualsTest {
    private val dispatcher = StandardTestDispatcher()
    private val time = FakeTimeSource()
    private val water = FakeHydrationRepository()
    private val rituals = FakeRitualRepository()
    private val signals = FakeSignalSource()
    private val feedback = RecordingFeedback()
    private val ids = SequentialIds()
    private lateinit var store: RitualsStore

    @BeforeTest fun setUp() {
        Dispatchers.setMain(dispatcher)
        val logWater = LogWaterUseCase(water, ids, time, FakeHealthGateway())
        store = RitualsStore(CompleteRitualUseCase(rituals, logWater, signals, ids, time), feedback, feedback)
    }

    @AfterTest fun tearDown() = Dispatchers.resetMain()

    @Test fun `reducer is pure`() {
        val started = RitualsReducer.reduce(RitualsUiState(), RitualsPartial.Started(RitualKind.Gaze202020, null))
        started.player?.secondsLeft shouldBe 20
        RitualsReducer.reduce(started, RitualsPartial.Ticked).player?.secondsLeft shouldBe 19
        RitualsReducer.reduce(started, RitualsPartial.Stopped).player shouldBe null
        RitualsReducer.reduce(RitualsUiState(), RitualsPartial.Ticked) shouldBe RitualsUiState()
    }

    @Test fun `gaze and sip completes, logs 250 ml and closes the boundary`() = runTest(dispatcher) {
        store.effects.test {
            store.onIntent(RitualsIntent.Start(RitualKind.GazeAndSip, Boundary.Commit))
            advanceTimeBy(10_001)
            store.state.value.player?.secondsLeft shouldBe 15
            advanceUntilIdle()
            awaitItem() shouldBe RitualsEffect.Done(RitualKind.GazeAndSip, 250.ml)
            store.state.value.player shouldBe null
            rituals.completions.single().kind shouldBe RitualKind.GazeAndSip
            water.all.single().amount shouldBe 250.ml
            signals.sent.single().shouldBeInstanceOf<WorkstationSignal.BreakTaken>()
        }
    }

    @Test fun `end early saves nothing`() = runTest(dispatcher) {
        store.onIntent(RitualsIntent.Start(RitualKind.CarpalGlide))
        advanceTimeBy(5_000)
        store.onIntent(RitualsIntent.EndEarly)
        advanceUntilIdle()
        store.state.value.player shouldBe null
        rituals.completions shouldBe emptyList()
    }
}
