import Shared
import SwiftUI
import UserNotifications

@main
struct iOSApp: App {
    init() {
        // Runs on every launch, including background launches for Lock Screen and notification buttons.
        UNUserNotificationCenter.current().delegate = NudgeNotificationDelegate.shared
        NudgeBridge.registerCategories()
        FlowPulseIos.shared.start(glanceSurface: GlanceBridge(), nudgeScheduler: NudgeBridge())
        GlanceActions.logWater = { milliliters in
            try await FlowPulseIos.shared.logWaterFromLockScreen(milliliters: Int32(milliliters))
        }
    }

    var body: some Scene {
        WindowGroup {
            ContentView()
                .onOpenURL { url in _ = FlowPulseIos.shared.handleDeepLink(url: url.absoluteString) }
        }
    }
}
