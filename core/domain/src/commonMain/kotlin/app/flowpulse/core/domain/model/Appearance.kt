package app.flowpulse.core.domain.model

public enum class ThemeMode { System, Light, Dark }

public data class AppearancePrefs(
    val themeMode: ThemeMode = ThemeMode.System,
    val reduceTransparency: Boolean = false,
    val reduceMotion: Boolean = false,
    val onboardingDone: Boolean = false,
    /** Live Activity / Lock Screen notification during work hours (plan §7). */
    val lockScreenGlance: Boolean = true,
)
