package com.darkboyjyoti.opencode.ui.screens

import com.darkboyjyoti.opencode.data.ChatMessage
import com.darkboyjyoti.opencode.data.ChatPart
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
        assertEquals(listOf("Latest question", "Latest answer"), defaultOutline.map { it.title })
        assertEquals(listOf("m3", "m4"), defaultOutline.map { it.messageId })

        val fullOutline = buildConversationOutline(messages, includeEarlier = true)
        assertEquals(listOf("Earlier question", "Latest question", "Latest answer"), fullOutline.map { it.title })
        assertEquals(listOf("m1", "m3", "m4"), fullOutline.map { it.messageId })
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
        assertEquals(
            listOf("First question", "Second question", "Final answer"),
            buildConversationOutline(messages, includeEarlier = true).map { it.title },
        )
    }

    @Test fun outlineWithoutCompactionOrOlderMessagesHasNoEarlierToggle() {
        val plain = listOf(ChatMessage("m1", "user", text = "Hello"))
        assertEquals(listOf("Hello"), buildConversationOutline(plain).map { it.title })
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
}
