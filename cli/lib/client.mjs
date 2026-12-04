import crypto from "node:crypto";
import fs from "node:fs";
import os from "node:os";
import path from "node:path";
import {
  deriveSymmetricKey,
  generateX25519KeyPair,
  randomSecretB64,
  sealPayload,
  sha256B64Url,
} from "./crypto.mjs";

export const DEFAULT_RELAY_URL = process.env.FLOWPULSE_RELAY_URL || "http://localhost:8080";

export function configFilePath(env = process.env) {
  if (env.FLOWPULSE_CONFIG) return env.FLOWPULSE_CONFIG;
  const base = env.XDG_CONFIG_HOME || path.join(os.homedir(), ".config");
  return path.join(base, "flowpulse", "config.json");
}

export function loadConfig(env = process.env) {
  const file = configFilePath(env);
  if (!fs.existsSync(file)) return null;
  try {
    return JSON.parse(fs.readFileSync(file, "utf8"));
  } catch {
    return null;
  }
}

export function saveConfig(cfg, env = process.env) {
  const file = configFilePath(env);
  fs.mkdirSync(path.dirname(file), { recursive: true, mode: 0o700 });
  fs.writeFileSync(file, JSON.stringify(cfg, null, 2) + "\n", { mode: 0o600 });
}

export function deleteConfig(env = process.env) {
  const file = configFilePath(env);
  if (fs.existsSync(file)) fs.unlinkSync(file);
}

/** Accepts either an 8-char code (`7Q4K-29MX`) or a `flowpulse://pair?relay=...&code=...&pub=...` URI. */
export function parsePairTarget(input, explicitRelay) {
  if (input.startsWith("flowpulse://")) {
    const u = new URL(input);
    const code = u.searchParams.get("code") || "";
    const relay = explicitRelay || u.searchParams.get("relay") || DEFAULT_RELAY_URL;
    const expectedPhonePub = (u.searchParams.get("pub") || "").trim() || null;
    return { code: code.trim(), relayUrl: relay.replace(/\/+$/, ""), expectedPhonePub };
  }
  return {
    code: input.trim(),
    relayUrl: (explicitRelay || DEFAULT_RELAY_URL).replace(/\/+$/, ""),
    expectedPhonePub: null,
  };
}

function keysEqualConstantTime(a, b) {
  const bufA = Buffer.from(a, "utf8");
  const bufB = Buffer.from(b, "utf8");
  return bufA.length === bufB.length && crypto.timingSafeEqual(bufA, bufB);
}

export async function pairWithRelay(codeOrUri, explicitRelay, env = process.env) {
  const { code, relayUrl, expectedPhonePub } = parsePairTarget(codeOrUri, explicitRelay);
  if (!code) throw new Error("Missing pairing code");

  const { privateKey, publicKeyB64 } = generateX25519KeyPair();
  const cliSecret = randomSecretB64();
  const cliAuthHash = sha256B64Url(cliSecret);

  const res = await fetch(`${relayUrl}/v1/pairings/${encodeURIComponent(code)}/complete`, {
    method: "POST",
    headers: { "content-type": "application/json" },
    body: JSON.stringify({ cliPublicKey: publicKeyB64, cliAuthHash }),
    signal: AbortSignal.timeout(8_000),
  });
  if (!res.ok) {
    throw new Error(`Pairing failed (${res.status}): invalid or expired code`);
  }
  const { deviceToken, phonePublicKey } = await res.json();
  if (expectedPhonePub && !keysEqualConstantTime(phonePublicKey || "", expectedPhonePub)) {
    throw new Error("Pairing aborted: relay phone public key does not match QR pin");
  }
  const symKey = deriveSymmetricKey(privateKey, phonePublicKey, phonePublicKey, publicKeyB64);

  const cfg = {
    version: 1,
    relayUrl,
    deviceToken,
    cliSecret,
    symmetricKey: symKey.toString("base64url"),
    pairedAt: new Date().toISOString(),
  };
  saveConfig(cfg, env);
  return cfg;
}

/**
 * Encrypts `{id, type, atEpochMs}` and posts it to the relay with `Bearer <cliSecret>`.
 * Offline-safe: never throws when `quiet` is true (plan §8: CLI never blocks git commits).
 */
export async function sendEncryptedEvent(type, { quiet = false, env = process.env } = {}) {
  const cfg = loadConfig(env);
  if (!cfg) {
    if (quiet) return false;
    throw new Error("Not paired yet. Run `flowpulse pair <code>` first.");
  }

  try {
    const id = crypto.randomUUID();
    const atEpochMs = Date.now();
    const symKey = Buffer.from(cfg.symmetricKey, "base64url");
    const inner = JSON.stringify({ id, type, atEpochMs });
    const { nonce, ciphertext } = sealPayload(symKey, inner, cfg.deviceToken);

    const headers = { "content-type": "application/json" };
    if (cfg.cliSecret) {
      headers.authorization = `Bearer ${cfg.cliSecret}`;
    }

    const res = await fetch(`${cfg.relayUrl}/v1/events`, {
      method: "POST",
      headers,
      body: JSON.stringify({
        deviceToken: cfg.deviceToken,
        id,
        sentAtEpochMs: atEpochMs,
        nonce,
        ciphertext,
      }),
      signal: AbortSignal.timeout(2_500),
    });
    return res.ok;
  } catch (err) {
    if (quiet) return false;
    throw err;
  }
}

export async function unpairDevice(env = process.env) {
  const cfg = loadConfig(env);
  if (!cfg) return false;
  // Notify the phone via an E2E-encrypted unpair event, then delete the token on the relay.
  await sendEncryptedEvent("unpair", { quiet: true, env });
  try {
    await fetch(`${cfg.relayUrl}/v1/devices/${encodeURIComponent(cfg.deviceToken)}`, {
      method: "DELETE",
      headers: { authorization: `Bearer ${cfg.cliSecret}` },
      signal: AbortSignal.timeout(4_000),
    });
  } catch {
    // Offline unpair still wipes local credentials.
  }
  deleteConfig(env);
  return true;
}
