package com.mi.oruviax.seraphim.addon

import com.mi.oruviax.seraphim.SeraphimKeys
import com.mi.oruviax.seraphim.refreshRateChanges
import com.mi.oruviax.ui.ONextBoxFeature
import com.mi.oruviax.ui.optionSections
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsAddonTest {
    private fun source(path: String) = File("src/main/$path").readText().replace("\r\n", "\n")
    private fun addon(name: String) = source("java/com/mi/oruviax/seraphim/addon/$name.kt")

    @Test fun providerIsDeclaredAndOnlySettingsMayCallIt() {
        val block = source("AndroidManifest.xml").substringAfter("android:name=\".seraphim.addon.SettingsAddonProvider\"").substringBefore("/>")
        assertTrue(block.contains("android:authorities=\"\${applicationId}.settingsaddon\""))
        assertTrue(addon("SettingsAddonContract").contains("const val AUTHORITY = \"\$MODULE.settingsaddon\""))
        val call = addon("SettingsAddonProvider").substringAfter("override fun call(").substringBefore("private suspend fun change(")
        assertTrue(call.contains("getPackageUid(C.SETTINGS_PACKAGE, 0)"))
        assertTrue(call.indexOf("throw SecurityException") in 0 until call.indexOf("clearCallingIdentity"))
    }

    @Test fun hostDrawsStockPartsKeepsItsLogsAndNeverWritesSettings() {
        val host = addon("SettingsAddonHost")
        for (part in listOf("COUISwitchPreference", "COUIMenuPreference", "COUIPreferenceCategory", "COUIJumpPreference",
            "com.coui.appcompat.seekbar.COUISeekBar", "com.android.settings.SubSettings")) assertTrue(part, host.contains(part))
        assertTrue(host.contains("HookLog.i(TAG, \"Settings add-on hooks installed"))
        assertTrue(host.contains("HookLog.i(TAG, \"Add-on page \$page built"))
        for (word in listOf("RootShell", "seraphimStore", "appSettingsStore", "ONextBox")) assertFalse(word, host.contains(word))
        assertTrue(host.substringAfter("private fun change(").substringBefore("private fun action(").contains("worker.execute"))
    }

    @Test fun theEntryOpensTheAppWhileTheAddonIsOffOrUnusable() {
        assertTrue(source("java/com/mi/oruviax/scopes/SettingsEntryRow.kt").contains("intent.invoke(row, addon ?: launch)"))
        assertTrue(addon("SettingsAddonHost").contains("own { hostLoader = null }"))
    }

    @Test fun everyOptionOfTheAppIsListedAndEveryChildFollowsAnOptionOfItsOwnSection() {
        val features = SettingsAddonMain.features
        assertTrue(features.containsAll(listOf(ONextBoxFeature.Desktop, ONextBoxFeature.SystemUi, ONextBoxFeature.Settings, ONextBoxFeature.Battery)))
        for (feature in features) for (section in feature.optionSections()) {
            assertTrue(section.rows.isNotEmpty())
            for (row in section.rows) row.parent?.let { parent -> assertTrue("$feature ${row.key}", section.rows.any { it.key == parent }) }
        }
    }

    @Test fun aRowsOwnValueNeedsNoRedrawButItsOtherPartsDo() {
        val slider = SettingsAddonRow.Slider("p#a", "A", "", 0, 100, 40, "%", 50)
        assertEquals(slider.withoutValue("p#a"), slider.copy(value = 70).withoutValue("p#a"))
        assertNotEquals(slider.withoutValue("p#b"), slider.copy(value = 70).withoutValue("p#b"))
        assertNotEquals(slider.withoutValue("p#a"), slider.copy(special = 50 to "Default").withoutValue("p#a"))
        val switch = SettingsAddonRow.Switch("p#s", "S", "", true)
        assertEquals(switch.withoutValue("p#s"), switch.copy(checked = false).withoutValue("p#s"))
        assertNotEquals(switch.withoutValue("p#s"), switch.copy(summary = "x").withoutValue("p#s"))
    }

    @Test fun the165SwitchNeverStaysOnWithoutTheMenuUnlock() {
        val unlock = SeraphimKeys.RefreshUnlock
        val max = SeraphimKeys.Refresh165
        assertEquals(mapOf(unlock.key to true, max.key to true), refreshRateChanges(max, true))
        assertEquals(mapOf(max.key to false), refreshRateChanges(max, false))
        assertEquals(mapOf(unlock.key to true), refreshRateChanges(unlock, true))
        assertEquals(mapOf(unlock.key to false, max.key to false), refreshRateChanges(unlock, false))
    }
}
