package app.flowpulse.feature.rituals

import app.flowpulse.core.designsystem.component.surface
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.flowpulse.core.domain.model.Boundary
import app.flowpulse.core.domain.model.RitualKind
import app.flowpulse.core.designsystem.CollectEffects
import app.flowpulse.core.designsystem.EyesFreeTheme
import app.flowpulse.core.designsystem.FlowPulseIcons
import app.flowpulse.core.designsystem.Illustration
import app.flowpulse.core.designsystem.IllustrationKind
import app.flowpulse.core.designsystem.LiquidGlass
import app.flowpulse.core.designsystem.LiquidGlassSpacing
import app.flowpulse.core.designsystem.component.GhostButton
import app.flowpulse.core.designsystem.component.ScreenHeader
import app.flowpulse.core.designsystem.formatVolume
import app.flowpulse.core.designsystem.tabular
import app.flowpulse.feature.rituals.resources.Res
import app.flowpulse.feature.rituals.resources.*
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.rememberResourceEnvironment
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

@Composable
public fun RitualsRoute(
    snackbar: SnackbarHostState,
    contentPadding: PaddingValues,
    autoStart: RitualKind? = null,
    trigger: Boundary? = null,
    onAutoStartConsumed: () -> Unit = {},
    store: RitualsStore = koinViewModel(),
) {
    val state by store.state.collectAsStateWithLifecycle()
    LaunchedEffect(autoStart, trigger) {
        if (autoStart != null) {
            store.onIntent(RitualsIntent.Start(autoStart, trigger))
            onAutoStartConsumed()
        }
    }
    val env = rememberResourceEnvironment() // the app's language, not the phone's
    CollectEffects(store.effects) { e ->
        when (e) {
            is RitualsEffect.Done -> snackbar.showSnackbar(
                if (e.waterLogged.value > 0) getString(env, Res.string.done_water, formatVolume(e.waterLogged.value))
                else getString(env, Res.string.done_simple),
            )
            RitualsEffect.SaveFailed -> snackbar.showSnackbar(getString(env, Res.string.error_save))
        }
    }
    RitualsScreen(state, store::onIntent, contentPadding)
}

@Composable
public fun RitualsScreen(state: RitualsUiState, onIntent: (RitualsIntent) -> Unit, contentPadding: PaddingValues = PaddingValues()) {
    val c = LiquidGlass.colors
    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                .padding(contentPadding).padding(horizontal = LiquidGlassSpacing.screenMargin),
            verticalArrangement = Arrangement.spacedBy(LiquidGlassSpacing.s),
        ) {
            ScreenHeader(stringResource(Res.string.rituals_title), stringResource(Res.string.rituals_subtitle))
            Illustration(IllustrationKind.RitualHorizon, Modifier.align(Alignment.CenterHorizontally).widthIn(max = 300.dp).fillMaxWidth())
            state.rituals.forEach { r -> RitualRow(r) { onIntent(RitualsIntent.Start(r)) } }
            Text(stringResource(Res.string.not_medical), color = c.textSecondary, style = MaterialTheme.typography.labelMedium, modifier = Modifier.align(Alignment.CenterHorizontally))
            Spacer(Modifier.height(LiquidGlassSpacing.xl))
        }
        AnimatedVisibility(state.player != null, enter = fadeIn(), exit = fadeOut()) {
            state.player?.let { EyesFreeTheme { Player(it) { onIntent(RitualsIntent.EndEarly) } } }
        }
    }
}

@Composable
private fun RitualRow(r: RitualKind, onClick: () -> Unit) {
    val c = LiquidGlass.colors
    val (name, desc) = r.texts()
    Row(
        Modifier.fillMaxWidth().surface().clickable(role = Role.Button, onClick = onClick).padding(LiquidGlassSpacing.m),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(44.dp).clip(MaterialTheme.shapes.medium).background(c.track), contentAlignment = Alignment.Center) {
            Icon(r.icon(), null, tint = c.accent, modifier = Modifier.size(24.dp))
        }
        Column(Modifier.weight(1f).padding(horizontal = LiquidGlassSpacing.m)) {
            if (r == RitualKind.GazeAndSip) Text(
                stringResource(Res.string.best_at_commit).uppercase(), color = c.boundary,
                style = MaterialTheme.typography.labelMedium.copy(fontSize = 11.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, letterSpacing = 0.5.sp),
            )
            Text(stringResource(name), color = c.textPrimary, style = MaterialTheme.typography.titleMedium)
            Text(stringResource(desc), color = c.textSecondary, style = MaterialTheme.typography.bodyMedium)
        }
        Text(stringResource(Res.string.seconds_short, r.duration.inWholeSeconds.toInt()), color = c.accent, style = MaterialTheme.typography.titleMedium.tabular)
    }
}

@Composable
private fun Player(p: PlayerState, onEnd: () -> Unit) {
    val c = LiquidGlass.colors
    val progress by animateFloatAsState(p.progress, label = "ring")
    val step = p.ritual.steps().last { p.elapsedSec >= it.atSec }
    val left = stringResource(Res.string.seconds_left, p.secondsLeft)
    Column(
        Modifier.fillMaxSize().background(c.bgTop).padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Box(Modifier.size(220.dp).semantics { contentDescription = left }, contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val stroke = 10f
                drawArc(c.textPrimary.copy(alpha = 0.12f), 0f, 360f, false, Offset(stroke, stroke), Size(size.width - 2 * stroke, size.height - 2 * stroke), style = Stroke(stroke))
                drawArc(c.shimmer, -90f, 360f * (1 - progress), false, Offset(stroke, stroke), Size(size.width - 2 * stroke, size.height - 2 * stroke), style = Stroke(stroke, cap = StrokeCap.Round))
            }
            Text("${p.secondsLeft}", color = c.textPrimary, style = MaterialTheme.typography.displayLarge.tabular.copy(fontSize = 56.sp, lineHeight = 60.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Light))
        }
        Spacer(Modifier.height(28.dp))
        Text(stringResource(step.title), color = c.textPrimary, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Text(stringResource(step.body), color = c.textSecondary, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp, bottom = 28.dp))
        GhostButton(stringResource(Res.string.end_early), onEnd)
    }
}

private class Step(val atSec: Int, val title: StringResource, val body: StringResource)

private fun RitualKind.steps(): List<Step> = when (this) {
    RitualKind.GazeAndSip -> listOf(Step(0, Res.string.s_look_far, Res.string.s_look_far_body), Step(10, Res.string.s_sip, Res.string.s_sip_body), Step(20, Res.string.s_blink, Res.string.s_blink_body))
    RitualKind.Gaze202020 -> listOf(Step(0, Res.string.s_look_far, Res.string.s_look_far_body), Step(12, Res.string.s_blink, Res.string.s_blink_body))
    RitualKind.CarpalGlide -> listOf(Step(0, Res.string.s_open_hands, Res.string.s_open_hands_body), Step(20, Res.string.s_circles, Res.string.s_circles_body), Step(40, Res.string.s_prayer, Res.string.s_prayer_body))
    RitualKind.TechNeckOpener -> listOf(Step(0, Res.string.s_chin, Res.string.s_chin_body), Step(20, Res.string.s_chest, Res.string.s_chest_body), Step(35, Res.string.s_look_up, Res.string.s_look_up_body))
}

private fun RitualKind.texts(): Pair<StringResource, StringResource> = when (this) {
    RitualKind.GazeAndSip -> Res.string.r_combo_name to Res.string.r_combo_desc
    RitualKind.Gaze202020 -> Res.string.r_gaze_name to Res.string.r_gaze_desc
    RitualKind.CarpalGlide -> Res.string.r_wrist_name to Res.string.r_wrist_desc
    RitualKind.TechNeckOpener -> Res.string.r_neck_name to Res.string.r_neck_desc
}

private fun RitualKind.icon() = when (this) {
    RitualKind.GazeAndSip, RitualKind.Gaze202020 -> FlowPulseIcons.Eye
    RitualKind.CarpalGlide -> FlowPulseIcons.Wrist
    RitualKind.TechNeckOpener -> FlowPulseIcons.Neck
}
