package app.flowpulse.shared

import app.cash.turbine.test
import app.flowpulse.core.data.RelayCrypto
import app.flowpulse.core.domain.model.Boundary
import app.flowpulse.core.domain.model.CalendarMeeting
import app.flowpulse.core.domain.model.ConnectorStatus
import app.flowpulse.core.domain.model.GlanceFlow
import app.flowpulse.core.domain.model.LogSource
import app.flowpulse.core.domain.model.RitualKind
import app.flowpulse.core.domain.model.SignalTier
import app.flowpulse.core.domain.model.WorkstationSignal
import app.flowpulse.core.domain.model.ml
import app.flowpulse.core.domain.port.AppearanceReader
import app.flowpulse.core.domain.port.AppearanceWriter
import app.flowpulse.core.domain.port.CalendarEventsPort
import app.flowpulse.core.domain.port.ChimePort
import app.flowpulse.core.domain.port.GlanceSurface
import app.flowpulse.core.domain.port.HapticsPort
import app.flowpulse.core.domain.port.HealthPermissionPort
import app.flowpulse.core.domain.port.HealthSyncGateway
import app.flowpulse.core.domain.port.HydrationPrefsReader
import app.flowpulse.core.domain.port.HydrationPrefsWriter
import app.flowpulse.core.domain.port.TimeSource
import app.flowpulse.core.domain.port.WorkSessionWriter
import app.flowpulse.core.domain.usecase.IngestRelayPushUseCase
import app.flowpulse.core.domain.usecase.LogWaterFromGlanceUseCase
import app.flowpulse.core.domain.usecase.ObserveGlanceSnapshotUseCase
import app.flowpulse.core.domain.usecase.SendSignalUseCase
import app.flowpulse.core.testing.FakeAppearance
import app.flowpulse.core.testing.FakeCalendarEvents
import app.flowpulse.core.testing.FakeHealthGateway
import app.flowpulse.core.testing.FakeHealthPermissions
import app.flowpulse.core.testing.FakeHydrationPrefs
import app.flowpulse.core.testing.FakeTimeSource
import app.flowpulse.core.testing.RecordingFeedback
import app.flowpulse.core.testing.RecordingGlanceSurface
import app.flowpulse.feature.flowsession.FlowStore
import app.flowpulse.feature.flowsession.FlowUi
import app.flowpulse.feature.hydration.HydrationIntent
import app.flowpulse.feature.hydration.HydrationStore
import app.flowpulse.feature.hydration.VesselId
import app.flowpulse.feature.insights.InsightsStore
import app.flowpulse.feature.rituals.RitualsIntent
import app.flowpulse.feature.rituals.RitualsStore
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import org.koin.core.qualifier.named
import org.koin.dsl.bind
import org.koin.dsl.koinApplication
import org.koin.dsl.module
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/**
 * Full-stack integration test exercising the real Koin graph, real SQLDelight database,
 * real domain strategies/use cases, and real MVI stores through an entire engineer's workday.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class FullAppEndToEndTest {
    @BeforeTest fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @AfterTest fun tearDown() = Dispatchers.resetMain()

    @Test fun `full workday journey from onboarding through water, lock screen, calendar shield, ritual and insights`() = runTest {
        val time = FakeTimeSource(LocalDateTime(2026, 12, 1, 9, 0))
        val appearance = FakeAppearance()
        val prefs = FakeHydrationPrefs()
        val calendar = FakeCalendarEvents(granted = true)
        val healthPerms = FakeHealthPermissions(available = true, granted = true)
        val platformHealth = FakeHealthGateway()
        val feedback = RecordingFeedback()
        val glanceSurface = RecordingGlanceSurface()

        val testOverrides = module {
            single<TimeSource> { time }
            single<AppearanceReader> { appearance }
            single<AppearanceWriter> { appearance }
            single<HydrationPrefsReader> { prefs }
            single<HydrationPrefsWriter> { prefs }
            single<CalendarEventsPort> { calendar }
            single<HealthPermissionPort> { healthPerms }
            single<HealthSyncGateway>(named("platformHealth")) { platformHealth }
            single<HapticsPort> { feedback }
            single<ChimePort> { feedback }
            single { glanceSurface } bind GlanceSurface::class
        }

        val koinApp = koinApplication {
            allowOverride(true)
            modules(appModules + testOverrides)
        }
        val koin = koinApp.koin

        try {
            val appStore = koin.get<AppStore>()
            val flowStore = koin.get<FlowStore>()
            val hydrationStore = koin.get<HydrationStore>()
            val insightsStore = koin.get<InsightsStore>()
            val sessionWriter = koin.get<WorkSessionWriter>()
            val logFromGlance = koin.get<LogWaterFromGlanceUseCase>()
            val observeGlance = koin.get<ObserveGlanceSnapshotUseCase>()
            val sendSignal = koin.get<SendSignalUseCase>()

            // 1. Before onboarding: Lock Screen glance stays hidden
            observeGlance().first().showOnLockScreen shouldBe false

            // 2. Finish onboarding with 2,250 ml goal + enable Health sync & Calendar shield
            appStore.onIntent(AppIntent.FinishOnboarding(2_250.ml))
            appStore.onIntent(AppIntent.SetHealthSync(true))
            appStore.onIntent(AppIntent.SetCalendarShield(true))
            appearance.state.value.onboardingDone shouldBe true
            appearance.state.value.healthSync shouldBe true
            appearance.state.value.calendarShield shouldBe true

            // Record day session start at 09:00 so strain builds realistically
            val today = LocalDateTime(2026, 12, 1, 9, 0).date
            sessionWriter.ensureSession(today, time.now, SignalTier.GitRelay)

            // 3. Log 250 ml from Water tab + 250 ml from Lock Screen + Coffee (+150 ml goal offset)
            hydrationStore.state.test {
                var hs = awaitItem()
                while (hs.isLoading) hs = awaitItem()
                hs.goal shouldBe 2_250.ml

                hydrationStore.onIntent(HydrationIntent.TapVessel(VesselId.Glass))
                hs = awaitItem()
                hs.logged shouldBe 250.ml
                platformHealth.written.size shouldBe 1

                // Lock Screen +250 ml updates DB, GlanceSurface, and HydrationStore without UI intent
                logFromGlance(250.ml, LogSource.LockScreen).isSuccess shouldBe true
                hs = awaitItem()
                hs.logged shouldBe 500.ml
                glanceSurface.published.last().waterMl shouldBe 500
                platformHealth.written.size shouldBe 2

                // Coffee adds +150 ml to goal, never synced to water HealthKit/Health Connect
                hydrationStore.onIntent(HydrationIntent.LogCoffee)
                hs = awaitItem()
                hs.logged shouldBe 500.ml
                hs.totalGoal shouldBe 2_400.ml
                platformHealth.written.size shouldBe 2

                // Undo a +100 ml sip removes from both SQLDelight and Health
                hydrationStore.onIntent(HydrationIntent.TapVessel(VesselId.Sip))
                val withSip = awaitItem()
                withSip.logged shouldBe 600.ml
                hydrationStore.onIntent(HydrationIntent.Undo(withSip.recentLogs.first().id))
                awaitItem().logged shouldBe 500.ml
                platformHealth.written.size shouldBe 2

                cancelAndIgnoreRemainingEvents()
            }

            // 4. Advance 50 minutes (09:50): Eyes (20m) and Water (45m) are both due -> Commit opens Gaze + Sip combo
            time.advance(50.minutes)
            flowStore.state.test {
                var fs = awaitItem()
                while (fs.isLoading) fs = awaitItem()
                fs.flow shouldBe FlowUi.Focus
                fs.suggestion shouldBe null // Quiet during deep focus!

                sendSignal(WorkstationSignal.BoundaryOpened(Boundary.Commit, time.now))
                fs = awaitItem()
                fs.flow shouldBe FlowUi.BoundaryOpen(Boundary.Commit)
                fs.suggestion?.ritual shouldBe RitualKind.GazeAndSip
                fs.suggestion?.isCombo shouldBe true
                cancelAndIgnoreRemainingEvents()
            }

            // 5. Run the 25s Gaze + Sip ritual to completion (fast 1ms tick for test speed)
            val fastRituals = RitualsStore(
                complete = koin.get(),
                haptics = feedback,
                chime = feedback,
                tick = 1.seconds / 1000,
                observeStrain = koin.get(),
            )
            fastRituals.effects.test {
                fastRituals.onIntent(RitualsIntent.Start(RitualKind.GazeAndSip, Boundary.Commit))
                val done = awaitItem()
                done shouldBe app.flowpulse.feature.rituals.RitualsEffect.Done(RitualKind.GazeAndSip, 250.ml)
            }

            // Combo ritual logged +250 ml (total 750 ml) and closed the boundary back to Focus
            observeGlance().first().waterMl shouldBe 750
            observeGlance().first().flow shouldBe GlanceFlow.Focus

            // 6. Record 90 min of protected focus and verify Insights rollup
            sessionWriter.recordProgress(today, time.now, SignalTier.GitRelay, addFocusSeconds = 5_400L, addBoundariesHit = 1)
            insightsStore.state.test {
                var ins = awaitItem()
                while (ins.week.isEmpty()) ins = awaitItem()
                ins.week.last().water shouldBe 750.ml
                ins.focusMinutes shouldBe 90L
                ins.boundaryBreakPercent shouldBe 100
                cancelAndIgnoreRemainingEvents()
            }
        } finally {
            koin.get<CoroutineScope>(AppScope).cancel()
            koinApp.close()
        }
    }
}
