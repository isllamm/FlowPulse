package app.flowpulse.feature.hydration

import app.flowpulse.core.designsystem.component.surface
import app.flowpulse.core.designsystem.component.glassClickable
import app.flowpulse.core.designsystem.component.SurfaceCard
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.flowpulse.core.domain.model.BeverageType
import app.flowpulse.core.domain.model.Milliliters
import app.flowpulse.core.domain.model.PaceStatus
import app.flowpulse.core.domain.model.VesselPreset
import app.flowpulse.core.designsystem.CollectEffects
import app.flowpulse.core.designsystem.FlowPulseIcons
import app.flowpulse.core.designsystem.LiquidGlass
import app.flowpulse.core.designsystem.LiquidGlassShapes
import app.flowpulse.core.designsystem.LiquidGlassSpacing
import app.flowpulse.core.designsystem.component.GhostButton
import app.flowpulse.core.designsystem.component.GlassDivider
import app.flowpulse.core.designsystem.component.GlassSegmented
import app.flowpulse.core.designsystem.component.ScreenHeader
import app.flowpulse.core.designsystem.formatHm
import app.flowpulse.core.designsystem.formatLiters
import app.flowpulse.core.designsystem.formatVolume
import app.flowpulse.core.designsystem.tabular
import app.flowpulse.feature.hydration.resources.Res
import app.flowpulse.feature.hydration.resources.*
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalTime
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
    val scope = rememberCoroutineScope()
    var snackbarJob by remember { mutableStateOf<Job?>(null) }
    CollectEffects(store.effects) { effect ->
        when (effect) {
            is HydrationEffect.Splash -> splash++
            is HydrationEffect.ShowSaveError -> {
                snackbarJob?.cancel()
                snackbarJob = scope.launch {
                    snackbar.currentSnackbarData?.dismiss()
                    snackbar.showSnackbar(getString(env, Res.string.error_save))
                }
            }
            is HydrationEffect.ShowUndo -> {
                snackbarJob?.cancel()
                snackbarJob = scope.launch {
                    snackbar.currentSnackbarData?.dismiss()
                    val msg = if (effect.isCoffee) getString(env, Res.string.coffee_snack)
                    else getString(env, Res.string.logged_snack, formatVolume(effect.amount.value))
                    val result = snackbar.showSnackbar(msg, actionLabel = getString(env, Res.string.undo), duration = SnackbarDuration.Short)
                    if (result == SnackbarResult.ActionPerformed) store.onIntent(HydrationIntent.Undo(effect.logId))
                }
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
    var customAmountSeed by remember { mutableStateOf<Int?>(null) }
    var earlierLogOpen by remember { mutableStateOf(false) }
    var editingLog by remember { mutableStateOf<LogUiModel?>(null) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(contentPadding).padding(horizontal = LiquidGlassSpacing.screenMargin),
        verticalArrangement = Arrangement.spacedBy(LiquidGlassSpacing.m),
    ) {
        ScreenHeader(
            title = stringResource(Res.string.water_title),
            subtitle = if (state.isDayOff) {
                stringResource(Res.string.water_subtitle_day_off)
            } else {
                stringResource(
                    Res.string.water_subtitle,
                    formatHm(state.workStart.hour, state.workStart.minute),
                    formatHm(state.workEnd.hour, state.workEnd.minute),
                )
            },
        )

        // One big number and one bar (Phase 6.5): replaces the animated glass with bubbles.
        val pct = (state.fillFraction * 100).toInt()
        val progressA11y = stringResource(Res.string.vessel_a11y, pct)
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
                    if (!state.isDayOff || state.pace == PaceStatus.GoalReached) {
                        val (paceText, paceColor) = when (state.pace) {
                            PaceStatus.OnTrack -> stringResource(Res.string.pace_on_track) to c.textSecondary
                            PaceStatus.Behind -> stringResource(Res.string.pace_behind) to c.due
                            PaceStatus.GoalReached -> stringResource(Res.string.pace_done) to c.accent
                        }
                        Text(paceText, color = paceColor, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                WaterBar(state.fillFraction, Modifier.semantics { contentDescription = progressA11y })
            }
        }

        // Drink selector for water-counting drinks (Phase 8.3).
        GlassSegmented(
            options = listOf(
                BeverageType.Water to stringResource(Res.string.drink_water),
                BeverageType.Sparkling to stringResource(Res.string.drink_sparkling),
                BeverageType.Electrolyte to stringResource(Res.string.drink_electrolyte),
            ),
            selected = state.selectedBeverage,
            onSelect = { onIntent(HydrationIntent.SelectBeverage(it)) },
        )

        Row(horizontalArrangement = Arrangement.spacedBy(LiquidGlassSpacing.s)) {
            state.vesselPresets.forEach { preset ->
                VesselButton(
                    preset = preset,
                    modifier = Modifier.weight(1f),
                    onClick = { onIntent(HydrationIntent.TapPreset(preset, state.selectedBeverage)) },
                    onLongClick = { customAmountSeed = preset.amount.value },
                )
            }
        }
        Text(
            stringResource(Res.string.vessel_long_press_hint),
            style = MaterialTheme.typography.labelMedium,
            color = c.textSecondary,
            modifier = Modifier.padding(horizontal = 4.dp),
        )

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

        // Today's log: folded by default, supports tapping to edit/delete and adding earlier drinks (Phase 8.3).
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
                            val volumeText = if (log.beverage == BeverageType.CoffeeTea) {
                                "\u2066+${formatVolume(log.goalOffset.value.takeIf { it > 0 } ?: 150)}\u2069"
                            } else {
                                formatVolume(log.amount.value)
                            }
                            Row(
                                Modifier.fillMaxWidth()
                                    .heightIn(min = LiquidGlassSpacing.minTouch)
                                    .clip(LiquidGlassShapes.button)
                                    .clickable(role = Role.Button) { editingLog = log }
                                    .padding(vertical = 8.dp, horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(logLabel(log), color = c.textPrimary, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                                Text(
                                    "${formatHm(log.time.hour, log.time.minute)} · $volumeText",
                                    color = c.textSecondary, style = MaterialTheme.typography.bodyMedium.tabular,
                                )
                            }
                        }
                        GlassDivider()
                        GhostButton(
                            text = stringResource(Res.string.log_add_earlier),
                            onClick = { earlierLogOpen = true },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(LiquidGlassSpacing.xl))
    }

    customAmountSeed?.let { initialMl ->
        LogDialog(
            title = stringResource(Res.string.custom_amount_title),
            initialAmountMl = initialMl,
            initialBeverage = state.selectedBeverage,
            initialTime = null,
            allowTimeEdit = false,
            allowDelete = false,
            onDismiss = { customAmountSeed = null },
            onSave = { ml, bev, _ ->
                onIntent(HydrationIntent.LogCustom(Milliliters(ml), bev, null))
                customAmountSeed = null
            },
        )
    }

    if (earlierLogOpen) {
        LogDialog(
            title = stringResource(Res.string.log_add_earlier),
            initialAmountMl = state.vesselPresets.getOrNull(1)?.amount?.value ?: 250,
            initialBeverage = state.selectedBeverage,
            initialTime = LocalTime(state.workStart.hour, 0),
            allowTimeEdit = true,
            allowDelete = false,
            onDismiss = { earlierLogOpen = false },
            onSave = { ml, bev, t ->
                onIntent(HydrationIntent.LogCustom(Milliliters(ml), bev, t))
                earlierLogOpen = false
            },
        )
    }

    editingLog?.let { log ->
        LogDialog(
            title = stringResource(Res.string.log_edit_title),
            initialAmountMl = if (log.beverage == BeverageType.CoffeeTea) 250 else log.amount.value,
            initialBeverage = log.beverage,
            initialTime = log.time,
            allowTimeEdit = true,
            allowDelete = true,
            onDismiss = { editingLog = null },
            onSave = { ml, bev, t ->
                onIntent(HydrationIntent.EditLog(log.id, Milliliters(ml), bev, t ?: log.time))
                editingLog = null
            },
            onDelete = {
                onIntent(HydrationIntent.DeleteLog(log.id))
                editingLog = null
            },
        )
    }
}

@Composable
private fun LogDialog(
    title: String,
    initialAmountMl: Int,
    initialBeverage: BeverageType,
    initialTime: LocalTime?,
    allowTimeEdit: Boolean,
    allowDelete: Boolean,
    onDismiss: () -> Unit,
    onSave: (amountMl: Int, beverage: BeverageType, time: LocalTime?) -> Unit,
    onDelete: (() -> Unit)? = null,
) {
    val c = LiquidGlass.colors
    var amountMl by remember { mutableIntStateOf(initialAmountMl.coerceIn(25, 2_000)) }
    var beverage by remember { mutableStateOf(initialBeverage) }
    var minutesOfDay by remember { mutableIntStateOf((initialTime?.hour ?: 10) * 60 + (initialTime?.minute ?: 0)) }
    val currentTime = LocalTime((minutesOfDay / 60).coerceIn(0, 23), (minutesOfDay % 60).coerceIn(0, 59))

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, style = MaterialTheme.typography.titleMedium, color = c.textPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(LiquidGlassSpacing.m)) {
                GlassSegmented(
                    options = listOf(
                        BeverageType.Water to stringResource(Res.string.drink_water),
                        BeverageType.Sparkling to stringResource(Res.string.drink_sparkling),
                        BeverageType.Electrolyte to stringResource(Res.string.drink_electrolyte),
                    ),
                    selected = if (beverage == BeverageType.CoffeeTea) BeverageType.Water else beverage,
                    onSelect = { beverage = it },
                )
                if (beverage != BeverageType.CoffeeTea) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        DialogStepButton("−") { amountMl = (amountMl - 25).coerceAtLeast(25) }
                        Text(formatVolume(amountMl), style = MaterialTheme.typography.titleMedium.tabular, color = c.textPrimary, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
                        DialogStepButton("+") { amountMl = (amountMl + 25).coerceAtMost(2_000) }
                    }
                }
                if (allowTimeEdit) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        DialogStepButton("−") { minutesOfDay = (minutesOfDay - 15).coerceAtLeast(0) }
                        Text(formatHm(currentTime.hour, currentTime.minute), style = MaterialTheme.typography.titleMedium.tabular, color = c.textPrimary, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
                        DialogStepButton("+") { minutesOfDay = (minutesOfDay + 15).coerceAtMost(23 * 60 + 45) }
                    }
                }
                if (allowDelete && onDelete != null) {
                    TextButton(onClick = onDelete, modifier = Modifier.align(Alignment.End)) {
                        Text(stringResource(Res.string.log_delete), color = c.due)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(amountMl, beverage, if (allowTimeEdit) currentTime else null) }) {
                Text(stringResource(Res.string.save), color = c.accent)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(Res.string.cancel), color = c.textSecondary)
            }
        },
    )
}

@Composable
private fun DialogStepButton(symbol: String, onClick: () -> Unit) {
    val c = LiquidGlass.colors
    Box(
        Modifier.size(LiquidGlassSpacing.minTouch).glassClickable(onClick = onClick).background(c.track, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(symbol, color = c.textPrimary, style = MaterialTheme.typography.titleMedium)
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
private fun logLabel(log: LogUiModel): String = when (log.beverage) {
    BeverageType.CoffeeTea -> stringResource(Res.string.log_coffee)
    BeverageType.Sparkling -> stringResource(Res.string.drink_sparkling)
    BeverageType.Electrolyte -> stringResource(Res.string.drink_electrolyte)
    BeverageType.Water -> when (log.amount) {
        VesselId.Sip.amount -> stringResource(Res.string.vessel_sip)
        VesselId.Glass.amount -> stringResource(Res.string.vessel_glass)
        VesselId.Bottle.amount -> stringResource(Res.string.vessel_bottle)
        else -> stringResource(Res.string.log_water)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun VesselButton(
    preset: VesselUiModel,
    modifier: Modifier,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val c = LiquidGlass.colors
    val label = when (preset.id) {
        VesselPreset.ID_SIP -> stringResource(Res.string.vessel_sip)
        VesselPreset.ID_GLASS -> stringResource(Res.string.vessel_glass)
        VesselPreset.ID_BOTTLE -> stringResource(Res.string.vessel_bottle)
        else -> stringResource(Res.string.log_water)
    }
    val icon = when (preset.id) {
        VesselPreset.ID_SIP -> FlowPulseIcons.Droplet
        VesselPreset.ID_GLASS -> FlowPulseIcons.Glass
        else -> FlowPulseIcons.Bottle
    }
    Column(
        modifier.heightIn(min = 84.dp)
            .surface(LiquidGlassShapes.card)
            .clip(LiquidGlassShapes.card)
            .combinedClickable(role = Role.Button, onClick = onClick, onLongClick = onLongClick)
            .padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(icon, null, tint = c.accent, modifier = Modifier.size(24.dp))
        // Left-to-right isolate keeps "+" before the number in Arabic.
        Text("\u2066+${preset.amount.value}\u2069", style = MaterialTheme.typography.titleMedium.tabular, color = c.textPrimary)
        Text(label, style = MaterialTheme.typography.labelMedium, color = c.textSecondary)
    }
}
