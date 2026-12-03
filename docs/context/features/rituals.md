# Feature Context: `:feature:rituals` (Eyes-Free Micro-Break Player)

> Parent context: [docs/context/README.md](../README.md)

## 1. Purpose & User Story
Catalog and fullscreen dimmed ("eyes-free") timer (`RitualsDest`, Dock tab 2) for 4 micro-breaks:
- `GazeAndSip` (`25s`, relieves `Eyes` + `Water`, auto-logs `250 ml`, badged *"Best at a commit"*),
- `Gaze202020` (`20s`, relieves `Eyes`),
- `CarpalGlide` (`60s`, relieves `Wrists`),
- `TechNeckOpener` (`45s`, relieves `Neck`).

## 2. Files
- `feature/rituals/src/commonMain/kotlin/app/flowpulse/feature/rituals/RitualContract.kt`
- `feature/rituals/src/commonMain/kotlin/app/flowpulse/feature/rituals/RitualsStore.kt`
- `feature/rituals/src/commonMain/kotlin/app/flowpulse/feature/rituals/RitualsScreen.kt`
- `feature/rituals/src/commonMain/kotlin/app/flowpulse/feature/rituals/RitualsModule.kt`
- `feature/rituals/src/commonMain/composeResources/values/strings.xml` & `values-ar/strings.xml` (36 keys each, 100% parity)
- `feature/rituals/src/commonTest/kotlin/app/flowpulse/feature/rituals/RitualsTest.kt`

## 3. MVI Contract (`RitualContract.kt`)
- **`@Immutable data class PlayerState`:** `ritual: RitualKind`, `trigger: Boundary?`, `elapsedSec: Int = 0`; derived `totalSec`, `secondsLeft`, `progress`, `isFinished`.
- **`@Immutable data class RitualsUiState`:** `rituals: ImmutableList<RitualKind> = RitualKind.entries.toImmutableList()`, `player: PlayerState? = null`.
- **`RitualsIntent`:** `Start(ritual: RitualKind, trigger: Boundary? = null)`, `EndEarly`.
- **`RitualsEffect`:** `Done(ritual: RitualKind, waterLogged: Milliliters)`, `SaveFailed`.
- **Pure Reducer:** `RitualsReducer` over `RitualsPartial` (`Started`, `Ticked`, `Stopped`).

## 4. Store Logic & DI (`RitualsStore.kt`, `RitualsModule.kt`)
- **Injected (manual `viewModel { ... }` due to default `tick` & optional `observeStrain`):** `CompleteRitualUseCase`, `HapticsPort`, `ChimePort`, `ObserveStrainUseCase?`.
- **State & Timer:** Local `MutableStateFlow(RitualsUiState())`. `Start` cancels any prior `timer: Job`, reduces `Started`, calls `haptics.light()`, loops `delay(tick)` + `reduce(Ticked)` until `isFinished`. On finish: samples `peakDebt` from `observeStrain`, calls `CompleteRitualUseCase` (records `RitualCompletion`, logs `250 ml` for `GazeAndSip`, sends `WorkstationSignal.BreakTaken`), fires `haptics.success(); chime.ritualDone()` + `RitualsEffect.Done` (or `SaveFailed`), and reduces `Stopped`. `EndEarly` cancels `timer` and persists nothing.

## 5. Screen Composition (`RitualsScreen.kt`)
- `RitualsRoute`: runs `LaunchedEffect(autoStart, trigger)` to start and call `onAutoStartConsumed()`, shows `Done` / `SaveFailed` via `GlassSnackbar`.
- `RitualsScreen`:
  1. Scrollable catalog: `ScreenHeader`, `IllustrationKind.RitualHorizon`, 4 `RitualRow`s (`Modifier.surface().clickable(Role.Button)`), medical disclaimer.
  2. Overlay `AnimatedVisibility(state.player != null)`: `EyesFreeTheme` (`#010B11` + `reduceTransparency = true`) wrapping `Player` (`220.dp` `Canvas` countdown ring + `56.sp` tabular `secondsLeft` + timed step `title`/`body` + `GhostButton(end_early)`).

## 6. Navigation & Cross-Feature Integration
- **Entry:** Dock tab 2 (`RitualsDest`), `FlowRoute` suggestion CTA (`autoStart` + `trigger`), or deep link `flowpulse://ritual/<RitualKind>`.
- **Cross-feature:** Completion relieves strain on `FlowScreen`, increments `ritualsCompleted` / `boundaryRitualsCompleted` on `InsightsScreen`, logs `+250 ml` water on `HydrationScreen`/Health/Lock Screen (`GazeAndSip`), and sends `BreakTaken` to return `FlowState` to `Focus`.

## 7. Tests & Known Issues
- **Tests (`RitualsTest.kt`, 3 tests):** reducer purity, `GazeAndSip` full completion (`+250 ml` + `BreakTaken`), `EndEarly` saves nothing. *Gaps:* `SaveFailed`, `observeStrain` `peakDebt` sampling, mid-ritual restart, step transitions.
- **Known Issues:**
  1. **[P0 Touch Pass-Through]** `Player` overlay does not consume pointer input — tapping background hits `RitualRow`s underneath (`RitualsScreen.kt#L99-L114`).
  2. **[Structured Concurrency]** `runCatching { obs().first() }` swallows `CancellationException` on `EndEarly` (`RitualsStore.kt#L58-L63`).
  3. **[UX]** Zero audio/haptic cues at mid-ritual step changes and no OS brightness dimming despite `"Eyes-free"` copy (`RitualsStore.kt#L51-L66`).
  4. **[UI/Nav]** `GlassDock` stays brightly visible over `EyesFreeTheme`, missing `BackHandler`, and `state.player?.let` defeats `fadeOut()` (`RitualsScreen.kt#L111-L113`).
  5. **[Attribution]** Deep-linked rituals pass `trigger = null` even when `FlowState` is `BoundaryOpen`, undercounting Insights `boundaryBreakPercent` (`App.kt#L157-L160`).
  6. **[A11y/i18n]** Background list remains in accessibility tree behind `Player`; countdown merges duplicate labels; `letterSpacing = 0.5.sp` + unbundled `FontWeight.Bold` on Arabic badge (`RitualsScreen.kt#L130-L131`); raw px `stroke = 10f`.
