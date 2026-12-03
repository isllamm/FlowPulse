package app.flowpulse.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.flowpulse.core.designsystem.LiquidGlass

/**
 * The app background: one flat matte color (Phase 6.5, "calm, not busy").
 * The old drifting light is gone, which also means nothing animates behind the screens.
 * It is still recorded with [liquidBackdropSource], so the tab bar's glass bends the content above it.
 */
@Composable
public fun CausticBackdrop(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize().background(LiquidGlass.colors.bgTop))
}
