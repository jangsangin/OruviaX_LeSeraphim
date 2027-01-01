package com.mi.oruviax.scopes

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SettingsHomeTest {
    @Test fun topCanUseOnlyTheNetworkAnchorAndOccupiedOrders() {
        assertEquals(SettingsSlot(9, 9), settingsSlot(1, 10, emptyList(), null, setOf(10, 22)))
        assertEquals(SettingsSlot(10, 12), settingsSlot(1, 10, emptyList(), null, setOf(9, 10, 11, 13)))
    }

    @Test fun middleIgnoresAccountHiddenGroupsDuplicateAndUnorderedRows() {
        val visible = listOf(30, 1, 10, 20, 20, Int.MAX_VALUE)
        assertEquals(SettingsSlot(19, 19), settingsSlot(2, 10, visible, null, visible.toSet() + 15))
    }

    @Test fun bottomStaysAboveSpacerOrFollowsLastVisibleGroupOnOlderRoms() {
        val groups = listOf(2, 25, 10, Int.MAX_VALUE)
        assertEquals(SettingsSlot(99, 99), settingsSlot(3, 10, groups, 100, groups.toSet() + 100))
        assertEquals(SettingsSlot(26, 26), settingsSlot(3, 10, groups, null, groups.toSet()))
        assertEquals(SettingsSlot(26, 28), settingsSlot(3, 10, groups, 2, groups.toSet() + setOf(26, 27)))
    }

    @Test fun disabledOrUnusableAnchorsLeaveTheHierarchyAlone() {
        assertNull(settingsSlot(0, 1, emptyList(), null, emptySet()))
        assertNull(settingsSlot(1, Int.MAX_VALUE, emptyList(), null, emptySet()))
        assertNull(settingsSlot(3, Int.MAX_VALUE - 1, emptyList(), null, emptySet()))
        assertEquals(SettingsSlot(Int.MIN_VALUE, Int.MIN_VALUE + 1),
            settingsSlot(1, Int.MIN_VALUE, emptyList(), null, setOf(Int.MIN_VALUE)))
    }
}
