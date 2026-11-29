package app.flowpulse.core.domain

import app.cash.turbine.test
import app.flowpulse.core.domain.model.AppearancePrefs
import app.flowpulse.core.domain.model.Boundary
import app.flowpulse.core.domain.model.GlanceFlow
import app.flowpulse.core.domain.model.LogSource
import app.flowpulse.core.domain.model.ReliefHistory
import app.flowpulse.core.domain.model.StrainKind
import app.flowpulse.core.domain.model.WorkstationSignal
import app.flowpulse.core.domain.model.ml
import app.flowpulse.core.domain.strain.defaultStrainStrategies
import app.flowpulse.core.domain.usecase.CalculateStrainUseCase
import app.flowpulse.core.domain.usecase.LogWaterFromGlanceUseCase
import app.flowpulse.core.domain.usecase.LogWaterUseCase
import app.flowpulse.core.domain.usecase.ObserveFlowStateUseCase
import app.flowpulse.core.domain.usecase.ObserveGlanceSnapshotUseCase
import app.flowpulse.core.domain.usecase.ObserveStrainUseCase
import app.flowpulse.core.domain.usecase.ObserveTodayHydrationUseCase
import app.flowpulse.core.domain.usecase.SyncGlanceSurfacesUseCase
import app.flowpulse.core.testing.FakeAppearance
import app.flowpulse.core.testing.FakeHealthGateway
import app.flowpulse.core.testing.FakeHydrationPrefs
import app.flowpulse.core.testing.FakeHydrationRepository
import app.flowpulse.core.testing.FakeRitualRepository
import app.flowpulse.core.testing.FakeSignalSource
import app.flowpulse.core.testing.FakeTimeSource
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
        val signals = FakeSignalSource()
        val surface = RecordingGlanceSurface()
        val observe = ObserveGlanceSnapshotUseCase(
            ObserveTodayHydrationUseCase(repo, FakeHydrationPrefs(), time),
            ObserveFlowStateUseCase(setOf(signals)),
            ObserveStrainUseCase(rituals, CalculateStrainUseCase(defaultStrainStrategies()), time),
            FakeAppearance(app),
            time,
        )
        val logWater = LogWaterUseCase(repo, SequentialIds(), time, FakeHealthGateway())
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
}
