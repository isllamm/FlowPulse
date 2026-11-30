package app.flowpulse.core.designsystem.component

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.flowpulse.core.designsystem.LiquidGlass
import app.flowpulse.core.designsystem.LiquidGlassMotion
import app.flowpulse.core.designsystem.LiquidGlassShapes
import app.flowpulse.core.designsystem.LiquidGlassSpacing

/**
 * Press feedback for glass. The glass swells a little and springs back, like a drop of liquid.
 * Put it BEFORE [liquidGlass] so the glass swells with it.
 * Reduce Motion keeps it still and dims it a little instead, so a press is always visible.
 */
@Composable
public fun Modifier.glassClickable(role: Role = Role.Button, onClick: () -> Unit): Modifier {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val reduceMotion = LiquidGlass.prefs.reduceMotion
    val scale by animateFloatAsState(if (pressed && !reduceMotion) 1.06f else 1f, LiquidGlassMotion.bouncy(), label = "press")
    val dim by animateFloatAsState(if (pressed && reduceMotion) 0.8f else 1f, tween(durationMillis = 90), label = "pressDim")
    return this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
            alpha = dim
        }
        .clickable(interactionSource = source, indication = null, role = role, onClick = onClick)
}

/** Prominent action: accent-tinted glass. Opaque tint keeps the label at 4.5:1. */
@Composable
public fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = LiquidGlass.colors
    Box(
        modifier
            .heightIn(min = LiquidGlassSpacing.minTouch)
            .glassClickable(onClick = onClick)
            .liquidGlass(LiquidGlassShapes.button, GlassMaterial.Regular, elevation = 6.dp, tint = c.accent)
            .padding(horizontal = 18.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = c.onAccent, style = MaterialTheme.typography.titleMedium) }
}

/** Secondary action: clear glass. */
@Composable
public fun GhostButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, color: Color = LiquidGlass.colors.textPrimary) {
    Box(
        modifier
            .heightIn(min = LiquidGlassSpacing.minTouch)
            .glassClickable(onClick = onClick)
            .liquidGlass(LiquidGlassShapes.button, GlassMaterial.Clear, elevation = 3.dp)
            .padding(horizontal = 18.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = color, style = MaterialTheme.typography.titleMedium) }
}

/** Debt bar. Color is never the only signal: callers show a text status too. */
@Composable
public fun StrainBar(value: Float, due: Boolean, label: String, modifier: Modifier = Modifier) {
    val c = LiquidGlass.colors
    val v by animateFloatAsState(value.coerceIn(0f, 1f), LiquidGlassMotion.gentle(), label = "bar")
    Box(
        modifier.fillMaxWidth().height(6.dp).clip(LiquidGlassShapes.pill).background(c.track)
            .semantics {
                contentDescription = label
                progressBarRangeInfo = ProgressBarRangeInfo(v, 0f..1f)
            },
    ) {
        Box(
            Modifier.fillMaxHeight().fillMaxWidth(v).clip(LiquidGlassShapes.pill)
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
    val c = LiquidGlass.colors
    Column(modifier.fillMaxWidth()) {
        if (showDivider) Box(Modifier.fillMaxWidth().height(1.dp).background(c.track))
        Row(
            Modifier.fillMaxWidth().heightIn(min = LiquidGlassSpacing.minTouch)
                .toggleable(value = checked, role = Role.Switch, onValueChange = onChange)
                .padding(vertical = LiquidGlassSpacing.m),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(LiquidGlassSpacing.m),
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, color = c.textPrimary, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold))
                if (subtitle != null) Text(subtitle, color = c.textSecondary, style = MaterialTheme.typography.bodyMedium)
            }
            GlassSwitch(checked)
        }
    }
}

/** 52×32 pill switch. The thumb is a small glass bead. Decorative: the row handles the toggle + semantics. */
@Composable
public fun GlassSwitch(checked: Boolean, modifier: Modifier = Modifier) {
    val c = LiquidGlass.colors
    val x by animateDpAsState(if (checked) 20.dp else 0.dp, LiquidGlassMotion.snappy(), label = "thumb")
    Box(
        modifier.size(52.dp, 32.dp).clip(LiquidGlassShapes.pill).background(if (checked) c.accent else c.track).padding(3.dp),
    ) {
        Box(Modifier.offset(x = x).size(26.dp).liquidGlass(CircleShape, GlassMaterial.Clear, elevation = 3.dp, tint = Color.White.copy(alpha = 0.96f)))
    }
}

/**
 * Segmented control (prototype): track background, selected option on a glass pill.
 * [optionFontFamily] sets the font of one option's label. The language switch uses it, so "العربي" and
 * "English" each show in their own font, whatever language the app is in.
 */
@Composable
public fun <T> GlassSegmented(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    optionFontFamily: (T) -> FontFamily? = { null },
) {
    val c = LiquidGlass.colors
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(c.track).padding(3.dp).selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        options.forEach { (value, label) ->
            val isSel = value == selected
            val optionShape = RoundedCornerShape(10.dp)
            Box(
                Modifier.weight(1f).heightIn(min = 40.dp)
                    .then(if (isSel) Modifier.liquidGlass(optionShape, GlassMaterial.Clear, elevation = 2.dp, tint = c.glassSolid) else Modifier.clip(optionShape))
                    .selectable(selected = isSel, role = Role.RadioButton, onClick = { onSelect(value) }),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label, color = c.textPrimary, fontFamily = optionFontFamily(value),
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                )
            }
        }
    }
}

/** Glass pill with a colored status dot (prototype state chip). */
@Composable
public fun StatusChip(text: String, dotColor: Color, modifier: Modifier = Modifier, textColor: Color = LiquidGlass.colors.textPrimary) {
    Row(
        modifier.liquidGlass(LiquidGlassShapes.pill, GlassMaterial.Clear, elevation = 3.dp).padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(dotColor))
        Text(text, color = textColor, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold))
    }
}

/** Thin row divider used inside cards. */
@Composable
public fun GlassDivider(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(1.dp).background(LiquidGlass.colors.track))
}

@Composable
public fun ScreenHeader(title: String, subtitle: String, modifier: Modifier = Modifier, trailing: @Composable () -> Unit = {}) {
    val c = LiquidGlass.colors
    Row(modifier.fillMaxWidth().padding(vertical = LiquidGlassSpacing.s), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(subtitle, color = c.textSecondary, style = MaterialTheme.typography.bodyMedium)
            Text(title, color = c.textPrimary, style = MaterialTheme.typography.titleLarge)
        }
        trailing()
    }
}
