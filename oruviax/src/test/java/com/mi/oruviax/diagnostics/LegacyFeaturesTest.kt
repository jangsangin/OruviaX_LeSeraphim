package com.mi.oruviax.diagnostics

import com.mi.oruviax.launcher.DISSOLVE_KEY
import com.mi.oruviax.launcher.LAUNCHER_GROUP
import com.mi.oruviax.launcher.layout.APPLY_KEY
import com.mi.oruviax.launcher.layout.GRID_KEY
import com.mi.oruviax.scopes.APP_GROUP
import com.mi.oruviax.scopes.InstallerConfig
import com.mi.oruviax.scopes.LEGACY_SETTINGS_ENTRY
import com.mi.oruviax.scopes.Option
import com.mi.oruviax.ui.systemui.HIDE_EMERGENCY
import com.mi.oruviax.ui.systemui.KEEP_TOUCH
import com.mi.oruviax.ui.systemui.UiCatalog
import com.mi.oruviax.ui.systemui.UiKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LegacyFeaturesTest {
    private fun apps(vararg pairs: Pair<String, Any>) =
        LegacyFeatures.convert(mapOf(*pairs)).getValue(APP_GROUP)

    @Test fun importIsSparseTypedAndDividedByHost() {
        val packages = mutableSetOf("com.android.settings", "com.example.app")
        val desktop = mapOf(
            GRID_KEY to "1:5:8", DISSOLVE_KEY to true, "launcher_hide_widget_labels" to true,
            "launcher_hide_recent_apps_packages" to packages,
            "launcher_icon_size_percent" to 115, "recent_task_radius_dp" to -1,
            "launcher_ios_open_speed" to 120, "launcher_taskbar_search_box" to true,
        )
        val app = mapOf(
            Option.Cycles.key to false, Option.BrowserRemoveAds.key to true,
            Option.SuperResolution.key to true, Option.VideoColor.key to false,
            Option.AssistantNativePower.key to true, Option.AssistantNativeCircle.key to false,
            Option.StatusRpmbKey.key to 3, Option.StatusPKIGroupCert.key to 0,
            Option.KeyboardBlurRadiusValue.key to 50, Option.WallpaperPercent.key to 130,
            "statusbar_custom_sim_order" to "1,0", "systemui_custom_carrier_name_sim1" to "SIM A",
        )
        val result = LegacyFeatures.convert(desktop + app)
        assertEquals(configGroups.toSet(), result.keys)
        assertEquals(desktop + ("launcher_taskbar_search_box" to 1), result.getValue(LAUNCHER_GROUP))
        assertEquals(app, result.getValue(APP_GROUP))
        packages.clear()
        assertEquals(setOf("com.android.settings", "com.example.app"),
            result.getValue(LAUNCHER_GROUP)["launcher_hide_recent_apps_packages"])
        assertTrue(LegacyFeatures.convert(emptyMap()).values.all { it.isEmpty() })
    }

    @Test fun recognizedSettingsUseTheirOriginalUnitsAndPolarity() {
        val result = apps(
            LEGACY_SETTINGS_ENTRY to true, "systemui_aosp_back_panel" to true,
            "athena_c17_vpn_protection_enabled" to false, "installer_remove_ads" to true,
            "installer_selected_package" to "com.example.installer",
            "installer_intercept_session_install" to true, "installer_intercept_uninstall" to false,
            Option.Gain.key to 1.7f,
            Option.GameSkin.key to "genshin-hutao", Option.MtManager.key to "bin.mt.plus",
        )
        assertEquals(mapOf(
            Option.SettingsPosition.key to 1, "systemui_back_gesture_style" to 0,
            Option.AthenaSwipeUp.key to false, Option.AppDetailRemoveAds.key to true,
            InstallerConfig.KEY_PACKAGE to "com.example.installer",
            InstallerConfig.KEY_SESSION to true, InstallerConfig.KEY_UNINSTALL to false,
            Option.Gain.key to 17,
            Option.GameSkin.key to 3, Option.MtManager.key to true,
        ), result)
        for (factor in listOf(-1f, 1f)) assertEquals(-1, apps(Option.Gain.key to factor)[Option.Gain.key])
        assertEquals(1, apps("systemui_back_gesture_style" to 2)["systemui_back_gesture_style"])
    }

    @Test fun splitKeysKeepExplicitModernValuesRegardlessOfOrder() {
        val pairs = listOf(
            "app_market_remove_update_download_recommendations" to true,
            Option.AppMarketUpdate.key to false, LEGACY_SETTINGS_ENTRY to true,
            Option.SettingsPosition.key to 0, "systemui_aosp_back_panel" to true,
            "systemui_back_gesture_style" to 1, "installer_remove_ads" to true,
            Option.AppDetailRemoveAds.key to false,
        )
        val expected = mapOf(
            Option.AppMarketUpdate.key to false, Option.AppMarketDownload.key to true,
            Option.SettingsPosition.key to 0, "systemui_back_gesture_style" to 1,
            Option.AppDetailRemoveAds.key to false,
        )
        for (order in listOf(pairs, pairs.reversed()))
            assertEquals(expected, LegacyFeatures.convert(order.toMap()).getValue(APP_GROUP))
    }

    @Test fun allPortableSystemUiFieldsRoundTrip() {
        val values = UiCatalog.fields.filterKeys {
            it !in setOf(HIDE_EMERGENCY, KEEP_TOUCH, "systemui_block_hearing_safety_warning")
        }.mapValues { (_, item) ->
            when (item.kind) {
                UiKind.Color -> 0xff123456L
                UiKind.Apps -> setOf("com.example.media")
                else -> requireNotNull(item.default)
            }
        }
        assertEquals(values, LegacyFeatures.convert(values).getValue(APP_GROUP))
    }

    @Test fun oldInsetsUseSignedOffsetsButIconOrderAloneDoesNotMoveAnything() {
        assertEquals(mapOf(
            "statusbar_adjust_sides" to true, "statusbar_icon_left_x" to 4, "statusbar_icon_right_x" to -6,
            "statusbar_icon_left_y" to -2, "statusbar_icon_right_y" to -2,
        ), apps(
            "statusbar_custom_margins_enabled" to true, "statusbar_custom_vertical_margins_enabled" to true,
            "statusbar_left_margin_offset" to 4, "statusbar_right_margin_offset" to 6,
            "statusbar_top_margin_offset" to 2, "statusbar_bottom_margin_offset" to 6,
        ))
        assertTrue(apps("statusbar_custom_margins_enabled" to false,
            "statusbar_custom_vertical_margins_enabled" to false, "statusbar_left_margin_offset" to 0).isEmpty())
        assertEquals(mapOf("statusbar_adjust_sides" to false), apps(
            "statusbar_adjust_sides" to false, "statusbar_custom_margins_enabled" to true,
            "statusbar_left_margin_offset" to 4,
        ))
    }

    @Test fun incompatibleValuesAndOperationRequestsDoNotPolluteOtherKeys() {
        val result = LegacyFeatures.convert(mapOf(
            "unknown_setting" to true, APPLY_KEY to "pending", GRID_KEY to "1:7:18",
            "launcher_free_folder" to true, "launcher_all_number_badge" to true,
            "launcher_taskbar_search_box" to false, "launcher_custom_icon_size" to 1,
            Option.Gain.key to Float.NaN, Option.MtManager.key to "com.example.other",
            Option.GameSkin.key to "unknown-skin", Option.SettingsPosition.key to 99,
            Option.OtaArtwork.key to "00000000-0000-0000-0000-000000000000|0.5|0.5|1.0",
            "system_display_density" to "previous request", "permission_launch_reset_once" to "pending",
            "statusbar_custom_order" to "wifi,wifi", HIDE_EMERGENCY to true, KEEP_TOUCH to false,
            Option.WeatherAds.key to true,
        ))
        assertEquals(mapOf("launcher_full_page_folders" to true, "launcher_taskbar_search_box" to 0), result.getValue(LAUNCHER_GROUP))
        assertEquals(mapOf(Option.WeatherAds.key to true), result.getValue(APP_GROUP))
    }
}
