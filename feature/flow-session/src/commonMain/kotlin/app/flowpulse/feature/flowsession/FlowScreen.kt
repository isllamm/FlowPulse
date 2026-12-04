package app.flowpulse.feature.flowsession

import app.flowpulse.core.designsystem.component.SurfaceCard
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import app.flowpulse.core.domain.model.PauseOption
import kotlinx.datetime.isoDayNumber
import app.flowpulse.core.domain.model.RitualKind
import app.flowpulse.core.domain.model.StrainKind
import app.flowpulse.core.designsystem.CollectEffects
import app.flowpulse.core.designsystem.FlowPulseIcons
import app.flowpulse.core.designsystem.LiquidGlass
import app.flowpulse.core.designsystem.LiquidGlassShapes
import app.flowpulse.core.designsystem.LiquidGlassSpacing
import app.flowpulse.core.designsystem.component.GhostButton
import app.flowpulse.core.designsystem.component.ReadinessRing
import app.flowpulse.core.designsystem.component.GlassDivider
import app.flowpulse.core.designsystem.component.surface
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import app.flowpulse.core.designsystem.component.PrimaryButton
import app.flowpulse.core.designsystem.component.ScreenHeader
import app.flowpulse.core.designsystem.component.StatusChip
import app.flowpulse.core.designsystem.component.StrainBar
import app.flowpulse.core.designsystem.formatHm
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

@OptIn(ExperimentalLayoutApi::class)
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
        val days = listOf(Res.string.day_1, Res.string.day_2, Res.string.day_3, Res.string.day_4, Res.string.day_5, Res.string.day_6, Res.string.day_7)
        val subtitle = state.now?.let { "${stringResource(days[it.dayOfWeek.isoDayNumber - 1])} · ${formatHm(it.hour, it.minute)}" }
            ?: stringResource(Res.string.flow_subtitle)
        ScreenHeader(stringResource(Res.string.flow_title), subtitle) {
            IconButton(
                onClick = onOpenSettings,
                modifier = Modifier.size(LiquidGlassSpacing.minTouch).surface(LiquidGlassShapes.button, elevation = 0.dp),
            ) {
                Icon(FlowPulseIcons.Settings, contentDescription = stringResource(Res.string.settings), tint = c.textPrimary, modifier = Modifier.size(22.dp))
            }
        }

        // Calm ring: readiness as one number. No liquid, no shimmer (Phase 6.5).
        val pct = (state.readiness * 100).toInt()
        val ringA11y = stringResource(Res.string.orb_a11y, pct)
        ReadinessRing(
            progress = state.readiness,
            modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 4.dp).size(200.dp)
                .clearAndSetSemantics { contentDescription = ringA11y },
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("$pct%", color = c.textPrimary, style = MaterialTheme.typography.displayLarge.tabular)
                Text(
                    stringResource(if (boundary != null) Res.string.orb_break_open else Res.string.orb_ready),
                    style = MaterialTheme.typography.bodyMedium, color = c.textSecondary,
                )
            }
        }

        val (status, dot) = when {
            state.pausedUntil != null -> stringResource(Res.string.state_paused_until, formatHm(state.pausedUntil.hour, state.pausedUntil.minute)) to c.textSecondary
            state.isDayOff -> stringResource(Res.string.state_day_off) to c.textSecondary
            state.flow is FlowUi.Focus -> stringResource(Res.string.state_focus) to c.accent
            state.flow is FlowUi.Meeting -> stringResource(Res.string.state_meeting) to c.textSecondary
            else -> stringResource(Res.string.state_boundary) to c.due
        }
        StatusChip(
            status, dotColor = dot,
            modifier = Modifier.align(Alignment.CenterHorizontally).semantics { liveRegion = LiveRegionMode.Polite },
        )

        // Keep the last open banner payload during exit animation so Dismiss doesn't flash "Nothing is due yet".
        var lastBoundary by remember { mutableStateOf<FlowUi.BoundaryOpen?>(null) }
        var lastSuggestion by remember { mutableStateOf<SuggestionUi?>(null) }
        if (boundary != null) {
            lastBoundary = boundary
            lastSuggestion = state.suggestion
        }
        AnimatedVisibility(visible = boundary != null && state.pausedUntil == null) {
            val shownBoundary = boundary ?: lastBoundary
            val s = if (boundary != null) state.suggestion else lastSuggestion
            SurfaceCard {
                if (s == null) {
                    Column(verticalArrangement = Arrangement.spacedBy(LiquidGlassSpacing.s)) {
                        Text(stringResource(Res.string.banner_none), style = MaterialTheme.typography.bodyLarge, color = c.textSecondary)
                        GhostButton(stringResource(Res.string.ok), { onIntent(FlowIntent.Dismiss) })
                    }
                    return@SurfaceCard
                }
                Column(verticalArrangement = Arrangement.spacedBy(LiquidGlassSpacing.s)) {
                    Text(stringResource(Res.string.banner_title), style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                    val lead = when (shownBoundary?.boundary) {
                        Boundary.Commit -> stringResource(Res.string.banner_commit)
                        Boundary.BuildWait -> stringResource(Res.string.banner_build)
                        Boundary.MeetingEnd -> stringResource(Res.string.banner_meeting_end)
                        Boundary.IdlePause, null -> stringResource(Res.string.banner_idle)
                    }
                    val tail = stringResource(if (s.isCombo) Res.string.banner_combo else Res.string.banner_single)
                    Text("$lead $tail", style = MaterialTheme.typography.bodyLarge, color = c.textSecondary)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(LiquidGlassSpacing.s), verticalArrangement = Arrangement.spacedBy(LiquidGlassSpacing.s)) {
                        PrimaryButton(stringResource(if (s.isCombo) Res.string.start_combo else Res.string.start_single), { onIntent(FlowIntent.StartSuggestion) })
                        GhostButton(stringResource(Res.string.snooze_15m), { onIntent(FlowIntent.SnoozeSuggestion) })
                        GhostButton(stringResource(Res.string.later), { onIntent(FlowIntent.Dismiss) })
                    }
                }
            }
        }

        // All four strains in one quiet card: name, thin bar, status word.
        SurfaceCard(padding = LiquidGlassSpacing.l) {
            Column {
                state.strain.forEachIndexed { i, s ->
                    if (i > 0) GlassDivider()
                    StrainRow(s)
                }
            }
        }

        // Quick temporary pause without turning nudges off completely (Phase 9).
        SurfaceCard(padding = LiquidGlassSpacing.l) {
            if (state.pausedUntil != null) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(LiquidGlassSpacing.s)) {
                    Text(
                        stringResource(Res.string.state_paused_until, formatHm(state.pausedUntil.hour, state.pausedUntil.minute)),
                        style = MaterialTheme.typography.bodyMedium,
                        color = c.textSecondary,
                        modifier = Modifier.weight(1f),
                    )
                    GhostButton(stringResource(Res.string.pause_resume), { onIntent(FlowIntent.Pause(null)) })
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(LiquidGlassSpacing.s)) {
                    Text(stringResource(Res.string.pause_title), style = MaterialTheme.typography.bodyMedium, color = c.textSecondary)
                    Row(horizontalArrangement = Arrangement.spacedBy(LiquidGlassSpacing.s), modifier = Modifier.fillMaxWidth()) {
                        GhostButton(stringResource(Res.string.pause_1h), { onIntent(FlowIntent.Pause(PauseOption.OneHour)) }, Modifier.weight(1f))
                        GhostButton(stringResource(Res.string.pause_2h), { onIntent(FlowIntent.Pause(PauseOption.TwoHours)) }, Modifier.weight(1f))
                        GhostButton(stringResource(Res.string.pause_today), { onIntent(FlowIntent.Pause(PauseOption.RestOfToday)) }, Modifier.weight(1f))
                    }
                }
            }
        }

        val h = state.sessionMinutes / 60; val m = state.sessionMinutes % 60
        Text(
            "${stringResource(Res.string.today_title)}: " +
                stringResource(Res.string.today_body, stringResource(Res.string.duration_hm, h.toInt(), m.toInt()), state.breaksToday),
            style = MaterialTheme.typography.bodyMedium.tabular, color = c.textSecondary,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
        Spacer(Modifier.height(LiquidGlassSpacing.xl))
    }
}

@Composable
private fun StrainRow(s: StrainUi) {
    val c = LiquidGlass.colors
    val name = when (s.kind) {
        StrainKind.Eyes -> stringResource(Res.string.strain_eyes)
        StrainKind.Water -> stringResource(Res.string.strain_water)
        StrainKind.Wrists -> stringResource(Res.string.strain_wrists)
        StrainKind.Neck -> stringResource(Res.string.strain_neck)
    }
    val (status, statusColor) = when (s.status) {
        StrainStatus.Ok -> stringResource(Res.string.status_ok) to c.textSecondary
        StrainStatus.Soon -> stringResource(Res.string.status_soon) to c.textSecondary
        StrainStatus.Due -> stringResource(Res.string.status_due) to c.due
    }
    Row(
        Modifier.fillMaxWidth().heightIn(min = LiquidGlassSpacing.minTouch),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(LiquidGlassSpacing.m),
    ) {
        Text(name, style = MaterialTheme.typography.bodyLarge, color = c.textPrimary, modifier = Modifier.widthIn(min = 64.dp))
        StrainBar(s.ratio, due = s.status == StrainStatus.Due, label = "$name $status", modifier = Modifier.weight(1f))
        Text(
            status, style = MaterialTheme.typography.bodyMedium, color = statusColor,
            fontWeight = if (s.status == StrainStatus.Due) FontWeight.Medium else null,
            modifier = Modifier.widthIn(min = 48.dp), textAlign = TextAlign.End,
        )
    }
}
