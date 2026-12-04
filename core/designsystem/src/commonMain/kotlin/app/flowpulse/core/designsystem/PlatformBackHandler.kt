package app.flowpulse.core.designsystem

import androidx.compose.runtime.Composable

/** Intercepts the system back gesture/button when [enabled] (Android). No-op on platforms without a system back button. */
@Composable
public expect fun PlatformBackHandler(enabled: Boolean = true, onBack: () -> Unit)
