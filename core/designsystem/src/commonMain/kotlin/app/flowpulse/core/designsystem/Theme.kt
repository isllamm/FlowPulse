package app.flowpulse.core.designsystem

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

public enum class ThemeChoice { System, Light, Dark }

/** Rendering switches. OS settings OR user toggles. */
@Immutable
public data class GlassPrefs(
    val reduceTransparency: Boolean = false,
    val reduceMotion: Boolean = false,
    /** The phone can blur a layer (Android 12+, iOS). */
    val blurSupported: Boolean = true,
    /** The phone can run the bending shader (Android 13+, iOS). Implies [blurSupported]. */
    val lensSupported: Boolean = true,
)

public val LocalLiquidGlassColors: androidx.compose.runtime.ProvidableCompositionLocal<LiquidGlassColors> =
    staticCompositionLocalOf { CrystalDaylight }
public val LocalGlassPrefs: androidx.compose.runtime.ProvidableCompositionLocal<GlassPrefs> =
    staticCompositionLocalOf { GlassPrefs() }

public object LiquidGlass {
    public val colors: LiquidGlassColors @Composable get() = LocalLiquidGlassColors.current
    public val prefs: GlassPrefs @Composable get() = LocalGlassPrefs.current
}

/**
 * Type scale from design-guide.md §4, in [fontFamily]. Sizes do not depend on the font, so Dynamic Type /
 * font scale keep working. Every Material 3 slot gets the family, so stock components match too.
 */
public fun liquidGlassTypography(fontFamily: FontFamily = FontFamily.Default): Typography =
    Typography(
        displayLarge = TextStyle(fontSize = 44.sp, lineHeight = 48.sp, fontWeight = FontWeight.SemiBold),
        titleLarge = TextStyle(fontSize = 24.sp, lineHeight = 30.sp, fontWeight = FontWeight.SemiBold),
        titleMedium = TextStyle(fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold),
        bodyLarge = TextStyle(fontSize = 15.sp, lineHeight = 21.sp),
        bodyMedium = TextStyle(fontSize = 13.sp, lineHeight = 18.sp),
        labelLarge = TextStyle(fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium),
        labelMedium = TextStyle(fontSize = 12.sp, lineHeight = 16.sp),
    ).withFontFamily(fontFamily)

/** Puts [family] on all 15 standard Material 3 text styles. */
internal fun Typography.withFontFamily(family: FontFamily): Typography = copy(
    displayLarge = displayLarge.copy(fontFamily = family),
    displayMedium = displayMedium.copy(fontFamily = family),
    displaySmall = displaySmall.copy(fontFamily = family),
    headlineLarge = headlineLarge.copy(fontFamily = family),
    headlineMedium = headlineMedium.copy(fontFamily = family),
    headlineSmall = headlineSmall.copy(fontFamily = family),
    titleLarge = titleLarge.copy(fontFamily = family),
    titleMedium = titleMedium.copy(fontFamily = family),
    titleSmall = titleSmall.copy(fontFamily = family),
    bodyLarge = bodyLarge.copy(fontFamily = family),
    bodyMedium = bodyMedium.copy(fontFamily = family),
    bodySmall = bodySmall.copy(fontFamily = family),
    labelLarge = labelLarge.copy(fontFamily = family),
    labelMedium = labelMedium.copy(fontFamily = family),
    labelSmall = labelSmall.copy(fontFamily = family),
)

/** Tabular figures so numbers don't jump while animating. */
public val TextStyle.tabular: TextStyle get() = copy(fontFeatureSettings = "tnum")

@Composable
public fun LiquidGlassTheme(
    choice: ThemeChoice = ThemeChoice.System,
    userReduceTransparency: Boolean = false,
    userReduceMotion: Boolean = false,
    /** The app language ("ar" or "en"). It picks the font family for all text. */
    languageTag: String = "ar",
    content: @Composable () -> Unit,
) {
    val dark = when (choice) {
        ThemeChoice.System -> isSystemInDarkTheme()
        ThemeChoice.Light -> false
        ThemeChoice.Dark -> true
    }
    val c = if (dark) AbyssalGlass else CrystalDaylight
    val platform = rememberPlatformGlassSupport()
    val prefs = GlassPrefs(
        reduceTransparency = userReduceTransparency || platform.reduceTransparency,
        reduceMotion = userReduceMotion || platform.reduceMotion,
        blurSupported = platform.blurSupported,
        lensSupported = platform.lensSupported && platform.blurSupported,
    )
    val scheme = materialSchemeFor(c)
    val fonts = rememberAppFonts()
    val family = fonts.forLanguage(languageTag)
    val typography = remember(family) { liquidGlassTypography(family) }
    CompositionLocalProvider(
        LocalLiquidGlassColors provides c,
        LocalGlassPrefs provides prefs,
        LocalAppFonts provides fonts,
    ) {
        MaterialTheme(colorScheme = scheme, typography = typography) {
            // A Text() with no style of its own still gets the app font.
            CompositionLocalProvider(
                LocalTextStyle provides LocalTextStyle.current.merge(TextStyle(fontFamily = family)),
                content = content,
            )
        }
    }
}

/**
 * Maps every Material 3 role to a Liquid Glass token, so stock components
 * (sheets, dialogs, ripples, text fields) never fall back to the default purple palette.
 */
internal fun materialSchemeFor(c: LiquidGlassColors): androidx.compose.material3.ColorScheme {
    val base = if (c.isDark) darkColorScheme() else lightColorScheme()
    return base.copy(
        primary = c.accent, onPrimary = c.onAccent,
        primaryContainer = c.glassFillStrong, onPrimaryContainer = c.textPrimary,
        inversePrimary = c.waterTop,
        secondary = c.accent, onSecondary = c.onAccent,
        secondaryContainer = c.glassSolid, onSecondaryContainer = c.textPrimary,
        tertiary = c.boundary, onTertiary = c.onAccent,
        tertiaryContainer = c.glassSolid, onTertiaryContainer = c.boundary,
        background = c.bgTop, onBackground = c.textPrimary,
        surface = c.glassSolid, onSurface = c.textPrimary,
        surfaceVariant = c.track, onSurfaceVariant = c.textSecondary,
        surfaceTint = androidx.compose.ui.graphics.Color.Transparent,
        inverseSurface = c.textPrimary, inverseOnSurface = c.bgTop,
        outline = c.glassRimEdge, outlineVariant = c.track,
        surfaceBright = c.glassSolid, surfaceDim = c.bgBottom,
        surfaceContainerLowest = c.glassSolid, surfaceContainerLow = c.glassSolid,
        surfaceContainer = c.glassSolid, surfaceContainerHigh = c.glassSolid, surfaceContainerHighest = c.glassSolid,
        scrim = androidx.compose.ui.graphics.Color(0x591B1E1C),
    )
}

/** Forces the eyes-free palette for the ritual player. */
@Composable
public fun EyesFreeTheme(content: @Composable () -> Unit) {
    CompositionLocalProvider(
        LocalLiquidGlassColors provides EyesFree,
        LocalGlassPrefs provides LocalGlassPrefs.current.copy(reduceTransparency = true),
        content = content,
    )
}

@Immutable
public data class PlatformGlassSupport(
    val blurSupported: Boolean,
    val lensSupported: Boolean,
    val reduceMotion: Boolean,
    val reduceTransparency: Boolean,
)

/** Reads OS accessibility settings, blur support and bending-shader support. */
@Composable
public expect fun rememberPlatformGlassSupport(): PlatformGlassSupport
