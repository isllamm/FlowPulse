package app.flowpulse.core.platform

import app.flowpulse.core.domain.model.CalendarMeeting
import app.flowpulse.core.domain.port.CalendarEventsPort
import app.flowpulse.core.domain.port.HapticsPort
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.koin.core.module.Module
import org.koin.dsl.module
import platform.EventKit.EKAuthorizationStatusAuthorized
import platform.EventKit.EKAuthorizationStatusFullAccess
import platform.EventKit.EKEntityType
import platform.EventKit.EKEvent
import platform.EventKit.EKEventAvailabilityFree
import platform.EventKit.EKEventStatusCanceled
import platform.EventKit.EKEventStore
import platform.EventKit.EKParticipant
import platform.EventKit.EKParticipantStatus
import platform.Foundation.NSDate
import platform.Foundation.dateWithTimeIntervalSince1970
import platform.Foundation.timeIntervalSince1970
import platform.UIKit.UIImpactFeedbackGenerator
import platform.UIKit.UIImpactFeedbackStyle
import platform.UIKit.UINotificationFeedbackGenerator
import platform.UIKit.UINotificationFeedbackType
import kotlin.coroutines.resume
import kotlin.time.Instant

public actual fun platformFeedbackModule(): Module = module {
    single<HapticsPort> { IosHaptics() }
    single<CalendarEventsPort> { IosCalendarEvents() }
}

/** TODO(phase 6): CoreHaptics .ahap "water ripple" patterns. */
internal class IosHaptics : HapticsPort {
    override fun light() {
        UIImpactFeedbackGenerator(UIImpactFeedbackStyle.UIImpactFeedbackStyleSoft).impactOccurred()
    }
    override fun success() {
        UINotificationFeedbackGenerator().notificationOccurred(UINotificationFeedbackType.UINotificationFeedbackTypeSuccess)
    }
}

internal class IosCalendarEvents : CalendarEventsPort {
    private val store = EKEventStore()

    override fun hasPermission(): Boolean {
        val status = EKEventStore.authorizationStatusForEntityType(EKEntityType.EKEntityTypeEvent)
        return status == EKAuthorizationStatusFullAccess || status == EKAuthorizationStatusAuthorized
    }

    override suspend fun requestPermission(): Boolean {
        if (hasPermission()) return true
        return suspendCancellableCoroutine { cont ->
            store.requestFullAccessToEventsWithCompletion { granted, _ ->
                if (cont.isActive) cont.resume(granted)
            }
        }
    }

    override suspend fun busyMeetings(from: Instant, to: Instant): List<CalendarMeeting> = withContext(Dispatchers.Default) {
        if (!hasPermission() || to <= from) return@withContext emptyList()
        runCatching {
            val startDate = NSDate.dateWithTimeIntervalSince1970(from.toEpochMilliseconds() / 1000.0)
            val endDate = NSDate.dateWithTimeIntervalSince1970(to.toEpochMilliseconds() / 1000.0)
            val predicate = store.predicateForEventsWithStartDate(startDate, endDate = endDate, calendars = null)
            val raw = store.eventsMatchingPredicate(predicate)
            raw.mapNotNull { item ->
                val event = item as? EKEvent ?: return@mapNotNull null
                if (event.allDay) return@mapNotNull null
                if (event.status == EKEventStatusCanceled) return@mapNotNull null
                if (event.availability == EKEventAvailabilityFree) return@mapNotNull null
                val declined = event.attendees?.any { p ->
                    val participant = p as? EKParticipant
                    participant?.currentUser == true &&
                        participant.participantStatus == EKParticipantStatus.EKParticipantStatusDeclined
                } == true
                if (declined) return@mapNotNull null

                val startMs = ((event.startDate?.timeIntervalSince1970 ?: return@mapNotNull null) * 1000.0).toLong()
                val endMs = ((event.endDate?.timeIntervalSince1970 ?: return@mapNotNull null) * 1000.0).toLong()
                if (endMs <= startMs) return@mapNotNull null

                CalendarMeeting(
                    id = "${event.eventIdentifier ?: "event"}-$startMs",
                    start = Instant.fromEpochMilliseconds(startMs),
                    end = Instant.fromEpochMilliseconds(endMs),
                )
            }
        }.getOrDefault(emptyList())
    }
}
