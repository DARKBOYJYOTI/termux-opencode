package com.darkboyjyoti.opencode.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TermuxBridgeScriptTest {
    @Test fun startScriptWaitsForOldServerProcessToExit() {
        val script = buildStartServerScript(
            port = 4096,
            password = "secret",
            workDir = "/data/data/com.termux/files/home/project",
            bindHost = "127.0.0.1",
        )
        assertTrue(script.contains("pkill -f '[l]ib/opencode2/runtime/opencode serve'"))
        assertTrue(script.contains("while pgrep -f '[l]ib/opencode2/runtime/opencode serve'"))
        assertFalse(script.contains("sleep 0.2;"))
        assertTrue(script.contains("exec \"\$PREFIX/bin/opencode\" serve --hostname 127.0.0.1 --port 4096"))
    }

    @Test fun startScriptEscapesSingleQuotesInDirectoryAndPassword() {
        val script = buildStartServerScript(
            port = 4096,
            password = "pa'ss",
            workDir = "/tmp/it's here",
            bindHost = "0.0.0.0",
        )
        assertTrue(script.contains("export OPENCODE_PASSWORD='pa'\\''ss'"))
        assertTrue(script.contains("cd '/tmp/it'\\''s here'"))
        assertTrue(script.contains("--hostname 0.0.0.0 --port 4096"))
    }
}
