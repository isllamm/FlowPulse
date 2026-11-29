package app.flowpulse.core.domain

import app.cash.turbine.test
import app.flowpulse.core.domain.flow.CalendarSignalSource
import app.flowpulse.core.domain.model.AppearancePrefs
import app.flowpulse.core.domain.model.Boundary
import app.flowpulse.core.domain.model.CalendarMeeting
import app.flowpulse.core.domain.model.FlowState
import app.flowpulse.core.domain.usecase.ObserveFlowStateUseCase
import app.flowpulse.core.domain.usecase.SetCalendarShieldUseCase
import app.flowpulse.core.testing.FakeAppearance
import app.flowpulse.core.testing.FakeCalendarEvents
import app.flowpulse.core.testing.FakeTimeSource
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.time.Duration.Companion.minutes

@OptIn(ExperimentalCoroutinesApi::class)
class CalendarShieldTest {
    private fun at(h: Int, m: Int) = LocalDateTime(2026, 12, 1, h, m).toInstant(TimeZone.UTC)

    @Test fun `meeting silences nudges and opens MeetingEnd boundary when finished`() = runTest {
        val time = FakeTimeSource(LocalDateTime(2026, 12, 1, 13, 59))
        val calendar = FakeCalendarEvents(
            granted = true,
            meetings = listOf(CalendarMeeting("standup", start = at(14, 0), end = at(14, 15))),
        )
        val appearance = FakeAppearance(AppearancePrefs(onboardingDone = true, calendarShield = true))
        val source = CalendarSignalSource(calendar, appearance, time)
        val observe = ObserveFlowStateUseCase(setOf(source))

        observe().test {
            awaitItem() shouldBe FlowState.Focus

            // Advance 1 minute to 14:00 -> meeting starts on the dot
            time.advance(1.minutes)
            advanceTimeBy(60_001)
            awaitItem() shouldBe FlowState.Meeting

            // Advance 15 minutes to 14:15 -> meeting ends and opens a boundary
            time.advance(15.minutes)
            advanceTimeBy(15 * 60_000L + 1)
            awaitItem() shouldBe FlowState.BoundaryOpen(Boundary.MeetingEnd, at(14, 15))
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test fun `back-to-back meetings stay shielded without false break in between`() = runTest {
        val time = FakeTimeSource(LocalDateTime(2026, 12, 1, 14, 0))
        val calendar = FakeCalendarEvents(
            granted = true,
            meetings = listOf(
                CalendarMeeting("m1", start = at(14, 0), end = at(14, 30)),
                CalendarMeeting("m2", start = at(14, 30), end = at(15, 0)),
            ),
        )
        val appearance = FakeAppearance(AppearancePrefs(onboardingDone = true, calendarShield = true))
        val observe = ObserveFlowStateUseCase(setOf(CalendarSignalSource(calendar, appearance, time)))

        observe().test {
            awaitItem() shouldBe FlowState.Focus
            awaitItem() shouldBe FlowState.Meeting

            // 14:30 handoff between m1 and m2: still in Meeting
            time.advance(30.minutes)
            advanceTimeBy(30 * 60_000L + 1)
            expectNoEvents()

            // 15:00: second meeting ends -> BoundaryOpen
            time.advance(30.minutes)
            advanceTimeBy(30 * 60_000L + 1)
            awaitItem() shouldBe FlowState.BoundaryOpen(Boundary.MeetingEnd, at(15, 0))
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test fun `turning off calendar shield mid-meeting returns to focus`() = runTest {
        val time = FakeTimeSource(LocalDateTime(2026, 12, 1, 14, 5))
        val calendar = FakeCalendarEvents(
            granted = true,
            meetings = listOf(CalendarMeeting("m1", start = at(14, 0), end = at(14, 30))),
        )
        val appearance = FakeAppearance(AppearancePrefs(onboardingDone = true, calendarShield = true))
        val observe = ObserveFlowStateUseCase(setOf(CalendarSignalSource(calendar, appearance, time)))

        observe().test {
            awaitItem() shouldBe FlowState.Focus
            awaitItem() shouldBe FlowState.Meeting

            appearance.state.value = appearance.state.value.copy(calendarShield = false)
            awaitItem() shouldBe FlowState.Focus
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test fun `enabling shield asks permission at moment of use and stays off if denied`() = runTest {
        val appearance = FakeAppearance()
        val calendar = FakeCalendarEvents(granted = false, grantOnRequest = false)
        val setShield = SetCalendarShieldUseCase(calendar, appearance)

        setShield(true).getOrThrow() shouldBe false
        calendar.requestCalls shouldBe 1
        appearance.state.value.calendarShield shouldBe false

        calendar.grantOnRequest = true
        setShield(true).getOrThrow() shouldBe true
        calendar.requestCalls shouldBe 2
        appearance.state.value.calendarShield shouldBe true
    }
}
