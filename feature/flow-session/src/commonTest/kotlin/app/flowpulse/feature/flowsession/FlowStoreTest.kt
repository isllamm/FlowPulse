package app.flowpulse.feature.flowsession

import app.cash.turbine.ReceiveTurbine
import app.cash.turbine.test
import app.flowpulse.core.domain.model.Boundary
import app.flowpulse.core.domain.model.ReliefHistory
import app.flowpulse.core.domain.model.RitualKind
import app.flowpulse.core.domain.model.WorkstationSignal
import app.flowpulse.core.domain.strain.defaultStrainStrategies
import app.flowpulse.core.domain.usecase.CalculateStrainUseCase
import app.flowpulse.core.domain.usecase.EvaluateBoundaryUseCase
import app.flowpulse.core.domain.usecase.ObserveFlowStateUseCase
import app.flowpulse.core.domain.usecase.ObserveHydrationPrefsUseCase
import app.flowpulse.core.domain.usecase.ObserveStrainUseCase
import app.flowpulse.core.domain.usecase.SendSignalUseCase
import app.flowpulse.core.testing.FakeHydrationPrefs
import app.flowpulse.core.testing.FakeRitualRepository
import app.flowpulse.core.testing.FakeSignalSource
import app.flowpulse.core.testing.FakeTimeSource
import app.flowpulse.core.testing.RecordingFeedback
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
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

@OptIn(ExperimentalCoroutinesApi::class)
class FlowStoreTest {
    private val time = FakeTimeSource()
    private val signals = FakeSignalSource()
    private val rituals = FakeRitualRepository()
    private val feedback = RecordingFeedback()
    private lateinit var store: FlowStore

    @BeforeTest fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        // 1 hour into the session, nothing relieved: eyes and water are due.
        rituals.history.value = ReliefHistory(sessionStart = time.now - 1.hours, lastWaterLog = time.now - 50.minutes)
        store = FlowStore(
            observeFlow = ObserveFlowStateUseCase(setOf(signals)),
            observeStrain = ObserveStrainUseCase(rituals, CalculateStrainUseCase(defaultStrainStrategies()), time),
            observePrefs = ObserveHydrationPrefsUseCase(FakeHydrationPrefs()),
            observeSummary = app.flowpulse.core.domain.usecase.ObserveTodaySummaryUseCase(rituals, time),
            evaluate = EvaluateBoundaryUseCase(),
            sendSignal = SendSignalUseCase(signals),
            haptics = feedback, chime = feedback, time = time,
        )
    }

    @AfterTest fun tearDown() = Dispatchers.resetMain()

    private suspend fun ReceiveTurbine<FlowUiState>.awaitLoaded(): FlowUiState {
        var s = awaitItem(); while (s.isLoading) s = awaitItem(); return s
    }

    @Test fun `focus hides suggestions even when debts are due`() = runTest {
        store.state.test {
            val s = awaitLoaded()
            s.flow shouldBe FlowUi.Focus
            s.suggestion shouldBe null
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test fun `commit opens a combo break and start opens the ritual`() = runTest {
        store.state.test {
            awaitLoaded()
            signals.send(WorkstationSignal.BoundaryOpened(Boundary.Commit, time.now))
            val s = awaitItem()
            s.flow shouldBe FlowUi.BoundaryOpen(Boundary.Commit)
            s.suggestion shouldBe SuggestionUi(RitualKind.GazeAndSip, isCombo = true)
            feedback.events shouldBe listOf("haptic.light", "chime.boundary")
            cancelAndIgnoreRemainingEvents()
        }
        store.effects.test {
            store.onIntent(FlowIntent.StartSuggestion)
            awaitItem() shouldBe FlowEffect.OpenRitual(RitualKind.GazeAndSip, Boundary.Commit)
        }
    }

    @Test fun `later returns to focus`() = runTest {
        store.state.test {
            awaitLoaded()
            signals.send(WorkstationSignal.BoundaryOpened(Boundary.BuildWait, time.now))
            awaitItem()
            store.onIntent(FlowIntent.Dismiss)
            awaitItem().flow shouldBe FlowUi.Focus
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test fun `snooze records snooze event and pause sets and clears pausedUntil`() = runTest {
        val prefs = FakeHydrationPrefs()
        val nudgeRepo = app.flowpulse.core.testing.FakeNudgeEventRepository()
        val pauseStore = FlowStore(
            observeFlow = ObserveFlowStateUseCase(setOf(signals)),
            observeStrain = ObserveStrainUseCase(rituals, CalculateStrainUseCase(defaultStrainStrategies()), time),
            observePrefs = ObserveHydrationPrefsUseCase(prefs),
            observeSummary = app.flowpulse.core.domain.usecase.ObserveTodaySummaryUseCase(rituals, time),
            evaluate = EvaluateBoundaryUseCase(),
            sendSignal = SendSignalUseCase(signals),
            haptics = feedback, chime = feedback, time = time,
            snoozeNudge = app.flowpulse.core.domain.usecase.SnoozeNudgeUseCase(nudgeRepo, app.flowpulse.core.testing.SequentialIds(), time),
            pauseNudges = app.flowpulse.core.domain.usecase.PauseNudgesUseCase(prefs, time),
        )
        pauseStore.state.test {
            awaitLoaded()
            signals.send(WorkstationSignal.BoundaryOpened(Boundary.Commit, time.now))
            awaitItem().flow shouldBe FlowUi.BoundaryOpen(Boundary.Commit)

            pauseStore.onIntent(FlowIntent.SnoozeSuggestion)
            awaitItem().flow shouldBe FlowUi.Focus
            nudgeRepo.events.value.single().type shouldBe app.flowpulse.core.domain.model.NudgeEventType.Snoozed

            pauseStore.onIntent(FlowIntent.Pause(app.flowpulse.core.domain.model.PauseOption.OneHour))
            (awaitItem().pausedUntil != null) shouldBe true

            pauseStore.onIntent(FlowIntent.Pause(null))
            awaitItem().pausedUntil shouldBe null
            cancelAndIgnoreRemainingEvents()
        }
    }
}
