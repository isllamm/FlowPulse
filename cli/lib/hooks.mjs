import { execFileSync } from "node:child_process";
import fs from "node:fs";
import os from "node:os";
import path from "node:path";

const START_MARKER = "# >>> flowpulse-cli >>>";
const END_MARKER = "# <<< flowpulse-cli <<<";

function resolveHooksDir({ global = true, cwd = process.cwd(), env = process.env } = {}) {
  if (!global) {
    const gitDir = execFileSync("git", ["rev-parse", "--git-dir"], { cwd, encoding: "utf8" }).trim();
    return path.resolve(cwd, gitDir, "hooks");
  }
  try {
    const existing = execFileSync("git", ["config", "--global", "--get", "core.hooksPath"], {
      cwd,
      env,
      encoding: "utf8",
    }).trim();
    if (existing) return existing.startsWith("~") ? path.join(os.homedir(), existing.slice(1)) : existing;
  } catch {
    // core.hooksPath is not set yet
  }
  const base = env.XDG_CONFIG_HOME || path.join(os.homedir(), ".config");
  const dir = path.join(base, "flowpulse", "git-hooks");
  fs.mkdirSync(dir, { recursive: true });
  execFileSync("git", ["config", "--global", "core.hooksPath", dir], { cwd, env });
  return dir;
}

function upsertHookFile(hookPath, eventName, cliEntryPath) {
  // Launches detached in POSIX shell background (`&`), returning to git in < 5 ms (plan §8: < 50 ms).
  const block = [
    START_MARKER,
    `("${process.execPath}" "${cliEntryPath}" send ${eventName} --bg >/dev/null 2>&1 &) || true`,
    END_MARKER,
  ].join("\n");

  let content = "#!/bin/sh\n";
  if (fs.existsSync(hookPath)) {
    content = fs.readFileSync(hookPath, "utf8");
    const regex = new RegExp(`${START_MARKER}[\\s\\S]*?${END_MARKER}\\n?`, "g");
    content = content.replace(regex, "");
    if (!content.endsWith("\n")) content += "\n";
  }
  content += `${block}\n`;
  fs.mkdirSync(path.dirname(hookPath), { recursive: true });
  fs.writeFileSync(hookPath, content, { mode: 0o755 });
  fs.chmodSync(hookPath, 0o755);
}

function removeFromHookFile(hookPath) {
  if (!fs.existsSync(hookPath)) return;
  const raw = fs.readFileSync(hookPath, "utf8");
  const regex = new RegExp(`${START_MARKER}[\\s\\S]*?${END_MARKER}\\n?`, "g");
  const next = raw.replace(regex, "");
  if (next.trim() === "#!/bin/sh" || next.trim() === "") {
    fs.unlinkSync(hookPath);
  } else {
    fs.writeFileSync(hookPath, next, { mode: 0o755 });
  }
}

export function installGitHooks({ global = true, prePush = false, cliEntryPath, cwd, env } = {}) {
  const dir = resolveHooksDir({ global, cwd, env });
  const installed = [];
  const postCommit = path.join(dir, "post-commit");
  upsertHookFile(postCommit, "commit", cliEntryPath);
  installed.push(postCommit);

  if (prePush) {
    const prePushPath = path.join(dir, "pre-push");
    upsertHookFile(prePushPath, "build", cliEntryPath);
    installed.push(prePushPath);
  }
  return { dir, installed };
}

export function uninstallGitHooks({ global = true, cwd, env } = {}) {
  const dir = resolveHooksDir({ global, cwd, env });
  removeFromHookFile(path.join(dir, "post-commit"));
  removeFromHookFile(path.join(dir, "pre-push"));
  return { dir };
}
