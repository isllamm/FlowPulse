package app.flowpulse.core.designsystem.component

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.toIntSize

/**
 * A picture of what is behind the glass. A source ([liquidBackdropSource]) records its content into
 * [layer]. Glass ([liquidGlass]) draws that picture again, blurred and bent, inside its own shape.
 *
 * Glass must sit OUTSIDE the content it samples (a layer cannot draw itself). The app shell records the
 * whole screen once, for the dock and the snackbar: they float over content that scrolls underneath.
 * Controls inside screens float over the plain water background, where there is nothing to bend, so they
 * use flat glass (no backdrop). Every bending glass costs GPU time, so keep them few.
 */
@Stable
public class LiquidBackdrop internal constructor(internal val layer: GraphicsLayer) {
    internal var coordinates: LayoutCoordinates? = null
}

@Composable
public fun rememberLiquidBackdrop(): LiquidBackdrop {
    val layer = rememberGraphicsLayer()
    return remember(layer) { LiquidBackdrop(layer) }
}

/**
 * The backdrop for glass in this subtree. `null` means "nothing to bend": glass falls back to a flat
 * veil. Cards set it to `null` for their children, so a button inside a card never shows the
 * background through the card.
 */
public val LocalLiquidBackdrop: ProvidableCompositionLocal<LiquidBackdrop?> = staticCompositionLocalOf { null }

/** Records this content into [backdrop] and draws it as usual. */
public fun Modifier.liquidBackdropSource(backdrop: LiquidBackdrop): Modifier = this
    .onGloballyPositioned { backdrop.coordinates = it }
    .drawWithContent {
        backdrop.layer.record(size = size.toIntSize()) { this@drawWithContent.drawContent() }
        drawLayer(backdrop.layer)
    }
