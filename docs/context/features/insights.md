# Feature Context: `:feature:insights` (Weekly Patterns)

> Parent context: [docs/context/README.md](../README.md)

## 1. Purpose & User Story
Read-only rolling 7-day summary (`InsightsDest`, Dock tab 3). Shows protected uninterrupted focus duration, percentage of breaks taken at natural boundaries, total weekly water, days reaching goal (`X / 7`), a 7-day bar chart with a dashed daily goal line, and guilt-free *"No streaks to lose"* messaging.

## 2. Files
- `feature/insights/src/commonMain/kotlin/app/flowpulse/feature/insights/Insights.kt` (contract, store, Koin module, route, screen)
- `feature/insights/src/commonMain/composeResources/values/strings.xml` & `values-ar/strings.xml` (21 keys each, 100% parity; 1 unused key `days_on_goal`)
- `feature/insights/src/commonTest/kotlin/app/flowpulse/feature/insights/InsightsStoreTest.kt`

## 3. MVI Contract (`Insights.kt`)
- **`@Immutable data class InsightsUiState`:** `week: ImmutableList<DayTotal> = persistentListOf()`, `goalMl: Int = 2_000`, `focusMinutes: Long = 0`, `boundaryBreakPercent: Int? = null`.
  - Derived: `daysOnGoal: Int get() = week.count { it.water.value >= goalMl }`.
- **Intents / Effects:** None (read-only).

## 4. Store Logic & DI (`Insights.kt`)
- **Injected (`viewModelOf(::InsightsStore)`):** `ObserveWeeklyWaterUseCase`, `ObserveHydrationPrefsUseCase`, `ObserveWeeklyFocusUseCase`.
- **State Derivation:** Combines all 3 flows via `WhileSubscribed(5_000)`, converting `focusProtectedSeconds / 60` to `focusMinutes`.

## 5. Screen Composition (`Insights.kt`)
Top-to-bottom inside `InsightsRoute` -> `InsightsScreen`:
1. `ScreenHeader` (`Insights` / `This week`).
2. Two 2-column rows of `StatTile` (`SurfaceCard`, `titleLarge.tabular`): Focus protected (`duration_hm`), Breaks at good moments (`"$it%"` or `"—"`), Water this week (`formatLiters`), Days on goal (`"${state.daysOnGoal} / 7"`).
3. `WeekChart` `SurfaceCard`: `120.dp` bar area with dashed horizontal goal line, `goalLabel` (`Alignment.TopEnd`), 7 weighted gradient bars (`isToday` accented border), `BarLabel` capping `fontScale` at `1.2f`, and full-week `clearAndSetSemantics` summary.
4. Anti-streak `SurfaceCard` (`"No streaks to lose"`).

## 6. Navigation & Cross-Feature Integration
- **Entry:** Dock tab 3 (`InsightsDest`).
- **Inbound data:** Aggregates water logs (`HydrationStore`, Lock Screen, `GazeAndSip`), ritual triggers (`RitualsStore`), and 60s background focus tracking (`TrackWorkSessionUseCase` in `startAppSync()`).

## 7. Tests & Known Issues
- **Tests (`InsightsStoreTest.kt`, 1 test):** verifies weekly water, `daysOnGoal`, `focusMinutes`, and `boundaryBreakPercent`. *Gaps:* `null` boundary percentage when 0 rituals, coffee exclusion, multi-day midnight rollover, chart edge cases.
- **Known Issues:**
  1. **[Visual Overlap]** Today's bar (`End` slot in both LTR and RTL) draws over `Text(goalLabel)` (`Alignment.TopEnd`) whenever today's water exceeds `goalMl` (`Insights.kt#L172-L192`).
  2. **[Domain Consistency]** `daysOnGoal` checks base `dailyGoal` only, ignoring daily `coffeeOffset` and historical goals (`Insights.kt#L80`).
  3. **[Crash Risk]** `goalMl == 0` with empty/zero `week` produces `NaN.dp` in `Modifier.offset(y = goalY - 18.dp)` (`Insights.kt#L161-L172`).
  4. **[Unused String]** `Res.string.days_on_goal` is defined in EN/AR XML but unused (UI hardcodes `"${state.daysOnGoal} / 7"`, `Insights.kt#L123`).
  5. **[UX/Polish]** No `isLoading` flag; bar specular highlight flips in RTL (`padding(start = 3.dp)`); raw px stroke/dash widths (`#L168-L169`).
