package app.flowpulse.core.platform

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import app.flowpulse.core.domain.port.HapticsPort
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.Module
import org.koin.dsl.module

public actual fun platformFeedbackModule(): Module = module {
    single<HapticsPort> { AndroidHaptics(androidContext()) }
}

internal class AndroidHaptics(context: Context) : HapticsPort {
    private val vibrator: Vibrator? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }

    override fun light() = vibrate(VibrationEffect.EFFECT_TICK, 12)
    override fun success() = vibrate(VibrationEffect.EFFECT_DOUBLE_CLICK, 30)

    private fun vibrate(predefined: Int, fallbackMs: Long) {
        val v = vibrator ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) v.vibrate(VibrationEffect.createPredefined(predefined))
            else v.vibrate(VibrationEffect.createOneShot(fallbackMs, VibrationEffect.DEFAULT_AMPLITUDE))
        }
    }
}
