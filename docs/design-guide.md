# FlowPulse — Water-Glass Design Guide

Theming, styling, app icons and illustrations. Plain rules you can apply in Compose, SwiftUI and Figma.
See it live in [prototype/index.html](prototype/index.html). Kotlin tokens: [theme/WaterGlassTheme.kt](theme/WaterGlassTheme.kt).

---

## 1. Principles

1. **Calm, not alarm.** No red. "Due" uses warm amber, never flashing.
2. **Glass for chrome, calm for content.** Glass = dock, floating buttons, sheets, banners. Long text and lists sit on more solid surfaces.
3. **Liquid = information.** The orb and vessel show real values. Always show the number as text too.
4. **Motion is slow and optional.** Waves calm down in deep focus. Reduce Motion stops them.
5. **Readable first.** Every text color passes 4.5:1 on its surface, over the brightest background spot.

---

## 2. Themes

First launch **follows the system**. Settings → Appearance: `System` · `Light` · `Dark`.

| Token | Crystal Daylight (light) | Abyssal Glass (dark) | Use |
|---|---|---|---|
| `bgTop` | `#F2FAFD` | `#031520` | Screen gradient top |
| `bgBottom` | `#DDF1F9` | `#062636` | Screen gradient bottom |
| `causticAqua` | `#7DD3FC` @ 55% | `#0EA5E9` @ 35% | Drifting light orb |
| `causticCerulean` | `#38BDF8` @ 40% | `#0369A1` @ 45% | Drifting light orb |
| `causticSeafoam` | `#5EEAD4` @ 45% | `#14B8A6` @ 30% | Drifting light orb |
| `glassFill` | `#FFFFFF` @ 62% | `#0C2A3A` @ 62% | Glass panel fill |
| `glassFillStrong` | `#FFFFFF` @ 82% | `#0C2A3A` @ 86% | Text-heavy cards, sheets |
| `glassSolid` | `#F7FCFD` | `#0A2331` | Reduce Transparency fallback |
| `glassRimTop` | `#FFFFFF` @ 85% | `#FFFFFF` @ 18% | 1 dp top highlight |
| `glassRimEdge` | `#0284C7` @ 14% | `#7DD3FC` @ 16% | 1 dp border |
| `glassShadow` | `#0C4A6E` @ 12%, y 8, blur 24 | `#000000` @ 40%, y 10, blur 30 | Elevation |
| `textPrimary` | `#0B2533` | `#E6F6FC` | Titles, body |
| `textSecondary` | `#3B5868` | `#9CC3D3` | Captions |
| `accent` | `#075985` | `#38BDF8` | Links, active tab, accent text |
| `onAccentFill` | `#FFFFFF` on `#075985` | `#031520` on `#38BDF8` | Primary buttons |
| `boundary` | `#115E59` | `#2DD4BF` | "Break open", success |
| `due` | `#92400E` | `#FBBF24` | Debt is due (not an error) |
| `water` | `#0EA5E9` → `#0369A1` | `#38BDF8` → `#0284C7` | Liquid gradient |

Measured contrast (worst case: glass over the brightest orb): light `textPrimary` 11.8:1, `textSecondary` 5.6:1, `accent` 5.6:1, `boundary` 5.7:1, `due` 5.3:1. Dark: all ≥ 4.8:1.

**Eyes-free mode** (ritual player): always dark, `bg #010B11`, text `#CFEFFA`, brightness dimmed, no glass blur.

---

## 3. Glass surface recipe

| Layer | Value |
|---|---|
| Backdrop blur | 22 dp (dock 28 dp). Haze on Compose, `.ultraThinMaterial` in native SwiftUI. |
| Fill | `glassFill` (or `glassFillStrong` for text-heavy) |
| Saturation boost | 1.4–1.6× (makes the color behind feel "wet") |
| Top rim | 1 dp gradient: `glassRimTop` → transparent at 40% height |
| Border | 1 dp `glassRimEdge` |
| Shadow | `glassShadow` |
| Corner radius | Card 24 · Pill 999 · Sheet 32 · Button 16 |

Rules:
- **Max 2 glass layers** stacked. Never glass on glass on glass.
- No blur on scrolling lists (performance). Use `glassFillStrong` without blur.
- Android ≤ 11 and Reduce Transparency: `glassSolid` + rim + shadow. Same layout, no blur.
- Widgets / Live Activity: system materials only. No custom blur.

---

## 4. Typography

Use the **system font** (SF Pro / Roboto). It scales with Dynamic Type and handles all languages.

| Style | Size / line | Weight | Use |
|---|---|---|---|
| `display` | 44 / 48 | 600 | Orb number |
| `title` | 24 / 30 | 600 | Screen title |
| `headline` | 17 / 22 | 600 | Card title |
| `body` | 15 / 21 | 400 | Text |
| `label` | 13 / 16 | 500 | Pills, buttons |
| `caption` | 12 / 16 | 400 | Hints |

- Numbers: **tabular figures** (`fontFeatureSettings = "tnum"`), so values don't jump while animating.
- Test at 200% font scale. Long labels wrap; they never truncate the number.

---

## 5. Spacing, size, motion

- Spacing scale: `4 · 8 · 12 · 16 · 20 · 24 · 32`. Screen side margin 20.
- Touch target ≥ 44 pt / 48 dp.
- Motion:

| Name | Spec | Use |
|---|---|---|
| `springGentle` | damping 0.75, stiffness low | Water level, orb swell |
| `springSnappy` | damping 0.85, stiffness medium | Dock indicator, toggles |
| `fade` | 200 ms ease-out | Content swaps |
| `wave` | ω = 0.6 rad/s (deep focus) · 1.6 rad/s (break open) | Orb and vessel |

Reduce Motion → no waves, no bubbles, springs become 150 ms fades.

---

## 6. App icon

**Concept:** a glass water droplet. The water surface inside is a **pulse line** (Flow + Pulse). Light from top-left.

Files in [icons/](icons/):

| File | Platform | Spec |
|---|---|---|
| `icon-ios-light.svg` | iOS default | 1024×1024, full square, **no** rounded corners, **no** transparency |
| `icon-ios-dark.svg` | iOS dark icon | Same size. Dark background, glowing droplet |
| `icon-ios-tinted.svg` | iOS tinted | Grayscale only. The system adds the color |
| `android-background.svg` | Adaptive background | 108×108 dp, full bleed gradient |
| `android-foreground.svg` | Adaptive foreground | 108×108 dp, transparent, logo inside the **66 dp safe circle** |
| `android-monochrome.svg` | Themed icon (Android 13+) | One color, transparent. The system tints it |
| `android-notification.svg` | Status-bar icon | 24×24 dp, **white only**, no gradients |

Best practices:
- **One idea, readable at 29 pt.** Test at 29, 40, 60 pt and 48 dp. If the pulse disappears at small size, it still reads as a droplet — that is fine.
- **No text, no photos, no thin lines** under ~3% of the icon width.
- iOS 26+: build the final icon in **Icon Composer** with layers (background, droplet glass, water, highlight) so the system can render Default, Dark, Clear and Tinted looks.
- Android: ship `mipmap-anydpi-v26/ic_launcher.xml` with `<background>`, `<foreground>`, `<monochrome>`. Convert SVG → Vector Drawable in Android Studio (Vector Asset).
- Play Store: 512×512 PNG, 32-bit, full square (Play applies the mask).
- Keep the master in Figma / Icon Composer. Export, don't redraw per platform.

---

## 7. Illustrations

Files in [illustrations/](illustrations/): `onboarding.svg`, `empty-water.svg`, `ritual-horizon.svg`, `connect.svg`.

**Style rules**
- Same palette as the UI. Max 5 colors per illustration: sky, water, deep water, glass, line (+ one accent).
- Flat shapes + soft glass panels. Light from top-left. 3 px rounded line weight at 320 px width.
- Objects, not people. No faces → no age, gender or skin-tone assumptions; works for everyone.
- **No text inside illustrations.** Text goes in the UI so it can be translated.
- Calm scenes: windows, horizon, glasses, desks. Nothing urgent.

**Theming**
- Colors come from CSS variables / theme tokens (`--ill-sky`, `--ill-water`, `--ill-water-deep`, `--ill-glass`, `--ill-line`, `--ill-accent`, `--ill-ground`) with light fallbacks. One file works in light and dark.
- In Compose: convert to Vector Drawable (Compose resources support XML vectors on all platforms) and tint groups from the theme, or keep two exports (`_light`, `_dark`).

**Usage**
- Onboarding, empty states, ritual intros, pairing. Not on busy screens.
- Size: 160–240 dp tall. Never full-screen.
- Decorative → `contentDescription = null`. Meaningful → short description.
- RTL: don't mirror unless the scene has direction (e.g. arrows).
- Keep each SVG under 10 KB. Remove editor metadata (SVGO).

---

## 8. Checklist before release

- [ ] Both themes + Reduce Transparency + Reduce Motion screenshots approved
- [ ] Contrast ≥ 4.5:1 for all text, ≥ 3:1 for icons and chart bars
- [ ] 200% font scale: no clipped numbers
- [ ] Icons tested at small sizes, in dark and tinted modes, on Android themed icons
- [ ] Illustrations checked in both themes and RTL
- [ ] Waves stop when screen is hidden or in Low Power / Battery Saver
