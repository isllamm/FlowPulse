package app.flowpulse.core.designsystem

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ProvidedValue
import androidx.compose.runtime.staticCompositionLocalOf
import platform.Foundation.NSLocale
import platform.Foundation.NSUserDefaults
import platform.Foundation.preferredLanguages

public actual object LocalAppLocale {
    private const val LANG_KEY = "AppleLanguages"
    private val default = NSLocale.preferredLanguages.first() as String
    private val local = staticCompositionLocalOf { default }

    public actual val current: String
        @Composable get() = local.current

    @Composable
    public actual infix fun provides(value: String?): ProvidedValue<*> {
        val new = value ?: default
        if (value == null) NSUserDefaults.standardUserDefaults.removeObjectForKey(LANG_KEY)
        else NSUserDefaults.standardUserDefaults.setObject(listOf(new), LANG_KEY)
        return local.provides(new)
    }
}
