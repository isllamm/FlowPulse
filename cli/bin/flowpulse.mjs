#!/usr/bin/env node
import { spawn } from "node:child_process";
import { fileURLToPath } from "node:url";
import { loadConfig, pairWithRelay, sendEncryptedEvent, unpairDevice } from "../lib/client.mjs";
import { installGitHooks, uninstallGitHooks } from "../lib/hooks.mjs";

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
  flowpulse pair <code-or-uri> [--relay <url>]
  flowpulse hooks install [--global | --local] [--pre-push]
  flowpulse hooks uninstall [--global | --local]
  flowpulse wait -- <command> [args...]
  flowpulse send <commit|build|idle|meeting-start|meeting-end>
  flowpulse status
  flowpulse unpair`);
    return;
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
    if (!cfg) {
      console.log("Not paired.");
    } else {
      console.log(`Paired · device ••••${cfg.deviceToken.slice(-4)} · relay ${cfg.relayUrl}`);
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
