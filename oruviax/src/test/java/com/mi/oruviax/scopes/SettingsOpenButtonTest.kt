package com.mi.oruviax.scopes

import android.content.pm.ApplicationInfo
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsOpenButtonTest {
    private val installed = ApplicationInfo.FLAG_INSTALLED

    @Test fun onlyTheCurrentLaunchTargetCanUseOpen() {
        assertTrue(settingsCanOpen("app", "app", installed, true, false))
        assertFalse(settingsCanOpen("app", null, installed, true, false))
        assertFalse(settingsCanOpen("app", "previous", installed, true, false))
    }

    @Test fun leaveRestoreAndUnavailableStatesToSettings() {
        assertFalse(settingsCanOpen("app", "app", installed, true, true))
        assertFalse(settingsCanOpen("app", "app", installed, true, null))
        assertFalse(settingsCanOpen("app", "app", 0, true, false))
        assertFalse(settingsCanOpen("app", "app", installed, false, false))
        assertFalse(settingsCanOpen("app", "app", installed or ApplicationInfo.FLAG_SUSPENDED, true, false))
    }
}
