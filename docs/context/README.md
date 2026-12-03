# FlowPulse — Full App Architecture & End-to-End Context

> Companion per-feature specs: [flow-session](features/flow-session.md) · [hydration](features/hydration.md) · [rituals](features/rituals.md) · [insights](features/insights.md) · [connector](features/connector.md)

**Stack:** Kotlin `2.4.21` (K2) · Compose Multiplatform `1.12.2` (Material3 `1.9.0`) · AGP `9.5.0` · Koin `4.2.2` · SQLDelight `2.4.1` · DataStore `1.3.0` · Ktor `3.6.2` · Glance `1.2.0` · WorkManager `2.12.0` · Health Connect `1.1.0` · Konsist `0.18.1` · Node `>=20` (`cli/`).  
**Targets:** Android (`minSdk 26`, `compileSdk/targetSdk 37`, JVM 17), iOS (`17.0+`, `iosArm64` / `iosSimulatorArm64`), JVM (`17` KMP / `21` server & tests).

---

## 1. Module Dependency Graph

```mermaid
flowchart TD
    subgraph Native["Platform Hosts and Extensions"]
        AND[":androidApp (MainActivity, prod/dev)"]
        AWID[":androidWidgets (Glance, Notification, WorkManager)"]
        IOS["iosApp (SwiftUI, GlanceBridge, NudgeBridge)"]
        IOSW["FlowPulseWidgets (WaterWidget, FlowLiveActivity)"]
    end

    SHARED[":shared (AppShell, NavHost, Koin Root, DeepLinks, Shared.framework)"]

    subgraph Features["MVI Feature Modules (flowpulse.kmp.feature)"]
        F1[":feature:flow-session"]
        F2[":feature:hydration"]
        F3[":feature:rituals"]
        F4[":feature:insights"]
        F5[":feature:connector"]
    end

    DS[":core:designsystem (Liquid Glass AGSL/SkSL, Fonts, Orb, Vessel, Dock)"]

    subgraph Infra["Infrastructure and Testing"]
        DATA[":core:data (SQLDelight, DataStore, RelayCrypto, GitRelayConnector)"]
        PLAT[":core:platform (Haptics, ChimeSynth, Calendar)"]
        HLTH[":core:health (HealthConnect, HealthKit, Gated Decorator)"]
        TEST[":core:testing (Shared Fakes)"]
    end

    DOM[":core:domain (Pure Models, 22 Ports, Strain Strategies, 29 Use Cases)"]

    subgraph OffDevice["Workstation and Relay"]
        CLI["cli/ (Node flowpulse-cli)"]
        SRV[":server (Ktor CIO Push Relay)"]
    end

    AND --> SHARED
    AND --> AWID
    AND --> DOM
    AWID --> DOM
    IOS --> SHARED
    IOS -. "App Group JSON + LiveActivityIntent" .-> IOSW
    SHARED --> F1
    SHARED --> F2
    SHARED --> F3
    SHARED --> F4
    SHARED --> F5
    SHARED --> DATA
    SHARED --> PLAT
    SHARED --> HLTH
    SHARED --> DS
    SHARED --> DOM
    F1 --> DS
    F1 --> DOM
    F2 --> DS
    F2 --> DOM
    F3 --> DS
    F3 --> DOM
    F4 --> DS
    F4 --> DOM
    F5 --> DS
    F5 --> DOM
    DATA --> DOM
    PLAT --> DOM
    HLTH --> DOM
    TEST --> DOM
    CLI -. "X25519 + ChaCha20-Poly1305" .-> SRV
    SRV -. "Poll / Push" .-> DATA
```

### Convention Plugins (`build-logic/convention`)
- `flowpulse.kmp.library` (`KmpLibraryConventionPlugin.kt`): Applies `kotlin.multiplatform` + `com.android.kotlin.multiplatform.library`, auto-derives Android `namespace`, targets `jvm()`, `iosArm64()`, `iosSimulatorArm64()`, sets `compileSdk = 37`, `minSdk = 26`, JVM `17`, `-Xexpect-actual-classes`, and wires `coroutines-core` + `kotlin-test`/`coroutines-test`/`kotest`/`turbine`.
- `flowpulse.kmp.compose` (`KmpComposeConventionPlugin.kt`): Adds Compose Multiplatform, per-module `Res` namespaces (`androidResources.enable = true`), and `-PcomposeReports=true` compiler reports.
- `flowpulse.kmp.feature` (`KmpFeatureConventionPlugin.kt`): Wires `:core:domain`, `:core:designsystem`, Koin ViewModel, Lifecycle, Immutable Collections, and Datetime — never `:core:data`.

### Flavors & Quality Tests (`:konsist-tests`)
- **Android (`androidApp/build.gradle.kts`):** `prod` (`app.flowpulse`, `"FlowPulse"`, R8 minify + resource shrink on `prodRelease` using `androidApp/proguard-rules.pro`) and `dev` (`app.flowpulse.dev`, `"FlowPulse Dev"`, R8 disabled on `devRelease`).
- **iOS (`iosApp/iosApp.xcodeproj`):** `Debug`/`Release` (`iosApp` scheme, `app.flowpulse`, `app.flowpulse.widgets`, `group.app.flowpulse`) and `Debug-Dev`/`Release-Dev` (`iosApp-Dev` scheme, `app.flowpulse.dev`, `app.flowpulse.dev.widgets`, `group.app.flowpulse.dev`, `KOTLIN_FRAMEWORK_BUILD_TYPE = debug|release`). Both targets read `$(APP_GROUP_IDENTIFIER)` into entitlements and `Info.plist` (`FlowPulseAppGroup`).
- **19 Automated Guardrail Tests (`konsist-tests/`):**
  - `ArchitectureTest` (6): domain purity, feature isolation, single-`invoke` `*UseCase`, `@Immutable` `*UiState` without mutable/standard collections, `*Store : ViewModel`, interface-only `.port` package.
  - `FlavorConfigTest` (9): Android & iOS flavor IDs, names, R8 rules, `APP_GROUP_IDENTIFIER` single source, `iosApp-Dev.xcscheme`.
  - `FontFilesTest` (4): 8 `.ttf` fonts exist in both Compose Resources and `FlowPulseWidgets/Fonts/`, byte-for-byte identical, registered in `FlowPulseWidgets/Info.plist`, with SIL OFL license files in `docs/licenses/`.

---

## 2. Core Domain (`:core:domain`)

### Key Models & Invariants
- **Strain & Debt (`Debt.kt`, `Strain.kt`, `StrainDimensionStrategy.kt`):** `Debt` (`@JvmInline value class`) clamps `[0f, 1.5f]`; `SOON = 0.75f`, `COMBO_THRESHOLD = 0.85f`, `DUE = 1.0f`, `MAX = 1.5f`. `StrainKind` = `Eyes (20m)`, `Neck (40m)`, `Water (45m)`, `Wrists (50m)`.
  - Formula: `debt(t) = clamp(max(0, t - max(lastRelief ?: sessionStart, sessionStart)) / interval, 0.0, 1.5)`.
  - Readiness: `1 - mean(min(debt_i, 1.0))`.
- **Hydration (`Milliliters.kt`, `Hydration.kt`):** `Milliliters` (`>= 0`, saturating subtraction); `BeverageType` (`Water`, `Sparkling`, `Electrolyte`, `CoffeeTea`, where `countsAsWater = beverage != CoffeeTea`); `LogSource` (`WaterTab`, `LockScreen`, `Widget`, `ComboRitual`, `HealthSync`); `HydrationPrefs` (`dailyGoal = 2000 ml`, `bundleWithEyeBreaks = true`, `eveningWindDown = true`, `workStart = 09:00`, `workEnd = 18:00`, `bedtime = 23:00`).
- **Flow & Calendar (`Flow.kt`):** `Boundary` (`Commit`, `BuildWait`, `MeetingEnd`, `IdlePause`); `SignalTier` (`Calendar`, `GitRelay`, `Lan`, `Manual`); `WorkstationSignal` (`FocusStarted`, `BoundaryOpened`, `MeetingStarted`, `MeetingEnded`, `BreakTaken`); `FlowState` (`Focus`, `BoundaryOpen(boundary, since)`, `Meeting`); `CalendarMeeting(id, start, end)` (`[start, end)` half-open); `WeeklyFocusStats` (`boundaryBreakPercent = round(boundaryRituals * 100 / rituals)` or `null`).
- **Rituals & Nudges (`Ritual.kt`, `Nudge.kt`):** `RitualKind` = `GazeAndSip (25s, Eyes+Water, 250 ml)`, `Gaze202020 (20s, Eyes)`, `CarpalGlide (60s, Wrists)`, `TechNeckOpener (45s, Neck)`. `NudgeKind` = `Eyes`, `Water`, `Wrists`, `Neck`, `GazeAndSip` (`Water` and `GazeAndSip` set `offersWater = true`).
- **Glance & Appearance (`Glance.kt`, `Appearance.kt`, `Connector.kt`):** `GlanceSnapshot` (primitive projection for Swift/Glance with 5%-quantized `strainPercent`); `AppearancePrefs` (`themeMode = System`, `language = Arabic`, `onboardingDone = false`, `lockScreenGlance = true`, `breakNudges = true`, `calendarShield = false`, `healthSync = false`); `ConnectorStatus` (`Disconnected`, `WaitingForLaptop`, `Paired`, `Error`).

### Use Cases & Exact Business Rules (29 `*UseCase` classes)
- **Hydration Pacing (`HydrationUseCases.kt`):** Expected intake scales linearly across `[workStart, workEnd]` with `PACE_GRACE_ML = 150`. `LogCoffeeUseCase` records `60 ml` (`CoffeeTea`, `63 mg` caffeine) + `150 ml` `goalOffset` and never writes to Health water. `UndoWaterLogUseCase` soft-deletes in SQLDelight and deletes from Health by `LogId`.
- **Flow & Boundary Evaluation (`FlowUseCases.kt`, `CalendarSignalSource.kt`):** `ObserveFlowStateUseCase` merges `InAppSignalSource`, `GitRelayConnector`, and `CalendarSignalSource` via `scan(FlowState.Focus, ::reduceFlow)` in `AppScope`. `BoundaryOpened` during `Meeting` is suppressed; `MeetingEnded` opens `Boundary.MeetingEnd`. `EvaluateBoundaryUseCase` returns `None` during `Focus`/`Meeting`; when `BoundaryOpen`, returns `GazeAndSipCombo` if `bundleWithEyeBreaks && !windingDown && eyes >= 0.85 && water >= 0.85` (2h wind-down `[bedtime - 120m, bedtime)`), else highest `isDue` (`>= 1.0`) strain excluding `Water` during wind-down.
- **Closed-App Nudge Planner (`NudgeUseCases.kt`):** `PlanNudgesUseCase` uses `OVERDUE_LEAD = 5m`, `COMBO_WINDOW = 10m` (merges Eyes + Water into `GazeAndSip`), `MIN_SPACING = 20m`, priority `[GazeAndSip, Eyes, Water, Neck, Wrists]`, defers candidates past busy calendar meetings (`deferPastMeetings`), drops at/after `workEnd`, and filters `Water` in wind-down. Driven reactively by `SyncNudgesUseCase` (never a ticker).
- **Glance & Session Tracking (`GlanceUseCases.kt`, `SessionUseCases.kt`):** `ObserveGlanceSnapshotUseCase` sets `showOnLockScreen = lockScreenGlance && onboardingDone && inWorkHours`. `TrackWorkSessionUseCase` ticks every `60s` during work hours, ensuring `"session-$day"` and accumulating `flow_protected_sec` (`0..120s`/tick) and `boundaries_hit`.
- **Permissions (`PermissionUseCases.kt`):** `SetCalendarShieldUseCase` and `SetHealthSyncUseCase` request OS permissions contextually on toggle and persist the actual grant result.
- **Midnight Rollover (`TodayFlow.kt`):** `TimeSource.observeToday()` sleeps `min(untilMidnight, 1.hours)` and drives `flatMapLatest` across all 6 day/week observers.

### 22 ISP Ports (`core/domain/.../port/`)
- **Data:** `HydrationReader`/`Writer`, `HydrationPrefsReader`/`Writer`, `AppearanceReader`/`Writer`, `RitualWriter`, `ReliefHistoryReader`, `WorkSessionReader`/`Writer`, `ConnectorGateway`, `FlowSignalSource`, `SignalSink`, `TimeSource`, `IdGenerator`.
- **Platform/Native:** `HapticsPort`, `ChimePort`, `CalendarEventsPort`, `HealthSyncGateway` (wrapped by `PreferenceGatedHealthSyncGateway`), `HealthPermissionPort`, `GlanceSurface` (multi-bound), `NudgeScheduler` (optional).

---

## 3. Persistence (`:core:data`)

- **SQLDelight (`flowpulse.db`, schema v1 baseline `core/data/src/commonMain/sqldelight/databases/1.db`):**
  - `hydration_log` (`HydrationLog.sq`): `INSERT OR IGNORE`, soft delete (`deleted = 1`), write-time `local_day` (`YYYY-MM-DD`), indexed by `(local_day, deleted)` and partial unique `external_id`.
  - `ritual_completion` (`RitualCompletion.sq`): `ritual_kind`, nullable `trigger_boundary`, `peak_debt_ratio`, `duration_sec`, `local_day`.
  - `work_session` (`WorkSession.sq`): PK `"session-$day"`, `started_at_ms`, `active_tier`, `flow_protected_sec`, `boundaries_hit`.
  - `vessel_preset` (`VesselPreset.sq`): seeded `sip (100)`, `glass (250)`, `bottle (500)` (currently unused in Kotlin).
- **DataStore (`flowpulse.preferences_pb`, `DataStorePrefs.kt`):** 15 keys (`hydration.*`, `appearance.*`, `app.*`). Stored in `filesDir` (Android), `NSDocumentDirectory` (iOS), and `java.io.tmpdir` (JVM).

---

## 4. E2E Encrypted Push Relay & CLI (`:core:data`, `:server`, `cli/`)

- **Crypto (`RelayCrypto.kt` & `cli/lib/crypto.mjs`):** Pure-Kotlin RFC 7748 X25519 + RFC 5869 HKDF-SHA256 (`salt = SHA-256(phonePub || cliPub)`, `info = "flowpulse-e2e-v1"`) + RFC 8439 ChaCha20-Poly1305 (`AAD = UTF8(deviceToken)`). Byte-for-byte parity verified in `CliInteropTest.kt`.
- **Pairing & Delivery:**
  1. Phone (`GitRelayConnector`) generates X25519 keypair + `deviceSecret`, calls `POST /v1/pairings` -> receives 8-char `code` (10m TTL) + `deviceToken`, displays QR `flowpulse://pair?relay=...&code=...&pub=...`, polls `GET /v1/pairings/{code}` every `2s` (`Bearer deviceSecret`).
  2. CLI (`cli/lib/client.mjs`) calls `POST /v1/pairings/{code}/complete` with `cliPublicKey` + `SHA256(cliSecret)`, derives `symKey`, writes `~/.config/flowpulse/config.json` (`0o600`).
  3. Phone derives `symKey`, stores credentials in `SecretVault` (`AndroidKeystoreVault` AES-256-GCM / `IosKeychainVault` `AfterFirstUnlockThisDeviceOnly`), polls `GET /v1/events?deviceToken=...&after=seq` every `3s`.
  4. CLI (`flowpulse send|wait|hooks`) encrypts `{"id","type","atEpochMs"}` and `POST /v1/events`; server enforces `20 req / 60s`, `2m` TTL, `32` queue cap, `256` dedup cache, optional APNs/FCM forwarding; phone decrypts, verifies inner `id == outer id` and age `<= 2m`, deduplicates, and emits `WorkstationSignal` (`commit`, `build`, `idle`, `meeting_start`, `meeting_end`, `focus`, `unpair`).
- **Git Hooks (`cli/lib/hooks.mjs`):** `flowpulse hooks install [--global|--local] [--pre-push]` writes fenced `# >>> flowpulse-cli >>>` blocks spawning a background subshell (`< 50 ms`).

---

## 5. Liquid Glass Design System, Typography & App Shell (`:core:designsystem`, `:shared`)

- **Palettes (`Tokens.kt`, `Theme.kt`):** `CrystalDaylight` (light), `AbyssalGlass` (dark), `EyesFree` (`#010B11`, forces `reduceTransparency = true`).
- **4-Tier Liquid Glass (`Glass.kt`, `LensEffect*.kt`, `LiquidBackdrop.kt`):**
  1. `Lens` (Android 13+ AGSL / iOS SkSL): Gaussian blur chained with SDF `roundRect` rim refraction + Rec.709 saturation shader (`LENS_SHADER_SOURCE`).
  2. `Blur` (Android 12): `BlurEffect` + `ColorMatrix` saturation.
  3. `Flat` (no `LocalLiquidBackdrop`, `sampleBackdrop = false`, API < 31, JVM): translucent vertical veil + 4-stroke specular rim.
  4. `Solid` (Reduce Transparency): opaque `glassSolid` + rim.
  - Content cards use calm `SurfaceCard` / `Modifier.surface()` (nulling `LocalLiquidBackdrop`); only `GlassDock` and `GlassSnackbar` sample `screenBackdrop`.
- **Custom Fonts (`Fonts.kt`, `Theme.kt`):** `IBM Plex Sans Arabic` (Arabic `ar*`) and `Space Grotesk` (English) in weights `300/400/500/600`, applied across all 15 Material3 styles + `LocalTextStyle`. Digits remain Western `0–9` with `.tabular`.
- **App Shell (`App.kt`, `AppStore.kt`, `AppModules.kt`, `DeepLinks.kt`, `Onboarding.kt`):**
  - Root gate: `loaded == null` -> `CausticBackdrop()`; `!onboardingDone` -> `OnboardingScreen`; else `AppShell` (`NavHost` with `FlowDest`, `WaterDest`, `RitualsDest`, `InsightsDest`, `ConnectDest`, 5-tab `GlassDock`, `GlassSnackbar`, `SettingsSheet`).
  - Deep links: `flowpulse://water` and `flowpulse://ritual/<RitualKind>`.
  - `startAppSync()` runs 3 `AppScope` collectors: `SyncGlanceSurfacesUseCase`, `TrackWorkSessionUseCase`, `SyncNudgesUseCase`.
  - iOS bridge (`MainViewController.kt`): `FlowPulseIos.start(...)`, `logWaterFromLockScreen(ml)`, `handleDeepLink(url)`, `handleRelayPush(...)`, `MainViewController()`.

---

## 6. Native Surfaces & Cross-Platform Parity

| Capability | Android (`:androidApp`, `:androidWidgets`) | iOS (`iosApp`, `FlowPulseWidgets`, `Glance`) | Key Parity Gaps |
|---|---|---|---|
| **Home Widget** | `FlowPulseWidget` (2×2 Glance, 30m + reactive `updateAll`) | `WaterWidget` `.systemSmall` (WidgetKit, App Group JSON) | iOS shows `%.1f` (`X.X L`), lacks `.widgetURL` on `.systemSmall`; Android uses system font & system RTL. |
| **Lock Screen** | Silent `IMPORTANCE_LOW` ongoing notification (`id=4201`, `timeoutAfter = workEnd`, `+250 ml` without unlock) | `FlowLiveActivity` + Dynamic Island (`pushType: nil`) + Lock Screen accessory widgets | iOS shows `StrainBar` + Dynamic Island, caps at ~8h, freezes when suspended; Android omits `strainPercent`. |
| **Break Nudges** | `WorkManager` `NudgeWorker` (re-checks strain & calendar at fire time, 30m auto-timeout) | `UNUserNotificationCenter` `UNTimeIntervalNotificationTrigger` (silenced in foreground) | iOS lacks fire-time calendar/strain re-check and auto-expiry of delivered banners. |
| **Health & Calendar** | Health Connect `HydrationRecord` + `CalendarContract.Instances` via `AndroidActivityLauncher` | HealthKit `DietaryWater` + EventKit `EKEventStore` | Android 14+ needs dedicated rationale handling & `START_VIEW_PERMISSION_USAGE` alias. |
| **Haptics & Chimes** | `VibratorManager` + `AudioTrack` (`MODE_STATIC`, `RINGER_MODE_NORMAL`) | `UIImpactFeedbackGenerator` + `AVAudioEngine` (`Ambient`) | iOS `AVAudioEngine` needs start-failure guard before `player.play()`. |
| **Relay Push** | 3s OkHttp polling only (no FCM) | 3s Darwin polling only (`handleRelayPush` unwired, no APNs) | Backgrounded events >2m old expire on both platforms. |

---

## 7. Prioritized Known Backlog (Verified)

Scheduled in `docs/implementation_plan.md` §14 (Phases 7–11).

### P0 — Critical
1. ~~**iOS `project.pbxproj` working-tree drift:**~~ *Fixed in `65d51b2` (iOS dev configurations were removed on purpose; `APP_GROUP_IDENTIFIER` restored).* Ensure `Debug-Dev`/`Release-Dev` and `APP_GROUP_IDENTIFIER` match `HEAD` (`8cb44cb`) so `FlavorConfigTest` passes and App Group sharing works.
2. **`IosChime` crash risk (`core/platform/.../PlatformModule.ios.kt#L79-L91`):** Check `engine.startAndReturnError(null)` return value before `player.play()` (ObjC `NSException` bypasses Kotlin `runCatching`).
3. **`RitualsScreen` `Player` overlay pass-through (`feature/rituals/.../RitualsScreen.kt#L99-L114`):** Consume pointer input on the `Player` backdrop, hide/block `GlassDock`, add `BackHandler`, and keep last non-null `PlayerState` during `fadeOut()`.
4. **`QrEncoder.encode` overflow crash (`feature/connector/.../QrEncoder.kt#L54-L65`):** Guard `utf8.size <= 271` to avoid `IllegalArgumentException` in composition on long custom relay URLs.
5. **Language switch resets `AppShell` (`core/designsystem/.../AppLocale.kt#L33`):** `key(languageTag)` disposes `AppShell`, slamming `SettingsSheet` shut and resetting `NavController` to `FlowDest`.

### P1 — High
6. **Relay push & security (`server/.../Main.kt`, `GitRelayConnector.kt`, `cli/lib/client.mjs`):** Wire APNs/FCM tokens; verify QR `&pub=` pin in CLI; enforce `Bearer <cliSecret>` on `POST /v1/events`; bound server memory/body size; avoid wiping `SecretVault` on transient `404` after server restart.
7. **iOS background `+250 ml` race (`iosApp/iosApp/GlanceBridge.swift#L23-L27`):** Await `LiveActivityController.shared.sync` before `LogWaterIntent.perform()` returns.
8. **Android `AndroidActivityLauncher` rotation hang (`core/platform/.../AndroidActivityLauncher.kt#L31-L49`):** Survive `MainActivity` recreation during Calendar/Health permission dialogs.
9. **GPU & WidgetKit budget (`App.kt#L169`, `LiquidOrb.kt`, `GlassVessel.kt`, `GlanceBridge.swift#L24`):** 60–120 fps wave frames re-record `screenBackdrop` and re-run `GlassDock` shader (plus per-frame `Path`/`Brush` allocs); 60s `strainPercent` ticks call `WidgetCenter.shared.reloadAllTimelines()` every minute.
10. **Runtime OS power/a11y observers (`PlatformGlass.android.kt`, `PlatformGlass.ios.kt`):** Observe Battery Saver / Low Power Mode and Reduce Motion/Transparency dynamically rather than one-time `remember`.
11. **`TrackWorkSessionUseCase` attribution (`SessionUseCases.kt#L56-L85`):** Credit `[prev, now]` using `prevState is FlowState.Focus` and preserve active `SignalTier` instead of hardcoding `Manual`.
12. **Android 14+ Health Connect rationale (`AndroidManifest.xml#L39-L46`, `MainActivity.kt#L41-L43`):** Handle rationale intents and protect `VIEW_PERMISSION_USAGE` with `START_VIEW_PERMISSION_USAGE`.

### P2–P3 — Medium & Polish
- Feature-specific UX/a11y/edge-case items are documented in each feature's dedicated file under `docs/context/features/`.
- CLI `hooks.mjs`: chain to repo-local `.git/hooks/*` when setting global `core.hooksPath` and clean up `core.hooksPath` on `uninstall`.
- `NudgeUseCases.kt#L85`: filter `c.kind.offersWater` (not just `Water`) when deferral pushes `GazeAndSip` into evening wind-down.
- Settings notification switches (`AppStore.kt#L65-L66`): check/prompt OS notification permission when toggled ON; exclude `permissions` prefs from Android Auto Backup.
- Touch targets (`48.dp` min on `Onboarding.StepButton`, Flow settings button, `GlassSegmented`), Reduce Motion spring guards, `CausticBackdrop` resume drift jump, Arabic localization of iOS `Info.plist`/Widget Gallery/`LogWaterIntent`, in-app SIL OFL license notice, and `DataStorePrefs` / `TrackWorkSessionUseCase` / iOS `xcodebuild` CI coverage.
