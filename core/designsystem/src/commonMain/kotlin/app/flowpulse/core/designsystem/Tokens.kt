package app.flowpulse.core.designsystem

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp

/**
 * Sage and sand palette (implementation_plan.md §14, Phase 6.5). Calm and matte.
 * Every text color is checked for 4.5:1 on the background and on surfaces.
 *
 * Two families:
 * - **surface**: flat matte cards, rows and buttons. Almost everything.
 * - **glass** (`glass*`): only the tab bar. A light veil over the bent content behind it plus a lit edge.
 */
@Immutable
public data class LiquidGlassColors(
    val bgTop: Color,
    val bgBottom: Color,
    val causticAqua: Color,
    val causticCerulean: Color,
    val causticSeafoam: Color,
    /** Light veil over the bent backdrop (Regular glass). */
    val glassFill: Color,
    /** Strong veil for text-heavy glass and for small backing pills. */
    val glassFillStrong: Color,
    /** Flat fill when Reduce Transparency is on or the phone cannot bend or blur. */
    val glassSolid: Color,
    /** Specular light on the lit edge (top-left and bottom-right). */
    val glassHighlight: Color,
    /** Hairline edge around glass. */
    val glassRimEdge: Color,
    /** Soft shade along the lower inner edge. Gives the glass volume. */
    val glassShade: Color,
    val shadow: Color,
    /** Calm surface for cards and rows. Content sits here, not on glass. */
    val surface: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val accent: Color,
    val onAccent: Color,
    val boundary: Color,
    val shimmer: Color,
    val due: Color,
    val waterTop: Color,
    val waterBottom: Color,
    val track: Color,
    val isDark: Boolean,
)

/** Sage and sand, light (Phase 6.5). Every text pair is checked for 4.5:1 on `bgTop` and `surface`. */
public val CrystalDaylight: LiquidGlassColors = LiquidGlassColors(
    bgTop = Color(0xFFF4F1EA),
    bgBottom = Color(0xFFF4F1EA),
    // No moving light any more: the background is one flat matte color.
    causticAqua = Color.Transparent,
    causticCerulean = Color.Transparent,
    causticSeafoam = Color.Transparent,
    // Liquid glass is only on the tab bar: a light veil over the bent content behind it.
    glassFill = Color(0xFFFBFAF6).copy(alpha = 0.30f),
    glassFillStrong = Color(0xFFFBFAF6).copy(alpha = 0.97f),
    glassSolid = Color(0xFFFBFAF6),
    glassHighlight = Color.White.copy(alpha = 0.95f),
    glassRimEdge = Color(0xFFE3DED3),
    glassShade = Color(0xFF2A2E2B).copy(alpha = 0.08f),
    shadow = Color(0xFF2A2E2B).copy(alpha = 0.10f),
    surface = Color(0xFFFBFAF6),
    textPrimary = Color(0xFF2A2E2B),
    textSecondary = Color(0xFF5E645F),
    accent = Color(0xFF56735F),
    onAccent = Color.White,
    boundary = Color(0xFF56735F),
    shimmer = Color(0xFF668893),
    due = Color(0xFF7D5F38),
    waterTop = Color(0xFF668893),
    waterBottom = Color(0xFF668893),
    track = Color(0xFFE3DED3),
    isDark = false,
)

/** Sage and sand, dark (Phase 6.5). */
public val AbyssalGlass: LiquidGlassColors = LiquidGlassColors(
    bgTop = Color(0xFF1B1E1C),
    bgBottom = Color(0xFF1B1E1C),
    causticAqua = Color.Transparent,
    causticCerulean = Color.Transparent,
    causticSeafoam = Color.Transparent,
    glassFill = Color(0xFF232725).copy(alpha = 0.35f),
    glassFillStrong = Color(0xFF232725).copy(alpha = 0.97f),
    glassSolid = Color(0xFF232725),
    glassHighlight = Color.White.copy(alpha = 0.30f),
    glassRimEdge = Color(0xFF2E3330),
    glassShade = Color.Black.copy(alpha = 0.30f),
    shadow = Color.Black.copy(alpha = 0.35f),
    surface = Color(0xFF232725),
    textPrimary = Color(0xFFE6E8E3),
    textSecondary = Color(0xFFA3AAA4),
    accent = Color(0xFF93B3A1),
    onAccent = Color(0xFF1B1E1C),
    boundary = Color(0xFF93B3A1),
    shimmer = Color(0xFF8FAAB3),
    due = Color(0xFFC9A574),
    waterTop = Color(0xFF8FAAB3),
    waterBottom = Color(0xFF8FAAB3),
    track = Color(0xFF2E3330),
    isDark = true,
)

/** Always dark, dim, no blur. Used by the ritual player. */
public val EyesFree: LiquidGlassColors = AbyssalGlass.copy(
    bgTop = Color(0xFF141614),
    bgBottom = Color(0xFF141614),
    textPrimary = Color(0xFFDDE2DC),
    textSecondary = Color(0xFFA3AAA4),
)

public object LiquidGlassShapes {
    public val card: Shape = RoundedCornerShape(20.dp)
    public val sheet: Shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)
    public val button: Shape = RoundedCornerShape(14.dp)
    public val pill: Shape = RoundedCornerShape(percent = 50)
}

public object LiquidGlassSpacing {
    public val xs: androidx.compose.ui.unit.Dp = 4.dp
    public val s: androidx.compose.ui.unit.Dp = 8.dp
    public val m: androidx.compose.ui.unit.Dp = 12.dp
    public val l: androidx.compose.ui.unit.Dp = 16.dp
    public val xl: androidx.compose.ui.unit.Dp = 20.dp
    public val xxl: androidx.compose.ui.unit.Dp = 24.dp
    public val screenMargin: androidx.compose.ui.unit.Dp = 20.dp
    public val minTouch: androidx.compose.ui.unit.Dp = 48.dp
}

public object LiquidGlassMotion {
    public fun <T> gentle(): SpringSpec<T> = spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessLow)
    public fun <T> snappy(): SpringSpec<T> = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMedium)
    /** Press feedback on glass: a quick, slightly bouncy swell. */
    public fun <T> bouncy(): SpringSpec<T> = spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMedium)
    /** Calm press feedback for matte controls: a small, quick dip. */
    public fun <T> press(): SpringSpec<T> = spring(dampingRatio = 1f, stiffness = Spring.StiffnessMediumLow)
    public const val WAVE_OMEGA_FOCUS: Float = 0.6f
    public const val WAVE_OMEGA_BOUNDARY: Float = 1.6f
}
