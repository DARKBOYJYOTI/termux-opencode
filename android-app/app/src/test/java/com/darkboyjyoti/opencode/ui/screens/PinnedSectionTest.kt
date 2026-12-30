package com.darkboyjyoti.opencode.ui.screens

import com.darkboyjyoti.opencode.data.SessionInfo
import com.darkboyjyoti.opencode.data.SessionLocation
import com.darkboyjyoti.opencode.data.SessionTime
import org.junit.Assert.assertEquals
import org.junit.Test

class PinnedSectionTest {
    @Test fun pinnedHeaderOwnsTheTopOfTheListOnlyWhenPinnedChatsExist() {
        assertEquals(
            DrawerListSection.PINNED,
            resolveDrawerListSection(
                hasPinned = true,
                activeDirBlank = false,
                hasOtherFolders = true,
                firstVisibleKey = "pin_ses_1",
                otherHeaderPassed = false,
            ),
        )
        assertEquals(
            DrawerListSection.FOLDER,
            resolveDrawerListSection(
                hasPinned = false,
                activeDirBlank = false,
                hasOtherFolders = false,
                firstVisibleKey = "fld_ses_1",
                otherHeaderPassed = false,
            ),
        )
    }

    @Test fun scrollingPastPinnedRowsRestoresFolderThenRecentHeaders() {
        assertEquals(
            DrawerListSection.FOLDER,
            resolveDrawerListSection(
                hasPinned = true,
                activeDirBlank = false,
                hasOtherFolders = true,
                firstVisibleKey = "folder_section_header",
                otherHeaderPassed = false,
            ),
        )
        assertEquals(
            DrawerListSection.RECENT,
            resolveDrawerListSection(
                hasPinned = true,
                activeDirBlank = false,
                hasOtherFolders = true,
                firstVisibleKey = "oth_ses_9",
                otherHeaderPassed = true,
            ),
        )
    }

    @Test fun blankActiveDirectoryUsesRecentForUnpinnedRows() {
        assertEquals(
            DrawerListSection.RECENT,
            resolveDrawerListSection(
                hasPinned = false,
                activeDirBlank = true,
                hasOtherFolders = false,
                firstVisibleKey = "fld_ses_2",
                otherHeaderPassed = false,
            ),
        )
        assertEquals(
            DrawerListSection.PINNED,
            resolveDrawerListSection(
                hasPinned = true,
                activeDirBlank = true,
                hasOtherFolders = false,
                firstVisibleKey = "pin_ses_2",
                otherHeaderPassed = false,
            ),
        )
    }

    @Test fun allSessionsGroupingKeepsPinnedChatsInsideTheirFolders() {
        val pinned = SessionInfo(
            id = "s1",
            title = "Pinned chat",
            location = SessionLocation(directory = "/work/alpha"),
            time = SessionTime(updated = 20.0),
        )
        val regular = SessionInfo(
            id = "s2",
            title = "Regular chat",
            location = SessionLocation(directory = "/work/alpha"),
            time = SessionTime(updated = 10.0),
        )
        val active = SessionInfo(
            id = "s3",
            title = "Active workspace chat",
            location = SessionLocation(directory = "/work/beta"),
            time = SessionTime(updated = 30.0),
        )
        val groups = groupSessionsByFolder(
            sessions = listOf(pinned, regular, active),
            folderLabel = { session ->
                val dir = session.location?.directory
                (dir?.trimEnd('/')?.substringAfterLast('/') ?: "General") to dir
            },
            activeDirNorm = "/work/beta",
        )
        assertEquals(2, groups.size)
        assertEquals("/work/beta", groups[0].first.second)
        assertEquals(listOf("s3"), groups[0].second.map { it.id })
        assertEquals("/work/alpha", groups[1].first.second)
        assertEquals(setOf("s1", "s2"), groups[1].second.map { it.id }.toSet())
    }
}
