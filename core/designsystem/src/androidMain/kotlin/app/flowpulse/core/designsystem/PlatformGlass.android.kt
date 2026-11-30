package app.flowpulse.core.designsystem

import android.content.Context
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

@Composable
public actual fun rememberPlatformGlassSupport(): PlatformGlassSupport {
    val context = LocalContext.current
    return remember(context) {
        val animScale = Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        val batterySaver = (context.getSystemService(Context.POWER_SERVICE) as? PowerManager)?.isPowerSaveMode == true
        PlatformGlassSupport(
            blurSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S, // RenderEffect blur: API 31
            lensSupported = lensRenderingSupported(),                        // AGSL shader: API 33
            reduceMotion = animScale == 0f || batterySaver,
            reduceTransparency = false, // Android has no system setting; user toggle only
        )
    }
}
