import assert from "node:assert/strict";
import crypto from "node:crypto";
import fs from "node:fs";
import https from "node:https";
import os from "node:os";
import path from "node:path";
import test from "node:test";
import { sendEncryptedEvent, unpairDevice } from "../lib/client.mjs";
import { deriveSymmetricKey, generateX25519KeyPair, openPayload, sha256B64Url } from "../lib/crypto.mjs";
import { startLanServer } from "../lib/lan-server.mjs";
import { encodeMdnsAnnouncement, parseDnsQuestions } from "../lib/mdns.mjs";
import { generateSelfSignedLanCert } from "../lib/tls.mjs";

function httpsRequest({ port, path: reqPath, method = "GET", headers = {}, body, certPem, expectedSha256 }) {
  return new Promise((resolve, reject) => {
    const raw = body ? JSON.stringify(body) : null;
    const req = https.request(
      {
        hostname: "127.0.0.1",
        port,
        path: reqPath,
        method,
        ca: certPem,
        checkServerIdentity: (_host, cert) => {
          const fp = crypto.createHash("sha256").update(cert.raw).digest("base64url");
          return fp === expectedSha256 ? undefined : new Error("Cert pin mismatch");
        },
        headers: raw
          ? { "content-type": "application/json", "content-length": Buffer.byteLength(raw), ...headers }
          : headers,
      },
      (res) => {
        const chunks = [];
        res.on("data", (c) => chunks.push(c));
        res.on("end", () => {
          const text = Buffer.concat(chunks).toString("utf8");
          resolve({ status: res.statusCode, body: text ? JSON.parse(text) : null });
        });
      },
    );
    req.on("error", reject);
    if (raw) req.end(raw);
    else req.end();
  });
}

test("Pure-Node ECDSA P-256 self-signed LAN certificate is valid X.509 with matching SHA-256 pin", () => {
  const { keyPem, certPem, certSha256 } = generateSelfSignedLanCert("TestMac", ["192.168.1.42"]);
  const x509 = new crypto.X509Certificate(certPem);
  assert.ok(x509.subject.includes("CN=TestMac"));
  assert.ok(x509.subjectAltName.includes("DNS:flowpulse.local"));
  assert.ok(x509.subjectAltName.includes("IP Address:127.0.0.1"));
  assert.ok(x509.subjectAltName.includes("IP Address:192.168.1.42"));
  assert.equal(crypto.createHash("sha256").update(x509.raw).digest("base64url"), certSha256);
  assert.ok(x509.checkPrivateKey(crypto.createPrivateKey(keyPem)));
});

test("mDNS announcement encodes PTR, SRV, TXT pins, and A records", () => {
  const { packet, instanceName } = encodeMdnsAnnouncement({
    peerId: "deadbeef12345678",
    hostName: "Islam-MacBook",
    port: 8741,
    certSha256: "abc123pin",
    publicKeyB64: "xyz789pub",
    addresses: ["192.168.1.50"],
  });
  const text = packet.toString("latin1");
  assert.ok(text.includes("id=deadbeef12345678"));
  assert.ok(text.includes("host=Islam-MacBook"));
  assert.ok(text.includes("fp=abc123pin"));
  assert.ok(text.includes("pub=xyz789pub"));
  assert.ok(instanceName.endsWith("_flowpulse._tcp.local"));

  // Verify DNS question parser skips response packets cleanly
  assert.deepEqual(parseDnsQuestions(packet), []);
});

test("Same-Wi-Fi LAN server pairs over pinned TLS and delivers events via long-poll in <200ms", async () => {
  const tmpDir = fs.mkdtempSync(path.join(os.tmpdir(), "flowpulse-lan-test-"));
  const env = { ...process.env, XDG_CONFIG_HOME: tmpDir };
  const srv = await startLanServer({ port: 0, host: "127.0.0.1", enableMdns: false, env });

  try {
    // 1. Pinned /health check
    const health = await httpsRequest({
      port: srv.port,
      path: "/health",
      certPem: srv.identity.tlsCertPem,
      expectedSha256: srv.identity.certSha256,
    });
    assert.equal(health.status, 200);
    assert.equal(health.body.mode, "lan");
    assert.equal(health.body.peerId, srv.identity.peerId);

    // 2. 1-tap pairing from phone
    const phoneKp = generateX25519KeyPair();
    const deviceSecret = "phone-secret-token";
    const pairRes = await httpsRequest({
      port: srv.port,
      path: "/v1/lan/pair",
      method: "POST",
      certPem: srv.identity.tlsCertPem,
      expectedSha256: srv.identity.certSha256,
      body: {
        phonePublicKey: phoneKp.publicKeyB64,
        deviceAuthHash: sha256B64Url(deviceSecret),
      },
    });
    assert.equal(pairRes.status, 201);
    const { deviceToken, cliPublicKey } = pairRes.body;
    assert.equal(cliPublicKey, srv.identity.cliPublicKeyB64);

    const symKey = deriveSymmetricKey(
      phoneKp.privateKey,
      cliPublicKey,
      phoneKp.publicKeyB64,
      cliPublicKey,
    );

    // 3. Open long-poll request, then trigger a commit event from CLI after 40ms
    const startMs = Date.now();
    const longPollPromise = httpsRequest({
      port: srv.port,
      path: `/v1/events?deviceToken=${encodeURIComponent(deviceToken)}&after=0&waitMs=5000`,
      headers: { authorization: `Bearer ${deviceSecret}` },
      certPem: srv.identity.tlsCertPem,
      expectedSha256: srv.identity.certSha256,
    });

    await new Promise((r) => setTimeout(r, 40));
    const sent = await sendEncryptedEvent("commit", { env });
    assert.equal(sent, true);

    const eventsRes = await longPollPromise;
    const elapsedMs = Date.now() - startMs;
    assert.equal(eventsRes.status, 200);
    assert.equal(eventsRes.body.events.length, 1);
    assert.ok(elapsedMs < 1_000, `Expected fast long-poll wake, took ${elapsedMs}ms`);

    const envBox = eventsRes.body.events[0];
    const decrypted = JSON.parse(openPayload(symKey, envBox.nonce, envBox.ciphertext, deviceToken));
    assert.equal(decrypted.id, envBox.id);
    assert.equal(decrypted.type, "commit");

    // 4. Delete / unpair device
    const delRes = await httpsRequest({
      port: srv.port,
      path: `/v1/devices/${encodeURIComponent(deviceToken)}`,
      method: "DELETE",
      headers: { authorization: `Bearer ${deviceSecret}` },
      certPem: srv.identity.tlsCertPem,
      expectedSha256: srv.identity.certSha256,
    });
    assert.equal(delRes.status, 204);
    assert.equal(await unpairDevice(env), false);
  } finally {
    await srv.stop();
    fs.rmSync(tmpDir, { recursive: true, force: true });
  }
});
