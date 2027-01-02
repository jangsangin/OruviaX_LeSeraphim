package com.mi.oruviax.launcher

import com.mi.oruviax.launcher.icons.PagePull
import com.mi.oruviax.launcher.icons.PagePreview
import com.mi.oruviax.launcher.icons.PageSlots
import com.mi.oruviax.launcher.icons.PageSpan
import org.junit.Assert.*
import org.junit.Test

class PageSlotTest {
    private class Entry(val rank: Int)

    @Test fun onlyTheOpenPageMovesEvenWhenTheDesktopShowsAllThreePages() {
        val preview = PagePreview(PageSpan(4, 5))
        val all = List(26) { it * 37 + 6 }
        val first = requireNotNull(preview.transitionLayout(0, 12, all, all.take(12)))
        val second = requireNotNull(preview.transitionLayout(1, 12, all, all.subList(12, 24)))
        val third = requireNotNull(preview.transitionLayout(2, 12, all, all.takeLast(2).reversed()))
        assertEquals((0..11).toList(), first.moving)
        assertEquals((12..25).toList(), first.stationary)
        assertEquals((12..23).toList(), second.moving)
        assertEquals((0..11).toList() + listOf(24, 25), second.stationary)
        assertEquals(listOf(25, 24), third.moving)
        assertEquals((0..23).toList(), third.stationary)
    }

    @Test fun aChildBeyondTheStackKeepsItsOwnArtworkAndTheNextPreviewHasLocalSlots() {
        val preview = PagePreview(PageSpan(2, 4))
        val ids = (0..25).toList()
        val second = requireNotNull(preview.transitionLayout(1, 12, ids, ids.subList(12, 24)))
        assertEquals(0, second.page)
        assertEquals((12..20).toList() + listOf(null, null, null), second.moving)
        assertEquals((0..11).toList(), second.stationary)
        val third = requireNotNull(preview.transitionLayout(2, 12, ids, ids.takeLast(2)))
        assertEquals(1, third.page)
        assertEquals(listOf(7, 8), third.moving)
        assertEquals((17..23).toList(), third.stationary.map { third.previewIds[it] })
    }

    @Test fun openingUsesTheTappedPreviewNotThePageChosenForClosing() {
        val preview = PagePreview(PageSpan(2, 4))
        val ids = (0..25).toList()
        val children = ids.subList(12, 24)
        val opening = requireNotNull(preview.transitionLayout(1, 12, ids, children, sourcePage = 1))
        assertEquals((17..25).toList(), opening.previewIds)
        assertEquals(List(5) { null } + (0..6), opening.moving)
        assertEquals(listOf(7, 8), opening.stationary)
        assertEquals(0, preview.transitionLayout(1, 12, ids, children)?.page)
        assertNull(preview.transitionLayout(1, 12, ids, children, sourcePage = -1))
        assertNull(preview.transitionLayout(1, 12, ids, children, sourcePage = 2))
        assertNull(preview.transitionLayout(0, 12, ids, ids.take(12), sourcePage = 1))
    }

    @Test fun aNarrowScrolledPreviewDoesNotLendOtherPagesTheirArtwork() {
        val preview = PagePreview(PageSpan(1, 4))
        val ids = (0..25).toList()
        val children = ids.subList(12, 24).reversed()
        val opening = requireNotNull(preview.transitionLayout(1, 12, ids, children, sourcePage = 4))
        assertEquals((20..25).toList(), opening.previewIds)
        assertEquals(listOf(3, 2, 1, 0) + List(8) { null }, opening.moving)
        assertEquals(listOf(4, 5), opening.stationary)
    }

    @Test fun narrowPreviewsUseLocalSlotsEvenWhenOnlyOneOpenPageIsNeeded() {
        val preview = PagePreview(PageSpan(1, 4))
        val ids = (0..9).toList()
        val opening = requireNotNull(preview.transitionLayout(0, 12, ids, ids, sourcePage = 1))
        assertEquals(List(5) { null } + (0..4), opening.moving)
        assertTrue(opening.stationary.isEmpty())
        val closing = requireNotNull(preview.transitionLayout(0, 12, ids, ids))
        assertEquals((0..8).toList() + listOf(null), closing.moving)
        assertTrue(closing.stationary.isEmpty())
        val all = (0..25).toList()
        val middle = requireNotNull(preview.transitionLayout(1, 12, all, all.subList(12, 24)))
        assertEquals(2, middle.page)
        assertEquals((2..8).toList() + List(5) { null }, middle.moving)
        assertEquals(listOf(0, 1), middle.stationary)
    }

    @Test fun anInterruptedBindCannotSubstituteIconsFromAnotherPage() {
        val preview = PagePreview(PageSpan(4, 5))
        val all = (0..25).toList()
        assertNull(preview.transitionLayout(2, 12, all, listOf(24, 24)))
        assertNull(preview.transitionLayout(2, 12, all, listOf(24, 13)))
        assertNull(preview.transitionLayout(2, 12, all, listOf(24, 88)))
        assertNull(preview.transitionLayout(2, 12, all, listOf(24)))
        assertNull(preview.transitionLayout(2, 12, all + 0, listOf(24, 25, 0)))
        assertNull(preview.transitionLayout(2, 12, all + -1, listOf(24, 25, -1)))
        assertNull(preview.transitionLayout(-1, 12, all, emptyList()))
        assertNull(preview.transitionLayout(Int.MAX_VALUE, 12, all, listOf(25)))
        assertNull(preview.transitionLayout(0, 12, all.take(11), all.take(11)))
    }

    @Test fun moreSpaceMeansMorePlacesIncludingLongStrips() {
        for ((span, expected) in mapOf(
            PageSpan(2, 1) to 2, PageSpan(2, 2) to 3, PageSpan(3, 2) to 5,
            PageSpan(2, 3) to 5, PageSpan(4, 7) to 27, PageSpan(3, 1) to 3,
            PageSpan(1, 7) to 9, PageSpan(4, 1) to 5,
        )) assertEquals(expected, PageSlots(span).count - 1)
    }

    @Test fun shortcutRowsAndPaddingFitTheRecyclerView() {
        for (x in 1..7) for (y in 1..10) {
            val grid = PageSlots(PageSpan(x, y))
            val width = x * 266 - 45
            val height = y * 303 - 68
            val box = requireNotNull(grid.geometry(width, height))
            val child = box.icon + box.inset * 2
            assertTrue(box.icon > 0 && box.left >= 0 && box.top >= 0)
            assertTrue(2 * box.left + grid.columns * child in width - 1..width)
            assertTrue(2 * box.top + grid.rows * child in height - 1..height)
        }
        assertNull(PageSlots(PageSpan(4, 6)).geometry(3, 800))
    }

    @Test fun editingSmallGridRetainsHiddenShortcutsAndHoles() {
        val app = Entry(0)
        val visible = Entry(2)
        val far = Entry(19)
        val last = Entry(27)
        val small = PageSlots(PageSpan(2, 2))
        val start = small.arrange(app, listOf(far, visible, last, app), Entry::rank)
        assertEquals(listOf(app, null, visible, null), start.take(small.count))
        val added = Entry(1)
        val contents = start.filterNotNull().minus(visible).plus(added)
        val restored = PageSlots(PageSpan(4, 7)).arrange(app, contents, Entry::rank)
        assertEquals(listOf(app, added, null, null), restored.take(4))
        assertSame(far, restored[19])
        assertSame(last, restored[27])
        assertEquals(contents.toSet(), restored.filterNotNull().toSet())
    }

    @Test fun theFourthCellIsHiddenOnAStripEvenWithOnlyOneShortcut() {
        val app = Entry(0)
        val last = Entry(3)
        val sparse = listOf(app, last)
        assertFalse(PageSlots(PageSpan(2, 2)).needsLayout(sparse, Entry::rank))
        for (size in listOf(PageSpan(1, 2), PageSpan(2, 1))) {
            val grid = PageSlots(size)
            assertFalse(grid.needsLayout(listOf(app, Entry(2)), Entry::rank))
            assertTrue(grid.needsLayout(sparse, Entry::rank))
            val slots = grid.arrange(app, sparse, Entry::rank)
            assertEquals(listOf(app, null, null), slots.take(grid.count))
            assertSame(last, slots[3])
        }
    }

    @Test fun duplicatesAndInvalidRanksNeverDisplaceAValidEntry() {
        val app = Entry(3)
        val valid = Entry(3)
        val values = listOf(Entry(-1), app, Entry(0), valid, Entry(3), Entry(Int.MAX_VALUE))
        val cells = PageSlots(PageSpan(3, 2)).arrange(app, values, Entry::rank)
        assertSame(app, cells.first())
        assertSame(valid, cells[3])
        assertEquals(values.size, cells.size)
        assertEquals(values.toSet(), cells.toSet())
    }

    @Test fun dragFromFullToHalfAndBackUsesOneOriginEvenAfterSpringSettles() {
        val full = PageSpan(4, 5)
        val narrow = PageSpan(2, 5)
        val pull = PagePull(full, PageSpan(4, 7), 270, 298, false, 1000, 1750)
        assertEquals(narrow, pull.at(455, 1750, full))
        assertEquals(narrow, pull.at(455, 1750, narrow))
        assertEquals(full, pull.at(1000, 1750, narrow))
        assertEquals(full, pull.at(1000, 1750, full))
        assertEquals(PageSpan(3, 7), pull.at(728, 2346, full))
        assertEquals(PageSpan(3, 7), pull.at(728, 2346, PageSpan(3, 7)))
    }
}
