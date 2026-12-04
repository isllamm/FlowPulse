# FlowPulse Privacy Declarations & Beta Real-Device QA Checklist

## 1. Google Play Data Safety Form

- **Does your app collect or share any of the required user data types?** **No** (for offline Tier 0/1 usage; all hydration, ritual, calendar, and work-session records stay strictly on-device in SQLDelight + DataStore).
- **Optional Laptop Git Relay (Tier 2, opt-in):**
  - The relay server receives only a random pairing device token, an optional APNs/FCM push token (to wake the phone), and X25519 + ChaCha20-Poly1305 end-to-end encrypted workstation boundary events (`Commit`, `BuildWait`, `MeetingEnd`, `IdlePause`).
  - No accounts, emails, names, IP logs, repository names, or health/water records are ever sent to or stored by the relay.
  - Unpairing from either device deletes the token and encrypted pairing state.
- **Health Connect (`android.permission.health.WRITE_HYDRATION`):**
  - Opt-in toggle in Settings → Water.
  - Writes only water volumes logged by the user, with `clientRecordId` idempotency keys to prevent duplicates.
  - Rationale screen is registered on both `androidx.health.ACTION_SHOW_PERMISSIONS_RATIONALE` (Android 13 APK) and `android.intent.action.VIEW_PERMISSION_USAGE` with `START_VIEW_PERMISSION_USAGE` (Android 14+ `<activity-alias>`).
- **Analytics / Crash Reporting / Ads:** None bundled. Voluntary beta feedback uses the user's own email client (`mailto:feedback@flowpulse.app`) and includes anonymous 7-day nudge counts only when the user explicitly toggles them on.
- **Auto Backup Exclusions:** `backup_rules.xml` and `data_extraction_rules.xml` exclude `flowpulse.vault.xml` (AndroidKeyStore-sealed relay keys) and `permissions.xml` from cloud backup and device transfers.

## 2. Apple App Store Privacy Nutrition Label

- **Label:** **Data Not Collected** (`NSPrivacyTracking = false`, empty `NSPrivacyCollectedDataTypes`).
- **Required Reason APIs (`PrivacyInfo.xcprivacy` in both `iosApp` and `FlowPulseWidgets`):**
  - `NSPrivacyAccessedAPICategoryUserDefaults`: `CA92.1` (app preferences), `1C8F.1` (App Group `group.app.flowpulse` snapshot sync between app, Live Activity, and widget).
  - `NSPrivacyAccessedAPICategoryFileTimestamp`: `C617.1` (SQLite/DataStore container files).
- **Apple Health & EventKit:** Strictly on-device; localized permission descriptions exist in both English (`en.lproj/InfoPlist.strings`) and Arabic (`ar.lproj/InfoPlist.strings`).

## 3. Release Signing Checklist

- **Android (`prodRelease`):**
  - Never reuse the old development keystore from git history.
  - Generate a fresh upload keystore (`keystore.properties.example`) and configure either local `keystore.properties` (gitignored) or CI secrets (`FLOWPULSE_KEYSTORE_FILE`, `FLOWPULSE_KEYSTORE_PASSWORD`, `FLOWPULSE_KEY_ALIAS`, `FLOWPULSE_KEY_PASSWORD`).
  - Verify R8 mapping file generation at `androidApp/build/outputs/mapping/prodRelease/mapping.txt` and upload it to Play Console alongside the `.aab`.
- **iOS (TestFlight):**
  - Set `DEVELOPMENT_TEAM` in Xcode / signing config for both `iosApp` (`app.flowpulse`) and `FlowPulseWidgets` (`app.flowpulse.widgets`).
  - Confirm App Group `group.app.flowpulse` and Push Notifications capabilities are enabled on both provisioning profiles.

## 4. Real-Device Beta QA Checklist (Run Before Every Beta Cut)

| # | Scenario | Android (API 26–37) | iOS (17+) | Pass Criteria |
|---|---|---|---|---|
| 1 | **Locked-device `+250 ml`** | Tap `+250 ml` on Lock Screen notification or Glance widget while phone is locked and app is killed | Tap `+250 ml` on Live Activity / Lock Screen widget while phone is locked and app is killed | Total updates in `< 0.5 s`; opening app shows exact updated total without restart |
| 2 | **Health sync offline dedup** | Enable Health Connect sync, enable Airplane Mode, log 2 drinks, reconnect | Enable Apple Health sync, enable Airplane Mode, log 2 drinks, reconnect | Exactly 2 hydration records appear in Health app; undo removes the matching entry cleanly |
| 3 | **Live language switch** | Open Settings on Water tab → switch Arabic ↔ English | Open Settings on Water tab → switch Arabic ↔ English | Direction flips RTL ↔ LTR, fonts switch (`IBM Plex Sans Arabic` ↔ `Space Grotesk`), Settings sheet stays open on Water tab |
| 4 | **Work days & days off** | Set Sun–Thu work week (or enable "Today" day off) | Set Sun–Thu work week (or enable "Today" day off) | Zero nudges fire, Lock Screen glance hides, pace banner shows calm day-off state; water logging still works |
| 5 | **Snooze 15m & Pause** | Tap `Snooze 15m` / `Pause 1h` from notification and Flow screen | Tap `Snooze 15m` / `Pause 1h` from notification and Flow screen | Lock Screen shows `"Paused until HH:mm"`; snoozed kind shifts by 15 min without breaking daily cap (≤ 8/day) |
| 6 | **Calendar meeting deferral** | Create a busy calendar event overlapping a due nudge | Create a busy calendar event overlapping a due nudge | Nudge is suppressed during the meeting and shifts right after meeting end; editing the calendar event on iOS triggers immediate re-plan |
| 7 | **Ritual eyes-free player** | Start a ritual, tap backdrop, press system Back, verify haptics + chimes | Start a ritual, tap backdrop, verify haptics + chimes (and silent switch behavior) | Dock hides, taps do not bleed through, Back dismisses cleanly with fade-out, no audio crash |
| 8 | **Git CLI → closed phone push** | Pair laptop via QR, close app, run `git commit` | Pair laptop via QR, close app, run `git commit` | Encrypted push wakes phone in `< 2 s`; replaying the same event ID is dropped |
| 9 | **Battery & Accessibility** | Enable Battery Saver + 200% font scale + Reduce Motion | Enable Low Power Mode + 200% Dynamic Type + Reduce Motion & Transparency | Static matte surfaces, zero wave animation, no clipped text, `< 2%` battery over 8 h workday |
| 10 | **Health rationale & About** | Open Health Connect → FlowPulse privacy policy; test Settings → About → Font licenses & Send feedback | Open Settings → About → Font licenses & Send feedback | Rationale dialog displays cleanly; SIL OFL 1.1 text renders; `mailto:` omits nudge counts unless opted in |
