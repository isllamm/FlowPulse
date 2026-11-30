package app.flowpulse.core.designsystem.component

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import app.flowpulse.core.designsystem.LiquidGlass
import app.flowpulse.core.designsystem.LiquidGlassMotion
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

private class Bubble(var x: Float, var y: Float, val r: Float, val speed: Float, val wobble: Float)

/**
 * Glass tumbler gauge. [fill] 0..1 springs to the new level; a new [splashKey] adds bubbles.
 * Animation state lives here, not in the MVI state.
 */
@Composable
public fun GlassVessel(fill: Float, modifier: Modifier = Modifier, splashKey: Any? = null) {
    val c = LiquidGlass.colors
    val reduceMotion = LiquidGlass.prefs.reduceMotion
    val level by animateFloatAsState(fill.coerceIn(0f, 1f), LiquidGlassMotion.gentle(), label = "vessel")
    val amp = remember { Animatable(1f) }
    val bubbles = remember { mutableStateListOf<Bubble>() }
    val time = remember { mutableFloatStateOf(0f) }

    LaunchedEffect(splashKey) {
        if (splashKey == null || reduceMotion) return@LaunchedEffect
        repeat(22) { bubbles += Bubble(Random.nextFloat(), 1f - Random.nextFloat() * 0.1f, 2f + Random.nextFloat() * 5f, 0.12f + Random.nextFloat() * 0.2f, Random.nextFloat() * 6f) }
        amp.snapTo(3f); amp.animateTo(1f, LiquidGlassMotion.gentle())
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(reduceMotion, lifecycleOwner) {
        if (reduceMotion) { bubbles.clear(); return@LaunchedEffect }
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            var last = withFrameNanos { it }
            while (true) withFrameNanos { now ->
                val dt = (now - last) / 1_000_000_000f; last = now
                time.floatValue += dt
                bubbles.forEach { it.y -= it.speed * dt }
                bubbles.removeAll { it.y < 1f - level }
            }
        }
    }

    Canvas(modifier) {
        val w = size.width; val h = size.height
        val topW = w * 0.68f; val botW = w * 0.52f; val top = h * 0.08f; val bot = h * 0.95f
        val glass = Path().apply {
            moveTo(w / 2 - topW / 2, top); lineTo(w / 2 + topW / 2, top)
            lineTo(w / 2 + botW / 2, bot - 24f); quadraticTo(w / 2 + botW / 2 - 2f, bot, w / 2 + botW / 2 - 26f, bot)
            lineTo(w / 2 - botW / 2 + 26f, bot); quadraticTo(w / 2 - botW / 2 + 2f, bot, w / 2 - botW / 2, bot - 24f)
            close()
        }
        drawPath(glass, Color.White.copy(alpha = 0.16f))
        val surface = bot - level * (bot - top - 16f)
        val t = time.floatValue
        val a = if (reduceMotion) 0f else 5f * amp.value
        clipPath(glass) {
            val water = Path().apply {
                moveTo(0f, h); var x = 0f
                while (x <= w) { lineTo(x, surface + a * sin(x * 0.03f + t * 2.4f) + a * 0.6f * cos(x * 0.05f - t * 1.7f)); x += 4f }
                lineTo(w, h); close()
            }
            drawPath(water, Brush.verticalGradient(listOf(c.waterTop, c.waterBottom), startY = surface, endY = bot), alpha = 0.88f)
            bubbles.forEach { b ->
                val bx = w / 2 - botW / 2 + b.x * botW + sin((b.y + b.wobble) * 20f) * 3f
                drawCircle(Color.White.copy(alpha = 0.75f), b.r, Offset(bx, top + b.y * (bot - top)), style = Stroke(1.5f))
            }
        }
        drawPath(glass, Color.White.copy(alpha = 0.7f), style = Stroke(3f))
        drawOval(Color.White.copy(alpha = 0.6f), topLeft = Offset(w / 2 - topW / 2, top - 10f), size = androidx.compose.ui.geometry.Size(topW, 20f), style = Stroke(2f))
        drawLine(Color.White.copy(alpha = 0.5f), Offset(w / 2 - topW / 2 + 24f, top + 26f), Offset(w / 2 - botW / 2 + 18f, bot - 56f), strokeWidth = 8f, cap = StrokeCap.Round)
    }
}
