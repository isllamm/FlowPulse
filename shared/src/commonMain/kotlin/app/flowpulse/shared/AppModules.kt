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
    factory { ObserveFlowStateUseCase(getAll<app.flowpulse.core.domain.port.FlowSignalSource>().toSet()) }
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

internal val appShellModule: Module = module { viewModelOf(::AppStore) }

public val appModules: List<Module> = listOf(
    dataModule, platformModule, healthModule, useCaseModule, appShellModule,
    flowFeatureModule, hydrationFeatureModule, ritualsFeatureModule, insightsFeatureModule, connectorFeatureModule,
)

public fun initKoin(config: KoinAppDeclaration = {}): KoinApplication = startKoin {
    config()
    modules(appModules)
}
