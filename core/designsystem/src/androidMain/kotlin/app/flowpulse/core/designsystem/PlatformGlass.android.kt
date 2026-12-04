package app.flowpulse.core.designsystem

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.ContentObserver
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext

private fun readAndroidGlassSupport(context: Context): PlatformGlassSupport {
    val animScale = runCatching {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
    }.getOrDefault(1f)
    val batterySaver = (context.getSystemService(Context.POWER_SERVICE) as? PowerManager)?.isPowerSaveMode == true
    return PlatformGlassSupport(
        blurSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S, // RenderEffect blur: API 31
        lensSupported = lensRenderingSupported(),                        // AGSL shader: API 33
        reduceMotion = animScale == 0f || batterySaver,
        reduceTransparency = false, // Android has no system setting; user toggle only
    )
}

/** Dynamically observes Battery Saver and OS animation scale so motion reacts live (plan §14 Phase 10). */
@Composable
public actual fun rememberPlatformGlassSupport(): PlatformGlassSupport {
    val context = LocalContext.current
    var support by remember(context) { mutableStateOf(readAndroidGlassSupport(context)) }
    DisposableEffect(context) {
        val powerReceiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context, intent: Intent) {
                support = readAndroidGlassSupport(context)
            }
        }
        val animObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                support = readAndroidGlassSupport(context)
            }
        }
        runCatching {
            val filter = IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.registerReceiver(powerReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                @Suppress("UnspecifiedRegisterReceiverFlag")
                context.registerReceiver(powerReceiver, filter)
            }
        }
        runCatching {
            context.contentResolver.registerContentObserver(
                Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE),
                false,
                animObserver,
            )
        }
        onDispose {
            runCatching { context.unregisterReceiver(powerReceiver) }
            runCatching { context.contentResolver.unregisterContentObserver(animObserver) }
        }
    }
    return support
}
