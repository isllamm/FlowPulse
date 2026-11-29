package app.flowpulse.core.designsystem

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import dev.chrisbanes.haze.HazeState

public enum class ThemeChoice { System, Light, Dark }

/** Rendering switches. OS settings OR user toggles. */
@Immutable
public data class GlassPrefs(
    val reduceTransparency: Boolean = false,
    val reduceMotion: Boolean = false,
    val blurSupported: Boolean = true,
)

public val LocalWaterGlassColors: androidx.compose.runtime.ProvidableCompositionLocal<WaterGlassColors> =
    staticCompositionLocalOf { CrystalDaylight }
public val LocalGlassPrefs: androidx.compose.runtime.ProvidableCompositionLocal<GlassPrefs> =
    staticCompositionLocalOf { GlassPrefs() }
public val LocalHazeState: androidx.compose.runtime.ProvidableCompositionLocal<HazeState?> =
    staticCompositionLocalOf { null }

public object WaterGlass {
    public val colors: WaterGlassColors @Composable get() = LocalWaterGlassColors.current
    public val prefs: GlassPrefs @Composable get() = LocalGlassPrefs.current
}

/** Type scale from design-guide.md §4. System font, so Dynamic Type / font scale work. */
public val WaterGlassTypography: Typography = Typography(
    displayLarge = TextStyle(fontSize = 44.sp, lineHeight = 48.sp, fontWeight = FontWeight.SemiBold),
    titleLarge = TextStyle(fontSize = 24.sp, lineHeight = 30.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 15.sp, lineHeight = 21.sp),
    bodyMedium = TextStyle(fontSize = 13.sp, lineHeight = 18.sp),
    labelLarge = TextStyle(fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium),
    labelMedium = TextStyle(fontSize = 12.sp, lineHeight = 16.sp),
)

/** Tabular figures so numbers don't jump while animating. */
public val TextStyle.tabular: TextStyle get() = copy(fontFeatureSettings = "tnum")

@Composable
public fun WaterGlassTheme(
    choice: ThemeChoice = ThemeChoice.System,
    userReduceTransparency: Boolean = false,
    userReduceMotion: Boolean = false,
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
    )
    val scheme = if (dark) {
        darkColorScheme(
            primary = c.accent, onPrimary = c.onAccent, background = c.bgTop, onBackground = c.textPrimary,
            surface = c.glassSolid, onSurface = c.textPrimary, onSurfaceVariant = c.textSecondary,
            tertiary = c.boundary, surfaceContainer = c.glassSolid, surfaceContainerHigh = c.glassSolid,
            inverseSurface = c.textPrimary, inverseOnSurface = c.bgTop, inversePrimary = c.bgTop,
        )
    } else {
        lightColorScheme(
            primary = c.accent, onPrimary = c.onAccent, background = c.bgTop, onBackground = c.textPrimary,
            surface = c.glassSolid, onSurface = c.textPrimary, onSurfaceVariant = c.textSecondary,
            tertiary = c.boundary, surfaceContainer = c.glassSolid, surfaceContainerHigh = c.glassSolid,
            inverseSurface = c.textPrimary, inverseOnSurface = c.bgTop, inversePrimary = c.waterTop,
        )
    }
    CompositionLocalProvider(LocalWaterGlassColors provides c, LocalGlassPrefs provides prefs) {
        MaterialTheme(colorScheme = scheme, typography = WaterGlassTypography, content = content)
    }
}

/** Forces the eyes-free palette for the ritual player. */
@Composable
public fun EyesFreeTheme(content: @Composable () -> Unit) {
    CompositionLocalProvider(
        LocalWaterGlassColors provides EyesFree,
        LocalGlassPrefs provides LocalGlassPrefs.current.copy(reduceTransparency = true),
        content = content,
    )
}

@Immutable
public data class PlatformGlassSupport(
    val blurSupported: Boolean,
    val reduceMotion: Boolean,
    val reduceTransparency: Boolean,
)

/** Reads OS accessibility settings and blur support. */
@Composable
public expect fun rememberPlatformGlassSupport(): PlatformGlassSupport
