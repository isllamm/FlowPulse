// :core:designsystem — token sketch for docs/design-guide.md
// REFERENCE ONLY: not compiled. The real code lives in :core:designsystem
//   Tokens.kt, Theme.kt, LensEffect.kt, component/Glass.kt, component/LiquidBackdrop.kt.
package app.flowpulse.core.designsystem

import androidx.compose.ui.graphics.Color

// ---------- Tokens (design-guide.md §2) ----------

public data class LiquidGlassColors(
    // Water visuals: the background that glass bends. Unchanged from the first design.
    val bgTop: Color, val bgBottom: Color,
    val causticAqua: Color, val causticCerulean: Color, val causticSeafoam: Color,
    // Glass (floating controls)
    val glassFill: Color,        // light veil over the bent backdrop
    val glassFillStrong: Color,  // strong veil, small backing pills
    val glassSolid: Color,       // Reduce Transparency / older phones
    val glassHighlight: Color,   // specular light on the lit edge
    val glassRimEdge: Color,     // hairline edge
    val glassShade: Color,       // soft lower inner shade
    val shadow: Color,
    // Calm surface (cards and rows that hold content)
    val surface: Color,
    // Text and status
    val textPrimary: Color, val textSecondary: Color,
    val accent: Color, val onAccent: Color,
    val boundary: Color, val due: Color,
    val waterTop: Color, val waterBottom: Color,
    val isDark: Boolean,
)

public val CrystalDaylight: LiquidGlassColors = TODO("see design-guide.md §2, light column")
public val AbyssalGlass: LiquidGlassColors = TODO("see design-guide.md §2, dark column")

// ---------- Rendering switches ----------

public data class GlassPrefs(
    val reduceTransparency: Boolean = false, // OS setting OR user toggle
    val reduceMotion: Boolean = false,       // OS setting OR user toggle
    val blurSupported: Boolean = true,       // Android 12+ (API 31), iOS
    val lensSupported: Boolean = true,       // Android 13+ (API 33, AGSL), iOS (SkSL)
)

// ---------- Glass materials (design-guide.md §3) ----------
// dp values. Blur frosts, band is the width of the bending rim, amount is how far the
// backdrop is pulled in at the very edge.
//
//              blur  band  amount  saturation
//   Clear        2    10     14        1.25     small glass (flat today: nothing to bend over the plain background)
//   Regular     10    14     20        1.35     dock, snackbar (the glass that bends)
//   Strong      16    16     22        1.20     text-heavy glass (settings sheet, flat)

// ---------- API (real signatures) ----------
//
// val backdrop = rememberLiquidBackdrop()
// Box(Modifier.liquidBackdropSource(backdrop)) { /* the whole screen: what glass can see */ }
// CompositionLocalProvider(LocalLiquidBackdrop provides backdrop) { /* dock and snackbar go here, OUTSIDE the box above */ }
//
// Modifier.liquidGlass(shape, material = GlassMaterial.Regular, elevation = 10.dp, tint = null, sampleBackdrop = true)
// Modifier.glassClickable(role, onClick)   // press swell 1.06x with a bouncy spring. Put it BEFORE liquidGlass()
// Modifier.surface(shape, elevation = 6.dp) // calm surface for content
// SurfaceCard { ... }                       // surface + turns the backdrop off for its children
