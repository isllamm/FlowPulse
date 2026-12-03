# FlowPulse — Agent & Engineering Quick Context

**FlowPulse** is a Kotlin Multiplatform / Compose Multiplatform wellness app for software engineers (**Android API 26–37**, **iOS 17+**, **JVM**, **Ktor `:server`**, **Node `cli/`**). It models physical strain (**Eyes 20m**, **Neck 40m**, **Water 45m**, **Wrists 50m**) as pure functions of timestamps and nudges only at natural workflow boundaries (`Commit`, `BuildWait`, `MeetingEnd`, `IdlePause`).

## Deep Context Map

- **Full App Architecture, Domain Math, Persistence, Relay Protocol, Liquid Glass, Native Parity & Known Backlog:** [docs/context/README.md](docs/context/README.md)
- **Per-Feature Engineering Specs:**
  - Flow (Home / Readiness): [docs/context/features/flow-session.md](docs/context/features/flow-session.md)
  - Water (Hydration & Pacing): [docs/context/features/hydration.md](docs/context/features/hydration.md)
  - Rituals (Eyes-Free Micro-Break Player): [docs/context/features/rituals.md](docs/context/features/rituals.md)
  - Insights (7-Day Patterns): [docs/context/features/insights.md](docs/context/features/insights.md)
  - Connect (Tier 2 Git CLI Pairing & Simulator): [docs/context/features/connector.md](docs/context/features/connector.md)
- **Design System & Roadmap:** [docs/design-guide.md](docs/design-guide.md) · [docs/implementation_plan.md](docs/implementation_plan.md)

## Non-Negotiable Architecture Rules (Enforced by `:konsist-tests`)

1. **Domain purity:** `:core:domain` has `explicitApi()` and zero framework/DI/DB/HTTP imports (`androidx.*`, `android.*`, `platform.*`, `sqldelight`, `ktor`, `koin`, `haze`).
2. **Feature isolation:** `:feature:*` modules depend only on `:core:domain` and `:core:designsystem` — never `:core:data`.
3. **Single-operator use cases:** Every `*UseCase` exposes exactly one public `operator fun invoke`.
4. **Immutable UI state:** Every `*UiState` is an `@Immutable data class` with no `var`, `Mutable*`, `List<`, or `Map<` (use `ImmutableList` / `persistentListOf()`). Every `*Store` extends `ViewModel`.
5. **Narrow ports:** All interfaces in `core/domain/.../port` are pure interfaces (ISP reader/writer split).
6. **Database as SSOT:** Intents only write to SQLDelight / DataStore; screens, widgets, Live Activities, and nudges observe reactive `Flow`s.
7. **Calm UI (Phase 6.5):** sage and sand matte tokens; use `SurfaceCard` / `Modifier.surface()` for all content and controls; `liquidGlass` (refraction) is reserved for `GlassDock` only. No moving backdrop, no liquid orb/vessel animations (`ReadinessRing` + flat bars instead).
8. **Bilingual parity:** Egyptian Arabic (`ar`, RTL, `IBM Plex Sans Arabic`) is primary; English (`en`, LTR, `Space Grotesk`) is secondary. Keep `values/strings.xml` and `values-ar/strings.xml` in 100% key parity; keep digits Western `0–9` (`.tabular`). Copy is light Egyptian, calm: no jokes, no emoji, no "!"; glossary break = استراحة, water = مية (enforced by `CopyRulesTest`).
9. **Flavors & fonts:** `prod` (`app.flowpulse`) and `dev` (`app.flowpulse.dev`) plus all 8 bundled `.ttf` fonts (app + `FlowPulseWidgets`) are verified by `FlavorConfigTest` and `FontFilesTest`.

## Essential Commands

```bash
./gradlew jvmTest :server:test :core:data:verifySqlDelightMigration :konsist-tests:test
npm --prefix cli test
./gradlew :androidApp:installProdDebug          # Android prod (app.flowpulse)
./gradlew :androidApp:installDevDebug           # Android dev (app.flowpulse.dev)
./gradlew :androidApp:assembleProdRelease       # R8 minified release APK
./gradlew :shared:linkDebugFrameworkIosSimulatorArm64
./gradlew :server:run                           # Local push relay on :8080
```
