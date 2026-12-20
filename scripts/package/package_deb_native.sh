#!/data/data/com.termux/files/usr/bin/bash
set -euo pipefail

# Build the opencode DEB provider for the v2 native mainline.
#
# Built from artifacts/transplant/<ver>/opencode-native-tui (revived v2 Bun
# standalone with the bionic libopentui.so grafted in, official update channel
# stripped). The package is named `termux-opencode` (the command it provides
# is still plain `opencode`): Termux's own repository ships a package named
# `opencode`, and sharing that name would let `pkg upgrade` silently replace
# this build. Conflicts/Replaces/Provides on `opencode` make installs and
# `opencode upgrade` migrate automatically — no manual removal needed.
#
# Layout:
#   bin/opencode                       launcher (update notice, upgrade/uninstall)
#   lib/opencode2/runtime/opencode     v2 Bun runtime (bionic-only)
#   lib/opencode2/install.sh           `opencode upgrade` handler
#
# Native line constraints (documented in the package description):
#   - zero glibc runtime dependencies (pure Bionic)
#   - requires Android API >= 31 for the TUI library (libopentui 0.9.18)
#   - full TUI via the bionic libopentui.so built by CI

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
PREFIX="${PREFIX:-/data/data/com.termux/files/usr}"
MAINTAINER="${MAINTAINER:-DARKBOYJYOTI (termux-opencode)}"
TRANSPLANT_ROOT="${TRANSPLANT_ROOT:-$ROOT_DIR/artifacts/transplant}"

command -v dpkg-deb >/dev/null 2>&1 || {
	echo "Error: dpkg-deb not found" >&2
	exit 1
}
if [[ -z "${ARCH_DEB:-}" ]]; then
	ARCH_DEB="$(dpkg --print-architecture 2>/dev/null || echo aarch64)"
fi

# Version: explicit VERSION wins, else resolve the single transplant build.
if [[ -z "${VERSION:-}" ]]; then
	shopt -s nullglob
	_builds=("$TRANSPLANT_ROOT"/*)
	shopt -u nullglob
	if [[ ${#_builds[@]} -eq 0 ]]; then
		echo "Error: no transplant builds under $TRANSPLANT_ROOT (run: python3 tools/transplant/transplant.py all --ver <x> --tgz <tgz>)" >&2
		exit 1
	fi
	if [[ ${#_builds[@]} -gt 1 ]]; then
		echo "Error: multiple transplant builds found; set VERSION=<x> explicitly:" >&2
		printf '  %s\n' "${_builds[@]}" >&2
		exit 1
	fi
	VERSION="$(basename "${_builds[0]}")"
fi
# task-tui-common-fix: prefer opencode-native-tui (post-TUI-swap product,
# seccomp-hardened by seccomp-harden) with revived as fallback.
NATIVE_BIN="$TRANSPLANT_ROOT/$VERSION/opencode-native-tui"
[[ -x "$NATIVE_BIN" ]] || NATIVE_BIN="$TRANSPLANT_ROOT/$VERSION/opencode-native-revived"
[[ -x "$NATIVE_BIN" ]] || {
	echo "Error: missing native runtime $NATIVE_BIN (run: python3 tools/transplant/transplant.py all --ver $VERSION --tgz <tgz>)" >&2
	exit 1
}

# Package name is `termux-opencode`, NOT `opencode`: Termux's repository has
# its own `opencode` package, and a name collision lets `pkg upgrade` replace
# this build. The binary installed is still /usr/bin/opencode. Conflicts +
# Replaces on `opencode` (Termux's package AND our pre-rename package of the
# same name) plus Provides make dpkg swap them out automatically on install;
# legacy v1 packages (`opencode1*`) are replaced the same way.
PKG_NAME="termux-opencode"
PKG_PROVIDES="opencode"
PKG_CONFLICTS="opencode, opencode1, opencode1-wrapper, opencode1-compressed, opencode1-wrapper-standalone, opencode-wrapper"
PKG_REPLACES="opencode, opencode1, opencode1-wrapper-standalone"

# Update-channel guards: this repository's releases are the only supported
# upgrade path (AGENTS.md section 5). The launcher must disable the official
# background check and intercept upgrade/uninstall; fail closed otherwise.
# Official update channel policy: v2 upstream ships the update logic as Bun
# bytecode, so same-length module-graph edits are not reliable. Enforcement
# lives in the launcher instead: it disables the background check by default
# (OPENCODE_DISABLE_AUTOUPDATE=1) and intercepts upgrade/update/uninstall in
# any argument position. Refuse to package a launcher missing either guard.
LAUNCHER_SRC="$ROOT_DIR/scripts/opencode-launcher.sh"
grep -q 'OPENCODE_DISABLE_AUTOUPDATE="\${OPENCODE_DISABLE_AUTOUPDATE:-1}"' "$LAUNCHER_SRC" || {
	echo "Error: launcher does not disable the official update check by default" >&2
	exit 1
}
grep -q '_subcommand "$@"' "$LAUNCHER_SRC" || {
	echo "Error: launcher does not scan argv for upgrade/update/uninstall" >&2
	exit 1
}

# hook_enabled NAME DEFAULT-GLOB — packaging hook registry resolver (Makefile:
# HOOKS_ENABLE / HOOKS_DISABLE / HOOK_*_VERSIONS). HOOKS_DISABLE wins over
# HOOKS_ENABLE; otherwise the hook's default version-glob decides.
hook_enabled() {
	case " ${HOOKS_DISABLE:-} " in *" $1 "*) return 1 ;; esac
	case " ${HOOKS_ENABLE:-} " in *" $1 "*) return 0 ;; esac
	case "${VERSION:-}" in $2) return 0 ;; *) return 1 ;; esac
}

DEB_ROOT="$ROOT_DIR/packing/dpkg-native/work"
OUT_DIR="$ROOT_DIR/packing/dpkg-native"
OUT_FILE="$OUT_DIR/${PKG_NAME}_${VERSION}_${ARCH_DEB}.deb"
DESCRIPTION="OpenCode v2 native Bionic CLI for Android/Termux (termux-opencode build). Full TUI via bionic libopentui.so; zero glibc dependencies."

rm -rf "$DEB_ROOT"
mkdir -p "$DEB_ROOT/DEBIAN" "$DEB_ROOT$PREFIX/bin" "$OUT_DIR"
chmod 755 "$DEB_ROOT" "$DEB_ROOT/DEBIAN"

BIN_NAME="opencode"
[[ -f "$ROOT_DIR/scripts/opencode-launcher.sh" ]] || {
	echo "Error: scripts/opencode-launcher.sh missing (launcher source)" >&2; exit 1; }
# Layered layout: the launcher owns the update notice / upgrade / uninstall
# handling, the runtime lives under lib/opencode2/runtime/.
install -D -m755 "$NATIVE_BIN" "$DEB_ROOT$PREFIX/lib/opencode2/runtime/opencode"
install -D -m755 "$ROOT_DIR/scripts/opencode-launcher.sh" "$DEB_ROOT$PREFIX/bin/opencode"
PTY_LIB="${PTY_LIB:-$TRANSPLANT_ROOT/pty/librust_pty.so}"
if [[ -f "$PTY_LIB" ]]; then
	install -D -m755 "$PTY_LIB" "$DEB_ROOT$PREFIX/lib/opencode2/runtime/librust_pty.so"
	echo "Packaged bionic librust_pty.so (native /api/pty support)"
fi
# The `opencode upgrade` subcommand is served by the launcher from the shipped
# installer — it installs this repository's releases, never upstream's.
[[ -f "$ROOT_DIR/install.sh" ]] || {
	echo "Error: install.sh missing (upgrade handler source)" >&2; exit 1; }
install -D -m755 "$ROOT_DIR/install.sh" "$DEB_ROOT$PREFIX/lib/opencode2/install.sh"
echo "Packaged install.sh (opencode upgrade handler)"
# The v2 runtime needs no seccomp shim (official Bun 1.4.4 Android build does
# not issue the trapping close_range call that broke v1 on 4.14 kernels).
if grep -aqF libopencode-crhandler.so "$NATIVE_BIN"; then
	echo "Note: v2 runtime unexpectedly references libopencode-crhandler.so; not shipped" >&2
fi

cat >"$DEB_ROOT/DEBIAN/control" <<EOF
Package: $PKG_NAME
Version: $VERSION${DEB_REV:-}
Architecture: $ARCH_DEB
Maintainer: $MAINTAINER
Section: utils
Priority: optional
Depends: curl, ca-certificates, coreutils, openssl3 | openssl (<< 1:4)
Conflicts: $PKG_CONFLICTS
Replaces: ${PKG_REPLACES:-opencode1-wrapper-standalone}
Provides: $PKG_PROVIDES
Description: $DESCRIPTION
EOF

INSTALLED_SIZE=$(du -sk "$DEB_ROOT" | cut -f1)
echo "Installed-Size: $INSTALLED_SIZE" >>"$DEB_ROOT/DEBIAN/control"

cat >"$DEB_ROOT/DEBIAN/postinst" <<'POSTINST'
#!/data/data/com.termux/files/usr/bin/bash
set -e
# Install-time hygiene: never inherit ambient XDG roots (a pre-isolated
# environment would double-nest the migration paths). The migration helper
# also normalizes them, but postinst must not depend on the caller at all.
unset XDG_CONFIG_HOME XDG_DATA_HOME XDG_CACHE_HOME XDG_STATE_HOME
POSTINST
# stale-serve-kill hook (issue #17): gated by the packaging hook registry —
# default scope v2 native 2.0.[0-3] only; HOOKS_ENABLE / HOOKS_DISABLE override.
if hook_enabled stale-serve-kill "2.0.[0-3]"; then
  cat >>"$DEB_ROOT/DEBIAN/postinst" <<'POSTINST_HOOK'
# Stale-service cleanup: an upgrade replaces the binary while an old `serve`
# daemon may still hold the background-service socket -> the new TUI times
# out waiting for it. Kill only THIS package binary's serve processes; the
# other generation's runtime path differs and is never matched.
P_PREFIX="${PREFIX:-/data/data/com.termux/files/usr}"
P="$(printf '%s' "${DPKG_MAINTSCRIPT_PACKAGE:-}")"
case "$P" in
  termux-opencode|opencode)  SRV="$P_PREFIX/lib/opencode2/runtime/opencode" ;;
  *)         SRV="" ;;
esac
if [ -n "$SRV" ] && pgrep -f "^$SRV( |$)" >/dev/null 2>&1; then
  pkill -f "^$SRV( |$)" 2>/dev/null || true
  echo "Stopped stale $(basename "$SRV") serve processes (pre-upgrade instances)."
fi
POSTINST_HOOK
fi
cat >>"$DEB_ROOT/DEBIAN/postinst" <<'POSTINST'
# stale-runtime-quarantine: $PREFIX/lib/opencode/runtime/opencode may be a
# pre-v12.1 v1-era leftover (e.g. a June 1.17.9) that no current package owns.
# Conservative rename-backup ONLY if all hold: file exists, unowned
# (dpkg -S finds no package), and same-arch (aarch64 ELF) as this runtime.
# NEVER rm user files; the owner (user) decides deletion.
P_PREFIX="${PREFIX:-/data/data/com.termux/files/usr}"
STALE="$P_PREFIX/lib/opencode/runtime/opencode"
if [ -f "$STALE" ] && command -v file >/dev/null 2>&1; then
  if ! dpkg -S "$STALE" >/dev/null 2>&1; then
    case "$(file -b "$STALE")" in
      *ELF*aarch64*|*aarch64*ELF*)
        BAK="$STALE.stale-$(date +%Y%m%d)"
        if mv -n "$STALE" "$BAK" 2>/dev/null && [ ! -f "$STALE" ]; then
          echo "Quarantined unowned stale runtime: $STALE -> $BAK"
          echo "(no dpkg package owns it; delete manually if unneeded)"
        fi
        ;;
    esac
  fi
fi

# v2 reads the same official plain data layout as v1 (<root>/opencode). No
# data migration runs here: user data is never moved or deleted by packaging.

# Apt pin (global anti-replacement): never let apt install Termux repository's
# `opencode` package over this build — including an explicit
# `pkg install opencode`, which would otherwise swap this build out via the
# Conflicts relationship. With the pin, apt sees virtual `opencode` satisfied
# by termux-opencode (Provides) and does nothing. prerm removes the pin on
# uninstall so stock opencode becomes installable again. Best-effort: a pin
# write failure must never fail the install.
P_PREFIX="${PREFIX:-/data/data/com.termux/files/usr}"
PREFDIR="$P_PREFIX/etc/apt/preferences.d"
mkdir -p "$PREFDIR" 2>/dev/null || true
if [ -d "$PREFDIR" ]; then
  printf 'Package: opencode\nPin: version *\nPin-Priority: -1\n' > "$PREFDIR/99-termux-opencode" 2>/dev/null || true
fi

echo "OpenCode v2 (termux-opencode build) installed."
echo "Data layout unchanged: ${XDG_CONFIG_HOME:-$HOME/.config}/opencode etc."
exit 0
POSTINST
chmod 755 "$DEB_ROOT/DEBIAN/postinst"

cat >"$DEB_ROOT/DEBIAN/prerm" <<'PRERM'
#!/data/data/com.termux/files/usr/bin/bash
# Remove the apt pin on final removal only. Upgrades keep it (postinst
# recreates it). Always exit 0: cleanup must never block uninstall.
case "${1:-}" in
  remove|deconfigure)
    P_PREFIX="${PREFIX:-/data/data/com.termux/files/usr}"
    rm -f "$P_PREFIX/etc/apt/preferences.d/99-termux-opencode" 2>/dev/null || true
    ;;
esac
exit 0
PRERM
chmod 755 "$DEB_ROOT/DEBIAN/prerm"

dpkg-deb --build "$DEB_ROOT" "$OUT_FILE"
echo "Native DEB package created: $OUT_FILE"
