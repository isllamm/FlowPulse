package app.flowpulse.core.data

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import app.cash.turbine.test
import app.flowpulse.core.data.db.FlowPulseDatabase
import app.flowpulse.core.domain.model.Boundary
import app.flowpulse.core.domain.model.Debt
import app.flowpulse.core.domain.model.LogSource
import app.flowpulse.core.domain.model.RitualCompletion
import app.flowpulse.core.domain.model.RitualKind
import app.flowpulse.core.domain.model.SignalTier
import app.flowpulse.core.domain.model.ml
import app.flowpulse.core.domain.usecase.LogCoffeeUseCase
import app.flowpulse.core.domain.usecase.LogWaterUseCase
import app.flowpulse.core.testing.FakeHealthGateway
import app.flowpulse.core.testing.FakeTimeSource
import app.flowpulse.core.testing.SequentialIds
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.toLocalDateTime
import kotlin.test.Test
import kotlin.time.Duration.Companion.minutes

class HydrationRepositoryTest {
    private val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY).also { FlowPulseDatabase.Schema.create(it) }
    private val db = FlowPulseDatabase(driver)
    private val time = FakeTimeSource()
    private val repo = SqlDelightHydrationRepository(db, time, Dispatchers.Unconfined)
    private val rituals = SqlDelightRitualRepository(db, time, Dispatchers.Unconfined)
    private val ids = SequentialIds()
    private val logWater = LogWaterUseCase(repo, ids, time, FakeHealthGateway())
    private val today get() = time.now.toLocalDateTime(time.zone()).date

    @Test fun `logs round-trip and soft delete hides them`() = runTest {
        repo.observeDay(today).test {
            awaitItem() shouldBe emptyList()
            val log = logWater(250.ml, LogSource.LockScreen).getOrThrow()
            awaitItem().single() shouldBe log
            repo.softDelete(log.id)
            awaitItem() shouldBe emptyList()
        }
    }

    @Test fun `weekly totals come from the real database`() = runTest {
        logWater(250.ml, LogSource.WaterTab)
        app.flowpulse.core.domain.usecase.ObserveWeeklyWaterUseCase(repo, time)().test {
            val week = awaitItem()
            week.size shouldBe 7
            week.last().water shouldBe 250.ml
        }
    }

    @Test fun `same id twice is stored once`() = runTest {
        val log = logWater(250.ml, LogSource.LockScreen).getOrThrow()
        repo.insert(log).isSuccess shouldBe true
        db.hydrationLogQueries.selectDayWaterMl(today.toString()).executeAsOne() shouldBe 250L
    }

    @Test fun `coffee is not counted as water`() = runTest {
        logWater(500.ml, LogSource.WaterTab)
        LogCoffeeUseCase(repo, ids, time)(LogSource.WaterTab)
        db.hydrationLogQueries.selectDayWaterMl(today.toString()).executeAsOne() shouldBe 500L
    }

    @Test fun `relief history uses latest ritual and water log`() = runTest {
        logWater(250.ml, LogSource.WaterTab)
        val waterAt = time.now
        time.advance(10.minutes)
        rituals.record(RitualCompletion("r1", RitualKind.Gaze202020, Boundary.Commit, Debt.of(1f), time.now))
        rituals.observe(today).test {
            val h = awaitItem()
            h.lastWaterLog shouldBe waterAt
            h.lastEyeRelief shouldBe time.now
            h.lastWristRelief shouldBe null
        }
    }

    @Test fun `work session tracks focus seconds, boundaries, and persists session start`() = runTest {
        val sessions = SqlDelightWorkSessionRepository(db, time, Dispatchers.Unconfined)
        val earlier = time.now - 45.minutes
        sessions.ensureSession(today, earlier, SignalTier.GitRelay)
        sessions.recordProgress(today, time.now, SignalTier.GitRelay, addFocusSeconds = 1_800L, addBoundariesHit = 2)
        rituals.record(RitualCompletion("r-b1", RitualKind.GazeAndSip, Boundary.Commit, Debt.of(1f), time.now))
        rituals.record(RitualCompletion("r-m1", RitualKind.CarpalGlide, null, Debt.of(0.9f), time.now))

        rituals.observe(today).test {
            awaitItem().sessionStart shouldBe earlier
            cancelAndIgnoreRemainingEvents()
        }
        sessions.observeRange(today, today).test {
            val stats = awaitItem()
            stats.focusProtectedSeconds shouldBe 1_800L
            stats.boundariesHit shouldBe 2
            stats.ritualsCompleted shouldBe 2
            stats.boundaryRitualsCompleted shouldBe 1
            stats.boundaryBreakPercent shouldBe 50
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test fun `vessel presets read seeded rows and persist edits, and hydration logs can be edited`() = runTest {
        val vessels = SqlDelightVesselPresetRepository(db, Dispatchers.Unconfined)
        vessels.observeAll().test {
            awaitItem().map { it.amount.value } shouldBe listOf(100, 250, 500)
            vessels.updateVolume("glass", 300.ml).isSuccess shouldBe true
            awaitItem().map { it.amount.value } shouldBe listOf(100, 300, 500)
            cancelAndIgnoreRemainingEvents()
        }

        val log = logWater(250.ml, LogSource.WaterTab).getOrThrow()
        val earlier = time.now - 30.minutes
        repo.update(
            id = log.id,
            amount = 350.ml,
            beverage = app.flowpulse.core.domain.model.BeverageType.Sparkling,
            goalOffset = 0.ml,
            caffeineMg = 0,
            loggedAt = earlier,
        ).isSuccess shouldBe true
        repo.observeDay(today).test {
            val updated = awaitItem().single()
            updated.amount shouldBe 350.ml
            updated.beverage shouldBe app.flowpulse.core.domain.model.BeverageType.Sparkling
            updated.loggedAt shouldBe earlier
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test fun `nudge events persist and aggregate shown and acted counts`() = runTest {
        val nudgeRepo = SqlDelightNudgeEventRepository(db, Dispatchers.Unconfined)
        nudgeRepo.record(app.flowpulse.core.domain.model.NudgeEvent("n1", app.flowpulse.core.domain.model.NudgeKind.Eyes, app.flowpulse.core.domain.model.NudgeEventType.Shown, time.now, today))
        nudgeRepo.record(app.flowpulse.core.domain.model.NudgeEvent("n2", app.flowpulse.core.domain.model.NudgeKind.Eyes, app.flowpulse.core.domain.model.NudgeEventType.Opened, time.now, today))
        nudgeRepo.record(app.flowpulse.core.domain.model.NudgeEvent("n3", app.flowpulse.core.domain.model.NudgeKind.Water, app.flowpulse.core.domain.model.NudgeEventType.Shown, time.now, today))
        nudgeRepo.record(app.flowpulse.core.domain.model.NudgeEvent("n4", app.flowpulse.core.domain.model.NudgeKind.Water, app.flowpulse.core.domain.model.NudgeEventType.Ignored, time.now, today))

        nudgeRepo.observeDay(today).test {
            awaitItem().size shouldBe 4
            cancelAndIgnoreRemainingEvents()
        }
        nudgeRepo.observeCounts(today, today).test {
            val counts = awaitItem()
            counts.shown shouldBe 2
            counts.actedOn shouldBe 1
            cancelAndIgnoreRemainingEvents()
        }
    }
}
