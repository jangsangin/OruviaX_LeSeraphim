package com.mi.oruviax.scopes

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsRefreshRulesTest {
    @Test fun initializeOnlyKnownModesWithoutPromotingHighToExtreme() {
        for (mode in listOf(4, 7, 8)) assertEquals(RefreshDefaults(120, 3), initialRefreshChoice(mode, 165))
        for (mode in listOf(0, 2, 3)) assertEquals(RefreshDefaults(120, null), initialRefreshChoice(mode, 144))
        assertEquals(RefreshDefaults(90, null), initialRefreshChoice(1, 120))
        assertNull(initialRefreshChoice(1, 90))
        assertNull(initialRefreshChoice(3, 120))
        assertNull(initialRefreshChoice(5, 165))
        assertNull(initialRefreshChoice(-1, -1))
    }

    @Test fun keepAutomaticAndUnknownModesNative() {
        assertEquals(0, selectedRefresh(0, 165))
        assertEquals(0, selectedRefresh(5, 90))
        assertEquals(90, selectedRefresh(1, -1))
        assertEquals(60, selectedRefresh(2, 120))
        assertEquals(90, selectedRefresh(3, 90))
        assertEquals(120, selectedRefresh(3, 165))
        for (mode in listOf(4, 7, 8)) {
            assertEquals(0, selectedRefresh(mode, 120))
            assertEquals(165, selectedRefresh(mode, 165))
        }
    }

    @Test fun neverInventAnUnsupportedPhysicalRateOrIgnoreALowerVote() {
        val modes = floatArrayOf(119.99f, 60f, 165f, 89.91f)
        assertTrue(modes.supportsRefresh(90))
        assertFalse(modes.supportsRefresh(144))
        assertFalse(floatArrayOf(89.5f).supportsRefresh(90))
        assertEquals(0f, limitedRefresh(144, modes, 120f), 0f)
        assertEquals(165f, limitedRefresh(165, modes, Float.POSITIVE_INFINITY), 0f)
        assertEquals(119.99f, limitedRefresh(165, modes, 120f), 0f)
        assertEquals(89.91f, limitedRefresh(90, modes, 165f), 0f)
        assertEquals(60f, limitedRefresh(120, modes, 84f), 0f)
        assertEquals(0f, limitedRefresh(165, modes, 48f), 0f)
        assertEquals(0f, limitedRefresh(120, modes, Float.NaN), 0f)
    }

    @Test fun insertOnceBeforeNativeHighAndNeverGuessAnUnknownMenu() {
        val labels = listOf("60 Hz", "120 Hz", "Max 165 Hz")
        assertEquals(1, refreshInsertion(labels, listOf("60", "120", "165")))
        assertNull(refreshInsertion(labels, listOf("90", "120", "165")))
        assertNull(refreshInsertion(labels, listOf("60", "120")))
        assertNull(refreshInsertion(labels, listOf("60", "120", "120")))
        assertNull(refreshInsertion(labels, listOf("60", "auto", "165")))
    }

    @Test fun retainLocalizedLabelsAndOnlyTrimOemPrefix() {
        val native = StringBuilder("最高 165 Hz")
        assertSame(native, refreshLabel(native))
        assertEquals("Max 165Hz", refreshLabel("OP FPS Max 165Hz"))
        assertEquals("Max 144Hz", refreshLabel("opFPS mAx 144Hz"))
    }
}
