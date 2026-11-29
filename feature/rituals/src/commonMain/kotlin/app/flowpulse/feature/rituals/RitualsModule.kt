package app.flowpulse.feature.rituals

import org.koin.core.module.Module
import org.koin.dsl.module
import org.koin.core.module.dsl.viewModel

public val ritualsFeatureModule: Module = module {
    viewModel { RitualsStore(complete = get(), haptics = get(), chime = get(), observeStrain = get()) }
}
