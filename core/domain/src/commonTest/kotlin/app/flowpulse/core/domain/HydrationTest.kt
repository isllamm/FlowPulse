package app.flowpulse.core.domain

import app.cash.turbine.test
import app.flowpulse.core.domain.model.HydrationPrefs
import app.flowpulse.core.domain.model.LogSource
import app.flowpulse.core.domain.model.PaceStatus
import app.flowpulse.core.domain.model.ml
import app.flowpulse.core.domain.usecase.LogCoffeeUseCase
import app.flowpulse.core.domain.usecase.LogWaterUseCase
import app.flowpulse.core.domain.usecase.ObserveTodayHydrationUseCase
import app.flowpulse.core.domain.usecase.ObserveWeeklyWaterUseCase
import app.flowpulse.core.domain.usecase.UndoWaterLogUseCase
import app.flowpulse.core.testing.FakeHealthGateway
import app.flowpulse.core.testing.FakeHydrationPrefs
import app.flowpulse.core.testing.FakeHydrationRepository
import app.flowpulse.core.testing.FakeTimeSource
import app.flowpulse.core.testing.SequentialIds
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.time.Duration.Companion.days

class HydrationTest {
    private val time = FakeTimeSource()             // 14:20, ~59% through a 09–18 day
    private val repo = FakeHydrationRepository()
    private val prefs = FakeHydrationPrefs(HydrationPrefs(dailyGoal = 2_000.ml))
    private val health = FakeHealthGateway()
    private val ids = SequentialIds()
    private val logWater = LogWaterUseCase(repo, ids, time, health)
    private val logCoffee = LogCoffeeUseCase(repo, ids, time)
    private val observe = ObserveTodayHydrationUseCase(repo, prefs, time)

    @Test fun `water adds up, coffee raises the goal but is not water`() = runTest {
        observe().test {
            awaitItem().water shouldBe 0.ml
            logWater(250.ml, LogSource.WaterTab)
            awaitItem().water shouldBe 250.ml
            logCoffee(LogSource.WaterTab)
            val day = awaitItem()
            day.water shouldBe 250.ml
            day.totalGoal shouldBe 2_150.ml
        }
    }

    @Test fun `undo removes the log`() = runTest {
        val log = logWater(500.ml, LogSource.WaterTab).getOrThrow()
        UndoWaterLogUseCase(repo)(log.id)
        repo.all shouldBe emptyList()
    }

    @Test fun `pace is behind early afternoon with little water`() = runTest {
        logWater(250.ml, LogSource.WaterTab)
        observe().test { awaitItem().pace shouldBe PaceStatus.Behind }
    }

    @Test fun `pace is on track with enough water`() = runTest {
        logWater(500.ml, LogSource.WaterTab); logWater(500.ml, LogSource.WaterTab); logWater(250.ml, LogSource.WaterTab)
        observe().test { awaitItem().pace shouldBe PaceStatus.OnTrack }
    }

    @Test fun `failed write returns failure and is not synced to health`() = runTest {
        repo.failWrites = true
        logWater(250.ml, LogSource.WaterTab).isFailure shouldBe true
        health.written shouldBe emptyList()
    }

    @Test fun `weekly totals cover 7 days ending today`() = runTest {
        time.advance((-2).days); logWater(1_000.ml, LogSource.WaterTab)
        time.advance(2.days); logWater(300.ml, LogSource.WaterTab)
        ObserveWeeklyWaterUseCase(repo, time)().test {
            val week = awaitItem()
            week.size shouldBe 7
            week[4].water shouldBe 1_000.ml
            week[6].water shouldBe 300.ml
        }
    }
}
