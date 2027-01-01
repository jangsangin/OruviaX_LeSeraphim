package com.mi.oruviax.systemui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EmergencyEntryRulesTest {
    @Test fun unknownAndActiveCallsKeepTheNativePresentation() {
        for (enabled in listOf(true, false)) for (password in listOf(true, false)) {
            assertFalse(EmergencyEntryRules.hide(enabled, password, null))
            assertFalse(EmergencyEntryRules.hide(enabled, password, true))
            assertEquals(enabled && password, EmergencyEntryRules.hide(enabled, password, false))
        }
    }

    @Test fun requireOptOutAndASeparateVisibleEntryWithoutDisablingALongPress() {
        for (hidden in listOf(true, false)) for (keep in listOf(null, true, false)) {
            for (longPress in listOf(true, false)) for (alternate in listOf(true, false)) {
                val ignored = EmergencyEntryRules.ignoreTap(hidden, keep, longPress, alternate)
                if (hidden && keep == false && !longPress && alternate) assertTrue(ignored)
                else assertFalse(ignored)
            }
        }
    }

    @Test fun repeatedLayoutAndDetachRestoreTheNativeAlpha() {
        val state = EmergencyEntryAppearance()
        val hidden = state.alpha(.8f, true)
        assertTrue(hidden > 0f && hidden * 255 < .5f)
        assertEquals(hidden, state.alpha(hidden, true), 0f)
        assertEquals(.8f, state.alpha(hidden, false), 0f)
        assertEquals(0f, state.alpha(0f, true), 0f)
    }

    @Test fun laterSystemAnimationTakesPriorityOnRestore() {
        val state = EmergencyEntryAppearance()
        state.alpha(1f, true)
        assertEquals(.6f, state.alpha(.6f, false), 0f)
        state.alpha(.8f, true)
        val hidden = state.alpha(.4f, true)
        assertEquals(.4f, state.alpha(hidden, false), 0f)
    }
}
