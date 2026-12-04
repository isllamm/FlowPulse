package app.flowpulse.shared

import platform.Foundation.NSBundle
import platform.UIKit.UIDevice

internal actual fun platformOsSummary(): String =
    "iOS ${UIDevice.currentDevice.systemVersion}"

internal actual fun defaultAppVersion(): String =
    (NSBundle.mainBundle.objectForInfoDictionaryKey("CFBundleShortVersionString") as? String)
        ?.takeIf { it.isNotBlank() }
        ?: "0.1.0"
