package com.darkboyjyoti.opencode.ui.screens

import com.darkboyjyoti.opencode.data.SessionInfo
import com.darkboyjyoti.opencode.data.SessionTime
import com.darkboyjyoti.opencode.data.BackgroundShell
import com.darkboyjyoti.opencode.data.ChatMessage
import com.darkboyjyoti.opencode.data.ChatPart
import com.darkboyjyoti.opencode.data.parseShellJob
import com.darkboyjyoti.opencode.data.parseShellNotice
import com.darkboyjyoti.opencode.data.sessionShells
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BackgroundShellResultTest {
    @Test fun idleChatDoesNotRestartAnUnfinishedToolTimer() {
        val tool = ChatPart.ToolCall("call", "shell", "running")
        val message = ChatMessage("m", "assistant", parts = listOf(tool))
        fun displayed(busy: Boolean) = mergeDisplayMessagesWithLiveStream(
            listOf(message), false, false, "build", null, "", "", busy,
        ).single().parts.single() as ChatPart.ToolCall
        assertEquals("running", displayed(true).status)
        assertEquals("unknown", displayed(false).status)
        assertEquals("running", tool.status)
    }

    @Test fun storedRunningShellNeedsLiveConfirmation() {
        val saved = ChatMessage("m", "shell", shellId = "sh_1", shellStatus = "running", isBackgroundShell = true)
        assertEquals("unknown", sessionShells(listOf(saved), emptyList()).single().status)
        val active = BackgroundShell("sh_1", "build", "running", jobId = "job_1")
        assertEquals("running", sessionShells(listOf(saved), listOf(active)).single().status)
    }

    @Test fun sessionActivityPreservesShellOutputAndChildNavigationInTimeOrder() {
        val shell = BackgroundShell("sh_1", "echo ok", "completed", started = 20, output = "ok")
        val child = SessionInfo("ses_1", title = "Review", time = SessionTime(created = 10.0))
        val steps = sessionActivitySteps(listOf(shell), listOf(child), setOf("ses_1"))
        val shown = steps.asReversed()
        assertEquals("ses_1", shown.first().childSessionId)
        assertEquals("Subagent · Review", shown.first().name)
        assertEquals("running", shown.first().status)
        assertEquals("Running", sessionActivitySection(shown.first()))
        assertEquals(shell, shown.last().backgroundShell)
        assertEquals(null, shown.last().childSessionId)
        assertEquals("Completed", sessionActivitySection(shown.last()))
    }

    @Test fun completedSubagentsStayAvailableWithStatusAndDuration() {
        val child = SessionInfo(
            "ses_done", title = "Audit",
            time = SessionTime(created = 100.0, updated = 250.0),
        )
        val step = sessionActivitySteps(emptyList(), listOf(child)).single()
        assertEquals("completed", step.status)
        assertEquals(150L, step.durationMs)
        assertEquals("Completed", sessionActivitySection(step))
        val failed = SessionInfo("ses_fail", title = "Broken", outcome = "error", time = SessionTime(created = 5.0))
        assertEquals("error", sessionActivitySteps(emptyList(), listOf(failed)).single().status)
        val active = sessionActivitySteps(emptyList(), listOf(child), setOf("ses_done")).single()
        assertEquals("running", active.status)
        assertEquals("Running", sessionActivitySection(active))
    }

    @Test fun idleHeaderHasNoActivityAndShellCountStaysReadable() {
        assertEquals(null, runningActivityLabel(0, 0))
        assertEquals("2 BG running", runningActivityLabel(2, 0))
        assertEquals(null, completedActivityLabel(0, 0))
    }

    @Test fun activeChildrenShareTheSessionSubtitleWithShells() {
        assertEquals("1 Sub running", runningActivityLabel(0, 1))
        assertEquals("2 Sub running", runningActivityLabel(0, 2))
        assertEquals("2 BG running · 1 Sub running", runningActivityLabel(2, 1))
        assertEquals("1 background shell · 1 subagent", completedActivityLabel(1, 1))
        assertEquals("2 background shells · 3 subagents", completedActivityLabel(2, 3))
    }

    @Test fun shellResultDoesNotCreateAUserTurn() {
        val text = """<background-result kind="shell" id="sh_1" state="completed" command="echo hi">hi</background-result>"""
        assertTrue(isHiddenBackgroundResult(text, emptyList()))
    }

    @Test fun preservesRedirectionAndEmbeddedClosingTags() {
        val parsed = parseShellNotice(
            """<background-result kind="shell" id="sh_1" state="completed" command="echo hi > log">a </background-result> b</background-result>"""
        )
        assertEquals("echo hi > log", parsed?.command)
        assertEquals("a </background-result> b", parsed?.output)
    }

    @Test fun shellBackgroundResultParsesQuotedCommandAndBody() {
        val text = """<background-result kind="shell" id="sh_1" state="completed" command="printf "hi" && echo done">hi done</background-result>"""
        val parsed = parseShellNotice(text)
        assertEquals("completed", parsed?.status)
        assertEquals("""printf "hi" && echo done""", parsed?.command)
        assertEquals("hi done", parsed?.output)
    }

    @Test fun subagentBackgroundResultsAreHiddenFromChat() {
        val text = """<background-result kind="subagent" id="ses_abc" state="completed">done</background-result>"""
        assertTrue(isHiddenBackgroundResult(text, listOf(SessionInfo(id = "ses_abc"))))
        assertTrue(isHiddenBackgroundResult(text, listOf(SessionInfo(id = "ses_other"))))
    }

    @Test fun normalUserTextIsNotHiddenByBackgroundHelper() {
        assertFalse(isHiddenBackgroundResult("hello", emptyList()))
    }

    @Test fun subagentToolCallsAreHiddenButNormalToolsRemain() {
        val task = ChatPart.ToolCall("t", "task", "running")
        val child = ChatPart.ToolCall("c", "custom", "completed", childSessionId = "ses_1")
        val read = ChatPart.ToolCall("r", "read", "completed")
        val text = ChatPart.Text("done")
        assertEquals(listOf(read, text), filterSubagentToolParts(listOf(task, child, read, text)))
        assertTrue(task.isSubagentToolCall())
        assertTrue(child.isSubagentToolCall())
        assertFalse(read.isSubagentToolCall())
        assertFalse(ChatPart.ToolCall("x", "list_agents", "completed").isSubagentToolCall())
        val taskPart = ChatPart.ToolCall("t", "task", "completed")
        val textPart = ChatPart.Text("answer")
        val onlyTask = ChatMessage("m1", "assistant", parts = listOf(taskPart))
        val mixed = ChatMessage("m2", "assistant", parts = listOf(taskPart, textPart))
        val failed = ChatMessage("m3", "assistant", parts = listOf(taskPart), errorText = "boom")
        assertEquals(null, hideSubagentToolActivity(onlyTask))
        assertEquals(listOf(textPart), hideSubagentToolActivity(mixed)?.parts)
        assertEquals(emptyList<ChatPart>(), hideSubagentToolActivity(failed)?.parts)
        assertEquals(onlyTask.copy(parts = listOf(read)), hideSubagentToolActivity(onlyTask.copy(parts = listOf(read))))
    }

    @Test fun jobIsScopedToSessionAndNoticeOverridesRunningSnapshot() {
        val info = Json.parseToJsonElement(
            """{"id":"job_1","kind":"shell","shellID":"sh_1","command":"echo hi","sessionID":"ses_a","status":"running","time":{"started":10}}"""
        ).jsonObject
        assertEquals(null, parseShellJob(info, "ses_b"))
        val job = requireNotNull(parseShellJob(info, "ses_a"))
        val notice = parseShellNotice(
            """<background-result kind="shell" id="job_1" state="completed" command="echo hi">hi</background-result>""",
            Json.parseToJsonElement("""{"source":"shell","shellID":"sh_1","exit":1}""").jsonObject,
            30,
        )
        val messages = listOf(ChatMessage("m", "background_shell", backgroundShell = notice))
        val result = sessionShells(messages, listOf(job)).single()
        assertEquals("error", result.status)
        assertEquals("hi", result.output)
        assertEquals(20L, result.asActivityStep().durationMs)
        assertEquals(null, result.jobId)
    }

    @Test fun identicalCommandsRemainSeparateAndForegroundShellStaysInChat() {
        val jobs = listOf("a", "b").map { BackgroundShell(it, "echo hi", "running") }
        val messages = listOf(ChatMessage("m", "shell", shellId = "fg", shellCommand = "echo hi"))
        assertEquals(listOf("a", "b"), sessionShells(messages, jobs).map { it.shellId })
    }

    @Test fun legacyNoticeMergesByJobIdWithoutMetadata() {
        val job = BackgroundShell("sh_1", "echo hi", "running", jobId = "job_1")
        val text = """<background-result kind="shell" id="job_1" state="completed" command="echo hi">hi</background-result>"""
        val result = sessionShells(listOf(ChatMessage("m", "user", text = text)), listOf(job)).single()
        assertEquals("sh_1", result.shellId)
        assertEquals("completed", result.status)
        assertEquals("hi", result.output)
        assertEquals(null, result.jobId)
    }

    @Test fun terminalJobCannotBeDowngradedByStaleSnapshot() {
        val done = BackgroundShell("sh_1", "echo hi", "completed", output = "hi")
        val stale = done.copy(status = "running", output = "")
        val messages = listOf(ChatMessage("m", "shell", shellId = "sh_1", shellStatus = "success", shellOutput = "hi"))
        assertEquals("completed", sessionShells(messages, listOf(stale)).single().status)
        assertEquals(done, sessionShells(emptyList(), listOf(done, stale)).single())
    }

    @Test fun missingStatusDoesNotOverrideLiveJob() {
        val job = BackgroundShell("sh_1", "echo hi", "running", jobId = "job_1")
        val messages = listOf(ChatMessage("m", "shell", shellId = "sh_1"))
        assertEquals(job, sessionShells(messages, listOf(job)).single())
    }
}
