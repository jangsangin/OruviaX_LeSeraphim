package com.mi.oruviax.launcher

import com.mi.oruviax.launcher.icons.*
import org.junit.Assert.*
import org.junit.Test

class FullPageGuardTest {
    private val full = PageSpan(4, 7)
    private val home = PageSpan(2, 2)
    private val one = PageSpan(1, 1)
    private fun grid() = Array(4) { BooleanArray(7) }

    @Test fun lateBindsOnlyReleaseBorrowedCellsOnTheMatchingScreen() {
        val live = PageTile(0, 0, full, home, full)
        val next = PagePlacement(13, 4, 3, 6, one)
        fun reserve(other: PagePlacement) = live.beforeBind(12, 4, listOf(other))
        assertEquals(home, reserve(next))
        assertEquals(home, reserve(next.copy(x = 0, y = 2)))
        assertEquals(home, reserve(next.copy(x = 2, y = 0)))
        assertEquals(full, reserve(next.copy(x = 1, y = 1)))
        assertEquals(full, reserve(next.copy(id = 12)))
        assertEquals(full, reserve(next.copy(screen = 5)))
        assertEquals(full, reserve(next.copy(x = 4)))
        assertEquals(full, reserve(next.copy(y = 7)))
        assertEquals(full, reserve(next.copy(x = -1)))
        assertEquals(home, PageTile(0, 0, home).beforeBind(12, 4, listOf(next)))
    }

    @Test fun lateBindReleasesBothMapsAndRestoresOnlyAfterTheNewItemLeaves() {
        val maps = listOf(grid(), grid())
        val live = PageTile(0, 0, full, home, full)
        for (map in maps) live.cells(full) { x, y -> map[x][y] = true }
        val next = PagePlacement(4, 7, 3, 6, one)
        PageGrid.apply(listOf(live), listOf(live.beforeBind(3, 7, listOf(next))), maps) {}
        for (map in maps) for (x in 0..3) for (y in 0..6) assertEquals(x < 2 && y < 2, map[x][y])
        val resting = live.copy(current = home)
        val added = PageTile(3, 6, one)
        assertEquals(listOf(home, one), PageGrid.resolve(full, listOf(resting, added)) { _, _ -> false })
        assertEquals(listOf(full), PageGrid.resolve(full, listOf(resting)) { _, _ -> false })
    }

    @Test fun everyBorrowedCellHonoursVisibleNeighboursAndUnboundReservations() {
        var cases = 0
        for (w in 1..4) for (h in 1..7) {
            val span = PageSpan(w, h)
            if (!span.extended) continue
            val base = span.native
            val app = PageTile(0, 0, base, base, span)
            assertEquals(listOf(span), PageGrid.resolve(full, listOf(app)) { _, _ -> false })
            for (x in 0 until w) for (y in 0 until h) {
                if (x < base.x && y < base.y) continue
                val other = PageTile(x, y, one)
                for (tile in listOf(app, app.copy(current = span))) {
                    assertEquals(listOf(base, one), PageGrid.resolve(full, listOf(tile, other)) { _, _ -> false })
                    assertEquals(listOf(one, base), PageGrid.resolve(full, listOf(other, tile)) { _, _ -> true })
                }
                assertEquals(listOf(base), PageGrid.resolve(full, listOf(app)) { i, j -> x == i && y == j })
                cases++
            }
        }
        assertEquals(189, cases)
    }

    @Test fun committedAndTemporaryMapsAreRestoredOnFailure() {
        val maps = listOf(grid(), grid())
        val tiles = listOf(PageTile(0, 0, full, home), PageTile(3, 6, one))
        tiles.first().cells(full) { x, y -> maps[0][x][y] = true }
        maps[1][3][6] = true
        val resolved = PageGrid.resolve(full, tiles) { _, _ -> true }!!
        val originals = maps.map { map -> Array(4) { map[it].clone() } }
        assertThrows(IllegalStateException::class.java) {
            PageGrid.apply(tiles, resolved, maps) { error("rebind failed") }
        }
        maps.forEachIndexed { index, map -> assertTrue(map.contentDeepEquals(originals[index])) }
        PageGrid.apply(tiles, resolved, maps) {}
        for (map in maps) for (x in 0..3) for (y in 0..6) {
            assertEquals((x < 2 && y < 2) || (x == 3 && y == 6), map[x][y])
        }
    }

    @Test fun shrinkingReleasesOnlyPreviouslyBorrowedCellsAndKeepsNewResidents() {
        val old = PageTile(0, 0, PageSpan(3, 6), home)
        val app = PageTile(0, 0, home)
        val neighbour = PageTile(2, 5, one)
        val other = PageTile(3, 6, one)
        val maps = listOf(grid(), grid())
        for (map in maps) old.cells(old.current) { x, y -> map[x][y] = true }
        maps[0][3][6] = true
        maps[1][3][1] = true
        PageGrid.apply(listOf(app, neighbour, other), listOf(home, one, one), maps, listOf(old)) {}
        for (map in maps) {
            assertTrue(map[2][5])
            assertTrue(map[1][1])
            assertFalse(map[1][5])
            assertFalse(map[2][1])
        }
        assertTrue(maps[0][3][6])
        assertFalse(maps[1][3][6])
        assertTrue(maps[1][3][1])
    }

    @Test fun existingExtensionWinsBorrowedCellsAndWidgetsAlwaysWinAnchors() {
        val wide = PageTile(0, 3, home, home, PageSpan(4, 2))
        val tall = PageTile(2, 0, PageSpan(2, 7), home)
        assertEquals(listOf(home, tall.current), PageGrid.resolve(full, listOf(wide, tall)) { _, _ -> false })
        val widget = PageTile(2, 5, PageSpan(2, 2))
        assertEquals(listOf(wide.desired, home, widget.current),
            PageGrid.resolve(full, listOf(wide, tall, widget)) { _, _ -> false })
        assertNull(PageGrid.resolve(full, listOf(wide, wide)) { _, _ -> false })
        assertNull(PageGrid.resolve(full, listOf(tall.copy(y = 1))) { _, _ -> false })
        assertEquals(listOf(home), PageGrid.resolve(full, listOf(wide.copy(x = 1))) { _, _ -> false })
    }

    @Test fun onlySuccessfulReleaseForTheSameItemAndFinalSpanCanReplaceSavedSize() {
        assertNull(PageCommit.released("a", home, home, false))
        assertNull(PageCommit.released("a", full, one, true))
        val saved = PageCommit.released("a", home, full, false)!!
        assertTrue(saved.matches("a", full))
        assertFalse(saved.matches("b", full))
        assertFalse(saved.matches("a", home))
        assertTrue(PageCommit.released("a", full, home, false)!!.matches("a", home))
    }

    @Test fun artworkKeysAndRasterSizesStayIndependentOfStockVariants() {
        val keys = mutableSetOf<Int>()
        for (w in 1..6) for (h in 1..10) {
            val size = PageSpan(w, h)
            if (!size.extended) continue
            val key = PageImage.key(size)
            assertTrue(PageImage.isExtension(key))
            assertTrue(keys.add(key))
            val width = w * 270 - 60
            val height = h * 300 - 120
            val (x, y) = PageImage.raster(width, height)
            assertTrue(maxOf(x, y) <= 2048 && x * y <= 1048576)
            assertEquals(width.toDouble() / height, x.toDouble() / y, .05)
            assertEquals(40, PageImage.inset(40, h * 300, height))
        }
        for (i in -1..3) assertFalse(PageImage.isExtension(i))
        assertEquals(PageSpan(1, 2), PageImage.variant(1020, 1980))
        assertEquals(PageSpan(2, 1), PageImage.variant(1020, 180))
        assertEquals(home, PageImage.variant(480, 480))
        assertEquals(0, PageImage.inset(50, 100, 120))
    }

    @Test fun openPagesAndClosedPagesUseTheirOwnCapacities() {
        val plan = PagePreview(full)
        assertEquals(0, plan.closeFrom(1, 12, 20))
        assertEquals(0, plan.closeFrom(1, 12, 70))
        assertEquals(1, plan.closeFrom(5, 12, 70))
        assertEquals(1, plan.pages(60))
        assertEquals(2, plan.pages(61))
        assertEquals(2, plan.pages(119))
        assertEquals(3, plan.pages(120))
        assertEquals(PagePreview.Window(0, 59, 63), plan.window(0, 70))
        assertEquals(PagePreview.Window(59, 70, 70), plan.window(1, 70))
        assertEquals(PagePreview.Window(12, 20, 20), plan.window(1, 20, 12))
        assertEquals(PagePreview.Window(0, 0, 0), plan.window(1, 60))
        assertEquals(PagePreview.Window(0, 60, 60), plan.window(0, 60))
    }

    @Test fun openingOnlyAnimatesTheCurrentPageEvenIfAllPagesFitTheDesktop() {
        val preview = PagePreview(PageSpan(5, 3)) // 7 × 4 preview, 3 × 4 open grid
        for (total in 13..28) {
            val ids = List(total) { it * 37 + 6 }
            for ((page, children) in ids.chunked(12).withIndex()) {
                val order = children.reversed()
                val plan = requireNotNull(preview.transitionLayout(page, 12, ids, order, sourcePage = 0))
                assertEquals(order, plan.moving.map { plan.previewIds[requireNotNull(it)] })
                assertEquals(ids - children.toSet(), plan.stationary.map { plan.previewIds[it] })
                assertEquals(preview.transitionLayout(page, 12, ids, order), plan)
            }
        }
    }

    @Test fun scaledDesktopUsesDragLayerPitchForMoveAndRelease() {
        val pull = PagePull(one, full, 230, 255, false)
        assertEquals(full, pull.move(689, 1530, one))
        assertEquals(full, pull.move(689, 1530, full))
        assertEquals(one, pull.move(0, 0, full))
    }
}
