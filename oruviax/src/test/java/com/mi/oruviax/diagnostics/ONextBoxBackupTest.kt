package com.mi.oruviax.diagnostics

import com.mi.oruviax.launcher.LAUNCHER_GROUP
import com.mi.oruviax.scopes.APP_GROUP
import com.mi.oruviax.seraphim.SERAPHIM_GROUP
import org.junit.Assert.*
import org.junit.Test

class ONextBoxBackupTest {
    private fun backup(vararg rows: Triple<String, String, String>) = rows.joinToString(",",
        """{"version":1,"preferences":{"onextbox_prefs":{},"lsp_features":{""", "}}}") { (key, type, value) ->
        "\"$key\":{\"type\":\"$type\",\"value\":$value}"
    }

    @Test fun entriesGoToTheGroupThatKnowsThem() {
        val read = ONextBoxBackup.read(backup(
            Triple("launcher_ios_motion", "boolean", "true"), Triple("launcher_ios_bend", "int", "100"),
            Triple("gallery_unlock_gif", "boolean", "true"), Triple("installer_selected_package", "string", "\"one.two\""),
            Triple("systemui_control_centre_grid_enabled", "boolean", "true"), Triple("colorglass_tint", "float", "0.22"),
            Triple("unknown_option", "boolean", "true")))
        assertEquals(mapOf("launcher_ios_motion" to true, "launcher_ios_bend" to 100), read.getValue(LAUNCHER_GROUP))
        assertEquals(mapOf("gallery_unlock_gif" to true, "installer_package" to "one.two"), read.getValue(APP_GROUP))
        assertEquals(true, read.getValue(SERAPHIM_GROUP)["systemui_control_centre_grid_enabled"])
        assertTrue(read.values.none { "unknown_option" in it })
    }

    @Test fun everyPlaceOfTheMarketKeepsItsOwnSwitch() {
        val on = ONextBoxBackup.read(backup(Triple("app_market_remove_mine_recommendations", "boolean", "true"),
            Triple("app_market_hide_detail_recommendations", "boolean", "false")))
        assertEquals(mapOf("app_market_hide_detail_recommendations" to false, "app_market_remove_mine_recommendations" to true), on.getValue(APP_GROUP))
        val off = ONextBoxBackup.read(backup(Triple("app_market_remove_mine_recommendations", "boolean", "false"),
            Triple("weather_remove_ads", "boolean", "true")))
        assertEquals(mapOf("app_market_remove_mine_recommendations" to false, "weather_remove_ads" to true), off.getValue(APP_GROUP))
    }

    @Test fun wrongValuesAndForeignPicturesAreLeftOutAlone() {
        val read = ONextBoxBackup.read(backup(Triple("weather_remove_ads", "boolean", "true"),
            Triple("gallery_unlock_gif", "string", "\"yes\""), Triple("launcher_ios_bend", "int", "9999"),
            Triple("settings_ota_artwork", "string", "\"e26a2862-2826-4274-b61c-cd1a947ba4c8|0.5|0.5|1.0\"")))
        assertEquals(mapOf("weather_remove_ads" to true), read.getValue(APP_GROUP))
        assertTrue(read.getValue(LAUNCHER_GROUP).isEmpty())
    }

    @Test fun otherFilesAreRefused() {
        for (text in listOf("", "[]", "{}", """{"preferences":{"lsp_features":{}}}""", backup(Triple("unknown", "boolean", "true"))))
            assertThrows(BackupUnreadable::class.java) { ONextBoxBackup.read(text) }
    }
}
