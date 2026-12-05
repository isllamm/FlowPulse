package app.flowpulse.core.platform

import app.flowpulse.core.domain.port.CalendarEventsPort
import app.flowpulse.core.domain.port.ChimePort
import app.flowpulse.core.domain.port.HapticsPort
import app.flowpulse.core.domain.port.LanDiscoveryPort
import app.flowpulse.core.domain.port.NotificationPermissionPort
import org.koin.core.module.Module
import org.koin.dsl.module

public actual fun platformFeedbackModule(): Module = module {
    single<HapticsPort> { NoOpHaptics }
    single<ChimePort> { NoOpChime }
    single<CalendarEventsPort> { NoOpCalendarEvents }
    single<NotificationPermissionPort> { NoOpNotificationPermissions }
    single<LanDiscoveryPort> { NoOpLanDiscovery }
}
