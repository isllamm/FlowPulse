package app.flowpulse.core.designsystem.component

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import app.flowpulse.core.designsystem.WaterGlass

/**
 * Slow drifting light orbs behind the glass. This is the Haze source.
 * Reduce Transparency: flat gradient only. Reduce Motion: orbs stay still.
 */
@Composable
public fun CausticBackdrop(modifier: Modifier = Modifier) {
    val c = WaterGlass.colors
    val p = WaterGlass.prefs
    val drift = if (p.reduceMotion || p.reduceTransparency) {
        0.5f
    } else {
        val t = rememberInfiniteTransition(label = "caustic")
        t.animateFloat(0f, 1f, infiniteRepeatable(tween(26_000, easing = LinearEasing), RepeatMode.Reverse), label = "drift").value
    }
    Canvas(modifier.fillMaxSize()) {
        drawRect(Brush.verticalGradient(listOf(c.bgTop, c.bgBottom)))
        if (p.reduceTransparency) return@Canvas
        fun orb(color: Color, cx: Float, cy: Float, r: Float) = drawCircle(
            brush = Brush.radialGradient(listOf(color, Color.Transparent), center = Offset(cx, cy), radius = r),
            radius = r, center = Offset(cx, cy),
        )
        val w = size.width; val h = size.height
        orb(c.causticAqua, w * (0.15f + 0.25f * drift), h * (0.18f + 0.06f * drift), w * 0.75f)
        orb(c.causticCerulean, w * (0.95f - 0.2f * drift), h * (0.55f - 0.08f * drift), w * 0.7f)
        orb(c.causticSeafoam, w * (0.3f + 0.15f * drift), h * (0.92f - 0.1f * drift), w * 0.6f)
    }
}
