package app.flowpulse.core.designsystem

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import platform.Foundation.NSProcessInfo
import platform.Foundation.lowPowerModeEnabled
import platform.UIKit.UIAccessibilityIsReduceMotionEnabled
import platform.UIKit.UIAccessibilityIsReduceTransparencyEnabled

@Composable
public actual fun rememberPlatformGlassSupport(): PlatformGlassSupport = remember {
    PlatformGlassSupport(
        blurSupported = true,
        lensSupported = lensRenderingSupported(),
        reduceMotion = UIAccessibilityIsReduceMotionEnabled() || NSProcessInfo.processInfo.lowPowerModeEnabled,
        reduceTransparency = UIAccessibilityIsReduceTransparencyEnabled(),
    )
}
