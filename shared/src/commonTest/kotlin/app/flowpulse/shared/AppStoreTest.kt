package app.flowpulse.shared

import app.cash.turbine.test
import app.flowpulse.core.domain.model.StrainPreset
import app.flowpulse.core.domain.model.VesselPreset
import app.flowpulse.core.domain.model.ml
import app.flowpulse.core.domain.usecase.ObserveAppearanceUseCase
import app.flowpulse.core.domain.usecase.ObserveHydrationPrefsUseCase
import app.flowpulse.core.domain.usecase.ObserveVesselPresetsUseCase
import app.flowpulse.core.domain.usecase.SetBreakNudgesUseCase
import app.flowpulse.core.domain.usecase.SetCalendarShieldUseCase
import app.flowpulse.core.domain.usecase.SetHealthSyncUseCase
import app.flowpulse.core.domain.usecase.SetLockScreenGlanceUseCase
import app.flowpulse.core.domain.usecase.UpdateAppearanceUseCase
import app.flowpulse.core.domain.usecase.UpdateHydrationPrefsUseCase
import app.flowpulse.core.domain.usecase.UpdateVesselPresetUseCase
import app.flowpulse.core.testing.FakeAppearance
import app.flowpulse.core.testing.FakeCalendarEvents
import app.flowpulse.core.testing.FakeHealthPermissions
import app.flowpulse.core.testing.FakeHydrationPrefs
import app.flowpulse.core.testing.FakeNotificationPermissions
import app.flowpulse.core.testing.FakeVesselPresets
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalTime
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
class AppStoreTest {
    private val appearance = FakeAppearance()
    private val hydration = FakeHydrationPrefs()
    private val calendar = FakeCalendarEvents(granted = false, grantOnRequest = false)
    private val health = FakeHealthPermissions(available = false)
    private val notifications = FakeNotificationPermissions(granted = false, grantOnRequest = false)
    private val vessels = FakeVesselPresets()
    private lateinit var store: AppStore

    @BeforeTest fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        store = AppStore(
            observe = ObserveAppearanceUseCase(appearance),
            update = UpdateAppearanceUseCase(appearance),
            updateHydration = UpdateHydrationPrefsUseCase(hydration),
            setCalendarShield = SetCalendarShieldUseCase(calendar, appearance),
            setHealthSync = SetHealthSyncUseCase(health, appearance),
            healthPermissions = health,
            setBreakNudges = SetBreakNudgesUseCase(notifications, appearance),
            setLockScreenGlance = SetLockScreenGlanceUseCase(notifications, appearance),
            observeHydrationPrefs = ObserveHydrationPrefsUseCase(hydration),
            observeVesselPresets = ObserveVesselPresetsUseCase(vessels),
            updateVesselPreset = UpdateVesselPresetUseCase(vessels),
        )
    }

    @AfterTest fun tearDown() = Dispatchers.resetMain()

    @Test fun `permission denial and unavailable health emit clear effects`() = runTest {
        store.effects.test {
            store.onIntent(AppIntent.SetCalendarShield(true))
            awaitItem() shouldBe AppEffect.CalendarPermissionDenied
            appearance.state.value.calendarShield shouldBe false

            store.onIntent(AppIntent.SetHealthSync(true))
            awaitItem() shouldBe AppEffect.HealthUnavailable
            appearance.state.value.healthSync shouldBe false

            health.available = true
            health.grantOnRequest = false
            store.onIntent(AppIntent.SetHealthSync(true))
            awaitItem() shouldBe AppEffect.HealthPermissionDenied
            appearance.state.value.healthSync shouldBe false

            // Grant both
            calendar.grantOnRequest = true
            health.grantOnRequest = true
            store.onIntent(AppIntent.SetCalendarShield(true))
            store.onIntent(AppIntent.SetHealthSync(true))
            appearance.state.value.calendarShield shouldBe true
            appearance.state.value.healthSync shouldBe true
            expectNoEvents()
        }
    }

    @Test fun `finish onboarding saves goal and marks onboarding done`() = runTest {
        store.onIntent(AppIntent.FinishOnboarding(2_500.ml))
        hydration.state.value.dailyGoal shouldBe 2_500.ml
        appearance.state.value.onboardingDone shouldBe true
    }

    @Test fun `sound on silent is off by default and can be turned on and off`() = runTest {
        appearance.state.value.soundOnSilent shouldBe false
        store.onIntent(AppIntent.SetSoundOnSilent(true))
        appearance.state.value.soundOnSilent shouldBe true
        store.onIntent(AppIntent.SetSoundOnSilent(false))
        appearance.state.value.soundOnSilent shouldBe false
    }

    @Test fun `break nudges and lock screen switches check notification permission`() = runTest {
        store.effects.test {
            store.onIntent(AppIntent.SetBreakNudges(true))
            awaitItem() shouldBe AppEffect.NotificationPermissionDenied
            appearance.state.value.breakNudges shouldBe false

            store.onIntent(AppIntent.SetLockScreenGlance(true))
            awaitItem() shouldBe AppEffect.NotificationPermissionDenied
            appearance.state.value.lockScreenGlance shouldBe false

            notifications.grantOnRequest = true
            store.onIntent(AppIntent.SetBreakNudges(true))
            store.onIntent(AppIntent.SetLockScreenGlance(true))
            appearance.state.value.breakNudges shouldBe true
            appearance.state.value.lockScreenGlance shouldBe true
            expectNoEvents()
        }
    }

    @Test fun `my day settings intents edit goal, schedule, bedtime, strain preset, toggles and vessels`() = runTest {
        store.onIntent(AppIntent.SetDailyGoal(2_750.ml))
        hydration.state.value.dailyGoal shouldBe 2_750.ml

        store.onIntent(AppIntent.ToggleWorkDay(DayOfWeek.FRIDAY))
        (DayOfWeek.FRIDAY in hydration.state.value.workDays) shouldBe true
        store.onIntent(AppIntent.ToggleWorkDay(DayOfWeek.FRIDAY))
        (DayOfWeek.FRIDAY in hydration.state.value.workDays) shouldBe false

        store.onIntent(AppIntent.SetWorkHours(LocalTime(10, 0), LocalTime(19, 0)))
        hydration.state.value.workStart shouldBe LocalTime(10, 0)
        hydration.state.value.workEnd shouldBe LocalTime(19, 0)

        store.onIntent(AppIntent.SetBedtime(LocalTime(22, 30)))
        hydration.state.value.bedtime shouldBe LocalTime(22, 30)

        store.onIntent(AppIntent.SetStrainPreset(StrainPreset.Strict))
        hydration.state.value.strainPreset shouldBe StrainPreset.Strict

        store.onIntent(AppIntent.SetBundleWithEyeBreaks(false))
        hydration.state.value.bundleWithEyeBreaks shouldBe false

        store.onIntent(AppIntent.SetEveningWindDown(false))
        hydration.state.value.eveningWindDown shouldBe false

        store.onIntent(AppIntent.SetVesselVolume(VesselPreset.ID_GLASS, 300.ml))
        vessels.state.value.first { it.id == VesselPreset.ID_GLASS }.amount shouldBe 300.ml
    }

    @Test fun `calmer nudges intents update pause, days off and quiet hours`() = runTest {
        val time = app.flowpulse.core.testing.FakeTimeSource()
        val nudgeStore = AppStore(
            observe = ObserveAppearanceUseCase(appearance),
            update = UpdateAppearanceUseCase(appearance),
            updateHydration = UpdateHydrationPrefsUseCase(hydration),
            setCalendarShield = SetCalendarShieldUseCase(calendar, appearance),
            setHealthSync = SetHealthSyncUseCase(health, appearance),
            healthPermissions = health,
            pauseNudges = app.flowpulse.core.domain.usecase.PauseNudgesUseCase(hydration, time),
            time = time,
        )

        nudgeStore.onIntent(AppIntent.PauseNudges(app.flowpulse.core.domain.model.PauseOption.TwoHours))
        hydration.state.value.isPausedAt(time.now) shouldBe true
        nudgeStore.onIntent(AppIntent.PauseNudges(null))
        hydration.state.value.pausedUntilEpochMs shouldBe null

        nudgeStore.onIntent(AppIntent.SetDaysOff(3))
        hydration.state.value.dayOffUntil shouldBe kotlinx.datetime.LocalDate(2026, 12, 3)
        nudgeStore.onIntent(AppIntent.SetDayOffUntil(null))
        hydration.state.value.dayOffUntil shouldBe null

        val lunch = app.flowpulse.core.domain.model.QuietWindow(LocalTime(13, 0), LocalTime(14, 0))
        nudgeStore.onIntent(AppIntent.SetQuietWindow(lunch))
        hydration.state.value.quietWindow shouldBe lunch
    }
}
