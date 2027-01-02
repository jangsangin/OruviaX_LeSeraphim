package com.mi.oruviax.launcher

import com.mi.oruviax.launcher.icons.FolderAnchor
import com.mi.oruviax.launcher.icons.PagePreview
import com.mi.oruviax.launcher.icons.PageSpan
import com.mi.oruviax.launcher.icons.PendingFolderInsert
import org.junit.Assert.*
import org.junit.Test

class PageReturnTest {
    @Test fun lastUnstackedSlotStaysOnThisPageUntilAnotherItemIsAdded() {
        val preview = PagePreview(PageSpan(2, 4)) // 3 × 6 with stride 17
        assertEquals(0, preview.pageForRank(17, 18))
        assertEquals(1, preview.pageForRank(17, 19))
        assertEquals(1, preview.pageForRank(34, 35))
        assertEquals(2, preview.pageForRank(34, 36))
        assertNull(preview.pageForRank(-1, 36))
        assertNull(preview.pageForRank(36, 36))
        assertNull(preview.pageForRank(0, 0))
    }

    @Test fun everyReturnTargetIsAnIndividualIconOnTheChosenPreviewPage() {
        for (x in 1..5) for (y in 1..8) {
            val span = PageSpan(x, y)
            if (!span.extended) continue
            val preview = PagePreview(span)
            for (size in 1..180) for (rank in 0 until size) {
                val page = requireNotNull(preview.pageForRank(rank, size))
                val window = preview.window(page, size)
                assertTrue(rank in window.start until window.stack)
            }
        }
    }

    @Test fun folderUsesTheOriginalCornerEvenAtTheLastCellOfAnExpandedIcon() {
        val anchor = FolderAnchor(1, 2, PageSpan(3, 5))
        val point = intArrayOf(3, 6)
        assertTrue(anchor.covers(3, 6))
        assertFalse(anchor.covers(4, 6))
        assertFalse(anchor.covers(3, 7))
        assertFalse(FolderAnchor(0, 0, PageSpan(2, 2)).covers(1, 1))
        assertEquals(true, anchor.withTarget(point) {
            assertArrayEquals(intArrayOf(1, 2), point)
            true
        })
        assertArrayEquals(intArrayOf(1, 2), point)
        assertEquals(PageSpan(2, 2), anchor.size.native)
        assertEquals(PageSpan(1, 2), PageSpan(1, 7).native)
        assertEquals(PageSpan(2, 1), PageSpan(4, 1).native)
    }

    @Test fun rejectedOrInterruptedMergeLeavesNormalPlacementUntouched() {
        val anchor = FolderAnchor(0, 0, PageSpan(4, 7))
        val point = intArrayOf(3, 6)
        assertEquals(false, anchor.withTarget(point) { false })
        assertArrayEquals(intArrayOf(3, 6), point)
        assertTrue(runCatching { anchor.withTarget(point) { error("interrupted") } }.isFailure)
        assertArrayEquals(intArrayOf(3, 6), point)
    }

    @Test fun onlyTheConfirmedMemberLosesItsPreviousDesktopSize() {
        val insert = PendingFolderInsert("12/10/app", 263)
        assertTrue(insert.committed(22, 22, "12/10/app", 263, true))
        assertFalse(insert.committed(22, -100, "12/10/app", 263, true))
        assertFalse(insert.committed(-1, -1, "12/10/app", 263, true))
        assertFalse(insert.committed(22, 22, "12/10/app", 263, false))
        assertFalse(insert.committed(22, 22, "12/11/app", 263, true))
        assertFalse(insert.committed(22, 22, "12/10/app", 262, true))
    }
}
