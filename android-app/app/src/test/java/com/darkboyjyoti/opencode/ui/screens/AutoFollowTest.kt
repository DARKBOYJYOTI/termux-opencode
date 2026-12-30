package com.darkboyjyoti.opencode.ui.screens

import com.darkboyjyoti.opencode.data.ChatPart
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoFollowTest {
    @Test fun successfulRetryClearsEarlierFailureInCollapsedSummary() {
        val failed = ChatPart.ToolCall("a", "shell", "error")
        val retry = ChatPart.ToolCall("b", "shell", "completed")
        assertEquals("shell", summarizeStepGroup(listOf(failed, retry)).first)
        assertEquals("shell failed", summarizeStepGroup(listOf(retry, failed)).first)
        assertEquals("shell", summarizeStepGroup(listOf(failed), streaming = true).first)
        assertEquals("read", summarizeStepGroup(listOf(failed, retry.copy(name = "read"))).first)
        assertEquals("read", summarizeStepGroup(listOf(failed, retry.copy(name = "read", status = "running"))).first)
    }

    @Test fun summaryTapPreservesFollowButScrollingToOlderStepsPausesIt() {
        val sheet = AutoFollow(true)
        sheet.touch(preserveOnTap = true)
        sheet.release()
        assertTrue(sheet.enabled)
        sheet.touch(preserveOnTap = true)
        sheet.drag(12f)
        sheet.release()
        sheet.settle(false)
        assertFalse(sheet.enabled)
        sheet.touch(preserveOnTap = true)
        sheet.release()
        assertFalse(sheet.enabled)
    }

    @Test fun touchAndReleaseDoNotFollowEvenIfAlreadyAtEnd() {
        val follow = AutoFollow(true)
        follow.touch()
        assertFalse(follow.enabled)
        follow.release()
        follow.settle(atEnd = true)
        assertFalse(follow.enabled)
    }

    @Test fun manuallyReturningBetweenUpdatesResumesWithoutAnArrow() {
        val follow = AutoFollow(true)
        follow.touch()
        follow.drag(35f)
        follow.release()
        follow.settle(atEnd = false)
        assertFalse(follow.enabled)
        follow.touch()
        follow.drag(-92f)
        follow.release()
        follow.settle(atEnd = true)
        assertTrue(follow.enabled)
    }

    @Test fun flingReachingEndAfterReleaseResumes() {
        val follow = AutoFollow(false)
        follow.touch()
        follow.drag(-12f)
        follow.release()
        assertFalse(follow.enabled)
        follow.settle(atEnd = true)
        assertTrue(follow.enabled)
    }

    @Test fun reversingDirectionKeepsTheReaderPaused() {
        val follow = AutoFollow(true)
        follow.touch()
        follow.drag(-55f)
        follow.drag(22f)
        follow.release()
        follow.settle(atEnd = false)
        follow.settle(atEnd = true)
        assertFalse(follow.enabled)
    }

    @Test fun shortContentAndExactEndCountButOneHiddenPixelDoesNot() {
        assertTrue(contentEndReached(50, 260))
        assertTrue(contentEndReached(260, 260))
        assertFalse(contentEndReached(261, 260))
    }

    @Test fun newestFirstSheetStartsAtTopEvenWithLiveThinking() {
        assertTrue(summaryOrder(0, false).isEmpty())
        assertEquals(0, summaryOrder(27, false).indexOf(26))
        assertEquals(0, summaryOrder(27, true).indexOf(27))
        assertEquals(listOf(3, 2, 1, 0), summaryOrder(3, true))
        assertEquals(listOf(0), summaryOrder(0, true))
        assertEquals(listOf(2, 1, 0), summaryOrder(3, false))
    }

    @Test fun aTouchInOneViewDoesNotPauseAnotherView() {
        val chat = AutoFollow(true)
        val sheet = AutoFollow(true)
        sheet.touch()
        sheet.release()
        assertTrue(chat.enabled)
        assertFalse(sheet.enabled)
        sheet.resume()
        assertTrue(sheet.enabled)
    }

    @Test fun reachingTheEndWhileHeldWaitsForRelease() {
        val follow = AutoFollow(false)
        follow.touch()
        follow.drag(-10f)
        follow.moved(atEnd = true)
        assertFalse(follow.enabled)
        follow.release()
        assertTrue(follow.enabled)
    }

    @Test fun contentShrinkingAfterAnIncompleteFlingDoesNotResume() {
        val follow = AutoFollow(false)
        follow.touch()
        follow.drag(-12f)
        follow.release()
        follow.settle(atEnd = false)
        follow.moved(atEnd = true)
        assertFalse(follow.enabled)
    }

    @Test fun aNewTouchCancelsPendingResumeFromThePreviousFling() {
        val follow = AutoFollow(true)
        follow.touch()
        follow.drag(-32f)
        follow.release()
        follow.touch()
        follow.settle(atEnd = true)
        follow.release()
        assertFalse(follow.enabled)
    }

    @Test fun pausingForTextSelectionStopsFollowingUntilExplicitResume() {
        val follow = AutoFollow(true)
        follow.pause()
        follow.settle(atEnd = true)
        assertFalse(follow.enabled)
        follow.resume()
        assertTrue(follow.enabled)
    }

    @Test fun endingATurnPausesFollowUntilTheNextPromptResumesIt() {
        val follow = AutoFollow(false)
        follow.resume()
        assertTrue(follow.enabled)
        follow.pause()
        assertFalse(follow.enabled)
        follow.settle(atEnd = true)
        assertFalse(follow.enabled)
        follow.resume()
        assertTrue(follow.enabled)
    }
}
