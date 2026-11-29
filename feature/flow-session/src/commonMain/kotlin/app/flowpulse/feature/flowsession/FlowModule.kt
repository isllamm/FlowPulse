package app.flowpulse.feature.flowsession

import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

public val flowFeatureModule: Module = module {
    viewModelOf(::FlowStore)
}
