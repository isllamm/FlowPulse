# Feature Context: `:feature:flow-session` (Flow / Home)

> Parent context: [docs/context/README.md](../README.md)

## 1. Purpose & User Story
Start destination (`FlowDest`, Dock tab 0). Displays the current cognitive protection state (`Deep focus · nudges paused`, `Break open · good moment`, or `In a meeting · shield on`), overall physical readiness (`0–100%`) in an animated `LiquidOrb`, a contextual break banner *only* when a natural workstation boundary opens, a 2×2 body-strain grid (`Eyes`, `Water`, `Wrists`, `Neck`), today's session/breaks summary, and the Settings sheet trigger.

## 2. Files
- `feature/flow-session/src/commonMain/kotlin/app/flowpulse/feature/flowsession/FlowContract.kt`
- `feature/flow-session/src/commonMain/kotlin/app/flowpulse/feature/flowsession/FlowStore.kt`
- `feature/flow-session/src/commonMain/kotlin/app/flowpulse/feature/flowsession/FlowScreen.kt`
- `feature/flow-session/src/commonMain/kotlin/app/flowpulse/feature/flowsession/FlowModule.kt`
- `feature/flow-session/src/commonMain/composeResources/values/strings.xml` & `values-ar/strings.xml` (38 keys each, 100% parity)
- `feature/flow-session/src/commonTest/kotlin/app/flowpulse/feature/flowsession/FlowStoreTest.kt`

## 3. MVI Contract (`FlowContract.kt`)
- **Supporting Types:**
  - `enum class StrainStatus { Ok, Soon, Due }`
  - `@Immutable data class StrainUi(val kind: StrainKind, val ratio: Float, val status: StrainStatus)`
  - `sealed interface FlowUi { Focus; BoundaryOpen(boundary: Boundary); Meeting }`
  - `@Immutable data class SuggestionUi(val ritual: RitualKind, val isCombo: Boolean)`
- **`@Immutable data class FlowUiState`:** `isLoading: Boolean = true`, `flow: FlowUi = Focus`, `readiness: Float = 1f`, `strain: ImmutableList<StrainUi> = persistentListOf()`, `suggestion: SuggestionUi? = null`, `sessionMinutes: Long = 0`, `breaksToday: Int = 0`, `now: LocalDateTime? = null`.
- **`FlowIntent`:** `StartSuggestion`, `Dismiss`.
- **`FlowEffect`:** `OpenRitual(val ritual: RitualKind, val trigger: Boundary?)`.

## 4. Store Logic & DI (`FlowStore.kt`, `FlowModule.kt`)
- **Injected (`viewModelOf(::FlowStore)`):** `ObserveFlowStateUseCase`, `ObserveStrainUseCase` (30s tick), `ObserveHydrationPrefsUseCase`, `ObserveTodaySummaryUseCase` (30s tick), `EvaluateBoundaryUseCase`, `SendSignalUseCase`, `HapticsPort`, `ChimePort`, `TimeSource`.
- **State Derivation:** Shares `flowState = observeFlow().shareIn(viewModelScope, Eagerly, replay = 1)`. Combines `flowState`, `observeStrain()`, `observePrefs()`, `observeSummary()` into `state` (`WhileSubscribed(5_000)`):
  - `readiness = 1f - mean(min(debt_i, 1f))`
  - `StrainStatus`: `Due` (`>= 1.0f`), `Soon` (`>= 0.75f`), `Ok` (`< 0.75f`).
- **Side Effects:**
  - `init`: `flowState.distinctUntilChangedBy { it is FlowState.BoundaryOpen }` triggers `haptics.light(); chime.boundaryOpen()` on entering `BoundaryOpen`.
  - `StartSuggestion`: emits `FlowEffect.OpenRitual(suggestion.ritual, boundary)`.
  - `Dismiss`: sends `WorkstationSignal.FocusStarted(now)` to return to `FlowState.Focus`.

## 5. Screen Composition (`FlowScreen.kt`)
Top-to-bottom inside `FlowRoute` -> `FlowScreen`:
1. `ScreenHeader` (localized weekday + `formatHm` subtitle) + `44.dp` Clear flat-glass Settings `IconButton`.
2. Centered `StatusChip` (`LiveRegionMode.Polite`).
3. `250.dp` `LiquidOrb` (`swellKey = boundary`, `clearAndSetSemantics`) + centered `displayLarge.tabular` `"$pct%"` (with `glassFillStrong` backing pill when `readiness > 0.42f`).
4. `AnimatedVisibility(visible = boundary != null)`: `SurfaceCard` showing either `banner_none` + `GhostButton(ok)` or `banner_title`, boundary lead/tail, `PrimaryButton(StartSuggestion)` + `GhostButton(later)`.
5. 2×2 `StrainPill` grid (`SurfaceCard` + icon + status text + `StrainBar`).
6. "Today" `SurfaceCard` (`today_title`, `today_body`).

## 6. Navigation & Cross-Feature Integration
- **Entry:** Start destination `FlowDest` / Dock tab 0.
- **Outbound:** `onOpenRitual(kind, trigger)` sets `pendingRitual` in `AppShell` (`App.kt`) and navigates to `RitualsDest`; `onOpenSettings` opens `SettingsSheet`.
- **Inbound reactivity:** Responds live to `ConnectorStore` paired/simulated signals, `CalendarSignalSource` meetings, `HydrationStore` logs/toggles, and `RitualsStore` completions (`BreakTaken`).

## 7. Tests & Known Issues
- **Tests (`FlowStoreTest.kt`, 3 tests):** focus silence, commit combo suggestion + haptic/chime + `OpenRitual`, dismiss to `Focus`. *Gaps:* `Meeting` state, single-dimension suggestion, `suggestion == null` banner, evening wind-down, `readiness`/`StrainStatus` mapping.
- **Known Issues:**
  1. `AnimatedVisibility(boundary != null)` mutates to `banner_none` ("Nothing is due yet") mid-exit when `Dismiss`/`BreakTaken` sets `suggestion = null` (`FlowScreen.kt#L134-L160`).
  2. Boundary chime/haptic/banner fire even when `suggestion == null` or `breakNudges == false`, and can re-fire on `FlowStore` creation if `flowState` is already `BoundaryOpen` (`FlowStore.kt#L73-L75`).
  3. "Today" card labels all rituals (including manual ones) as `"breaks at good moments"` and lacks English pluralization (`FlowScreen.kt#L171`).
  4. `StartSuggestion` reads `state.value` on a `WhileSubscribed(5_000)` flow (`FlowStore.kt#L82-L84`).
  5. `isLoading` is never rendered; `StrainPill` announces redundant TalkBack text (`FlowScreen.kt#L194-L202`); Settings button is `44.dp` (< `48.dp` min touch).
