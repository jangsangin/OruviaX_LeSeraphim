package com.mi.oruviax.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DeskDotIconsTest {
    @Test
    fun everyFeatureHasItsOwnSquareMatrixWithInkAndOneAccent() {
        val seen = mutableMapOf<String, ONextBoxFeature>()
        for (feature in ONextBoxFeature.entries) {
            val rows = feature.dots
            assertEquals(feature.name, DeskDotCells, rows.size)
            assertTrue(feature.name, rows.all { it.length == DeskDotCells && it.all { dot -> dot in ".#+" } })
            val all = rows.joinToString("")
            assertTrue(feature.name, '#' in all && '+' in all)
            assertEquals("${feature.name} repeats ${seen[all]}", null, seen.put(all, feature))
        }
    }

    @Test
    fun plateContrastsWithThePage() {
        assertEquals(DeskDotTone.Dark, DeskDotTone.onPage(darkPage = false))
        assertEquals(DeskDotTone.Light, DeskDotTone.onPage(darkPage = true))
    }
}
