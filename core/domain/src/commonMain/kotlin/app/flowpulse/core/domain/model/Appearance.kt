package app.flowpulse.core.domain.model

public enum class ThemeMode { System, Light, Dark }

/** App language. Egyptian Arabic is the main language (right-to-left); English is the second. */
public enum class AppLanguage(public val tag: String) { Arabic("ar"), English("en") }

public data class AppearancePrefs(
    val themeMode: ThemeMode = ThemeMode.System,
    val reduceTransparency: Boolean = false,
    val reduceMotion: Boolean = false,
    val onboardingDone: Boolean = false,
    /** Live Activity / Lock Screen notification during work hours (plan §7). */
    val lockScreenGlance: Boolean = true,
    /** Local "break due" notifications while the app is closed. */
    val breakNudges: Boolean = true,
    /** Android only: break reminders play their chime at alarm volume, so they sound in silent or vibrate mode. */
    val soundOnSilent: Boolean = false,
    /** Silence nudges during on-device calendar meetings and open a boundary when they end (plan §2, §5). */
    val calendarShield: Boolean = false,
    /** Write water logs to Apple Health / Health Connect (plan §5, MVP water only). */
    val healthSync: Boolean = false,
    val language: AppLanguage = AppLanguage.Arabic,
)
