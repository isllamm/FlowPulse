package app.flowpulse.core.platform

import app.flowpulse.core.domain.model.CalendarMeeting
import app.flowpulse.core.domain.model.DiscoveredLanPeer
import app.flowpulse.core.domain.port.CalendarEventsPort
import app.flowpulse.core.domain.port.ChimePort
import app.flowpulse.core.domain.port.HapticsPort
import app.flowpulse.core.domain.port.LanDiscoveryPort
import app.flowpulse.core.domain.port.NotificationPermissionPort
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import org.koin.core.module.Module
import org.koin.dsl.module
import kotlin.time.Instant

/** Platform-specific haptics, chimes, calendar access, and local network discovery. */
public expect fun platformFeedbackModule(): Module

public object NoOpChime : ChimePort {
    override fun droplet(): Unit = Unit
    override fun boundaryOpen(): Unit = Unit
    override fun ritualDone(): Unit = Unit
}

public val platformModule: Module = module {
    includes(platformFeedbackModule())
}

public object NoOpHaptics : HapticsPort {
    override fun light(): Unit = Unit
    override fun success(): Unit = Unit
}

public object NoOpCalendarEvents : CalendarEventsPort {
    override fun hasPermission(): Boolean = false
    override suspend fun requestPermission(): Boolean = false
    override suspend fun busyMeetings(from: Instant, to: Instant): List<CalendarMeeting> = emptyList()
}

public object NoOpNotificationPermissions : NotificationPermissionPort {
    override suspend fun hasPermission(): Boolean = true
    override suspend fun requestPermission(): Boolean = true
}

public object NoOpLanDiscovery : LanDiscoveryPort {
    override fun observePeers(): Flow<List<DiscoveredLanPeer>> = flowOf(emptyList())
}
