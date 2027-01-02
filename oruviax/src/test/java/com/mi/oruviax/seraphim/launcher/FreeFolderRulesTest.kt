package com.mi.oruviax.seraphim.launcher

import com.mi.oruviax.seraphim.launcher.FreeFolderRules.Span
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FreeFolderRulesTest {
    @Test
    fun everySizeOfThePageCanBeReached() {
        for (columns in 1..4) for (rows in 1..6) {
            assertEquals(columns, FreeFolderRules.side(columns.toFloat(), 2, 4))
            assertEquals(rows, FreeFolderRules.side(rows.toFloat(), 2, 6))
        }
        assertEquals(1, FreeFolderRules.side(-3f, 2, 4))
        assertEquals(3, FreeFolderRules.side(9f, 2, 3))
    }

    @Test
    fun fingerOnTheBorderDoesNotFlicker() {
        assertEquals(2, FreeFolderRules.side(2.55f, 2, 4))
        assertEquals(3, FreeFolderRules.side(2.6f, 2, 4))
        assertEquals(3, FreeFolderRules.side(2.45f, 3, 4))
        assertEquals(2, FreeFolderRules.side(2.4f, 3, 4))
    }

    @Test
    fun blockedFolderStillGoesAsFarAsItCan() {
        val tries = FreeFolderRules.candidates(Span(2, 2), Span(4, 3))
        assertEquals(Span(4, 3), tries.first())
        assertTrue(Span(2, 2) !in tries)
        assertEquals(setOf(Span(4, 3), Span(3, 3), Span(2, 3), Span(4, 2), Span(3, 2)), tries.toSet())
        assertTrue(tries.indexOf(Span(3, 3)) < tries.indexOf(Span(3, 2)))
        assertEquals(listOf(Span(1, 1)), FreeFolderRules.candidates(Span(1, 2), Span(1, 1)))
    }

    @Test
    fun stretchFollowsTheFingerAndIsOnlyAHintAtTheLimit() {
        val pitch = 300f
        var last = 0f
        for (distance in listOf(20f, 80f, 150f, 600f, 3000f)) {
            val value = FreeFolderRules.stretch(distance, pitch, blocked = false)
            assertTrue(value > last && value <= pitch / 5f)
            assertEquals(-value, FreeFolderRules.stretch(-distance, pitch, blocked = false), 0f)
            assertTrue(FreeFolderRules.stretch(distance, pitch, blocked = true) <= pitch / 20f)
            last = value
        }
        assertEquals(0f, FreeFolderRules.stretch(10f, 0f, blocked = false), 0f)
    }

    @Test
    fun easingDependsOnTimeAndNotOnTheNumberOfSteps() {
        fun left(step: Long) = generateSequence(1f) { it * (1f - FreeFolderRules.ease(step)) }.elementAt((48 / step).toInt())
        assertEquals(left(16), left(8), 0.001f)
        assertTrue(FreeFolderRules.ease(5000) < 0.5f)
    }

    @Test
    fun slotsGrowWithEachSide() {
        for (x in 1..2) for (y in 1..2) assertNull(FreeFolderRules.slots(Span(x, y), true))
        assertEquals(listOf(1, 3, 4, 6), (1..4).map { FreeFolderRules.slots(Span(it, 6), true) })
        assertEquals(listOf(1, 3, 4, 6, 7, 9), (1..6).map { FreeFolderRules.slots(Span(4, it), false) })
    }

    @Test
    fun closingFromALaterPageKeepsEveryIconsOwnSlot() {
        // 24 apps in 6 x 4 slots, opened 12 at a time, closed from the second page.
        val order = FreeFolderRules.returnOrder((12..23).toList(), 24)
        assertEquals((12..23).toList() + (0..11).toList(), order.toList())
        // The third page of 29 apps has 5 of them. All others are there too, each once.
        assertEquals((0..28).toList(), FreeFolderRules.returnOrder((24..28).toList(), 29).sorted())
        // Apps without a slot still fly, but no slot is left out for them.
        assertEquals(listOf(12, 13, 14, 15, 16) + (0..11), FreeFolderRules.returnOrder((12..16).toList(), 14).toList())
    }

    @Test
    fun onlyPagesThatThePreviewShowsReturnToIt() {
        assertTrue(FreeFolderRules.returnsToPreview(0, 12, 9))
        assertTrue(FreeFolderRules.returnsToPreview(1, 12, 24))
        assertTrue(!FreeFolderRules.returnsToPreview(1, 12, 9))
        assertTrue(!FreeFolderRules.returnsToPreview(2, 12, 24))
        assertTrue(!FreeFolderRules.returnsToPreview(1, 0, 24))
    }
}
