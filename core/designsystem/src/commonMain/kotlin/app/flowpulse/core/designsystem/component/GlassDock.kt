package app.flowpulse.core.designsystem.component

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.flowpulse.core.designsystem.LiquidGlass
import app.flowpulse.core.designsystem.LiquidGlassMotion
import app.flowpulse.core.designsystem.LiquidGlassShapes

public data class DockItem(val label: String, val icon: ImageVector)

/**
 * Floating glass capsule navigation. The capsule bends and frosts the screen scrolling underneath it, so
 * give it a [LocalLiquidBackdrop] of the whole screen. The selected tab is a flat glass lozenge that slides.
 */
@Composable
public fun GlassDock(items: List<DockItem>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val c = LiquidGlass.colors
    val solid = LiquidGlass.prefs.reduceTransparency
    BoxWithConstraints(
        modifier.fillMaxWidth().height(70.dp)
            .liquidGlass(shape = LiquidGlassShapes.pill, material = GlassMaterial.Regular, elevation = 14.dp)
            .padding(6.dp),
    ) {
        val itemWidth = maxWidth / items.size
        val x by animateDpAsState(itemWidth * selected, LiquidGlassMotion.snappy(), label = "dock")
        Box(
            Modifier.offset(x = x).width(itemWidth).fillMaxHeight()
                .liquidGlass(
                    LiquidGlassShapes.pill, GlassMaterial.Clear, elevation = 0.dp,
                    // With Reduce Transparency the dock is solid, so the lozenge needs its own tint to show.
                    tint = if (solid) c.accent.copy(alpha = 0.16f) else null,
                    // Flat on purpose: a second bending pass for a small lozenge is not worth the GPU time.
                    sampleBackdrop = false,
                ),
        )
        Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.SpaceEvenly) {
            items.forEachIndexed { i, item ->
                val isSel = i == selected
                Column(
                    Modifier.weight(1f).fillMaxHeight().clip(LiquidGlassShapes.pill)
                        .selectable(selected = isSel, role = Role.Tab, onClick = { onSelect(i) }),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    val tint = if (isSel) c.accent else c.textSecondary
                    Icon(item.icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
                    Text(item.label, color = tint, style = MaterialTheme.typography.labelMedium, maxLines = 1)
                }
            }
        }
    }
}
