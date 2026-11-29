package app.flowpulse.feature.insights

import app.cash.turbine.test
import app.flowpulse.core.domain.model.HydrationPrefs
import app.flowpulse.core.domain.model.LogSource
import app.flowpulse.core.domain.model.WeeklyFocusStats
import app.flowpulse.core.domain.model.ml
import app.flowpulse.core.domain.usecase.LogWaterUseCase
import app.flowpulse.core.domain.usecase.ObserveHydrationPrefsUseCase
import app.flowpulse.core.domain.usecase.ObserveWeeklyFocusUseCase
import app.flowpulse.core.domain.usecase.ObserveWeeklyWaterUseCase
import app.flowpulse.core.testing.FakeHealthGateway
import app.flowpulse.core.testing.FakeHydrationPrefs
import app.flowpulse.core.testing.FakeHydrationRepository
import app.flowpulse.core.testing.FakeTimeSource
import app.flowpulse.core.testing.FakeWorkSessionRepository
import app.flowpulse.core.testing.SequentialIds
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

@OptIn(ExperimentalCoroutinesApi::class)
class InsightsStoreTest {
    private val time = FakeTimeSource()
    private val repo = FakeHydrationRepository()
    private val prefs = FakeHydrationPrefs(HydrationPrefs(dailyGoal = 2_000.ml))
    private val sessions = FakeWorkSessionRepository(
        WeeklyFocusStats(
            focusProtectedSeconds = 3 * 3600L + 25 * 60L, // 205 min
            boundariesHit = 5,
            ritualsCompleted = 5,
            boundaryRitualsCompleted = 4, // 80%
        ),
    )

    @BeforeTest fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @AfterTest fun tearDown() = Dispatchers.resetMain()

    @Test fun `combines weekly water, focus minutes and boundary break percentage`() = runTest {
        LogWaterUseCase(repo, SequentialIds(), time, FakeHealthGateway())(2_000.ml, LogSource.WaterTab)
        val store = InsightsStore(
            observeWeek = ObserveWeeklyWaterUseCase(repo, time),
            observePrefs = ObserveHydrationPrefsUseCase(prefs),
            observeFocus = ObserveWeeklyFocusUseCase(sessions, time),
        )

        store.state.test {
            var s = awaitItem()
            while (s.week.isEmpty()) s = awaitItem()
            s.daysOnGoal shouldBe 1
            s.focusMinutes shouldBe 205L
            s.boundaryBreakPercent shouldBe 80
            cancelAndIgnoreRemainingEvents()
        }
    }
}
