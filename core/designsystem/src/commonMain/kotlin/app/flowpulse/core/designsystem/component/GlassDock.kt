package app.flowpulse.core.designsystem.component

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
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
import app.flowpulse.core.designsystem.WaterGlass
import app.flowpulse.core.designsystem.WaterGlassMotion
import app.flowpulse.core.designsystem.WaterGlassShapes

public data class DockItem(val label: String, val icon: ImageVector)

/** Floating glass capsule navigation with a sliding selection pill. */
@Composable
public fun GlassDock(items: List<DockItem>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val c = WaterGlass.colors
    BoxWithConstraints(
        modifier.fillMaxWidth().height(70.dp)
            .waterGlass(shape = WaterGlassShapes.pill, strong = true, blurRadius = 28.dp)
            .padding(6.dp),
    ) {
        val itemWidth = maxWidth / items.size
        val x by animateDpAsState(itemWidth * selected, WaterGlassMotion.snappy(), label = "dock")
        Box(Modifier.offset(x = x).width(itemWidth).fillMaxHeight().clip(WaterGlassShapes.pill).background(c.glassFillStrong))
        Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.SpaceEvenly) {
            items.forEachIndexed { i, item ->
                val isSel = i == selected
                Column(
                    Modifier.weight(1f).fillMaxHeight().clip(WaterGlassShapes.pill)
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
