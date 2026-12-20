#!/usr/bin/env bash
# termux-opencode installer — installs the latest (or pinned) v2 `opencode`
# release package for Termux on Android (AArch64).
#
# Usage:
#   curl -fsSL https://raw.githubusercontent.com/DARKBOYJYOTI/termux-opencode/main/install.sh | bash
#   curl -fsSL .../install.sh | bash -s -- -v 2.6.4
#
# Upgrade-only policy: downgrading to an older version than what is currently
# installed is not supported. `--reinstall` forces a reinstall of the same
# version.
#
# Pipe-safety: this script is meant to run as `curl ... | bash`, so every
# child command gets stdin from /dev/null — otherwise package tools would
# swallow the rest of the script stream and the install would stop halfway.
set -euo pipefail
export DEBIAN_FRONTEND=noninteractive

REPO="DARKBOYJYOTI/termux-opencode"
API="https://api.github.com/repos/$REPO/releases"

# ── responsive terminal UI (Termux-friendly, honors NO_COLOR) ────────────
IS_TTY=0
if [[ -t 1 ]]; then
	IS_TTY=1
fi

if [[ "$IS_TTY" == "1" && -z "${NO_COLOR:-}" ]]; then
	C_BOLD='\033[1m'
	C_DIM='\033[2m'
	C_CYAN='\033[36m'
	C_GREEN='\033[32m'
	C_RED='\033[31m'
	C_YELLOW='\033[33m'
	C_OFF='\033[0m'
else
	C_BOLD='' C_DIM='' C_CYAN='' C_GREEN='' C_RED='' C_YELLOW='' C_OFF=''
fi

_term_width() {
	local cols=""
	if [[ "$IS_TTY" == "1" ]]; then
		cols="$(tput cols 2>/dev/null || true)"
		if [[ -z "$cols" || ! "$cols" =~ ^[0-9]+$ ]]; then
			cols="${COLUMNS:-52}"
		fi
	else
		cols=52
	fi
	(( cols < 36 )) && cols=36
	(( cols > 64 )) && cols=64
	printf '%d' "$cols"
}

BOX_W="$(_term_width)"
INNER_W=$(( BOX_W - 2 ))

_repeat_char() {
	local ch="$1" n="$2" out=""
	while (( ${#out} < n )); do out+="$ch"; done
	printf '%s' "${out:0:n}"
}

_box_top()    { printf '%b┌%s┐%b\n' "$1" "$(_repeat_char '─' "$INNER_W")" "$C_OFF"; }
_box_bottom() { printf '%b└%s┘%b\n' "$1" "$(_repeat_char '─' "$INNER_W")" "$C_OFF"; }
_box_row() {
	local border="$1" plain="$2" styled="${3:-$2}"
	local max_len=$(( INNER_W - 4 ))
	if (( ${#plain} > max_len )); then
		plain="${plain:0:$((max_len - 1))}…"
		styled="$plain"
	fi
	local pad=$(( INNER_W - 2 - ${#plain} ))
	(( pad < 0 )) && pad=0
	printf '%b│%b  %b%*s%b│%b\n' "$border" "$C_OFF" "$styled" "$pad" "" "$border" "$C_OFF"
}

banner() {
	printf '\n'
	_box_top "$C_CYAN"
	if (( INNER_W >= 44 )); then
		_box_row "$C_CYAN" \
			"termux-opencode · native OpenCode" \
			"${C_BOLD}termux-opencode${C_OFF} ${C_DIM}·${C_OFF} native OpenCode"
	else
		_box_row "$C_CYAN" \
			"termux-opencode" \
			"${C_BOLD}termux-opencode${C_OFF}"
	fi
	_box_bottom "$C_CYAN"
	printf '\n'
}

step() { printf '%b▸%b %s\n' "$C_CYAN" "$C_OFF" "$1"; }
ok()   { printf '%b✓%b %s\n' "$C_GREEN" "$C_OFF" "$1"; }
info() { printf '  %b%s%b\n' "$C_DIM" "$1" "$C_OFF"; }
warn() { printf '%b!%b %s\n' "$C_YELLOW" "$C_OFF" "$1"; }
die()  { printf '%b✗ Error:%b %s\n' "$C_RED" "$C_OFF" "$1" >&2; exit 1; }

# Run a command with an inline spinner on TTY (pipe-safe: stdin -> /dev/null).
run_step() {
	local label="$1"
	shift
	# Package transactions can temporarily replace the libraries used by
	# sleep, date and other coreutils. Wait in the foreground using Bash
	# alone, keeping stdin isolated and propagating pkg's exact status.
	if [[ "$1" == pkg ]]; then
		step "$label"
		"$@" < /dev/null || return "$?"
		ok "$label"
		return 0
	fi
	local log_file
	log_file="$(mktemp "${TMPDIR:-/data/data/com.termux/files/usr/tmp}/termux-opencode-step.XXXXXX")"
	local t0 rc=0
	t0="$(date +%s 2>/dev/null || echo 0)"

	if [[ "$IS_TTY" == "1" ]]; then
		"$@" < /dev/null >"$log_file" 2>&1 &
		local pid=$!
		local frames=('⠋' '⠙' '⠹' '⠸' '⠼' '⠴' '⠦' '⠧' '⠇' '⠏')
		local i=0 now elapsed
		while kill -0 "$pid" 2>/dev/null; do
			now="$(date +%s 2>/dev/null || echo "$t0")"
			elapsed=$(( now - t0 ))
			printf '\r\033[K%b%s%b %s %b(%ds)%b' \
				"$C_CYAN" "${frames[i]}" "$C_OFF" "$label" "$C_DIM" "$elapsed" "$C_OFF"
			i=$(( (i + 1) % ${#frames[@]} ))
			# Lose the animation, never the child's status or the wait.
			sleep 0.1 2>/dev/null || break
		done
		wait "$pid" || rc=$?
		now="$(date +%s 2>/dev/null || echo "$t0")"
		elapsed=$(( now - t0 ))
		if [[ "$rc" -eq 0 ]]; then
			printf '\r\033[K%b✓%b %s %b(%ds)%b\n' \
				"$C_GREEN" "$C_OFF" "$label" "$C_DIM" "$elapsed" "$C_OFF"
			rm -f "$log_file"
			return 0
		fi
		printf '\r\033[K%b✗%b %s\n' "$C_RED" "$C_OFF" "$label" >&2
		tail -n 20 "$log_file" >&2 || true
		rm -f "$log_file"
		return "$rc"
	else
		step "$label..."
		if "$@" < /dev/null >"$log_file" 2>&1; then
			ok "$label"
			rm -f "$log_file"
			return 0
		else
			rc=$?
			tail -n 20 "$log_file" >&2 || true
			rm -f "$log_file"
			return "$rc"
		fi
	fi
}

# Download a file with a responsive percentage bar on TTY (pipe-safe).
download_with_progress() {
	local url="$1" dest="$2" label="$3"
	step "$label"
	if [[ "$IS_TTY" == "1" && -t 2 ]]; then
		curl -fSL --max-time 300 --progress-bar -o "$dest" "$url" < /dev/null
		local sz_bytes sz_mb
		sz_bytes="$(stat -c %s "$dest" 2>/dev/null || echo 0)"
		sz_mb="$(( sz_bytes / 1048576 )).$(( (sz_bytes % 1048576) * 10 / 1048576 )) MB"
		ok "Downloaded $(basename "$dest") ($sz_mb)"
	else
		curl -fsSL --max-time 300 -o "$dest" "$url" < /dev/null
		ok "Downloaded $(basename "$dest")"
	fi
}

success_box() {
	local ver="$1"
	printf '\n'
	_box_top "$C_GREEN"
	_box_row "$C_GREEN" \
		"✓ Installed: opencode $ver" \
		"${C_BOLD}✓ Installed: opencode ${ver}${C_OFF}"
	_box_row "$C_GREEN" \
		"Run: opencode" \
		"Run: ${C_BOLD}opencode${C_OFF}"
	_box_bottom "$C_GREEN"
	printf '\n'
}

usage() {
	echo "Usage: install.sh [-v <version>] [-r|--reinstall]   (default: latest release)"
	echo "  -v: install a specific v2 version (upgrade-only; downgrades are blocked)"
	echo "  -r: reinstall even when already on the same version"
	echo "Example: install.sh -v 2.6.4"
}

VERSION=""
EXPLICIT_VERSION=0
REINSTALL=0
while [[ $# -gt 0 ]]; do
	case "$1" in
		-h|--help) usage; exit 0 ;;
		-v|--version)
			[[ -n "${2:-}" ]] || die "-v needs a version argument"
			VERSION="$2"; EXPLICIT_VERSION=1; shift 2 ;;
		-r|--reinstall) REINSTALL=1; shift ;;
		-*) die "unknown option $1" ;;
		*) die "unexpected argument $1" ;;
	esac
done

banner

step "Checking environment"
command -v curl >/dev/null 2>&1 || die "curl is required (pkg install curl)"
command -v dpkg >/dev/null 2>&1 || die "dpkg is required (Termux apt)"
case "$(uname -m)" in
	aarch64|arm64) ok "AArch64 Android" ;;
	*) die "only AArch64 Android is supported (uname -m: $(uname -m))" ;;
esac

run_step "Updating Termux package lists" pkg update
# Upgrade coreutils together with curl so apt resolves the matching OpenSSL
# packages, including openssl3 on repositories with split compatibility libs.
run_step "Ensuring required packages (curl, ca-certificates, coreutils)" \
	pkg install -y curl ca-certificates coreutils

# Drop the stale third-party apt source left by the old upstream installer:
# it serves no packages and only slows updates. Releases come only from
# this repository's GitHub releases (downloaded + checksum-verified below).
TERMUX_PREFIX="${PREFIX:-/data/data/com.termux/files/usr}"
STALE_SOURCE="$TERMUX_PREFIX/etc/apt/sources.list.d/hope2333-bootstrap.list"
if [[ -f "$STALE_SOURCE" ]]; then
	rm -f "$STALE_SOURCE"
	run_step "Refreshing lists after removing stale apt source" pkg update
fi
if dpkg-query -W -f='${Status}' hope2333-mirrorlist 2>/dev/null | grep -q "installed"; then
	run_step "Removing stale hope2333-mirrorlist package" \
		bash -c 'dpkg --remove --force-remove-reinstreq hope2333-mirrorlist 2>/dev/null || true'
fi

if [[ -z "$VERSION" ]]; then
	step "Resolving latest release"
	_release_json="$(curl -fsSL --max-time 15 "$API/latest" < /dev/null)" \
		|| die "could not reach the release feed ($API/latest)"
	TAG="$(printf '%s\n' "$_release_json" | sed -n 's/.*"tag_name"[[:space:]]*:[[:space:]]*"\([^"]*\)".*/\1/p' | head -n1)"
	case "$TAG" in
		opencode-*) VERSION="${TAG#opencode-}" ;;
		*) die "unexpected latest tag: ${TAG:-<empty>}" ;;
	esac
fi
[[ "$VERSION" =~ ^2\.[0-9]+\.[0-9]+$ ]] || die "not a v2 version: $VERSION (expected 2.x.y)"
ok "Target version: $VERSION"

# Upgrade-only check:
# - Same version: skip unless --reinstall is passed.
# - Older than installed: always block (downgrades are not supported).
INSTALLED="$(dpkg-query -W -f='${Version}' termux-opencode 2>/dev/null || true)"
# Self-heal: an install from before the apt pin existed has no pin file.
# Reinstall the same version so postinst applies the pin (delivers the
# protection to existing users; fresh installs always get it from postinst).
PIN_FILE="$TERMUX_PREFIX/etc/apt/preferences.d/99-termux-opencode"
if [[ -n "$INSTALLED" && "$INSTALLED" == "$VERSION" && "$REINSTALL" != "1" && -f "$PIN_FILE" ]]; then
	ok "Already on opencode $INSTALLED — nothing to do"
	info "Run with --reinstall to force a reinstall of the same version"
	exit 0
fi
if [[ -n "$INSTALLED" && "$INSTALLED" == "$VERSION" && "$REINSTALL" != "1" ]]; then
	info "Existing install predates the apt pin — reinstalling $VERSION to apply it"
fi
if [[ -n "$INSTALLED" && "$INSTALLED" != "$VERSION" ]]; then
	_NEWEST="$(printf '%s\n%s\n' "$INSTALLED" "$VERSION" | sort -V | tail -n1)"
	if [[ "$_NEWEST" == "$INSTALLED" ]]; then
		if [[ "$EXPLICIT_VERSION" == "1" ]]; then
			die "downgrade is not supported (installed: $INSTALLED, requested: $VERSION)"
		fi
		ok "Installed opencode $INSTALLED is newer than latest $VERSION — nothing to do"
		exit 0
	fi
fi

DEB="termux-opencode_${VERSION}_aarch64.deb"
BASE_URL="https://github.com/$REPO/releases/download/opencode-$VERSION"
WORKDIR="$(mktemp -d "${TMPDIR:-/data/data/com.termux/files/usr/tmp}/termux-opencode-install.XXXXXX")"
trap 'rm -rf "$WORKDIR"' EXIT
cd "$WORKDIR"

download_with_progress "$BASE_URL/$DEB" "$DEB" "Downloading $DEB"
run_step "Fetching SHA-256 checksum" curl -fsSL --max-time 60 -o "$DEB.sha256" "$BASE_URL/$DEB.sha256"

step "Verifying SHA-256 checksum"
EXPECTED="$(cut -d' ' -f1 < "$DEB.sha256")"
ACTUAL="$(sha256sum "$DEB" | cut -d' ' -f1)"
[[ "$EXPECTED" == "$ACTUAL" ]] || {
	echo "  expected: $EXPECTED" >&2
	echo "  actual:   $ACTUAL" >&2
	die "SHA-256 mismatch for $DEB"
}
ok "Checksum verified"

if dpkg-query -W -f='${Status}' opencode1 2>/dev/null | grep -q "ok installed"; then
	run_step "Removing legacy opencode1 package (data kept)" dpkg -r opencode1
fi

# Name migration: an installed package literally named `opencode` is either
# Termux repository's opencode or our pre-rename package. Remove it so the
# new `termux-opencode` package takes over cleanly (its Conflicts/Replaces
# would force the same swap; doing it here keeps the step visible). User
# data under ~/.config|~/.local/share/opencode is never touched.
if [[ -z "$INSTALLED" ]] && dpkg-query -W -f='${Status}' opencode 2>/dev/null | grep -q "ok installed"; then
	run_step "Replacing existing opencode package with termux-opencode" dpkg -r opencode
fi

run_step "Installing $DEB" dpkg -i "$DEB"

step "Verifying installation"
INSTALLED_OUT="$(opencode --version < /dev/null)"
info "opencode --version = $INSTALLED_OUT"
[[ "$INSTALLED_OUT" == *"$VERSION"* ]] || die "version mismatch after install"
ok "Installation verified"

success_box "$VERSION"
