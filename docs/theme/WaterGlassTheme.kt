// :core:designsystem — commonMain
// SKETCH: not compiled yet. Check Haze API names against the version you pin.
package app.flowpulse.core.designsystem

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect

// ---------- Tokens ----------

@Immutable
public data class WaterGlassColors(
    val bgTop: Color,
    val bgBottom: Color,
    val causticAqua: Color,
    val causticCerulean: Color,
    val causticSeafoam: Color,
    val glassFill: Color,
    val glassFillStrong: Color,
    val glassSolid: Color,
    val glassRimTop: Color,
    val glassRimEdge: Color,
    val shadow: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val accent: Color,
    val onAccent: Color,
    val boundary: Color,
    val due: Color,
    val waterTop: Color,
    val waterBottom: Color,
    val isDark: Boolean,
)

public val CrystalDaylight: WaterGlassColors = WaterGlassColors(
    bgTop = Color(0xFFF2FAFD),
    bgBottom = Color(0xFFDDF1F9),
    causticAqua = Color(0xFF7DD3FC).copy(alpha = 0.55f),
    causticCerulean = Color(0xFF38BDF8).copy(alpha = 0.40f),
    causticSeafoam = Color(0xFF5EEAD4).copy(alpha = 0.45f),
    glassFill = Color.White.copy(alpha = 0.62f),
    glassFillStrong = Color.White.copy(alpha = 0.82f),
    glassSolid = Color(0xFFF7FCFD),
    glassRimTop = Color.White.copy(alpha = 0.85f),
    glassRimEdge = Color(0xFF0284C7).copy(alpha = 0.14f),
    shadow = Color(0xFF0C4A6E).copy(alpha = 0.12f),
    textPrimary = Color(0xFF0B2533),
    textSecondary = Color(0xFF3B5868),
    accent = Color(0xFF075985),
    onAccent = Color.White,
    boundary = Color(0xFF115E59),
    due = Color(0xFF92400E),
    waterTop = Color(0xFF0EA5E9),
    waterBottom = Color(0xFF0369A1),
    isDark = false,
)

public val AbyssalGlass: WaterGlassColors = WaterGlassColors(
    bgTop = Color(0xFF031520),
    bgBottom = Color(0xFF062636),
    causticAqua = Color(0xFF0EA5E9).copy(alpha = 0.35f),
    causticCerulean = Color(0xFF0369A1).copy(alpha = 0.45f),
    causticSeafoam = Color(0xFF14B8A6).copy(alpha = 0.30f),
    glassFill = Color(0xFF0C2A3A).copy(alpha = 0.62f),
    glassFillStrong = Color(0xFF0C2A3A).copy(alpha = 0.86f),
    glassSolid = Color(0xFF0A2331),
    glassRimTop = Color.White.copy(alpha = 0.18f),
    glassRimEdge = Color(0xFF7DD3FC).copy(alpha = 0.16f),
    shadow = Color.Black.copy(alpha = 0.40f),
    textPrimary = Color(0xFFE6F6FC),
    textSecondary = Color(0xFF9CC3D3),
    accent = Color(0xFF38BDF8),
    onAccent = Color(0xFF031520),
    boundary = Color(0xFF2DD4BF),
    due = Color(0xFFFBBF24),
    waterTop = Color(0xFF38BDF8),
    waterBottom = Color(0xFF0284C7),
    isDark = true,
)

public object WaterGlassShapes {
    public val card: Shape = RoundedCornerShape(24.dp)
    public val sheet: Shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)
    public val button: Shape = RoundedCornerShape(16.dp)
    public val pill: Shape = RoundedCornerShape(percent = 50)
}

public object WaterGlassSpacing {
    public val xs = 4.dp; public val s = 8.dp; public val m = 12.dp
    public val l = 16.dp; public val xl = 20.dp; public val xxl = 24.dp; public val xxxl = 32.dp
    public val screenMargin = 20.dp
}

public object WaterGlassMotion {
    public fun <T> gentle() = spring<T>(dampingRatio = 0.75f, stiffness = Spring.StiffnessLow)
    public fun <T> snappy() = spring<T>(dampingRatio = 0.85f, stiffness = Spring.StiffnessMedium)
    public const val WAVE_OMEGA_FOCUS: Float = 0.6f      // rad/s, deep focus
    public const val WAVE_OMEGA_BOUNDARY: Float = 1.6f   // rad/s, break open
}

// ---------- Settings that change rendering ----------

public enum class ThemeMode { System, Light, Dark }

@Immutable
public data class GlassPrefs(
    val reduceTransparency: Boolean = false,   // from OS setting OR user toggle
    val reduceMotion: Boolean = false,         // from OS setting OR user toggle
    val blurSupported: Boolean = true,         // false on Android < 12
)

public val LocalWaterGlassColors = staticCompositionLocalOf { CrystalDaylight }
public val LocalGlassPrefs = staticCompositionLocalOf { GlassPrefs() }

public object WaterGlass {
    public val colors: WaterGlassColors @Composable get() = LocalWaterGlassColors.current
    public val prefs: GlassPrefs @Composable get() = LocalGlassPrefs.current
}

// ---------- Theme ----------

@Composable
public fun WaterGlassTheme(
    mode: ThemeMode = ThemeMode.System,       // first launch = System
    prefs: GlassPrefs = GlassPrefs(),
    content: @Composable () -> Unit,
) {
    val dark = when (mode) {
        ThemeMode.System -> isSystemInDarkTheme()
        ThemeMode.Light -> false
        ThemeMode.Dark -> true
    }
    val c = if (dark) AbyssalGlass else CrystalDaylight

    // Map to Material 3 so stock components (dialogs, text fields) match.
    val scheme = if (dark) {
        darkColorScheme(primary = c.accent, onPrimary = c.onAccent, background = c.bgTop,
            surface = c.glassSolid, onSurface = c.textPrimary, onSurfaceVariant = c.textSecondary,
            tertiary = c.boundary)
    } else {
        lightColorScheme(primary = c.accent, onPrimary = c.onAccent, background = c.bgTop,
            surface = c.glassSolid, onSurface = c.textPrimary, onSurfaceVariant = c.textSecondary,
            tertiary = c.boundary)
    }

    CompositionLocalProvider(LocalWaterGlassColors provides c, LocalGlassPrefs provides prefs) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}

// ---------- Glass surface ----------

/**
 * Frosted glass panel.
 * - Normal: backdrop blur (Haze) + translucent fill + rim.
 * - Reduce Transparency / no blur support: solid fill + rim. Same size and shape.
 * Put `Modifier.hazeSource(hazeState)` on the CausticBackdrop behind it.
 */
@Composable
public fun Modifier.waterGlass(
    hazeState: HazeState,
    shape: Shape = WaterGlassShapes.card,
    strong: Boolean = false,
): Modifier {
    val c = WaterGlass.colors
    val p = WaterGlass.prefs
    val fill = if (strong) c.glassFillStrong else c.glassFill
    val rim = Brush.verticalGradient(0f to c.glassRimTop, 0.4f to Color.Transparent)

    val base = this
        .shadow(elevation = 12.dp, shape = shape, ambientColor = c.shadow, spotColor = c.shadow)
        .clip(shape)

    val surface = if (p.reduceTransparency || !p.blurSupported) {
        base.background(c.glassSolid, shape)
    } else {
        base.hazeEffect(
            state = hazeState,
            style = HazeStyle(
                backgroundColor = c.bgTop,
                tints = listOf(HazeTint(fill)),
                blurRadius = 22.dp,
                noiseFactor = 0.04f,
            ),
        )
    }
    return surface
        .border(1.dp, rim, shape)                 // top highlight
        .border(1.dp, c.glassRimEdge, shape)      // edge
}
