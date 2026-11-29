package app.flowpulse.androidwidgets

import android.content.Context
import android.content.res.Configuration
import java.util.Locale

/**
 * Widgets and notifications are built outside the app UI, with the phone's language.
 * This gives a Context in the app's language instead (Egyptian Arabic by default).
 */
internal fun Context.inLanguage(tag: String): Context {
    val locale = Locale.forLanguageTag(tag)
    val config = Configuration(resources.configuration).apply {
        setLocale(locale)
        setLayoutDirection(locale)
    }
    return createConfigurationContext(config)
}

/** "1.25 L" / "1.25 لتر" (digits stay 0-9, like the app). */
internal fun liters(ml: Int, tag: String): String =
    "%.2f %s".format(Locale.ROOT, ml / 1000.0, if (tag.startsWith("ar")) "لتر" else "L")
