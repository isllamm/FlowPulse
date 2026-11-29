import Foundation
import SwiftUI

/// Shared between the app and the widget extension (App Group).
enum GlanceConfig {
    static let appGroup = "group.app.flowpulse"
    static let snapshotKey = "glance.snapshot.v1"
    static let gazeAndSipURL = URL(string: "flowpulse://ritual/GazeAndSip")!
    static let waterURL = URL(string: "flowpulse://water")!
}

/// What widgets and the Live Activity show. Written by the app, read by the extension.
struct GlanceData: Codable, Hashable {
    var waterMl: Int
    var goalMl: Int
    var flow: String          // "Focus" | "BreakOpen" | "Meeting" (Kotlin GlanceFlow.name)
    var strainPercent: Int    // 0...100, steps of 5
    var dueKind: String?      // "Eyes" | "Water" | "Wrists" | "Neck"
    var updatedAt: Date

    /// Shown before the app has written anything. Real zeros, no sample numbers.
    static let empty = GlanceData(waterMl: 0, goalMl: 2000, flow: "Focus", strainPercent: 0, dueKind: nil, updatedAt: .now)

    var fraction: Double { goalMl > 0 ? min(1, Double(waterMl) / Double(goalMl)) : 0 }
    var waterText: String { String(format: "%.2f / %.2f L", Double(waterMl) / 1000, Double(goalMl) / 1000) }
    var waterShort: String { String(format: "%.1f L", Double(waterMl) / 1000) }
    var isBreakOpen: Bool { flow == "BreakOpen" }

    var flowTitle: String {
        switch flow {
        case "BreakOpen": return String(localized: "Break open")
        case "Meeting": return String(localized: "In a meeting")
        default: return String(localized: "Deep focus")
        }
    }
}

enum GlanceStore {
    private static var defaults: UserDefaults? { UserDefaults(suiteName: GlanceConfig.appGroup) }

    static func save(_ data: GlanceData) {
        guard let encoded = try? JSONEncoder().encode(data) else { return }
        defaults?.set(encoded, forKey: GlanceConfig.snapshotKey)
    }

    static func load() -> GlanceData {
        guard let raw = defaults?.data(forKey: GlanceConfig.snapshotKey),
              let data = try? JSONDecoder().decode(GlanceData.self, from: raw) else { return .empty }
        return data
    }
}

/// Water-Glass colors for native surfaces (docs/design-guide.md §2).
enum GlassPalette {
    static let accent = Color(red: 0x38 / 255, green: 0xBD / 255, blue: 0xF8 / 255)   // #38BDF8
    static let accentDeep = Color(red: 0x02 / 255, green: 0x84 / 255, blue: 0xC7 / 255) // #0284C7
    static let shimmer = Color(red: 0x2D / 255, green: 0xD4 / 255, blue: 0xBF / 255)   // #2DD4BF
    static let due = Color(red: 0xFB / 255, green: 0xBF / 255, blue: 0x24 / 255)       // #FBBF24
    static let water = LinearGradient(colors: [accent, accentDeep], startPoint: .top, endPoint: .bottom)
}
