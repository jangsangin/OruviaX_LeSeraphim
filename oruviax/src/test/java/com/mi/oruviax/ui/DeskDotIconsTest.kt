package com.mi.oruviax.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DeskDotIconsTest {
    @Test
    fun everyFeatureHasItsOwnSquareMatrixWithInkAndOneAccent() {
        val seen = mutableMapOf<String, ONextBoxFeature>()
        for (feature in ONextBoxFeature.entries) {
            val all = checked(feature.name, feature.dots("ko"))
            assertEquals("${feature.name} repeats ${seen[all]}", null, seen.put(all, feature))
        }
    }

    @Test
    fun translationFollowsTheAppLanguage() {
        val icon = ONextBoxFeature.Translation
        val scripts = listOf("ko", "ja", "zh", "ru", "vi", "en").map { checked(it, icon.dots(it)) }
        assertEquals(scripts.size, scripts.toSet().size)
        assertEquals(checked("zh", icon.dots("zh")), checked("yue", icon.dots("yue")))
        assertEquals(checked("en", icon.dots("en")), checked("fr", icon.dots("fr")))
    }

    @Test
    fun litDotsNeedAtMostHalfACellToReachTheCentre() {
        for (feature in ONextBoxFeature.entries) for (language in listOf("ko", "ja", "zh", "ru", "vi", "en")) {
            val (x, y) = dotCentering(feature.dots(language))
            assertTrue("${feature.name} $language: $x, $y", x in -.5f..0.5f && y in -.5f..0.5f)
        }
        // The padlock used to sit one cell to the left.
        assertEquals(0f, dotCentering(ONextBoxFeature.SecurityPermission.dots("ko")).first)
    }

    private fun checked(name: String, rows: Array<String>): String {
        assertEquals(name, DeskDotCells, rows.size)
        assertTrue(name, rows.all { it.length == DeskDotCells && it.all { dot -> dot in ".#+" } })
        return rows.joinToString("").also { assertTrue(name, '#' in it && '+' in it) }
    }

    @Test
    fun plateContrastsWithThePage() {
        assertEquals(DeskDotTone.Dark, DeskDotTone.onPage(darkPage = false))
        assertEquals(DeskDotTone.Light, DeskDotTone.onPage(darkPage = true))
    }
}
