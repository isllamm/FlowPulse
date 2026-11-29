import Foundation
import Shared
import UserNotifications

/// Kotlin `NudgeScheduler` implemented with local notifications.
/// Kotlin re-plans whenever you take a break or log water; we replace all pending nudges.
final class NudgeBridge: NSObject, NudgeScheduler {
    static let categoryWater = "NUDGE_WATER"
    static let categoryBreak = "NUDGE_BREAK"
    static let actionStartBreak = "START_BREAK"
    static let actionLogWater = "LOG_WATER"
    private static let idPrefix = "nudge."

    /// Register once at launch so the buttons show on the notification.
    static func registerCategories() {
        let start = UNNotificationAction(identifier: actionStartBreak, title: String(localized: "Start break"), options: [.foreground])
        let water = UNNotificationAction(identifier: actionLogWater, title: String(localized: "+250 ml"), options: [])
        UNUserNotificationCenter.current().setNotificationCategories([
            UNNotificationCategory(identifier: categoryWater, actions: [start, water], intentIdentifiers: []),
            UNNotificationCategory(identifier: categoryBreak, actions: [start], intentIdentifiers: []),
        ])
    }

    func replaceAll(nudges: [PlannedNudge]) {
        let center = UNUserNotificationCenter.current()
        let allIds = ["Eyes", "Water", "Wrists", "Neck", "GazeAndSip"].map { Self.idPrefix + $0 }
        center.removePendingNotificationRequests(withIdentifiers: allIds)
        guard !nudges.isEmpty else { return }

        let requests: [UNNotificationRequest] = nudges.map { nudge in
            let kind = nudge.kind.name
            let content = UNMutableNotificationContent()
            (content.title, content.body) = Self.text(for: kind)
            content.sound = .default
            content.threadIdentifier = "nudges"
            content.interruptionLevel = .active
            content.categoryIdentifier = nudge.kind.offersWater ? Self.categoryWater : Self.categoryBreak
            content.userInfo = ["ritual": nudge.kind.ritual.name]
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

    private static func text(for kind: String) -> (String, String) {
        switch kind {
        case "Eyes": return (String(localized: "Rest your eyes"), String(localized: "20 minutes on screen. Look about 6 m away for 20 seconds."))
        case "Water": return (String(localized: "Time for water"), String(localized: "A glass now keeps you on pace for today."))
        case "Wrists": return (String(localized: "Loosen your wrists"), String(localized: "60 seconds of gentle glides when you reach a stopping point."))
        case "Neck": return (String(localized: "Open your neck"), String(localized: "45 seconds: chin tucks and a chest opener."))
        default: return (String(localized: "25s Gaze + Sip"), String(localized: "Eyes and water are both due. One short break covers both."))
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
        let ritual = response.notification.request.content.userInfo["ritual"] as? String ?? "GazeAndSip"
        switch response.actionIdentifier {
        case NudgeBridge.actionLogWater:
            try? await FlowPulseIos.shared.logWaterFromLockScreen(milliliters: 250)
        case NudgeBridge.actionStartBreak, UNNotificationDefaultActionIdentifier:
            _ = await MainActor.run { FlowPulseIos.shared.handleDeepLink(url: "flowpulse://ritual/\(ritual)") }
        default:
            break
        }
    }
}
