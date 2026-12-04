import AppIntents
import Foundation

/// Set by the app at launch. The widget extension compiles this file too, but
/// LiveActivityIntent always runs `perform()` in the app process, where the handlers exist.
enum GlanceActions {
    nonisolated(unsafe) static var logWater: ((Int) async throws -> Void)?
    nonisolated(unsafe) static var undoLastWater: (() async throws -> Void)?
    nonisolated(unsafe) static var togglePause: (() async throws -> Void)?
}

/// "+250 ml" (or user vessel size) on the Lock Screen, Live Activity, Dynamic Island and widgets.
/// LiveActivityIntent: runs in the app (database + Kotlin use cases), no unlock needed.
struct LogWaterIntent: LiveActivityIntent {
    static var title: LocalizedStringResource = "Log water"
    static var description = IntentDescription("Adds water to today's total.")

    @Parameter(title: "Milliliters", default: 250)
    var milliliters: Int

    init() {}
    init(milliliters: Int) { self.milliliters = milliliters }

    func perform() async throws -> some IntentResult {
        try await GlanceActions.logWater?(milliliters)
        return .result()
    }
}

/// Soft-deletes today's latest water entry directly from the home widget.
struct UndoLastWaterIntent: LiveActivityIntent {
    static var title: LocalizedStringResource = "Undo last water"
    static var description = IntentDescription("Removes the most recent water entry from today.")

    init() {}

    func perform() async throws -> some IntentResult {
        try await GlanceActions.undoLastWater?()
        return .result()
    }
}

/// Toggles 1-hour nudge pause vs resume directly from the home widget.
struct TogglePauseNudgesIntent: LiveActivityIntent {
    static var title: LocalizedStringResource = "Pause or resume nudges"
    static var description = IntentDescription("Pauses break nudges for one hour or resumes them.")

    init() {}

    func perform() async throws -> some IntentResult {
        try await GlanceActions.togglePause?()
        return .result()
    }
}
