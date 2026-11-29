import Shared
import SwiftUI

@main
struct iOSApp: App {
    init() {
        // Runs on every launch, including background launches for Lock Screen buttons.
        FlowPulseIos.shared.start(glanceSurface: GlanceBridge())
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
