package app.flowpulse.core.platform

import app.flowpulse.core.domain.model.CalendarMeeting
import app.flowpulse.core.domain.port.CalendarEventsPort
import app.flowpulse.core.domain.port.ChimePort
import app.flowpulse.core.domain.port.HapticsPort
import app.flowpulse.core.domain.port.LanDiscoveryPort
import app.flowpulse.core.domain.port.NotificationPermissionPort
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.get
import kotlinx.cinterop.set
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.koin.core.module.Module
import org.koin.dsl.module
import platform.AVFAudio.AVAudioEngine
import platform.AVFAudio.AVAudioFormat
import platform.AVFAudio.AVAudioPCMBuffer
import platform.AVFAudio.AVAudioPlayerNode
import platform.AVFAudio.AVAudioSession
import platform.AVFAudio.AVAudioSessionCategoryAmbient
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
import platform.UserNotifications.UNAuthorizationOptionAlert
import platform.UserNotifications.UNAuthorizationOptionSound
import platform.UserNotifications.UNAuthorizationStatusAuthorized
import platform.UserNotifications.UNAuthorizationStatusEphemeral
import platform.UserNotifications.UNAuthorizationStatusProvisional
import platform.UserNotifications.UNUserNotificationCenter
import kotlin.coroutines.resume
import kotlin.time.Instant

public actual fun platformFeedbackModule(): Module = module {
    single<HapticsPort> { IosHaptics() }
    single<ChimePort> { IosChime() }
    single<CalendarEventsPort> { IosCalendarEvents() }
    single<NotificationPermissionPort> { IosNotificationPermissions() }
    single<LanDiscoveryPort> { IosLanDiscovery() }
}

internal class IosNotificationPermissions : NotificationPermissionPort {
    override suspend fun hasPermission(): Boolean = suspendCancellableCoroutine { cont ->
        UNUserNotificationCenter.currentNotificationCenter().getNotificationSettingsWithCompletionHandler { settings ->
            val status = settings?.authorizationStatus
            val ok = status == UNAuthorizationStatusAuthorized ||
                status == UNAuthorizationStatusProvisional ||
                status == UNAuthorizationStatusEphemeral
            if (cont.isActive) cont.resume(ok)
        }
    }

    override suspend fun requestPermission(): Boolean {
        if (hasPermission()) return true
        return suspendCancellableCoroutine { cont ->
            UNUserNotificationCenter.currentNotificationCenter().requestAuthorizationWithOptions(
                UNAuthorizationOptionAlert or UNAuthorizationOptionSound,
            ) { granted, _ ->
                if (cont.isActive) cont.resume(granted)
            }
        }
    }
}

internal class IosHaptics : HapticsPort {
    override fun light() {
        UIImpactFeedbackGenerator(UIImpactFeedbackStyle.UIImpactFeedbackStyleSoft).impactOccurred()
    }
    override fun success() {
        UINotificationFeedbackGenerator().notificationOccurred(UINotificationFeedbackType.UINotificationFeedbackTypeSuccess)
    }
}

/**
 * Low-latency AVAudioEngine PCM chime player using `AVAudioSessionCategoryAmbient`,
 * so cues obey the iPhone Silent switch and mix cleanly with music or calls.
 */
@OptIn(ExperimentalForeignApi::class)
internal class IosChime : ChimePort {
    private val format = AVAudioFormat(standardFormatWithSampleRate = ChimeSynth.SAMPLE_RATE.toDouble(), channels = 1u)
    private val engine = AVAudioEngine()
    private val player = AVAudioPlayerNode()
    private var attached = false

    override fun droplet() = play(ChimeSynth.droplet)
    override fun boundaryOpen() = play(ChimeSynth.boundaryOpen)
    override fun ritualDone() = play(ChimeSynth.ritualDone)

    private fun play(samples: ShortArray) {
        runCatching {
            val fmt = format
            if (!attached) {
                AVAudioSession.sharedInstance().setCategory(AVAudioSessionCategoryAmbient, error = null)
                engine.attachNode(player)
                engine.connect(player, to = engine.mainMixerNode, format = fmt)
                attached = true
            }
            // ObjC NSException from player.play() when the engine is stopped bypasses Kotlin runCatching.
            if (!engine.running && !engine.startAndReturnError(null)) return
            if (!engine.running) return
            val capacity = samples.size.toUInt()
            val buffer = AVAudioPCMBuffer(pCMFormat = fmt, frameCapacity = capacity)
            buffer.frameLength = capacity
            val ch = buffer.floatChannelData?.get(0) ?: return
            for (i in samples.indices) {
                ch[i] = samples[i] / 32768f
            }
            player.scheduleBuffer(buffer, completionHandler = null)
            if (engine.running && !player.playing) player.play()
        }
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
