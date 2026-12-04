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
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDateTime
import kotlin.test.Test
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.minutes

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

    @Test fun `undo removes the log and deletes from health`() = runTest {
        val log = logWater(500.ml, LogSource.WaterTab).getOrThrow()
        health.written.size shouldBe 1
        UndoWaterLogUseCase(repo, health)(log.id)
        repo.all shouldBe emptyList()
        health.deleted shouldBe listOf(log.id)
        health.written shouldBe emptyList()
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
            cancelAndIgnoreRemainingEvents()
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test fun `observeToday rolls over automatically at midnight`() = runTest {
        val late = FakeTimeSource(LocalDateTime(2026, 12, 1, 23, 59))
        val lateRepo = FakeHydrationRepository()
        val lateLog = LogWaterUseCase(lateRepo, SequentialIds(), late, FakeHealthGateway())
        lateLog(500.ml, LogSource.WaterTab)

        ObserveTodayHydrationUseCase(lateRepo, prefs, late)().test {
            val beforeMidnight = awaitItem()
            beforeMidnight.day.toString() shouldBe "2026-12-01"
            beforeMidnight.water shouldBe 500.ml

            // Cross midnight into 2026-12-02 00:01
            late.advance(2.minutes)
            advanceTimeBy(61_000)

            val afterMidnight = awaitItem()
            afterMidnight.day.toString() shouldBe "2026-12-02"
            afterMidnight.water shouldBe 0.ml
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test fun `day off never warns behind while water logging and other drinks still count`() = runTest {
        // 2026-12-04 is Friday (day off for Sun-Thu default).
        val fridayTime = FakeTimeSource(LocalDateTime(2026, 12, 4, 15, 0))
        val dayOffRepo = FakeHydrationRepository()
        val dayOffLog = LogWaterUseCase(dayOffRepo, SequentialIds(), fridayTime, FakeHealthGateway())
        ObserveTodayHydrationUseCase(dayOffRepo, prefs, fridayTime)().test {
            awaitItem().pace shouldBe PaceStatus.OnTrack // even with 0 ml at 15:00 on Friday!
            dayOffLog(500.ml, LogSource.WaterTab, beverage = app.flowpulse.core.domain.model.BeverageType.Sparkling)
            val s = awaitItem()
            s.water shouldBe 500.ml
            s.pace shouldBe PaceStatus.OnTrack
            dayOffLog(1_500.ml, LogSource.WaterTab, beverage = app.flowpulse.core.domain.model.BeverageType.Electrolyte)
            val done = awaitItem()
            done.water shouldBe 2_000.ml
            done.pace shouldBe PaceStatus.GoalReached
            cancelAndIgnoreRemainingEvents()
        }
    }
}
