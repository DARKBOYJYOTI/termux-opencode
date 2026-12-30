package com.darkboyjyoti.opencode.ui.screens

import com.darkboyjyoti.opencode.data.ChatMessage
import com.darkboyjyoti.opencode.data.ChatPart
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ConversationOutlineTest {
    @Test fun outlineDefaultsToMessagesAfterLatestCompaction() {
        val messages = listOf(
            ChatMessage("m1", "user", text = "Earlier question"),
            ChatMessage("m2", "compaction", text = "Context compacted"),
            ChatMessage("m3", "user", text = "Latest question"),
            ChatMessage("m4", "assistant", parts = listOf(ChatPart.Text("## Latest answer"))),
        )
        val defaultOutline = buildConversationOutline(messages)
        assertEquals(listOf("Latest answer", "Latest question"), defaultOutline.map { it.title })
        assertEquals(listOf("m4", "m3"), defaultOutline.map { it.messageId })
        assertEquals(0, conversationOutlineInitialIndex(defaultOutline))

        val fullOutline = buildConversationOutline(messages, includeEarlier = true)
        assertEquals(listOf("Latest answer", "Latest question", "Earlier question"), fullOutline.map { it.title })
        assertEquals(listOf("m4", "m3", "m1"), fullOutline.map { it.messageId })
        assertEquals(listOf(false, false, true), fullOutline.map { it.isEarlier })
        assertEquals(0, conversationOutlineInitialIndex(fullOutline))
        assertTrue(hasEarlierConversationOutline(messages))
    }

    @Test fun outlineUsesOnlyTheLatestCompactionScope() {
        val messages = listOf(
            ChatMessage("m1", "user", text = "First question"),
            ChatMessage("m2", "compaction", text = "First compact"),
            ChatMessage("m3", "user", text = "Second question"),
            ChatMessage("m4", "compaction", text = "Second compact"),
            ChatMessage("m5", "assistant", parts = listOf(ChatPart.Text("Final answer"))),
        )
        assertEquals(listOf("Final answer"), buildConversationOutline(messages).map { it.title })
        val full = buildConversationOutline(messages, includeEarlier = true)
        assertEquals(
            listOf("Final answer", "Second question", "First question"),
            full.map { it.title },
        )
        assertEquals(listOf(false, true, true), full.map { it.isEarlier })
        assertEquals(0, conversationOutlineInitialIndex(full))
    }

    @Test fun outlineWithoutCompactionOrOlderMessagesHasNoEarlierItems() {
        val plain = listOf(ChatMessage("m1", "user", text = "Hello"))
        val full = buildConversationOutline(plain, includeEarlier = true)
        assertEquals(listOf("Hello"), full.map { it.title })
        assertFalse(full.any { it.isEarlier })
        assertEquals(0, conversationOutlineInitialIndex(full))
        assertFalse(hasEarlierConversationOutline(plain))
        assertFalse(hasEarlierConversationOutline(listOf(ChatMessage("m2", "compaction", text = "Compacted"))))
    }

    @Test fun outlineSearchMatchesTitleAndFullMessageText() {
        val longBody = "Summary line\n" + "x".repeat(120) + " hidden needle phrase"
        val messages = listOf(
            ChatMessage("m1", "user", text = "Build release"),
            ChatMessage("m2", "assistant", parts = listOf(ChatPart.Text(longBody))),
            ChatMessage("m3", "user", text = "Deploy update"),
        )
        val outline = buildConversationOutline(messages)
        assertEquals(outline, filterConversationOutline(outline, "   "))
        assertEquals(listOf("m1"), filterConversationOutline(outline, "RELEASE").map { it.messageId })
        assertEquals(listOf("m2"), filterConversationOutline(outline, "needle").map { it.messageId })
        assertEquals(listOf("m3"), filterConversationOutline(outline, "deploy").map { it.messageId })
        assertTrue(filterConversationOutline(outline, "missing").isEmpty())
    }

    @Test fun outlineSearchSplitsCurrentContextAndEarlierNewestFirst() {
        val messages = listOf(
            ChatMessage("e1", "user", text = "Earlier needle oldest"),
            ChatMessage("e2", "user", text = "Earlier needle newer"),
            ChatMessage("compaction", "compaction", text = "Context compacted"),
            ChatMessage("c1", "user", text = "Needle current oldest"),
            ChatMessage("c2", "assistant", parts = listOf(ChatPart.Text("Summary line\nneedle in body"))),
            ChatMessage("c3", "assistant", parts = listOf(ChatPart.Text("## Needle current newest"))),
        )
        val full = buildConversationOutline(messages, includeEarlier = true)
        val sections = searchConversationOutline(full, "NEEDLE")
        assertEquals(listOf("Current context", "Earlier"), sections.map { it.title })
        assertEquals(listOf("c3", "c2", "c1"), sections[0].items.map { it.messageId })
        assertEquals(listOf("e2", "e1"), sections[1].items.map { it.messageId })
        assertTrue(searchConversationOutline(full, "   ").isEmpty())
        assertTrue(searchConversationOutline(full, "missing").isEmpty())
    }

    @Test fun outlineSearchSnippetShowsMatchContextWithoutDuplicatingTitle() {
        val body = "Summary line\n" + "x".repeat(120) + " hidden needle phrase"
        val messages = listOf(
            ChatMessage("m1", "user", text = "Needle short prompt"),
            ChatMessage("m2", "assistant", parts = listOf(ChatPart.Text(body))),
        )
        val outline = buildConversationOutline(messages)
        val shortItem = outline.first { it.messageId == "m1" }
        val bodyItem = outline.first { it.messageId == "m2" }
        assertNull(conversationOutlineSearchSnippet(shortItem, "needle"))
        val snippet = conversationOutlineSearchSnippet(bodyItem, "needle", maxLength = 64)
        assertTrue(snippet != null && snippet.contains("needle", ignoreCase = true))
        assertTrue(snippet!!.startsWith("…"))
        assertTrue(snippet.contains("needle", ignoreCase = true))
        assertNull(conversationOutlineSearchSnippet(bodyItem, "missing"))
    }

    @Test fun outlineHighlightRangesAreCaseInsensitive() {
        assertEquals(listOf(0..5, 7..12), outlineHighlightRanges("Needle needle", "needle"))
        assertEquals(listOf(0..5), outlineHighlightRanges("Needle", "NeEdLe"))
        assertTrue(outlineHighlightRanges("Needle", "   ").isEmpty())
        assertTrue(outlineHighlightRanges("Needle", "missing").isEmpty())
    }

    @Test fun outlineAutoLoadPrefetchesNearBottomAndShortLists() {
        // Active scroll prefetches 8 items before the end.
        assertTrue(shouldAutoLoadOlderOutline("", true, false, false, true, 12, 20))
        assertFalse(shouldAutoLoadOlderOutline("", true, false, false, true, 11, 20))
        // After fling settles within 4 items of the end, background prefetch still runs.
        assertTrue(shouldAutoLoadOlderOutline("", true, false, false, false, 16, 20))
        assertFalse(shouldAutoLoadOlderOutline("", true, false, false, false, 15, 20))
        // Short non-scrollable list prefetches even when not scrolling.
        assertTrue(shouldAutoLoadOlderOutline("", true, false, false, false, 4, 5, canScrollForward = false))
        // Failed page only retries on active scroll near the end.
        assertFalse(shouldAutoLoadOlderOutline("", true, false, false, false, 19, 20, olderPageFailed = true))
        assertTrue(shouldAutoLoadOlderOutline("", true, false, false, true, 17, 20, olderPageFailed = true))
        assertFalse(shouldAutoLoadOlderOutline("", true, false, false, true, 16, 20, olderPageFailed = true))
        // Guard rails.
        assertFalse(shouldAutoLoadOlderOutline("needle", true, false, false, true, 19, 20))
        assertFalse(shouldAutoLoadOlderOutline("", false, false, false, true, 19, 20))
        assertFalse(shouldAutoLoadOlderOutline("", true, true, false, true, 19, 20))
        assertFalse(shouldAutoLoadOlderOutline("", true, false, true, true, 19, 20))
        assertFalse(shouldAutoLoadOlderOutline("", true, false, false, true, -1, 0))
    }

    @Test fun outlineKeepsScrollHintText() {
        assertEquals("Scroll down to load older context", OUTLINE_OLDER_CONTEXT_HINT)
    }

    @Test fun mergedAssistantOutlineTargetResolvesToGroupStart() {
        val messages = listOf(
            ChatMessage("u1", "user", text = "First"),
            ChatMessage("a1", "assistant", parts = listOf(ChatPart.Text("Part one"))),
            ChatMessage("a2", "assistant", parts = listOf(ChatPart.Text("Part two"))),
            ChatMessage("u2", "user", text = "Second"),
            ChatMessage("a3", "assistant", parts = listOf(ChatPart.Text("Final answer"))),
        )
        assertEquals("u1", resolveConversationOutlineTarget(messages, "u1"))
        assertEquals("a1", resolveConversationOutlineTarget(messages, "a1"))
        assertEquals("a1", resolveConversationOutlineTarget(messages, "a2"))
        assertEquals("u2", resolveConversationOutlineTarget(messages, "u2"))
        assertEquals("a3", resolveConversationOutlineTarget(messages, "a3"))
        assertNull(resolveConversationOutlineTarget(messages, "missing"))
    }
}
