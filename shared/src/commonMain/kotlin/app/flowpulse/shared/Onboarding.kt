package app.flowpulse.shared

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.flowpulse.core.designsystem.Illustration
import app.flowpulse.core.designsystem.IllustrationKind
import app.flowpulse.core.designsystem.LiquidGlass
import app.flowpulse.core.designsystem.LiquidGlassShapes
import app.flowpulse.core.designsystem.LiquidGlassSpacing
import app.flowpulse.core.designsystem.component.CausticBackdrop
import app.flowpulse.core.designsystem.component.GhostButton
import app.flowpulse.core.designsystem.component.PrimaryButton
import app.flowpulse.core.designsystem.component.glassClickable
import app.flowpulse.core.designsystem.component.surface
import app.flowpulse.core.designsystem.formatHm
import app.flowpulse.core.designsystem.formatLiters
import app.flowpulse.core.designsystem.tabular
import app.flowpulse.core.domain.model.AppLanguage
import app.flowpulse.core.domain.model.Milliliters
import app.flowpulse.core.domain.model.WorkSchedule
import app.flowpulse.shared.resources.Res
import app.flowpulse.shared.resources.*
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalTime
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * First launch onboarding (plan §14 Phase 8.1):
 * Step 1: Calm introduction + daily water goal.
 * Step 2: Work days & hours (defaults Sun–Thu for Arabic, Mon–Fri for English).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun OnboardingScreen(
    language: AppLanguage = AppLanguage.Arabic,
    onDone: (goal: Milliliters, workDays: Set<DayOfWeek>, workStart: LocalTime, workEnd: LocalTime) -> Unit,
) {
    val c = LiquidGlass.colors
    var step by rememberSaveable { mutableIntStateOf(0) }
    var goal by rememberSaveable { mutableIntStateOf(2_000) }
    var workDays by remember(language) { mutableStateOf(WorkSchedule.defaultDaysFor(language)) }
    var startMin by rememberSaveable { mutableIntStateOf(9 * 60) }
    var endMin by rememberSaveable { mutableIntStateOf(18 * 60) }

    val startTime = LocalTime(startMin / 60, startMin % 60)
    val endTime = LocalTime(endMin / 60, endMin % 60)

    Box(Modifier.fillMaxSize()) {
        CausticBackdrop()
        Column(
            Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            if (step == 0) {
                Illustration(IllustrationKind.Onboarding, Modifier.align(Alignment.CenterHorizontally).widthIn(max = 300.dp).fillMaxWidth())
                Spacer(Modifier.height(12.dp))
                Text(stringResource(Res.string.onb_title), color = c.textPrimary, style = MaterialTheme.typography.titleLarge.copy(fontSize = 28.sp, lineHeight = 34.sp))
                Spacer(Modifier.height(8.dp))
                Text(stringResource(Res.string.onb_body), color = c.textSecondary, style = MaterialTheme.typography.bodyLarge)
                Spacer(Modifier.height(18.dp))
                Text(stringResource(Res.string.onb_goal_label), color = c.textSecondary, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(start = 4.dp, bottom = 6.dp))
                Row(
                    Modifier.fillMaxWidth().surface(LiquidGlassShapes.card).padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    StepButton("−", stringResource(Res.string.onb_goal_less)) { goal = (goal - 250).coerceAtLeast(1_000) }
                    Text(formatLiters(goal), color = c.textPrimary, style = MaterialTheme.typography.titleLarge.tabular, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
                    StepButton("+", stringResource(Res.string.onb_goal_more)) { goal = (goal + 250).coerceAtMost(4_000) }
                }
                Spacer(Modifier.height(18.dp))
                PrimaryButton(stringResource(Res.string.onb_next), { step = 1 }, Modifier.fillMaxWidth())
                Text(
                    stringResource(Res.string.onb_fine), color = c.textSecondary, style = MaterialTheme.typography.labelMedium,
                    textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                )
            } else {
                Text(stringResource(Res.string.onb_schedule_title), color = c.textPrimary, style = MaterialTheme.typography.titleLarge.copy(fontSize = 26.sp, lineHeight = 32.sp))
                Spacer(Modifier.height(8.dp))
                Text(stringResource(Res.string.onb_schedule_body), color = c.textSecondary, style = MaterialTheme.typography.bodyLarge)
                Spacer(Modifier.height(18.dp))
                Text(stringResource(Res.string.work_days_label), color = c.textSecondary, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(start = 4.dp, bottom = 8.dp))
                WorkDayChips(
                    selected = workDays,
                    onToggle = { day ->
                        workDays = if (day in workDays) workDays - day else workDays + day
                    },
                )
                Spacer(Modifier.height(16.dp))
                Text(stringResource(Res.string.work_hours_label), color = c.textSecondary, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(start = 4.dp, bottom = 6.dp))
                Column(
                    Modifier.fillMaxWidth().surface(LiquidGlassShapes.card).padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    TimeStepperRow(
                        label = stringResource(Res.string.work_start_label),
                        time = startTime,
                        onMinus = { startMin = (startMin - 30).coerceAtLeast(5 * 60) },
                        onPlus = { startMin = (startMin + 30).coerceAtMost(endMin - 60) },
                    )
                    TimeStepperRow(
                        label = stringResource(Res.string.work_end_label),
                        time = endTime,
                        onMinus = { endMin = (endMin - 30).coerceAtLeast(startMin + 60) },
                        onPlus = { endMin = (endMin + 30).coerceAtMost(23 * 60 + 30) },
                    )
                }
                Spacer(Modifier.height(20.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    GhostButton(stringResource(Res.string.onb_back), { step = 0 }, Modifier.weight(1f))
                    PrimaryButton(
                        stringResource(Res.string.onb_start),
                        { onDone(Milliliters(goal), workDays, startTime, endTime) },
                        Modifier.weight(1.6f),
                    )
                }
            }
        }
    }
}

internal val ORDERED_WEEK_DAYS: List<DayOfWeek> = listOf(
    DayOfWeek.SUNDAY,
    DayOfWeek.MONDAY,
    DayOfWeek.TUESDAY,
    DayOfWeek.WEDNESDAY,
    DayOfWeek.THURSDAY,
    DayOfWeek.FRIDAY,
    DayOfWeek.SATURDAY,
)

internal fun dayShortRes(day: DayOfWeek): StringResource = when (day) {
    DayOfWeek.SUNDAY -> Res.string.day_sun
    DayOfWeek.MONDAY -> Res.string.day_mon
    DayOfWeek.TUESDAY -> Res.string.day_tue
    DayOfWeek.WEDNESDAY -> Res.string.day_wed
    DayOfWeek.THURSDAY -> Res.string.day_thu
    DayOfWeek.FRIDAY -> Res.string.day_fri
    DayOfWeek.SATURDAY -> Res.string.day_sat
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun WorkDayChips(selected: Set<DayOfWeek>, onToggle: (DayOfWeek) -> Unit) {
    val c = LiquidGlass.colors
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ORDERED_WEEK_DAYS.forEach { day ->
            val isOn = day in selected
            Box(
                Modifier
                    .heightIn(min = LiquidGlassSpacing.minTouch)
                    .widthIn(min = LiquidGlassSpacing.minTouch)
                    .clip(LiquidGlassShapes.button)
                    .background(if (isOn) c.accent else c.track)
                    .glassClickable(role = Role.Checkbox, onClick = { onToggle(day) })
                    .semantics { this.selected = isOn }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    stringResource(dayShortRes(day)),
                    color = if (isOn) c.onAccent else c.textPrimary,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}

@Composable
internal fun TimeStepperRow(
    label: String,
    time: LocalTime,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
) {
    val c = LiquidGlass.colors
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = c.textPrimary, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        StepButton("−", label, onMinus)
        Text(
            formatHm(time.hour, time.minute),
            color = c.textPrimary,
            style = MaterialTheme.typography.titleMedium.tabular,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(min = 68.dp),
        )
        StepButton("+", label, onPlus)
    }
}

@Composable
internal fun StepButton(symbol: String, label: String, onClick: () -> Unit) {
    val c = LiquidGlass.colors
    Box(
        Modifier.size(LiquidGlassSpacing.minTouch).glassClickable(onClick = onClick).background(c.track, CircleShape)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { Text(symbol, color = c.textPrimary, style = MaterialTheme.typography.titleLarge) }
}
