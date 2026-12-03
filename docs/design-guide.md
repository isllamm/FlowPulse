# FlowPulse — Calm Design Guide

Theming, styling, copy, app icon and illustrations. Plain rules you can apply in Compose, SwiftUI and Figma.
See it live in [prototype/calm.html](prototype/calm.html) (Phase 6.5, approved). Code tokens: `core/designsystem/.../Tokens.kt`.
Token names still say "LiquidGlass" (`LiquidGlassColors`, `CrystalDaylight`, `AbyssalGlass`) so the code did not need a rename; the values are the calm ones below.

---

## 1. Principles

1. **Calm, not alarm.** Matte sage and sand. No red. "Due" uses muted sand, never flashing.
2. **Matte everywhere, glass in one place.** Content and controls sit on flat surfaces. Real liquid glass (refraction) is only the bottom tab bar. A Konsist test enforces this.
3. **Simple screens.** One main number per screen, one card for details, no moving backdrop, no liquid orb or vessel.
4. **Show the number as text.** Rings and bars always have the value written next to them.
5. **Motion is small and optional.** Short presses and fades. Reduce Motion turns them off.
6. **Readable first.** Every text color passes 4.5:1 on its surface.

---

## 2. Themes (Sage and sand)

First launch **follows the system**. Settings → Appearance: `System` · `Light` · `Dark`.

| Token | Light | Dark | Use |
|---|---|---|---|
| `bgTop` = `bgBottom` | `#F4F1EA` | `#1B1E1C` | Flat screen background |
| `surface` / `glassSolid` | `#FBFAF6` | `#232725` | Cards, rows, buttons |
| `glassRimEdge` / `track` | `#E3DED3` | `#2E3330` | Hairlines, bar tracks |
| `textPrimary` | `#2A2E2B` | `#E6E8E3` | Titles, body |
| `textSecondary` | `#5E645F` | `#A3AAA4` | Captions |
| `accent` | `#56735F` | `#93B3A1` | Ring, primary button, active tab, today bar |
| `water` | `#668893` | `#8FAAB3` | Water and strain bars |
| `due` | dot `#B0895A`, text `#7D5F38` | `#C9A574` | A break is due (not an error) |
| `glassFill` (tab bar only) | `#FBFAF6` @ 30% | `#232725` @ 35% | Veil over the bent content |

The old caustic colors are `Transparent`. Contrast was checked when the palette was chosen (Phase 6.5 week 1); the earlier, lighter accent, due and water values failed and were deepened.

**Eyes-free mode** (ritual player): always dark, `bg #141614`, text `#DDE2DC`, no glass.

---

## 3. Surfaces and the glass tab bar

**Surface (everything except the tab bar):** `Modifier.surface()` or `SurfaceCard`: fill `surface`, 1 dp `glassRimEdge`, shadow 2 dp, radius card 20 / button 14. No blur, no bend.

Controls:
- Primary button: flat `accent`, white text. Ghost button: hairline border.
- Switch: white thumb with a small shadow. Segmented: selected segment is a raised surface.
- Status: a dot plus text, no pill.
- Press feedback: dip to 0.97 and dim a little. Reduce Motion: none.
- Bars are flat. `ReadinessRing` is a track circle plus an `accent` arc.

**Liquid glass (tab bar only):** `GlassDock` uses `liquidGlass()`. It blurs and bends the screen that scrolls under it, with a light rim and a sliding glass bubble behind the active tab. Tiers:

| Tier | When | Look |
|---|---|---|
| Lens | Android 13+ and iOS | blur + bend |
| Blur | Android 12 | blur only |
| Flat | Android 11 and older | veil + rim |
| Solid | Reduce Transparency | `glassSolid` + rim |

Rules:
- `liquidGlass(` may only be called in `Glass.kt` (definition) and `GlassDock.kt`. Test: `ArchitectureTest` "liquid glass is used only by the tab bar".
- Sheets, snackbars, cards, onboarding and settings are matte.
- Widgets / Live Activity: system materials only.
- Never write state while drawing, and never let glass read state that its own source writes.

---

## 4. Typography

Two open-license fonts (SIL OFL). The **app language** picks the font for all text. Files and licenses: [licenses/README.md](licenses/README.md).

| App language | Font |
|---|---|
| Arabic (default, right-to-left) | **IBM Plex Sans Arabic** |
| English | **Space Grotesk** |

Weights: Light 300 · Regular 400 · Medium 500 · SemiBold 600.

| Style | Size / line | Weight | Use |
|---|---|---|---|
| `display` | 44 / 48 | 600 | Ring number, water total |
| `title` | 24 / 30 | 600 | Screen title |
| `headline` | 17 / 22 | 600 | Card title |
| `body` | 15 / 21 | 400 | Text |
| `label` | 13 / 16 | 500 | Buttons |
| `caption` | 12 / 16 | 400 | Hints |

- Numbers: **tabular figures**. Space Grotesk needs `fontFeatureSettings = "tnum"`. Digits stay 0-9 in both languages.
- The language switch shows each name in its own font.
- iOS widget and Live Activity use copies of the same fonts (`iosApp/FlowPulseWidgets/Fonts`). Android widgets keep the system font.
- Test at 200% font scale. Long labels wrap; they never cut the number.

---

## 5. Spacing, size, motion

- Spacing: `4 · 8 · 12 · 16 · 20 · 24 · 32`. Screen side margin 20.
- Touch target ≥ 44 pt / 48 dp.
- Motion: `press` spring (no bounce, medium-low stiffness) for presses; 200 ms fades for content swaps; the ring animates to its new value. No waves, no bubbles, no moving light.
- Reduce Motion: values snap, no press dip.
- Reminder sounds: one soft chime per type (eyes, water, wrists, neck; Gaze + Sip uses eyes), under 1.2 s, made by `docs/sounds/make_nudge_chimes.py`. iPhone follows the silent switch. Android has the setting "Sound even on silent" (off by default), which plays the chime at alarm volume.

---

## 6. Copy (Arabic and English)

- **Light Egyptian Arabic, friendly and respectful.** Short. No jokes, no slang like "يا باشا", no emoji, no "!".
- Same meaning in both languages. Tech words stay as engineers say them: كوميت، بيلد، ميتنج.
- **Glossary** (one word per idea): break = **استراحة**, water = **مية**, goal = **الهدف**, focus = **تركيز**, glass = **كوباية**, bottle = **إزازة**.
- Every key exists in `values/` and `values-ar/`. iOS native text lives in `iosApp/Glance/GlanceText.swift`.
- Test: `CopyRulesTest` checks key parity and that no string has emoji, "يا باشا", "بريك" or "!".

Examples:

| Where | Arabic | English |
|---|---|---|
| Eyes nudge | ريّح عينيك | Rest your eyes |
| Water nudge | وقت كوباية مية | Time for water |
| Commit banner | خلّصت كوميت. وقت مناسب لاستراحة قصيرة. | You just committed. |
| Goal done | وصلت لهدف النهارده | Goal reached |

---

## 7. App icon (pulse ring)

**Concept:** a sage progress ring on a charcoal tile with a sand pulse line inside (Flow + Pulse). Sources in [icons/calm/](icons/calm/).

| File | Platform | Spec |
|---|---|---|
| `icon-light.svg` | iOS default | 1024×1024, full square, no transparency |
| `icon-dark.svg` | iOS dark | Darker tile `#151816` |
| `icon-tinted.svg` | iOS tinted | Grayscale only |
| `android-background.svg` | Adaptive background | Flat `#2A2E2B` |
| `android-foreground.svg` | Adaptive foreground | Ring inside the 66 dp safe circle (scale 0.62) |
| `android-monochrome.svg` | Themed icon (Android 13+) | Arc + pulse, one color |
| `playstore-512.png` | Play Store | 512×512 PNG |

Geometry (viewBox 104): ring `r=29`, stroke 7.5; arc `M52 23a29 29 0 1 1-27.2 19`; pulse `M35 54h9.5l4.5-8.5 6 15 4.2-6.5H69`, stroke 4.4.

App files: `iosApp/iosApp/Assets.xcassets/AppIcon.appiconset/AppIcon-{light,dark,tinted}.png` (light must be opaque), `androidApp/src/main/res/drawable/ic_launcher_{background,foreground,monochrome}.xml`, notification icon `androidWidgets/src/main/res/drawable/ic_stat_flowpulse.xml` (white only).

- Check at 29, 40, 60 pt and 48 dp, on light and dark wallpapers.
- iOS 26+: Icon Composer layers are still to do.

---

## 8. Illustrations

Used only on onboarding now. Colors come from `IllustrationPalette` (sand, water, sage, soft charcoal line), light and dark.

- Max 3 matte tones plus a line color. No gradients, no shine.
- Objects, not people. No text inside illustrations.
- Decorative → `contentDescription = null`.
- Size: 160–240 dp tall. Never on busy screens.

---

## 9. Checklist before release

- [ ] Light, dark, Arabic and English screenshots approved
- [ ] Tab bar checked in all four tiers (Lens, Blur, Flat, Solid)
- [ ] Tab bar holds 60 fps while content scrolls under it
- [ ] Contrast ≥ 4.5:1 for text and ≥ 3:1 for icons and bars, both themes, including tab bar labels
- [ ] 200% font scale: no cut numbers
- [ ] Icon checked at small sizes, dark, tinted and Android themed icons
- [ ] `ArchitectureTest` and `CopyRulesTest` pass
