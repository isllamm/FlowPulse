import ActivityKit
import Foundation
import Shared
import WidgetKit

/// Kotlin `GlanceSurface` implemented in Swift: widgets + Live Activity.
/// Kotlin calls `publish` from a background thread whenever the snapshot changes.
final class GlanceBridge: NSObject, GlanceSurface {
    func publish(snapshot: GlanceSnapshot) {
        let data = GlanceData(
            waterMl: Int(snapshot.waterMl),
            goalMl: Int(snapshot.goalMl),
            flow: snapshot.flow.name,
            strainPercent: Int(snapshot.strainPercent),
            dueKind: snapshot.dueKind?.name,
            updatedAt: .now,
            lang: snapshot.languageTag
        )
        let show = snapshot.showOnLockScreen
        let workEnd = Date(timeIntervalSince1970: Double(snapshot.workEndEpochMs) / 1000)

        GlanceStore.save(data)
        Task { @MainActor in
            WidgetCenter.shared.reloadAllTimelines()
            await LiveActivityController.shared.sync(data, show: show, until: workEnd)
        }
    }
}

/// Starts, updates and ends the single FlowPulse Live Activity.
/// iOS ends a Live Activity after 8 hours; the next app open starts a new one.
@MainActor
final class LiveActivityController {
    static let shared = LiveActivityController()

    func sync(_ data: GlanceData, show: Bool, until workEnd: Date) async {
        let running = Activity<FlowActivityAttributes>.activities
        guard show, ActivityAuthorizationInfo().areActivitiesEnabled else {
            for activity in running { await activity.end(nil, dismissalPolicy: .immediate) }
            return
        }
        let state = FlowActivityAttributes.ContentState(
            waterMl: data.waterMl, goalMl: data.goalMl, flow: data.flow,
            strainPercent: data.strainPercent, dueKind: data.dueKind, lang: data.lang
        )
        let content = ActivityContent(state: state, staleDate: workEnd)
        if let current = running.first {
            await current.update(content)
        } else {
            // Only allowed while the app is in the foreground; a background update just skips this.
            _ = try? Activity.request(attributes: FlowActivityAttributes(), content: content, pushType: nil)
        }
    }
}
