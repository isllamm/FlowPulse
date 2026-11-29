# FlowPulse

Focus-friendly breaks for software engineers: eyes (20-20-20), water, wrists and neck — nudged at natural boundaries like a `git commit`, never in the middle of deep work.

Kotlin Multiplatform · Compose Multiplatform · MVI · Clean Architecture · "Water-Glass" design.

- Plan: [docs/implementation_plan.md](docs/implementation_plan.md)
- Design guide (theme, icons, illustrations): [docs/design-guide.md](docs/design-guide.md)
- Clickable prototype: `python3 -m http.server 8765 --directory docs` → http://localhost:8765/prototype/

## Modules

| Module | What it holds |
|---|---|
| `core:domain` | Pure Kotlin: models, ports (interfaces), strain strategies, use cases |
| `core:data` | SQLDelight database, DataStore preferences, in-app signal source |
| `core:designsystem` | Water-Glass theme, glass surfaces (Haze), liquid orb, vessel, dock, icons, illustrations |
| `core:platform` | Haptics (Android/iOS), chimes (NoOp for now) |
| `core:health` | Health sync gateway (NoOp until phase 5) |
| `core:testing` | Fakes shared by tests |
| `feature:*` | One MVI slice per screen: Flow, Water, Rituals, Insights, Connect |
| `shared` | App shell (navigation, DI, settings) + iOS umbrella framework `Shared` |
| `androidApp` | Android entry point and launcher icon |
| `iosApp` | Xcode project (SwiftUI host) |
| `konsist-tests` | Architecture rules (domain purity, no data in features, use case shape, immutable UI state) |
| `build-logic` | Convention plugins: `flowpulse.kmp.library`, `.compose`, `.feature` |

## Run

```bash
./gradlew :androidApp:installDebug          # Android (API 26+)
open iosApp/iosApp.xcodeproj               # iOS 17+, run the iosApp scheme
./gradlew jvmTest :konsist-tests:test       # all unit + architecture tests
```

## Rules of the road

- Dependencies point inward. `core:domain` has no framework imports.
- The database is the single source of truth. Screens observe it; intents only write.
- Every `*UseCase` has one public `operator fun invoke`.
- UI state is an `@Immutable` data class with immutable collections. Animation state stays in Composables.
- All user-facing text lives in `composeResources/values/strings.xml`.
