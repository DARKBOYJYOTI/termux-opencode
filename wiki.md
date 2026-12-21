# OpenCode on Termux (Android AArch64) — Wiki

Complete reference for installing, updating, uninstalling, troubleshooting, and building native **OpenCode v2** (`opencode`, 2.x) packages for Termux on Android (AArch64).

- [About](#about)
- [Requirements](#requirements)
- [Install](#install)
- [Upgrade](#upgrade)
- [Uninstall](#uninstall)
- [Update notices & launch prompt](#update-notices--launch-prompt)
- [Quick command reference](#quick-command-reference)
- [Data layout](#data-layout)
- [Package contents](#package-contents)
- [How it works](#how-it-works)
- [Build from source](#build-from-source)
- [Releases](#releases)
- [Troubleshooting](#troubleshooting)
- [Development](#development)

## About

`termux-opencode` packages official OpenCode v2 releases as native Bionic binaries for Termux. The command is the plain `opencode` name and the data layout is the official plain structure, so plugins, MCP setups, and scripts work without patching.

This repository — its releases, installer, and launch updater — is the only supported upgrade path. The official installer, official auto-update, and official glibc binaries are never mixed into these packages.

## Requirements

- **Termux** on **Android 12–16+ (API 31+, arm64 / AArch64)**
- **~1 GB** free storage space
- **No root** and **no `proot`** required

> **Android below 12 (Android 9–11):** `libopentui.so` is built against Android API 31, so Android 12+ is the officially supported baseline. Users on older Android versions are welcome to test it — if you run into any issue or `dlopen` error, please [open an issue](https://github.com/DARKBOYJYOTI/termux-opencode/issues/new) with your Android version, device model, and full error output.

## Install

One-line installer — updates Termux package lists, ensures `curl` + `ca-certificates`, downloads the latest release with a live progress bar, verifies its SHA-256 checksum, removes any legacy `opencode1` package (user data untouched), installs via `dpkg`, and verifies `opencode --version`:

```bash
curl -fsSL https://raw.githubusercontent.com/DARKBOYJYOTI/termux-opencode/main/install.sh | bash
```

Install a specific v2 version:

```bash
curl -fsSL https://raw.githubusercontent.com/DARKBOYJYOTI/termux-opencode/main/install.sh | bash -s -- -v 2.6.6
```

Force reinstall of the same version:

```bash
curl -fsSL https://raw.githubusercontent.com/DARKBOYJYOTI/termux-opencode/main/install.sh | bash -s -- --reinstall
```

The installer never touches your shell config, never adds aliases, and never contacts the official OpenCode update channel.

**Package name `termux-opencode`:** the Debian package is deliberately *not*
named `opencode`, because Termux's own repository ships a package with that
name — a shared name would let `pkg upgrade` silently replace this build.
The installed command is still `opencode`. If Termux's `opencode` (or a
pre-rename build of this package) is present, the installer and
`opencode upgrade` remove it automatically before installing; the `.deb`
also declares `Conflicts`/`Replaces`/`Provides: opencode` so a manual
`dpkg -i` swaps it out the same way. An apt pin
(`preferences.d/99-termux-opencode`, priority `-1`) additionally makes
`pkg install opencode` a no-op while this package is installed, so even an
explicit install cannot replace this build; the pin is removed on
uninstall. User data is never touched.

**Manual alternative:** download `opencode_<ver>_aarch64.deb` and `opencode_<ver>_aarch64.deb.sha256` from [Releases](https://github.com/DARKBOYJYOTI/termux-opencode/releases), verify the checksum with `sha256sum -c`, and run `dpkg -i opencode_<ver>_aarch64.deb`.

## Upgrade

```bash
opencode upgrade             # latest release (skips if already up to date)
opencode upgrade <version>   # specific newer v2 version (upgrade-only)
opencode upgrade --reinstall # force reinstall of the same version
```

Behavior: resolves the target (explicit version, else this repo's latest release), compares it against the installed version, and exits cleanly when already up to date (unless `--reinstall` is passed for the same version). Downgrades to older versions are blocked by design.

The launcher disables the official background update check (`OPENCODE_DISABLE_AUTOUPDATE=1`) and intercepts `upgrade`/`update`/`uninstall` in any argument position, so an official glibc build can never overwrite this native runtime. An in-process update triggered from inside the TUI fails safely without downloading (`Could not detect the installation method`).

## Uninstall

```bash
opencode uninstall                     # remove package, keep all user data
opencode uninstall --dry-run           # preview what would be removed, change nothing
opencode uninstall --purge-data        # also remove the four data dirs below (asks first)
opencode uninstall --purge-data --force # skip the confirmation prompt (for scripts)
```

Unlike upstream (which deletes data directories by default), the default here never touches user data. Running processes are never auto-killed — if any are still running, their PIDs are printed so you can stop them yourself.

After uninstalling, run `hash -r` (or open a new Termux session) so the shell forgets the old command path. Verify with `dpkg-query -W opencode`.

## Update notices & launch prompt

Releases here are tagged `opencode-<ver>`. The launcher checks this repository's latest release at most once every 24 hours (cached), only in interactive terminal sessions, and silently when offline:

```text
Update available: opencode <new> (installed <old>).
Upgrade now before opening? [y/N]
```

- Press `y` to upgrade immediately and launch the updated `opencode`.
- Press `n` (or Enter) to skip and open `opencode` right away.
- Opt out anytime: `TERMUX_OPENCODE_UPDATE_CHECK=0`.

## Quick command reference

| Command / Env Var | Action |
| --- | --- |
| `opencode` | Launch OpenCode TUI (prompts `[y/N]` if a newer release is available) |
| `opencode --version` | Print installed OpenCode version (skips update check) |
| `opencode upgrade` | Upgrade to latest release from this repository |
| `opencode upgrade --reinstall` | Reinstall the currently installed version |
| `opencode uninstall` | Remove package while keeping all user data |
| `opencode uninstall --purge-data` | Remove package and all four XDG `opencode` directories |
| `TERMUX_OPENCODE_UPDATE_CHECK=0` | Disable daily launch update check |
| `NO_COLOR=1` | Disable ANSI colors in the installer UI |

## Data layout

Official plain XDG structure, identical to upstream:

- `~/.config/opencode` — configuration (`cli.json` / `cli.jsonc`), plugins
- `~/.local/share/opencode` — sessions database, auth, repos
- `~/.cache/opencode` — models, update check cache, temporary files
- `~/.local/state/opencode` — locks, history

Packaging never moves or deletes user data.

## Package contents

| Path | Purpose |
| --- | --- |
| `$PREFIX/bin/opencode` | Launcher (update guards, daily `[y/N]` prompt, `upgrade`/`uninstall` routing, `Tab` default) |
| `$PREFIX/lib/opencode2/runtime/opencode` | Native Bionic v2 runtime (`lib/opencode2` is an internal install path) |
| `$PREFIX/lib/opencode2/install.sh` | Shipped installer serving `opencode upgrade` |

`Tab` cycles the agent (`plan`/`build`). The launcher injects this default via `OPENCODE_CLI_CONFIG_CONTENT` only when `cli.json`/`cli.jsonc` does not configure an uncommented `agent.cycle` binding and the variable is not already set.

## How it works

```mermaid
flowchart LR
    A["Upstream npm tarball\n@opencode/cli-linux-arm64"] --> B["transplant.py + revive_patch.py\nGraft .bun graph onto Android Bun 1.4.4"]
    C["OpenTUI 0.9.18 + Bionic Patch\nZig 0.17.1 + NDK r30 (API 31)"] --> D["swap_tui.py\nGuard-verified Bionic libopentui.so swap"]
    B --> D
    D --> E["package_deb_native.sh\nLauncher guards + install.sh + control"]
    E --> F["opencode_<ver>_aarch64.deb\n+ .sha256"]
```

1. The official `@opencode/cli-linux-arm64` release tarball supplies the byte-identical JavaScript module graph.
2. `transplant.py` and `revive_patch.py` graft that module graph onto the pinned official Android Bun (`1.4.4`) ELF with BSS-safe placement.
3. `build-libopentui-0.9.18.sh` cross-compiles OpenTUI `0.9.18` for `aarch64-linux-android.31` (with TBI untagging and FFI guards), and `swap_tui.py` swaps it into the embedded asset slot.
4. `package_deb_native.sh` builds the `.deb` and fails closed if the launcher is missing its update-channel guards.

Final runtime acceptance always happens on a real Termux device.

## Build from source

**Via GitHub Actions (recommended):** go to `Actions → Build opencode native Android package → Run workflow` with `version` (and optional `pkg_sha1`). It builds Bionic `libopentui.so`, transplants the upstream tarball, swaps the TUI library, packages `opencode_<ver>_aarch64.deb` + `.sha256`, and uploads the artifacts.

**On-device (Termux, AArch64):**

```bash
npm pack "@opencode/cli-linux-arm64@<ver>" --pack-destination "$TMPDIR"
tools/transplant/build-libopentui-0.9.18.sh
python3 tools/transplant/transplant.py all --ver <ver> --tgz "$TMPDIR/opencode-cli-linux-arm64-<ver>.tgz"
python3 tools/transplant/swap_tui.py \
  --binary artifacts/transplant/<ver>/opencode-native-revived \
  --tui-lib artifacts/transplant/opentui-0.9.18/libopentui.so \
  --out artifacts/transplant/<ver>/opencode-native-tui
ARCH_DEB=aarch64 VERSION=<ver> TRANSPLANT_ROOT="$PWD/artifacts/transplant" \
  bash ./scripts/package/package_deb_native.sh
dpkg -i packing/dpkg-native/opencode_<ver>_aarch64.deb
opencode --version
```

## Releases

- Tags use `opencode-<ver>` and carry `opencode_<ver>_aarch64.deb` + `opencode_<ver>_aarch64.deb.sha256`.
- Releases are published only after on-device acceptance (version check, TUI startup, upgrade, uninstall).
- Re-shipping the same version (e.g., packaging or launcher fix) replaces the release assets rather than creating a second tag.

## Troubleshooting

| Symptom | Cause | Fix |
| --- | --- | --- |
| `Could not detect the installation method` | In-process update triggered from inside TUI (blocked by design) | Use `opencode upgrade` or the launch `[y/N]` prompt |
| TUI fails or hangs at start | glibc `libopentui.so` still embedded or Android API < 31 | Re-run `swap_tui.py`; on Android < 12, [open an issue](https://github.com/DARKBOYJYOTI/termux-opencode/issues/new) with the exact error |
| `downgrade is not supported` | Requested version is older than installed | Only upgrades (or `--reinstall` for the same version) are supported |
| `No command opencode1 found` | Stale `alias opencode="opencode1"` in `~/.bashrc` | Remove the alias line from your shell config |
| No update prompt though a newer release exists | Cache < 24 h, non-TTY, offline, or opted out | Wait 24 h, check network, or unset `TERMUX_OPENCODE_UPDATE_CHECK` |
| Installer stops halfway in `curl \| bash` | Child tool read stdin (fixed: all children use `< /dev/null`) | Re-run with the latest `install.sh` from `main` |
| `gh` asks to log in under `opencode` | Stale launcher | Run `opencode upgrade` to get the current launcher |

## Development

- Single branch `main`; run `./tests/run.sh` before pushing. Full contributor guidelines: [AGENTS.md](./AGENTS.md).
- Never commit build outputs (`artifacts/`, `*.deb`, `*.tgz`), credentials, tokens, or device paths — see [SECURITY.md](./SECURITY.md).
- For a new upstream version, check whether `@opentui/core` changed: if unchanged, dispatch the build workflow; if changed, rebuild and re-pin the Bionic TUI library first.
