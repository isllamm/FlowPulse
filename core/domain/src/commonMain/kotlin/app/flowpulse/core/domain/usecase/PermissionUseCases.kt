package app.flowpulse.core.domain.usecase

import app.flowpulse.core.domain.port.AppearanceWriter
import app.flowpulse.core.domain.port.CalendarEventsPort
import app.flowpulse.core.domain.port.HealthPermissionPort

/**
 * Turns the Calendar meeting shield on or off. Asks for OS permission at the moment of use (plan §2).
 * Returns `true` when the shield is active after the call, `false` when turned off or denied.
 */
public class SetCalendarShieldUseCase(
    private val calendar: CalendarEventsPort,
    private val writer: AppearanceWriter,
) {
    public suspend operator fun invoke(enabled: Boolean): Result<Boolean> {
        if (!enabled) {
            return writer.update { it.copy(calendarShield = false) }.map { false }
        }
        val granted = calendar.hasPermission() || calendar.requestPermission()
        return writer.update { it.copy(calendarShield = granted) }.map { granted }
    }
}

/**
 * Turns Apple Health / Health Connect water sync on or off. Asks for permission at the moment of use.
 * Returns `true` when sync is active after the call, `false` when turned off, unavailable, or denied.
 */
public class SetHealthSyncUseCase(
    private val health: HealthPermissionPort,
    private val writer: AppearanceWriter,
) {
    public suspend operator fun invoke(enabled: Boolean): Result<Boolean> {
        if (!enabled) {
            return writer.update { it.copy(healthSync = false) }.map { false }
        }
        if (!health.isAvailable()) {
            return writer.update { it.copy(healthSync = false) }.map { false }
        }
        val granted = health.hasPermission() || health.requestPermission()
        return writer.update { it.copy(healthSync = granted) }.map { granted }
    }
}
