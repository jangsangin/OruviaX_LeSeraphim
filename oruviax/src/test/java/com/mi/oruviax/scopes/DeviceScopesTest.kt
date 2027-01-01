package com.mi.oruviax.scopes

import android.content.pm.ApplicationInfo
import com.mi.oruviax.ui.ONextBoxFeature
import com.mi.oruviax.ui.RestartTarget
import com.mi.oruviax.ui.hasSettings
import org.junit.Assert.*
import org.junit.Test

class DeviceScopesTest {
    @Test fun permissionManagerActionsRecognizeEachGrantedAppButNotFrameworkAlone() {
        val action = RestartTarget.entries.single { it.feature == ONextBoxFeature.SecurityPermission }
        val state = AppSettingsState(loaded = true, connected = true, packages = setOf(Hosts.Permission))
        assertEquals(Target.Permission, action.host)
        assertTrue(action.available(state))
        assertFalse(action.available(state.copy(saving = true)))
        assertFalse(action.available(state.copy(connected = false)))
        for (pkg in listOf(Hosts.Controller, Hosts.ControllerAlt, Hosts.SafeCenter, Hosts.Settings)) {
            assertTrue(action.available(state.copy(packages = setOf(pkg))))
        }
        assertFalse(action.available(state.copy(packages = setOf(Hosts.System, Hosts.Ui, Hosts.Weather))))
        assertEquals(Hosts.Permission, restartProcess(Hosts.Permission, Hosts.Permission, null))
        assertNull(restartProcess(Hosts.Permission, Hosts.System, null))
    }

    @Test fun restartShortcutRequiresItsOwnGrantedHostAndAnIdleStore() {
        val state = AppSettingsState(loaded = true, connected = true, packages = setOf(Hosts.ThemeAlt))
        assertTrue(RestartTarget.Theme.available(state))
        assertFalse(RestartTarget.Theme.available(state.copy(connected = false)))
        assertFalse(RestartTarget.Theme.available(state.copy(saving = true)))
        assertFalse(RestartTarget.Battery.available(state))
        assertFalse(RestartTarget.Battery.available(state.copy(packages = setOf(Hosts.SharedPower))))
        assertTrue(RestartTarget.Battery.available(state.copy(packages = setOf(Hosts.Battery))))
        assertTrue(RestartTarget.entries.none { it.feature == ONextBoxFeature.AndroidSystem })
        assertTrue(RestartTarget.SystemUi.available(state.copy(packages = setOf(Hosts.Ui))))
        assertFalse(RestartTarget.SystemUi.available(state.copy(packages = setOf(Hosts.System))))
    }

    @Test fun persistentSystemUiRequiresItsOwnProcessAndOwnerUser() {
        val flags = ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_PERSISTENT
        assertTrue(systemUiOwner(Hosts.Ui, Hosts.Ui, flags, 10264, true))
        assertFalse(systemUiOwner(Hosts.Ui, Hosts.Ui, flags, 10264, false))
        assertFalse(systemUiOwner(Hosts.System, Hosts.Ui, flags, 10264, true))
        assertFalse(systemUiOwner(Hosts.Ui, Hosts.System, flags, 10264, true))
        assertFalse(systemUiOwner(Hosts.Ui, Hosts.Ui, flags, 1000, true))
        assertFalse(systemUiOwner(Hosts.Ui, Hosts.Ui, flags, 110264, true))
        assertFalse(systemUiOwner(Hosts.Ui, Hosts.Ui, ApplicationInfo.FLAG_SYSTEM, 10264, true))
        assertFalse(systemUiOwner(Hosts.Ui, Hosts.Ui, ApplicationInfo.FLAG_PERSISTENT, 10264, true))
        // Only inspect the generated command. Never send a signal from tests.
        val command = systemUiRestartCommand(10264)
        assertTrue(command.contains("= 10264 ]"))
        assertTrue(command.contains("= com.android.systemui ]"))
        assertTrue(command.contains("UID=,PID=,NAME="))
        assertTrue(command.contains("\"\$new\" != \"\$old\""))
        assertEquals(1, command.split("/system/bin/kill -TERM").size - 1)
        assertFalse(command.contains("force-stop"))
        assertFalse(command.contains("system_server"))
        assertTrue(runCatching { systemUiRestartCommand(1000) }.isFailure)
    }

    @Test fun sharedPowerCallbackUsesOnlyTheBatteryApk() {
        assertTrue(receivesAppHooks(Hosts.Battery, Hosts.Battery, true, Hosts.Battery))
        assertTrue(receivesAppHooks(Hosts.Battery, Hosts.BatteryUi, true, Hosts.SharedPower))
        assertTrue(receivesAppHooks(Hosts.Battery, Hosts.SharedPower, false, Hosts.SharedPower))
        assertFalse(receivesAppHooks(Hosts.Battery, Hosts.SharedPower, false, Hosts.Battery))
        assertFalse(receivesAppHooks(Hosts.Traffic, Hosts.SharedPower, false, Hosts.SharedPower))
        assertFalse(receivesAppHooks(Hosts.Battery, Hosts.BatteryUi, false, Hosts.SharedPower))
    }

    @Test fun independentAppsKeepTheirRestartAndSharedPowerIsNeverStopped() {
        assertEquals(Hosts.BatteryUi, restartProcess(Hosts.Battery, Hosts.SharedPower, Hosts.BatteryUi))
        assertEquals(Hosts.Battery, restartProcess(Hosts.Battery, Hosts.Battery, null))
        assertEquals(Hosts.Traffic, restartProcess(Hosts.Traffic, Hosts.Traffic, null))
        assertNull(restartProcess(Hosts.Battery, Hosts.SharedPower, Hosts.SharedPower))
        assertNull(restartProcess(Hosts.Battery, Hosts.SharedPower, null))
        assertNull(restartProcess(Hosts.SharedPower, Hosts.SharedPower, null))
        assertNull(restartProcess(Hosts.System, Hosts.System, null))
        assertNull(restartProcess(Hosts.Ui, Hosts.Ui, null))
        assertEquals(Hosts.SystemFiles, restartProcess(Hosts.SystemFiles, Hosts.SystemFiles, null))
        assertNull(restartProcess(Hosts.SystemFiles, Hosts.SystemFiles, null, persistent = true))
        assertNull(restartProcess(Hosts.SystemFiles, Hosts.SharedPower, null))
        assertEquals(Hosts.BatteryUi, restartProcess(Hosts.Battery, Hosts.SharedPower, Hosts.BatteryUi, persistent = true))
    }

    @Test fun pagesAndPermissionsMatch() {
        val pages = mapOf(
            ONextBoxFeature.MultiApp to (Target.Clones to 2),
            ONextBoxFeature.Battery to (Target.Battery to 11),
            ONextBoxFeature.SoftwareUpdate to (Target.Updater to 10),
            ONextBoxFeature.TrafficManagement to (Target.Traffic to 7),
            ONextBoxFeature.Weather to (Target.Weather to 4)
        )
        for ((feature, expected) in pages) {
            assertTrue(feature.hasSettings())
            assertEquals(expected.first, RestartTarget.entries.single { it.feature == feature }.host)
            assertEquals(expected.second, Option.entries.count { it.needs.firstOrNull() == expected.first })
        }
        assertEquals(Option.entries.size, Option.entries.map { it.key }.distinct().size)
        val state = AppSettingsState(connected = true, packages = setOf(Hosts.Clones, Hosts.Battery, Hosts.Updater))
        assertTrue(state.editable(Option.Cycles))
        assertFalse(state.editable(Option.KeepIdle))
        assertFalse(state.editable(Option.CloneSlots))
        assertTrue(state.editable(Option.StopVersions))
        assertFalse(state.editable(Option.StopFiles))
        assertTrue(state.copy(packages = state.packages + Hosts.SystemFiles).editable(Option.StopFiles))
        assertTrue(state.copy(packages = state.packages + Hosts.System).editable(Option.CloneApps))
    }

    @Test fun oldAndNewOptionsRemainIndependent() {
        val restored = Options.read(mapOf("theme_store_hide_ads" to true, "weather_remove_ads" to false,
            "ota_package_details" to true, "show_battery_cycle_count" to "true"))
        assertFalse(restored.on(Option.Cycles))
        val edited = restored.change(Option.WeatherAds, 1).change(Option.UpdateInfo, 0)
        assertTrue(edited.on(Option.Ads))
        assertTrue(edited.on(Option.WeatherAds))
        assertFalse(restored.on(Option.WeatherAds))
        assertTrue(restored.on(Option.UpdateInfo))
        assertFalse(edited.on(Option.UpdateInfo))
        assertTrue(Option.entries.none { Options().on(it) })
    }

    @Test fun cloningUsesOrdinaryEnabledAppsAndRetainsStockOrder() {
        assertTrue(cloneCandidate("example.one", 10_001, true))
        assertFalse(cloneCandidate("example.one", 10_001, false))
        assertFalse(cloneCandidate("android", 10_001, true))
        assertFalse(cloneCandidate(Hosts.Clones, 10_001, true))
        assertFalse(cloneCandidate("com.mi.oruviax", 10_100, true))
        assertFalse(cloneCandidate("example.isolated", 99_100, true))
        val original = listOf("b", "a")
        assertSame(original, cloneList(original, setOf("a")))
        assertEquals(listOf("b", "a", "c"), cloneList(original, setOf("a","c")))
        val changed = listOf("a", 9)
        assertSame(changed, cloneList(changed, setOf("c")))
        assertEquals(2, original.size)
    }

    @Test fun batteryParsingRejectsPlaceholdersAndInvalidDenominators() {
        assertNull(readCycles("-1"))
        assertNull(readCycles("2 cycles"))
        assertEquals(0, readCycles(" 0\n"))
        assertEquals(145, readCycles("145"))
        assertNull(validCapacity(Double.NaN))
        assertNull(validCapacity(0.0))
        assertNull(validCapacity(5_000_000.0))
        assertEquals(5001, validCapacity(5000.6))
        assertNull(HealthData(full = 100, rated = 0).ratio)
        assertEquals(1.01, HealthData(full = 5050, rated = 5000).ratio!!, 0.00001)
    }

    @Test fun defaultListIsStagedAndDoesNotModifyTheSystemList() {
        val defaults = listOf("one")
        assertEquals(listOf("one", "two"), idleDefaults(defaults) { it += "two" })
        assertNull(idleDefaults(listOf(null, "one")) { fail() })
        assertNull(idleDefaults(emptyList<String>()) { fail() })
        assertTrue(runCatching { idleDefaults(defaults) { it.clear(); error("bad extension") } }.isFailure)
        assertEquals(listOf("one"), defaults)
    }

    @Test fun roamingKeepsExistingUserChoiceAndRejectsNonAppUids() {
        assertFalse(editableUid(-1))
        assertFalse(editableUid(1000))
        assertFalse(editableUid(99000))
        assertTrue(editableUid(1_010_000))
        assertFalse(editableUid(20_000))
        assertEquals(2, backgroundSelection(2, true))
        assertEquals(1, backgroundSelection(-1, true))
        assertEquals(0, backgroundSelection(null, false))
    }

    @Test fun inlineTrafficScopeIsRestoredAfterExceptionsAndNesting() {
        val marker = ThreadLocal<Int>()
        marker.during(1) {
            assertTrue(runCatching { marker.during(2) { error("unavailable") } }.isFailure)
            assertEquals(1, marker.get())
        }
        assertNull(marker.get())
    }

    @Test fun manualUpdateAndUnknownMessagesPassThrough() {
        assertTrue(backgroundUpdateAction("oplus.intent.action.OTA_AUTO_DOWNLOAD", true, false))
        assertFalse(backgroundUpdateAction("oplus.intent.action.OTA_AUTO_DOWNLOAD", false, true))
        assertTrue(backgroundUpdateAction("oplus.intent.action.OTA_DELAY_AUTO_INSTALL", false, true))
        assertFalse(backgroundUpdateAction(null, true, true))
        assertFalse(backgroundUpdateAction("manual", true, true))
        assertTrue(backgroundUpdateMessage(3001, false, true, false))
        assertTrue(backgroundUpdateMessage(6001, false, false, true))
        assertTrue(backgroundUpdateMessage(6002, true, false, true))
        assertFalse(backgroundUpdateMessage(6002, false, true, true))
        assertFalse(backgroundUpdateMessage(6003, false, true, true))
        assertFalse(backgroundUpdateMessage(6004, true, true, true))
        assertFalse(backgroundUpdateMessage(3001, false, false, true))
    }

    @Test fun packageLinksAreOnlyExplicitWebAddresses() {
        assertEquals("https://example.org/ota.zip", cachedPackageLink(" https://example.org/ota.zip "))
        listOf(null, "content://settings/system", "file:///system", "javascript:void(0)",
            "https://user@example.org/x", "https:///tmp", "https://example.org/#fragment",
            "https://example.org/\nnext").forEach { assertNull(cachedPackageLink(it)) }
    }
}
