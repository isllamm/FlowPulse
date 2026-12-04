package app.flowpulse.shared

import androidx.compose.ui.window.ComposeUIViewController
import app.flowpulse.core.domain.model.LogSource
import app.flowpulse.core.domain.model.Milliliters
import app.flowpulse.core.domain.model.NudgeEventType
import app.flowpulse.core.domain.model.NudgeKind
import app.flowpulse.core.domain.model.PauseOption
import app.flowpulse.core.domain.port.CalendarEventsPort
import app.flowpulse.core.domain.port.GlanceSurface
import app.flowpulse.core.domain.port.NudgeEventReader
import app.flowpulse.core.domain.port.NudgeScheduler
import app.flowpulse.core.domain.port.ReliefHistoryReader
import app.flowpulse.core.domain.port.TimeSource
import app.flowpulse.core.domain.usecase.IngestRelayPushUseCase
import app.flowpulse.core.domain.usecase.LogWaterFromGlanceUseCase
import app.flowpulse.core.domain.usecase.ObserveAppearanceUseCase
import app.flowpulse.core.domain.usecase.ObserveHydrationPrefsUseCase
import app.flowpulse.core.domain.usecase.PauseNudgesUseCase
import app.flowpulse.core.domain.usecase.PlanNudgesUseCase
import app.flowpulse.core.domain.usecase.RecordNudgeEventUseCase
import app.flowpulse.core.domain.usecase.SnoozeNudgeUseCase
import app.flowpulse.core.domain.usecase.TogglePauseFromGlanceUseCase
import app.flowpulse.core.domain.usecase.UndoLastWaterFromGlanceUseCase
import app.flowpulse.core.domain.usecase.UpdateRelayPushTokenUseCase
import app.flowpulse.core.domain.usecase.summarizeNudgeHistory
import kotlinx.coroutines.flow.first
import kotlinx.datetime.atTime
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import org.koin.dsl.module
import org.koin.mp.KoinPlatform
import platform.UIKit.UIViewController

/**
 * Swift entry points (iosApp). Call [start] once from the SwiftUI App init — it also runs
 * when iOS launches the app in the background for a Live Activity / widget button.
 */
public object FlowPulseIos {
    private var started = false

    public fun start(glanceSurface: GlanceSurface, nudgeScheduler: NudgeScheduler) {
        if (started) return
        started = true
        initKoin {
            modules(module {
                single<GlanceSurface> { glanceSurface }
                single<NudgeScheduler> { nudgeScheduler }
            })
        }
        startAppSync()
    }

    /** "+250 ml" (or custom vessel ml) from the Lock Screen, Live Activity or widget. */
    @Throws(Throwable::class)
    public suspend fun logWaterFromLockScreen(milliliters: Int) {
        check(started) { "FlowPulseIos.start() must be called first" }
        KoinPlatform.getKoin().get<LogWaterFromGlanceUseCase>()(Milliliters(milliliters), LogSource.LockScreen).getOrThrow()
    }

    /** Soft-deletes today's latest water entry from a widget Undo button. */
    @Throws(Throwable::class)
    public suspend fun undoLastWaterFromGlance(): Boolean {
        check(started) { "FlowPulseIos.start() must be called first" }
        return KoinPlatform.getKoin().get<UndoLastWaterFromGlanceUseCase>()().getOrThrow()
    }

    /** Toggles 1h nudge pause vs immediate resume from a home widget. */
    @Throws(Throwable::class)
    public suspend fun togglePauseFromGlance(): Boolean {
        check(started) { "FlowPulseIos.start() must be called first" }
        return KoinPlatform.getKoin().get<TogglePauseFromGlanceUseCase>()().getOrThrow()
    }

    public fun handleDeepLink(url: String): Boolean = DeepLinks.handle(url)

    /** Decrypts an APNs relay push event (`{id, nonce, ciphertext}`) into the shared Flow state. */
    @Throws(Throwable::class)
    public suspend fun handleRelayPush(id: String, nonce: String, ciphertext: String): Boolean {
        check(started) { "FlowPulseIos.start() must be called first" }
        return KoinPlatform.getKoin().get<IngestRelayPushUseCase>()(id, nonce, ciphertext).getOrThrow()
    }

    /** Registers or refreshes the iOS APNs push token with the relay (plan §14 Phase 10). */
    @Throws(Throwable::class)
    public suspend fun updatePushToken(platform: String, token: String) {
        check(started) { "FlowPulseIos.start() must be called first" }
        KoinPlatform.getKoin().get<UpdateRelayPushTokenUseCase>()(platform, token).getOrThrow()
    }

    /** Snoozes one nudge kind by 15 min from an iOS notification action. */
    @Throws(Throwable::class)
    public suspend fun snoozeNudge(kindName: String) {
        check(started) { "FlowPulseIos.start() must be called first" }
        val kind = NudgeKind.entries.firstOrNull { it.name == kindName } ?: NudgeKind.GazeAndSip
        KoinPlatform.getKoin().get<SnoozeNudgeUseCase>()(kind).getOrThrow()
    }

    /** Pauses nudges for 1h / 2h / rest of today from an iOS notification action. */
    @Throws(Throwable::class)
    public suspend fun pauseNudges(hours: Int) {
        check(started) { "FlowPulseIos.start() must be called first" }
        val option = when {
            hours <= 0 -> null
            hours == 1 -> PauseOption.OneHour
            hours == 2 -> PauseOption.TwoHours
            else -> PauseOption.RestOfToday
        }
        KoinPlatform.getKoin().get<PauseNudgesUseCase>()(option).getOrThrow()
    }

    /** Records `Opened` or `Ignored` from iOS notification response / dismiss delegates. */
    @Throws(Throwable::class)
    public suspend fun recordNudgeEvent(kindName: String, typeName: String) {
        check(started) { "FlowPulseIos.start() must be called first" }
        val kind = NudgeKind.entries.firstOrNull { it.name == kindName } ?: return
        val type = NudgeEventType.entries.firstOrNull { it.name == typeName } ?: return
        KoinPlatform.getKoin().get<RecordNudgeEventUseCase>()(kind, type).getOrThrow()
    }

    /** Re-plans local nudges on demand (e.g. when EventKit posts EKEventStoreChanged). */
    @Throws(Throwable::class)
    public suspend fun replanNudges() {
        check(started) { "FlowPulseIos.start() must be called first" }
        val koin = KoinPlatform.getKoin()
        val scheduler = koin.getOrNull<NudgeScheduler>() ?: return
        val time = koin.get<TimeSource>()
        val now = time.clock.now()
        val zone = time.zone()
        val today = now.toLocalDateTime(zone).date
        val appearance = koin.get<ObserveAppearanceUseCase>()().first()
        val prefs = koin.get<ObserveHydrationPrefsUseCase>()().first()
        val history = koin.get<ReliefHistoryReader>().observe(today).first()
        val events = koin.getOrNull<NudgeEventReader>()?.observeDay(today)?.first().orEmpty()
        val enabled = appearance.breakNudges && appearance.onboardingDone
        val dayHours = prefs.hoursFor(today.dayOfWeek)
        val workEnd = dayHours?.let { today.atTime(it.end).toInstant(zone) }
        val calendar = koin.getOrNull<CalendarEventsPort>()
        val meetings = if (enabled && appearance.calendarShield && workEnd != null && now < workEnd && calendar?.hasPermission() == true) {
            calendar.busyMeetings(now, workEnd)
        } else {
            emptyList()
        }
        val planned = koin.get<PlanNudgesUseCase>()(
            now = now,
            history = history,
            prefs = prefs,
            zone = zone,
            enabled = enabled,
            settings = prefs.strainSettings,
            meetings = meetings,
            nudgeHistory = summarizeNudgeHistory(events, history, now),
        )
        scheduler.replaceAll(planned, appearance.language.tag)
    }
}

/** Called from SwiftUI (iosApp/ContentView.swift). */
public fun MainViewController(): UIViewController {
    check(KoinPlatform.getKoinOrNull() != null) { "Call FlowPulseIos.start() before showing the UI" }
    return ComposeUIViewController { App() }
}
