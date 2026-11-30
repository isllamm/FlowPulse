package app.flowpulse.feature.insights

import app.flowpulse.core.designsystem.component.SurfaceCard
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.flowpulse.core.designsystem.LiquidGlass
import app.flowpulse.core.designsystem.LiquidGlassSpacing
import app.flowpulse.core.designsystem.component.ScreenHeader
import app.flowpulse.core.designsystem.formatLiters
import app.flowpulse.core.designsystem.formatVolume
import app.flowpulse.core.designsystem.tabular
import app.flowpulse.core.domain.model.DayTotal
import app.flowpulse.core.domain.usecase.ObserveHydrationPrefsUseCase
import app.flowpulse.core.domain.usecase.ObserveWeeklyFocusUseCase
import app.flowpulse.core.domain.usecase.ObserveWeeklyWaterUseCase
import app.flowpulse.feature.insights.resources.Res
import app.flowpulse.feature.insights.resources.*
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.datetime.isoDayNumber
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

@Immutable
public data class InsightsUiState(
    val week: ImmutableList<DayTotal> = persistentListOf(),
    val goalMl: Int = 2_000,
    val focusMinutes: Long = 0,
    val boundaryBreakPercent: Int? = null,
) {
    val daysOnGoal: Int get() = week.count { it.water.value >= goalMl }
}

public class InsightsStore(
    observeWeek: ObserveWeeklyWaterUseCase,
    observePrefs: ObserveHydrationPrefsUseCase,
    observeFocus: ObserveWeeklyFocusUseCase,
) : ViewModel() {
    public val state: StateFlow<InsightsUiState> =
        combine(observeWeek(), observePrefs(), observeFocus()) { week, prefs, focus ->
            InsightsUiState(
                week = week.toImmutableList(),
                goalMl = prefs.dailyGoal.value,
                focusMinutes = focus.focusProtectedSeconds / 60,
                boundaryBreakPercent = focus.boundaryBreakPercent,
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), InsightsUiState())
}

public val insightsFeatureModule: Module = module { viewModelOf(::InsightsStore) }

@Composable
public fun InsightsRoute(contentPadding: PaddingValues, store: InsightsStore = koinViewModel()) {
    val state by store.state.collectAsStateWithLifecycle()
    InsightsScreen(state, contentPadding)
}

@Composable
public fun InsightsScreen(state: InsightsUiState, contentPadding: PaddingValues = PaddingValues()) {
    val c = LiquidGlass.colors
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(contentPadding).padding(horizontal = LiquidGlassSpacing.screenMargin),
        verticalArrangement = Arrangement.spacedBy(LiquidGlassSpacing.m),
    ) {
        ScreenHeader(stringResource(Res.string.insights_title), stringResource(Res.string.insights_subtitle))
        val hours = (state.focusMinutes / 60).toInt()
        val mins = (state.focusMinutes % 60).toInt()
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatTile(stringResource(Res.string.stat_focus_protected), stringResource(Res.string.duration_hm, hours, mins), Modifier.weight(1f))
            StatTile(stringResource(Res.string.stat_boundary_breaks), state.boundaryBreakPercent?.let { "$it%" } ?: "—", Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatTile(stringResource(Res.string.stat_week_water), formatLiters(state.week.sumOf { it.water.value }), Modifier.weight(1f))
            StatTile(stringResource(Res.string.stat_days_on_goal), "${state.daysOnGoal} / 7", Modifier.weight(1f))
        }
        SurfaceCard {
            Column(verticalArrangement = Arrangement.spacedBy(LiquidGlassSpacing.s)) {
                Text(stringResource(Res.string.water_per_day), style = MaterialTheme.typography.bodyMedium, color = c.textSecondary)
                WeekChart(state)
            }
        }
        SurfaceCard {
            Column {
                Text(stringResource(Res.string.no_streaks_title), style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                Text(stringResource(Res.string.no_streaks_body), style = MaterialTheme.typography.bodyMedium, color = c.textSecondary)
            }
        }
        Spacer(Modifier.height(LiquidGlassSpacing.xl))
    }
}

@Composable
private fun StatTile(label: String, value: String, modifier: Modifier) {
    val c = LiquidGlass.colors
    SurfaceCard(modifier, padding = 14.dp) {
        Column {
            Text(label, style = MaterialTheme.typography.bodyMedium, color = c.textSecondary)
            Text(value, style = MaterialTheme.typography.titleLarge.tabular, color = c.textPrimary)
        }
    }
}

/** Glass bars + dashed goal line, like the prototype. */
@Composable
private fun WeekChart(state: InsightsUiState) {
    val c = LiquidGlass.colors
    val names = listOf(Res.string.day_s_1, Res.string.day_s_2, Res.string.day_s_3, Res.string.day_s_4, Res.string.day_s_5, Res.string.day_s_6, Res.string.day_s_7).map { stringResource(it) }
    val summary = state.week.joinToString { "${names[it.day.dayOfWeek.isoDayNumber - 1]} ${formatVolume(it.water.value)}" }
    val a11y = stringResource(Res.string.chart_a11y, summary)
    val todayLabel = stringResource(Res.string.today)
    val goalLabel = stringResource(Res.string.goal)
    val maxMl = (state.week.maxOfOrNull { it.water.value } ?: 0).coerceAtLeast(state.goalMl) * 1.15f
    val barArea = 120.dp
    Box(Modifier.fillMaxWidth().height(barArea + 26.dp).clearAndSetSemantics { contentDescription = a11y }) {
        val goalY = barArea * (1f - state.goalMl / maxMl)
        Canvas(Modifier.fillMaxWidth().height(barArea)) {
            val y = size.height * (1f - state.goalMl / maxMl)
            drawLine(
                c.textSecondary.copy(alpha = 0.6f), Offset(0f, y), Offset(size.width, y), strokeWidth = 3f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)),
            )
        }
        Text(goalLabel, style = MaterialTheme.typography.labelMedium, color = c.textSecondary, modifier = Modifier.align(Alignment.TopEnd).offset(y = goalY - 18.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Bottom) {
            state.week.forEachIndexed { i, d ->
                val isToday = i == state.week.lastIndex
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.height(barArea), contentAlignment = Alignment.BottomCenter) {
                        val h = (barArea.value * d.water.value / maxMl).coerceAtLeast(4f).dp
                        val shape = RoundedCornerShape(topStart = 10.dp, topEnd = 10.dp, bottomStart = 6.dp, bottomEnd = 6.dp)
                        Box(
                            Modifier.fillMaxWidth().height(h)
                                .then(if (isToday) Modifier.border(2.dp, c.accent, shape) else Modifier)
                                .clip(shape)
                                .background(Brush.verticalGradient(listOf(c.waterTop, c.waterBottom)), shape)
                                .alpha(0.9f),
                        ) {
                            Box(Modifier.padding(start = 3.dp, top = 4.dp, bottom = 4.dp).width(3.dp).fillMaxHeight().clip(RoundedCornerShape(2.dp)).background(Color.White.copy(alpha = 0.5f)))
                        }
                    }
                    BarLabel(if (isToday) todayLabel else names[d.day.dayOfWeek.isoDayNumber - 1], c.textSecondary)
                }
            }
        }
    }
}


/**
 * A label under a bar. The slots are only about 44 dp wide, and a wide font such as Space Grotesk needs more
 * for "Today". So the label stays on one line, is centered even when it is wider than its slot, and ignores
 * font scales above 120% (at 200% it would run into its neighbours). The chart has a spoken summary, so
 * screen readers do not depend on these labels.
 */
@Composable
private fun BarLabel(text: String, color: Color) {
    val density = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = density.fontScale.coerceAtMost(1.2f))) {
        Text(
            text, style = MaterialTheme.typography.labelMedium, color = color,
            maxLines = 1, softWrap = false, overflow = TextOverflow.Visible,
            modifier = Modifier.wrapContentWidth(Alignment.CenterHorizontally, unbounded = true),
        )
    }
}
