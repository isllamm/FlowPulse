package app.flowpulse.core.designsystem.component

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlin.time.TimeSource
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import app.flowpulse.core.designsystem.LiquidGlass

/**
 * Slow drifting light orbs behind the glass. This is the water look that Liquid Glass blurs and bends:
 * record it with [liquidBackdropSource].
 * Reduce Transparency: flat gradient only. Reduce Motion: orbs stay still.
 */
@Composable
public fun CausticBackdrop(modifier: Modifier = Modifier) {
    val c = LiquidGlass.colors
    val p = LiquidGlass.prefs
    // Battery: every glass control re-draws when this backdrop changes. The drift is very slow
    // (26 s per cycle), so 4 updates per second look identical to 60 fps at a fraction of the cost.
    val animate = !p.reduceMotion && !p.reduceTransparency
    var drift by remember { mutableFloatStateOf(0.5f) }
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(animate, lifecycleOwner) {
        if (!animate) { drift = 0.5f; return@LaunchedEffect }
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            val start = TimeSource.Monotonic.markNow()
            while (true) {
                val t = (start.elapsedNow().inWholeMilliseconds % 52_000L) / 26_000f // 0..2
                drift = if (t <= 1f) t else 2f - t                                     // ping-pong
                delay(1_000)
            }
        }
    }
    // Offscreen: the GPU keeps the finished picture as a texture and redraws it only when `drift` changes
    // (4 times a second), instead of shading three full-screen gradients again on every frame.
    Canvas(modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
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
