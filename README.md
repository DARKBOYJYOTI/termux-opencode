<div align="center">

# OpenCode for Termux (Android AArch64)

**Native Bionic `.deb` build of OpenCode v2 with full TUI — no root, no `proot`, no glibc workarounds.**

[![Build](https://github.com/DARKBOYJYOTI/termux-opencode/actions/workflows/build-opencode-native.yml/badge.svg?branch=main)](https://github.com/DARKBOYJYOTI/termux-opencode/actions/workflows/build-opencode-native.yml)
[![Unit Tests](https://github.com/DARKBOYJYOTI/termux-opencode/actions/workflows/tests.yml/badge.svg?branch=main)](https://github.com/DARKBOYJYOTI/termux-opencode/actions/workflows/tests.yml)
[![Latest Release](https://img.shields.io/github/v/release/DARKBOYJYOTI/termux-opencode?label=release&style=flat-square&color=1f6feb)](https://github.com/DARKBOYJYOTI/termux-opencode/releases/latest)
[![Downloads](https://img.shields.io/github/downloads/DARKBOYJYOTI/termux-opencode/total?style=flat-square&color=3fb950)](https://github.com/DARKBOYJYOTI/termux-opencode/releases)
[![Android 12+](https://img.shields.io/badge/Android-12%2B%20(API%2031%2B)-3ddc84?style=flat-square)](./wiki.md#requirements)
[![Termux AArch64](https://img.shields.io/badge/Termux-AArch64%20(arm64)-0a66c2?style=flat-square)](https://termux.dev)
[![License: MIT](https://img.shields.io/badge/License-MIT-8b949e?style=flat-square)](./LICENSE)
[![GitMCP](https://img.shields.io/endpoint?url=https://gitmcp.io/badge/DARKBOYJYOTI/termux-opencode)](https://gitmcp.io/DARKBOYJYOTI/termux-opencode)

[Quick Install](#install-opencode-on-termux) · [Why Native Bionic](#why-this-build-instead-of-proot-or-the-official-binary) · [Upgrade](#upgrade) · [Wiki](./wiki.md) · [FAQ](#faq) · [Report an Issue](https://github.com/DARKBOYJYOTI/termux-opencode/issues/new)

</div>

Run **[OpenCode](https://opencode.ai) v2** natively on **Termux / Android (arm64 / AArch64)** with a single command.
The runtime links directly against Android's Bionic `libc.so` and ships a CI-rebuilt Bionic `libopentui.so` (**0.9.18**) for the full terminal UI.

**Latest release:** [opencode 2.6.7](https://github.com/DARKBOYJYOTI/termux-opencode/releases/latest) · Tested on Android 12 through Android 16 (Termux, AArch64).

## Install OpenCode on Termux

```bash
curl -fsSL https://raw.githubusercontent.com/DARKBOYJYOTI/termux-opencode/main/install.sh | bash
```

If an older installer stopped at `sleep: libcrypto.so.3` during an upgrade,
wait for any package operations to finish and check `dpkg --audit`. Once
Termux packages are healthy, rerun the command above with `bash -s -- --reinstall`
in place of `bash` to refresh the bundled installer, even on the same version.
The installer updates coreutils alongside curl and ca-certificates.

Verify and launch:

```bash
opencode --version
opencode
```

The installer features a responsive Termux CLI with live progress indicators, verifies the `.deb` SHA-256 checksum before installing, and never modifies your shell profile or aliases. For manual `.deb` installs or pinned versions, see [wiki.md](./wiki.md#install).

> Already have Termux's `opencode` package (from `pkg install opencode`)?
> This installer replaces it automatically. The package is named
> `termux-opencode` (the command is still `opencode`), so `pkg upgrade`
> will never overwrite this build again, and an apt pin makes even
> `pkg install opencode` a no-op while this package is installed (run
> `opencode uninstall` first if you ever want Termux's stock package back).
> Your data in
> `~/.config/opencode` / `~/.local/share/opencode` is untouched.

## Android & Desktop Apps (Repository Branches)

This repository is organized into four clean, dedicated branches:

| Branch | Edition | Package ID / Target | Description |
| --- | --- | --- | --- |
| `main` | **OpenCode Termux CLI** | Termux AArch64 (`.deb`) | Native Bionic CLI + TUI installer (`install.sh`) and unified release workflows |
| [`android-app`](https://github.com/DARKBOYJYOTI/termux-opencode/tree/android-app) | **OpenCode Termux** | `com.dbj.oc.termux` | Kotlin/Compose Android client connecting to your Termux OpenCode engine or remote servers |
| [`android-standalone`](https://github.com/DARKBOYJYOTI/termux-opencode/tree/android-standalone) | **OpenCode Standalone** | `com.dbj.oc.standalone` | Self-contained Android client with built-in Debian PRoot Linux engine, Cloudflare DoH proxy, and Shizuku support |
| [`windows-desktop`](https://github.com/DARKBOYJYOTI/termux-opencode/tree/windows-desktop) | **OpenCode Windows** | Windows Desktop | Desktop client branch |

### Download Android Apps (`android-v1.1.0`)

Both Android apps can be installed side-by-side. Verify downloads against `SHA256SUMS.txt` on the [release page](https://github.com/DARKBOYJYOTI/termux-opencode/releases/tag/android-v1.1.0).

| App | Package ID | Version | Download |
| --- | --- | --- | --- |
| **OpenCode Termux** | `com.dbj.oc.termux` | `1.1.0` | [OpenCode-Termux-v1.1.0.apk](https://github.com/DARKBOYJYOTI/termux-opencode/releases/download/android-v1.1.0/OpenCode-Termux-v1.1.0.apk) |
| **OpenCode Standalone** | `com.dbj.oc.standalone` | `1.1.0` | [OpenCode-Standalone-v1.1.0.apk](https://github.com/DARKBOYJYOTI/termux-opencode/releases/download/android-v1.1.0/OpenCode-Standalone-v1.1.0.apk) |
| **Checksums** | — | `1.1.0` | [SHA256SUMS.txt](https://github.com/DARKBOYJYOTI/termux-opencode/releases/download/android-v1.1.0/SHA256SUMS.txt) |

> Android releases are tagged as `android-v*` and do not replace the CLI's `/releases/latest` release. Browse all releases on the [Releases page](https://github.com/DARKBOYJYOTI/termux-opencode/releases).

## Why this build instead of `proot` or the official binary

| Feature | Official Linux Binary | `proot-distro` (Ubuntu/Debian) | `termux-opencode` (Native Bionic) |
| --- | --- | --- | --- |
| Runs directly in Termux | No (`libm.so.6` / glibc error) | Needs container layer | **Yes — pure native Bionic** |
| Startup & I/O speed | N/A | Slower (`proot` syscall overhead) | **Native speed** |
| Full interactive TUI | Broken on Android | Extra setup required | **Works out of the box** (`libopentui` 0.9.18) |
| Root required | No | No | **No** |
| Standard `~/.config/opencode` layout | Yes | Isolated inside container | **Yes — plugins & MCP work unmodified** |

### Key highlights

- **Pure Bionic runtime** — links `/system/bin/linker64` and `libc.so` directly, with zero glibc dependencies or `PATH`/`LD_LIBRARY_PATH` hacks.
- **Full TUI on Android** — `libopentui.so` **0.9.18** is cross-compiled for `aarch64-linux-android` in CI (Zig `0.17.1` + NDK `r30`) and grafted into the payload with FFI safety guards verified at build time.
- **Android TBI-safe pointers** — heap tagging is disabled at startup so the TUI's FFI layer stays within `Number.MAX_SAFE_INTEGER` on Android 12+.
- **Smart interactive updater** — checks this repository's releases at most once a day on launch and prompts `Upgrade now before opening? [y/N]` (`y` upgrades and immediately opens `opencode`; `n`/Enter opens right away). Official upstream update checks are disabled by default so an incompatible glibc binary can never overwrite your install.
- **v1 keybind parity** — `Tab` cycles the agent (`plan`/`build`) out of the box; override anytime via `keybinds.agent.cycle` in `~/.config/opencode/cli.json`.

## Upgrade

```bash
opencode upgrade             # upgrade to the latest release (skips if already up to date)
opencode upgrade <version>   # upgrade to a specific newer v2 version (upgrade-only)
opencode upgrade --reinstall # force reinstall of the currently installed version
```

- Set `TERMUX_OPENCODE_UPDATE_CHECK=0` to disable the daily launch update prompt.
- Set `NO_COLOR=1` for plain monochrome installer output.
- Full details: [wiki.md](./wiki.md#upgrade).

## Uninstall

```bash
opencode uninstall              # remove the package, keep all sessions & config
opencode uninstall --dry-run    # preview what would be removed without changing anything
opencode uninstall --purge-data # also remove ~/.config, ~/.local/share, ~/.cache, ~/.local/state (asks first)
```

Full details: [wiki.md](./wiki.md#uninstall).

## Requirements

- **Termux** on **Android 12–16+ (API 31+, arm64 / AArch64)**
- **~1 GB** free storage space
- **No root** and **no `proot`** required

> **Using Android below 12 (Android 9, 10, or 11)?**
> `libopentui.so` is compiled against Android API 31, so Android 12+ is the officially supported baseline. You are welcome to try it on older Android versions — if you hit any crash or `dlopen` error, please [open an issue](https://github.com/DARKBOYJYOTI/termux-opencode/issues/new) with your Android version, device model, and the exact error output.

## FAQ

**How do I install OpenCode on Termux without `proot` or root?**
Run the one-line installer above. It downloads the checksum-verified native Bionic `.deb` package from this repository and installs it directly into Termux with `dpkg`.

**Why does the official OpenCode Linux binary fail with `libm.so.6` or `not found` in Termux?**
The official Linux ARM64 binary is linked against GNU `glibc` and embeds a glibc `libopentui.so`, which Android's Bionic linker cannot load. `termux-opencode` transplants the official module graph onto Android Bun and swaps in a Bionic-compiled `libopentui.so`.

**Which CPU architectures are supported?**
64-bit ARM (**AArch64 / arm64**) only. 32-bit `arm` (`armv7l`) and `x86_64` Android emulators are not supported.

**How do I update OpenCode on Termux?**
Open `opencode` and press `y` when prompted about a new release, or run `opencode upgrade` anytime. All downloads are SHA-256 verified against this repository's releases. Downgrades to older versions are blocked by design.

**Will upgrading or uninstalling delete my sessions, config, or plugins?**
No. Upgrades replace the package only, and `opencode uninstall` keeps all user data under `~/.config/opencode` and `~/.local/share/opencode` unless you explicitly pass `--purge-data`.

## Documentation

- [wiki.md](./wiki.md) — install, upgrade, uninstall, architecture diagram, troubleshooting, and building from source.
- [AGENTS.md](./AGENTS.md) — repository map, build invariants, and release workflow for contributors.
- [SECURITY.md](./SECURITY.md) — trust model, checksum verification, and vulnerability reporting.

## Contributing

Single branch `main`; run `./tests/run.sh` before pushing; never commit build outputs, credentials, or device paths — see [AGENTS.md](./AGENTS.md) and [SECURITY.md](./SECURITY.md).

## Credits

- [anomalyco/opencode](https://github.com/anomalyco/opencode) — the original OpenCode CLI.
- [Hope2333/opencode-termux](https://github.com/Hope2333/opencode-termux) — transplant and hardening research this project builds on.

## License

MIT — see [LICENSE](./LICENSE).
