package app.flowpulse.core.designsystem

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable

@Composable
public actual fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit) {
    BackHandler(enabled = enabled, onBack = onBack)
}
