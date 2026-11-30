package app.flowpulse.core.designsystem

import androidx.compose.runtime.Composable

@Composable
public actual fun rememberPlatformGlassSupport(): PlatformGlassSupport =
    PlatformGlassSupport(blurSupported = true, lensSupported = false, reduceMotion = false, reduceTransparency = false)
