package app.flowpulse.core.designsystem

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import app.flowpulse.core.designsystem.resources.Res
import app.flowpulse.core.designsystem.resources.ibm_plex_sans_arabic_light
import app.flowpulse.core.designsystem.resources.ibm_plex_sans_arabic_medium
import app.flowpulse.core.designsystem.resources.ibm_plex_sans_arabic_regular
import app.flowpulse.core.designsystem.resources.ibm_plex_sans_arabic_semi_bold
import app.flowpulse.core.designsystem.resources.space_grotesk_light
import app.flowpulse.core.designsystem.resources.space_grotesk_medium
import app.flowpulse.core.designsystem.resources.space_grotesk_regular
import app.flowpulse.core.designsystem.resources.space_grotesk_semi_bold
import org.jetbrains.compose.resources.Font

/**
 * The two font families of the app (design-guide.md §4). The app language picks one for ALL text:
 * - Arabic mode: IBM Plex Sans Arabic. It also has Latin letters and digits, so words like FlowPulse and
 *   numbers inside Arabic sentences stay in the same family.
 * - English mode: Space Grotesk.
 *
 * Four weights each: Light 300, Regular 400, Medium 500, SemiBold 600. Both are open-license (SIL OFL)
 * fonts, see docs/licenses. A glyph a font lacks falls back to the system font.
 */
@Immutable
public data class AppFonts(val arabic: FontFamily, val english: FontFamily) {
    /** The family for an app language tag such as "ar" or "en". */
    public fun forLanguage(languageTag: String): FontFamily = if (isArabic(languageTag)) arabic else english
}

/** Arabic is the main language: anything that starts with "ar" is Arabic. */
internal fun isArabic(languageTag: String): Boolean = languageTag.startsWith("ar", ignoreCase = true)

public val LocalAppFonts: ProvidableCompositionLocal<AppFonts> =
    staticCompositionLocalOf { AppFonts(arabic = FontFamily.Default, english = FontFamily.Default) }

/** Loads both families from the font resources. Until a file has loaded, the system font shows. */
@Composable
public fun rememberAppFonts(): AppFonts {
    val arabicLight = Font(Res.font.ibm_plex_sans_arabic_light, FontWeight.Light)
    val arabicRegular = Font(Res.font.ibm_plex_sans_arabic_regular, FontWeight.Normal)
    val arabicMedium = Font(Res.font.ibm_plex_sans_arabic_medium, FontWeight.Medium)
    val arabicSemiBold = Font(Res.font.ibm_plex_sans_arabic_semi_bold, FontWeight.SemiBold)
    val englishLight = Font(Res.font.space_grotesk_light, FontWeight.Light)
    val englishRegular = Font(Res.font.space_grotesk_regular, FontWeight.Normal)
    val englishMedium = Font(Res.font.space_grotesk_medium, FontWeight.Medium)
    val englishSemiBold = Font(Res.font.space_grotesk_semi_bold, FontWeight.SemiBold)
    return remember(
        arabicLight, arabicRegular, arabicMedium, arabicSemiBold,
        englishLight, englishRegular, englishMedium, englishSemiBold,
    ) {
        AppFonts(
            arabic = FontFamily(arabicLight, arabicRegular, arabicMedium, arabicSemiBold),
            english = FontFamily(englishLight, englishRegular, englishMedium, englishSemiBold),
        )
    }
}
