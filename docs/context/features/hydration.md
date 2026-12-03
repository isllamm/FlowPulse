# Feature Context: `:feature:hydration` (Water & Pacing)

> Parent context: [docs/context/README.md](../README.md)

## 1. Purpose & User Story
Daily hydration tracker (`WaterDest`, Dock tab 1) paced linearly across work hours (`09:00–18:00` default, `150 ml` grace buffer). Features an animated `GlassVessel` tumbler with rising splash bubbles, 1-tap `+100`/`+250`/`+500 ml` vessels, a coffee offset action (`+150 ml` added to today's goal without counting as water), undo snackbars, eye-break bundling & evening wind-down toggles, and today's 5 most recent logs.

## 2. Files
- `feature/hydration/src/commonMain/kotlin/app/flowpulse/feature/hydration/HydrationContract.kt`
- `feature/hydration/src/commonMain/kotlin/app/flowpulse/feature/hydration/HydrationStore.kt`
- `feature/hydration/src/commonMain/kotlin/app/flowpulse/feature/hydration/HydrationScreen.kt`
- `feature/hydration/src/commonMain/kotlin/app/flowpulse/feature/hydration/HydrationModule.kt`
- `feature/hydration/src/commonMain/composeResources/values/strings.xml` & `values-ar/strings.xml` (25 keys each, 100% parity)
- `feature/hydration/src/commonTest/kotlin/app/flowpulse/feature/hydration/HydrationStoreTest.kt`

## 3. MVI Contract (`HydrationContract.kt`)
- **Supporting Types:**
  - `enum class VesselId(val amount: Milliliters) { Sip(100), Glass(250), Bottle(500) }`
  - `@Immutable data class LogUiModel(val id: LogId, val amount: Milliliters, val beverage: BeverageType, val time: LocalTime)`
- **`@Immutable data class HydrationUiState`:** `isLoading = true`, `logged = 0 ml`, `goal = 2000 ml`, `coffeeOffset = 0 ml`, `pace = PaceStatus.OnTrack`, `workStart = 09:00`, `workEnd = 18:00`, `vessels = [Sip, Glass, Bottle]`, `recentLogs`, `bundleWithEyeBreaks = true`, `eveningWindDown = true`.
  - Derived: `totalGoal = goal + coffeeOffset`; `fillFraction = (logged / max(totalGoal, 1)).coerceIn(0f, 1f)`.
- **`HydrationIntent`:** `TapVessel(id)`, `LogCoffee`, `SetBundling(enabled)`, `SetEveningWindDown(enabled)`, `Undo(logId)`.
- **`HydrationEffect`:** `Splash(amount)`, `ShowUndo(logId, amount, isCoffee)`, `ShowSaveError`.

## 4. Store Logic & DI (`HydrationStore.kt`, `HydrationModule.kt`)
- **Injected (`viewModelOf(::HydrationStore)`):** `ObserveTodayHydrationUseCase`, `LogWaterUseCase`, `LogCoffeeUseCase`, `UndoWaterLogUseCase`, `UpdateHydrationPrefsUseCase`, `HapticsPort`, `ChimePort`, `TimeSource`.
- **State Derivation:** `observeToday().map { it.toUiState() }.stateIn(viewModelScope, WhileSubscribed(5_000), HydrationUiState())`. Keeps the latest `5` logs (`MAX_RECENT = 5`, newest first).
- **Intent Handling:**
  - `TapVessel`: writes SQLDelight + best-effort Health sync -> on success plays `haptics.light(); chime.droplet()`, emits `Splash` + `ShowUndo`; on failure emits `ShowSaveError`.
  - `LogCoffee`: writes `60 ml` `CoffeeTea` + `150 ml` `goalOffset` (no Health sync) -> `haptics.light()`, emits `ShowUndo(isCoffee = true)`; on failure emits `ShowSaveError`.
  - `SetBundling`, `SetEveningWindDown`, `Undo`: call use cases (results currently ignored).

## 5. Screen Composition (`HydrationScreen.kt`)
Top-to-bottom inside `HydrationRoute` (manages `splash` counter + localized `GlassSnackbar` Undo/Error) -> `HydrationScreen`:
1. `ScreenHeader` (title + `workStart–workEnd` pacing subtitle).
2. Logged liters (`formatLiters`, `32.sp` `tabular`) + goal subtitle (`water_of_goal` / `water_of_goal_coffee`) + Clear flat-glass pace pill (`OnTrack` / `Behind` / `GoalReached`).
3. `220×260.dp` `GlassVessel` (wave + 22 splash bubbles, static under Reduce Motion).
4. 3 `VesselButton`s (`heightIn(min = 84.dp).glassClickable().liquidGlass(Clear)`).
5. Coffee row (`Modifier.surface().clickable(Role.Button)`).
6. Preferences `SurfaceCard` (2 `SwitchRow`s: `bundleWithEyeBreaks`, `eveningWindDown`).
7. Today's log `SurfaceCard` (`IllustrationKind.EmptyWater` when empty; up to 5 rows with `GlassDivider`).

## 6. Navigation & Cross-Feature Integration
- **Entry:** Dock tab 1 (`WaterDest`) and deep link `flowpulse://water`.
- **Cross-feature:** Shares SQLDelight SSOT with `GazeAndSip` combo ritual (`+250 ml`), Lock Screen / widgets (`LogWaterFromGlanceUseCase`), `FlowStore` water strain relief, `InsightsStore` 7-day chart, and `PlanNudgesUseCase` (`bundleWithEyeBreaks`, `eveningWindDown`).

## 7. Tests & Known Issues
- **Tests (`HydrationStoreTest.kt`, 6 tests):** vessel tap + splash/undo/feedback, coffee goal offset, undo, write error, bundling toggle, external Lock Screen log reactivity. *Gaps:* `SetEveningWindDown`, coffee undo/error, `Undo`/`updatePrefs` errors, `MAX_RECENT = 5` cap, `PaceStatus` transitions.
- **Known Issues:**
  1. `snackbar.showSnackbar(...)` suspends sequential `CollectEffects`, stalling `Splash` animations on rapid vessel taps (`HydrationScreen.kt#L77-L88`).
  2. Coffee rows in "Today's log" display `60 ml` (`amount`) instead of `+150 ml` (`goalOffset`) (`HydrationStore.kt#L81-L83`, `HydrationScreen.kt#L186`).
  3. `Undo` and `updatePrefs` swallow `Result.failure` (`HydrationStore.kt#L66-L68`).
  4. `ObserveTodayHydrationUseCase` has no time ticker, so `pace` never transitions to `Behind` while idle (`HydrationUseCases.kt#L106-L113`).
  5. `VesselButton` renders `"+${v.amount.value}"` without units and BiDi-reverses to `250+` in Arabic RTL (needs `\u200E` prefix, `HydrationScreen.kt#L220`).
  6. `isLoading` is unused; Coffee row uses `.surface().clickable()` instead of `glassClickable`.
