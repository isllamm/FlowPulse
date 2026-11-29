package app.flowpulse.shared

import app.flowpulse.core.data.dataModule
import app.flowpulse.core.domain.strain.defaultStrainStrategies
import app.flowpulse.core.domain.usecase.CalculateStrainUseCase
import app.flowpulse.core.domain.usecase.CompleteRitualUseCase
import app.flowpulse.core.domain.usecase.EvaluateBoundaryUseCase
import app.flowpulse.core.domain.usecase.LogCoffeeUseCase
import app.flowpulse.core.domain.usecase.LogWaterUseCase
import app.flowpulse.core.domain.usecase.ObserveAppearanceUseCase
import app.flowpulse.core.domain.usecase.ObserveFlowStateUseCase
import app.flowpulse.core.domain.usecase.ObserveHydrationPrefsUseCase
import app.flowpulse.core.domain.usecase.ObserveStrainUseCase
import app.flowpulse.core.domain.usecase.ObserveTodayHydrationUseCase
import app.flowpulse.core.domain.usecase.ObserveWeeklyWaterUseCase
import app.flowpulse.core.domain.usecase.SendSignalUseCase
import app.flowpulse.core.domain.usecase.UndoWaterLogUseCase
import app.flowpulse.core.domain.usecase.UpdateAppearanceUseCase
import app.flowpulse.core.domain.usecase.UpdateHydrationPrefsUseCase
import app.flowpulse.core.health.healthModule
import app.flowpulse.core.platform.platformModule
import app.flowpulse.feature.connector.connectorFeatureModule
import app.flowpulse.feature.flowsession.flowFeatureModule
import app.flowpulse.feature.hydration.hydrationFeatureModule
import app.flowpulse.feature.insights.insightsFeatureModule
import app.flowpulse.feature.rituals.ritualsFeatureModule
import app.flowpulse.core.domain.port.GlanceSurface
import app.flowpulse.core.domain.port.NudgeScheduler
import app.flowpulse.core.domain.usecase.LogWaterFromGlanceUseCase
import app.flowpulse.core.domain.usecase.PlanNudgesUseCase
import app.flowpulse.core.domain.usecase.SyncNudgesUseCase
import app.flowpulse.core.domain.usecase.ObserveGlanceSnapshotUseCase
import app.flowpulse.core.domain.usecase.SyncGlanceSurfacesUseCase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.koin.core.qualifier.named
import org.koin.mp.KoinPlatform
import org.koin.core.KoinApplication
import org.koin.core.context.startKoin
import org.koin.core.module.Module
import org.koin.core.module.dsl.factoryOf
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.KoinAppDeclaration
import org.koin.dsl.module

/** Domain use cases. Domain has no DI dependency; wiring lives at the root (DIP). */
public val useCaseModule: Module = module {
    single { defaultStrainStrategies() }
    factory { CalculateStrainUseCase(get()) }
    factory { ObserveStrainUseCase(get(), get(), get()) }
    factory { app.flowpulse.core.domain.usecase.ObserveTodaySummaryUseCase(get(), get()) }
    // single + app scope: one shared flow state for screens, widgets and the Lock Screen
    single { ObserveFlowStateUseCase(getAll<app.flowpulse.core.domain.port.FlowSignalSource>().toSet(), get(AppScope)) }
    factoryOf(::ObserveGlanceSnapshotUseCase)
    factory { SyncGlanceSurfacesUseCase(get(), getAll<GlanceSurface>().toSet()) }
    factory { LogWaterFromGlanceUseCase(get(), get(), getAll<GlanceSurface>().toSet()) }
    factoryOf(::PlanNudgesUseCase)
    factoryOf(::EvaluateBoundaryUseCase)
    factoryOf(::SendSignalUseCase)
    factoryOf(::LogWaterUseCase)
    factoryOf(::LogCoffeeUseCase)
    factoryOf(::UndoWaterLogUseCase)
    factoryOf(::UpdateHydrationPrefsUseCase)
    factoryOf(::ObserveHydrationPrefsUseCase)
    factoryOf(::ObserveTodayHydrationUseCase)
    factoryOf(::ObserveWeeklyWaterUseCase)
    factoryOf(::CompleteRitualUseCase)
    factoryOf(::ObserveAppearanceUseCase)
    factoryOf(::UpdateAppearanceUseCase)
}

/** Lives as long as the process: Lock Screen sync and shared flow state. */
public val AppScope: org.koin.core.qualifier.Qualifier = named("appScope")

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
 * - Break nudges (local notifications for when the app is closed)
 * Call once after [initKoin]. Safe to call twice. Platforms without a [NudgeScheduler] skip nudges.
 */
public fun startAppSync() {
    if (appSyncStarted) return
    appSyncStarted = true
    val koin = KoinPlatform.getKoin()
    val scope = koin.get<CoroutineScope>(AppScope)
    // Resolve the graph (database, DataStore) off the main thread: keeps app start fast.
    scope.launch { koin.get<SyncGlanceSurfacesUseCase>()().collect { } }
    scope.launch {
        val scheduler = koin.getOrNull<NudgeScheduler>() ?: return@launch
        SyncNudgesUseCase(koin.get(), koin.get(), koin.get(), koin.get(), scheduler, koin.get())().collect { }
    }
}
