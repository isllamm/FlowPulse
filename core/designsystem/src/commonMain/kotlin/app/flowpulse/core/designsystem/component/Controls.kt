package app.flowpulse.core.designsystem.component

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.flowpulse.core.designsystem.WaterGlass
import app.flowpulse.core.designsystem.WaterGlassMotion
import app.flowpulse.core.designsystem.WaterGlassShapes
import app.flowpulse.core.designsystem.WaterGlassSpacing
import androidx.compose.material3.MaterialTheme

@Composable
public fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = WaterGlass.colors
    Box(
        modifier
            .heightIn(min = WaterGlassSpacing.minTouch)
            .clip(WaterGlassShapes.button)
            .background(c.accent)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = c.onAccent, style = MaterialTheme.typography.titleMedium) }
}

@Composable
public fun GhostButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, color: Color = WaterGlass.colors.textPrimary) {
    Box(
        modifier
            .heightIn(min = WaterGlassSpacing.minTouch)
            .clip(WaterGlassShapes.button)
            .border(1.dp, WaterGlass.colors.glassRimEdge, WaterGlassShapes.button)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = color, style = MaterialTheme.typography.titleMedium) }
}

/** Debt bar. Color is never the only signal: callers show a text status too. */
@Composable
public fun StrainBar(value: Float, due: Boolean, label: String, modifier: Modifier = Modifier) {
    val c = WaterGlass.colors
    val v by animateFloatAsState(value.coerceIn(0f, 1f), WaterGlassMotion.gentle(), label = "bar")
    Box(
        modifier.fillMaxWidth().height(6.dp).clip(WaterGlassShapes.pill).background(c.track)
            .semantics {
                contentDescription = label
                progressBarRangeInfo = ProgressBarRangeInfo(v, 0f..1f)
            },
    ) {
        Box(
            Modifier.fillMaxHeight().fillMaxWidth(v).clip(WaterGlassShapes.pill)
                .background(if (due) androidx.compose.ui.graphics.Brush.horizontalGradient(listOf(c.due, c.due)) else androidx.compose.ui.graphics.Brush.horizontalGradient(listOf(c.waterTop, c.waterBottom))),
        )
    }
}

@Composable
public fun SwitchRow(title: String, subtitle: String?, checked: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val c = WaterGlass.colors
    Row(
        modifier.fillMaxWidth().heightIn(min = WaterGlassSpacing.minTouch)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange)
            .padding(vertical = WaterGlassSpacing.s),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(WaterGlassSpacing.m),
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = c.textPrimary, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) Text(subtitle, color = c.textSecondary, style = MaterialTheme.typography.bodyMedium)
        }
        Switch(
            checked = checked, onCheckedChange = null,
            colors = SwitchDefaults.colors(checkedTrackColor = c.accent, checkedThumbColor = c.onAccent, uncheckedTrackColor = c.track, uncheckedBorderColor = c.glassRimEdge),
        )
    }
}

@Composable
public fun ScreenHeader(title: String, subtitle: String, modifier: Modifier = Modifier, trailing: @Composable () -> Unit = {}) {
    val c = WaterGlass.colors
    Row(modifier.fillMaxWidth().padding(vertical = WaterGlassSpacing.s), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(subtitle, color = c.textSecondary, style = MaterialTheme.typography.bodyMedium)
            Text(title, color = c.textPrimary, style = MaterialTheme.typography.titleLarge)
        }
        trailing()
    }
}
