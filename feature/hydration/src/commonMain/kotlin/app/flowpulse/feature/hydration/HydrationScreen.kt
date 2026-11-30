package app.flowpulse.feature.hydration

import app.flowpulse.core.designsystem.component.surface
import app.flowpulse.core.designsystem.component.liquidGlass
import app.flowpulse.core.designsystem.component.glassClickable
import app.flowpulse.core.designsystem.component.SurfaceCard
import app.flowpulse.core.designsystem.component.GlassMaterial
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.flowpulse.core.domain.model.BeverageType
import app.flowpulse.core.domain.model.PaceStatus
import app.flowpulse.core.designsystem.CollectEffects
import app.flowpulse.core.designsystem.FlowPulseIcons
import app.flowpulse.core.designsystem.Illustration
import app.flowpulse.core.designsystem.IllustrationKind
import app.flowpulse.core.designsystem.LiquidGlass
import app.flowpulse.core.designsystem.LiquidGlassShapes
import app.flowpulse.core.designsystem.LiquidGlassSpacing
import app.flowpulse.core.designsystem.component.GlassDivider
import androidx.compose.ui.unit.sp
import app.flowpulse.core.designsystem.component.GlassVessel
import app.flowpulse.core.designsystem.component.ScreenHeader
import app.flowpulse.core.designsystem.component.SwitchRow
import app.flowpulse.core.designsystem.formatHm
import app.flowpulse.core.designsystem.formatLiters
import app.flowpulse.core.designsystem.formatVolume
import app.flowpulse.core.designsystem.tabular
import app.flowpulse.feature.hydration.resources.Res
import app.flowpulse.feature.hydration.resources.*
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.rememberResourceEnvironment
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

@Composable
public fun HydrationRoute(
    snackbar: SnackbarHostState,
    contentPadding: PaddingValues,
    store: HydrationStore = koinViewModel(),
) {
    val state by store.state.collectAsStateWithLifecycle()
    var splash by remember { mutableStateOf(0) }
    val env = rememberResourceEnvironment() // the app's language, not the phone's
    CollectEffects(store.effects) { effect ->
        when (effect) {
            is HydrationEffect.Splash -> splash++
            is HydrationEffect.ShowSaveError -> snackbar.showSnackbar(getString(env, Res.string.error_save))
            is HydrationEffect.ShowUndo -> {
                val msg = if (effect.isCoffee) getString(env, Res.string.coffee_snack)
                else getString(env, Res.string.logged_snack, formatVolume(effect.amount.value))
                val result = snackbar.showSnackbar(msg, actionLabel = getString(env, Res.string.undo), duration = SnackbarDuration.Short)
                if (result == SnackbarResult.ActionPerformed) store.onIntent(HydrationIntent.Undo(effect.logId))
            }
        }
    }
    HydrationScreen(state, splash, store::onIntent, contentPadding)
}

@Composable
public fun HydrationScreen(
    state: HydrationUiState,
    splashKey: Int,
    onIntent: (HydrationIntent) -> Unit,
    contentPadding: PaddingValues = PaddingValues(),
) {
    val c = LiquidGlass.colors
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(contentPadding).padding(horizontal = LiquidGlassSpacing.screenMargin),
        verticalArrangement = Arrangement.spacedBy(LiquidGlassSpacing.m),
    ) {
        ScreenHeader(
            title = stringResource(Res.string.water_title),
            subtitle = stringResource(
                Res.string.water_subtitle,
                formatHm(state.workStart.hour, state.workStart.minute),
                formatHm(state.workEnd.hour, state.workEnd.minute),
            ),
        )
        Row(verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                Text(
                    formatLiters(state.logged.value), color = c.textPrimary,
                    style = MaterialTheme.typography.displayLarge.tabular.copy(fontSize = 32.sp, lineHeight = 38.sp),
                )
                Text(
                    if (state.coffeeOffset.value > 0) stringResource(Res.string.water_of_goal_coffee, formatLiters(state.totalGoal.value), formatVolume(state.coffeeOffset.value))
                    else stringResource(Res.string.water_of_goal, formatLiters(state.totalGoal.value)),
                    style = MaterialTheme.typography.bodyMedium, color = c.textSecondary,
                )
            }
            val (paceText, paceColor) = when (state.pace) {
                PaceStatus.OnTrack -> stringResource(Res.string.pace_on_track) to c.boundary
                PaceStatus.Behind -> stringResource(Res.string.pace_behind) to c.due
                PaceStatus.GoalReached -> stringResource(Res.string.pace_done) to c.boundary
            }
            Text(
                paceText, color = paceColor, style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.liquidGlass(LiquidGlassShapes.pill, GlassMaterial.Clear, elevation = 3.dp).padding(horizontal = 12.dp, vertical = 6.dp),
            )
        }
        val pct = (state.fillFraction * 100).toInt()
        val vesselA11y = stringResource(Res.string.vessel_a11y, pct)
        GlassVessel(
            fill = state.fillFraction, splashKey = splashKey.takeIf { it > 0 },
            modifier = Modifier.align(Alignment.CenterHorizontally).size(220.dp, 260.dp)
                .semantics { contentDescription = vesselA11y },
        )
        Row(horizontalArrangement = Arrangement.spacedBy(LiquidGlassSpacing.s)) {
            state.vessels.forEach { v ->
                VesselButton(v, Modifier.weight(1f)) { onIntent(HydrationIntent.TapVessel(v)) }
            }
        }
        Row(
            Modifier.fillMaxWidth().surface().clickable(role = Role.Button) { onIntent(HydrationIntent.LogCoffee) }
                .padding(LiquidGlassSpacing.l),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(FlowPulseIcons.Coffee, null, tint = c.due, modifier = Modifier.size(26.dp))
            Spacer(Modifier.width(LiquidGlassSpacing.m))
            Column {
                Text(stringResource(Res.string.coffee_title), style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                Text(stringResource(Res.string.coffee_subtitle), style = MaterialTheme.typography.bodyMedium, color = c.textSecondary)
            }
        }
        SurfaceCard {
            Column {
                SwitchRow(stringResource(Res.string.bundle_title), stringResource(Res.string.bundle_subtitle), state.bundleWithEyeBreaks, { onIntent(HydrationIntent.SetBundling(it)) })
                SwitchRow(stringResource(Res.string.wind_down_title), stringResource(Res.string.wind_down_subtitle), state.eveningWindDown, { onIntent(HydrationIntent.SetEveningWindDown(it)) }, showDivider = true)
            }
        }
        SurfaceCard {
            Column(verticalArrangement = Arrangement.spacedBy(LiquidGlassSpacing.s)) {
                Text(stringResource(Res.string.log_title), style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                if (state.recentLogs.isEmpty()) {
                    Illustration(
                        IllustrationKind.EmptyWater,
                        Modifier.align(Alignment.CenterHorizontally).widthIn(max = 200.dp).fillMaxWidth(),
                    )
                    Text(
                        stringResource(Res.string.log_empty),
                        color = c.textSecondary,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.align(Alignment.CenterHorizontally),
                    )
                }
                // Prototype row: "Glass            13:30 · 250 ml"
                state.recentLogs.forEachIndexed { i, log ->
                    if (i > 0) GlassDivider()
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(logLabel(log), color = c.textPrimary, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                        Text(
                            "${formatHm(log.time.hour, log.time.minute)} · ${formatVolume(log.amount.value)}",
                            color = c.textSecondary, style = MaterialTheme.typography.bodyMedium.tabular,
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(LiquidGlassSpacing.xl))
    }
}

@Composable
private fun logLabel(log: LogUiModel): String = when {
    log.beverage == BeverageType.CoffeeTea -> stringResource(Res.string.log_coffee)
    log.amount == VesselId.Sip.amount -> stringResource(Res.string.vessel_sip)
    log.amount == VesselId.Glass.amount -> stringResource(Res.string.vessel_glass)
    log.amount == VesselId.Bottle.amount -> stringResource(Res.string.vessel_bottle)
    else -> stringResource(Res.string.log_water)
}

@Composable
private fun VesselButton(v: VesselId, modifier: Modifier, onClick: () -> Unit) {
    val c = LiquidGlass.colors
    val label = when (v) {
        VesselId.Sip -> stringResource(Res.string.vessel_sip)
        VesselId.Glass -> stringResource(Res.string.vessel_glass)
        VesselId.Bottle -> stringResource(Res.string.vessel_bottle)
    }
    val icon = when (v) { VesselId.Sip -> FlowPulseIcons.Droplet; VesselId.Glass -> FlowPulseIcons.Glass; VesselId.Bottle -> FlowPulseIcons.Bottle }
    Column(
        modifier.heightIn(min = 84.dp).glassClickable(onClick = onClick).liquidGlass(LiquidGlassShapes.card, GlassMaterial.Clear, elevation = 6.dp).padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(icon, null, tint = c.accent, modifier = Modifier.size(26.dp))
        Text("+${v.amount.value}", style = MaterialTheme.typography.titleMedium.tabular, color = c.textPrimary)
        Text(label, style = MaterialTheme.typography.labelMedium, color = c.textSecondary)
    }
}
