// GENERATED from docs/illustrations/*.svg by the setup script. Edit the SVGs, then regenerate.
package app.flowpulse.core.designsystem

import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

public enum class IllustrationKind { Onboarding, EmptyWater, RitualHorizon, Connect }

/** Illustration colors come from the theme, so one drawing works in light and dark (design-guide.md §7). */
@Immutable
public data class IllustrationPalette(
    val sky: Color, val water: Color, val waterDeep: Color, val glass: Color,
    val accent: Color, val ground: Color, val line: Color,
) {
    val lineSoft: Color get() = line.copy(alpha = 0.6f)
    val highlight: Color get() = Color.White.copy(alpha = 0.35f)

    public companion object {
        // Phase 6.5 sage and sand: three matte tones (sand, water, sage) plus a soft charcoal line.
        public val Light: IllustrationPalette = IllustrationPalette(
            Color(0xFFEDE8DC), Color(0xFF8FAAB3), Color(0xFF668893), Color(0xFFFBFAF6).copy(alpha = 0.7f),
            Color(0xFF93B3A1), Color(0xFFE3DED3), Color(0xFF5E645F),
        )
        public val Dark: IllustrationPalette = IllustrationPalette(
            Color(0xFF232725), Color(0xFF668893), Color(0xFF4F6B74), Color.White.copy(alpha = 0.06f),
            Color(0xFF93B3A1), Color(0xFF2E3330), Color(0xFFA3AAA4),
        )
    }
}

/** Decorative by default (contentDescription = null). Pass a short description if it carries meaning. */
@Composable
public fun Illustration(kind: IllustrationKind, modifier: Modifier = Modifier, contentDescription: String? = null) {
    val palette = if (LiquidGlass.colors.isDark) IllustrationPalette.Dark else IllustrationPalette.Light
    val vector = remember(kind, palette) { buildIllustration(kind, palette) }
    Image(vector, contentDescription, modifier)
}

private class Scope(val b: ImageVector.Builder) {
    fun fill(color: Color, d: String, alpha: Float) {
        b.addPath(addPathNodes(d), fill = SolidColor(color), fillAlpha = alpha)
    }
    fun line(color: Color, d: String, width: Float, alpha: Float) {
        b.addPath(
            addPathNodes(d), stroke = SolidColor(color), strokeAlpha = alpha, strokeLineWidth = width,
            strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
        )
    }
    inline fun group(translationX: Float, translationY: Float, block: Scope.() -> Unit) {
        b.addGroup(translationX = translationX, translationY = translationY); block(); b.clearGroup()
    }
}

internal fun buildIllustration(kind: IllustrationKind, p: IllustrationPalette): ImageVector {
    val builder = ImageVector.Builder(kind.name, 320.dp, 220.dp, 320f, 220f)
    with(Scope(builder)) {
        when (kind) {
            IllustrationKind.Onboarding -> {
                fill(p.ground, "M10.0,196.0A150.0,14.0 0 1 0 310.0,196.0A150.0,14.0 0 1 0 10.0,196.0Z", 0.7f)
                fill(p.sky, "M50.0,18.0H168.0A16.0,16.0 0 0 1 184.0,34.0V114.0A16.0,16.0 0 0 1 168.0,130.0H50.0A16.0,16.0 0 0 1 34.0,114.0V34.0A16.0,16.0 0 0 1 50.0,18.0Z", 1.0f)
                fill(p.accent, "M126.0,58.0A14.0,14.0 0 1 0 154.0,58.0A14.0,14.0 0 1 0 126.0,58.0Z", 0.9f)
                fill(p.water, "M34 98 C64 80 86 84 108 94 C130 104 152 86 184 92 V114 a16 16 0 0 1 -16 16 H50 a16 16 0 0 1 -16 -16 Z", 0.55f)
                fill(p.waterDeep, "M34 110 C70 98 100 106 130 112 C150 116 168 108 184 106 V114 a16 16 0 0 1 -16 16 H50 a16 16 0 0 1 -16 -16 Z", 0.6f)
                line(p.line, "M50.0,18.0H168.0A16.0,16.0 0 0 1 184.0,34.0V114.0A16.0,16.0 0 0 1 168.0,130.0H50.0A16.0,16.0 0 0 1 34.0,114.0V34.0A16.0,16.0 0 0 1 50.0,18.0Z", 3.0f, 1.0f)
                line(p.line, "M109 18 V130", 3.0f, 1.0f)
                fill(p.ground, "M23.0,160.0H297.0A5.0,5.0 0 0 1 302.0,165.0V165.0A5.0,5.0 0 0 1 297.0,170.0H23.0A5.0,5.0 0 0 1 18.0,165.0V165.0A5.0,5.0 0 0 1 23.0,160.0Z", 1.0f)
                fill(p.glass, "M184.0,92.0H268.0A8.0,8.0 0 0 1 276.0,100.0V148.0A8.0,8.0 0 0 1 268.0,156.0H184.0A8.0,8.0 0 0 1 176.0,148.0V100.0A8.0,8.0 0 0 1 184.0,92.0Z", 1.0f)
                line(p.line, "M184.0,92.0H268.0A8.0,8.0 0 0 1 276.0,100.0V148.0A8.0,8.0 0 0 1 268.0,156.0H184.0A8.0,8.0 0 0 1 176.0,148.0V100.0A8.0,8.0 0 0 1 184.0,92.0Z", 3.0f, 1.0f)
                fill(p.accent, "M190.5,106.0H225.5A2.5,2.5 0 0 1 228.0,108.5V108.5A2.5,2.5 0 0 1 225.5,111.0H190.5A2.5,2.5 0 0 1 188.0,108.5V108.5A2.5,2.5 0 0 1 190.5,106.0Z", 1.0f)
                fill(p.water, "M190.5,117.0H247.5A2.5,2.5 0 0 1 250.0,119.5V119.5A2.5,2.5 0 0 1 247.5,122.0H190.5A2.5,2.5 0 0 1 188.0,119.5V119.5A2.5,2.5 0 0 1 190.5,117.0Z", 1.0f)
                fill(p.water, "M198.5,128.0H227.5A2.5,2.5 0 0 1 230.0,130.5V130.5A2.5,2.5 0 0 1 227.5,133.0H198.5A2.5,2.5 0 0 1 196.0,130.5V130.5A2.5,2.5 0 0 1 198.5,128.0Z", 0.6f)
                line(p.line, "M164 160 L288 160", 3.0f, 1.0f)
                fill(p.glass, "M96 116 L132 116 L128 158 a4 4 0 0 1 -4 3 H104 a4 4 0 0 1 -4 -3 Z", 1.0f)
                fill(p.water, "M98.6 134 C106 131 112 137 120 134 C124 132.6 127 133 130.4 134 L128.3 157 a4 4 0 0 1 -4 3 H104 a4 4 0 0 1 -4 -3 Z", 1.0f)
                line(p.line, "M96 116 L132 116 L128 158 a4 4 0 0 1 -4 3 H104 a4 4 0 0 1 -4 -3 Z", 3.0f, 1.0f)
                line(p.highlight, "M103 122 L104.5 146", 4.0f, 1.0f)
                fill(p.water, "M114 84 C110 92 106 96 106 101 a8 8 0 0 0 16 0 C122 96 118 92 114 84 Z", 1.0f)
            }
            IllustrationKind.EmptyWater -> {
                fill(p.ground, "M64.0,194.0A96.0,12.0 0 1 0 256.0,194.0A96.0,12.0 0 1 0 64.0,194.0Z", 0.8f)
                fill(p.sky, "M72.0,112.0A88.0,88.0 0 1 0 248.0,112.0A88.0,88.0 0 1 0 72.0,112.0Z", 1.0f)
                fill(p.glass, "M120 70 L200 70 L190 182 a8 8 0 0 1 -8 7 H138 a8 8 0 0 1 -8 -7 Z", 1.0f)
                fill(p.water, "M129 168 C146 164 160 172 176 168 C182 166.5 186 166 190.6 167.5 L190 182 a8 8 0 0 1 -8 7 H138 a8 8 0 0 1 -8 -7 Z", 0.75f)
                line(p.line, "M120 70 L200 70 L190 182 a8 8 0 0 1 -8 7 H138 a8 8 0 0 1 -8 -7 Z", 3.0f, 1.0f)
                line(p.highlight, "M134 82 L139 150", 4.0f, 1.0f)
                fill(p.water, "M160 16 C154 28 148 34 148 42 a12 12 0 0 0 24 0 C172 34 166 28 160 16 Z", 1.0f)
                line(p.highlight, "M154 40 a6 6 0 0 0 3 6", 4.0f, 1.0f)
                line(p.lineSoft, "M160 62 V112", 2.5f, 1.0f)
                line(p.line, "M146.0,170.0A14.0,3.0 0 1 0 174.0,170.0A14.0,3.0 0 1 0 146.0,170.0Z", 3.0f, 0.5f)
                fill(p.accent, "M227.0,64.0A5.0,5.0 0 1 0 237.0,64.0A5.0,5.0 0 1 0 227.0,64.0Z", 1.0f)
                fill(p.water, "M86.0,96.0A4.0,4.0 0 1 0 94.0,96.0A4.0,4.0 0 1 0 86.0,96.0Z", 0.7f)
            }
            IllustrationKind.RitualHorizon -> {
                fill(p.sky, "M42.0,14.0H278.0A22.0,22.0 0 0 1 300.0,36.0V142.0A22.0,22.0 0 0 1 278.0,164.0H42.0A22.0,22.0 0 0 1 20.0,142.0V36.0A22.0,22.0 0 0 1 42.0,14.0Z", 1.0f)
                fill(p.accent, "M208.0,74.0A18.0,18.0 0 1 0 244.0,74.0A18.0,18.0 0 1 0 208.0,74.0Z", 0.9f)
                fill(p.water, "M20 118 C70 92 110 96 150 108 C190 120 240 96 300 104 V142 a22 22 0 0 1 -22 22 H42 a22 22 0 0 1 -22 -22 Z", 0.5f)
                fill(p.waterDeep, "M20 134 C80 120 130 128 180 136 C230 144 270 128 300 126 V142 a22 22 0 0 1 -22 22 H42 a22 22 0 0 1 -22 -22 Z", 0.55f)
                line(p.line, "M42.0,14.0H278.0A22.0,22.0 0 0 1 300.0,36.0V142.0A22.0,22.0 0 0 1 278.0,164.0H42.0A22.0,22.0 0 0 1 20.0,142.0V36.0A22.0,22.0 0 0 1 42.0,14.0Z", 3.0f, 1.0f)
                line(p.lineSoft, "M104 168 C140 140 180 110 214 84", 2.5f, 1.0f)
                group(translationX = 78.0f, translationY = 178.0f) {
                    fill(p.glass, "M-34 0 C-18 -20 18 -20 34 0 C18 20 -18 20 -34 0 Z", 1.0f)
                    line(p.line, "M-34 0 C-18 -20 18 -20 34 0 C18 20 -18 20 -34 0 Z", 3.0f, 1.0f)
                    fill(p.waterDeep, "M-4.0,-3.0A10.0,10.0 0 1 0 16.0,-3.0A10.0,10.0 0 1 0 -4.0,-3.0Z", 1.0f)
                    fill(Color.White, "M6.0,-6.0A3.0,3.0 0 1 0 12.0,-6.0A3.0,3.0 0 1 0 6.0,-6.0Z", 1.0f)
                }
            }
            IllustrationKind.Connect -> {
                fill(p.ground, "M20.0,194.0A140.0,12.0 0 1 0 300.0,194.0A140.0,12.0 0 1 0 20.0,194.0Z", 0.7f)
                fill(p.glass, "M36.0,70.0H144.0A10.0,10.0 0 0 1 154.0,80.0V144.0A10.0,10.0 0 0 1 144.0,154.0H36.0A10.0,10.0 0 0 1 26.0,144.0V80.0A10.0,10.0 0 0 1 36.0,70.0Z", 1.0f)
                line(p.line, "M36.0,70.0H144.0A10.0,10.0 0 0 1 154.0,80.0V144.0A10.0,10.0 0 0 1 144.0,154.0H36.0A10.0,10.0 0 0 1 26.0,144.0V80.0A10.0,10.0 0 0 1 36.0,70.0Z", 3.0f, 1.0f)
                fill(p.ground, "M12 160 H168 L160 172 H20 Z", 1.0f)
                line(p.line, "M12 160 H168 L160 172 H20 Z", 3.0f, 1.0f)
                fill(p.accent, "M54.0,96.0A6.0,6.0 0 1 0 66.0,96.0A6.0,6.0 0 1 0 54.0,96.0Z", 1.0f)
                fill(p.water, "M54.0,128.0A6.0,6.0 0 1 0 66.0,128.0A6.0,6.0 0 1 0 54.0,128.0Z", 1.0f)
                line(p.line, "M60 102 V122", 3.0f, 1.0f)
                line(p.line, "M60 112 C80 112 88 104 96 96", 3.0f, 1.0f)
                fill(p.water, "M94.0,94.0A6.0,6.0 0 1 0 106.0,94.0A6.0,6.0 0 1 0 94.0,94.0Z", 1.0f)
                fill(p.water, "M114.5,124.0H137.5A2.5,2.5 0 0 1 140.0,126.5V126.5A2.5,2.5 0 0 1 137.5,129.0H114.5A2.5,2.5 0 0 1 112.0,126.5V126.5A2.5,2.5 0 0 1 114.5,124.0Z", 0.6f)
                fill(p.glass, "M246.0,44.0H284.0A16.0,16.0 0 0 1 300.0,60.0V160.0A16.0,16.0 0 0 1 284.0,176.0H246.0A16.0,16.0 0 0 1 230.0,160.0V60.0A16.0,16.0 0 0 1 246.0,44.0Z", 1.0f)
                line(p.line, "M246.0,44.0H284.0A16.0,16.0 0 0 1 300.0,60.0V160.0A16.0,16.0 0 0 1 284.0,176.0H246.0A16.0,16.0 0 0 1 230.0,160.0V60.0A16.0,16.0 0 0 1 246.0,44.0Z", 3.0f, 1.0f)
                fill(p.water, "M265 84 C258 96 250 102 250 112 a15 15 0 0 0 30 0 C280 102 272 96 265 84 Z", 1.0f)
                fill(p.accent, "M251.0,140.0H279.0A3.0,3.0 0 0 1 282.0,143.0V143.0A3.0,3.0 0 0 1 279.0,146.0H251.0A3.0,3.0 0 0 1 248.0,143.0V143.0A3.0,3.0 0 0 1 251.0,140.0Z", 1.0f)
                line(p.line, "M156 112 H178 L186 94 L198 132 L206 112 H226", 3.0f, 1.0f)
                fill(p.accent, "M152.0,112.0A4.0,4.0 0 1 0 160.0,112.0A4.0,4.0 0 1 0 152.0,112.0Z", 1.0f)
                fill(p.accent, "M222.0,112.0A4.0,4.0 0 1 0 230.0,112.0A4.0,4.0 0 1 0 222.0,112.0Z", 1.0f)
            }
        }
    }
    return builder.build()
}
