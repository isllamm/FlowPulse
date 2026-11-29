package app.flowpulse.core.designsystem

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.math.roundToInt

/**
 * Unit labels for the current app language ("L"/"ml" or "لتر"/"مل"), backed by Compose state.
 * Digits stay Western (0-9): tabular, and what Egyptian apps commonly use.
 */
public object VolumeUnits {
    public var liter: String by mutableStateOf("L"); private set
    public var milliliter: String by mutableStateOf("ml"); private set

    public fun use(languageTag: String) {
        val arabic = languageTag.startsWith("ar")
        liter = if (arabic) "لتر" else "L"
        milliliter = if (arabic) "مل" else "ml"
    }
}

/** "1.25 L" / "1.25 لتر". */
public fun formatLiters(ml: Int): String {
    val hundredths = (ml / 10.0).roundToInt()
    return "${hundredths / 100}.${(hundredths % 100).toString().padStart(2, '0')} ${VolumeUnits.liter}"
}

/** "250 ml" below 1 L, otherwise liters. */
public fun formatVolume(ml: Int): String = if (ml < 1000) "$ml ${VolumeUnits.milliliter}" else formatLiters(ml)

public fun formatHm(hour: Int, minute: Int): String =
    "${hour.toString().padStart(2, '0')}:${minute.toString().padStart(2, '0')}"
