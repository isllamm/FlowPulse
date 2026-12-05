import crypto from "node:crypto";
import fs from "node:fs";
import https from "node:https";
import {
  deriveSymmetricKey,
  randomSecretB64,
  sealPayload,
  sha256B64Url,
} from "./crypto.mjs";
import { startMdnsResponder } from "./mdns.mjs";
import {
  lanRuntimePath,
  listLanIpv4Addresses,
  loadOrCreateLanIdentity,
  saveLanIdentity,
} from "./tls.mjs";

export const DEFAULT_LAN_PORT = Number(process.env.FLOWPULSE_LAN_PORT || 8741);
const MAX_BODY_BYTES = 16 * 1024;
const EVENT_TTL_MS = 2 * 60 * 1000;
const MAX_QUEUE_PER_DEVICE = 64;
const MAX_WAIT_MS = 25_000;

function timingSafeEqualStr(a, b) {
  const bufA = Buffer.from(a || "", "utf8");
  const bufB = Buffer.from(b || "", "utf8");
  return bufA.length === bufB.length && crypto.timingSafeEqual(bufA, bufB);
}

function readJsonBody(req) {
  return new Promise((resolve, reject) => {
    const chunks = [];
    let size = 0;
    req.on("data", (chunk) => {
      size += chunk.length;
      if (size > MAX_BODY_BYTES) {
        reject(Object.assign(new Error("Payload too large"), { statusCode: 413 }));
        req.destroy();
        return;
      }
      chunks.push(chunk);
    });
    req.on("end", () => {
      try {
        resolve(JSON.parse(Buffer.concat(chunks).toString("utf8") || "{}"));
      } catch {
        reject(Object.assign(new Error("Invalid JSON"), { statusCode: 400 }));
      }
    });
    req.on("error", reject);
  });
}

function sendJson(res, status, data) {
  const body = JSON.stringify(data);
  res.writeHead(status, {
    "content-type": "application/json",
    "content-length": Buffer.byteLength(body),
  });
  res.end(body);
}

function bearerToken(req) {
  const auth = req.headers.authorization || "";
  if (!auth.startsWith("Bearer ")) return null;
  return auth.slice(7).trim() || null;
}

/**
 * Starts the laptop's local HTTPS + HTTP long-polling LAN daemon (`flowpulse lan`)
 * with mDNS discovery and E2E ChaCha20-Poly1305 encryption.
 */
export async function startLanServer({
  port = DEFAULT_LAN_PORT,
  host = "0.0.0.0",
  enableMdns = true,
  env = process.env,
} = {}) {
  const identity = loadOrCreateLanIdentity(env);
  const localToken = randomSecretB64();
  const cliPrivateKey = crypto.createPrivateKey(identity.cliPrivateKeyPem);

  /** @type {Map<string, Array<{ seq: number, id: string, sentAtEpochMs: number, nonce: string, ciphertext: string }>>} */
  const queues = new Map();
  /** @type {Map<string, Set<() => void>>} */
  const waiters = new Map();
  let seqCounter = 0;

  function pruneQueue(deviceToken, nowMs) {
    const list = queues.get(deviceToken) || [];
    const fresh = list.filter((e) => nowMs - e.sentAtEpochMs <= EVENT_TTL_MS);
    while (fresh.length > MAX_QUEUE_PER_DEVICE) fresh.shift();
    queues.set(deviceToken, fresh);
    return fresh;
  }

  function notifyWaiters(deviceToken) {
    const set = waiters.get(deviceToken);
    if (!set) return;
    for (const wake of [...set]) wake();
  }

  function deliverLocalEvent({ id, type, atEpochMs }) {
    const nowMs = Date.now();
    const deviceTokens = Object.keys(identity.devices || {});
    let delivered = 0;
    for (const deviceToken of deviceTokens) {
      const dev = identity.devices[deviceToken];
      if (!dev?.symmetricKey) continue;
      const symKey = Buffer.from(dev.symmetricKey, "base64url");
      const inner = JSON.stringify({ id, type, atEpochMs });
      const { nonce, ciphertext } = sealPayload(symKey, inner, deviceToken);
      const list = pruneQueue(deviceToken, nowMs);
      list.push({
        seq: ++seqCounter,
        id,
        sentAtEpochMs: atEpochMs,
        nonce,
        ciphertext,
      });
      if (list.length > MAX_QUEUE_PER_DEVICE) list.shift();
      queues.set(deviceToken, list);
      notifyWaiters(deviceToken);
      delivered++;
    }
    return delivered;
  }

  const server = https.createServer(
    {
      key: identity.tlsKeyPem,
      cert: identity.tlsCertPem,
    },
    async (req, res) => {
      try {
        const url = new URL(req.url || "/", "https://localhost");
        const pathname = url.pathname;

        if (req.method === "GET" && pathname === "/health") {
          return sendJson(res, 200, {
            ok: true,
            mode: "lan",
            peerId: identity.peerId,
            hostName: identity.hostName,
            port: server.address()?.port || port,
            pairedCount: Object.keys(identity.devices || {}).length,
          });
        }

        if (req.method === "POST" && pathname === "/v1/lan/pair") {
          const body = await readJsonBody(req);
          const phonePublicKey = typeof body.phonePublicKey === "string" ? body.phonePublicKey.trim() : "";
          const deviceAuthHash = typeof body.deviceAuthHash === "string" ? body.deviceAuthHash.trim() : "";
          if (!phonePublicKey || !deviceAuthHash) {
            return sendJson(res, 400, { error: "Missing phonePublicKey or deviceAuthHash" });
          }

          let symKey;
          try {
            symKey = deriveSymmetricKey(cliPrivateKey, phonePublicKey, phonePublicKey, identity.cliPublicKeyB64);
          } catch {
            return sendJson(res, 400, { error: "Invalid phone X25519 key" });
          }

          const deviceToken = `fp_lan_${crypto.randomBytes(16).toString("hex")}`;
          identity.devices[deviceToken] = {
            deviceAuthHash,
            symmetricKey: symKey.toString("base64url"),
            pairedAt: new Date().toISOString(),
          };
          saveLanIdentity(identity, env);
          queues.set(deviceToken, []);

          return sendJson(res, 201, {
            deviceToken,
            cliPublicKey: identity.cliPublicKeyB64,
            peerId: identity.peerId,
            hostName: identity.hostName,
          });
        }

        if (req.method === "POST" && pathname === "/v1/lan/local-event") {
          const remote = req.socket?.remoteAddress || "";
          const isLoopback = remote === "127.0.0.1" || remote === "::1" || remote === "::ffff:127.0.0.1";
          if (!isLoopback) {
            return sendJson(res, 403, { error: "Forbidden" });
          }
          const secret = bearerToken(req);
          if (!secret || !timingSafeEqualStr(secret, localToken)) {
            return sendJson(res, 401, { error: "Unauthorized" });
          }
          const body = await readJsonBody(req);
          const id = typeof body.id === "string" && body.id ? body.id : crypto.randomUUID();
          const type = typeof body.type === "string" ? body.type : "";
          const atEpochMs = typeof body.atEpochMs === "number" ? body.atEpochMs : Date.now();
          if (!type) return sendJson(res, 400, { error: "Missing type" });

          const delivered = deliverLocalEvent({ id, type, atEpochMs });
          return sendJson(res, 202, { accepted: true, delivered });
        }

        if (req.method === "GET" && pathname === "/v1/events") {
          const deviceToken = (url.searchParams.get("deviceToken") || "").trim();
          const after = Number(url.searchParams.get("after") || 0) || 0;
          const waitMsRaw = Number(url.searchParams.get("waitMs") || 0) || 0;
          const waitMs = Math.max(0, Math.min(waitMsRaw, MAX_WAIT_MS));
          const dev = identity.devices?.[deviceToken];
          if (!dev) return sendJson(res, 404, { error: "Unknown device" });

          const secret = bearerToken(req);
          if (!secret || !timingSafeEqualStr(sha256B64Url(secret), dev.deviceAuthHash)) {
            return sendJson(res, 401, { error: "Unauthorized" });
          }

          const matching = () => pruneQueue(deviceToken, Date.now()).filter((e) => e.seq > after);
          const immediate = matching();
          if (immediate.length > 0 || waitMs === 0) {
            return sendJson(res, 200, { events: immediate });
          }

          await new Promise((resolve) => {
            let done = false;
            const finish = () => {
              if (done) return;
              done = true;
              clearTimeout(timer);
              waiters.get(deviceToken)?.delete(finish);
              resolve();
            };
            const timer = setTimeout(finish, waitMs);
            if (!waiters.has(deviceToken)) waiters.set(deviceToken, new Set());
            waiters.get(deviceToken).add(finish);
            req.on("close", finish);
          });

          if (res.writableEnded) return;
          return sendJson(res, 200, { events: matching() });
        }

        if (req.method === "DELETE" && pathname.startsWith("/v1/devices/")) {
          const deviceToken = decodeURIComponent(pathname.slice("/v1/devices/".length));
          const dev = identity.devices?.[deviceToken];
          if (!dev) return sendJson(res, 404, { error: "Unknown device" });
          const secret = bearerToken(req);
          if (!secret || !timingSafeEqualStr(sha256B64Url(secret), dev.deviceAuthHash)) {
            return sendJson(res, 401, { error: "Unauthorized" });
          }
          delete identity.devices[deviceToken];
          queues.delete(deviceToken);
          notifyWaiters(deviceToken);
          saveLanIdentity(identity, env);
          res.writeHead(204);
          return res.end();
        }

        return sendJson(res, 404, { error: "Not found" });
      } catch (err) {
        const status = err?.statusCode || 500;
        if (!res.headersSent) sendJson(res, status, { error: err?.message || "Server error" });
      }
    },
  );

  await new Promise((resolve, reject) => {
    server.once("error", reject);
    server.listen(port, host, resolve);
  });

  const actualPort = server.address().port;
  const runtimeInfo = {
    pid: process.pid,
    port: actualPort,
    localToken,
    certSha256: identity.certSha256,
    peerId: identity.peerId,
    hostName: identity.hostName,
    hostAddress: listLanIpv4Addresses()[0] || "127.0.0.1",
    startedAt: new Date().toISOString(),
  };

  const rtPath = lanRuntimePath(env);
  fs.mkdirSync(new URL(".", `file://${rtPath}`).pathname, { recursive: true, mode: 0o700 });
  fs.writeFileSync(rtPath, JSON.stringify(runtimeInfo, null, 2) + "\n", { mode: 0o600 });

  const mdns = enableMdns
    ? startMdnsResponder({
        peerId: identity.peerId,
        hostName: identity.hostName,
        port: actualPort,
        certSha256: identity.certSha256,
        publicKeyB64: identity.cliPublicKeyB64,
      })
    : { stop() {} };

  return {
    port: actualPort,
    identity,
    localToken,
    runtimeInfo,
    deliverLocalEvent,
    async stop() {
      mdns.stop();
      for (const set of waiters.values()) {
        for (const wake of [...set]) wake();
      }
      waiters.clear();
      try {
        const cur = fs.existsSync(rtPath) ? JSON.parse(fs.readFileSync(rtPath, "utf8")) : null;
        if (cur?.pid === process.pid) fs.unlinkSync(rtPath);
      } catch {
        // Ignore cleanup failure
      }
      await new Promise((resolve) => server.close(resolve));
    },
  };
}
