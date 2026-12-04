import assert from "node:assert/strict";
import { execFileSync, spawnSync } from "node:child_process";
import fs from "node:fs";
import http from "node:http";
import os from "node:os";
import path from "node:path";
import test from "node:test";
import { fileURLToPath } from "node:url";
import { pairWithRelay, sendEncryptedEvent, unpairDevice } from "../lib/client.mjs";
import { deriveSymmetricKey, generateX25519KeyPair, openPayload } from "../lib/crypto.mjs";
import { installGitHooks, uninstallGitHooks } from "../lib/hooks.mjs";

const CLI_BIN = fileURLToPath(new URL("../bin/flowpulse.mjs", import.meta.url));

test("E2E pairing, ChaCha20-Poly1305 encryption, wait wrapper, git hook <50ms, and unpair", async () => {
  const tmpDir = fs.mkdtempSync(path.join(os.tmpdir(), "flowpulse-cli-test-"));
  const cfgPath = path.join(tmpDir, "config.json");
  const env = { ...process.env, FLOWPULSE_CONFIG: cfgPath };

  // Simulated phone X25519 key pair + mini relay HTTP server
  const phone = generateX25519KeyPair();
  let capturedCliPub = null;
  let capturedCliAuthHash = null;
  const receivedEvents = [];
  let deletedAuth = null;

  const server = http.createServer(async (req, res) => {
    const chunks = [];
    for await (const c of req) chunks.push(c);
    const body = chunks.length ? JSON.parse(Buffer.concat(chunks).toString("utf8")) : {};

    if (req.method === "POST" && req.url === "/v1/pairings/7Q4K-29MX/complete") {
      capturedCliPub = body.cliPublicKey;
      capturedCliAuthHash = body.cliAuthHash;
      res.writeHead(200, { "content-type": "application/json" });
      res.end(JSON.stringify({ deviceToken: "fp_tok_test99", phonePublicKey: phone.publicKeyB64 }));
      return;
    }
    if (req.method === "POST" && req.url === "/v1/events") {
      assert.ok(req.headers.authorization?.startsWith("Bearer "), "POST /v1/events must include Bearer cliSecret");
      receivedEvents.push(body);
      res.writeHead(202, { "content-type": "application/json" });
      res.end(JSON.stringify({ accepted: true }));
      return;
    }
    if (req.method === "DELETE" && req.url === "/v1/devices/fp_tok_test99") {
      deletedAuth = req.headers.authorization;
      res.writeHead(204);
      res.end();
      return;
    }
    res.writeHead(404);
    res.end();
  });

  await new Promise((r) => server.listen(0, "127.0.0.1", r));
  const port = server.address().port;
  const relayUrl = `http://127.0.0.1:${port}`;

  try {
    // 0. QR pub pin mismatch aborts pairing before deriving a key
    const badUri = `flowpulse://pair?relay=${encodeURIComponent(relayUrl)}&code=7Q4K-29MX&pub=wrong_pinned_pub`;
    await assert.rejects(() => pairWithRelay(badUri, undefined, env), /does not match QR pin/);

    // 1. Pair with valid QR pub pin
    const validUri = `flowpulse://pair?relay=${encodeURIComponent(relayUrl)}&code=7Q4K-29MX&pub=${encodeURIComponent(phone.publicKeyB64)}`;
    const cfg = await pairWithRelay(validUri, undefined, env);
    assert.equal(cfg.deviceToken, "fp_tok_test99");
    assert.ok(capturedCliPub);
    assert.ok(capturedCliAuthHash);

    // 2. Send commit event and verify phone derives identical E2E key & decrypts
    const sent = await sendEncryptedEvent("commit", { env });
    assert.equal(sent, true);
    assert.equal(receivedEvents.length, 1);

    const phoneSymKey = deriveSymmetricKey(phone.privateKey, capturedCliPub, phone.publicKeyB64, capturedCliPub);
    assert.equal(phoneSymKey.toString("base64url"), cfg.symmetricKey);
    const env0 = receivedEvents[0];
    const decrypted = JSON.parse(openPayload(phoneSymKey, env0.nonce, env0.ciphertext, "fp_tok_test99"));
    assert.equal(decrypted.type, "commit");
    assert.equal(decrypted.id, env0.id);

    // 3. Offline resilience: dead port exits cleanly when quiet = true
    const offlineEnv = { ...env, FLOWPULSE_CONFIG: path.join(tmpDir, "offline.json") };
    fs.writeFileSync(
      offlineEnv.FLOWPULSE_CONFIG,
      JSON.stringify({ ...cfg, relayUrl: "http://127.0.0.1:1" }),
    );
    assert.equal(await sendEncryptedEvent("commit", { quiet: true, env: offlineEnv }), false);

    // 4. Local git hook installation + < 50 ms non-blocking execution
    const repoDir = path.join(tmpDir, "repo");
    fs.mkdirSync(repoDir);
    execFileSync("git", ["init"], { cwd: repoDir });
    const { installed } = installGitHooks({
      global: false,
      prePush: true,
      cliEntryPath: CLI_BIN,
      cwd: repoDir,
      env,
    });
    assert.equal(installed.length, 2);

    const t0 = performance.now();
    execFileSync("/bin/sh", [installed[0]], { cwd: repoDir, env });
    const elapsedMs = performance.now() - t0;
    assert.ok(elapsedMs < 50, `Hook must exit in < 50 ms, took ${elapsedMs.toFixed(1)} ms`);

    uninstallGitHooks({ global: false, cwd: repoDir, env });
    assert.equal(fs.existsSync(installed[0]), false);

    // 4b. Global git hooks chain to repo-local hook and uninstall cleans up core.hooksPath
    const isolatedHome = path.join(tmpDir, "home");
    const globalGitCfg = path.join(tmpDir, "gitconfig");
    fs.mkdirSync(isolatedHome, { recursive: true });
    fs.writeFileSync(globalGitCfg, "");
    const globalEnv = {
      ...env,
      HOME: isolatedHome,
      XDG_CONFIG_HOME: path.join(isolatedHome, ".config"),
      GIT_CONFIG_GLOBAL: globalGitCfg,
    };
    const localMarker = path.join(tmpDir, "local-hook-ran.txt");
    const localHookPath = path.join(repoDir, ".git", "hooks", "post-commit");
    fs.writeFileSync(localHookPath, `#!/bin/sh\necho ok > "${localMarker}"\n`, { mode: 0o755 });
    fs.chmodSync(localHookPath, 0o755);

    const { dir: globalDir, installed: globalInstalled } = installGitHooks({
      global: true,
      cliEntryPath: CLI_BIN,
      cwd: repoDir,
      env: globalEnv,
    });
    execFileSync("/bin/sh", [globalInstalled[0]], { cwd: repoDir, env: globalEnv });
    assert.equal(fs.readFileSync(localMarker, "utf8").trim(), "ok", "Global hook must chain to repo-local hook");

    uninstallGitHooks({ global: true, cwd: repoDir, env: globalEnv });
    assert.equal(fs.existsSync(globalDir), false, "Managed global hooks dir should be removed when empty");
    assert.throws(() => execFileSync("git", ["config", "--global", "--get", "core.hooksPath"], { cwd: repoDir, env: globalEnv }));

    // 5. `flowpulse wait -- node -e "process.exit(7)"` forwards exit code
    const waitRun = spawnSync(process.execPath, [CLI_BIN, "wait", "--", process.execPath, "-e", "process.exit(7)"], {
      env,
    });
    assert.equal(waitRun.status, 7);

    // 6. Unpair sends encrypted unpair + authenticated DELETE and removes config
    assert.equal(await unpairDevice(env), true);
    assert.ok(deletedAuth?.startsWith("Bearer "));
    assert.equal(fs.existsSync(cfgPath), false);
  } finally {
    server.close();
    fs.rmSync(tmpDir, { recursive: true, force: true });
  }
});
