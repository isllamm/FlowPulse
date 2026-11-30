# FlowPulse — Liquid Glass Design Guide

Theming, styling, app icons and illustrations. Plain rules you can apply in Compose, SwiftUI and Figma.
See it live in [prototype/index.html](prototype/index.html). Kotlin tokens: [theme/LiquidGlassTheme.kt](theme/LiquidGlassTheme.kt). The prototype still shows the earlier Water-Glass look.

---

## 1. Principles

1. **Calm, not alarm.** No red. "Due" uses warm amber, never flashing.
2. **Glass floats, content rests.** Liquid Glass is for controls that float above the screen: dock, buttons, chips, switch thumb, selected segment, snackbar, sheet. Cards, list rows and long text sit on calm surfaces. Never put reading text on bending glass.
3. **Glass bends, it does not hide.** It frosts and bends what is behind it. Its veil is strong enough that labels stay readable over any content.
4. **Liquid = information.** The orb and vessel show real values. Always show the number as text too.
5. **Motion is slow and optional.** Waves calm down in deep focus. Reduce Motion stops them. Press feedback is one short swell.
6. **Readable first.** Every text color passes 4.5:1 on its surface, over the brightest background spot.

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
| `glassFill` | `#FFFFFF` @ 34% | `#0C2A3A` @ 40% | Light veil over the bent backdrop |
| `glassFillStrong` | `#FFFFFF` @ 82% | `#0C2A3A` @ 86% | Backing pills, flat glass in sheets |
| `glassSolid` | `#F7FCFD` | `#0A2331` | Reduce Transparency and old-phone fallback |
| `glassHighlight` | `#FFFFFF` @ 95% | `#FFFFFF` @ 52% | Specular light on the lit edge |
| `glassRimEdge` | `#0284C7` @ 16% | `#7DD3FC` @ 18% | 1 dp hairline edge |
| `glassShade` | `#0C4A6E` @ 10% | `#000000` @ 20% | Soft shade on the lower inner edge |
| `shadow` | `#0C4A6E` @ 14%, y 8, blur 24 | `#000000` @ 40%, y 10, blur 30 | Elevation |
| `surface` | `#FFFFFF` @ 82% | `#0C2A3A` @ 86% | Cards and rows that hold content |
| `textPrimary` | `#0B2533` | `#E6F6FC` | Titles, body |
| `textSecondary` | `#3B5868` | `#9CC3D3` | Captions |
| `accent` | `#075985` | `#38BDF8` | Links, active tab, accent text |
| `onAccentFill` | `#FFFFFF` on `#075985` | `#031520` on `#38BDF8` | Primary buttons |
| `boundary` | `#115E59` | `#2DD4BF` | "Break open", success |
| `due` | `#92400E` | `#FBBF24` | Debt is due (not an error) |
| `water` | `#0EA5E9` → `#0369A1` | `#38BDF8` → `#0284C7` | Liquid gradient |

Measured contrast on `surface` (worst case: over the brightest orb): light `textPrimary` 11.8:1, `textSecondary` 5.6:1, `accent` 5.6:1, `boundary` 5.7:1, `due` 5.3:1. Dark: all ≥ 4.8:1. `surface` has the same fill as the old strong glass fill, so these numbers still hold.

**Not measured yet:** text on glass (dock labels, chips, glass buttons) over the brightest orb. It is on the release checklist.

**Eyes-free mode** (ritual player): always dark, `bg #010B11`, text `#CFEFFA`, brightness dimmed, no glass blur.

---

## 3. Liquid Glass recipe (floating controls)

Layers, bottom to top:

| Layer | Value |
|---|---|
| Backdrop | The screen behind the glass, drawn again inside its shape. Blurred (Clear 2 dp · Regular 10 dp · Strong 16 dp) and a little more colorful (saturation ×1.2–1.35). |
| Bend | Android 13+ and iOS. In a band along the edge (10–16 dp wide) the backdrop is read from further outside, strongest at the edge (14–22 dp). |
| Veil | `glassFill`, lighter at the top (×1.18) and deeper at the bottom (×0.88). Prominent buttons use an opaque `accent` tint instead. |
| Lit edge | 1.5 dp light from the top-left, a fainter echo at the bottom-right, a 1 dp `glassRimEdge` hairline, and a soft 6 dp `glassShade` on the bottom inner edge. |
| Shadow | `shadow` |
| Corner radius | Card 24 · Pill 999 · Sheet 32 · Button 16 |

Materials: **Clear** (small controls over the background), **Regular** (dock, snackbar), **Strong** (text-heavy glass, the settings sheet).

Tiers. The layout never changes between them:

| Tier | When | Look |
|---|---|---|
| Lens | Android 13+ and iOS, the dock and the snackbar | blur + bend |
| Blur | Android 12 | blur only |
| Flat | Controls over the plain water background, inside a card, in a sheet, or any glass on Android 11 and older | veil + lit edge |
| Solid | Reduce Transparency | `glassSolid` + lit edge |

Rules:
- **Max 2 glass layers** stacked. The dock and its selected lozenge are 2. The lozenge is flat glass.
- **Only glass that floats over scrolling content bends**: the dock and the snackbar. The app shell records the whole screen once for them. Chips, buttons, tiles and the gear sit over the plain water background, where there is nothing to bend, so they use flat glass.
- **Glass never sits inside the content it samples.** A layer cannot draw itself.
- **Cards reset the backdrop.** Controls inside a `SurfaceCard` are flat glass, so a button on a card never shows the background through the card.
- **Sheets are their own window**, so they cannot sample the screen. The settings sheet uses flat Strong glass.
- The dock bends the screen that scrolls under it. Lists and cards themselves are never blurred.
- Widgets / Live Activity: system materials only. No custom blur or bend.
- Press feedback: the glass swells to 1.06× and springs back. Reduce Motion: none.

### Performance rules

- Keep bending glass to the dock and the snackbar. Each one costs GPU time.
- The water background is cached as a GPU texture and redrawn 4 times a second, not on every frame.
- Never write state while drawing, and never let glass read state that its own source writes: it redraws forever.
- Measure with `adb shell dumpsys gfxinfo app.flowpulse` (frames per second and janky %). Do not compare GPU milliseconds between runs: the phone changes its GPU clock with the load.

### Calm surface (content)

Cards and rows that hold content use `surface`: fill `surface`, 1 dp `glassRimEdge`, shadow 6 dp, radius 24. No blur, no bend. Tappable rows use the same surface.

---

## 4. Typography

Two open-license fonts (SIL OFL). The **app language** picks the font, and it is used for all text, so the language switch in Settings changes the font with it. Files and licenses: [licenses/README.md](licenses/README.md).

| App language | Font | Why |
|---|---|---|
| Arabic (default, right-to-left) | **IBM Plex Sans Arabic** | Clean and technical. It also has Latin letters and digits, so words like FlowPulse and numbers inside Arabic sentences stay in the same family. |
| English | **Space Grotesk** | Techy, distinctive letters. English only: a glyph it lacks falls back to the system font. |

Weights: Light 300 · Regular 400 · Medium 500 · SemiBold 600 (fixed-weight files; a Bold request uses SemiBold). The fonts load from Compose Resources through `rememberAppFonts()`. Until a file has loaded, the system font shows.

The type scale is the same in both fonts. Sizes and line heights do not depend on the font, so Dynamic Type / font scale keep working.

| Style | Size / line | Weight | Use |
|---|---|---|---|
| `display` | 44 / 48 | 600 | Orb number |
| `title` | 24 / 30 | 600 | Screen title |
| `headline` | 17 / 22 | 600 | Card title |
| `body` | 15 / 21 | 400 | Text |
| `label` | 13 / 16 | 500 | Pills, buttons |
| `caption` | 12 / 16 | 400 | Hints |

- Numbers: **tabular figures**, so values don't jump while animating. Space Grotesk digits are proportional by default, so the app turns on its `tnum` feature (`fontFeatureSettings = "tnum"`). IBM Plex Sans Arabic digits are already tabular.
- Digits stay 0-9 in both languages.
- The language switch shows each name in its own font ("العربي" in IBM Plex Sans Arabic, "English" in Space Grotesk), whatever the app language is.
- Widgets: the iOS widget and Live Activity use the same two fonts (copies in `iosApp/FlowPulseWidgets/Fonts`). Android widgets and notifications keep the system font.
- Test at 200% font scale. Long labels wrap; they never truncate the number. Space Grotesk is wider than the system font, so the chart bar labels stay on one line and ignore font scales above 120% (the chart has a spoken summary).

---|---|---|---|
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
| `springBouncy` | damping 0.6, stiffness medium | Press swell on glass |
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
- [ ] One screenshot per glass tier: Lens (Android 13+, iOS), Blur (Android 12), Flat (Android 11), Solid
- [ ] Lens holds 60 fps while scrolling content under the dock, on a mid-range Android and an iPhone
- [ ] Contrast ≥ 4.5:1 for all text, ≥ 3:1 for icons and chart bars. Includes text on glass (dock labels, chips, glass buttons) over the brightest orb, both themes
- [ ] 200% font scale: no clipped numbers
- [ ] Icons tested at small sizes, in dark and tinted modes, on Android themed icons
- [ ] Illustrations checked in both themes and RTL
- [ ] Waves stop when screen is hidden or in Low Power / Battery Saver
