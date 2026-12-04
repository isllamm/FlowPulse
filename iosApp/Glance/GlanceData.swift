import Foundation
import SwiftUI
import UIKit

/// Shared between the app and the widget extension (App Group).
enum GlanceConfig {
    /// The App Group of this build flavor (prod: group.app.flowpulse, dev: group.app.flowpulse.dev). The Xcode
    /// project sets it once per flavor (APP_GROUP_IDENTIFIER) and copies it into both Info.plists and both
    /// entitlements files, so the app and the widget always agree. The fallback only covers a missing key.
    static let appGroup: String = {
        // An unset build setting arrives as "" (or a literal "$(…)"): fall back instead of breaking widgets.
        let value = Bundle.main.object(forInfoDictionaryKey: "FlowPulseAppGroup") as? String ?? ""
        return value.isEmpty || value.hasPrefix("$(") ? "group.app.flowpulse" : value
    }()
    static let snapshotKey = "glance.snapshot.v1"
    static let gazeAndSipURL = URL(string: "flowpulse://ritual/GazeAndSip")!
    static let gaze202020URL = URL(string: "flowpulse://ritual/Gaze202020")!
    static let carpalGlideURL = URL(string: "flowpulse://ritual/CarpalGlide")!
    static let techNeckURL = URL(string: "flowpulse://ritual/TechNeckOpener")!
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
    var lang: String = "ar"   // app language: "ar" (default) | "en"
    var pausedUntilEpochMs: Int64? = nil
    var pace: String = "OnTrack"
    var isDayOff: Bool = false
    var sipMl: Int = 100
    var glassMl: Int = 250
    var bottleMl: Int = 500
    var lastWaterLogId: String? = nil
    var lastWaterLogMl: Int? = nil

    /// Shown before the app has written anything. Real zeros, no sample numbers.
    static let empty = GlanceData(waterMl: 0, goalMl: 2000, flow: "Focus", strainPercent: 0, dueKind: nil, updatedAt: .now)

    init(
        waterMl: Int,
        goalMl: Int,
        flow: String,
        strainPercent: Int,
        dueKind: String?,
        updatedAt: Date,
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
        self.updatedAt = updatedAt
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
        updatedAt = try c.decodeIfPresent(Date.self, forKey: .updatedAt) ?? .now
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

    var fraction: Double { goalMl > 0 ? min(1, Double(waterMl) / Double(goalMl)) : 0 }
    var remainingMl: Int { max(0, goalMl - waterMl) }
    var canUndo: Bool { lastWaterLogId != nil && (lastWaterLogMl ?? 0) > 0 }
    var liter: String { GlanceText.t(.liter, lang) }
    var milliliter: String { GlanceText.t(.milliliter, lang) }
    var waterText: String { String(format: "%.2f / %.2f %@", Double(waterMl) / 1000, Double(goalMl) / 1000, liter) }
    var waterShort: String { String(format: "%.2f %@", Double(waterMl) / 1000, liter) }
    var goalText: String { String(format: GlanceText.t(.ofGoal, lang), String(format: "%.2f %@", Double(goalMl) / 1000, liter)) }
    var isPaused: Bool { pausedUntilEpochMs.map { Double($0) / 1000 > Date().timeIntervalSince1970 } ?? false }
    var isBreakOpen: Bool { flow == "BreakOpen" && !isPaused && !isDayOff }
    var isDue: Bool { dueKind != nil && !isPaused && !isDayOff }

    var flowTitle: String {
        if let pausedMs = pausedUntilEpochMs, Double(pausedMs) / 1000 > Date().timeIntervalSince1970 {
            let date = Date(timeIntervalSince1970: Double(pausedMs) / 1000)
            let comps = Calendar.current.dateComponents([.hour, .minute], from: date)
            let hm = String(format: "%02d:%02d", comps.hour ?? 0, comps.minute ?? 0)
            return String(format: GlanceText.t(.pausedUntil, lang), hm)
        }
        if isDayOff {
            return GlanceText.t(.dayOff, lang)
        }
        switch flow {
        case "BreakOpen": return GlanceText.t(.breakOpen, lang)
        case "Meeting": return GlanceText.t(.inMeeting, lang)
        default: return GlanceText.t(.deepFocus, lang)
        }
    }

    var remainingCompact: String {
        if remainingMl >= 1000 {
            let l = (Double(remainingMl) / 100).rounded() / 10
            let value = l.truncatingRemainder(dividingBy: 1) == 0 ? String(format: "%.0f", l) : String(format: "%.1f", l)
            return "\(value) \(liter)"
        }
        return "\(remainingMl) \(milliliter)"
    }

    var statusSummary: String {
        if remainingMl == 0 || pace == "GoalReached" {
            return GlanceText.t(.goalReached, lang)
        }
        let leftText = String(format: GlanceText.t(.remaining, lang), remainingCompact)
        if !isDayOff && pace == "Behind" {
            return "\(GlanceText.t(.behindPace, lang)) · \(leftText)"
        }
        return leftText
    }

    var recommendedRitualURL: URL {
        switch dueKind {
        case "Eyes": return pace == "Behind" ? GlanceConfig.gazeAndSipURL : GlanceConfig.gaze202020URL
        case "Wrists": return GlanceConfig.carpalGlideURL
        case "Neck": return GlanceConfig.techNeckURL
        default: return GlanceConfig.gazeAndSipURL
        }
    }

    var recommendedBreakLabel: String {
        switch dueKind {
        case "Eyes": return pace == "Behind" ? GlanceText.t(.gazeAndSip, lang) : GlanceText.t(.eyesShort, lang)
        case "Wrists": return GlanceText.t(.wristsShort, lang)
        case "Neck": return GlanceText.t(.neckShort, lang)
        default: return GlanceText.t(.gazeAndSip, lang)
        }
    }

    func mlLabel(_ ml: Int) -> String {
        String(format: GlanceText.t(.addMl, lang), ml)
    }

    func undoLabel() -> String {
        if let ml = lastWaterLogMl, ml > 0 {
            return String(format: GlanceText.t(.undoAmount, lang), ml)
        }
        return GlanceText.t(.undo, lang)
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

/// Calm matte Sage & Sand colors for iOS widgets and Live Activity (docs/design-guide.md §2).
enum GlassPalette {
    static let background = adaptive(light: 0xF4F1EA, dark: 0x1B1E1C)
    static let surface = adaptive(light: 0xFBFAF6, dark: 0x232725)
    static let track = adaptive(light: 0xE3DED3, dark: 0x2E3330)
    static let textPrimary = adaptive(light: 0x2A2E2B, dark: 0xE6E8E3)
    static let textSecondary = adaptive(light: 0x5E645F, dark: 0xA3AAA4)
    static let accent = adaptive(light: 0x56735F, dark: 0x93B3A1)
    static let onAccent = adaptive(light: 0xFFFFFF, dark: 0x1B1E1C)
    static let water = adaptive(light: 0x668893, dark: 0x8FAAB3)
    static let due = adaptive(light: 0xB0895A, dark: 0xC9A574)
    static let dueText = adaptive(light: 0x7D5F38, dark: 0xC9A574)

    // Always-dark tokens for Dynamic Island (black hardware surround).
    static let islandTextPrimary = rgb(0xE6E8E3)
    static let islandTextSecondary = rgb(0xA3AAA4)
    static let islandAccent = rgb(0x93B3A1)
    static let islandOnAccent = rgb(0x1B1E1C)
    static let islandWater = rgb(0x8FAAB3)
    static let islandDue = rgb(0xC9A574)
    static let islandTrack = rgb(0x2E3330)
    static let islandSurface = rgb(0x232725)

    private static func adaptive(light: UInt32, dark: UInt32) -> Color {
        Color(uiColor: UIColor { traits in
            traits.userInterfaceStyle == .dark ? uiColor(dark) : uiColor(light)
        })
    }

    private static func rgb(_ hex: UInt32) -> Color {
        Color(
            red: Double((hex >> 16) & 0xFF) / 255,
            green: Double((hex >> 8) & 0xFF) / 255,
            blue: Double(hex & 0xFF) / 255
        )
    }

    private static func uiColor(_ hex: UInt32) -> UIColor {
        UIColor(
            red: CGFloat((hex >> 16) & 0xFF) / 255,
            green: CGFloat((hex >> 8) & 0xFF) / 255,
            blue: CGFloat(hex & 0xFF) / 255,
            alpha: 1
        )
    }
}
