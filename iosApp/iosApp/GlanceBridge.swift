import ActivityKit
import Foundation
import Shared
import WidgetKit

/// Kotlin `GlanceSurface` implemented in Swift: widgets + Live Activity.
/// Kotlin calls `publish` from a background thread whenever the snapshot changes.
/// Tracks in-flight Live Activity sync tasks so background AppIntents (`LogWaterIntent`)
/// can await completion before iOS suspends the app process.
final class GlanceBridge: NSObject, GlanceSurface {
    static let shared = GlanceSurfaceHolder.instance

    private enum GlanceSurfaceHolder {
        static let instance = GlanceBridge()
    }

    private struct WidgetKey: Equatable {
        let waterMl: Int
        let goalMl: Int
        let flow: String
        let dueKind: String?
        let lang: String
        let pausedUntilEpochMs: Int64?
        let pace: String
        let isDayOff: Bool
        let sipMl: Int
        let glassMl: Int
        let bottleMl: Int
        let lastWaterLogId: String?
    }

    private let lock = NSLock()
    private var lastWidgetKey: WidgetKey?
    private var lastSyncTask: Task<Void, Never>?

    func publish(snapshot: GlanceSnapshot) {
        let pausedMs = snapshot.pausedUntilEpochMs?.int64Value
        let lastLogMl = snapshot.lastWaterLogMl?.intValue
        let data = GlanceData(
            waterMl: Int(snapshot.waterMl),
            goalMl: Int(snapshot.goalMl),
            flow: snapshot.flow.name,
            strainPercent: Int(snapshot.strainPercent),
            dueKind: snapshot.dueKind?.name,
            updatedAt: .now,
            lang: snapshot.languageTag,
            pausedUntilEpochMs: pausedMs,
            pace: snapshot.pace.name,
            isDayOff: snapshot.isDayOff,
            sipMl: Int(snapshot.sipMl),
            glassMl: Int(snapshot.glassMl),
            bottleMl: Int(snapshot.bottleMl),
            lastWaterLogId: snapshot.lastWaterLogId,
            lastWaterLogMl: lastLogMl
        )
        let show = snapshot.showOnLockScreen
        let workEnd = Date(timeIntervalSince1970: Double(snapshot.workEndEpochMs) / 1000)

        GlanceStore.save(data)

        // Only reload WidgetKit timelines when widget-visible fields actually change (preserves daily budget).
        let widgetKey = WidgetKey(
            waterMl: data.waterMl,
            goalMl: data.goalMl,
            flow: data.flow,
            dueKind: data.dueKind,
            lang: data.lang,
            pausedUntilEpochMs: pausedMs,
            pace: data.pace,
            isDayOff: data.isDayOff,
            sipMl: data.sipMl,
            glassMl: data.glassMl,
            bottleMl: data.bottleMl,
            lastWaterLogId: data.lastWaterLogId
        )
        let shouldReloadWidget: Bool
        let previousTask: Task<Void, Never>?
        lock.lock()
        shouldReloadWidget = (widgetKey != lastWidgetKey)
        lastWidgetKey = widgetKey
        previousTask = lastSyncTask
        let task = Task { @MainActor in
            _ = await previousTask?.value
            if shouldReloadWidget {
                WidgetCenter.shared.reloadAllTimelines()
            }
            await LiveActivityController.shared.sync(data, show: show, until: workEnd)
        }
        lastSyncTask = task
        lock.unlock()
    }

    /// Awaits any in-flight Live Activity + widget update triggered by [publish].
    func awaitSync() async {
        let task: Task<Void, Never>?
        lock.lock()
        task = lastSyncTask
        lock.unlock()
        await task?.value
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
            waterMl: data.waterMl,
            goalMl: data.goalMl,
            flow: data.flow,
            strainPercent: data.strainPercent,
            dueKind: data.dueKind,
            lang: data.lang,
            pausedUntilEpochMs: data.pausedUntilEpochMs,
            pace: data.pace,
            isDayOff: data.isDayOff,
            sipMl: data.sipMl,
            glassMl: data.glassMl,
            bottleMl: data.bottleMl,
            lastWaterLogId: data.lastWaterLogId,
            lastWaterLogMl: data.lastWaterLogMl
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
