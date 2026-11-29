package app.flowpulse.core.platform

import app.flowpulse.core.domain.port.HapticsPort
import org.koin.core.module.Module
import org.koin.dsl.module
import platform.UIKit.UIImpactFeedbackGenerator
import platform.UIKit.UIImpactFeedbackStyle
import platform.UIKit.UINotificationFeedbackGenerator
import platform.UIKit.UINotificationFeedbackType

public actual fun platformFeedbackModule(): Module = module {
    single<HapticsPort> { IosHaptics() }
}

/** TODO(phase 3): CoreHaptics .ahap "water ripple" patterns. */
internal class IosHaptics : HapticsPort {
    override fun light() {
        UIImpactFeedbackGenerator(UIImpactFeedbackStyle.UIImpactFeedbackStyleSoft).impactOccurred()
    }
    override fun success() {
        UINotificationFeedbackGenerator().notificationOccurred(UINotificationFeedbackType.UINotificationFeedbackTypeSuccess)
    }
}
