package app.flowpulse.feature.hydration

import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

public val hydrationFeatureModule: Module = module {
    viewModelOf(::HydrationStore)
}
