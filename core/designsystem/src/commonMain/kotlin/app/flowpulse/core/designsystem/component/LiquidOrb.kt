package app.flowpulse.core.designsystem.component

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import app.flowpulse.core.designsystem.LiquidGlass
import app.flowpulse.core.designsystem.LiquidGlassMotion
import kotlin.math.cos
import kotlin.math.sin

/**
 * The Flow orb: liquid level = readiness (0..1).
 * y(x,t) = h + A1·sin(k1·x + ω1·t) + A2·cos(k2·x − ω2·t)
 * Waves slow in focus, speed up and shimmer when a boundary is open. Static when Reduce Motion is on.
 * The number is always shown as text by the caller; the orb is decorative.
 */
@Composable
public fun LiquidOrb(
    level: Float,
    boundaryOpen: Boolean,
    modifier: Modifier = Modifier,
    swellKey: Any? = null,
) {
    val c = LiquidGlass.colors
    val reduceMotion = LiquidGlass.prefs.reduceMotion
    val animatedLevel by animateFloatAsState(level.coerceIn(0f, 1f), LiquidGlassMotion.gentle(), label = "level")
    val amp = remember { Animatable(1f) }
    LaunchedEffect(swellKey) {
        if (swellKey != null && !reduceMotion) {
            amp.snapTo(2.6f); amp.animateTo(1f, LiquidGlassMotion.gentle())
        }
    }
    val time = remember { mutableFloatStateOf(0f) }
    val omega = if (boundaryOpen) LiquidGlassMotion.WAVE_OMEGA_BOUNDARY else LiquidGlassMotion.WAVE_OMEGA_FOCUS
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(reduceMotion, omega, lifecycleOwner) {
        if (reduceMotion) return@LaunchedEffect
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            var last = withFrameNanos { it }
            while (true) {
                withFrameNanos { now ->
                    time.floatValue += (now - last) / 1_000_000_000f * omega
                    last = now
                }
            }
        }
    }

    Canvas(modifier) {
        val r = size.minDimension / 2f - 4f
        val center = Offset(size.width / 2f, size.height / 2f)
        val circle = Path().apply { addOval(androidx.compose.ui.geometry.Rect(center, r)) }
        val t = time.floatValue
        val a = if (reduceMotion) 0f else 9f * amp.value * (size.minDimension / 250f)
        val h = center.y + r - animatedLevel * 2f * r

        clipPath(circle) {
            drawRect(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.30f), Color.White.copy(alpha = 0.05f)), center = Offset(size.width * 0.35f, size.height * 0.3f), radius = r * 1.4f))
            drawWave(h, a * 0.8f, a * 0.5f, t, 1.7f, Brush.verticalGradient(listOf(c.waterTop, c.waterBottom), startY = h - 20f, endY = size.height), 0.45f)
            val top = if (boundaryOpen) c.shimmer else c.waterTop
            drawWave(h, a, a * 0.6f, t, 0f, Brush.verticalGradient(listOf(top, c.waterBottom), startY = h, endY = size.height), 0.9f)
        }
        drawCircle(Color.White.copy(alpha = 0.55f), r, center, style = Stroke(width = 3f))
        drawArc(
            color = Color.White.copy(alpha = 0.55f), startAngle = 200f, sweepAngle = 45f, useCenter = false,
            topLeft = Offset(center.x - r + 22f, center.y - r + 22f), size = Size((r - 22f) * 2, (r - 22f) * 2),
            style = Stroke(width = 10f, cap = StrokeCap.Round),
        )
        if (boundaryOpen) {
            val pulse = if (reduceMotion) 0.45f else 0.35f + 0.25f * sin(t * 3f)
            drawCircle(c.shimmer.copy(alpha = pulse), r + 2f, center, style = Stroke(width = 6f))
        }
    }
}

internal fun DrawScope.drawWave(h: Float, a1: Float, a2: Float, t: Float, phase: Float, brush: Brush, alpha: Float) {
    val path = Path().apply {
        moveTo(0f, size.height)
        var x = 0f
        while (x <= size.width) {
            val y = h + a1 * sin(x * 0.018f + t * 2.2f + phase) + a2 * cos(x * 0.031f - t * 1.4f + phase)
            lineTo(x, y); x += 4f
        }
        lineTo(size.width, size.height); close()
    }
    drawPath(path, brush, alpha = alpha)
}
