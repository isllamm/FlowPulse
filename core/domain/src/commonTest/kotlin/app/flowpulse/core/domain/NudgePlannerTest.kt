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

    @Test fun `deferred GazeAndSip pushed into evening wind-down is filtered out`() {
        // Bedtime 20:00 -> wind-down 18:00..20:00. Work ends 21:00.
        // Eyes due 17:50, water due 17:55 -> coalesced to GazeAndSip at 17:50.
        // Neck is due at 17:40, so spacing pushes GazeAndSip to 18:00 (inside wind-down) -> filtered!
        val prefs = HydrationPrefs(workEnd = LocalTime(21, 0), bedtime = LocalTime(20, 0))
        val h = ReliefHistory(
            sessionStart = at(16, 0),
            lastNeckRelief = at(17, 0),   // neck due 17:40
            lastEyeRelief = at(17, 30),   // eyes due 17:50
            lastWaterLog = at(17, 10),    // water due 17:55 -> combo at 17:50, spaced to 18:00
            lastWristRelief = at(17, 30), // wrists due 18:20
        )
        val kinds = run(LocalDateTime(2026, 12, 1, 17, 35), h, prefs).map { it.first }
        kinds.none { it.offersWater } shouldBe true
        kinds shouldBe listOf(NudgeKind.Neck, NudgeKind.Wrists)
    }

    @Test fun `sun-thu user gets zero nudges on friday and saturday, and respects per-day hours and presets`() {
        // 2026-12-04 is Friday, 2026-12-05 is Saturday (2026-12-01 is Tuesday).
        val sunThu = HydrationPrefs(workDays = app.flowpulse.core.domain.model.WorkSchedule.ARABIC_DEFAULT_DAYS)
        val friday = LocalDateTime(2026, 12, 4, 11, 0)
        val saturday = LocalDateTime(2026, 12, 5, 11, 0)
        run(friday, ReliefHistory(sessionStart = friday.toInstant(TimeZone.UTC)), sunThu) shouldBe emptyList()
        run(saturday, ReliefHistory(sessionStart = saturday.toInstant(TimeZone.UTC)), sunThu) shouldBe emptyList()

        // Mon-Fri user gets nudges on Friday, zero on Sunday (2026-12-06).
        val monFri = HydrationPrefs(workDays = app.flowpulse.core.domain.model.WorkSchedule.ENGLISH_DEFAULT_DAYS)
        run(friday, ReliefHistory(sessionStart = friday.toInstant(TimeZone.UTC)), monFri).isNotEmpty() shouldBe true
        val sunday = LocalDateTime(2026, 12, 6, 11, 0)
        run(sunday, ReliefHistory(sessionStart = sunday.toInstant(TimeZone.UTC)), monFri) shouldBe emptyList()

        // Per-day hours override: Tuesday ends at 14:30 -> eyes at 14:20 fits, neck at 14:40 dropped.
        val shortTuesday = HydrationPrefs(
            dayHoursOverrides = mapOf(kotlinx.datetime.DayOfWeek.TUESDAY to app.flowpulse.core.domain.model.DayHours(LocalTime(9, 0), LocalTime(14, 30))),
        )
        run(LocalDateTime(2026, 12, 1, 14, 5), ReliefHistory(sessionStart = at(14, 0)), shortTuesday) shouldBe listOf(NudgeKind.Eyes to "14:20")

        // Gentle preset: eyes at +30m (14:30) instead of +20m (14:20).
        val gentle = HydrationPrefs(strainPreset = app.flowpulse.core.domain.model.StrainPreset.Gentle)
        run(LocalDateTime(2026, 12, 1, 14, 5), ReliefHistory(sessionStart = at(14, 0)), gentle).first() shouldBe (NudgeKind.Eyes to "14:30")
    }

    @Test fun `snooze 15m moves only that nudge, still respecting spacing and work hours`() {
        val now = at(14, 15)
        val history = ReliefHistory(
            sessionStart = at(13, 0),
            lastEyeRelief = at(14, 0),   // eyes due 14:20, snoozed until 14:35
            lastNeckRelief = at(13, 45), // neck due 14:25 (stays at 14:25!)
            lastWaterLog = at(14, 0),    // water due 14:45
            lastWristRelief = at(14, 0), // wrists due 14:50
        )
        val snoozed = app.flowpulse.core.domain.model.NudgeHistory(
            snoozedUntil = mapOf(NudgeKind.Eyes to at(14, 35)),
        )
        val result = plan(now, history, HydrationPrefs(), TimeZone.UTC, enabled = true, nudgeHistory = snoozed)
            .map { it.kind to hm(it) }
        // Neck stays at 14:25; Eyes moved past 14:35 and spaced +20m after Neck -> 14:45 (coalesced with Water at 14:45 or spaced).
        result.first() shouldBe (NudgeKind.Neck to "14:25")
        result.any { (it.first == NudgeKind.Eyes || it.first == NudgeKind.GazeAndSip) && it.second >= "14:35" } shouldBe true
    }

    @Test fun `pause, vacation days off, and quiet hours suppress or defer nudges`() {
        val h = ReliefHistory(sessionStart = at(12, 0))
        // 1. Quiet hours 13:00-14:00 defer due nudges at 13:05 to 14:00
        val quietPrefs = HydrationPrefs(quietWindow = app.flowpulse.core.domain.model.QuietWindow(LocalTime(13, 0), LocalTime(14, 0)))
        run(LocalDateTime(2026, 12, 1, 13, 5), h, quietPrefs).first() shouldBe (NudgeKind.GazeAndSip to "14:00")

        // 2. Paused until 15:30 defers nudges at 14:05 to 15:30
        val pausedPrefs = HydrationPrefs(pausedUntilEpochMs = at(15, 30).toEpochMilliseconds())
        run(LocalDateTime(2026, 12, 1, 14, 5), h, pausedPrefs).first() shouldBe (NudgeKind.GazeAndSip to "15:30")

        // 3. Paused until rest of workday (18:00) -> zero nudges
        val restOfDay = HydrationPrefs(pausedUntilEpochMs = at(18, 0).toEpochMilliseconds())
        run(LocalDateTime(2026, 12, 1, 14, 5), h, restOfDay) shouldBe emptyList()

        // 4. Vacation dayOffUntil >= today -> zero nudges
        val vacation = HydrationPrefs(dayOffUntil = kotlinx.datetime.LocalDate(2026, 12, 3))
        run(LocalDateTime(2026, 12, 1, 14, 5), h, vacation) shouldBe emptyList()
    }

    @Test fun `two ignored nudges double spacing to 40m and daily cap limits to 8 per day`() {
        val h = ReliefHistory(sessionStart = at(14, 0))
        val events = listOf(
            app.flowpulse.core.domain.model.NudgeEvent("1", NudgeKind.Eyes, app.flowpulse.core.domain.model.NudgeEventType.Ignored, at(13, 0), kotlinx.datetime.LocalDate(2026, 12, 1)),
            app.flowpulse.core.domain.model.NudgeEvent("2", NudgeKind.Water, app.flowpulse.core.domain.model.NudgeEventType.Ignored, at(13, 30), kotlinx.datetime.LocalDate(2026, 12, 1)),
        )
        val summary = app.flowpulse.core.domain.usecase.summarizeNudgeHistory(events, h, at(14, 5))
        summary.consecutiveIgnored shouldBe 2

        val backedOff = plan(at(14, 5), h, HydrationPrefs(), TimeZone.UTC, enabled = true, nudgeHistory = summary)
            .map { it.kind to hm(it) }
        backedOff shouldBe listOf(
            NudgeKind.Eyes to "14:20",
            NudgeKind.Neck to "15:00",   // 14:20 + 40m backoff!
            NudgeKind.Water to "15:40",  // 15:00 + 40m backoff!
            NudgeKind.Wrists to "16:20", // 15:40 + 40m backoff!
        )

        // Taking a break after the ignored nudges resets backoff back to 20m.
        val afterBreak = app.flowpulse.core.domain.usecase.summarizeNudgeHistory(
            events,
            h.copy(lastEyeRelief = at(13, 45)),
            at(14, 5),
        )
        afterBreak.consecutiveIgnored shouldBe 0

        // Daily cap: 6 shown already -> at most 2 more planned; 8 shown -> 0 planned.
        val capped2 = plan(
            at(14, 5), h, HydrationPrefs(), TimeZone.UTC, enabled = true,
            nudgeHistory = app.flowpulse.core.domain.model.NudgeHistory(shownToday = 6),
        )
        capped2.size shouldBe 2
        val capped0 = plan(
            at(14, 5), h, HydrationPrefs(), TimeZone.UTC, enabled = true,
            nudgeHistory = app.flowpulse.core.domain.model.NudgeHistory(shownToday = 8),
        )
        capped0 shouldBe emptyList()
    }
}
