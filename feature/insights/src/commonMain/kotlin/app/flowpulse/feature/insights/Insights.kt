package app.flowpulse.feature.insights

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.flowpulse.core.designsystem.WaterGlass
import app.flowpulse.core.designsystem.WaterGlassSpacing
import app.flowpulse.core.designsystem.component.GlassCard
import app.flowpulse.core.designsystem.component.ScreenHeader
import app.flowpulse.core.designsystem.formatVolume
import app.flowpulse.core.domain.model.DayTotal
import app.flowpulse.core.domain.usecase.ObserveHydrationPrefsUseCase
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
import org.jetbrains.compose.resources.stringResource
import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module
import org.koin.compose.viewmodel.koinViewModel

@Immutable
public data class InsightsUiState(
    val week: ImmutableList<DayTotal> = persistentListOf(),
    val goalMl: Int = 2_000,
) {
    val daysOnGoal: Int get() = week.count { it.water.value >= goalMl }
}

/** Read-only screen: no intents yet. Focus minutes and boundary hit rate come in phase 6. */
public class InsightsStore(observeWeek: ObserveWeeklyWaterUseCase, observePrefs: ObserveHydrationPrefsUseCase) : ViewModel() {
    public val state: StateFlow<InsightsUiState> =
        combine(observeWeek(), observePrefs()) { week, prefs -> InsightsUiState(week.toImmutableList(), prefs.dailyGoal.value) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), InsightsUiState())
}

public val insightsFeatureModule: Module = module { viewModelOf(::InsightsStore) }

@Composable
public fun InsightsRoute(contentPadding: PaddingValues, store: InsightsStore = koinViewModel()) {
    val state by store.state.collectAsStateWithLifecycle()
    InsightsScreen(state, contentPadding)
}

@Composable
public fun InsightsScreen(state: InsightsUiState, contentPadding: PaddingValues = PaddingValues()) {
    val c = WaterGlass.colors
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(contentPadding).padding(horizontal = WaterGlassSpacing.screenMargin),
        verticalArrangement = Arrangement.spacedBy(WaterGlassSpacing.m),
    ) {
        ScreenHeader(stringResource(Res.string.insights_title), stringResource(Res.string.insights_subtitle))
        GlassCard {
            Column(verticalArrangement = Arrangement.spacedBy(WaterGlassSpacing.s)) {
                Text(stringResource(Res.string.water_per_day), style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                Text(stringResource(Res.string.days_on_goal, state.daysOnGoal), style = MaterialTheme.typography.bodyMedium, color = c.textSecondary)
                val summary = state.week.joinToString { "${it.day.dayOfWeek.name.take(3)} ${formatVolume(it.water.value)}" }
                val a11y = stringResource(Res.string.chart_a11y, summary)
                val max = (state.week.maxOfOrNull { it.water.value } ?: 0).coerceAtLeast(state.goalMl) * 1.15f
                val todayLabel = stringResource(Res.string.today)
                Row(
                    Modifier.fillMaxWidth().height(170.dp).clearAndSetSemantics { contentDescription = a11y },
                    horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Bottom,
                ) {
                    state.week.forEachIndexed { i, d ->
                        val isToday = i == state.week.lastIndex
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            val h = (140 * d.water.value / max).coerceAtLeast(4f)
                            val shape = RoundedCornerShape(topStart = 10.dp, topEnd = 10.dp, bottomStart = 6.dp, bottomEnd = 6.dp)
                            Box(
                                Modifier.fillMaxWidth().height(h.dp)
                                    .then(if (isToday) Modifier.border(2.dp, c.accent, shape) else Modifier)
                                    .background(Brush.verticalGradient(listOf(c.waterTop, c.waterBottom)), shape),
                            )
                            Text(if (isToday) todayLabel else d.day.dayOfWeek.name.take(3).lowercase().replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.labelMedium, color = c.textSecondary, maxLines = 1)
                        }
                    }
                }
            }
        }
        GlassCard {
            Column {
                Text(stringResource(Res.string.no_streaks_title), style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                Text(stringResource(Res.string.no_streaks_body), style = MaterialTheme.typography.bodyMedium, color = c.textSecondary)
            }
        }
        Spacer(Modifier.height(WaterGlassSpacing.xl))
    }
}
