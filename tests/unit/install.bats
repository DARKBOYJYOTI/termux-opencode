#!/usr/bin/env bats
# Unit tests for install.sh (upgrade-only policy, CLI args, JSON parsing)

load '../lib/helper'

setup() {
	make_tmpdir
	INSTALLER="$(script_path install.sh)"
	FAKE_BIN="$TEST_TMPDIR/bin"
	FAKE_PREFIX="$TEST_TMPDIR/prefix"
	mkdir -p "$FAKE_BIN" "$FAKE_PREFIX/etc/apt/sources.list.d"
	mkdir -p "$FAKE_PREFIX/etc/apt/preferences.d"
	touch "$FAKE_PREFIX/etc/apt/preferences.d/99-termux-opencode"

	# Mock uname -> aarch64
	cat >"$FAKE_BIN/uname" <<'EOF'
#!/usr/bin/env bash
echo "aarch64"
EOF
	# Record dependency requests and simulate a failed transaction.
	cat >"$FAKE_BIN/pkg" <<'EOF'
#!/usr/bin/env bash
if [[ "$1" == install ]]; then
	printf '%s\n' "$@" >"$PREFIX/request"
	if [[ -n "${PKG_ERROR:-}" ]]; then
		echo "transaction failed" >&2
		exit "$PKG_ERROR"
	fi
fi
exit 0
EOF
	# Mock dpkg -> no-op
	cat >"$FAKE_BIN/dpkg" <<'EOF'
#!/usr/bin/env bash
exit 0
EOF
	# Mock dpkg-query -> controlled via FAKE_INSTALLED_VER
	cat >"$FAKE_BIN/dpkg-query" <<'EOF'
#!/usr/bin/env bash
if [[ "$*" == *"opencode1"* || "$*" == *"hope2333"* ]]; then
	exit 1
fi
printf '%s' "${FAKE_INSTALLED_VER:-}"
EOF
	# Mock curl -> returns minified JSON for latest release
	cat >"$FAKE_BIN/curl" <<'EOF'
#!/usr/bin/env bash
printf '{"tag_name":"opencode-%s"}\n' "${FAKE_LATEST_VER:-2.4.5}"
EOF
	chmod +x "$FAKE_BIN"/*
}

teardown() {
	clean_tmpdir
}

@test "TTY upgrade survives an unusable sleep and requests coreutils" {
	printf '#!%s\nexit 127\n' "$(command -v bash)" >"$FAKE_BIN/sleep"
	chmod +x "$FAKE_BIN/sleep"
	run env PATH="$FAKE_BIN:$PATH" PREFIX="$FAKE_PREFIX" TMPDIR="$TEST_TMPDIR" \
		FAKE_INSTALLED_VER=2.4.5 INSTALLER="$INSTALLER" SHELL="$(command -v bash)" \
		script -qec 'bash "$INSTALLER"' /dev/null </dev/null
	[ "$status" -eq 0 ]
	[[ "$output" == *"Already on opencode 2.4.5"* ]]
	grep -qx coreutils "$FAKE_PREFIX/request"
}

@test "dependency failure preserves pkg status and stops before release lookup" {
	run env PATH="$FAKE_BIN:$PATH" PREFIX="$FAKE_PREFIX" TMPDIR="$TEST_TMPDIR" \
		PKG_ERROR=42 bash "$INSTALLER"
	[ "$status" -eq 42 ]
	[[ "$output" == *"transaction failed"* ]]
	[[ "$output" != *"Resolving latest release"* ]]
}

@test "missing pin triggers same-version repair and still rejects invalid downloads" {
	rm "$FAKE_PREFIX/etc/apt/preferences.d/99-termux-opencode"
	run env PATH="$FAKE_BIN:$PATH" PREFIX="$FAKE_PREFIX" TMPDIR="$TEST_TMPDIR" \
		FAKE_INSTALLED_VER=2.4.5 bash "$INSTALLER"
	[ "$status" -ne 0 ]
	[[ "$output" == *"reinstalling 2.4.5"* ]]
	[[ "$output" == *"Verifying SHA-256 checksum"* ]]
}

@test "install.sh --help prints usage and exits 0" {
	run bash "$INSTALLER" --help
	[ "$status" -eq 0 ]
	[[ "$output" == *"Usage: install.sh"* ]]
	[[ "$output" == *"upgrade-only"* ]]
}

@test "install.sh rejects non-v2 version strings" {
	run env PATH="$FAKE_BIN:$PATH" PREFIX="$FAKE_PREFIX" TMPDIR="$TEST_TMPDIR" \
		NO_COLOR=1 bash "$INSTALLER" -v 1.19.0
	[ "$status" -ne 0 ]
	[[ "$output" == *"not a v2 version"* ]]
}

@test "install.sh skips when already on the same version" {
	run env PATH="$FAKE_BIN:$PATH" PREFIX="$FAKE_PREFIX" TMPDIR="$TEST_TMPDIR" \
		NO_COLOR=1 FAKE_INSTALLED_VER="2.4.5" FAKE_LATEST_VER="2.4.5" \
		bash "$INSTALLER"
	[ "$status" -eq 0 ]
	[[ "$output" == *"Already on opencode 2.4.5"* ]]
}

@test "install.sh parses minified GitHub release JSON without spaces" {
	run env PATH="$FAKE_BIN:$PATH" PREFIX="$FAKE_PREFIX" TMPDIR="$TEST_TMPDIR" \
		NO_COLOR=1 FAKE_INSTALLED_VER="2.4.5" FAKE_LATEST_VER="2.4.5" \
		bash "$INSTALLER"
	[ "$status" -eq 0 ]
	[[ "$output" == *"Target version: 2.4.5"* ]]
}

@test "install.sh blocks explicit downgrade with -v" {
	run env PATH="$FAKE_BIN:$PATH" PREFIX="$FAKE_PREFIX" TMPDIR="$TEST_TMPDIR" \
		NO_COLOR=1 FAKE_INSTALLED_VER="2.4.5" \
		bash "$INSTALLER" -v 2.4.3
	[ "$status" -ne 0 ]
	[[ "$output" == *"downgrade is not supported"* ]]
}

@test "install.sh blocks explicit downgrade even with --reinstall" {
	run env PATH="$FAKE_BIN:$PATH" PREFIX="$FAKE_PREFIX" TMPDIR="$TEST_TMPDIR" \
		NO_COLOR=1 FAKE_INSTALLED_VER="2.4.5" \
		bash "$INSTALLER" -v 2.4.3 --reinstall
	[ "$status" -ne 0 ]
	[[ "$output" == *"downgrade is not supported"* ]]
}

@test "install.sh exits 0 cleanly when installed version is newer than latest" {
	run env PATH="$FAKE_BIN:$PATH" PREFIX="$FAKE_PREFIX" TMPDIR="$TEST_TMPDIR" \
		NO_COLOR=1 FAKE_INSTALLED_VER="2.5.0" FAKE_LATEST_VER="2.4.5" \
		bash "$INSTALLER"
	[ "$status" -eq 0 ]
	[[ "$output" == *"newer than latest 2.4.5"* ]]
}
