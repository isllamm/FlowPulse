package app.flowpulse.core.designsystem

import androidx.compose.ui.graphics.RenderEffect
import kotlin.math.ceil
import kotlin.math.min

/**
 * How strong one glass material is. All values are in dp (except the ratios).
 *
 * - [blurDp] frosts what is behind the glass.
 * - [bandDp] is how wide the bending rim is, measured inward from the edge.
 * - [amountDp] is how far the backdrop is pulled in at the very edge.
 */
internal data class MaterialLook(
    val blurDp: Float,
    val bandDp: Float,
    val amountDp: Float,
    val saturation: Float,
)

/** What the bending shader needs. All sizes are in pixels. */
internal data class LensSpec(
    val width: Float,
    val height: Float,
    /** Extra backdrop kept around the glass, so the rim has something to bend in from the outside. */
    val margin: Float,
    val radius: Float,
    val band: Float,
    val amount: Float,
    val blur: Float,
    val saturation: Float,
)

/**
 * Turns a material and an element size into shader numbers.
 * [bend] false keeps only the blur (phones that cannot run the shader: Android 12).
 */
internal fun lensSpecFor(
    widthPx: Float,
    heightPx: Float,
    cornerPx: Float,
    density: Float,
    look: MaterialLook,
    bend: Boolean,
): LensSpec {
    val half = min(widthPx, heightPx) / 2f
    val radius = cornerPx.coerceIn(0f, half)
    val band = (look.bandDp * density).coerceIn(1f, maxOf(1f, half - 1f))
    val amount = if (bend) (look.amountDp * density).coerceAtMost(band * 1.8f) else 0f
    val blur = look.blurDp * density
    return LensSpec(
        width = widthPx,
        height = heightPx,
        margin = ceil(amount + 2f * blur + 2f),
        radius = radius,
        band = band,
        amount = amount,
        blur = blur,
        saturation = look.saturation,
    )
}

/**
 * The bending lens. Runs on Android 13+ (AGSL) and iOS (SkSL). Both languages read this same text.
 *
 * Idea: the glass edge is a rounded rectangle. Inside a band along the edge, each pixel reads the
 * backdrop from a point pushed OUTWARD along the edge normal. The push is strongest at the edge and
 * fades to zero deeper inside, so the outside world looks squeezed into the rim, like a thick lens.
 * The input is already blurred (a Gaussian blur effect runs first), so frosting stays smooth.
 * Saturation is applied here too, so no separate color pass is needed.
 */
internal const val LENS_SHADER_SOURCE: String = """
uniform shader content;
uniform float2 size;
uniform float margin;
uniform float radius;
uniform float band;
uniform float amount;
uniform float saturation;

float3 roundRect(float2 p, float2 b, float r) {
    float2 s = float2(p.x < 0.0 ? -1.0 : 1.0, p.y < 0.0 ? -1.0 : 1.0);
    float2 q = abs(p) - (b - float2(r, r));
    if (q.x > 0.0 && q.y > 0.0) {
        float len = length(q);
        return float3(len - r, s * (q / max(len, 0.0001)));
    }
    if (q.x > q.y) {
        return float3(q.x - r, s.x, 0.0);
    }
    return float3(q.y - r, 0.0, s.y);
}

half4 main(float2 coord) {
    float2 halfSize = size * 0.5;
    float2 p = coord - float2(margin, margin) - halfSize;
    float3 sd = roundRect(p, halfSize, radius);
    float depth = -sd.x;
    float2 at = coord;
    if (depth > 0.0 && depth < band) {
        float t = 1.0 - depth / band;
        at = coord + sd.yz * (amount * t * t);
    }
    half4 c = content.eval(at);
    half luma = dot(c.rgb, half3(0.2126, 0.7152, 0.0722));
    c.rgb = mix(half3(luma, luma, luma), c.rgb, half(saturation));
    return c;
}
"""

/** True when this phone can compile and run the bending shader. */
internal expect fun lensRenderingSupported(): Boolean

/** Bend and frost in one pass. Returns null when this phone cannot run the shader. */
internal expect fun createLensRenderEffect(spec: LensSpec): RenderEffect?
