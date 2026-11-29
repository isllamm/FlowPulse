package app.flowpulse.core.designsystem

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp

/** Colors from docs/design-guide.md §2. Every text color is checked for 4.5:1 on glass. */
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
    val shimmer: Color,
    val due: Color,
    val waterTop: Color,
    val waterBottom: Color,
    val track: Color,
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
    shimmer = Color(0xFF2DD4BF),
    due = Color(0xFF92400E),
    waterTop = Color(0xFF0EA5E9),
    waterBottom = Color(0xFF0369A1),
    track = Color(0xFF0B2533).copy(alpha = 0.10f),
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
    shimmer = Color(0xFF2DD4BF),
    due = Color(0xFFFBBF24),
    waterTop = Color(0xFF38BDF8),
    waterBottom = Color(0xFF0284C7),
    track = Color(0xFFE6F6FC).copy(alpha = 0.12f),
    isDark = true,
)

/** Always dark, dim, no blur. Used by the ritual player. */
public val EyesFree: WaterGlassColors = AbyssalGlass.copy(
    bgTop = Color(0xFF010B11),
    bgBottom = Color(0xFF010B11),
    textPrimary = Color(0xFFCFEFFA),
    textSecondary = Color(0xFF8FB9CA),
)

public object WaterGlassShapes {
    public val card: Shape = RoundedCornerShape(24.dp)
    public val sheet: Shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)
    public val button: Shape = RoundedCornerShape(16.dp)
    public val pill: Shape = RoundedCornerShape(percent = 50)
}

public object WaterGlassSpacing {
    public val xs: androidx.compose.ui.unit.Dp = 4.dp
    public val s: androidx.compose.ui.unit.Dp = 8.dp
    public val m: androidx.compose.ui.unit.Dp = 12.dp
    public val l: androidx.compose.ui.unit.Dp = 16.dp
    public val xl: androidx.compose.ui.unit.Dp = 20.dp
    public val xxl: androidx.compose.ui.unit.Dp = 24.dp
    public val screenMargin: androidx.compose.ui.unit.Dp = 20.dp
    public val minTouch: androidx.compose.ui.unit.Dp = 48.dp
}

public object WaterGlassMotion {
    public fun <T> gentle(): SpringSpec<T> = spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessLow)
    public fun <T> snappy(): SpringSpec<T> = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMedium)
    public const val WAVE_OMEGA_FOCUS: Float = 0.6f
    public const val WAVE_OMEGA_BOUNDARY: Float = 1.6f
}
