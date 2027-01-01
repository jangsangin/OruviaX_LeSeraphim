package com.mi.oruviax.systemui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class RoamingViewIdsTest {
    @Test fun resolvesEachAssetTableOnceAndRejectsReassignedIds() {
        val lookup = RoamingViewIds()
        val oldAssets = Any()
        val oldIds = lookup.forAssets(oldAssets) { if (it == "mobile_roaming_text") 0x7f0a088a else 0x7f0a0889 }
        assertTrue(oldIds.matches(0x7f0a088a))
        assertEquals(0x7f0a0889, oldIds.space)
        assertSame(oldIds, lookup.forAssets(oldAssets) { error("Redundant resource lookup") })

        val updated = lookup.forAssets(Any()) {
            when (it) {
                "mobile_roaming_text" -> 0x7f0a0890
                "mobile_roaming_space" -> 0x7f0a088f
                "mobile_group" -> 0x7f0a0889
                else -> error("Unexpected ID")
            }
        }
        assertTrue(updated.matches(0x7f0a0890))
        assertFalse(updated.matches(0x7f0a088a))
        assertEquals(0x7f0a088f, updated.space)
        assertEquals(0x7f0a0889, updated.group)
    }

    @Test fun missingIdsNeverMatchAnUnrelatedView() {
        val ids = RoamingViewIds().forAssets(Any()) { 0 }
        assertFalse(ids.matches(0))
        assertFalse(ids.matches(-1))
        assertFalse(ids.matches(0x7f0a088a))
        assertEquals(0, ids.space)
    }
}
