import Shared
import SwiftUI
import UIKit
import UserNotifications

final class FlowPulseAppDelegate: NSObject, UIApplicationDelegate {
    func application(
        _ application: UIApplication,
        didFinishLaunchingWithOptions launchOptions: [UIApplication.LaunchOptionsKey: Any]? = nil
    ) -> Bool {
        application.registerForRemoteNotifications()
        return true
    }

    func application(_ application: UIApplication, didRegisterForRemoteNotificationsWithDeviceToken deviceToken: Data) {
        let hex = deviceToken.map { String(format: "%02x", $0) }.joined()
        Task {
            try? await FlowPulseIos.shared.updatePushToken(platform: "ios", token: hex)
        }
    }

    func application(
        _ application: UIApplication,
        didReceiveRemoteNotification userInfo: [AnyHashable: Any],
        fetchCompletionHandler completionHandler: @escaping (UIBackgroundFetchResult) -> Void
    ) {
        guard let payload = userInfo["flowpulse"] as? [String: Any],
              let id = payload["id"] as? String,
              let nonce = payload["nonce"] as? String,
              let ciphertext = payload["ciphertext"] as? String else {
            completionHandler(.noData)
            return
        }
        Task {
            let accepted = (try? await FlowPulseIos.shared.handleRelayPush(id: id, nonce: nonce, ciphertext: ciphertext))?.boolValue ?? false
            await GlanceBridge.shared.awaitSync()
            completionHandler(accepted ? .newData : .noData)
        }
    }
}

@main
struct iOSApp: App {
    @UIApplicationDelegateAdaptor(FlowPulseAppDelegate.self) private var appDelegate

    init() {
        // Runs on every launch, including background launches for Lock Screen and notification buttons.
        UNUserNotificationCenter.current().delegate = NudgeNotificationDelegate.shared
        NudgeBridge.registerCategories()
        NudgeBridge.pruneStaleDeliveredNudges()
        FlowPulseIos.shared.start(glanceSurface: GlanceBridge.shared, nudgeScheduler: NudgeBridge())
        NudgeBridge.startCalendarObserver()
        GlanceActions.logWater = { milliliters in
            try await FlowPulseIos.shared.logWaterFromLockScreen(milliliters: Int32(milliliters))
            await GlanceBridge.shared.awaitSync()
        }
        GlanceActions.undoLastWater = {
            _ = try await FlowPulseIos.shared.undoLastWaterFromGlance()
            await GlanceBridge.shared.awaitSync()
        }
        GlanceActions.togglePause = {
            _ = try await FlowPulseIos.shared.togglePauseFromGlance()
            await GlanceBridge.shared.awaitSync()
        }
    }

    var body: some Scene {
        WindowGroup {
            ContentView()
                .onOpenURL { url in _ = FlowPulseIos.shared.handleDeepLink(url: url.absoluteString) }
        }
    }
}
