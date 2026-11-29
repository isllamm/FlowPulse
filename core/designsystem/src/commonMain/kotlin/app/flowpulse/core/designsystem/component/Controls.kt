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
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.text.font.FontWeight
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

/** Setting row from the prototype: bold title, muted subtitle, pill switch, optional top divider. */
@Composable
public fun SwitchRow(
    title: String,
    subtitle: String?,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    showDivider: Boolean = false,
) {
    val c = WaterGlass.colors
    Column(modifier.fillMaxWidth()) {
        if (showDivider) Box(Modifier.fillMaxWidth().height(1.dp).background(c.track))
        Row(
            Modifier.fillMaxWidth().heightIn(min = WaterGlassSpacing.minTouch)
                .toggleable(value = checked, role = Role.Switch, onValueChange = onChange)
                .padding(vertical = WaterGlassSpacing.m),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(WaterGlassSpacing.m),
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, color = c.textPrimary, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold))
                if (subtitle != null) Text(subtitle, color = c.textSecondary, style = MaterialTheme.typography.bodyMedium)
            }
            GlassSwitch(checked)
        }
    }
}

/** 52×32 pill switch with a white thumb (prototype). Decorative: the row handles the toggle + semantics. */
@Composable
public fun GlassSwitch(checked: Boolean, modifier: Modifier = Modifier) {
    val c = WaterGlass.colors
    val x by animateDpAsState(if (checked) 20.dp else 0.dp, WaterGlassMotion.snappy(), label = "thumb")
    Box(
        modifier.size(52.dp, 32.dp).clip(WaterGlassShapes.pill).background(if (checked) c.accent else c.track).padding(3.dp),
    ) {
        Box(Modifier.offset(x = x).size(26.dp).shadow(2.dp, CircleShape).clip(CircleShape).background(Color.White))
    }
}

/** Segmented control (prototype): track background, selected option on a solid pill. */
@Composable
public fun <T> GlassSegmented(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = WaterGlass.colors
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(c.track).padding(3.dp).selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        options.forEach { (value, label) ->
            val isSel = value == selected
            Box(
                Modifier.weight(1f).heightIn(min = 40.dp).clip(RoundedCornerShape(10.dp))
                    .then(if (isSel) Modifier.shadow(2.dp, RoundedCornerShape(10.dp)).background(c.glassSolid) else Modifier)
                    .selectable(selected = isSel, role = Role.RadioButton, onClick = { onSelect(value) }),
                contentAlignment = Alignment.Center,
            ) {
                Text(label, color = c.textPrimary, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
            }
        }
    }
}

/** Glass pill with a colored status dot (prototype state chip). */
@Composable
public fun StatusChip(text: String, dotColor: Color, modifier: Modifier = Modifier, textColor: Color = WaterGlass.colors.textPrimary) {
    Row(
        modifier.waterGlass(WaterGlassShapes.pill, elevation = 2.dp).padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(dotColor))
        Text(text, color = textColor, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold))
    }
}

/** Thin row divider used inside glass cards. */
@Composable
public fun GlassDivider(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(1.dp).background(WaterGlass.colors.track))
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
