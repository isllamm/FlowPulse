package app.flowpulse.core.health

import app.flowpulse.core.domain.port.HealthPermissionPort
import app.flowpulse.core.domain.port.HealthSyncGateway
import org.koin.core.module.Module
import org.koin.dsl.module

public actual fun platformHealthModule(): Module = module {
    single<HealthSyncGateway>(PlatformHealth) { NoOpHealthSyncGateway }
    single<HealthPermissionPort> { NoOpHealthPermissions }
}
