package app.flowpulse.core.data

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import app.cash.turbine.test
import app.flowpulse.core.data.db.FlowPulseDatabase
import app.flowpulse.core.domain.model.Boundary
import app.flowpulse.core.domain.model.Debt
import app.flowpulse.core.domain.model.LogSource
import app.flowpulse.core.domain.model.RitualCompletion
import app.flowpulse.core.domain.model.RitualKind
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
}
