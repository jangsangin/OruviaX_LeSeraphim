package com.mi.oruviax.seraphim.oled

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OledBlackRulesTest {
    @Test fun onlyNearlyBlackGreysMatch() {
        assertTrue(OledBlackRules.matches(0xFF0B0B0B.toInt()))
        assertTrue(OledBlackRules.matches(0xFF121212.toInt()))
        assertFalse(OledBlackRules.matches(0xFF131313.toInt()))
        assertFalse(OledBlackRules.matches(0xFF191919.toInt()))
        assertTrue("already black needs no change", !OledBlackRules.matches(0xFF000000.toInt()))
        assertTrue("invisible colours are left alone", !OledBlackRules.matches(0x000B0B0B))
        assertTrue(OledBlackRules.matches(0xFF0C0C12.toInt()))
        assertFalse("tinted colours keep their hue", OledBlackRules.matches(0xFF0B0B12.toInt()))
    }

    @Test fun alphaSurvivesTheChange() {
        assertEquals(0x80000000.toInt(), OledBlackRules.blacken(0x800B0B0B.toInt()))
        assertEquals(0xFF000000.toInt(), OledBlackRules.blackWithAlpha(255, 255))
        assertEquals(0x80000000.toInt(), OledBlackRules.blackWithAlpha(255, 128))
        assertEquals(0, OledBlackRules.blackWithAlpha(0, 255))
    }

    @Test fun systemProcessesAreNeverTouched() {
        listOf("android", "system", "com.android.systemui", "com.android.systemui:screenshot", "com.android.launcher",
            "com.mi.oruviax").forEach { assertTrue(it, OledBlackRules.isExcluded(it)) }
        listOf("com.android.settings", "com.android.systemui.plugin", "com.example.app:push")
            .forEach { assertFalse(it, OledBlackRules.isExcluded(it)) }
    }
}
