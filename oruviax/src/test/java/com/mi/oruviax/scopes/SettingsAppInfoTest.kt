package com.mi.oruviax.scopes

import org.junit.Assert.*
import org.junit.Test
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

class SettingsAppInfoTest {
    @Test fun versionCodeDoesNotLoseLongValuesOrInventMissingFields() {
        assertEquals("release (5000000001)", settingsVersion(" release ", 5000000001L, "?"))
        assertEquals("0", settingsVersion("  ", 0, "?"))
        assertEquals("debug", settingsVersion("debug", -1, "?"))
        assertEquals("?", settingsVersion(null, -1, "?"))
    }

    @Test fun installerUsesDistinctLabelAndPackageOnly() {
        assertEquals("Store\norg.store", settingsInstaller("org.store ", " Store", "?"))
        assertEquals("org.store", settingsInstaller("org.store", "org.store", "?"))
        assertEquals("org.store", settingsInstaller("org.store", null, "?"))
        assertEquals("?", settingsInstaller(null, "Store", "?"))
    }

    @Test fun datesUseTheSelectedZoneAndSkipAbsentTimestamps() {
        val formatter = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("GMT+08:00")
        }
        assertEquals("?", settingsTime(0, formatter, "?"))
        assertEquals("1970-01-01 08:00:01", settingsTime(1000, formatter, "?"))
    }

    @Test fun newReadsDiscardPendingResultsAndOnlyNewAppsOrProfilesResetExpansion() {
        val state = SettingsInfoSelection()
        assertTrue(state.select("app", 12345))
        val initial = state.revision
        assertFalse(state.select("app", 12345))
        assertNotEquals(initial, state.revision)
        assertTrue(state.select("app", 1012345))
        assertTrue(state.select("other", 1012345))
        val last = state.revision
        state.clear()
        assertNotEquals(last, state.revision)
        assertTrue(state.select("other", 1012345))
    }

    @Test fun headerDividerFollowsActualHeightWhenTheAnimationReverses() {
        assertEquals(0f, titleDividerOpacity(false, false, false, 100, 100))
        assertEquals(1f, titleDividerOpacity(false, true, true, 0, 100))
        assertEquals(0f, titleDividerOpacity(true, true, true, -1, 0))
        assertEquals(1f, titleDividerOpacity(true, false, false, -1, 0))
        assertEquals(.25f, titleDividerOpacity(true, true, true, 50, 200))
        assertEquals(.25f, titleDividerOpacity(true, false, false, 50, 200))
        assertEquals(1f, titleDividerOpacity(true, true, true, 205, 200))
    }

    @Test fun animationPlaceholdersNeverReceiveARecycledPreferenceListener() {
        val bindings = mutableMapOf(1 to "package")
        val recycled = mutableListOf<Int>()
        listOf(0, 1, 1).forEach { holder -> recycleBoundAppInfoHolder(bindings, holder) { recycled.add(it) } }
        assertEquals(listOf(1), recycled)
        assertTrue(bindings.isEmpty())
    }
}
