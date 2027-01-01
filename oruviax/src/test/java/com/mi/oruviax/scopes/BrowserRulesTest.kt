package com.mi.oruviax.scopes

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class BrowserRulesTest {
    @Test fun allBrowserSwitchesAreIndependentAndDisabledByDefault() {
        val options = Option.entries.filter { Target.Browser in it.needs }
        assertEquals(24, options.size)
        assertTrue(options.all { it.key.startsWith("browser_") && !Options().on(it) })
        for (key in options) {
            val active = Options.read(mapOf(key.key to true))
            assertEquals(listOf(key), options.filter(active::on))
            assertFalse(active.change(key, 0).on(key))
        }
    }

    @Test fun preserveUnknownTabsAndRequireAnAlternativeBeforeHidingHome() {
        val tabs = listOf(1, 2, 5, 8, null, 72)
        assertEquals(listOf(1, null, 72), BrowserTabs.visible(tabs, tabs, true, true, true))
        for (alternative in listOf(4, 9)) {
            val full = tabs + alternative
            assertEquals(listOf(null, 72, alternative), BrowserTabs.visible(full, full, true, true, true))
            assertEquals(listOf(1, 2, null, 72, alternative), BrowserTabs.visible(full, full, false, false, true))
        }
        assertSame(tabs, BrowserTabs.visible(tabs, tabs, false, false, false))
        assertSame(tabs, BrowserTabs.visible(tabs, listOf(1, 4), true, true, true))
        val videoOnly = listOf(2)
        assertSame(videoOnly, BrowserTabs.visible(videoOnly, videoOnly, false, true, false))
    }

    @Test fun searchEngineAndChannelOrderAreIndependent() {
        assertEquals(listOf("bing_ov", "google", "baidu"), BrowserSearch.keys)
        assertEquals(listOf("baidu", "bing_ov", "google"), BrowserSearch.channels)
        for (name in BrowserSearch.keys) {
            assertEquals(name, BrowserSearch.current(name))
            assertEquals(name, BrowserSearch.channel(name, 1))
        }
        assertEquals("bing_ov", BrowserSearch.current(null))
        assertEquals("bing_ov", BrowserSearch.current("unknown"))
        assertEquals("bing_ov", BrowserSearch.channel(null, 1))
        assertEquals("google", BrowserSearch.channel("unknown", 2))
        assertNull(BrowserSearch.channel(null, null))
        assertNull(BrowserSearch.channel(null, 0))
        assertNull(BrowserSearch.channel(null, 3))
    }

    @Test fun guideAndAdvertisementRulesHaveDistinctKeysAndPolarity() {
        assertEquals(10, browserFlags.map { it.key }.distinct().size)
        assertEquals(3, browserFlags.count { it.option == Option.BrowserRemoveAds && !it.value })
        assertEquals(3, browserFlags.count { it.option == Option.BrowserHideVideoGuide })
        assertEquals(setOf("pref_setting_simple_mode", "pref_key_mix_auto_play_guide_shown", "key_block_advertisement"),
            browserFlags.filter { it.value }.map { it.key }.toSet())
        assertEquals(7, browserWidgets.values.distinct().size)
    }
}
