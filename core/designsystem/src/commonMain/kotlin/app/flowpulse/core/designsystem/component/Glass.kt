package app.flowpulse.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.flowpulse.core.designsystem.LocalHazeState
import app.flowpulse.core.designsystem.WaterGlass
import app.flowpulse.core.designsystem.WaterGlassShapes
import app.flowpulse.core.designsystem.WaterGlassSpacing
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.blur.HazeBlurStyle
import dev.chrisbanes.haze.blur.HazeColorEffect
import dev.chrisbanes.haze.blur.hazeBlur

/**
 * Frosted glass (design-guide.md §3).
 * - Normal: backdrop blur of the CausticBackdrop (Haze) + translucent fill + rims.
 * - Reduce Transparency / no blur support / no backdrop: solid fill + rims. Same size and shape.
 */
@Composable
public fun Modifier.waterGlass(
    shape: Shape = WaterGlassShapes.card,
    strong: Boolean = false,
    blurRadius: Dp = 22.dp,
    elevation: Dp = 10.dp,
): Modifier {
    val c = WaterGlass.colors
    val p = WaterGlass.prefs
    val haze = LocalHazeState.current
    val fill = if (strong) c.glassFillStrong else c.glassFill
    val rim = remember(c) { Brush.verticalGradient(0f to c.glassRimTop, 0.4f to Color.Transparent) }
    val style = remember(c, fill, blurRadius) {
        HazeBlurStyle {
            blurRadius(blurRadius)
            backgroundColor(c.bgTop)
            colorEffects(listOf(HazeColorEffect.tint(fill)))
            noiseFactor(0.04f)
        }
    }

    val base = this
        .shadow(elevation, shape, ambientColor = c.shadow, spotColor = c.shadow)
        .clip(shape)
    val surface = if (p.reduceTransparency || !p.blurSupported || haze == null) {
        base.background(if (p.reduceTransparency) c.glassSolid else fill, shape)
    } else {
        base.hazeBlur(input = HazeInput.Sources(haze), style = style)
    }
    return surface
        .border(1.dp, rim, shape)
        .border(1.dp, c.glassRimEdge, shape)
}

@Composable
public fun GlassCard(
    modifier: Modifier = Modifier,
    strong: Boolean = false,
    shape: Shape = WaterGlassShapes.card,
    padding: Dp = WaterGlassSpacing.l,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(modifier.fillMaxWidth().waterGlass(shape = shape, strong = strong).padding(padding), content = content)
}
