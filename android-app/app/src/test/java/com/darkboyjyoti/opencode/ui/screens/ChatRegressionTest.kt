package com.darkboyjyoti.opencode.ui.screens

import com.darkboyjyoti.opencode.ui.*
import org.junit.Assert.*
import org.junit.Test
import okio.Buffer
import kotlinx.serialization.json.*
import com.darkboyjyoti.opencode.data.*

class ChatRegressionTest {
    @Test fun rawRunningNoticeDoesNotDuplicateLiveJob() {
        val job = BackgroundShell("sh_1", "build", "running", jobId = "job_1")
        val message = ChatMessage("m", "user",
            text = """<background-result kind="shell" id="job_1" state="running" command="build"></background-result>""")
        assertTrue(liveRunningShellsForChat(listOf(job), listOf(message)).isEmpty())
    }

    @Test fun mixedResultsDoNotConsumePromptNumbersAfterPagination() {
        val rows = buildChatListRows(listOf(
            ChatMessage("a", "user", text = "first"),
            ChatMessage("b", "user", text = """<background-result kind="subagent" id="ses_1" state="completed"/>"""),
            ChatMessage("c", "user", text = "next"),
        ), false)
        assertEquals(listOf(0, -1, 1), rows.map { it.userOrdinal })
    }

    @Test fun adjacentResultsAndLiveJobsShareMeasuredRowsWithoutBecomingPrompts() {
        val shell = BackgroundShell("sh1", "cmd", "cancelled")
        val child = SessionInfo("ses_1", title = "Review")
        val messages = listOf(
            ChatMessage("a", "background_shell", backgroundShell = shell),
            ChatMessage("b", "user", text = """<background-result kind="subagent" id="ses_1" state="completed">ok</background-result>"""),
            ChatMessage("c", "user", text = "actual prompt"),
            ChatMessage("d", "background_shell", backgroundShell = shell.copy(shellId = "sh2")),
        )
        val rows = buildChatListRows(messages, false, children = listOf(child),
            livePills = listOf(BackgroundResultPill("subagent", "ses_2", stateTag = "running")))
        assertEquals(3, rows.size)
        assertEquals(listOf(-1, 0, -1), rows.map { it.userOrdinal })
        assertEquals(listOf("bg shell", "subagent"), (rows.first() as ChatListRow.Pills).items.map { it.label })
        assertEquals("running", (rows.last() as ChatListRow.Pills).items.last().stateTag)
    }

    @Test fun dockMustBeIncludedBeforeBottomRestore() {
        assertFalse(restoreReady(355, 12, 12, 4, 4))
        assertFalse(restoreReady(0, 12, 12, 4, 4))
        assertFalse(restoreReady(355, 12, 367, 3, 4))
        assertTrue(restoreReady(355, 12, 367, 4, 4))
    }

    @Test fun readerTracksKeyAfterPrependWhileBottomTracksNewMessages() {
        val saved = ChatBookmark(1, 73, "b", false)
        val keys = listOf("older", "a", "b", "new")
        assertEquals(2 to 73, saved.resolve(keys))
        assertEquals(0 to 73, saved.resolve(listOf("a")))
        assertEquals(null, saved.copy(bottom = true).resolve(keys))
    }

    @Test fun footerKeepsSpaceUntilLastPage() {
        assertTrue(outlineFooterVisible("", true, true))
        assertTrue(outlineFooterVisible("", true, false))
        assertTrue(outlineFooterVisible("", false, true))
        assertFalse(outlineFooterVisible("", false, false))
        assertFalse(outlineFooterVisible("query", true, true))
    }

    @Test fun outlineListSpinnerShowsOnlyWhileLoadingWithoutSearch() {
        assertTrue(outlineListLoadingVisible("", true))
        assertFalse(outlineListLoadingVisible("", false))
        assertFalse(outlineListLoadingVisible("query", true))
    }

    @Test fun sessionRestoreRunsOnlyOnMatchingServerWithoutActiveSession() {
        val target = SessionRestoreTarget("srv_1", "ses_abc")
        assertTrue(shouldRestoreSavedSession(target, "srv_1", hasCurrentSession = false, onChatScreen = true))
        assertFalse(shouldRestoreSavedSession(target, "srv_2", hasCurrentSession = false, onChatScreen = true))
        assertFalse(shouldRestoreSavedSession(target, "srv_1", hasCurrentSession = true, onChatScreen = true))
        assertFalse(shouldRestoreSavedSession(target, "srv_1", hasCurrentSession = false, onChatScreen = false))
        assertFalse(shouldRestoreSavedSession(null, "srv_1", hasCurrentSession = false, onChatScreen = true))
        assertFalse(shouldRestoreSavedSession(SessionRestoreTarget("srv_1", "  "), "srv_1", hasCurrentSession = false, onChatScreen = true))
    }

    @Test fun headerActionRunsOnlyAfterDismissAndOnlyOnce() {
        val menu = ChatMenuState()
        var count = 0
        menu.open()
        menu.dismiss { count++ }
        assertFalse(menu.expanded)
        assertEquals(0, count)
        menu.exited()
        menu.exited()
        assertEquals(1, count)
        menu.open()
        menu.dismiss { count++ }
        menu.open()
        menu.exited()
        assertEquals(1, count)
    }

    @Test fun largeTextAndSelectionsSurviveWithoutInlineDraftPayloads() {
        assertEquals(20 * 1024 * 1024, DIRECT_ATTACHMENT_BYTES)
        assertEquals(25, selectedFiles((1..25).toList() + 1).size)
        val dir = java.nio.file.Files.createTempDirectory("attachments").toFile()
        try {
            val bytes = ByteArray(2 * 1024 * 1024 + 3) { 65 }
            val file = stageAttachment(dir, bytes.inputStream(), "a\"b.txt", false)
            assertTrue(file.uri.length < 150)
            assertEquals(file.uri, stageAttachment(dir, bytes.inputStream(), file.name, false).uri)
            val out = Buffer()
            promptBody(dir, "hello\"", listOf(file)).writeTo(out)
            val body = Json.parseToJsonElement(out.readUtf8()).jsonObject
            assertEquals("hello\"", body.getValue("text").jsonPrimitive.content)
            val item = body.getValue("files").jsonArray.single().jsonObject
            assertEquals(file.name, item.getValue("name").jsonPrimitive.content)
            assertArrayEquals(bytes, java.util.Base64.getDecoder().decode(item.getValue("uri").jsonPrimitive.content.substringAfter(',')))
            assertThrows(IllegalArgumentException::class.java) {
                stageAttachment(dir, byteArrayOf(1,0,2).inputStream(), "binary", false)
            }
            assertThrows(IllegalArgumentException::class.java) {
                stageAttachment(dir, ByteArray(DIRECT_ATTACHMENT_BYTES + 1).inputStream(), "huge", false)
            }
            assertEquals(1, dir.listFiles()!!.size)
            val ref = PromptAttachment("r", "file:///server/log", "log", "file")
            val mixed = Buffer()
            promptBody(dir, "", listOf(file, ref, file)).writeTo(mixed)
            val items = Json.parseToJsonElement(mixed.readUtf8()).jsonObject.getValue("files").jsonArray
            assertEquals(3, items.size)
            assertEquals(ref.uri, items[1].jsonObject.getValue("uri").jsonPrimitive.content)
            assertEquals(items[0], items[2])
            assertThrows(IllegalArgumentException::class.java) {
                file.copy(blobKey = "../outside").localFile(dir)
            }
            assertThrows(java.util.concurrent.CancellationException::class.java) {
                stageAttachment(dir, bytes.inputStream(), "cancel", false) {
                    throw java.util.concurrent.CancellationException()
                }
            }
            assertEquals(1, dir.listFiles()!!.size)
        } finally {
            dir.deleteRecursively()
        }
    }
}
