#!/usr/bin/env node
import { spawn } from "node:child_process";
import fs from "node:fs";
import { fileURLToPath } from "node:url";
import { loadConfig, loadLanRuntime, pairWithRelay, sendEncryptedEvent, unpairDevice } from "../lib/client.mjs";
import { installGitHooks, uninstallGitHooks } from "../lib/hooks.mjs";
import { DEFAULT_LAN_PORT, startLanServer } from "../lib/lan-server.mjs";
import { lanRuntimePath, loadLanIdentity } from "../lib/tls.mjs";

const CLI_PATH = fileURLToPath(import.meta.url);
const EVENT_ALIASES = {
  commit: "commit",
  build: "build",
  "build-wait": "build",
  idle: "idle",
  "meeting-start": "meeting_start",
  "meeting-end": "meeting_end",
};

function flagValue(args, name) {
  const idx = args.indexOf(name);
  return idx >= 0 && idx + 1 < args.length ? args[idx + 1] : undefined;
}

function spawnBackgroundSend(eventType) {
  try {
    const child = spawn(process.execPath, [CLI_PATH, "send", eventType, "--quiet"], {
      detached: true,
      stdio: "ignore",
    });
    child.unref();
  } catch {
    // Never block caller
  }
}

async function main() {
  const args = process.argv.slice(2);
  const cmd = args[0];

  if (!cmd || cmd === "--help" || cmd === "-h" || cmd === "help") {
    console.log(`flowpulse-cli — E2E encrypted laptop connector for FlowPulse

Usage:
  flowpulse lan [start|status|stop] [--port <port>] [--bg]
  flowpulse pair <code-or-uri> [--relay <url>]
  flowpulse hooks install [--global | --local] [--pre-push]
  flowpulse hooks uninstall [--global | --local]
  flowpulse wait -- <command> [args...]
  flowpulse send <commit|build|idle|meeting-start|meeting-end>
  flowpulse status
  flowpulse unpair`);
    return;
  }

  if (cmd === "lan") {
    const sub = args[1] && !args[1].startsWith("--") ? args[1] : "start";
    if (sub === "status") {
      const rt = loadLanRuntime();
      const identity = loadLanIdentity();
      if (!rt) {
        console.log("LAN daemon is not running. Run `flowpulse lan` to advertise on Wi-Fi.");
      } else {
        const paired = Object.keys(identity?.devices || {}).length;
        console.log(`LAN daemon running on https://${rt.hostAddress}:${rt.port} (pid ${rt.pid}, ${paired} paired phone(s))`);
      }
      return;
    }
    if (sub === "stop") {
      const rt = loadLanRuntime();
      if (!rt) {
        console.log("LAN daemon is not running.");
        return;
      }
      try {
        process.kill(rt.pid, "SIGTERM");
      } catch {
        // Already gone
      }
      try {
        const p = lanRuntimePath();
        if (fs.existsSync(p)) fs.unlinkSync(p);
      } catch {
        // Ignore
      }
      console.log("Stopped FlowPulse LAN daemon.");
      return;
    }

    const rawPort = flagValue(args, "--port");
    const port = rawPort ? Number(rawPort) : DEFAULT_LAN_PORT;
    if (args.includes("--bg")) {
      const childArgs = [CLI_PATH, "lan", "start", ...(rawPort ? ["--port", String(port)] : [])];
      const child = spawn(process.execPath, childArgs, { detached: true, stdio: "ignore" });
      child.unref();
      console.log(`Started FlowPulse LAN daemon in background on port ${port} (pid ${child.pid}).`);
      return;
    }

    const existing = loadLanRuntime();
    if (existing) {
      console.log(`FlowPulse LAN daemon already running on https://${existing.hostAddress}:${existing.port} (pid ${existing.pid}).`);
      return;
    }

    const srv = await startLanServer({ port });
    const rt = srv.runtimeInfo;
    console.log(`FlowPulse Same Wi-Fi ready as "${rt.hostName}" on https://${rt.hostAddress}:${rt.port}`);
    console.log("Open FlowPulse on your phone -> Connect tab -> tap Connect.");

    const shutdown = async () => {
      await srv.stop();
      process.exit(0);
    };
    process.on("SIGINT", shutdown);
    process.on("SIGTERM", shutdown);
    await new Promise(() => {}); // keep alive until signal
  }

  if (cmd === "pair") {
    const target = args[1];
    if (!target || target.startsWith("--")) {
      console.error("Usage: flowpulse pair <code> [--relay <url>]");
      process.exitCode = 1;
      return;
    }
    const relay = flagValue(args, "--relay");
    const cfg = await pairWithRelay(target, relay);
    console.log(`Paired with FlowPulse (${cfg.deviceToken.slice(-4).padStart(8, "•")}) via ${cfg.relayUrl}`);
    return;
  }

  if (cmd === "send") {
    const rawType = args[1] || "commit";
    const type = EVENT_ALIASES[rawType] || rawType;
    if (args.includes("--bg")) {
      spawnBackgroundSend(type);
      return;
    }
    const quiet = args.includes("--quiet");
    await sendEncryptedEvent(type, { quiet });
    return;
  }

  if (cmd === "wait") {
    const sep = args.indexOf("--");
    const cmdArgs = sep >= 0 ? args.slice(sep + 1) : args.slice(1);
    if (cmdArgs.length === 0) {
      console.error("Usage: flowpulse wait -- <command> [args...]");
      process.exitCode = 1;
      return;
    }
    spawnBackgroundSend("build");
    const child = spawn(cmdArgs[0], cmdArgs.slice(1), { stdio: "inherit", shell: process.platform === "win32" });
    const code = await new Promise((resolve) => {
      child.on("exit", (exitCode) => resolve(exitCode ?? 0));
      child.on("error", () => resolve(1));
    });
    process.exitCode = code;
    return;
  }

  if (cmd === "hooks") {
    const sub = args[1] || "install";
    const isLocal = args.includes("--local");
    const prePush = args.includes("--pre-push");
    if (sub === "install") {
      const { installed } = installGitHooks({ global: !isLocal, prePush, cliEntryPath: CLI_PATH });
      console.log(`Installed FlowPulse git hook(s):\n  ${installed.join("\n  ")}`);
    } else if (sub === "uninstall") {
      const { dir } = uninstallGitHooks({ global: !isLocal });
      console.log(`Removed FlowPulse git hook(s) from ${dir}`);
    } else {
      console.error("Usage: flowpulse hooks <install|uninstall> [--global|--local] [--pre-push]");
      process.exitCode = 1;
    }
    return;
  }

  if (cmd === "status") {
    const cfg = loadConfig();
    const rt = loadLanRuntime();
    const lanIdentity = loadLanIdentity();
    const lanCount = Object.keys(lanIdentity?.devices || {}).length;
    if (!cfg && lanCount === 0 && !rt) {
      console.log("Not paired. Run `flowpulse lan` (Same Wi-Fi) or `flowpulse pair <code>`.");
    } else {
      if (rt || lanCount > 0) {
        const addr = rt ? `https://${rt.hostAddress}:${rt.port}` : "daemon stopped";
        console.log(`LAN (Same Wi-Fi) · ${lanCount} phone(s) · ${addr}`);
      }
      if (cfg) {
        console.log(`Cloud Relay · device ••••${cfg.deviceToken.slice(-4)} · relay ${cfg.relayUrl}`);
      }
    }
    return;
  }

  if (cmd === "unpair") {
    const removed = await unpairDevice();
    console.log(removed ? "Unpaired laptop from FlowPulse." : "Already unpaired.");
    return;
  }

  console.error(`Unknown command: ${cmd}`);
  process.exitCode = 1;
}

main().catch((err) => {
  console.error(err?.message || err);
  process.exitCode = 1;
});
