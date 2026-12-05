#!/usr/bin/env bats
# Unit tests for scripts/opencode-launcher.sh

load '../lib/helper'

setup() {
	make_tmpdir
	LAUNCHER="$(script_path scripts/opencode-launcher.sh)"
	FAKE_PREFIX="$TEST_TMPDIR/prefix"
	FAKE_HOME="$TEST_TMPDIR/home"
	mkdir -p "$FAKE_PREFIX/bin" "$FAKE_PREFIX/lib/opencode2/runtime" "$FAKE_HOME/.config/opencode"

	# Fake runtime that prints its env and args (shebang matches host bash)
	local bash_bin
	bash_bin="$(command -v bash)"
	cat >"$FAKE_PREFIX/lib/opencode2/runtime/opencode" <<EOF
#!$bash_bin
printf 'RT_ARGS=%s\n' "\$*"
printf 'AUTOUPDATE=%s\n' "\${OPENCODE_DISABLE_AUTOUPDATE:-}"
printf 'CLI_CFG=%s\n' "\${OPENCODE_CLI_CONFIG_CONTENT:-}"
EOF
	chmod +x "$FAKE_PREFIX/lib/opencode2/runtime/opencode"

	# Fake installer that records args
	cat >"$FAKE_PREFIX/lib/opencode2/install.sh" <<EOF
#!$bash_bin
printf 'INSTALLER_ARGS=%s\n' "\$*"
EOF
	chmod +x "$FAKE_PREFIX/lib/opencode2/install.sh"
}

teardown() {
	clean_tmpdir
}

@test "launcher disables official autoupdate by default and injects Tab keybind" {
	run env -i PATH="$PATH" HOME="$FAKE_HOME" PREFIX="$FAKE_PREFIX" \
		TERMUX_OPENCODE_UPDATE_CHECK=0 bash "$LAUNCHER" --version
	[ "$status" -eq 0 ]
	[[ "$output" == *"AUTOUPDATE=1"* ]]
	[[ "$output" == *'CLI_CFG={"keybinds":{"agent.cycle":"tab"}}'* ]]
	[[ "$output" == *"RT_ARGS=--version"* ]]
}

@test "launcher respects uncommented agent.cycle in cli.jsonc" {
	cat >"$FAKE_HOME/.config/opencode/cli.jsonc" <<'EOF'
{
  "keybinds": { "agent.cycle": "shift+tab" }
}
EOF
	run env -i PATH="$PATH" HOME="$FAKE_HOME" PREFIX="$FAKE_PREFIX" \
		TERMUX_OPENCODE_UPDATE_CHECK=0 bash "$LAUNCHER" --version
	[ "$status" -eq 0 ]
	[[ "$output" == *"CLI_CFG="* ]]
	[[ "$output" != *'"agent.cycle":"tab"'* ]]
}

@test "launcher ignores commented-out agent.cycle in cli.jsonc" {
	cat >"$FAKE_HOME/.config/opencode/cli.jsonc" <<'EOF'
{
  // "agent.cycle": "shift+tab"
}
EOF
	run env -i PATH="$PATH" HOME="$FAKE_HOME" PREFIX="$FAKE_PREFIX" \
		TERMUX_OPENCODE_UPDATE_CHECK=0 bash "$LAUNCHER" --version
	[ "$status" -eq 0 ]
	[[ "$output" == *'CLI_CFG={"keybinds":{"agent.cycle":"tab"}}'* ]]
}

@test "launcher intercepts upgrade and update even after global flags" {
	run env -i PATH="$PATH" HOME="$FAKE_HOME" PREFIX="$FAKE_PREFIX" \
		TERMUX_OPENCODE_UPDATE_CHECK=0 bash "$LAUNCHER" --auto upgrade 2.4.6
	[ "$status" -eq 0 ]
	[[ "$output" == *"INSTALLER_ARGS=-v 2.4.6"* ]]

	run env -i PATH="$PATH" HOME="$FAKE_HOME" PREFIX="$FAKE_PREFIX" \
		TERMUX_OPENCODE_UPDATE_CHECK=0 bash "$LAUNCHER" update -v 2.4.6 --reinstall
	[ "$status" -eq 0 ]
	[[ "$output" == *"INSTALLER_ARGS=-v 2.4.6 --reinstall"* ]]
}

@test "launcher rejects multiple versions passed to upgrade" {
	run env -i PATH="$PATH" HOME="$FAKE_HOME" PREFIX="$FAKE_PREFIX" \
		TERMUX_OPENCODE_UPDATE_CHECK=0 bash "$LAUNCHER" upgrade 2.4.5 2.4.6
	[ "$status" -ne 0 ]
	[[ "$output" == *"multiple versions"* ]]
}

@test "launcher uninstall --dry-run handles spaces in XDG paths" {
	mkdir -p "$FAKE_HOME/my config/opencode"
	run env -i PATH="$PATH" HOME="$FAKE_HOME" PREFIX="$FAKE_PREFIX" \
		XDG_CONFIG_HOME="$FAKE_HOME/my config" \
		TERMUX_OPENCODE_UPDATE_CHECK=0 bash "$LAUNCHER" uninstall --purge-data --dry-run
	[ "$status" -eq 0 ]
	[[ "$output" == *"Data: $FAKE_HOME/my config/opencode"* ]]
	[[ "$output" == *"Dry run — no changes made."* ]]
}

@test "launcher uninstall refuses XDG paths outside HOME" {
	run env -i PATH="$PATH" HOME="$FAKE_HOME" PREFIX="$FAKE_PREFIX" \
		XDG_CONFIG_HOME="/tmp/evil-outside" \
		TERMUX_OPENCODE_UPDATE_CHECK=0 bash "$LAUNCHER" uninstall --purge-data --dry-run
	[ "$status" -ne 0 ]
	[[ "$output" == *"refusing to touch unexpected path"* ]]
}
