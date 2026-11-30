package app.flowpulse.feature.flowsession

import app.flowpulse.core.designsystem.component.liquidGlass
import app.flowpulse.core.designsystem.component.SurfaceCard
import app.flowpulse.core.designsystem.component.GlassMaterial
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
import kotlinx.datetime.isoDayNumber
import app.flowpulse.core.domain.model.RitualKind
import app.flowpulse.core.domain.model.StrainKind
import app.flowpulse.core.designsystem.CollectEffects
import app.flowpulse.core.designsystem.FlowPulseIcons
import app.flowpulse.core.designsystem.LiquidGlass
import app.flowpulse.core.designsystem.LiquidGlassShapes
import app.flowpulse.core.designsystem.LiquidGlassSpacing
import app.flowpulse.core.designsystem.component.GhostButton
import app.flowpulse.core.designsystem.component.LiquidOrb
import app.flowpulse.core.designsystem.component.PrimaryButton
import app.flowpulse.core.designsystem.component.ScreenHeader
import app.flowpulse.core.designsystem.component.StatusChip
import app.flowpulse.core.designsystem.component.StrainBar
import app.flowpulse.core.designsystem.formatHm
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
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
    val c = LiquidGlass.colors
    val boundary = state.flow as? FlowUi.BoundaryOpen
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(contentPadding).padding(horizontal = LiquidGlassSpacing.screenMargin),
        verticalArrangement = Arrangement.spacedBy(LiquidGlassSpacing.m),
    ) {
        // Prototype header: "Tuesday · 14:20"
        val days = listOf(Res.string.day_1, Res.string.day_2, Res.string.day_3, Res.string.day_4, Res.string.day_5, Res.string.day_6, Res.string.day_7)
        val subtitle = state.now?.let { "${stringResource(days[it.dayOfWeek.isoDayNumber - 1])} · ${formatHm(it.hour, it.minute)}" }
            ?: stringResource(Res.string.flow_subtitle)
        ScreenHeader(stringResource(Res.string.flow_title), subtitle) {
            IconButton(onClick = onOpenSettings, modifier = Modifier.size(44.dp).liquidGlass(LiquidGlassShapes.pill, GlassMaterial.Clear, elevation = 3.dp)) {
                Icon(FlowPulseIcons.Settings, contentDescription = stringResource(Res.string.settings), tint = c.textPrimary, modifier = Modifier.size(22.dp))
            }
        }
        val (chip, dot) = when (state.flow) {
            FlowUi.Focus -> stringResource(Res.string.state_focus) to c.accent
            FlowUi.Meeting -> stringResource(Res.string.state_meeting) to c.textSecondary
            is FlowUi.BoundaryOpen -> stringResource(Res.string.state_boundary) to c.boundary
        }
        StatusChip(
            chip, dotColor = dot,
            modifier = Modifier.align(Alignment.CenterHorizontally).semantics { liveRegion = LiveRegionMode.Polite },
        )
        val pct = (state.readiness * 100).toInt()
        val orbA11y = stringResource(Res.string.orb_a11y, pct)
        Box(Modifier.align(Alignment.CenterHorizontally).size(250.dp).clearAndSetSemantics { contentDescription = orbA11y }, contentAlignment = Alignment.Center) {
            LiquidOrb(level = state.readiness, boundaryOpen = boundary != null, swellKey = boundary, modifier = Modifier.fillMaxSize())
            // Prototype style: plain number + small glass pill. A soft glass-colored halo keeps the
            // number readable when the liquid rises behind it.
            // When the liquid rises behind the number, add a soft glass backing to keep 4.5:1 contrast.
            val covered = state.readiness > 0.42f
            Column(
                Modifier.then(
                    if (covered) Modifier.clip(androidx.compose.foundation.shape.RoundedCornerShape(26.dp))
                        .background(c.glassFillStrong).padding(horizontal = 16.dp, vertical = 6.dp) else Modifier,
                ),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    "$pct%", color = c.textPrimary,
                    style = MaterialTheme.typography.displayLarge.tabular.copy(
                        shadow = androidx.compose.ui.graphics.Shadow(c.glassFillStrong, blurRadius = 18f),
                    ),
                )
                Text(
                    stringResource(if (boundary != null) Res.string.orb_break_open else Res.string.orb_ready),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold),
                    color = c.textPrimary,
                    modifier = Modifier.clip(LiquidGlassShapes.pill).background(c.glassFillStrong).padding(horizontal = 10.dp, vertical = 2.dp),
                )
            }
        }
        AnimatedVisibility(visible = boundary != null) {
            val s = state.suggestion
            SurfaceCard {
                if (s == null) {
                    Column(verticalArrangement = Arrangement.spacedBy(LiquidGlassSpacing.s)) {
                        Text(stringResource(Res.string.banner_none), style = MaterialTheme.typography.bodyLarge, color = c.textSecondary)
                        GhostButton(stringResource(Res.string.ok), { onIntent(FlowIntent.Dismiss) })
                    }
                    return@SurfaceCard
                }
                Column(verticalArrangement = Arrangement.spacedBy(LiquidGlassSpacing.s)) {
                    Text(stringResource(Res.string.banner_title), style = MaterialTheme.typography.titleMedium, color = c.boundary)
                    val lead = when (boundary?.boundary) {
                        Boundary.Commit -> stringResource(Res.string.banner_commit)
                        Boundary.BuildWait -> stringResource(Res.string.banner_build)
                        Boundary.MeetingEnd -> stringResource(Res.string.banner_meeting_end)
                        Boundary.IdlePause, null -> stringResource(Res.string.banner_idle)
                    }
                    val tail = stringResource(if (s?.isCombo == true) Res.string.banner_combo else Res.string.banner_single)
                    Text("$lead $tail", style = MaterialTheme.typography.bodyLarge, color = c.textSecondary)
                    Row(horizontalArrangement = Arrangement.spacedBy(LiquidGlassSpacing.s)) {
                        PrimaryButton(stringResource(if (s?.isCombo == true) Res.string.start_combo else Res.string.start_single), { onIntent(FlowIntent.StartSuggestion) })
                        GhostButton(stringResource(Res.string.later), { onIntent(FlowIntent.Dismiss) })
                    }
                }
            }
        }
        state.strain.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { StrainPill(it, Modifier.weight(1f)) }
            }
        }
        SurfaceCard {
            Column {
                Text(stringResource(Res.string.today_title), style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                val h = state.sessionMinutes / 60; val m = state.sessionMinutes % 60
                Text(
                    stringResource(Res.string.today_body, stringResource(Res.string.duration_hm, h.toInt(), m.toInt()), state.breaksToday),
                    style = MaterialTheme.typography.bodyMedium.tabular, color = c.textSecondary,
                )
            }
        }
        Spacer(Modifier.height(LiquidGlassSpacing.xl))
    }
}

@Composable
private fun StrainPill(s: StrainUi, modifier: Modifier) {
    val c = LiquidGlass.colors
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
    SurfaceCard(modifier, padding = LiquidGlassSpacing.m) {
        Column(verticalArrangement = Arrangement.spacedBy(LiquidGlassSpacing.s)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, null, tint = c.textPrimary, modifier = Modifier.size(20.dp))
                Text(name, style = MaterialTheme.typography.titleMedium, color = c.textPrimary, modifier = Modifier.padding(start = 8.dp).weight(1f))
                Text(status, style = MaterialTheme.typography.labelLarge, color = statusColor)
            }
            StrainBar(s.ratio, due = s.status == StrainStatus.Due, label = "$name $status", modifier = Modifier.fillMaxWidth())
        }
    }
}
