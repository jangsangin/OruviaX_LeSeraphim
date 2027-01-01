package com.mi.oruviax.scopes

import org.junit.Assert.*
import org.junit.Test

class SettingsAppearanceTest {
    @Test fun nativeCardSizeTracksExternalRebindWithoutCompounding() {
        val size = AccountDimension()
        assertEquals(90, size.resolve(60, 150))
        assertEquals(36, size.resolve(90, 60))
        assertEquals(60, size.resolve(36, 100))
        assertEquals(48, size.resolve(40, 40, 48))
        assertEquals(60, size.resolve(48, 200, 48))
        assertEquals(87, size.resolve(87, 100))
        assertEquals(-2, size.resolve(-2, 90, 48))
    }

    @Test fun lockedTitlesLeaveFixedExpandedRequestsAlone() {
        assertEquals(1, settingsTitleMode(0, true))
        assertEquals(1, settingsTitleMode(1, true))
        assertEquals(2, settingsTitleMode(2, true))
        assertEquals(0, settingsTitleMode(0, false))
    }

    @Test fun guideAndHomeAccountHideDifferentSetsOfRows() {
        assertTrue(hideSettingsRow("usercenter_guide", false, true))
        for (key in setOf("usercenter_preference", "member_sign")) {
            assertFalse(hideSettingsRow(key, false, true))
            assertTrue(hideSettingsRow(key, true, false))
        }
        assertFalse(hideSettingsRow("usercenter_guide", false, false))
        assertFalse(hideSettingsRow("app_update", true, true))
        assertFalse(hideSettingsRow(null, true, true))
    }

    @Test fun onlyOtaRecommendationsMatch() {
        assertTrue(settingsUpdateMessage("com.oplus.ota", null, null))
        assertTrue(settingsUpdateMessage(null, "com.coloros.ota", null))
        assertTrue(settingsUpdateMessage(null, null, "ota_settings"))
        assertFalse(settingsUpdateMessage("com.oplus.appplatform", null, "update_settings"))
        assertFalse(settingsUpdateMessage(null, null, null))
    }

    private class Messages(@JvmField var rows: List<String>)

    @Test fun reminderFilterRestoresNativeRowsAfterFailureAndHonorsConcurrentPublication() {
        val all = listOf("ota", "wifi")
        val onlyWifi = listOf("wifi")
        val model = Messages(all)
        val field = Messages::class.java.getDeclaredField("rows").apply { isAccessible = true }
        val failed = runCatching {
            field.showMessages(model, all, onlyWifi) {
                assertSame(onlyWifi, model.rows)
                error("Display failed")
            }
        }
        assertTrue(failed.exceptionOrNull() is IllegalStateException)
        assertSame(all, model.rows)
        val updated = listOf("other")
        field.showMessages(model, all, onlyWifi) { model.rows = updated }
        assertSame(updated, model.rows)
    }
}
