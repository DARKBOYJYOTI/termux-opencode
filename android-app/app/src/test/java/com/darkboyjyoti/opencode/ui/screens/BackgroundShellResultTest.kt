package com.darkboyjyoti.opencode.ui.screens

import com.darkboyjyoti.opencode.data.SessionInfo
import com.darkboyjyoti.opencode.data.SessionTime
import com.darkboyjyoti.opencode.data.BackgroundShell
import com.darkboyjyoti.opencode.data.ChatMessage
import com.darkboyjyoti.opencode.data.ChatPart
import com.darkboyjyoti.opencode.data.liveRunningShellsForChat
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

    @Test fun sessionActivityShowsOnlyRunningShellsAndSubagents() {
        val doneShell = BackgroundShell("sh_done", "echo ok", "completed", started = 5, output = "ok")
        val liveShell = BackgroundShell("sh_live", "sleep 9", "running", started = 20)
        val idleChild = SessionInfo("ses_idle", title = "Review", time = SessionTime(created = 10.0))
        val liveChild = SessionInfo("ses_live", title = "Audit", time = SessionTime(created = 30.0))
        val steps = sessionActivitySteps(
            listOf(doneShell, liveShell),
            listOf(idleChild, liveChild),
            setOf("ses_live"),
        )
        assertEquals(listOf("bg_sh_live", "child_ses_live"), steps.map { it.id })
        assertEquals("sleep 9", steps.first().backgroundShell?.command)
        assertEquals("ses_live", steps.last().childSessionId)
        assertTrue(sessionActivitySteps(emptyList(), listOf(idleChild)).isEmpty())
    }

    @Test fun openSummaryKeepsFinishedItemsUntilItCloses() {
        val shell = BackgroundShell("sh_1", "echo ok", "running", started = 20)
        val shellStep = shell.asActivityStep()
        val child = SessionInfo("ses_1", title = "Review", time = SessionTime(created = 10.0))
        val childStep = ChatPart.ToolCall(
            id = "child_ses_1",
            name = "Subagent · Review",
            status = "running",
            childSessionId = "ses_1",
        )
        val kept = mergeSessionActivitySteps(
            listOf(childStep, shellStep),
            emptyList(),
        )
        assertEquals(listOf("child_ses_1", "bg_sh_1"), kept.map { it.id })
        val updated = ChatPart.ToolCall(
            id = "child_ses_1",
            name = "Subagent · Review",
            status = "completed",
            childSessionId = "ses_1",
        )
        val newShell = BackgroundShell("sh_2", "sleep 5", "running", started = 30).asActivityStep()
        val merged = mergeSessionActivitySteps(kept, listOf(updated, newShell))
        assertEquals(listOf("child_ses_1", "bg_sh_1", "bg_sh_2"), merged.map { it.id })
        assertEquals("completed", merged.first().status)
    }

    @Test fun idleHeaderHasNoActivityAndShellCountStaysReadable() {
        assertEquals(null, runningActivityLabel(0, 0))
        assertEquals("1 bg shell", runningActivityLabel(1, 0))
        assertEquals("2 bg shells", runningActivityLabel(2, 0))
    }

    @Test fun activeChildrenShareTheSessionSubtitleWithShells() {
        assertEquals("1 subagent", runningActivityLabel(0, 1))
        assertEquals("2 subagents", runningActivityLabel(0, 2))
        assertEquals("1 bg shell · 1 subagent", runningActivityLabel(1, 1))
        assertEquals("2 bg shells · 1 subagent", runningActivityLabel(2, 1))
    }

    @Test fun backgroundResultPillsExposeSubagentAndShellTargets() {
        val child = SessionInfo("ses_abc", title = "Fix build")
        val subagent = parseBackgroundResultPill(
            """<background-result kind="subagent" id="ses_abc" state="completed">done</background-result>""",
            listOf(child),
        )
        assertEquals("subagent", subagent?.label)
        assertEquals("subagent · completed", backgroundPillDisplayLabel(requireNotNull(subagent)))
        assertEquals("ses_abc", subagent?.targetSubagentId)
        val shell = parseBackgroundResultPill(
            """<background-result kind="shell" id="sh_1" state="completed" command="echo hi">hi</background-result>""",
            emptyList(),
        )
        assertEquals("bg shell", shell?.label)
        assertEquals("bg shell · completed", backgroundPillDisplayLabel(requireNotNull(shell)))
        assertEquals("sh_1", shell?.shellId)
        assertEquals("completed", shell?.stateTag)
        val synthetic = backgroundShellPill(BackgroundShell("sh_2", "npm test", "running"))
        assertEquals("bg shell", synthetic.label)
        assertEquals("bg shell · running", backgroundPillDisplayLabel(synthetic))
        assertEquals("sh_2", synthetic.shellId)
        assertEquals("running", synthetic.stateTag)
        val restart = BackgroundResultPill("Server restarted · resumed", stateTag = "resumed")
        assertEquals("Server restarted · resumed", backgroundPillDisplayLabel(restart))
    }

    @Test fun liveRunningShellPillsSkipAnnouncedShells() {
        val running = BackgroundShell("sh_1", "sleep 9", "running", started = 1)
        val done = BackgroundShell("sh_2", "echo ok", "completed", started = 2)
        val announced = BackgroundShell("sh_3", "tail -f log", "running", started = 3)
        val messages = listOf(
            ChatMessage("m", "background_shell", backgroundShell = announced),
        )
        val live = liveRunningShellsForChat(listOf(done, running, announced), messages)
        assertEquals(listOf("sh_1"), live.map { it.shellId })
    }

    @Test fun conversationOutlineListsUserPromptsAndAssistantHeadings() {
        val messages = listOf(
            ChatMessage("m1", "user", text = "First question\nmore detail"),
            ChatMessage("m2", "assistant", parts = listOf(ChatPart.Text("## Plan\n- step one"))),
            ChatMessage("m3", "user", text = """<background-result kind="shell" id="sh_1" state="completed">ok</background-result>"""),
            ChatMessage("m4", "assistant", parts = listOf(ChatPart.Text("Ship it"))),
        )
        val outline = buildConversationOutline(messages)
        assertEquals(listOf("Ship it", "Plan", "First question"), outline.map { it.title })
        assertEquals(listOf("m4", "m2", "m1"), outline.map { it.messageId })
        assertFalse(outline.first().isUser)
        assertTrue(outline.last().isUser)
    }

    @Test fun shareTranscriptContainsVisibleConversationOnly() {
        val text = buildSessionShareText(
            "Release notes",
            listOf(
                ChatMessage("m1", "user", text = "Hello"),
                ChatMessage("m2", "assistant", parts = listOf(ChatPart.Text("World"))),
                ChatMessage("m3", "user", text = """<background-result kind="shell" id="sh">ok</background-result>"""),
            ),
        )
        assertTrue(text.contains("Release notes"))
        assertTrue(text.contains("You: Hello"))
        assertTrue(text.contains("Assistant: World"))
        assertFalse(text.contains("background-result"))
    }

    @Test fun localFilePickerAcceptsAllFileTypes() {
        assertEquals(listOf("*/*"), localFilePickerMimeTypes().toList())
    }

    @Test fun shellResultRemainsAvailableAsInChatPill() {
        val text = """<background-result kind="shell" id="sh_1" state="completed" command="echo hi">hi</background-result>"""
        assertFalse(isHiddenBackgroundResult(text, emptyList()))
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

    @Test fun subagentBackgroundResultsRenderAsPillsInChat() {
        val text = """<background-result kind="subagent" id="ses_abc" state="completed">done</background-result>"""
        assertFalse(isHiddenBackgroundResult(text, listOf(SessionInfo(id = "ses_abc"))))
        assertFalse(isHiddenBackgroundResult(text, listOf(SessionInfo(id = "ses_other"))))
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
        assertEquals("job_1", result.noticeId)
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
