package com.mi.oruviax.launcher

import com.mi.oruviax.launcher.icons.IconOption
import com.mi.oruviax.launcher.icons.IconSettings
import com.mi.oruviax.launcher.icons.PagePull
import com.mi.oruviax.launcher.icons.PageSpan
import org.junit.Assert.*
import org.junit.Test

class PageSpanTest {
    @Test fun fullPageFlagsAreIndependentAndDefaultOff() {
        val apps = IconOption.FullPageApps
        val folders = IconOption.FullPageFolders
        assertFalse(IconSettings()[apps])
        assertFalse(IconSettings()[folders])
        for (a in listOf(false, true)) for (f in listOf(false, true)) {
            val settings = IconSettings.read(mapOf(apps.key to a, folders.key to f))
            assertEquals(a, settings[apps])
            assertEquals(f, settings[folders])
            assertEquals(f, settings.with(apps, !a)[folders])
            assertEquals(a, settings.with(folders, !f)[apps])
        }
    }

    @Test fun allGridSizesAndIntermediateTargetsIncludingSkippedMoves() {
        val single = PageSpan(1, 1)
        for (cols in 3..6) for (rows in 4..10) {
            val grid = PageSpan(cols, rows)
            for (x in 1..cols) for (y in 1..rows) {
                val pull = PagePull(single, grid, 270, 301, false)
                val size = PageSpan(x, y)
                val target = pull.move(270 * (x - 1), 301 * (y - 1), single)
                if (size.extended) assertEquals(size, target) else assertNull(target)
                val shrink = PagePull(grid, grid, 270, 301, false)
                assertEquals(size, shrink.move(270 * (x - cols), 301 * (y - rows), grid))
            }
        }
    }

    @Test fun anchoredLimitsAndRtlAreRespected() {
        val start = PageSpan(2, 2)
        val pull = PagePull(start, PageSpan(3, 5), 100, 100, true)
        assertNull(pull.move(-49, 0, start))
        assertEquals(PageSpan(3, 2), pull.move(-51, 0, start))
        assertEquals(PageSpan(3, 2), pull.move(-45, 0, PageSpan(3, 2)))
        assertEquals(PageSpan(3, 5), pull.move(-999, 999, PageSpan(3, 2)))
        assertEquals(PageSpan(1, 1), pull.move(123, -101, PageSpan(3, 5)))
    }

    @Test fun restoreDoesNotTouchTheExistingFootprintOrDisplaceNeighbours() {
        val size = PageSpan(4, 7)
        val native = PageSpan(2, 2)
        assertEquals(size, PageSpan.decode(size.encode()))
        assertEquals(native, size.native)
        assertTrue(size.canRestore(native, size) { x, y -> x >= 2 || y >= 2 })
        assertFalse(size.canRestore(native, size) { x, y -> x != 3 || y != 6 })
        assertFalse(size.canRestore(PageSpan(1, 1), size) { _, _ -> true })
        assertFalse(size.canRestore(native, PageSpan(4, 6)) { _, _ -> true })
        assertNull(PageSpan.decode(-1))
        assertNull(PageSpan.decode(native.encode()))
        assertNull(PageSpan.decode(Int.MAX_VALUE))
    }

    @Test fun previewDensityAndStripFallback() {
        assertEquals(6, PageSpan(4, 7).previewColumns)
        assertEquals(10, PageSpan(4, 7).previewRows)
        assertEquals(9, PageSpan(4, 6).previewRows)
        assertEquals(1, PageSpan(1, 5).previewColumns)
        assertEquals(PageSpan(1, 2), PageSpan(1, 5).native)
        assertEquals(PageSpan(2, 1), PageSpan(6, 1).native)
    }
}
