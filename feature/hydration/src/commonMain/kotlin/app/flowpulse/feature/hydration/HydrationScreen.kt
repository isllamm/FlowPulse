package app.flowpulse.feature.hydration

import app.flowpulse.core.designsystem.component.surface
import app.flowpulse.core.designsystem.component.glassClickable
import app.flowpulse.core.designsystem.component.SurfaceCard
import androidx.compose.foundation.clickable
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import app.flowpulse.core.designsystem.LiquidGlassMotion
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
import app.flowpulse.core.designsystem.LiquidGlass
import app.flowpulse.core.designsystem.LiquidGlassShapes
import app.flowpulse.core.designsystem.LiquidGlassSpacing
import app.flowpulse.core.designsystem.component.GlassDivider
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
    val reduceMotion = LiquidGlass.prefs.reduceMotion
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

        // One big number and one bar (Phase 6.5): replaces the animated glass with bubbles.
        val pct = (state.fillFraction * 100).toInt()
        val progressA11y = stringResource(Res.string.vessel_a11y, pct)
        // A logged drink gives the number a small, calm lift instead of the old splash.
        val lift = remember { Animatable(1f) }
        LaunchedEffect(splashKey) {
            if (splashKey > 0 && !reduceMotion) {
                lift.snapTo(1.04f)
                lift.animateTo(1f, LiquidGlassMotion.gentle())
            }
        }
        SurfaceCard {
            Column(verticalArrangement = Arrangement.spacedBy(LiquidGlassSpacing.m)) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            formatLiters(state.logged.value), color = c.textPrimary,
                            style = MaterialTheme.typography.displayLarge.tabular,
                            modifier = Modifier.graphicsLayer { scaleX = lift.value; scaleY = lift.value },
                        )
                        Text(
                            if (state.coffeeOffset.value > 0) stringResource(Res.string.water_of_goal_coffee, formatLiters(state.totalGoal.value), formatVolume(state.coffeeOffset.value))
                            else stringResource(Res.string.water_of_goal, formatLiters(state.totalGoal.value)),
                            style = MaterialTheme.typography.bodyMedium, color = c.textSecondary,
                        )
                    }
                    val (paceText, paceColor) = when (state.pace) {
                        PaceStatus.OnTrack -> stringResource(Res.string.pace_on_track) to c.textSecondary
                        PaceStatus.Behind -> stringResource(Res.string.pace_behind) to c.due
                        PaceStatus.GoalReached -> stringResource(Res.string.pace_done) to c.accent
                    }
                    Text(paceText, color = paceColor, style = MaterialTheme.typography.bodyMedium)
                }
                WaterBar(state.fillFraction, Modifier.semantics { contentDescription = progressA11y })
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(LiquidGlassSpacing.s)) {
            state.vessels.forEach { v ->
                VesselButton(v, Modifier.weight(1f)) { onIntent(HydrationIntent.TapVessel(v)) }
            }
        }

        Row(
            Modifier.fillMaxWidth().glassClickable(onClick = { onIntent(HydrationIntent.LogCoffee) }).surface()
                .padding(LiquidGlassSpacing.l),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(FlowPulseIcons.Coffee, null, tint = c.textSecondary, modifier = Modifier.size(24.dp))
            Spacer(Modifier.width(LiquidGlassSpacing.m))
            Column {
                Text(stringResource(Res.string.coffee_title), style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                Text(stringResource(Res.string.coffee_subtitle), style = MaterialTheme.typography.bodyMedium, color = c.textSecondary)
            }
        }

        // Today's log: folded by default, so the screen stays short.
        var logOpen by rememberSaveable { mutableStateOf(false) }
        SurfaceCard {
            Column(verticalArrangement = Arrangement.spacedBy(LiquidGlassSpacing.s)) {
                Row(
                    Modifier.fillMaxWidth().heightIn(min = LiquidGlassSpacing.minTouch)
                        .clickable(role = Role.Button) { logOpen = !logOpen },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(stringResource(Res.string.log_title), style = MaterialTheme.typography.titleMedium, color = c.textPrimary, modifier = Modifier.weight(1f))
                    Text("${state.recentLogs.size}", style = MaterialTheme.typography.bodyMedium.tabular, color = c.textSecondary)
                    Text(if (logOpen) "  ▴" else "  ▾", color = c.textSecondary)
                }
                AnimatedVisibility(logOpen) {
                    Column(verticalArrangement = Arrangement.spacedBy(LiquidGlassSpacing.s)) {
                        if (state.recentLogs.isEmpty()) {
                            Text(stringResource(Res.string.log_empty), color = c.textSecondary, style = MaterialTheme.typography.bodyMedium)
                        }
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
            }
        }

        // Moves to Settings → "My day" in Phase 8.
        SurfaceCard {
            Column {
                SwitchRow(stringResource(Res.string.bundle_title), stringResource(Res.string.bundle_subtitle), state.bundleWithEyeBreaks, { onIntent(HydrationIntent.SetBundling(it)) })
                SwitchRow(stringResource(Res.string.wind_down_title), stringResource(Res.string.wind_down_subtitle), state.eveningWindDown, { onIntent(HydrationIntent.SetEveningWindDown(it)) }, showDivider = true)
            }
        }
        Spacer(Modifier.height(LiquidGlassSpacing.xl))
    }
}

/** Flat progress bar for water. The number above it is the real value; the bar is a quick read. */
@Composable
private fun WaterBar(fraction: Float, modifier: Modifier = Modifier) {
    val c = LiquidGlass.colors
    val reduceMotion = LiquidGlass.prefs.reduceMotion
    val v by animateFloatAsState(fraction.coerceIn(0f, 1f), if (reduceMotion) snap() else LiquidGlassMotion.gentle(), label = "water")
    Box(modifier.fillMaxWidth().height(10.dp).clip(LiquidGlassShapes.pill).background(c.track)) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(v).clip(LiquidGlassShapes.pill).background(c.waterTop))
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
        modifier.heightIn(min = 84.dp).glassClickable(onClick = onClick).surface(LiquidGlassShapes.card).padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(icon, null, tint = c.accent, modifier = Modifier.size(24.dp))
        // Left-to-right isolate keeps "+" before the number in Arabic.
        Text("\u2066+${v.amount.value}\u2069", style = MaterialTheme.typography.titleMedium.tabular, color = c.textPrimary)
        Text(label, style = MaterialTheme.typography.labelMedium, color = c.textSecondary)
    }
}
