package com.darkboyjyoti.opencode.ui.screens

import com.darkboyjyoti.opencode.data.SessionInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BackgroundShellResultTest {
    @Test fun shellResultDoesNotCreateAUserTurn() {
        val text = """<background-result kind="shell" id="sh_1" state="completed" command="echo hi">hi</background-result>"""
        assertTrue(isHiddenBackgroundResult(text, emptyList()))
    }

    @Test fun preservesRedirectionAndEmbeddedClosingTags() {
        val parsed = parseBackgroundShellResult(
            """<background-result kind="shell" id="sh_1" state="completed" command="echo hi > log">a </background-result> b</background-result>"""
        )
        assertEquals("echo hi > log", parsed?.command)
        assertEquals("a </background-result> b", parsed?.output)
    }

    @Test fun shellBackgroundResultParsesQuotedCommandAndBody() {
        val text = """<background-result kind="shell" id="sh_1" state="completed" command="printf "hi" && echo done">hi done</background-result>"""
        val parsed = parseBackgroundShellResult(text)
        assertEquals("completed", parsed?.state)
        assertEquals("""printf "hi" && echo done""", parsed?.command)
        assertEquals("hi done", parsed?.output)
    }

    @Test fun subagentBackgroundResultsStillMatchChildSessions() {
        val text = """<background-result kind="subagent" id="ses_abc" state="completed">done</background-result>"""
        assertFalse(isHiddenBackgroundResult(text, listOf(SessionInfo(id = "ses_abc"))))
        assertTrue(isHiddenBackgroundResult(text, listOf(SessionInfo(id = "ses_other"))))
    }

    @Test fun normalUserTextIsNotHiddenByBackgroundHelper() {
        assertFalse(isHiddenBackgroundResult("hello", emptyList()))
    }
}
