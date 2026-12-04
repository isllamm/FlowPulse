# FlowPulse — KMP Implementation Plan (v2, reviewed)
**Liquid Glass Design · Kotlin Multiplatform · MVI · Clean Architecture · SOLID**

> v2 keeps the product idea and the module layout from v1. It fixes technical mistakes, adds what was missing (platform limits, backend, privacy, accessibility, CI), and cuts the first release to a size that can ship.
> Design details (tokens, icons, illustrations) live in [design-guide.md](design-guide.md). The clickable prototype is in [prototype/index.html](prototype/index.html).

---

## 0. Review summary

### What was already good
- Clear product idea: nudge at natural breaks, not in the middle of work.
- Dependencies point inward to a pure `:core:domain`.
- Narrow ports (`HydrationReader` / `HydrationWriter`), strategies injected as sets, `NoOp` gateways. This is real SOLID, not decoration.
- Pure reducers and one-shot effects in MVI.

### What changed and why

| # | Problem in v1 | Why it matters | Fix in v2 |
|---|---|---|---|
| 1 | The phone was expected to "track continuously" and detect a "60s keyboard pause". | iOS and Android stop background work. A phone cannot see your laptop keyboard. | Strain is **calculated from timestamps**, not from running timers. Laptop events come from the CLI through a push relay. See §2. |
| 2 | Tier 2 says "zero daemon" but needs a relay. No server in the plan. | Push to a sleeping phone needs APNs/FCM, which needs a server. | Add a small `:server` (Ktor) push relay with end-to-end encryption. See §8. |
| 3 | MVI flow: ViewModel calls use case → gets result → reduces. | Writes from the Lock Screen or widget would not show in the app. Two sources of truth. | **Database is the single source of truth.** UI state is built from `Flow`s that read the DB. Intents only write. See §3.2. |
| 4 | Glass blur with `Modifier.blur` / `RenderEffect`. | These blur the view itself, not what is **behind** it. Real frosted glass needs backdrop blur. | Capture the screen into a graphics layer and draw it again inside each glass shape, blurred and bent (own backdrop, no library). Blur works from API 31; the bending shader needs API 33. See §4. |
| 5 | `@Immutable` "guarantees Skia smart-recomposition skipping". | Skipping is done by the Compose compiler, not Skia. `List<T>` in state is unstable. | Use strong skipping (default in Kotlin 2.x) + `kotlinx.collections.immutable`. Keep `@Immutable` only on UI models. |
| 6 | `isBubbleAnimating` inside `HydrationUiState`. | Animation state in MVI state causes extra work and wrong replays. | Animations live in the Composable. State holds only data. |
| 7 | Mermaid graph links to `DOMAIN` but the subgraph id is `Domain`. Swift extension "depends on domain" only. | Diagram renders wrong. The Swift widget also needs the database to write. | Fixed graph. iOS gets **one umbrella framework** `:shared` (domain + data). See §3.1. |
| 8 | "Koin / kotlin-inject" both listed. | Two DI tools = confusion. | **Koin** only, with a `verify()` test in CI. |
| 9 | Compose Multiplatform 1.7+. | iOS became stable in **CMP 1.8**. | CMP 1.8+ and Kotlin 2.2+ minimum. Pin exact versions in `libs.versions.toml`. |
| 10 | SQL "today" uses only a start time. No timezone, no undo, no sync ids, no indexes. | Wrong totals after travel or midnight. Duplicate Health records. Slow queries. | New schema with `zone_offset`, soft delete, `updated_at`, `external_id`, indexes. See §6. |
| 11 | Sync "DietaryCaffeine" from an ml offset. | HealthKit stores caffeine in **mg**, not ml. | Store `caffeine_mg` per drink. Keep the ml goal offset separate. |
| 12 | Live Activity "all day". | Live Activities end after **8 hours** (stay on Lock Screen up to 4 more). | Restart the activity at a boundary when it is near the limit. |
| 13 | Live Activity / widget with custom glass shaders. | Widgets cannot run custom shaders or blur. | Use system materials (iOS) and translucent images (Glance). |
| 14 | No accessibility plan. Glass hurts text contrast. | App Store / Play reviews, real users, legal risk. | Contrast ≥ 4.5:1, Reduce Transparency, Reduce Motion, Dynamic Type up to 200%. See §9. |
| 15 | "Data Not Collected" privacy label + a relay + crash reports. | The label must be true. | E2E-encrypted relay with no user ids; crash reports off by default or opt-in. See §9. |
| 16 | 100% branch coverage goal. | Costly and leads to useless tests. | ≥ 90% on `:core:domain`, Turbine tests for every intent. |
| 17 | Explicit API mode everywhere. | Noise in app/feature modules. | Explicit API in `core` modules. `internal` by default in features. |
| 18 | 14 weeks for: app, iOS + Android widgets, Watch, Wear, CLI, VS Code + JetBrains plugins, Mac tray app, mDNS, Health sync. | Too much for one release. | **MVP** first (§1.3). Watch, Mac app, mDNS, IDE plugins come later. |
| 19 | Fixed 2050 ml goal and health wording. | Hydration needs differ. Health claims trigger store review. | User sets the goal at onboarding. Add "not medical advice" note. |
| 20 | No CI, release, onboarding, empty states, or error states. | Needed to ship. | Added to phases (§11). |

### Decisions made (from v1 §8)
1. **Theme on first launch:** follow the system. Light = Crystal Daylight, Dark = Abyssal Glass. User can override in Settings.
2. **First connector:** Git CLI hook (`flowpulse-cli`). macOS menu-bar app comes after launch.

---

## 1. Product

### 1.1 Core pillars
1. **Nudges at natural breaks.** Track debt for **Eyes (20-20-20)**, **Water**, **Wrists**, **Neck**. Stay quiet during deep work and meetings. Nudge at a boundary: `git commit`, CI/test wait, meeting end, or long idle on the laptop.
2. **Water and coffee.** Daily goal paced through the workday. 1-tap vessels (`+100 Sip`, `+250 Glass`, `+500 Bottle`) from app, Lock Screen, and widget. Coffee adds `+150 ml` to the goal. **Combo**: *25s Gaze + Sip* in one break. **Evening wind-down**: fewer water nudges 2h before bed.
3. **Eyes-free rest.** Screen dims, soft chime and haptics guide the break, so you look away instead of at another screen.

### 1.2 Liquid Glass look
- **Liquid Glass** controls (dock, buttons, chips, switch, snackbar, sheet): they bend and frost what is behind them and have a lit edge. They float over slow aqua / cerulean / teal light.
- The **Flow Orb** shows readiness as liquid. Waves slow down in deep focus and shimmer teal when a break opens.
- The **Glass Vessel** on the Water tab fills with a spring and bubbles when you log water.
- Two atmospheres: **Crystal Daylight** (light) and **Abyssal Glass** (dark).
- Glass is used for **navigation and floating controls**. Reading content sits on calmer, more solid surfaces so text stays readable. Full rules: [design-guide.md](design-guide.md).

### 1.3 MVP scope (first store release)

| In MVP | After MVP |
|---|---|
| Android + iOS app (Flow, Water, Rituals, Insights, Connect) | watchOS / Wear OS companions |
| Git CLI hook + push relay (Tier 2) | macOS menu-bar app + LAN mDNS (Tier 3) |
| Calendar meeting shield (Tier 1, on-device) | VS Code / JetBrains extensions |
| iOS Live Activity + Lock Screen widget, Android Glance widget + notification | Spatial audio |
| HealthKit / Health Connect: water only | Caffeine (mg) and mindful minutes sync |

---

## 2. Platform reality check (read this first)

**Who owns the clock?** Nobody runs a timer. Each strain debt is a pure function of time:

```kotlin
// :core:domain — no timers, no background work
debt(now) = f(now - lastRelief, workedMinutesSinceRelief, settings)
```

- **App open:** the UI recomputes debt every few seconds from the DB and `Clock`.
- **App closed:** the app schedules **local notifications** for when a debt will cross its threshold (inexact, re-planned on every change).
- **Laptop events** (`commit`, `build-wait`, `idle`): the CLI sends an encrypted event → relay → APNs / FCM → phone. The phone shows a notification (iOS `timeSensitive`, Android high-priority channel) or updates the Live Activity by push.
- **Meetings:** read from the on-device calendar (EventKit / CalendarContract). No server needed.

Platform limits to design for:

| Topic | iOS | Android |
|---|---|---|
| Background work | No long-running work. Silent push is throttled. Use visible notifications or Live Activity push. | No exact alarms by default (Android 14+). Use WorkManager / inexact alarms. Avoid foreground services. |
| Lock Screen | Live Activity max 8h. Use `LiveActivityIntent` so buttons run in the app process. | Ongoing notification can be dismissed by the user (Android 14+). Use a Glance widget too. |
| Shared data | SQLite in an **App Group** container so the widget can read it. | Same process, normal DB. |
| Permissions | Notifications, Calendar, Health. Ask at the moment of use, not at launch. | `POST_NOTIFICATIONS` (13+), Calendar, Health Connect. |
| LAN (later) | Local Network permission + `NSBonjourServices`. Works only while the app is open. | `NsdManager`. |

---

## 3. Architecture

### 3.1 Modules

```mermaid
flowchart TD
    subgraph Apps["Entry points"]
        CMP[":composeApp — Android app, DI root, NavHost"]
        SHARED[":shared — iOS umbrella framework (exports domain + data)"]
        IOS["iosApp — Xcode host, Live Activity, Widget (Swift)"]
        AWID[":androidWidgets — Glance widget + notification"]
    end

    subgraph Features["Features (MVI)"]
        F_FLOW[":feature:flow-session"]
        F_WATER[":feature:hydration"]
        F_RITUAL[":feature:rituals"]
        F_STATS[":feature:insights"]
        F_CONN[":feature:connector"]
    end

    DS[":core:designsystem — LiquidGlassTheme, Liquid Glass lens, LiquidWave"]

    subgraph DomainBox[":core:domain — pure Kotlin"]
        DOMAIN["Entities · Use cases · Ports"]
    end

    subgraph Infra["Infrastructure"]
        DATA[":core:data — SQLDelight, DataStore, Ktor client"]
        PLAT[":core:platform — haptics, audio, notifications, calendar"]
        HEALTH[":core:health — HealthKit / Health Connect"]
    end

    SERVER[":server — Ktor push relay (separate deploy)"]
    CLI["flowpulse-cli (Node, separate repo)"]

    CMP --> F_FLOW & F_WATER & F_RITUAL & F_STATS & F_CONN
    CMP --> DATA & PLAT & HEALTH & DS
    SHARED --> F_FLOW & F_WATER & F_RITUAL & F_STATS & F_CONN & DATA & PLAT & HEALTH
    IOS --> SHARED
    AWID --> DOMAIN & DATA
    F_FLOW & F_WATER & F_RITUAL & F_STATS & F_CONN --> DS & DOMAIN
    DATA & PLAT & HEALTH --> DOMAIN
    CLI -. encrypted events .-> SERVER
    SERVER -. APNs / FCM .-> CMP & IOS
```

Rules:
- `:core:domain` may only use `kotlinx-coroutines-core` and `kotlinx-datetime`. No Compose, Android, UIKit, SQLDelight, Ktor.
- Features never import `:core:data`. They get use cases from DI.
- iOS gets **one** exported framework (`:shared`). Several KMP frameworks in one iOS app duplicate the Kotlin runtime and break type sharing.
- `:core:health` is split out because it is permission-heavy and has its own `NoOp` fallback.

### 3.2 MVI: the database is the source of truth

```mermaid
sequenceDiagram
    participant UI as Compose screen
    participant VM as HydrationStore (ViewModel)
    participant UC as Use cases
    participant DB as SQLDelight (Flow)
    participant LS as Lock Screen / Widget

    UI->>VM: onIntent(TapVessel(VesselId.Glass))
    VM->>UC: logWater(250.ml, Source.WaterTab)
    UC->>DB: insert
    LS->>DB: insert (from LiveActivityIntent / Glance)
    DB-->>UC: observeToday() emits
    UC-->>VM: TodayHydration
    VM-->>UI: StateFlow<HydrationUiState>
    VM-->>UI: effect: PlayDropletChime, ShowUndo
```

```kotlin
// :feature:hydration — contract
@Immutable
data class HydrationUiState(
    val logged: Milliliters = Milliliters(0),
    val goal: Milliliters = Milliliters(2_000),     // set by user at onboarding
    val coffeeOffset: Milliliters = Milliliters(0),
    val pace: PaceStatus = PaceStatus.OnTrack,
    val vessels: ImmutableList<VesselUiModel> = persistentListOf(),
    val recentLogs: ImmutableList<LogUiModel> = persistentListOf(),
    val bundleWithEyeBreaks: Boolean = true,
    val eveningWindDown: Boolean = true,
) {
    val totalGoal: Milliliters get() = goal + coffeeOffset
    val fillFraction: Float get() = (logged.value.toFloat() / totalGoal.value.coerceAtLeast(1)).coerceIn(0f, 1f)
}

sealed interface HydrationIntent {
    data class TapVessel(val id: VesselId) : HydrationIntent
    data object LogCoffee : HydrationIntent
    data class SetBundling(val enabled: Boolean) : HydrationIntent
    data class SetEveningWindDown(val enabled: Boolean) : HydrationIntent
    data class Undo(val logId: LogId) : HydrationIntent
}

sealed interface HydrationEffect {
    data object PlayDropletChime : HydrationEffect
    data object LightHaptic : HydrationEffect
    data class ShowUndo(val logId: LogId, val amount: Milliliters) : HydrationEffect
}

// :feature:hydration — store
internal class HydrationStore(
    observeToday: ObserveTodayHydrationUseCase,
    observePrefs: ObserveHydrationPrefsUseCase,
    private val logWater: LogWaterUseCase,
    private val undoLog: UndoWaterLogUseCase,
    private val setPrefs: UpdateHydrationPrefsUseCase,
) : ViewModel() {

    val state: StateFlow<HydrationUiState> =
        combine(observeToday(), observePrefs(), ::toUiState)          // pure mapper
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HydrationUiState())

    private val _effects = Channel<HydrationEffect>(Channel.BUFFERED)
    val effects: Flow<HydrationEffect> = _effects.receiveAsFlow()

    fun onIntent(intent: HydrationIntent) {
        viewModelScope.launch {
            when (intent) {
                is HydrationIntent.TapVessel -> logWater(intent.id, Source.WaterTab).onSuccess { log ->
                    _effects.send(HydrationEffect.PlayDropletChime)
                    _effects.send(HydrationEffect.ShowUndo(log.id, log.amount))
                }
                HydrationIntent.LogCoffee -> logWater.coffee(Source.WaterTab)
                is HydrationIntent.SetBundling -> setPrefs { copy(bundleWithEyeBreaks = intent.enabled) }
                is HydrationIntent.SetEveningWindDown -> setPrefs { copy(eveningWindDown = intent.enabled) }
                is HydrationIntent.Undo -> undoLog(intent.logId)
            }
        }
    }
}
```

Notes:
- Use the multiplatform `androidx.lifecycle` `ViewModel`.
- Collect effects with `LaunchedEffect` + lifecycle (`repeatOnLifecycle(STARTED)`), so they are not lost or replayed.
- Keep a `Reducer` only for screens with local UI state that is not in the DB (e.g. the ritual player). Do not force a reducer where a mapper is enough.

### 3.3 SOLID matrix (kept from v1, small fixes)

| Principle | How | Examples |
|---|---|---|
| **S** | One use case = one rule. Math, state, DB, and haptics are in different classes. | `CalculateHydrationDebtUseCase`, `EvaluateBoundaryUseCase`, `SqlDelightHydrationWriter` |
| **O** | New strain types and signal sources are added as new classes in a `Set<T>`. The engine does not change. | `StrainDimensionStrategy`, `FlowSignalSource` (`GitRelaySignalSource`, `CalendarSignalSource`) |
| **L** | Gateways never throw. They return `Result<T>` / `Flow`. `NoOp` versions behave like real ones. | `HealthSyncGateway` → `HealthKitGateway`, `HealthConnectGateway`, `NoOpHealthSyncGateway` |
| **I** | Small ports by role. Readers cannot write. | `HydrationReader`, `HydrationWriter`, `HapticsPort`, `ChimePort` |
| **D** | Domain owns interfaces. Data and platform implement them. Wired in Koin. | `:composeApp` and `:shared` DI roots |

### 3.4 Domain sketch

```kotlin
@JvmInline value class Milliliters(val value: Int) {
    init { require(value >= 0) { "Milliliters must be >= 0" } }
    operator fun plus(o: Milliliters) = Milliliters(value + o.value)
}

@JvmInline value class Debt(val ratio: Float) {            // 0 = rested, 1 = due now
    init { require(ratio in 0f..1.5f) }
    val isDue get() = ratio >= 1f
}

interface StrainDimensionStrategy {
    val kind: StrainKind
    fun debt(now: Instant, history: ReliefHistory, settings: StrainSettings): Debt   // pure, no suspend
}

interface FlowSignalSource {
    val tier: SignalTier
    fun signals(): Flow<WorkstationSignal>
}

// Boundary rules (EvaluateBoundaryUseCase)
// - FlowActive or MeetingActive  -> stay quiet
// - Boundary + eyes >= 0.85 + water >= 0.85 + bundling on -> GazeAndSipCombo
// - Boundary + any debt >= 1.0 -> single ritual for the highest debt
// - Within 2h of bedtime + wind-down on -> no water nudge, eyes/wrists/neck only
```

---

## 4. Design system (`:core:designsystem`)

Full spec, tokens, icons and illustration rules: **[design-guide.md](design-guide.md)**. Kotlin token sketch: [theme/LiquidGlassTheme.kt](theme/LiquidGlassTheme.kt).

Technical choices:
- **Backdrop:** `liquidBackdropSource` records content into a graphics layer. `liquidGlass` draws that layer again inside its own shape. Haze was dropped: its public API blurs but cannot bend its input.
- **Bending lens:** one shader text, run as AGSL on Android 13+ and as SkSL on iOS. Blur first, then bend a rim band. Falls back to blur only on Android 12, and to a flat veil with a lit edge on Android 11 and older.
- **One backdrop:** the whole screen, recorded once, for the dock and snackbar: the only glass that bends. Controls over the plain water background use flat glass (nothing to bend). Glass never sits inside the content it samples.
- **Liquid waves:** plain `Canvas` + `withFrameNanos`. No shader needed.
  `y(x,t) = h + A1·sin(k1·x + ω1·t) + A2·cos(k2·x − ω2·t)`
- **Battery:** stop wave animation when the screen is not visible, when Reduce Motion is on, and in Low Power / Battery Saver. Static frame instead.
- **Accessibility switches:** Reduce Transparency → solid surfaces. Reduce Motion → no waves, no bubbles, cross-fades only.
- **iOS 26 Liquid Glass:** system bars and sheets on iOS 26 are already glass. Keep our glass subtle so it does not fight the system. Native Lock Screen pieces use system materials.

---

## 5. Tech stack

| Area | Choice | Note |
|---|---|---|
| Language / UI | Kotlin 2.2+ (K2), Compose Multiplatform 1.8+ | Pin in `libs.versions.toml` |
| State | `androidx.lifecycle` ViewModel (KMP), `StateFlow`, `Channel` | |
| Navigation | Navigation Compose (KMP, type-safe routes) | |
| DI | Koin (+ `verify()` test) | One DI tool only |
| DB | SQLDelight 2.x + coroutines extensions | App Group path on iOS |
| Prefs | DataStore (KMP) | |
| Dates | `kotlinx-datetime` | All "today" logic uses the user's time zone |
| Network | Ktor Client 3.x + `kotlinx.serialization` | Relay registration only |
| Backend | Ktor Server + APNs/FCM | Small, stateless, E2E payloads |
| Glass | Own backdrop + AGSL/SkSL lens | Blur and bend (Haze removed) |
| Collections | `kotlinx-collections-immutable` | Stable UI state |
| Logging | Kermit | No PII in logs |
| Tests | kotlin-test, Turbine, Kotest assertions, Konsist, Roborazzi (screenshots) | |
| Quality | Detekt + ktlint (Spotless), Compose compiler stability reports | |
| CI/CD | GitHub Actions (Linux for JVM/Android, macOS for iOS), fastlane | |

---

## 6. SQLDelight schema (`:core:data`)

```sql
-- WorkSession.sq
CREATE TABLE work_session (
  id TEXT NOT NULL PRIMARY KEY,
  started_at_ms INTEGER NOT NULL,
  ended_at_ms INTEGER,
  zone_offset_min INTEGER NOT NULL,             -- time zone at start
  active_tier TEXT NOT NULL,
  flow_protected_sec INTEGER NOT NULL DEFAULT 0,
  boundaries_hit INTEGER NOT NULL DEFAULT 0
);

-- HydrationLog.sq
CREATE TABLE hydration_log (
  id TEXT NOT NULL PRIMARY KEY,                 -- UUID, also the idempotency key
  session_id TEXT REFERENCES work_session(id) ON DELETE SET NULL,
  volume_ml INTEGER NOT NULL CHECK (volume_ml >= 0),
  beverage_type TEXT NOT NULL,                  -- WATER | SPARKLING | ELECTROLYTE | COFFEE_TEA
  goal_offset_ml INTEGER NOT NULL DEFAULT 0,    -- +150 for coffee
  caffeine_mg INTEGER NOT NULL DEFAULT 0,       -- for HealthKit (mg)
  source TEXT NOT NULL,                         -- WATER_TAB | LOCK_SCREEN | WIDGET | COMBO_RITUAL | HEALTH_SYNC
  logged_at_ms INTEGER NOT NULL,
  zone_offset_min INTEGER NOT NULL,
  local_day TEXT NOT NULL,                      -- 'YYYY-MM-DD' in user's zone at log time
  updated_at_ms INTEGER NOT NULL,
  deleted INTEGER NOT NULL DEFAULT 0,           -- soft delete for undo + sync
  external_id TEXT                              -- HealthKit / Health Connect record id
);
CREATE INDEX hydration_day_idx ON hydration_log(local_day, deleted);
CREATE UNIQUE INDEX hydration_external_idx ON hydration_log(external_id) WHERE external_id IS NOT NULL;

selectDayWaterMl:
SELECT COALESCE(SUM(volume_ml), 0) FROM hydration_log
WHERE local_day = :day AND deleted = 0 AND beverage_type != 'COFFEE_TEA';

selectDayGoalOffsetMl:
SELECT COALESCE(SUM(goal_offset_ml), 0) FROM hydration_log
WHERE local_day = :day AND deleted = 0;

-- VesselPreset.sq
CREATE TABLE vessel_preset (
  id TEXT NOT NULL PRIMARY KEY,
  label_key TEXT NOT NULL,                      -- string resource key, not display text
  volume_ml INTEGER NOT NULL,
  sort_order INTEGER NOT NULL
);

-- RitualCompletion.sq
CREATE TABLE ritual_completion (
  id TEXT NOT NULL PRIMARY KEY,
  session_id TEXT REFERENCES work_session(id) ON DELETE SET NULL,
  ritual_kind TEXT NOT NULL,                    -- EYE_20_20_20 | GAZE_AND_SIP | WRIST | NECK
  trigger_boundary TEXT NOT NULL,
  peak_debt_ratio REAL NOT NULL,
  duration_sec INTEGER NOT NULL,
  completed_at_ms INTEGER NOT NULL,
  local_day TEXT NOT NULL
);
CREATE INDEX ritual_day_idx ON ritual_completion(local_day);
```

- Use SQLDelight **migrations** (`.sqm`) from version 1. Test them in CI.
- iOS: open the DB in the App Group folder with WAL mode, so the app and widget can both read.

---

## 7. Lock Screen and widgets

| Surface | Shows | Actions | Tech |
|---|---|---|---|
| iOS Live Activity + Dynamic Island | Flow state, strain bar, `1.25 / 2.20 L` | `+250 ml`, `25s Gaze + Sip` | ActivityKit, `LiveActivityIntent` (runs in app process → calls `:shared`), push-token updates from relay |
| iOS Lock Screen / Home widget | Water ratio, next break | `+250 ml` | WidgetKit, App Group DB, `AppIntent` |
| Android Glance widget | Same | `+250 ml`, start break | Glance `actionRunCallback` → use case |
| Android notification | Flow state during work hours | `+250 ml`, Start break | Ongoing notification, no foreground service |

Goal: log `+250 ml` from a locked phone in **< 0.5 s**, and see it in the app without restart.

---

## 8. Connector and relay (Git CLI first)

1. User opens **Connect** tab → app creates a key pair and shows a **QR + 8-char code**.
2. On the laptop: `npx flowpulse-cli pair <code>` (or scan QR). CLI and phone exchange keys (X25519). The relay only sees a random device token.
3. CLI installs global git hooks (`post-commit`, optional `pre-push`) and a `flowpulse wait -- <cmd>` wrapper for builds/tests.
4. On event: CLI encrypts `{type, at}` → `POST /v1/events` → relay → APNs / FCM → phone decrypts and runs `EvaluateBoundaryUseCase`.

Rules:
- Relay stores nothing except device push tokens. No accounts, no emails.
- Rate limit per device. Events older than 2 minutes are dropped.
- CLI works offline (no-op) and never blocks a commit (hook exits in < 50 ms, sends in background).
- Unpair from either side deletes the token.

---

## 9. Privacy, security, accessibility, localization

**Privacy**
- All health and water data stays on device. No analytics SDKs in MVP.
- Crash reporting: off by default, opt-in. Otherwise the store label is not "Data Not Collected".
- Health data is never sent to the relay.

**Security**
- E2E encryption for relay events. Keys in Keychain / Android Keystore.
- Certificate pinning not needed for v1 (payload is already encrypted); TLS required.

**Accessibility**
- Text contrast ≥ 4.5:1 on every glass surface, in both themes (test over the brightest part of the background).
- Respect Reduce Transparency, Reduce Motion, Bold Text, Dynamic Type / font scale up to 200%.
- Touch targets ≥ 44 pt (iOS) / 48 dp (Android).
- The orb and vessel have text values next to them; color is never the only signal.
- Rituals work with eyes closed: voice/chime cues + haptics.

**Localization**
- All strings in Compose resources. Units `ml` / `oz` from user setting.
- Layouts support RTL. Mirror only directional icons (arrows, back). Never mirror the logo or the droplet.
- Health wording: "suggestion", not "you must". Add "Not medical advice" in onboarding and settings.

---

## 10. Testing and CI

| Layer | Test | Gate |
|---|---|---|
| Domain | Unit tests with a fake `Clock`. Simulate full workdays (`runTest`). | ≥ 90% line coverage |
| Data | SQLDelight in-memory driver; migration tests | All migrations pass |
| Features | Turbine: each intent → expected state and exactly one effect | All intents covered |
| Architecture | Konsist: domain imports, no `data` in features, use cases have one `invoke`, UI state has no `Mutable*` | Must pass |
| DI | `koin.verify()` | Must pass |
| UI | Roborazzi screenshots: light, dark, reduce transparency, 1.0x / 1.5x / 2.0x font | Diff review |
| Native | Locked-device test: Lock Screen `+250 ml` → DB → widget + app update | Manual checklist per release |
| Relay | Duplicate and replayed events produce one boundary | Must pass |

CI: PR → lint + JVM tests + Konsist + Android build (Linux). Main → iOS build + tests (macOS). Release tag → fastlane to TestFlight / Play internal track.

---

## 11. Phases (MVP ≈ 12 weeks, after-MVP listed separately)

> Phases 0–11 codebase implementation is complete (see §14 for status and remaining external release/store ops).

> Timeline depends on team size. Tell me the team size and I will adjust.

| Phase | Weeks | Build | Done when |
|---|---|---|---|
| **0. Skeleton** | 1 | Version catalog, convention plugins (`build-logic`), modules, Koin, Konsist, Detekt, CI. Spikes: Liquid Glass lens at 60 fps on a mid-range Android + iPhone; `LiveActivityIntent` calling `:shared` and writing to App Group DB. | CI green; both spikes demoed on device |
| **1. Domain + data** | 2–3 | Strategies (eyes, water, wrists, neck), `EvaluateBoundaryUseCase`, combo + wind-down rules, SQLDelight schema + migrations, DataStore prefs, vessel presets. | Workday simulations pass; ≥ 90% domain coverage |
| **2. Design system** | 4–5 | Tokens, `LiquidGlassTheme`, `CausticBackdrop`, Liquid Glass + calm surfaces, `LiquidOrb`, `GlassVessel`, `GlassDock`, icons, illustrations. Reduce Motion / Transparency. | Screenshot matrix approved; contrast checks pass |
| **3. Features** | 6–8 | Onboarding (goal, permissions in context), Flow, Water, Rituals (player + haptics + chimes), Settings, empty/error states. | Turbine tests for every intent; eyes-closed ritual test |
| **4. Native surfaces** | 9–10 | Live Activity + widget (iOS), Glance widget + notification (Android), local notification planner. | Locked-device test passes offline |
| **5. Connector + health** | 11 | Relay server, CLI pairing + git hooks + `wait` wrapper, Calendar shield, water-only Health sync. | Commit → phone < 2 s over push; no duplicate Health records after airplane-mode test |
| **6. Insights + release** | 12 | Insights charts, battery check (< 2% per 8h with app mostly closed), store listings, privacy labels, 2-week beta. | Beta feedback fixed; store approval |
| **After MVP** | — | watchOS / Wear OS, macOS menu-bar app + LAN mDNS (< 400 ms), IDE extensions, caffeine + mindful sync, spatial audio. | — |

---

## 12. Project structure

```text
flowpulse-kmp/
├── build-logic/            # convention plugins: kmp-library, kmp-compose, kmp-feature
├── gradle/libs.versions.toml
├── composeApp/             # Android app, DI root, NavHost
├── shared/                 # iOS umbrella framework (export domain + data + features)
├── iosApp/                 # Xcode host, LiveActivity, Widget (Swift)
├── androidWidgets/         # Glance widget, notification actions
├── core/
│   ├── domain/             # pure Kotlin
│   ├── data/               # SQLDelight, DataStore, Ktor client
│   ├── designsystem/       # tokens, glass, orb, vessel, dock, resources (icons, illustrations)
│   ├── platform/           # haptics, chimes, notifications, calendar
│   └── health/             # HealthKit / Health Connect + NoOp
├── feature/
│   ├── flow-session/
│   ├── hydration/
│   ├── rituals/
│   ├── insights/
│   └── connector/
├── server/                 # Ktor push relay
└── konsist-tests/          # architecture rules
```
`flowpulse-cli` lives in its own repo (Node, published to npm).

---

## 13. Open questions (resolved)
1. ~~**Team size**~~ — answered: solo, part-time (~12 h/week). Used for §14.
2. ~~**Coffee/tea**~~ — answered: keeps current behavior (`+150 ml` daily goal offset, `countsAsWater = false`); sparkling and electrolyte count as water.
3. ~~**Relay hosting**~~ — answered: portable `server/Dockerfile` with ready-to-deploy configs for both Fly.io (`server/fly.toml`) and Cloud Run (`server/cloudrun.yaml`).
4. ~~**Minimum OS**~~ — iOS 17+ (needed for Live Activity buttons) and Android 8.0+ (API 26), blur from Android 12.

---

## 14. Next phases (7–11): ready for a small engineering beta

**Goal:** 20–50 engineers use FlowPulse every workday for 2 weeks and keep it on.
**Capacity:** solo, part-time (~12 h/week) → about **17 weeks** in total (UX refresh 4 + Phases 7–11 13).
**Focus:** a calm, simple look first, then reliability, fit each person's schedule, calmer nudges.
**Not now (after the beta):** Apple Watch / Wear OS, macOS menu-bar app (Tier 3), VS Code / JetBrains plugins.

### What blocks daily use today
- Nudges, the Lock Screen glance and session tracking run **every day**, weekends included.
- Goal, work hours, bedtime, strain intervals and vessel sizes are **fixed after onboarding** (no Settings for them; `vessel_preset` table unused).
- No **snooze** or **pause**: one bad day means turning nudges off completely.
- Laptop events only arrive while the app is open (**3 s polling, no APNs/FCM**); events older than 2 min expire.
- Known crashes and stuck UI (backlog P0, `docs/context/README.md` §7).

### Phase overview

| Phase | Weeks | Theme | Status / Done when |
|---|---|---|---|
| **6.5 Calm UX refresh** (first) | 4 | Matte sage and sand colors, liquid glass tab bar, simpler screens, calm light-Egyptian copy, new pulse ring icon | **Done** — all screens use matte tokens; `liquidGlass` only on `GlassDock`; `CopyRulesTest` passes; pulse ring icon shipped |
| **7. Stabilize** | 2 | Fix crashes and stuck UI | **Done** — P0/P1 list resolved; regression tests added; all suites green |
| **8. Fit my schedule** | 3 | Work days, editable settings, better logging | **Done** — Sun–Thu (AR) / Mon–Fri (EN) schedule, Settings → "My day", strain presets, DB-backed vessel sizes, full drink logging/editing |
| **9. Calmer nudges** | 2–3 | Snooze, pause, quiet hours, fewer nags | **Done** — snooze 15m, pause 1h/2h/today, days off, quiet hours, 2-ignored backoff (20m → 40m), 8/day cap, SQLDelight v2 `nudge_event`, iOS parity |
| **10. Reliable laptop link** | 3 | Real push, hosted relay, battery | **Done (codebase)** — FCM/APNs push token bridging, QR `&pub=` pin, `Bearer <cliSecret>` auth, body/memory caps, `Dockerfile` + Fly/Cloud Run configs, CLI hook chaining & uninstall, runtime Battery Saver / Low Power / a11y observers (external deploy + real-device battery telemetry remain ops tasks) |
| **11. Beta** | 3 | Signing, privacy, QA, feedback, CI | **Done (codebase)** — `keystore.properties` / CI signing, Auto Backup exclusions, Android 14+ Health Connect rationale, `PrivacyInfo.xcprivacy`, `docs/play-data-safety.md`, Settings → About (opt-in feedback + SIL OFL licenses), Arabic iOS `Info.plist`/Widget/Intent localization, CI with Android R8 release + iOS `xcodebuild` (TestFlight / Play Console upload remain store ops) |

Order: 6.5 → 7 → 8 → 9 → 10 → 11. Relay hosting (Phase 10) can be set up during Phase 8 because it is mostly waiting on accounts.

### Phase 6.5 — Calm UX refresh (4 weeks, do first)

**Why:** after trying the app, the look feels busy and the colors are not calm (bright aqua, moving light, glass on many surfaces), the icon is not memorable, and the Egyptian copy jokes too much. Goal: **matte, simple, quiet**.

**Decisions (agreed):** palette **Sage and sand**; **matte everywhere, liquid glass only on the bottom tab bar**; **light Egyptian Arabic, no jokes, no emoji**; icon = **pulse ring** (replaced the droplet after review).

#### A. Colors and surfaces
New tokens replace `CrystalDaylight` / `AbyssalGlass` in `Tokens.kt` (names can stay, values change):

| Token | Light | Dark | Use |
|---|---|---|---|
| `background` | `#F4F1EA` | `#1B1E1C` | Screen |
| `card` | `#FBFAF6` | `#232725` | All content cards (flat, 1 soft shadow or a hairline) |
| `hairline` | `#E3DED3` | `#2E3330` | Card borders, dividers, progress track |
| `textPrimary` | `#2A2E2B` | `#E6E8E3` | Body and numbers |
| `textSecondary` | `#5E645F` | `#A3AAA4` | Captions |
| `accent` | `#56735F` | `#93B3A1` | Primary button, selected tab, links |
| `onAccent` | `#FFFFFF` | `#1B1E1C` | Text on accent |
| `water` | `#668893` | `#8FAAB3` | Water fill, bars (never small text) |
| `due` | `#B0895A` (dot, bar) / `#7D5F38` (text) | `#C9A574` | "Due" — soft ochre, never red |

- Contrast checked: every text pair ≥ 4.5:1 (accent, water and due-text were deepened to pass). Prototype: `docs/prototype/calm.html`, icon drafts: `docs/icons/calm/`.
- **Remove:** `CausticBackdrop` moving light, lens refraction and blur on cards, orb shimmer, saturation boost. Background is one flat color.
- **Keep liquid glass only on `GlassDock`:** real refraction of the content behind it, bright rim light, soft inner glow, and a sliding glass bubble on the selected tab (see prototype). Snackbar becomes a flat card.
- One elevation level, one corner radius family (cards 20, buttons 14, pills full).
- Update AGENTS.md rule 7 and the Konsist glass rule: `liquidGlass` allowed only in `GlassDock`.

#### B. Simpler screens (fewer things per screen)

| Screen | Now | After |
|---|---|---|
| Flow | Big glossy orb, chip, 4 cards, banner, today card | Calm ring with readiness % and one status line; strain as a compact 4-row list; break card only when a break is open; one line for today |
| Water | Big glass with waves and bubbles, toggles, log | Big number + flat progress bar or still glass; 3 vessel buttons; "Today's log" collapsed by default; toggles move to Settings → "My day" (Phase 8) |
| Rituals | Illustration + 4 rows + dark player | Plain list rows with duration; player stays dark and quiet, slow fades only |
| Insights | Tiles + chart | 2 numbers + one bar chart in sage/water; no extra cards |
| Connect | Pairing + simulator buttons + "coming later" | One "Pair your laptop" action and status; simulator buttons only in the dev flavor |
| Settings | One long sheet | Grouped: My day, Notifications, Appearance, Language, About |
| Onboarding | Illustration, goal picker | Same steps, calmer illustration, more white space |

- Motion: 200 ms fades and gentle springs only; no constant animation when nothing changes (also helps battery, Phase 10).
- Illustrations: redraw in 2–3 matte tones from the new palette, same shapes.
- Keep both fonts (IBM Plex Sans Arabic, Space Grotesk); fewer weights on screen (regular + medium).

#### C. Calm copy (Arabic and English)
**Rules:** light Egyptian, friendly but respectful; short; no jokes, no slang like "يا باشا", no emoji; same meaning in both languages; tech words stay as engineers say them (كوميت، بيلد، ميتنج).

| Where | Now | After |
|---|---|---|
| Eyes nudge | عينيك قلبت شاشة يا باشا 👀 | ريّح عينيك — بُص على حاجة بعيدة 20 ثانية |
| Water nudge | الكوباية زعلانة منك 💧 | وقت كوباية مية — تفضل على هدفك النهارده |
| Wrists nudge | رسغك بيقولك كفاية 🙌 | ريّح رسغك — دقيقة حركات هادية |
| Neck nudge | رقبتك بقت علامة استفهام ❓ | فك رقبتك — 45 ثانية |
| Empty log | لسه ما شربتش ولا نقطة 🌵 | لسه ما سجّلتش مية النهارده |
| Goal done | خلّصت الهدف 🎉 | وصلت لهدف النهارده |
| Commit banner | لسه عامل كوميت، برافو. 👏 | خلّصت كوميت — وقت مناسب لاستراحة قصيرة |

- **Glossary** (one word per idea everywhere): break = **استراحة**, water = **مية**, goal = **الهدف**, focus = **تركيز**, glass = **كوباية**, bottle = **إزازة**.
- Scope: about 210 Arabic strings in 7 `values-ar/strings.xml` files, Android widget strings, and `iosApp/Glance/GlanceText.swift` (Live Activity, widget, nudges). English gets the same calm pass (no "!" and no emoji).
- A native speaker reads the full list once before merge (you).

#### D. New app icon — pulse ring
- The Focus screen's readiness ring in sage (`#93B3A1`) on a dark charcoal tile (`#2A2E2B`), with a small sand (`#F4F1EA`) pulse line inside. It links the icon to the app's main screen. Flat, no gradients or glass.
- Drafts: `docs/icons/calm/` (iOS default / dark / tinted, Android adaptive foreground / background / monochrome).
- Exports: iOS light / dark / tinted (+ Icon Composer layers for iOS 26), Android adaptive background / foreground / monochrome, notification icon, Play 512 px. Update `docs/icons/*.svg` and regenerate the app assets.
- Check at 29, 40, 60 pt and 48 dp, on light and dark wallpapers.

#### E. Steps and checks
1. **Week 1:** update `docs/prototype` with the new palette, layouts, copy samples and icon; you approve it.
2. **Week 2:** tokens, surfaces, dock, remove backdrop/orb effects; Flow and Water screens.
3. **Week 3:** Rituals, Insights, Connect, Settings, Onboarding; illustrations; icon exports. *Done:* flat Rituals list and ring player, flat Insights bars (today in sage), Connect without illustration, Settings grouped (Notifications, Water, Appearance, Language) on flat cards, matte Onboarding, matte illustration palette, pulse ring icon on iOS / Android / notification / Play 512, Konsist rule "liquidGlass only in Glass.kt and GlassDock.kt". *Left for Phase 7:* hide the Connect simulator buttons outside the dev flavor (needs a flavor flag in shared code); Icon Composer layers for iOS 26.
4. **Week 4:** copy rewrite (Arabic + English + Swift + Android widget), screenshot review in light/dark/Arabic/English, update `docs/design-guide.md` and AGENTS.md. *Done:* Arabic rewritten in all 7 app files, the Android widget file and `GlanceText.swift` (glossary applied, "بريك" → "استراحة", no emoji or jokes); English calm pass; inline iOS widget uses an SF Symbol instead of an emoji; `CopyRulesTest` (key parity, no emoji / slang / "!"); design guide rewritten for the calm look.

**Done when:** prototype approved; every screen uses only the new tokens; Konsist glass rule passes; string parity test passes and no string contains emoji; contrast test passes; icon readable at 29 pt.

### Phase 7 — Stabilize (2 weeks)
From the verified backlog (`docs/context/README.md` §7). P0 #1 (App Group) is already fixed in `65d51b2`.

| Item | Fix |
|---|---|
| iOS chime crash | Check `engine.startAndReturnError` before `player.play()` (ObjC exceptions skip `runCatching`). |
| Ritual player taps fall through | Consume input on the player backdrop, hide the dock, add `BackHandler`, keep the last `PlayerState` while fading out. |
| QR crash on long relay URLs | Guard input size before `QrEncoder.encode`; show an error state instead. |
| Language switch resets the app | Stop `key(languageTag)` from disposing `AppShell`; keep the Settings sheet and current tab. |
| iOS `+250 ml` background race | Await `LiveActivityController.sync` before `LogWaterIntent.perform()` returns. |
| Android permission dialog + rotation | `AndroidActivityLauncher` survives `MainActivity` recreation. |
| Session attribution | Credit focus time by previous state; keep the real `SignalTier`. |
| Nudge wind-down | Filter every `offersWater` kind (also `GazeAndSip`) in the evening wind-down. |
| Settings switches | Turning nudges / Lock Screen on checks and asks for notification permission. |
| Touch targets | ≥ 48 dp on onboarding steppers, Flow settings button, `GlassSegmented`. |

### Phase 8 — Fit my schedule (3 weeks)

**8.1 Work schedule**
- New `WorkSchedule` model in `:core:domain`: work days + start/end per day.
- Default: **Sun–Thu** when the app language is Arabic, **Mon–Fri** for English (editable; see open question below).
- `PlanNudgesUseCase`, `ObserveGlanceSnapshotUseCase`, `ObserveTodayHydrationUseCase` (pacing) and `TrackWorkSessionUseCase` read the schedule. Days off: no nudges, no Lock Screen glance, no pace warnings; water logging still works.
- Onboarding gets one extra step: "Which days do you work, and when?"

**8.2 Settings you can change later** (new "My day" section in the Settings sheet)
- Daily water goal, bedtime, evening wind-down.
- Strain intervals as presets: **Gentle** (eyes 30 / neck 60 / water 60 / wrists 75 min), **Default** (20 / 40 / 45 / 50), **Strict** (15 / 30 / 40 / 40). Stored in DataStore; `StrainSettings` is passed in instead of `StrainSettings()` defaults.
- Vessel sizes: edit the 3 buttons (reads and writes `vessel_preset`, so the database stays the source of truth).

**8.3 Better logging**
- Other drinks: sparkling and electrolyte count as water; tea joins coffee (goal offset). The model already has `BeverageType`; only the UI is missing.
- Edit or delete a log from "Today's log"; add a log at an earlier time ("forgot to log at 10:00").
- Long-press a vessel for a custom amount.

**Data changes:** DataStore keys for schedule, presets and bedtime; SQLDelight `2.sqm` only if `vessel_preset` gets new columns. `verifySqlDelightMigration` must pass.
**Tests:** planner and pacing tests for days off and per-day hours; Turbine tests for every new Settings intent; Konsist stays green; Arabic/English string parity.

### Phase 9 — Calmer nudges (2–3 weeks)

| Feature | Where | Rule |
|---|---|---|
| **Snooze 15 min** | Nudge action (Android + iOS), Flow banner | Moves only that nudge; still respects spacing and work hours. |
| **Pause** | Flow screen, Settings, nudge action | 1 h, 2 h, or rest of today. Lock Screen shows "Paused until 14:30". |
| **Days off** | Settings | Vacation / sick days: no nudges or glance until the chosen date. |
| **Quiet hours** | Settings | Optional window (e.g. lunch 13:00–14:00) treated like a meeting. |
| **Back off when ignored** | Planner | 2 ignored nudges in a row → spacing grows from 20 to 40 min until the next break. |
| **Daily cap** | Planner | At most 8 nudges per day. |
| **iOS parity** | `NudgeBridge` | Remove stale delivered nudges after 30 min; re-plan when the calendar changes. |

**Data:** new `nudge_event` table (`shown`, `opened`, `snoozed`, `ignored`, `at`, `kind`) via `2.sqm` / `3.sqm`, local only. It feeds the backoff rule and a beta metric ("nudges acted on").
**Tests:** pure planner tests for snooze, pause, quiet hours, backoff and cap; WorkManager / iOS schedulers stay thin.

### Phase 10 — Reliable laptop link (3 weeks)
- **Real push:** wire FCM (Android) and APNs (iOS) tokens to the relay, so commit / build / meeting events arrive while the app is closed. Keep polling as a fallback when the app is open.
- **Relay security** (backlog P1 #6): CLI checks the QR `&pub=` pin; `POST /v1/events` requires `Bearer <cliSecret>`; limit body size and memory; don't wipe the phone's keys on a temporary `404` after a server restart.
- **Hosting:** deploy `:server` (decision needed: Fly.io, Cloud Run or own server) with health checks and logs that hold no user data.
- **CLI:** publish `flowpulse-cli` to npm; `hooks uninstall` cleans `core.hooksPath`; chain to repo-local hooks.
- **Battery and GPU** (backlog P1 #9, #10): pause wave frames when nothing changes; throttle `WidgetCenter.reloadAllTimelines()` to real changes; observe Battery Saver / Low Power Mode and Reduce Motion while running.
- **Measure:** commit → closed phone < 2 s; < 2% battery per 8 h workday on one mid-range Android and one iPhone.

### Phase 11 — Beta (3 weeks)
- **Signing:** new release keystore (the old one was public in git history), loaded from `keystore.properties` / CI secrets, never committed. Apple team + provisioning for the App Group.
- **Privacy:** `PrivacyInfo.xcprivacy` (UserDefaults, file timestamps), Play data-safety form. Keep "Data Not Collected"; crash reporting opt-in only.
- **Feedback in the app:** "Send feedback" in Settings opens an email with app version, OS and optional anonymous counts (nudges shown / acted on). No personal data.
- **Polish:** Arabic for iOS `Info.plist`, widget gallery and `LogWaterIntent`; in-app font license (SIL OFL) screen; Android Health Connect rationale (backlog P1 #12).
- **QA checklist on real devices:** locked-device `+250 ml`, airplane mode → no duplicate Health records, language switch, day off, pause, snooze, calendar meeting deferral.
- **CI:** iOS `xcodebuild` job, Detekt/ktlint, Kover (≥ 90% domain), Roborazzi screenshots (light, dark, Arabic RTL, 2.0× font).
- **Launch:** TestFlight + Play internal track, 20–50 engineers, 2 weeks.

**Beta success signals** (collected only through voluntary feedback): still using it after 7 days, ≥ 40% of nudges acted on, crash-free sessions ≥ 99.5%, and no tester turning nudges off completely.

### Open questions for Phases 7–11 (resolved)
1. ~~**Default work week**~~ — Sun–Thu for Arabic and Mon–Fri for English, pre-selected and editable in Onboarding & Settings → "My day".
2. ~~**Relay hosting**~~ — Portable `server/Dockerfile` plus ready-to-deploy `server/fly.toml` (Fly.io) and `server/cloudrun.yaml` (Cloud Run).
3. ~~**Feedback channel**~~ — Email (`mailto:feedback@flowpulse.app`) in Settings → "About" with opt-in anonymous 7-day nudge counts.
4. ~~**Coffee/tea**~~ — Keeps current behavior (`+150 ml` daily goal offset, does not count as water).

