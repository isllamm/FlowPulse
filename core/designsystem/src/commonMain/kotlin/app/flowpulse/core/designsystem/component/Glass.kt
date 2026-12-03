package app.flowpulse.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.GlobalPositionAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.node.requireGraphicsContext
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import app.flowpulse.core.designsystem.LensSpec
import app.flowpulse.core.designsystem.LiquidGlass
import app.flowpulse.core.designsystem.LiquidGlassColors
import app.flowpulse.core.designsystem.LiquidGlassShapes
import app.flowpulse.core.designsystem.LiquidGlassSpacing
import app.flowpulse.core.designsystem.MaterialLook
import app.flowpulse.core.designsystem.createLensRenderEffect
import app.flowpulse.core.designsystem.lensSpecFor
import kotlin.math.ceil

/** How frosted a piece of glass is (design-guide.md §3). */
public enum class GlassMaterial {
    /** Small glass: faint frost, full bend. The app draws it flat: over the plain background there is nothing to bend. */
    Clear,

    /** Dock and snackbar: frosted enough that labels stay readable over any content. */
    Regular,

    /** Text-heavy glass such as the settings sheet. */
    Strong,
}

private fun GlassMaterial.look(): MaterialLook = when (this) {
    GlassMaterial.Clear -> MaterialLook(blurDp = 2f, bandDp = 10f, amountDp = 14f, saturation = 1.25f)
    GlassMaterial.Regular -> MaterialLook(blurDp = 10f, bandDp = 14f, amountDp = 20f, saturation = 1.35f)
    GlassMaterial.Strong -> MaterialLook(blurDp = 16f, bandDp = 16f, amountDp = 22f, saturation = 1.2f)
}

private enum class GlassTier { Solid, Flat, Blur, Lens }

/**
 * Liquid Glass for floating controls (design-guide.md §3).
 *
 * Layers, bottom to top: backdrop (blurred, bent at the edge, a little more colorful) -> light veil ->
 * content -> lit rim (specular light top-left and bottom-right, hairline edge, soft lower shade).
 *
 * Tiers, best first. The layout never changes between them:
 * 1. **Lens**: Android 13+ and iOS. Blur plus the bending shader.
 * 2. **Blur**: Android 12. Blur only.
 * 3. **Flat**: no backdrop here (inside a card, or [sampleBackdrop] is false) or an older phone. Veil plus rim.
 * 4. **Solid**: Reduce Transparency. Solid fill plus rim.
 *
 * Tiers 1 and 2 need a [LocalLiquidBackdrop]. Glass must not be a child of the content it samples.
 * The app uses them for the dock and the snackbar only: they float over content that scrolls underneath.
 */
@Composable
public fun Modifier.liquidGlass(
    shape: Shape = LiquidGlassShapes.card,
    material: GlassMaterial = GlassMaterial.Regular,
    elevation: Dp = 10.dp,
    /** Replaces the veil, for example the accent color on a prominent button. Keep it opaque. */
    tint: Color? = null,
    /**
     * false draws flat glass even when a backdrop exists. Use it for small parts inside glass, and for
     * controls over a plain background: there is nothing to bend, and every bending glass costs GPU time.
     */
    sampleBackdrop: Boolean = true,
): Modifier {
    val c = LiquidGlass.colors
    val p = LiquidGlass.prefs
    val backdrop = LocalLiquidBackdrop.current?.takeIf { sampleBackdrop }
    val tier = when {
        p.reduceTransparency -> GlassTier.Solid
        backdrop == null -> GlassTier.Flat
        p.lensSupported -> GlassTier.Lens
        p.blurSupported -> GlassTier.Blur
        else -> GlassTier.Flat
    }
    val veil = remember(c, material, tint, tier) { glassVeil(c, material, tint, tier) }
    val shaped = this
        .shadow(elevation, shape, ambientColor = c.shadow, spotColor = c.shadow)
        .clip(shape)
    // An opaque tint hides the backdrop completely, so skip the work.
    val sampled = if (tint == null && backdrop != null && (tier == GlassTier.Lens || tier == GlassTier.Blur)) {
        shaped.then(
            BackdropElement(
                backdrop = backdrop, shape = shape, look = material.look(), bend = tier == GlassTier.Lens,
                bgTop = c.bgTop, bgBottom = c.bgBottom,
            ),
        )
    } else {
        shaped
    }
    return sampled
        .background(veil)
        .glassRim(shape, c)
}

private fun glassVeil(c: LiquidGlassColors, material: GlassMaterial, tint: Color?, tier: GlassTier): Brush {
    if (tint != null) {
        // Glossy, not see-through: a little lighter at the top.
        return Brush.verticalGradient(listOf(lerp(tint, Color.White, 0.14f).copy(alpha = tint.alpha), tint))
    }
    if (tier == GlassTier.Solid) return SolidColor(c.glassSolid)
    // Text-heavy glass without a backdrop (the settings sheet) must not show the screen behind it through the text.
    if (tier == GlassTier.Flat && material == GlassMaterial.Strong) return SolidColor(c.glassFillStrong.copy(alpha = 0.985f))
    val base = when {
        tier == GlassTier.Flat -> c.glassFillStrong.copy(alpha = c.glassFillStrong.alpha * if (material == GlassMaterial.Strong) 1f else 0.62f)
        material == GlassMaterial.Clear -> c.glassFill.copy(alpha = c.glassFill.alpha * 0.6f)
        material == GlassMaterial.Strong -> c.glassFillStrong.copy(alpha = c.glassFillStrong.alpha * 0.7f)
        else -> c.glassFill
    }
    // Lighter at the top, a touch deeper at the bottom. Reads as thickness.
    return Brush.verticalGradient(
        listOf(
            base.copy(alpha = (base.alpha * 1.18f).coerceAtMost(1f)),
            base.copy(alpha = base.alpha * 0.88f),
        ),
    )
}

/** Lit edge: light from the top-left, a fainter echo at the bottom-right, a hairline, and a soft lower shade. */
private fun Modifier.glassRim(shape: Shape, c: LiquidGlassColors): Modifier = drawWithCache {
    val outline = shape.createOutline(size, layoutDirection, this)
    val w = size.width
    val h = size.height
    val hi = c.glassHighlight
    val topLight = Brush.verticalGradient(
        0f to hi.copy(alpha = hi.alpha * 0.85f), 0.5f to Color.Transparent,
        startY = 0f, endY = h,
    )
    val cornerLight = Brush.linearGradient(
        0f to hi, 0.32f to Color.Transparent, 0.68f to Color.Transparent, 1f to hi.copy(alpha = hi.alpha * 0.7f),
        start = Offset.Zero, end = Offset(w, h),
    )
    // Soft and narrow: it should read as thickness, never as a second border.
    val lowerShade = Brush.verticalGradient(
        0.86f to Color.Transparent, 1f to c.glassShade,
        startY = 0f, endY = h,
    )
    val hair = 1.dp.toPx()
    val light = 1.5.dp.toPx()
    val shadeWidth = 6.dp.toPx()
    onDrawWithContent {
        drawContent()
        // The modifier chain already clips to the shape, so each stroke only shows its inner half.
        drawOutline(outline, lowerShade, style = Stroke(width = shadeWidth * 2))
        drawOutline(outline, c.glassRimEdge, style = Stroke(width = hair * 2))
        drawOutline(outline, topLight, style = Stroke(width = light * 2))
        drawOutline(outline, cornerLight, style = Stroke(width = light * 2))
    }
}

private data class BackdropElement(
    val backdrop: LiquidBackdrop,
    val shape: Shape,
    val look: MaterialLook,
    val bend: Boolean,
    val bgTop: Color,
    val bgBottom: Color,
) : ModifierNodeElement<BackdropNode>() {
    override fun create(): BackdropNode = BackdropNode(backdrop, shape, look, bend, bgTop, bgBottom)

    override fun update(node: BackdropNode) {
        node.update(backdrop, shape, look, bend, bgTop, bgBottom)
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "liquidGlassBackdrop"
        properties["bend"] = bend
    }
}

/** Draws the backdrop picture inside this element: blurred, bent at the rim, a little more saturated. */
private class BackdropNode(
    private var backdrop: LiquidBackdrop,
    private var shape: Shape,
    private var look: MaterialLook,
    private var bend: Boolean,
    private var bgTop: Color,
    private var bgBottom: Color,
) : Modifier.Node(), DrawModifierNode, GlobalPositionAwareModifierNode {

    private var coordinates: LayoutCoordinates? = null
    private var lensLayer: GraphicsLayer? = null
    private var effectKey: LensSpec? = null
    private var effect: RenderEffect? = null
    private var usesShader: Boolean = false
    private var filterKey: Float = -1f
    private var filter: ColorFilter? = null

    override fun onAttach() {
        lensLayer = requireGraphicsContext().createGraphicsLayer()
    }

    override fun onDetach() {
        lensLayer?.let { requireGraphicsContext().releaseGraphicsLayer(it) }
        lensLayer = null
        effect = null
        effectKey = null
    }

    fun update(backdrop: LiquidBackdrop, shape: Shape, look: MaterialLook, bend: Boolean, bgTop: Color, bgBottom: Color) {
        this.backdrop = backdrop
        this.shape = shape
        this.look = look
        this.bend = bend
        this.bgTop = bgTop
        this.bgBottom = bgBottom
        effectKey = null
        invalidateDraw()
    }

    override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
        this.coordinates = coordinates
        invalidateDraw()
    }

    override fun ContentDrawScope.draw() {
        drawBackdrop()
        drawContent()
    }

    private fun ContentDrawScope.drawBackdrop() {
        val layer = lensLayer ?: return
        val source = backdrop.coordinates
        val me = coordinates
        if (source == null || me == null || !source.isAttached || !me.isAttached) return
        if (size.width < 1f || size.height < 1f) return
        val origin = runCatching { source.localPositionOf(me, Offset.Zero) }.getOrNull() ?: return

        val outline = shape.createOutline(size, layoutDirection, this)
        val corner = (outline as? Outline.Rounded)?.roundRect?.topLeftCornerRadius?.x ?: 0f
        val spec = lensSpecFor(size.width, size.height, corner, density, look, bend)
        if (spec != effectKey) {
            val lens = if (bend) createLensRenderEffect(spec) else null
            effect = lens ?: blurOnly(spec)
            // The shader saturates the picture itself. Without it, a color filter does the same job.
            usesShader = lens != null
            effectKey = spec
        }
        layer.renderEffect = effect
        layer.colorFilter = if (usesShader) null else saturationFilter(look.saturation)

        val margin = spec.margin
        // Pixels beyond the screen edge have no backdrop. Fill them with the background color.
        val fraction = (origin.y + size.height / 2f) / source.size.height.coerceAtLeast(1)
        val fill = lerp(bgTop, bgBottom, fraction.coerceIn(0f, 1f))
        val layerSize = IntSize(ceil(size.width + 2f * margin).toInt(), ceil(size.height + 2f * margin).toInt())
        layer.record(size = layerSize) {
            drawRect(fill)
            translate(left = margin - origin.x, top = margin - origin.y) { drawLayer(backdrop.layer) }
        }
        translate(left = -margin, top = -margin) { drawLayer(layer) }
    }

    private fun blurOnly(spec: LensSpec): RenderEffect? =
        if (spec.blur > 0.5f) BlurEffect(spec.blur, spec.blur, TileMode.Clamp) else null

    private fun saturationFilter(saturation: Float): ColorFilter {
        if (filterKey != saturation || filter == null) {
            filter = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(saturation) })
            filterKey = saturation
        }
        return filter!!
    }
}

/**
 * Flat matte surface (Phase 6.5): cards, rows, buttons, text-heavy blocks.
 * One soft shadow and a hairline. No blur, no bending, no gloss. Liquid glass is only on the tab bar.
 */
@Composable
public fun Modifier.surface(
    shape: Shape = LiquidGlassShapes.card,
    elevation: Dp = 2.dp,
): Modifier {
    val c = LiquidGlass.colors
    val p = LiquidGlass.prefs
    return this
        .shadow(elevation, shape, ambientColor = c.shadow, spotColor = c.shadow)
        .clip(shape)
        .background(if (p.reduceTransparency) c.glassSolid else c.surface)
        .border(1.dp, c.glassRimEdge, shape)
}

/**
 * A card that holds content. Controls inside it draw as flat glass: they never sample the
 * background through the card.
 */
@Composable
public fun SurfaceCard(
    modifier: Modifier = Modifier,
    shape: Shape = LiquidGlassShapes.card,
    padding: Dp = LiquidGlassSpacing.l,
    content: @Composable BoxScope.() -> Unit,
) {
    CompositionLocalProvider(LocalLiquidBackdrop provides null) {
        Box(modifier.fillMaxWidth().surface(shape).padding(padding), content = content)
    }
}
