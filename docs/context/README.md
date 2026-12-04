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
- **Android (`androidApp/build.gradle.kts`):** `prod` (`app.flowpulse`, `"FlowPulse"`, R8 minify + resource shrink on `prodRelease` using `androidApp/proguard-rules.pro`, optional release signing from `keystore.properties` or `FLOWPULSE_KEYSTORE_*` env vars) and `dev` (`app.flowpulse.dev`, `"FlowPulse Dev"`, R8 disabled on `devRelease`; enables Connect workstation simulator).
- **iOS (`iosApp/iosApp.xcodeproj`):** `Debug` and `Release` (`iosApp` scheme, `app.flowpulse`, `app.flowpulse.widgets`, `group.app.flowpulse`). Both targets read `$(APP_GROUP_IDENTIFIER)` into entitlements and `Info.plist` (`FlowPulseAppGroup`), ship `PrivacyInfo.xcprivacy`, and localize EN/AR (`en.lproj`/`ar.lproj`).
- **Automated Guardrail Tests (`konsist-tests/`):**
  - `ArchitectureTest`: domain purity, feature isolation, single-`invoke` `*UseCase`, `@Immutable` `*UiState` without mutable/standard collections, `*Store : ViewModel`, interface-only `.port` package, and `liquidGlass` restricted to `Glass.kt` / `GlassDock.kt`.
  - `FlavorConfigTest`: Android & iOS flavor IDs, names, R8 rules, `APP_GROUP_IDENTIFIER` single source, single iOS flavor (`Debug`/`Release`).
  - `FontFilesTest`: 8 `.ttf` fonts exist in both Compose Resources and `FlowPulseWidgets/Fonts/`, byte-for-byte identical, registered in `FlowPulseWidgets/Info.plist`, with SIL OFL license files in `docs/licenses/`.
  - `CopyRulesTest`: 100% EN/AR key parity across all `strings.xml` pairs, plus zero emoji, banned slang, or `!` in XML, `GlanceText.swift`, and iOS `.strings` files.
  - `BetaReadinessTest`: `PrivacyInfo.xcprivacy` manifests, Android Auto Backup exclusions (`flowpulse.vault.xml`, `permissions.xml`), and Android 14+ Health Connect `START_VIEW_PERMISSION_USAGE` `<activity-alias>`.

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

- **SQLDelight (`flowpulse.db`, schema v2 `core/data/src/commonMain/sqldelight/databases/2.db` migrated from `1.db` via `1.sqm`):**
  - `hydration_log` (`HydrationLog.sq`): `INSERT OR IGNORE`, `updateLog`, soft delete (`deleted = 1`), write-time `local_day` (`YYYY-MM-DD`), indexed by `(local_day, deleted)` and partial unique `external_id`.
  - `ritual_completion` (`RitualCompletion.sq`): `ritual_kind`, nullable `trigger_boundary`, `peak_debt_ratio`, `duration_sec`, `local_day`.
  - `work_session` (`WorkSession.sq`): PK `"session-$day"`, `started_at_ms`, `active_tier`, `flow_protected_sec`, `boundaries_hit`.
  - `vessel_preset` (`VesselPreset.sq`): seeded `sip (100)`, `glass (250)`, `bottle (500)`, read/updated via `SqlDelightVesselPresetRepository` (editable in Settings → "My day").
  - `nudge_event` (`NudgeEvent.sq`, added in `1.sqm`): local-only `Shown` / `Opened` / `Snoozed` / `Ignored` log feeding planner backoff (20m → 40m), 8/day cap, per-kind 15m snooze, and opt-in beta feedback counts.
- **DataStore (`flowpulse.preferences_pb`, `DataStorePrefs.kt`):** Keys for hydration goal, work schedule (`workDays`, `dayHoursOverrides`, `workStart`, `workEnd`, `bedtime`, `strainPreset`, `quietWindow`, `pausedUntilEpochMs`, `dayOffUntil`), appearance, language, and notification toggles. Stored in `filesDir` (Android), `NSDocumentDirectory` (iOS), and `java.io.tmpdir` (JVM).

---

## 4. E2E Encrypted Push Relay & CLI (`:core:data`, `:server`, `cli/`)

- **Crypto (`RelayCrypto.kt` & `cli/lib/crypto.mjs`):** Pure-Kotlin RFC 7748 X25519 + RFC 5869 HKDF-SHA256 (`salt = SHA-256(phonePub || cliPub)`, `info = "flowpulse-e2e-v1"`) + RFC 8439 ChaCha20-Poly1305 (`AAD = UTF8(deviceToken)`). Byte-for-byte parity verified in `CliInteropTest.kt`.
- **Pairing, Push & Hardening:**
  1. Phone (`GitRelayConnector`) generates X25519 keypair + `deviceSecret`, calls `POST /v1/pairings` (attaching stored FCM/APNs push token if available) -> receives 8-char `code` (10m TTL) + `deviceToken`, displays QR `flowpulse://pair?relay=...&code=...&pub=...`, polls `GET /v1/pairings/{code}` every `2s` (`Bearer deviceSecret`).
  2. CLI (`cli/lib/client.mjs`) validates the QR `&pub=` pin with `crypto.timingSafeEqual`, calls `POST /v1/pairings/{code}/complete` with `cliPublicKey` + `SHA256(cliSecret)`, derives `symKey`, writes `~/.config/flowpulse/config.json` (`0o600`).
  3. Phone derives `symKey`, stores credentials in `SecretVault` (`AndroidKeystoreVault` AES-256-GCM / `IosKeychainVault` `AfterFirstUnlockThisDeviceOnly`, excluded from Android Auto Backup), refreshes push tokens via `PUT /v1/devices/{deviceToken}/push-token`, and keeps polling with exponential backoff (never wiping keys on transient `404` after relay restart).
  4. CLI (`flowpulse send|wait|hooks`) encrypts `{"id","type","atEpochMs"}` and sends `POST /v1/events` with `Authorization: Bearer <cliSecret>`; server enforces auth (`401`), `16 KB` body limit (`413`), bounded pairing (`4,096`) and device (`10,000`, 30-day LRU eviction) tables, `20 req / 60s` rate limit, `2m` TTL, `32` queue cap, `256` dedup cache, and APNs/FCM forwarding (`FlowPulsePushBridge` on Android, `FlowPulseAppDelegate` on iOS). Hosting configs live in `server/Dockerfile`, `server/fly.toml`, and `server/cloudrun.yaml`.
- **Git Hooks (`cli/lib/hooks.mjs`):** `flowpulse hooks install [--global|--local] [--pre-push]` writes fenced `# >>> flowpulse-cli >>>` blocks spawning a background subshell (`< 50 ms`), chains global hooks to repo-local `.git/hooks/<hookName>`, and cleans up `core.hooksPath` on `hooks uninstall --global`.

---

## 5. Calm Matte Design System, Liquid Glass Dock & App Shell (`:core:designsystem`, `:shared`)

- **Palettes (`Tokens.kt`, `Theme.kt`):** Sage and sand matte tokens (`CrystalDaylight` light, `AbyssalGlass` dark, `EyesFree` `#010B11` dark ritual player).
- **Surface Hierarchy (`Glass.kt`, `LensEffect*.kt`, `LiquidBackdrop.kt`):**
  - All content cards, rows, snackbars, dialogs, and controls use flat matte `SurfaceCard` / `Modifier.surface()`.
  - `liquidGlass` refraction (`Lens` AGSL/SkSL → `Blur` → `Flat` → `Solid`) is reserved exclusively for `GlassDock` (enforced by `ArchitectureTest`).
  - Runtime power/accessibility observers (`PlatformGlass.android.kt`, `PlatformGlass.ios.kt`) dynamically react to Battery Saver / Low Power Mode, `ANIMATOR_DURATION_SCALE`, Reduce Motion, and Reduce Transparency.
- **Custom Fonts (`Fonts.kt`, `Theme.kt`):** `IBM Plex Sans Arabic` (Arabic `ar*`, primary) and `Space Grotesk` (English) in weights `300/400/500/600`, applied across all 15 Material3 styles + `LocalTextStyle`. Digits remain Western `0–9` with `.tabular`. SIL OFL 1.1 notices & full text are viewable in Settings → **About** → **Font licenses**.
- **App Shell (`App.kt`, `AppStore.kt`, `AppModules.kt`, `DeepLinks.kt`, `Onboarding.kt`):**
  - Root gate: `loaded == null` -> `CausticBackdrop()`; `!onboardingDone` -> 2-step `OnboardingScreen` (water goal + work schedule defaulting Sun–Thu for Arabic / Mon–Fri for English); else `AppShell` (`NavHost`, 5-tab `GlassDock` auto-hidden during active ritual player, `GlassSnackbar`, `SettingsSheet` grouped into *My day*, *Notifications*, *Water*, *Appearance*, *Language*, *About*).
  - Deep links: `flowpulse://water`, `flowpulse://ritual/<RitualKind>`, and `flowpulse://health-rationale` (triggered by Android Health Connect rationale intents).
  - `startAppSync()` runs 3 `AppScope` collectors: `SyncGlanceSurfacesUseCase`, `TrackWorkSessionUseCase`, `SyncNudgesUseCase`.
  - iOS bridge (`MainViewController.kt`): `FlowPulseIos.start(...)`, `logWaterFromLockScreen(ml)`, `handleDeepLink(url)`, `handleRelayPush(...)`, `updatePushToken(...)`, `snoozeNudge(...)`, `pauseNudges(...)`, `recordNudgeEvent(...)`, `replanNudges()`, `MainViewController()`.

---

## 6. Native Surfaces & Cross-Platform Parity

| Capability | Android (`:androidApp`, `:androidWidgets`) | iOS (`iosApp`, `FlowPulseWidgets`, `Glance`) |
|---|---|---|
| **Home Widget** | `FlowPulseWidget` (2×2 Glance, 30m + reactive `updateAll`) | `WaterWidget` (`.systemSmall` + Lock Screen accessories, App Group JSON, widget-change-throttled reloads, EN/AR localized) |
| **Lock Screen** | Silent `IMPORTANCE_LOW` ongoing notification (`id=4201`, `timeoutAfter = workEnd`, `+250 ml` without unlock, shows `"Paused until HH:mm"`) | `FlowLiveActivity` + Dynamic Island (`LiveActivityIntent` awaits `GlanceBridge.shared.awaitSync()`, shows `"Paused until HH:mm"`) |
| **Break Nudges** | `WorkManager` `NudgeWorker` (work-day / pause / vacation / quiet-hours / calendar re-check, `Snooze 15m`, `Pause 1h`, `Ignored` dismiss tracking, 30m auto-timeout) | `UNUserNotificationCenter` (`Snooze 15m`, `Pause 1h`, custom dismiss `Ignored` tracking, >30m stale-banner pruning, `EKEventStoreChanged` re-planning) |
| **Health & Calendar** | Health Connect `HydrationRecord` + `CalendarContract.Instances` via rotation-safe `AndroidActivityLauncher` + Android 14+ `START_VIEW_PERMISSION_USAGE` rationale | HealthKit `DietaryWater` + EventKit `EKEventStore` with EN/AR `InfoPlist.strings` and `PrivacyInfo.xcprivacy` |
| **Haptics & Chimes** | `VibratorManager` + `AudioTrack` (`MODE_STATIC`, optional alarm volume) | `UIImpactFeedbackGenerator` + `AVAudioEngine` (guarded `startAndReturnError` before `play()`) |
| **Relay Push** | `FlowPulsePushBridge` (FCM data push + token refresh) + OkHttp polling fallback | `FlowPulseAppDelegate` (APNs silent push + token registration) + Darwin polling fallback |

---

## 7. Prioritized Backlog Status

All codebase P0, P1, and P2 items from Phases 7–11 (`docs/implementation_plan.md` §14) are **implemented and verified**:
- **Phase 7 (P0/P1 Stabilize):** iOS `AVAudioEngine` start guard, Ritual player backdrop/dock/back-handler/fade-out/cancellation fix, `QrEncoder.encodeOrNull` 271-byte guard & dev-flavor-only simulator, in-place language switch preserving `NavController`/`SettingsSheet`, serialized `GlanceBridge.awaitSync()` & throttled `WidgetCenter` reloads, rotation-safe `AndroidActivityLauncher`, contextual notification permission checks, atomic `FlowWithTier` session attribution, wind-down `offersWater` filtering, 48 dp touch targets.
- **Phase 8 (Fit My Schedule):** `WorkSchedule` (Sun–Thu Arabic / Mon–Fri English), 2-step onboarding, Settings → *My day*, `StrainPreset` (`Gentle`/`Default`/`Strict`), SQLDelight-backed editable `VesselPreset`s, drink type selector (`Water`/`Sparkling`/`Electrolyte`), edit/delete & backdated water logs, long-press custom vessel amount.
- **Phase 9 (Calmer Nudges):** Per-kind 15m snooze, 1h/2h/Rest-of-today pause, vacation days off, quiet hours window, 2-ignored backoff (20m → 40m), 8/day daily cap, SQLDelight v2 `nudge_event` migration (`1.sqm` → `2.db`), iOS stale-banner pruning & `EKEventStoreChanged` re-planning.
- **Phase 10 (Reliable Laptop Link):** FCM/APNs push token bridging (`PUT /v1/devices/{token}/push-token`), QR `&pub=` pin verification, `Bearer <cliSecret>` auth on `POST /v1/events`, 16 KB body & bounded memory limits, non-destructive `404` backoff, `Dockerfile` / `fly.toml` / `cloudrun.yaml`, CLI global hook chaining & uninstall cleanup, dynamic Battery Saver / Low Power / a11y observers.
- **Phase 11 (Beta Readiness):** `keystore.properties` / CI release signing, Auto Backup exclusions (`backup_rules.xml` + `data_extraction_rules.xml`), Android 14+ Health Connect `START_VIEW_PERMISSION_USAGE` rationale dialog, `PrivacyInfo.xcprivacy` manifests, `docs/play-data-safety.md` + real-device QA checklist, Settings → *About* (opt-in feedback `mailto:` + SIL OFL 1.1 font licenses), Arabic iOS `InfoPlist.strings` / Widget / `LogWaterIntent` localization, and CI running R8 `assembleProdRelease` + iOS `xcodebuild`.

### Remaining External Operations (Non-Codebase)
- Deploy `:server` (`server/fly.toml` or `server/cloudrun.yaml`) and configure APNs/FCM credentials in hosting env.
- Provision fresh release upload keystore (`keystore.properties`) and Apple `DEVELOPMENT_TEAM` / App Group profiles.
- Execute real-device QA checklist (`docs/play-data-safety.md` §4) and publish to TestFlight / Google Play Internal Testing + npm (`flowpulse-cli`).
