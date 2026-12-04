package app.flowpulse.core.designsystem

import android.annotation.SuppressLint
import android.content.res.Configuration
import android.os.LocaleList
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ProvidedValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import java.util.Locale

public actual object LocalAppLocale {
    private var default: Locale? = null

    public actual val current: String
        @Composable get() = Locale.getDefault().toLanguageTag()

    @SuppressLint("AppBundleLocaleChanges")
    @Composable
    public actual infix fun provides(value: String?): ProvidedValue<*> {
        val configuration = Configuration(LocalConfiguration.current)
        if (default == null) default = Locale.getDefault()
        val locale = value?.let(Locale::forLanguageTag) ?: default!!
        Locale.setDefault(locale)
        LocaleList.setDefault(LocaleList(locale))
        configuration.setLocale(locale)
        val resources = LocalContext.current.resources
        @Suppress("DEPRECATION")
        resources.updateConfiguration(configuration, resources.displayMetrics)
        return LocalConfiguration.provides(configuration)
    }
}
