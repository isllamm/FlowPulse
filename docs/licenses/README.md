# Bundled fonts and licenses

Both fonts are under the SIL Open Font License 1.1. The license texts are in this folder.

| Font | Used for | Weights | Source | License |
|---|---|---|---|---|
| IBM Plex Sans Arabic | Arabic text (the default language) | Light, Regular, Medium, SemiBold | github.com/google/fonts, `ofl/ibmplexsansarabic` | [IBMPlexSansArabic-OFL.txt](IBMPlexSansArabic-OFL.txt). Copyright 2017 IBM Corp., Reserved Font Name "Plex". |
| Space Grotesk | English text | Light, Regular, Medium, SemiBold | github.com/google/fonts, `ofl/spacegrotesk` | [SpaceGrotesk-OFL.txt](SpaceGrotesk-OFL.txt). Copyright 2020 The Space Grotesk Project Authors. |

## What was changed

- **IBM Plex Sans Arabic:** the four static files, unchanged. Their checksums match the Google Fonts repository. The Reserved Font Name "Plex" applies, so do not edit or rename these files.
- **Space Grotesk:** Google Fonts ships only one variable file (`SpaceGrotesk[wght].ttf`). The four fixed weights were cut from it with the `fonttools` instancer at `wght` 300, 400, 500 and 600. This font has no Reserved Font Name, so modified copies are allowed. The SemiBold name table was set by hand, because the font's STAT table has no entry for 600: family "Space Grotesk SemiBold", PostScript name `SpaceGrotesk-SemiBold`.

Why fixed weights and not the variable file: they load the same way on Android and iOS, with no platform-specific variable-font code.

## Where the files are

- **App (all platforms):** `core/designsystem/src/commonMain/composeResources/font/`, named `ibm_plex_sans_arabic_{light,regular,medium,semi_bold}.ttf` and `space_grotesk_{light,regular,medium,semi_bold}.ttf`.
- **iOS widget and Live Activity:** `iosApp/FlowPulseWidgets/Fonts/`, with the original names (`IBMPlexSansArabic-Medium.ttf`, ...), listed in `iosApp/FlowPulseWidgets/Info.plist` under `UIAppFonts`. These are copies of the same files. **Keep both sets in sync** when a font changes.
- PostScript names used by the iOS code: `IBMPlexSansArabic-Light`, `-Regular`, `-Medium`, `-SemiBold` and `SpaceGrotesk-Light`, `-Regular`, `-Medium`, `-SemiBold`.

## In-app attribution

- Settings → **About** → **Font licenses** displays both copyright notices and the full SIL Open Font License 1.1 text (`shared/src/commonMain/kotlin/app/flowpulse/shared/FontLicenses.kt`), satisfying OFL 1.1 condition 2 inside distributed Android and iOS builds.
