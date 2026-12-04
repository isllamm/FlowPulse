package app.flowpulse.core.designsystem

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSOperationQueue
import platform.Foundation.NSProcessInfo
import platform.Foundation.NSProcessInfoPowerStateDidChangeNotification
import platform.Foundation.lowPowerModeEnabled
import platform.UIKit.UIAccessibilityIsReduceMotionEnabled
import platform.UIKit.UIAccessibilityIsReduceTransparencyEnabled
import platform.UIKit.UIAccessibilityReduceMotionStatusDidChangeNotification
import platform.UIKit.UIAccessibilityReduceTransparencyStatusDidChangeNotification

private fun readIosGlassSupport(): PlatformGlassSupport = PlatformGlassSupport(
    blurSupported = true,
    lensSupported = lensRenderingSupported(),
    reduceMotion = UIAccessibilityIsReduceMotionEnabled() || NSProcessInfo.processInfo.lowPowerModeEnabled,
    reduceTransparency = UIAccessibilityIsReduceTransparencyEnabled(),
)

/** Dynamically observes Low Power Mode, Reduce Motion, and Reduce Transparency (plan §14 Phase 10). */
@Composable
public actual fun rememberPlatformGlassSupport(): PlatformGlassSupport {
    var support by remember { mutableStateOf(readIosGlassSupport()) }
    DisposableEffect(Unit) {
        val center = NSNotificationCenter.defaultCenter
        val mainQueue = NSOperationQueue.mainQueue
        val names = listOf(
            NSProcessInfoPowerStateDidChangeNotification,
            UIAccessibilityReduceMotionStatusDidChangeNotification,
            UIAccessibilityReduceTransparencyStatusDidChangeNotification,
        )
        val tokens = names.map { name ->
            center.addObserverForName(name, `object` = null, queue = mainQueue) {
                support = readIosGlassSupport()
            }
        }
        onDispose {
            tokens.forEach { center.removeObserver(it) }
        }
    }
    return support
}
