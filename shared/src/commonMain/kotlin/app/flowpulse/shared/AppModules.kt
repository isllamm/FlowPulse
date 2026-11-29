package app.flowpulse.shared

import app.flowpulse.core.data.dataModule
import app.flowpulse.core.domain.flow.CalendarSignalSource
import app.flowpulse.core.domain.port.FlowSignalSource
import app.flowpulse.core.domain.port.GlanceSurface
import app.flowpulse.core.domain.port.NudgeScheduler
import app.flowpulse.core.domain.strain.defaultStrainStrategies
import app.flowpulse.core.domain.usecase.CalculateStrainUseCase
import app.flowpulse.core.domain.usecase.CompleteRitualUseCase
import app.flowpulse.core.domain.usecase.EvaluateBoundaryUseCase
import app.flowpulse.core.domain.usecase.IngestRelayPushUseCase
import app.flowpulse.core.domain.usecase.LogCoffeeUseCase
import app.flowpulse.core.domain.usecase.LogWaterFromGlanceUseCase
import app.flowpulse.core.domain.usecase.LogWaterUseCase
import app.flowpulse.core.domain.usecase.ObserveAppearanceUseCase
import app.flowpulse.core.domain.usecase.ObserveConnectorStatusUseCase
import app.flowpulse.core.domain.usecase.ObserveFlowStateUseCase
import app.flowpulse.core.domain.usecase.ObserveGlanceSnapshotUseCase
import app.flowpulse.core.domain.usecase.ObserveHydrationPrefsUseCase
import app.flowpulse.core.domain.usecase.ObserveStrainUseCase
import app.flowpulse.core.domain.usecase.ObserveTodayHydrationUseCase
import app.flowpulse.core.domain.usecase.ObserveTodaySummaryUseCase
import app.flowpulse.core.domain.usecase.ObserveWeeklyFocusUseCase
import app.flowpulse.core.domain.usecase.ObserveWeeklyWaterUseCase
import app.flowpulse.core.domain.usecase.PlanNudgesUseCase
import app.flowpulse.core.domain.usecase.SendSignalUseCase
import app.flowpulse.core.domain.usecase.SetCalendarShieldUseCase
import app.flowpulse.core.domain.usecase.SetHealthSyncUseCase
import app.flowpulse.core.domain.usecase.StartPairingUseCase
import app.flowpulse.core.domain.usecase.SyncGlanceSurfacesUseCase
import app.flowpulse.core.domain.usecase.SyncNudgesUseCase
import app.flowpulse.core.domain.usecase.TrackWorkSessionUseCase
import app.flowpulse.core.domain.usecase.UndoWaterLogUseCase
import app.flowpulse.core.domain.usecase.UnpairConnectorUseCase
import app.flowpulse.core.domain.usecase.UpdateAppearanceUseCase
import app.flowpulse.core.domain.usecase.UpdateHydrationPrefsUseCase
import app.flowpulse.core.health.healthModule
import app.flowpulse.core.platform.platformModule
import app.flowpulse.feature.connector.connectorFeatureModule
import app.flowpulse.feature.flowsession.flowFeatureModule
import app.flowpulse.feature.hydration.hydrationFeatureModule
import app.flowpulse.feature.insights.insightsFeatureModule
import app.flowpulse.feature.rituals.ritualsFeatureModule
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.koin.core.KoinApplication
import org.koin.core.context.startKoin
import org.koin.core.module.Module
import org.koin.core.module.dsl.factoryOf
import org.koin.core.module.dsl.viewModelOf
import org.koin.core.qualifier.Qualifier
import org.koin.core.qualifier.named
import org.koin.dsl.KoinAppDeclaration
import org.koin.dsl.bind
import org.koin.dsl.module
import org.koin.mp.KoinPlatform

/** Domain use cases and connectors. Domain has no DI dependency; wiring lives at the root (DIP). */
public val useCaseModule: Module = module {
    single { defaultStrainStrategies() }
    factory { CalculateStrainUseCase(get()) }
    factory { ObserveStrainUseCase(get(), get(), get()) }
    factory { ObserveTodaySummaryUseCase(get(), get()) }
    // Tier 1 connector: on-device calendar meeting shield (OCP: plugs into Set<FlowSignalSource>).
    single { CalendarSignalSource(get(), get(), get()) } bind FlowSignalSource::class
    // single + app scope: one shared flow state for screens, widgets and the Lock Screen
    single { ObserveFlowStateUseCase(getAll<FlowSignalSource>().toSet(), get(AppScope)) }
    factoryOf(::ObserveGlanceSnapshotUseCase)
    factory { SyncGlanceSurfacesUseCase(get(), getAll<GlanceSurface>().toSet()) }
    factory { LogWaterFromGlanceUseCase(get(), get(), getAll<GlanceSurface>().toSet()) }
    factoryOf(::PlanNudgesUseCase)
    factoryOf(::EvaluateBoundaryUseCase)
    factoryOf(::SendSignalUseCase)
    factoryOf(::LogWaterUseCase)
    factoryOf(::LogCoffeeUseCase)
    factory { UndoWaterLogUseCase(get(), get()) }
    factoryOf(::UpdateHydrationPrefsUseCase)
    factoryOf(::ObserveHydrationPrefsUseCase)
    factoryOf(::ObserveTodayHydrationUseCase)
    factoryOf(::ObserveWeeklyWaterUseCase)
    factoryOf(::ObserveWeeklyFocusUseCase)
    factory { TrackWorkSessionUseCase(get(), get(), get(), get()) }
    factoryOf(::CompleteRitualUseCase)
    factoryOf(::ObserveAppearanceUseCase)
    factoryOf(::UpdateAppearanceUseCase)
    factoryOf(::SetCalendarShieldUseCase)
    factoryOf(::SetHealthSyncUseCase)
    factoryOf(::ObserveConnectorStatusUseCase)
    factoryOf(::StartPairingUseCase)
    factoryOf(::UnpairConnectorUseCase)
    factoryOf(::IngestRelayPushUseCase)
}

/** Lives as long as the process: Lock Screen sync and shared flow state. */
public val AppScope: Qualifier = named("appScope")

internal val appShellModule: Module = module {
    single<CoroutineScope>(AppScope) { CoroutineScope(SupervisorJob() + Dispatchers.Default) }
    viewModelOf(::AppStore)
}

public val appModules: List<Module> = listOf(
    dataModule, platformModule, healthModule, useCaseModule, appShellModule,
    flowFeatureModule, hydrationFeatureModule, ritualsFeatureModule, insightsFeatureModule, connectorFeatureModule,
)

public fun initKoin(config: KoinAppDeclaration = {}): KoinApplication = startKoin {
    config()
    modules(appModules)
}

private var appSyncStarted = false

/**
 * Background work that follows the database while the process lives:
 * - Lock Screen surfaces (Live Activity, widgets, Android notification)
 * - Break nudges (local notifications for when the app is closed, deferred around meetings)
 * Call once after [initKoin]. Safe to call twice. Platforms without a [NudgeScheduler] skip nudges.
 */
public fun startAppSync() {
    if (appSyncStarted) return
    appSyncStarted = true
    val koin = KoinPlatform.getKoin()
    val scope = koin.get<CoroutineScope>(AppScope)
    // Resolve the graph (database, DataStore) off the main thread: keeps app start fast.
    scope.launch { koin.get<SyncGlanceSurfacesUseCase>()().collect { } }
    scope.launch { koin.get<TrackWorkSessionUseCase>()().collect { } }
    scope.launch {
        val scheduler = koin.getOrNull<NudgeScheduler>() ?: return@launch
        SyncNudgesUseCase(koin.get(), koin.get(), koin.get(), koin.get(), scheduler, koin.get(), koin.getOrNull())().collect { }
    }
}
