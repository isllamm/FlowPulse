import { execFileSync } from "node:child_process";
import fs from "node:fs";
import os from "node:os";
import path from "node:path";

const START_MARKER = "# >>> flowpulse-cli >>>";
const END_MARKER = "# <<< flowpulse-cli <<<";

function managedGlobalHooksDir(env = process.env) {
  const base = env.XDG_CONFIG_HOME || path.join(os.homedir(), ".config");
  return path.join(base, "flowpulse", "git-hooks");
}

function getGlobalHooksPath({ cwd = process.cwd(), env = process.env } = {}) {
  try {
    const existing = execFileSync("git", ["config", "--global", "--get", "core.hooksPath"], {
      cwd,
      env,
      encoding: "utf8",
    }).trim();
    if (!existing) return null;
    return existing.startsWith("~") ? path.join(os.homedir(), existing.slice(1)) : existing;
  } catch {
    return null;
  }
}

function resolveHooksDir({ global = true, createIfMissing = true, cwd = process.cwd(), env = process.env } = {}) {
  if (!global) {
    const gitDir = execFileSync("git", ["rev-parse", "--git-dir"], { cwd, encoding: "utf8" }).trim();
    return path.resolve(cwd, gitDir, "hooks");
  }
  const existing = getGlobalHooksPath({ cwd, env });
  if (existing) return existing;
  const dir = managedGlobalHooksDir(env);
  if (createIfMissing) {
    fs.mkdirSync(dir, { recursive: true });
    execFileSync("git", ["config", "--global", "core.hooksPath", dir], { cwd, env });
  }
  return dir;
}

function upsertHookFile(hookPath, hookName, eventName, cliEntryPath, chainRepoLocal) {
  // Launches detached in POSIX shell background (`&`), returning to git in < 5 ms (plan §8: < 50 ms).
  const lines = [
    START_MARKER,
    `("${process.execPath}" "${cliEntryPath}" send ${eventName} --bg >/dev/null 2>&1 &) || true`,
  ];
  if (chainRepoLocal) {
    // Chain to the repo's own .git/hooks/<hookName> when global core.hooksPath is active (Phase 10).
    lines.push(
      `_fp_git_dir="$(git rev-parse --git-dir 2>/dev/null || true)"`,
      `if [ -n "$_fp_git_dir" ]; then`,
      `  _fp_local="$_fp_git_dir/hooks/${hookName}"`,
      `  if [ -x "$_fp_local" ] && [ "$_fp_local" != "$0" ]; then`,
      `    "$_fp_local" "$@" || exit $?`,
      `  fi`,
      `fi`,
    );
  }
  lines.push(END_MARKER);
  const block = lines.join("\n");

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
  const dir = resolveHooksDir({ global, createIfMissing: true, cwd, env });
  const installed = [];
  const postCommit = path.join(dir, "post-commit");
  upsertHookFile(postCommit, "post-commit", "commit", cliEntryPath, global);
  installed.push(postCommit);

  if (prePush) {
    const prePushPath = path.join(dir, "pre-push");
    upsertHookFile(prePushPath, "pre-push", "build", cliEntryPath, global);
    installed.push(prePushPath);
  }
  return { dir, installed };
}

export function uninstallGitHooks({ global = true, cwd, env } = {}) {
  const dir = resolveHooksDir({ global, createIfMissing: false, cwd, env });
  removeFromHookFile(path.join(dir, "post-commit"));
  removeFromHookFile(path.join(dir, "pre-push"));
  if (global) {
    const managedDir = path.resolve(managedGlobalHooksDir(env));
    const configured = getGlobalHooksPath({ cwd, env });
    if (configured && path.resolve(configured) === managedDir) {
      const remaining = fs.existsSync(managedDir) ? fs.readdirSync(managedDir) : [];
      if (remaining.length === 0) {
        try {
          execFileSync("git", ["config", "--global", "--unset", "core.hooksPath"], { cwd, env });
        } catch {
          // already unset
        }
        if (fs.existsSync(managedDir)) {
          fs.rmdirSync(managedDir);
        }
      }
    }
  }
  return { dir };
}
