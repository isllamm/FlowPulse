package app.flowpulse.core.designsystem.component

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.flowpulse.core.designsystem.LiquidGlass
import app.flowpulse.core.designsystem.LiquidGlassMotion

/**
 * Calm progress ring (Phase 6.5): a quiet track and one accent arc, clockwise from the top.
 * Replaces the animated liquid orb. It only moves when [progress] changes, so it costs nothing at rest.
 * Callers put the number inside ([content]) and give the whole thing a content description.
 */
@Composable
public fun ReadinessRing(
    progress: Float,
    modifier: Modifier = Modifier,
    color: Color = LiquidGlass.colors.accent,
    stroke: Dp = 12.dp,
    content: @Composable BoxScope.() -> Unit = {},
) {
    val c = LiquidGlass.colors
    val reduceMotion = LiquidGlass.prefs.reduceMotion
    val value by animateFloatAsState(
        progress.coerceIn(0f, 1f),
        if (reduceMotion) snap() else LiquidGlassMotion.gentle(),
        label = "ring",
    )
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val w = stroke.toPx()
            val inset = w / 2f
            val arcSize = Size(size.width - w, size.height - w)
            drawArc(c.track, 0f, 360f, useCenter = false, topLeft = Offset(inset, inset), size = arcSize, style = Stroke(w))
            if (value > 0f) {
                drawArc(color, -90f, 360f * value, useCenter = false, topLeft = Offset(inset, inset), size = arcSize, style = Stroke(w, cap = StrokeCap.Round))
            }
        }
        content()
    }
}
