package app.flowpulse.core.designsystem

import androidx.compose.ui.graphics.RenderEffect

// The JVM target only runs unit tests. No lens there.
internal actual fun lensRenderingSupported(): Boolean = false

internal actual fun createLensRenderEffect(spec: LensSpec): RenderEffect? = null
