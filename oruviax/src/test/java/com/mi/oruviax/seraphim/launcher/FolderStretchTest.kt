package com.mi.oruviax.seraphim.launcher

import com.mi.oruviax.launcher.icons.PagePull
import com.mi.oruviax.launcher.icons.PageSpan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FolderStretchTest {
    @Test
    fun stretchFollowsTheFingerAndIsOnlyAHintAtTheLimit() {
        val pitch = 300f
        var last = 0f
        for (distance in listOf(20f, 80f, 150f, 600f, 3000f)) {
            val value = FolderStretchRules.stretch(distance, pitch, blocked = false)
            assertTrue(value > last && value <= pitch / 5f)
            assertEquals(-value, FolderStretchRules.stretch(-distance, pitch, blocked = false), 0f)
            assertTrue(FolderStretchRules.stretch(distance, pitch, blocked = true) <= pitch / 20f)
            last = value
        }
        assertEquals(0f, FolderStretchRules.stretch(10f, 0f, blocked = false), 0f)
    }

    @Test
    fun easingDependsOnTimeAndNotOnTheNumberOfSteps() {
        fun left(step: Long) = generateSequence(1f) { it * (1f - FolderStretchRules.ease(step)) }.elementAt((48 / step).toInt())
        assertEquals(left(16), left(8), 0.001f)
        assertTrue(FolderStretchRules.ease(5000) < 0.5f)
    }

    @Test
    fun theFingersSizeCountsFromWhereItWentDownAndIsMirroredInRtl() {
        val limit = PageSpan(4, 6)
        assertEquals(3.25f to 2.5f, PagePull(PageSpan(3, 2), limit, 200, 100, false, 50, 10).wanted(100f, 60f))
        assertEquals(2.75f to 2.5f, PagePull(PageSpan(3, 2), limit, 200, 100, true, 50, 10).wanted(100f, 60f))
    }

    @Test
    fun aFolderAtItsLimitOrWithoutRoomOnlyHints() {
        val free = FolderStretch.give(3.4f, 3, 3, 4, 300f)
        assertTrue(free > FolderStretch.give(4.4f, 4, 4, 4, 300f))
        assertTrue(free > FolderStretch.give(3.4f, 3, 4, 4, 300f))
        assertTrue(FolderStretch.give(0.6f, 1, 1, 4, 300f) < 0f)
    }
}
