package com.mi.oruviax.launcher

import com.mi.oruviax.launcher.icons.ResizeFrameFields
import org.junit.Assert.*
import org.junit.Test

class ResizeFrameFieldsTest {
    private class Page
    private class Original {
        val w = Page()
        var T = 91
        var U = 2
        var V = 2
        val m0 = 123
        val n0 = 456
    }

    private class Shifted {
        val v = Page()
        var T = 2
        var U = 2
        var V = 91
        val l0 = 123
        val m0 = 456
        val n0 = 789L
    }

    private fun resize(frame: Any, page: Page) {
        val fields = ResizeFrameFields(frame.javaClass, Page::class.java)
        assertSame(page, fields.page.get(frame))
        assertEquals(123, fields.downX.getInt(frame))
        assertEquals(456, fields.downY.getInt(frame))
        fields.maxX.setInt(frame, 4)
        fields.maxY.setInt(frame, 7)
    }

    @Test fun originalFramePreservesMinimumHeight() {
        val frame = Original()
        resize(frame, frame.w)
        assertEquals(listOf(91, 4, 7), listOf(frame.T, frame.U, frame.V))
    }

    @Test fun shiftedFramePreservesNeighbouringSpanAndTime() {
        val frame = Shifted()
        resize(frame, frame.v)
        assertEquals(listOf(4, 7, 91), listOf(frame.T, frame.U, frame.V))
        assertEquals(789L, frame.n0)
    }

    @Test fun incompleteLayoutIsRejectedBeforeWriting() {
        class Partial {
            val v = Page()
            var T = 2
            var U = 2
            val l0 = 123
            val m0 = 456L
        }
        assertThrows(IllegalStateException::class.java) {
            ResizeFrameFields(Partial::class.java, Page::class.java)
        }
    }
}
