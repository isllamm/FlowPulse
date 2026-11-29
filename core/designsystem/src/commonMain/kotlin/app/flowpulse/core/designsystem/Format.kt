package app.flowpulse.core.designsystem

import kotlin.math.roundToInt

/** "1.25 L". TODO: oz option from user settings. */
public fun formatLiters(ml: Int): String {
    val hundredths = (ml / 10.0).roundToInt()
    return "${hundredths / 100}.${(hundredths % 100).toString().padStart(2, '0')} L"
}

/** "250 ml" below 1 L, otherwise liters. */
public fun formatVolume(ml: Int): String = if (ml < 1000) "$ml ml" else formatLiters(ml)

public fun formatHm(hour: Int, minute: Int): String =
    "${hour.toString().padStart(2, '0')}:${minute.toString().padStart(2, '0')}"
