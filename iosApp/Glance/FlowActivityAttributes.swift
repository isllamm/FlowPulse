import ActivityKit
import Foundation

/// Live Activity model. Lock Screen + Dynamic Island (plan §7).
struct FlowActivityAttributes: ActivityAttributes {
    struct ContentState: Codable, Hashable {
        var waterMl: Int
        var goalMl: Int
        var flow: String
        var strainPercent: Int
        var dueKind: String?
        var lang: String = "ar"

        var glance: GlanceData {
            GlanceData(waterMl: waterMl, goalMl: goalMl, flow: flow, strainPercent: strainPercent, dueKind: dueKind, updatedAt: .now, lang: lang)
        }
    }
}
