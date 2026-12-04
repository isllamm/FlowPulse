package app.flowpulse.core.domain

import app.cash.turbine.test
import app.flowpulse.core.domain.model.AppearancePrefs
import app.flowpulse.core.domain.model.Boundary
import app.flowpulse.core.domain.model.GlanceFlow
import app.flowpulse.core.domain.model.LogSource
import app.flowpulse.core.domain.model.PaceStatus
import app.flowpulse.core.domain.model.ReliefHistory
import app.flowpulse.core.domain.model.StrainKind
import app.flowpulse.core.domain.model.VesselPreset
import app.flowpulse.core.domain.model.WorkstationSignal
import app.flowpulse.core.domain.model.ml
import app.flowpulse.core.domain.strain.defaultStrainStrategies
import app.flowpulse.core.domain.usecase.CalculateStrainUseCase
import app.flowpulse.core.domain.usecase.LogCoffeeUseCase
import app.flowpulse.core.domain.usecase.LogWaterFromGlanceUseCase
import app.flowpulse.core.domain.usecase.LogWaterUseCase
import app.flowpulse.core.domain.usecase.ObserveFlowStateUseCase
import app.flowpulse.core.domain.usecase.ObserveGlanceSnapshotUseCase
import app.flowpulse.core.domain.usecase.ObserveStrainUseCase
import app.flowpulse.core.domain.usecase.ObserveTodayHydrationUseCase
import app.flowpulse.core.domain.usecase.PauseNudgesUseCase
import app.flowpulse.core.domain.usecase.SyncGlanceSurfacesUseCase
import app.flowpulse.core.domain.usecase.TogglePauseFromGlanceUseCase
import app.flowpulse.core.domain.usecase.UndoLastWaterFromGlanceUseCase
import app.flowpulse.core.domain.usecase.UndoWaterLogUseCase
import app.flowpulse.core.testing.FakeAppearance
import app.flowpulse.core.testing.FakeHealthGateway
import app.flowpulse.core.testing.FakeHydrationPrefs
import app.flowpulse.core.testing.FakeHydrationRepository
import app.flowpulse.core.testing.FakeRitualRepository
import app.flowpulse.core.testing.FakeSignalSource
import app.flowpulse.core.testing.FakeTimeSource
import app.flowpulse.core.testing.FakeVesselPresets
import app.flowpulse.core.testing.RecordingGlanceSurface
import app.flowpulse.core.testing.SequentialIds
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDateTime
import kotlin.test.Test
import kotlin.time.Duration.Companion.minutes

class GlanceTest {
    private fun fixture(time: FakeTimeSource = FakeTimeSource(), app: AppearancePrefs = AppearancePrefs(onboardingDone = true)) = object {
        val repo = FakeHydrationRepository()
        val rituals = FakeRitualRepository().apply {
            history.value = ReliefHistory(sessionStart = time.now - 25.minutes) // eyes 125% -> due
        }
        val prefs = FakeHydrationPrefs()
        val vessels = FakeVesselPresets()
        val signals = FakeSignalSource()
        val surface = RecordingGlanceSurface()
        val observe = ObserveGlanceSnapshotUseCase(
            ObserveTodayHydrationUseCase(repo, prefs, time),
            ObserveFlowStateUseCase(setOf(signals)),
            ObserveStrainUseCase(rituals, CalculateStrainUseCase(defaultStrainStrategies()), time),
            FakeAppearance(app),
            time,
            vesselPresets = vessels,
        )
        val health = FakeHealthGateway()
        val logWater = LogWaterUseCase(repo, SequentialIds(), time, health)
        val logCoffee = LogCoffeeUseCase(repo, SequentialIds("coffee"), time)
        val undoLast = UndoLastWaterFromGlanceUseCase(repo, UndoWaterLogUseCase(repo, health), observe, setOf(surface), time)
        val togglePause = TogglePauseFromGlanceUseCase(prefs, PauseNudgesUseCase(prefs, time), observe, setOf(surface), time)
        val time = time
    }

    @Test fun `snapshot shows water, highest strain and due kind`() = runTest {
        val f = fixture()
        f.observe().test {
            val s = awaitItem()
            s.waterMl shouldBe 0
            s.goalMl shouldBe 2_000
            s.flow shouldBe GlanceFlow.Focus
            s.strainPercent shouldBe 100
            s.dueKind shouldBe StrainKind.Eyes
            s.showOnLockScreen shouldBe true // 14:20 is inside 09:00-18:00
            s.languageTag shouldBe "ar"
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test fun `hidden outside work hours, when turned off, or before onboarding`() = runTest {
        fixture(FakeTimeSource(LocalDateTime(2026, 12, 1, 20, 0))).observe().test {
            awaitItem().showOnLockScreen shouldBe false; cancelAndIgnoreRemainingEvents()
        }
        fixture(app = AppearancePrefs(onboardingDone = true, lockScreenGlance = false)).observe().test {
            awaitItem().showOnLockScreen shouldBe false; cancelAndIgnoreRemainingEvents()
        }
        fixture(app = AppearancePrefs(onboardingDone = false)).observe().test {
            awaitItem().showOnLockScreen shouldBe false; cancelAndIgnoreRemainingEvents()
        }
        // Friday 14:00 is a day off for default Sun-Thu schedule -> hidden on Lock Screen.
        fixture(FakeTimeSource(LocalDateTime(2026, 12, 4, 14, 0))).observe().test {
            awaitItem().showOnLockScreen shouldBe false; cancelAndIgnoreRemainingEvents()
        }
    }

    @Test fun `sync publishes to every surface when the flow changes`() = runTest {
        val f = fixture()
        val other = RecordingGlanceSurface()
        SyncGlanceSurfacesUseCase(f.observe, setOf(f.surface, other))().test {
            awaitItem()
            f.signals.send(WorkstationSignal.BoundaryOpened(Boundary.Commit, f.time.now))
            awaitItem().flow shouldBe GlanceFlow.BreakOpen
            f.surface.published.map { it.flow } shouldBe listOf(GlanceFlow.Focus, GlanceFlow.BreakOpen)
            other.published.size shouldBe 2
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test fun `lock screen +250 logs and publishes a fresh snapshot`() = runTest {
        val f = fixture()
        LogWaterFromGlanceUseCase(f.logWater, f.observe, setOf(f.surface))(250.ml, LogSource.LockScreen).isSuccess shouldBe true
        f.surface.published.single().waterMl shouldBe 250
        f.repo.all.single().source shouldBe LogSource.LockScreen
    }

    @Test fun `shared flow state gives late subscribers the current state`() = runTest {
        val signals = FakeSignalSource()
        val observe = ObserveFlowStateUseCase(setOf(signals), backgroundScope)
        testScheduler.runCurrent()
        signals.send(WorkstationSignal.BoundaryOpened(Boundary.Commit, FakeTimeSource().now))
        testScheduler.runCurrent()
        observe().test { awaitItem() shouldBe app.flowpulse.core.domain.model.FlowState.BoundaryOpen(Boundary.Commit, FakeTimeSource().now) }
    }

    @Test fun `snapshot reflects custom vessel presets, day off, pace and latest water log`() = runTest {
        val f = fixture()
        f.vessels.updateVolume(VesselPreset.ID_GLASS, 330.ml)
        f.vessels.updateVolume(VesselPreset.ID_BOTTLE, 750.ml)
        f.logWater(330.ml, LogSource.Widget)
        f.time.advance(1.minutes)
        f.logCoffee(LogSource.WaterTab) // coffee does not become lastWaterLogId

        f.observe().test {
            val s = awaitItem()
            s.glassMl shouldBe 330
            s.bottleMl shouldBe 750
            s.pace shouldBe PaceStatus.Behind
            s.isDayOff shouldBe false
            s.lastWaterLogId shouldBe "id-1"
            s.lastWaterLogMl shouldBe 330
            cancelAndIgnoreRemainingEvents()
        }

        // Switch to Friday (default Arabic day off)
        val fri = fixture(FakeTimeSource(LocalDateTime(2026, 12, 4, 14, 0)))
        fri.observe().test {
            awaitItem().isDayOff shouldBe true
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test fun `undo last water and toggle pause update surfaces`() = runTest {
        val f = fixture()
        f.undoLast().getOrThrow() shouldBe false

        f.logWater(250.ml, LogSource.Widget)
        f.time.advance(1.minutes)
        f.logWater(500.ml, LogSource.Widget)

        f.undoLast().getOrThrow() shouldBe true
        f.surface.published.last().waterMl shouldBe 250
        f.surface.published.last().lastWaterLogMl shouldBe 250

        f.togglePause().getOrThrow() shouldBe true // paused for 1h
        (f.surface.published.last().pausedUntilEpochMs != null) shouldBe true

        f.togglePause().getOrThrow() shouldBe false // resumed
        f.surface.published.last().pausedUntilEpochMs shouldBe null
    }
}
