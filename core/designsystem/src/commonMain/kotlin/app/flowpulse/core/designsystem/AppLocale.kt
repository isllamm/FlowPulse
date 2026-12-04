package app.flowpulse.core.designsystem

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ProvidedValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection

/**
 * In-app language override (Compose Multiplatform "custom app locale" pattern).
 * Lets the app run in Egyptian Arabic even when the phone is set to English.
 */
public expect object LocalAppLocale {
    public val current: String @Composable get
    @Composable public infix fun provides(value: String?): ProvidedValue<*>
}

private val LocalAppLocaleTag = staticCompositionLocalOf { "ar" }

/** Right-to-left languages. */
public fun isRtl(languageTag: String): Boolean = languageTag.substringBefore('-') in setOf("ar", "he", "fa", "ur")

/**
 * Provides the language, its layout direction and units, and recomposes in place when it changes.
 * Does NOT wrap [content] in `key(languageTag)` so NavController, open sheets and tab state survive
 * a live language switch.
 */
@Composable
public fun AppLanguageProvider(languageTag: String, content: @Composable () -> Unit) {
    VolumeUnits.use(languageTag)
    CompositionLocalProvider(
        LocalAppLocale provides languageTag,
        LocalAppLocaleTag provides languageTag,
        LocalLayoutDirection provides if (isRtl(languageTag)) LayoutDirection.Rtl else LayoutDirection.Ltr,
        content = content,
    )
}
