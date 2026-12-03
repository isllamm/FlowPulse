package app.flowpulse.shared

import app.cash.turbine.test
import app.flowpulse.core.domain.model.ml
import app.flowpulse.core.domain.usecase.ObserveAppearanceUseCase
import app.flowpulse.core.domain.usecase.SetCalendarShieldUseCase
import app.flowpulse.core.domain.usecase.SetHealthSyncUseCase
import app.flowpulse.core.domain.usecase.UpdateAppearanceUseCase
import app.flowpulse.core.domain.usecase.UpdateHydrationPrefsUseCase
import app.flowpulse.core.testing.FakeAppearance
import app.flowpulse.core.testing.FakeCalendarEvents
import app.flowpulse.core.testing.FakeHealthPermissions
import app.flowpulse.core.testing.FakeHydrationPrefs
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
}
