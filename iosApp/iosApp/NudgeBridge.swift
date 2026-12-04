import EventKit
import Foundation
import Shared
import UserNotifications

/// Kotlin `NudgeScheduler` implemented with local notifications.
/// Kotlin re-plans whenever you take a break, log water, snooze, pause, or when calendar changes.
final class NudgeBridge: NSObject, NudgeScheduler {
    static let categoryWater = "NUDGE_WATER"
    static let categoryBreak = "NUDGE_BREAK"
    static let actionStartBreak = "START_BREAK"
    static let actionLogWater = "LOG_WATER"
    static let actionSnooze15m = "SNOOZE_15M"
    static let actionPause1h = "PAUSE_1H"
    private static let idPrefix = "nudge."
    private static let staleDeliveredAgeSec: TimeInterval = 30 * 60
    private static var calendarObserver: NSObjectProtocol?

    /// Register once at launch so buttons show on notifications, stale nudges are cleaned, and calendar changes re-plan.
    static func registerCategories(lang: String = GlanceStore.load().lang) {
        let start = UNNotificationAction(identifier: actionStartBreak, title: GlanceText.t(.startBreak, lang), options: [.foreground])
        let water = UNNotificationAction(identifier: actionLogWater, title: GlanceText.t(.plus250, lang), options: [])
        let snooze = UNNotificationAction(identifier: actionSnooze15m, title: GlanceText.t(.snooze15m, lang), options: [])
        let pause = UNNotificationAction(identifier: actionPause1h, title: GlanceText.t(.pause1h, lang), options: [])
        UNUserNotificationCenter.current().setNotificationCategories([
            UNNotificationCategory(identifier: categoryWater, actions: [start, water, snooze], intentIdentifiers: [], options: [.customDismissAction]),
            UNNotificationCategory(identifier: categoryBreak, actions: [start, snooze, pause], intentIdentifiers: [], options: [.customDismissAction]),
        ])
    }

    /// Removes delivered nudge notifications older than 30 min (parity with Android `setTimeoutAfter`).
    static func pruneStaleDeliveredNudges() {
        let center = UNUserNotificationCenter.current()
        center.getDeliveredNotifications { delivered in
            let now = Date()
            let staleIds = delivered.compactMap { item -> String? in
                let id = item.request.identifier
                guard id.hasPrefix(Self.idPrefix) else { return nil }
                return now.timeIntervalSince(item.date) >= Self.staleDeliveredAgeSec ? id : nil
            }
            if !staleIds.isEmpty {
                center.removeDeliveredNotifications(withIdentifiers: staleIds)
            }
        }
    }

    /// Re-plans nudges whenever the user's on-device calendar changes (Phase 9 iOS parity).
    static func startCalendarObserver() {
        guard calendarObserver == nil else { return }
        calendarObserver = NotificationCenter.default.addObserver(
            forName: .EKEventStoreChanged,
            object: nil,
            queue: nil
        ) { _ in
            Task {
                try? await FlowPulseIos.shared.replanNudges()
            }
        }
    }

    func replaceAll(nudges: [PlannedNudge], languageTag: String) {
        let center = UNUserNotificationCenter.current()
        Self.registerCategories(lang: languageTag) // button titles follow the app language
        Self.pruneStaleDeliveredNudges()
        let allIds = ["Eyes", "Water", "Wrists", "Neck", "GazeAndSip"].map { Self.idPrefix + $0 }
        center.removePendingNotificationRequests(withIdentifiers: allIds)
        guard !nudges.isEmpty else { return }

        let requests: [UNNotificationRequest] = nudges.map { nudge in
            let kind = nudge.kind.name
            let content = UNMutableNotificationContent()
            (content.title, content.body) = Self.text(for: kind, lang: languageTag)
            content.sound = Self.sound(for: kind)
            content.threadIdentifier = "nudges"
            content.interruptionLevel = .active
            content.categoryIdentifier = nudge.kind.offersWater ? Self.categoryWater : Self.categoryBreak
            content.userInfo = ["ritual": nudge.kind.ritual.name, "kind": kind]
            let seconds = max(1, Double(nudge.atEpochMs) / 1000 - Date().timeIntervalSince1970)
            let trigger = UNTimeIntervalNotificationTrigger(timeInterval: seconds, repeats: false)
            return UNNotificationRequest(identifier: Self.idPrefix + kind, content: content, trigger: trigger)
        }

        // Ask at the moment of use: the first time there is something to schedule (after onboarding).
        center.getNotificationSettings { settings in
            let schedule = { requests.forEach { center.add($0) } }
            switch settings.authorizationStatus {
            case .notDetermined:
                center.requestAuthorization(options: [.alert, .sound]) { granted, _ in if granted { schedule() } }
            case .authorized, .provisional, .ephemeral:
                schedule()
            default:
                break
            }
        }
    }

    /// One chime per type (Sounds/nudge_*.wav, made by docs/sounds/make_nudge_chimes.py).
    /// A scheduled notification follows the silent switch on iPhone; only Critical Alerts could bypass it.
    private static func sound(for kind: String) -> UNNotificationSound {
        let file: String
        switch kind {
        case "Water": file = "nudge_water.wav"
        case "Wrists": file = "nudge_wrists.wav"
        case "Neck": file = "nudge_neck.wav"
        default: file = "nudge_eyes.wav" // Eyes and Gaze + Sip
        }
        return Bundle.main.url(forResource: file, withExtension: nil) != nil
            ? UNNotificationSound(named: UNNotificationSoundName(file))
            : .default
    }

    private static func text(for kind: String, lang: String) -> (String, String) {
        switch kind {
        case "Eyes": return (GlanceText.t(.eyesTitle, lang), GlanceText.t(.eyesBody, lang))
        case "Water": return (GlanceText.t(.waterTitle, lang), GlanceText.t(.waterBody, lang))
        case "Wrists": return (GlanceText.t(.wristsTitle, lang), GlanceText.t(.wristsBody, lang))
        case "Neck": return (GlanceText.t(.neckTitle, lang), GlanceText.t(.neckBody, lang))
        default: return (GlanceText.t(.comboTitle, lang), GlanceText.t(.comboBody, lang))
        }
    }
}

/// Handles taps on nudges. Kept alive for the whole process (the center holds it weakly).
final class NudgeNotificationDelegate: NSObject, UNUserNotificationCenterDelegate {
    static let shared = NudgeNotificationDelegate()

    /// App open: the Flow screen already shows what is due, so stay quiet.
    func userNotificationCenter(_ center: UNUserNotificationCenter, willPresent notification: UNNotification) async -> UNNotificationPresentationOptions {
        []
    }

    func userNotificationCenter(_ center: UNUserNotificationCenter, didReceive response: UNNotificationResponse) async {
        let info = response.notification.request.content.userInfo
        let ritual = info["ritual"] as? String ?? "GazeAndSip"
        let kind = info["kind"] as? String ?? "GazeAndSip"
        switch response.actionIdentifier {
        case NudgeBridge.actionLogWater:
            try? await FlowPulseIos.shared.recordNudgeEvent(kindName: kind, typeName: "Opened")
            try? await FlowPulseIos.shared.logWaterFromLockScreen(milliliters: 250)
            await GlanceBridge.shared.awaitSync()
        case NudgeBridge.actionSnooze15m:
            try? await FlowPulseIos.shared.snoozeNudge(kindName: kind)
        case NudgeBridge.actionPause1h:
            try? await FlowPulseIos.shared.pauseNudges(hours: 1)
            await GlanceBridge.shared.awaitSync()
        case NudgeBridge.actionStartBreak, UNNotificationDefaultActionIdentifier:
            try? await FlowPulseIos.shared.recordNudgeEvent(kindName: kind, typeName: "Opened")
            _ = await MainActor.run { FlowPulseIos.shared.handleDeepLink(url: "flowpulse://ritual/\(ritual)") }
        case UNNotificationDismissActionIdentifier:
            try? await FlowPulseIos.shared.recordNudgeEvent(kindName: kind, typeName: "Ignored")
        default:
            break
        }
    }
}
