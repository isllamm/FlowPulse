package app.flowpulse.feature.flowsession

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.flowpulse.core.domain.model.Boundary
import app.flowpulse.core.domain.model.RitualKind
import app.flowpulse.core.domain.model.StrainKind
import app.flowpulse.core.designsystem.CollectEffects
import app.flowpulse.core.designsystem.FlowPulseIcons
import app.flowpulse.core.designsystem.WaterGlass
import app.flowpulse.core.designsystem.WaterGlassShapes
import app.flowpulse.core.designsystem.WaterGlassSpacing
import app.flowpulse.core.designsystem.component.GhostButton
import app.flowpulse.core.designsystem.component.GlassCard
import app.flowpulse.core.designsystem.component.LiquidOrb
import app.flowpulse.core.designsystem.component.PrimaryButton
import app.flowpulse.core.designsystem.component.ScreenHeader
import app.flowpulse.core.designsystem.component.StrainBar
import app.flowpulse.core.designsystem.component.waterGlass
import app.flowpulse.core.designsystem.tabular
import app.flowpulse.feature.flowsession.resources.Res
import app.flowpulse.feature.flowsession.resources.*
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

@Composable
public fun FlowRoute(
    contentPadding: PaddingValues,
    onOpenRitual: (RitualKind, Boundary?) -> Unit,
    onOpenSettings: () -> Unit,
    store: FlowStore = koinViewModel(),
) {
    val state by store.state.collectAsStateWithLifecycle()
    CollectEffects(store.effects) { e ->
        when (e) { is FlowEffect.OpenRitual -> onOpenRitual(e.ritual, e.trigger) }
    }
    FlowScreen(state, store::onIntent, onOpenSettings, contentPadding)
}

@Composable
public fun FlowScreen(
    state: FlowUiState,
    onIntent: (FlowIntent) -> Unit,
    onOpenSettings: () -> Unit,
    contentPadding: PaddingValues = PaddingValues(),
) {
    val c = WaterGlass.colors
    val boundary = state.flow as? FlowUi.BoundaryOpen
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(contentPadding).padding(horizontal = WaterGlassSpacing.screenMargin),
        verticalArrangement = Arrangement.spacedBy(WaterGlassSpacing.m),
    ) {
        ScreenHeader(stringResource(Res.string.flow_title), stringResource(Res.string.flow_subtitle)) {
            IconButton(onClick = onOpenSettings, modifier = Modifier.waterGlass(WaterGlassShapes.pill, elevation = 2.dp)) {
                Icon(FlowPulseIcons.Settings, contentDescription = "Settings", tint = c.textPrimary)
            }
        }
        val chip = when (state.flow) {
            FlowUi.Focus -> stringResource(Res.string.state_focus)
            FlowUi.Meeting -> stringResource(Res.string.state_meeting)
            is FlowUi.BoundaryOpen -> stringResource(Res.string.state_boundary)
        }
        Text(
            chip, color = if (boundary != null) c.boundary else c.textPrimary, style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.align(Alignment.CenterHorizontally)
                .waterGlass(WaterGlassShapes.pill, elevation = 2.dp).padding(horizontal = 14.dp, vertical = 8.dp)
                .semantics { liveRegion = LiveRegionMode.Polite },
        )
        val pct = (state.readiness * 100).toInt()
        val orbA11y = stringResource(Res.string.orb_a11y, pct)
        Box(Modifier.align(Alignment.CenterHorizontally).size(250.dp).clearAndSetSemantics { contentDescription = orbA11y }, contentAlignment = Alignment.Center) {
            LiquidOrb(level = state.readiness, boundaryOpen = boundary != null, swellKey = boundary, modifier = Modifier.fillMaxSize())
            // Text sits on a strong glass lens so it keeps 4.5:1 contrast over any water level.
            Column(
                Modifier.waterGlass(androidx.compose.foundation.shape.RoundedCornerShape(28.dp), strong = true, elevation = 0.dp)
                    .padding(horizontal = 18.dp, vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("$pct%", style = MaterialTheme.typography.displayLarge.tabular, color = c.textPrimary)
                Text(
                    stringResource(if (boundary != null) Res.string.orb_break_open else Res.string.orb_ready),
                    style = MaterialTheme.typography.labelLarge, color = if (boundary != null) c.boundary else c.textSecondary,
                )
            }
        }
        AnimatedVisibility(visible = boundary != null && state.suggestion != null) {
            val s = state.suggestion
            GlassCard(strong = true) {
                Column(verticalArrangement = Arrangement.spacedBy(WaterGlassSpacing.s)) {
                    Text(stringResource(Res.string.banner_title), style = MaterialTheme.typography.titleMedium, color = c.boundary)
                    val lead = when (boundary?.boundary) {
                        Boundary.Commit -> stringResource(Res.string.banner_commit)
                        Boundary.BuildWait -> stringResource(Res.string.banner_build)
                        Boundary.MeetingEnd -> stringResource(Res.string.banner_meeting_end)
                        Boundary.IdlePause, null -> stringResource(Res.string.banner_idle)
                    }
                    val tail = stringResource(if (s?.isCombo == true) Res.string.banner_combo else Res.string.banner_single)
                    Text("$lead $tail", style = MaterialTheme.typography.bodyLarge, color = c.textSecondary)
                    Row(horizontalArrangement = Arrangement.spacedBy(WaterGlassSpacing.s)) {
                        PrimaryButton(stringResource(if (s?.isCombo == true) Res.string.start_combo else Res.string.start_single), { onIntent(FlowIntent.StartSuggestion) })
                        GhostButton(stringResource(Res.string.later), { onIntent(FlowIntent.Dismiss) })
                    }
                }
            }
        }
        state.strain.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(WaterGlassSpacing.s)) {
                row.forEach { StrainPill(it, Modifier.weight(1f)) }
            }
        }
        Spacer(Modifier.height(WaterGlassSpacing.xl))
    }
}

@Composable
private fun StrainPill(s: StrainUi, modifier: Modifier) {
    val c = WaterGlass.colors
    val (name, icon) = when (s.kind) {
        StrainKind.Eyes -> stringResource(Res.string.strain_eyes) to FlowPulseIcons.Eye
        StrainKind.Water -> stringResource(Res.string.strain_water) to FlowPulseIcons.Droplet
        StrainKind.Wrists -> stringResource(Res.string.strain_wrists) to FlowPulseIcons.Wrist
        StrainKind.Neck -> stringResource(Res.string.strain_neck) to FlowPulseIcons.Neck
    }
    val (status, statusColor) = when (s.status) {
        StrainStatus.Ok -> stringResource(Res.string.status_ok) to c.textSecondary
        StrainStatus.Soon -> stringResource(Res.string.status_soon) to c.accent
        StrainStatus.Due -> stringResource(Res.string.status_due) to c.due
    }
    GlassCard(modifier, padding = WaterGlassSpacing.m) {
        Column(verticalArrangement = Arrangement.spacedBy(WaterGlassSpacing.s)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, null, tint = c.textPrimary, modifier = Modifier.size(20.dp))
                Text(name, style = MaterialTheme.typography.titleMedium, color = c.textPrimary, modifier = Modifier.padding(start = 8.dp).weight(1f))
                Text(status, style = MaterialTheme.typography.labelLarge, color = statusColor)
            }
            StrainBar(s.ratio, due = s.status == StrainStatus.Due, label = "$name $status", modifier = Modifier.fillMaxWidth())
        }
    }
}
