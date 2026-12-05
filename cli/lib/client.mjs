import crypto from "node:crypto";
import fs from "node:fs";
import https from "node:https";
import os from "node:os";
import path from "node:path";
import {
  deriveSymmetricKey,
  generateX25519KeyPair,
  randomSecretB64,
  sealPayload,
  sha256B64Url,
} from "./crypto.mjs";
import {
  lanRuntimePath,
  loadLanIdentity,
  saveLanIdentity,
} from "./tls.mjs";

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

export function loadLanRuntime(env = process.env) {
  const file = lanRuntimePath(env);
  if (!fs.existsSync(file)) return null;
  try {
    const rt = JSON.parse(fs.readFileSync(file, "utf8"));
    if (!rt?.port || !rt?.localToken) return null;
    if (rt.pid) {
      try {
        process.kill(rt.pid, 0);
      } catch (err) {
        if (err?.code === "ESRCH") return null;
      }
    }
    return rt;
  } catch {
    return null;
  }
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

/** Sends an event to the running local LAN daemon over pinned loopback HTTPS. */
export async function sendLocalLanEvent(id, type, atEpochMs, env = process.env) {
  const rt = loadLanRuntime(env);
  const identity = loadLanIdentity(env);
  if (!rt || !identity?.tlsCertPem) return false;
  const payload = JSON.stringify({ id, type, atEpochMs });

  return new Promise((resolve) => {
    const req = https.request(
      {
        hostname: "127.0.0.1",
        port: rt.port,
        path: "/v1/lan/local-event",
        method: "POST",
        ca: identity.tlsCertPem,
        checkServerIdentity: (_host, cert) => {
          const actualFp = crypto.createHash("sha256").update(cert.raw).digest("base64url");
          return actualFp === rt.certSha256 ? undefined : new Error("LAN cert pin mismatch");
        },
        headers: {
          "content-type": "application/json",
          "content-length": Buffer.byteLength(payload),
          authorization: `Bearer ${rt.localToken}`,
        },
        timeout: 1_500,
      },
      (res) => {
        res.resume();
        resolve(res.statusCode >= 200 && res.statusCode < 300);
      },
    );
    req.on("timeout", () => {
      req.destroy();
      resolve(false);
    });
    req.on("error", () => resolve(false));
    req.end(payload);
  });
}

async function sendToCloudRelay(cfg, id, type, atEpochMs) {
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
}

/**
 * Fans out ONE `{id, type, atEpochMs}` event to both the running Same-Wi-Fi LAN daemon
 * and any paired Cloud Relay in parallel. Shared UUID ensures zero duplicate nudges.
 * Offline-safe when `quiet` is true (plan §8: CLI never blocks git commits).
 */
export async function sendEncryptedEvent(type, { quiet = false, env = process.env } = {}) {
  const cfg = loadConfig(env);
  const lanIdentity = loadLanIdentity(env);
  const hasLanDevices = Object.keys(lanIdentity?.devices || {}).length > 0;
  const rt = loadLanRuntime(env);

  if (!cfg && !hasLanDevices && !rt) {
    if (quiet) return false;
    throw new Error("Not paired yet. Run `flowpulse lan` on the same Wi-Fi or `flowpulse pair <code>`.");
  }

  try {
    const id = crypto.randomUUID();
    const atEpochMs = Date.now();
    const results = await Promise.all([
      rt ? sendLocalLanEvent(id, type, atEpochMs, env) : Promise.resolve(false),
      cfg ? sendToCloudRelay(cfg, id, type, atEpochMs).catch(() => false) : Promise.resolve(false),
    ]);
    return results.some(Boolean);
  } catch (err) {
    if (quiet) return false;
    throw err;
  }
}

export async function unpairDevice(env = process.env) {
  const cfg = loadConfig(env);
  const lanIdentity = loadLanIdentity(env);
  const hasLanDevices = Object.keys(lanIdentity?.devices || {}).length > 0;
  if (!cfg && !hasLanDevices) return false;

  await sendEncryptedEvent("unpair", { quiet: true, env });
  if (cfg) {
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
  }
  if (lanIdentity && hasLanDevices) {
    lanIdentity.devices = {};
    saveLanIdentity(lanIdentity, env);
  }
  return true;
}
