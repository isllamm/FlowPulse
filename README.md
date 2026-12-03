# FlowPulse

Focus-friendly breaks for software engineers: eyes (20-20-20), water, wrists and neck — nudged at natural boundaries like a `git commit`, never in the middle of deep work.

Kotlin Multiplatform · Compose Multiplatform · MVI · Clean Architecture · "Liquid Glass" design over water visuals.

- Plan: [docs/implementation_plan.md](docs/implementation_plan.md)
- Design guide (theme, icons, illustrations): [docs/design-guide.md](docs/design-guide.md)
- Architecture & per-feature context: [docs/context/README.md](docs/context/README.md) (agent summary: [AGENTS.md](AGENTS.md))
- Clickable prototype: `python3 -m http.server 8765 --directory docs` → http://localhost:8765/prototype/

## Modules

| Module | What it holds |
|---|---|
| `core:domain` | Pure Kotlin: models, ports (interfaces), strain strategies, use cases |
| `core:data` | SQLDelight database, DataStore preferences, in-app signal source |
| `core:designsystem` | Liquid Glass theme (bending glass for floating controls, calm surfaces for content), water orb, vessel, dock, icons, illustrations |
| `core:platform` | Haptics, synthesized Water-Glass chimes, and on-device calendar meeting shield (Android/iOS) |
| `core:health` | Water sync gateway (Apple HealthKit / Android Health Connect + NoOp fallback) |
| `core:testing` | Fakes shared by tests |
| `feature:*` | One MVI slice per screen: Flow, Water, Rituals, Insights, Connect |
| `shared` | App shell (navigation, DI, settings) + iOS umbrella framework `Shared` |
| `androidApp` | Android entry point, launcher icon, prod and dev flavors, ProGuard rules |
| `androidWidgets` | Glance home widget + silent Lock Screen notification (Android) |
| `iosApp` | Xcode project: SwiftUI host, `FlowPulseWidgets` extension (Live Activity, Dynamic Island, widget) |
| `server` | Stateless Ktor push relay (X25519 pairing, rate limit, 2-min TTL, APNs/FCM forwarder) |
| `cli` | `flowpulse-cli` Node package (X25519 + ChaCha20-Poly1305 E2E, `< 50 ms` git hooks, `wait` wrapper) |
| `konsist-tests` | Architecture rules (domain purity, no data in features, use case shape, immutable UI state) |
| `build-logic` | Convention plugins: `flowpulse.kmp.library`, `.compose`, `.feature` |

## Run

```bash
./gradlew :androidApp:installProdDebug      # Android (API 26+), the real app
./gradlew :androidApp:installDevDebug       # Android dev flavor, installs next to the real app
open iosApp/iosApp.xcodeproj               # iOS 17+, run the iosApp scheme (prod) or iosApp-Dev (dev)
./gradlew :server:run                       # Local stateless push relay on :8080
node cli/bin/flowpulse.mjs pair <code>      # Pair laptop CLI with the phone
./gradlew jvmTest :server:test :konsist-tests:test && npm --prefix cli test
```

## Flavors

Two flavors, so a dev build and the real app can sit on one phone:

| | prod (the real app) | dev |
|---|---|---|
| App name | FlowPulse | FlowPulse Dev |
| Android app ID | `app.flowpulse` | `app.flowpulse.dev` |
| iOS app ID / widget ID | `app.flowpulse` / `app.flowpulse.widgets` | `app.flowpulse.dev` / `app.flowpulse.dev.widgets` |
| iOS App Group | `group.app.flowpulse` | `group.app.flowpulse.dev` |
| ProGuard (R8) on release builds | on | off |

- **Android:** product flavors `prod` and `dev` in `androidApp/build.gradle.kts`; the dev name is in `androidApp/src/dev/res/values/strings.xml`. Variants: `prodDebug`, `prodRelease`, `devDebug`, `devRelease`. `./gradlew :androidApp:assembleDebug` builds both debug flavors, and `installDebug` still works: it installs the prod debug build. APKs land in `androidApp/build/outputs/apk/<flavor>/<buildType>/`.
- **iOS:** Xcode has no flavors, so prod uses the configurations `Debug` and `Release` (scheme `iosApp`) and dev uses `Debug-Dev` and `Release-Dev` (scheme `iosApp-Dev`). Each configuration sets three project-level settings, `FLOWPULSE_APP_ID`, `FLOWPULSE_DISPLAY_NAME` and `APP_GROUP_IDENTIFIER`, and both targets (app and widget) read them. The App Group also goes into both `Info.plist` files (`FlowPulseAppGroup`), and the Swift code reads it from there. The dev configurations set `KOTLIN_FRAMEWORK_BUILD_TYPE` too, which tells Gradle whether to build the debug or the release Kotlin framework.
- **Not split:** the `flowpulse://` links. With both flavors on one phone, a link can open either app.
- **Push relay:** its APNs topic defaults to the prod app. To push to the iOS dev app, start the relay with `APNS_BUNDLE_ID=app.flowpulse.dev`.

### ProGuard (R8)

Prod release builds are shrunk and obfuscated (code and resources). The dev release is not, so it builds faster and its crash logs stay readable. Debug builds are never shrunk.

- Rules: `androidApp/proguard-rules.pro`, on top of the default Android rules and each library's own rules. Add a rule only when a library or the app needs it, and say why in a comment.
- Build it: `./gradlew :androidApp:assembleProdRelease`. The result is unsigned: sign it before you install it.
- Keep the mapping file of every release you ship: `androidApp/build/outputs/mapping/prodRelease/mapping.txt`. It turns an obfuscated crash trace back into real class names (upload it to Play Console, or use R8's `retrace`).

## Lock Screen and widgets (phase 4)

One snapshot (`GlanceSnapshot`, `core:domain`) feeds every surface through the `GlanceSurface` port:

| Surface | Shows | Buttons |
|---|---|---|
| iOS Live Activity + Dynamic Island | Flow state, strain, `0.75 / 2.00 L` | `+250 ml` (`LiveActivityIntent`, runs in the app process), `25s Gaze + Sip` (deep link) |
| iOS widget (Home + Lock Screen) | Water, flow state | `+250 ml` |
| Android Glance widget | Water, flow state | `+250 ml` |
| Android notification (silent, ongoing) | Flow state, water, what is due | `+250 ml`, `25s Gaze + Sip` |

- Shown automatically during work hours (09:00–18:00 by default). Settings → *Lock Screen glance* turns it off.
- Deep links: `flowpulse://ritual/GazeAndSip`, `flowpulse://water`.
- iOS uses App Group `group.app.flowpulse` (`group.app.flowpulse.dev` for the dev flavor, see Flavors). To run on a real iPhone, set your team in Xcode for both targets (`iosApp`, `FlowPulseWidgets`).
- iOS ends a Live Activity after 8 hours; opening the app starts a new one.

## Languages

- **Egyptian Arabic is the main language** (right-to-left), **English** is the second. Settings → Language switches in the app, whatever the phone language is.
- Tone: light and friendly in nudges, onboarding, empty states and break messages; clear and serious in settings, errors, permissions and the "not medical advice" note.
- App text: `composeResources/values-ar/strings.xml` (Arabic) next to `values/strings.xml` (English) in each module.
- Android widget / notifications: `androidWidgets/src/main/res/values-ar`. iOS Live Activity / widget / nudges: `iosApp/Glance/GlanceText.swift` (the widget extension cannot see the app's language, so the app passes it along).
- Digits stay 0-9; units are "لتر" / "مل" in Arabic.
- Fonts: **IBM Plex Sans Arabic** in Arabic and **Space Grotesk** in English, chosen by the app language for all text (SIL Open Font License, see [docs/licenses/README.md](docs/licenses/README.md)). The iOS widget and Live Activity use them too; Android widgets and notifications use the system font.

## Rules of the road

- Dependencies point inward. `core:domain` has no framework imports.
- The database is the single source of truth. Screens observe it; intents only write.
- Every `*UseCase` has one public `operator fun invoke`.
- UI state is an `@Immutable` data class with immutable collections. Animation state stays in Composables.
- All user-facing text lives in `composeResources/values*/strings.xml` — add the Arabic line whenever you add an English one.
