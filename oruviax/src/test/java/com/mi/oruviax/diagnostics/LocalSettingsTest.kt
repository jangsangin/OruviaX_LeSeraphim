package com.mi.oruviax.diagnostics

import com.mi.oruviax.ui.DeskCodec
import com.mi.oruviax.ui.DeskItem
import com.mi.oruviax.ui.DeskLayout
import com.mi.oruviax.ui.DeskStyle
import org.junit.Assert.*
import org.junit.Test

class LocalSettingsTest {
    @Test fun onlyPortableFilesAndFieldsAreAccepted() {
        assertEquals(setOf("appearance", "feature_desk", "software_updates"), LocalSettings.groups)
        val privateFields = mapOf(
            "intro_watched" to true, "activation_version" to 1, "developer_safe_mode" to true,
            "show_fps_monitor" to true, "app_language" to "en", "searchHistory" to "[\"private\"]",
            "auto_silent_update" to true, "selected_backend" to "/sys/path", "avatar" to "file:///data/pic",
            "auto_start_enabled" to true, "selected_index" to 2, "last_auto_silent_update_check" to 123L,
        )
        for (group in LocalSettings.groups) assertTrue(LocalSettings.capture(group, privateFields).isEmpty())
        for (group in listOf("welcome", "developer_diagnostics", "touch_sampling_page", "wallet_card_catalog",
            "onextbox_prefs", "other", "../appearance")) {
            assertTrue(LocalSettings.capture(group, mapOf("style" to "COUI", "startup" to true)).isEmpty())
        }
        assertTrue(LocalSettings.convert(privateFields).isEmpty())
    }

    @Test fun allInterfacesAndSeasonSettingsKeepTheirOwnValueTypes() {
        val expected = mapOf(
            "style" to "ORUVIA", "MD3E.mode" to "System", "COUI.mode" to "Dark", "ORUVIA.mode" to "Light",
            "MD3E.accent" to "Mint", "ORUVIA.hideLabels" to true, "collapse" to "Bottom",
            "ORUVIA.collapse" to "Right", "materialPalette" to "TonalSpot", "materialPalette2026" to "CMF",
            "materialSpec" to 2025, "materialSeed" to 0xFF332211L, "materialFloating" to true,
            "couiMonet" to true, "couiKeyColor" to 0xFF334455.toInt(), "couiPalette" to 8, "couiSpec" to 2,
            "couiPalette2026" to "Content", "couiAccent" to "Purple", "flowBackground" to false,
            "seasons.enabled" to true, "seasons.holidayRegion" to "China", "seasons.division" to "SolarTerms", "seasons.snowAmount" to "Heavy",
            "seasons.springFestival" to "AlwaysOn", "seasons.winter" to "AlwaysOff", "seasons.newYear" to "Auto",
            "app_visual_outline_mode" to "On", "app_switch_haptics" to false,
        )
        val invalid = mapOf("classicIcon" to 1, "MD3E.collapse" to "Right", "other.mode" to "Light",
            "barMode" to "liquid_glass", "seasons.unknown" to "Auto", "app_visual_blur_mode" to "Unknown")
        assertEquals(expected, LocalSettings.capture("appearance", expected + invalid))
        assertTrue(LocalSettings.capture("appearance", mapOf("couiPalette" to 9, "couiSpec" to 2025,
            "couiKeyColor" to 0x00FF00, "materialSpec" to 2024, "materialSeed" to Long.MAX_VALUE,
            "couiMonet" to "true", "materialPalette" to "CMF", "style" to "ColorOs")).isEmpty())
    }

    @Test fun oldColorOsThemeAndNavigationUseTheOriginalPrecedence() {
        val converted = LocalSettings.convert(mapOf(
            "app_ui_style" to "ColorOs16", "app_theme_mode" to "Light", "coloros_theme_mode" to "MonetDark",
            "app_theme_palette_style" to 4, "app_theme_color_spec" to 2, "app_theme_key_color" to 0xFF3482FFL,
            "app_coui_accent" to "Red", "app_coloros17_smoother_card_corners" to true,
            "app_switch_haptics" to false, "feature_background_style" to 2, "bottom_bar_hide_labels" to true,
            "bottom_bar_auto_collapse" to "right", "floating_bottom_bar_mode" to "standard",
            "liquid_glass_bottom_bar" to true, "main_page_swipe_enabled" to true, "sub_page_swipe_enabled" to false,
            "blur_effect_enabled" to false, "app_visual_blur_mode" to "On",
            "app_visual_outline_mode" to "FollowSystem", "app_animation_blur_mode" to "Off",
            "pop_direction_follows_swipe_edge" to true,
        ))
        val expected = mapOf(
            "style" to "COUI", "COUI.mode" to "Dark", "couiMonet" to true,
            "couiPalette" to 4, "couiSpec" to 2, "couiPalette2026" to "CMF",
            "couiKeyColor" to 0xFF3482FF.toInt(), "couiAccent" to "Red", "app_coloros17_smoother_card_corners" to true,
            "app_switch_haptics" to false, "flowBackground" to true, "COUI.hideLabels" to true,
            "collapse" to "Right", "barMode" to "Standard", "mainSwipe" to true, "subSwipe" to false,
            "app_visual_blur_mode" to "On", "app_visual_outline_mode" to "FollowSystem", "app_animation_blur_mode" to "Off",
        )
        assertEquals(mapOf("appearance" to expected), converted)
        assertEquals(expected, LocalSettings.capture("appearance", converted.getValue("appearance")))
    }

    @Test fun oldFallbacksAndUpdateChoicesDoNotImportActions() {
        val converted = LocalSettings.convert(mapOf(
            "app_ui_style" to "ColorOs", "app_theme_mode" to "System", "app_theme_key_color" to -1L,
            "liquid_glass_bottom_bar" to true, "blur_effect_enabled" to false, "feature_background_style" to 0,
            "update_channel" to "GitHubCi", "launch_update_prompt" to false, "auto_silent_update" to true,
            "update_notifications" to true, "feature_updates_seen" to "obsolete",
        ))
        assertEquals(mapOf("style" to "COUI", "COUI.mode" to "System", "couiMonet" to false, "barMode" to "LiquidGlass",
            "app_visual_blur_mode" to "Off", "flowBackground" to false), converted["appearance"])
        assertEquals(mapOf("channel" to "Ci", "startup" to false), converted["software_updates"])
        assertEquals(mapOf("channel" to "PreRelease"),
            LocalSettings.capture("software_updates", mapOf("channel" to "PreRelease", "startup" to 1)))
        assertTrue(LocalSettings.convert(mapOf("app_theme_mode" to "Auto", "update_channel" to "unknown",
            "app_theme_palette_style" to -1, "app_theme_color_spec" to 9, "app_ui_style" to "invalid")).isEmpty())
    }

    @Test fun deskFiltersForeignIdsAndPrivateLabelsAndPreservesFolderOrder() {
        val folder = DeskItem("folder:3", 2, 4, 2, 2, listOf("Settings", "Desktop", "Desktop", "Unknown"),
            title = "private folder", style = 2)
        val feature = DeskCodec.encode(DeskLayout(4, listOf(folder, DeskItem("AppSettings", 0, 0))))
        val shortcut = DeskCodec.encode(DeskLayout(3, listOf(DeskItem("AppSettings", 1, 3), DeskItem("Desktop", 0, 0))))
        val captured = LocalSettings.capture("feature_desk", mapOf(
            "layout" to shortcut, "layout_onextbox" to feature, "searchHistory" to "private search",
            "style" to """{"columns":5,"iconSize":200,"fontIndex":-1,"corner":0}""", "styleMode" to "Manual",
        ))
        assertFalse(captured.toString().contains("private"))
        assertEquals(DeskCodec.encode(DeskLayout(4, listOf(folder.copy(title = "", members = listOf("Settings", "Desktop"))))),
            captured["layout_onextbox"])
        assertEquals(DeskCodec.encode(DeskLayout(3, listOf(DeskItem("AppSettings", 1, 3)))), captured["layout"])
        assertEquals("Manual", captured["styleMode"])
        assertEquals(DeskStyle(columns = 5, iconSize = 100, fontIndex = 0), DeskCodec.style(captured["style"] as String))
        assertTrue(DeskCodec.hasExplicitCorner(captured["style"] as String))
        assertEquals(captured, LocalSettings.capture("feature_desk", captured))
    }

    @Test fun malformedOrUnboundedLayoutsAreSkippedWithoutResettingOtherChoices() {
        for (bad in listOf(
            "../appearance", "x".repeat(33_000), "{", """{"version":2,"layout":{"columns":4,"items":[]}}""",
            DeskCodec.encode(DeskLayout(4, listOf(DeskItem("Desktop", Int.MAX_VALUE, 0)))),
            DeskCodec.encode(DeskLayout(4, listOf(DeskItem("/files/private", 0, 0)))),
        )) {
            assertEquals(mapOf("styleMode" to "Follow"), LocalSettings.capture("feature_desk", mapOf(
                "layout_onextbox" to bad, "styleMode" to "Follow", "style" to """{"iconPath":"/not/allowed"}""")))
        }
    }
}
