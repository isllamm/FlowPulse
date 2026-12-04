package app.flowpulse.core.domain.usecase

import app.flowpulse.core.domain.port.AppearanceWriter
import app.flowpulse.core.domain.port.CalendarEventsPort
import app.flowpulse.core.domain.port.HealthPermissionPort
import app.flowpulse.core.domain.port.NotificationPermissionPort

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

/**
 * Turns break nudges on or off. Turning on checks and asks for OS notification permission first.
 * Returns `true` when nudges are active after the call, `false` when turned off or denied.
 */
public class SetBreakNudgesUseCase(
    private val notifications: NotificationPermissionPort,
    private val writer: AppearanceWriter,
) {
    public suspend operator fun invoke(enabled: Boolean): Result<Boolean> {
        if (!enabled) {
            return writer.update { it.copy(breakNudges = false) }.map { false }
        }
        val granted = notifications.hasPermission() || notifications.requestPermission()
        return writer.update { it.copy(breakNudges = granted) }.map { granted }
    }
}

/**
 * Turns the Lock Screen glance on or off. Turning on checks and asks for OS notification permission first.
 * Returns `true` when glance is active after the call, `false` when turned off or denied.
 */
public class SetLockScreenGlanceUseCase(
    private val notifications: NotificationPermissionPort,
    private val writer: AppearanceWriter,
) {
    public suspend operator fun invoke(enabled: Boolean): Result<Boolean> {
        if (!enabled) {
            return writer.update { it.copy(lockScreenGlance = false) }.map { false }
        }
        val granted = notifications.hasPermission() || notifications.requestPermission()
        return writer.update { it.copy(lockScreenGlance = granted) }.map { granted }
    }
}
