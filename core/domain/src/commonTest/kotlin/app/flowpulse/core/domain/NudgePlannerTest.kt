package app.flowpulse.core.domain

import app.cash.turbine.test
import app.flowpulse.core.domain.model.AppearancePrefs
import app.flowpulse.core.domain.model.CalendarMeeting
import app.flowpulse.core.domain.model.HydrationPrefs
import app.flowpulse.core.domain.model.NudgeKind
import app.flowpulse.core.domain.model.PlannedNudge
import app.flowpulse.core.domain.model.ReliefHistory
import app.flowpulse.core.domain.usecase.PlanNudgesUseCase
import app.flowpulse.core.domain.usecase.SyncNudgesUseCase
import app.flowpulse.core.testing.FakeAppearance
import app.flowpulse.core.testing.FakeCalendarEvents
import app.flowpulse.core.testing.FakeHydrationPrefs
import app.flowpulse.core.testing.FakeRitualRepository
import app.flowpulse.core.testing.FakeTimeSource
import app.flowpulse.core.testing.RecordingNudgeScheduler
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.test.Test

class NudgePlannerTest {
    private val plan = PlanNudgesUseCase()
    private fun at(h: Int, m: Int) = LocalDateTime(2026, 12, 1, h, m).toInstant(TimeZone.UTC)
    private fun run(
        now: LocalDateTime,
        history: ReliefHistory,
        prefs: HydrationPrefs = HydrationPrefs(),
        enabled: Boolean = true,
        meetings: List<CalendarMeeting> = emptyList(),
    ): List<Pair<NudgeKind, String>> =
        plan(now.toInstant(TimeZone.UTC), history, prefs, TimeZone.UTC, enabled, meetings = meetings).map { it.kind to hm(it) }

    private fun hm(n: PlannedNudge): String {
        val t = kotlin.time.Instant.fromEpochMilliseconds(n.atEpochMs).toString() // 2026-12-01T14:20:00Z
        return t.substring(11, 16)
    }

    @Test fun `each strain is nudged when due, spaced 20 minutes apart`() {
        run(LocalDateTime(2026, 12, 1, 14, 5), ReliefHistory(sessionStart = at(14, 0))) shouldBe listOf(
            NudgeKind.Eyes to "14:20",   // 14:00 + 20
            NudgeKind.Neck to "14:40",   // 14:00 + 40
            NudgeKind.Water to "15:00",  // due 14:45, spaced after neck
            NudgeKind.Wrists to "15:20", // due 14:50, spaced after water
        )
    }

    @Test fun `eyes and water close together become one Gaze + Sip`() {
        val h = ReliefHistory(sessionStart = at(13, 0), lastEyeRelief = at(14, 0), lastWaterLog = at(13, 40),
            lastWristRelief = at(14, 0), lastNeckRelief = at(14, 0))
        run(LocalDateTime(2026, 12, 1, 14, 5), h).first() shouldBe (NudgeKind.GazeAndSip to "14:20")
    }

    @Test fun `no combo when bundling is off`() {
        val h = ReliefHistory(sessionStart = at(13, 0), lastEyeRelief = at(14, 0), lastWaterLog = at(13, 40),
            lastWristRelief = at(14, 0), lastNeckRelief = at(14, 0))
        run(LocalDateTime(2026, 12, 1, 14, 5), h, HydrationPrefs(bundleWithEyeBreaks = false)).map { it.first }.take(2) shouldBe
            listOf(NudgeKind.Eyes, NudgeKind.Water)
    }

    @Test fun `overdue strains are nudged shortly after planning`() {
        run(LocalDateTime(2026, 12, 1, 14, 5), ReliefHistory(sessionStart = at(12, 0))) shouldBe listOf(
            NudgeKind.GazeAndSip to "14:10", // eyes + water, both overdue
            NudgeKind.Neck to "14:30",
            NudgeKind.Wrists to "14:50",
        )
    }

    @Test fun `nothing after work hours`() {
        // eyes due 17:45 fits; water 18:10, neck 18:05, wrists 18:15 are after 18:00
        run(LocalDateTime(2026, 12, 1, 17, 30), ReliefHistory(sessionStart = at(17, 25))).map { it.first } shouldBe listOf(NudgeKind.Eyes)
        run(LocalDateTime(2026, 12, 1, 18, 30), ReliefHistory(sessionStart = at(12, 0))) shouldBe emptyList()
    }

    @Test fun `before work starts, the clock starts at work start`() {
        run(LocalDateTime(2026, 12, 1, 7, 0), ReliefHistory(sessionStart = at(6, 50))).first() shouldBe (NudgeKind.Eyes to "09:20")
    }

    @Test fun `no water nudges in the evening wind-down`() {
        val prefs = HydrationPrefs(workEnd = LocalTime(21, 0), bedtime = LocalTime(19, 0)) // wind-down 17:00-19:00
        val kinds = run(LocalDateTime(2026, 12, 1, 16, 50), ReliefHistory(sessionStart = at(16, 45)), prefs).map { it.first }
        kinds.contains(NudgeKind.Water) shouldBe false
        kinds.contains(NudgeKind.GazeAndSip) shouldBe false
        kinds.first() shouldBe NudgeKind.Eyes
    }

    @Test fun `turned off means no nudges`() {
        run(LocalDateTime(2026, 12, 1, 14, 5), ReliefHistory(sessionStart = at(12, 0)), enabled = false) shouldBe emptyList()
    }

    @Test fun `sync re-plans when you take a break and only after onboarding`() = runTest {
        val time = FakeTimeSource()
        val rituals = FakeRitualRepository().apply { history.value = ReliefHistory(sessionStart = time.now) }
        val appearance = FakeAppearance(AppearancePrefs(onboardingDone = false))
        val scheduler = RecordingNudgeScheduler()
        SyncNudgesUseCase(rituals, FakeHydrationPrefs(), appearance, PlanNudgesUseCase(), scheduler, time)().test {
            awaitItem() shouldBe emptyList()                 // not onboarded yet
            appearance.state.value = AppearancePrefs(onboardingDone = true)
            val first = awaitItem()
            first.first().kind shouldBe NudgeKind.Eyes
            rituals.history.value = rituals.history.value!!.copy(lastEyeRelief = time.now + kotlin.time.Duration.parse("10m"))
            awaitItem().first().atEpochMs shouldBe first.first().atEpochMs + 10 * 60_000
            scheduler.calls.size shouldBe 3
            scheduler.languages.last() shouldBe "ar" // Egyptian Arabic is the default
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test fun `meetings defer closed-app nudges to meeting end and coalesce due combo`() = runTest {
        // Session starts at 14:00 -> eyes due 14:20, neck 14:40, water 14:45, wrists 14:50.
        // Back-to-back meetings 14:15..14:30 and 14:30..14:50 push all of eyes/water/neck/wrists to 14:50!
        // Eyes + water both land at 14:50 -> coalesced into one GazeAndSip right when the meeting ends.
        val meetings = listOf(
            CalendarMeeting("m1", at(14, 15), at(14, 30)),
            CalendarMeeting("m2", at(14, 30), at(14, 50)),
        )
        run(LocalDateTime(2026, 12, 1, 14, 5), ReliefHistory(sessionStart = at(14, 0)), meetings = meetings) shouldBe listOf(
            NudgeKind.GazeAndSip to "14:50",
            NudgeKind.Neck to "15:10",
            NudgeKind.Wrists to "15:30",
        )

        // SyncNudgesUseCase passes calendar meetings when calendarShield is enabled
        val time = FakeTimeSource(LocalDateTime(2026, 12, 1, 14, 5))
        val rituals = FakeRitualRepository().apply { history.value = ReliefHistory(sessionStart = at(14, 0)) }
        val appearance = FakeAppearance(AppearancePrefs(onboardingDone = true, calendarShield = true))
        val calendar = FakeCalendarEvents(granted = true, meetings = meetings)
        val scheduler = RecordingNudgeScheduler()
        SyncNudgesUseCase(rituals, FakeHydrationPrefs(), appearance, PlanNudgesUseCase(), scheduler, time, calendar)().test {
            val planned = awaitItem()
            hm(planned.first()) shouldBe "14:50"
            planned.first().kind shouldBe NudgeKind.GazeAndSip
            cancelAndIgnoreRemainingEvents()
        }
    }
}
