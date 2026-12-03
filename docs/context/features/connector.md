# Feature Context: `:feature:connector` (Tier 2 Git CLI Pairing & Simulator)

> Parent context: [docs/context/README.md](../README.md)

## 1. Purpose & User Story
Laptop pairing and signal simulator screen (`ConnectDest`, Dock tab 4). Lets the user configure a push relay URL, generate a 10-minute pairing code + ISO 18004 QR code for X25519 / ChaCha20-Poly1305 E2E pairing with `flowpulse-cli`, inspect paired status & install git hooks, unpair, or simulate workstation signals (`git commit`, `Build started`, `Meeting starts`, `Meeting ends`) without a laptop; previews upcoming Tier 3 integrations.

## 2. Files
- `feature/connector/src/commonMain/kotlin/app/flowpulse/feature/connector/Connector.kt` (contract, store, Koin module, route, screen)
- `feature/connector/src/commonMain/kotlin/app/flowpulse/feature/connector/QrEncoder.kt` (pure-Kotlin ISO/IEC 18004 Byte-mode ECC-L QR encoder, even versions `2, 4, 6, 8, 10`, up to `271` UTF-8 bytes)
- `feature/connector/src/commonMain/composeResources/values/strings.xml` & `values-ar/strings.xml` (27 keys each, 100% parity)
- `feature/connector/src/commonTest/kotlin/app/flowpulse/feature/connector/ConnectorStoreTest.kt`

## 3. MVI Contract (`Connector.kt`)
- **Supporting Types:** `DEFAULT_RELAY_URL = "http://localhost:8080"`; `enum class SimulatedEvent { Commit, Build, MeetingStart, MeetingEnd }`; domain `ConnectorStatus` (`Disconnected`, `WaitingForLaptop`, `Paired`, `Error`) & `ConnectorError` (`NetworkUnavailable`, `PairingExpired`, `RelayRejected`).
- **`@Immutable data class ConnectorUiState`:** `relayUrl: String = DEFAULT_RELAY_URL`, `status: ConnectorStatus = Disconnected`, `isStarting: Boolean = false`.
- **`ConnectorIntent`:** `SetRelayUrl(url)`, `StartPairing`, `Unpair`, `Simulate(event)`.
- **Effects:** None (errors flow via `ConnectorStatus.Error`).

## 4. Store Logic & DI (`Connector.kt`)
- **Injected (`viewModelOf(::ConnectorStore)`):** `ObserveConnectorStatusUseCase`, `StartPairingUseCase`, `UnpairConnectorUseCase` (backed by singleton `GitRelayConnector`), `SendSignalUseCase` (`InAppSignalSource`), `TimeSource`.
- **State Derivation:** Combines `editedRelayUrl`, `observeStatus()`, and `starting` (`WhileSubscribed(5_000)`), using `status.relayUrl` when `Paired` or `WaitingForLaptop`.
- **Intents:** `StartPairing` sets `starting = true` around `startPairing(editedRelayUrl.value)`; `Unpair` cancels relay polling, wipes `SecretVault`, and sends best-effort `DELETE /v1/devices/{token}`; `Simulate` emits `WorkstationSignal` into `InAppSignalSource`.

## 5. Screen Composition (`Connector.kt`)
Top-to-bottom inside `ConnectorRoute` -> `ConnectorScreen`:
1. `ScreenHeader` + `IllustrationKind.Connect`.
2. Pairing `SurfaceCard` branching on `state.status`:
   - `Disconnected` / `Error`: optional error text (`c.due`), LTR `OutlinedTextField` for `relayUrl`, `PrimaryButton(pair_generate)`.
   - `WaitingForLaptop`: `120.dp` `PairingQr` + LTR monospace code + `pair_expires`, LTR `TerminalSnippet` (`$ npx flowpulse-cli pair <code> --relay <url>`), spinner + `GhostButton(pair_cancel -> Unpair)`.
   - `Paired`: `StatusChip` (`tokenPreview`), `TerminalSnippet` (`$ npx flowpulse-cli hooks install --global`), `GhostButton(unpair)`.
3. Simulator `SurfaceCard`: `FlowRow` of 4 `GhostButton`s (`Commit`, `Build`, `MeetingStart`, `MeetingEnd`).
4. "Coming later" section: 2 dimmed `LaterRow`s (`alpha = 0.6f`).

## 6. Navigation & Cross-Feature Integration
- **Entry:** Dock tab 4 (`ConnectDest`).
- **Cross-feature:** Both decrypted `GitRelayConnector` events and `Simulate` events feed `ObserveFlowStateUseCase`, updating `FlowStore`, Lock Screen `GlanceSurface`s, and `TrackWorkSessionUseCase` (Insights).

## 7. Tests & Known Issues
- **Fixed (iOS Keychain):** `IosKeychainVault` bridged a Kotlin `Map` into Keychain queries, so iOS silently saved nothing. After pairing, event polling stopped at once (no keys) and pairing was lost on restart. Queries are now real `CFDictionary`s. Checked end to end on the iOS simulator: CLI `send commit` / `send build` open a break, and pairing survives a restart.
- **Tests (`ConnectorStoreTest.kt`, 3 tests):** pairing/unpair lifecycle, simulated commit, QR Version 8 finder patterns. *Gaps:* other `Simulate` events, `Error`/`Paired` URL resolution, `isStarting`, QR decode round-trip & >271-byte overflow.
- **Known Issues:**
  1. **[P0 Crash]** `QrEncoder.encode` throws `IllegalArgumentException` inside composition if `qrPayload` exceeds `271` UTF-8 bytes (long custom `relayUrl`, `QrEncoder.kt#L54-L65`).
  2. **[Device Default]** `DEFAULT_RELAY_URL = "http://localhost:8080"` fails on physical devices without `adb reverse` (`Connector.kt#L83`).
  3. **[State]** Custom `relayUrl` resets to `localhost` after app restart + `Unpair` or `Error` (`Connector.kt#L109-L119`).
  4. **[UX]** `Simulate` buttons give no visual feedback on Connect; `isStarting` has no disabled/loading UI; `TerminalSnippet` is not selectable/copyable; `pair_expires` never counts down.
  5. **[RTL/Contrast]** Whole-field `LayoutDirection.Ltr` wrapper left-aligns the Arabic label (`Connector.kt#L189-L198`); `LaterRow` `.alpha(0.6f)` reduces contrast below WCAG 4.5:1.
