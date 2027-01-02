package com.mi.oruviax.launcher

import com.mi.oruviax.launcher.icons.PageImage
import org.junit.Assert.*
import org.junit.Test

class PageImageTest {
    @Test fun tallSettingsTileKeepsEveryToothAndMatchesItsLandscapeRotation() {
        val tall = requireNotNull(PageImage.foreground(408, 2040, 171f, 180, 615, 180, 615))
        val wide = requireNotNull(PageImage.foreground(2040, 408, 171f, 615, 180, 615, 180))
        val cover = 2040.0 / 615
        assertTrue(130 * cover > 408)
        assertEquals(194.0, 130 * tall.width * cover / 180, 2.0)
        assertEquals(196.0, 131 * tall.height * cover / 615, 2.0)
        assertEquals(PageImage.Box(tall.top, tall.left, tall.height, tall.width), wide)
    }

    @Test fun centerAndAspectSurviveShrinkingAndOffscreenLimits() {
        for (x in 1..7) for (y in 1..10) {
            val w = (x - 1) * 237 + 171
            val h = (y - 1) * 311 + 171
            val (width, height) = PageImage.raster(w, h)
            val icon = 171f * minOf(width.toFloat() / w, height.toFloat() / h)
            val a = if (width > height) 615 else 180
            val b = if (width < height) 615 else 180
            val box = requireNotNull(PageImage.foreground(width, height, icon, a, b, a, b))
            assertEquals(a.toDouble(), (2 * box.left + box.width).toDouble(), 1.0)
            assertEquals(b.toDouble(), (2 * box.top + box.height).toDouble(), 1.0)
            assertEquals(box.width.toDouble() / a, box.height.toDouble() / b, .004)
            val cover = maxOf(width.toDouble() / a, height.toDouble() / b)
            assertTrue(minOf(box.width, box.height) * cover <= minOf(width, height) + cover)
        }
    }

    @Test fun preservesNativeAspectSmallArtworkAndInvalidInput() {
        val full = PageImage.Box(0, 0, 180, 615)
        assertEquals(full, PageImage.foreground(180, 615, 180f, 180, 615, 180, 615))
        assertEquals(PageImage.Box(50, 267, 80, 80), PageImage.foreground(180, 615, 180f, 180, 615, 80, 80))
        assertEquals(PageImage.Box(0, 0, 528, 528), PageImage.foreground(880, 880, 171f, 528, 528, 528, 528))
        assertNull(PageImage.foreground(0, 880, 171f, 528, 528, 528, 528))
        assertNull(PageImage.foreground(171, 880, Float.NaN, 180, 615, 180, 615))
        assertNull(PageImage.foreground(171, 880, 171f, 180, 0, 180, 615))
    }
}
