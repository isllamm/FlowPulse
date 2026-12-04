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
        var pausedUntilEpochMs: Int64? = nil
        var pace: String = "OnTrack"
        var isDayOff: Bool = false
        var sipMl: Int = 100
        var glassMl: Int = 250
        var bottleMl: Int = 500
        var lastWaterLogId: String? = nil
        var lastWaterLogMl: Int? = nil

        init(
            waterMl: Int,
            goalMl: Int,
            flow: String,
            strainPercent: Int,
            dueKind: String?,
            lang: String = "ar",
            pausedUntilEpochMs: Int64? = nil,
            pace: String = "OnTrack",
            isDayOff: Bool = false,
            sipMl: Int = 100,
            glassMl: Int = 250,
            bottleMl: Int = 500,
            lastWaterLogId: String? = nil,
            lastWaterLogMl: Int? = nil
        ) {
            self.waterMl = waterMl
            self.goalMl = goalMl
            self.flow = flow
            self.strainPercent = strainPercent
            self.dueKind = dueKind
            self.lang = lang
            self.pausedUntilEpochMs = pausedUntilEpochMs
            self.pace = pace
            self.isDayOff = isDayOff
            self.sipMl = sipMl
            self.glassMl = glassMl
            self.bottleMl = bottleMl
            self.lastWaterLogId = lastWaterLogId
            self.lastWaterLogMl = lastWaterLogMl
        }

        init(from decoder: Decoder) throws {
            let c = try decoder.container(keyedBy: CodingKeys.self)
            waterMl = try c.decodeIfPresent(Int.self, forKey: .waterMl) ?? 0
            goalMl = try c.decodeIfPresent(Int.self, forKey: .goalMl) ?? 2000
            flow = try c.decodeIfPresent(String.self, forKey: .flow) ?? "Focus"
            strainPercent = try c.decodeIfPresent(Int.self, forKey: .strainPercent) ?? 0
            dueKind = try c.decodeIfPresent(String.self, forKey: .dueKind)
            lang = try c.decodeIfPresent(String.self, forKey: .lang) ?? "ar"
            pausedUntilEpochMs = try c.decodeIfPresent(Int64.self, forKey: .pausedUntilEpochMs)
            pace = try c.decodeIfPresent(String.self, forKey: .pace) ?? "OnTrack"
            isDayOff = try c.decodeIfPresent(Bool.self, forKey: .isDayOff) ?? false
            sipMl = try c.decodeIfPresent(Int.self, forKey: .sipMl) ?? 100
            glassMl = try c.decodeIfPresent(Int.self, forKey: .glassMl) ?? 250
            bottleMl = try c.decodeIfPresent(Int.self, forKey: .bottleMl) ?? 500
            lastWaterLogId = try c.decodeIfPresent(String.self, forKey: .lastWaterLogId)
            lastWaterLogMl = try c.decodeIfPresent(Int.self, forKey: .lastWaterLogMl)
        }

        var glance: GlanceData {
            GlanceData(
                waterMl: waterMl, goalMl: goalMl, flow: flow, strainPercent: strainPercent,
                dueKind: dueKind, updatedAt: .now, lang: lang, pausedUntilEpochMs: pausedUntilEpochMs,
                pace: pace, isDayOff: isDayOff, sipMl: sipMl, glassMl: glassMl, bottleMl: bottleMl,
                lastWaterLogId: lastWaterLogId, lastWaterLogMl: lastWaterLogMl
            )
        }
    }
}
