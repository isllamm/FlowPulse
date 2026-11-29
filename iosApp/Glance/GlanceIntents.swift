import AppIntents
import Foundation

/// Set by the app at launch. The widget extension compiles this file too, but
/// LiveActivityIntent always runs `perform()` in the app process, where the handler exists.
enum GlanceActions {
    nonisolated(unsafe) static var logWater: ((Int) async throws -> Void)?
}

/// "+250 ml" on the Lock Screen, Live Activity, Dynamic Island and widgets.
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
