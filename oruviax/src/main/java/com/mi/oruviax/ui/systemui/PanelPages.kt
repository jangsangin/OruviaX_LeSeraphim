package com.mi.oruviax.ui.systemui

import com.mi.oruviax.R
import com.mi.oruviax.scopes.Hosts
import com.mi.oruviax.systemui.MonetSettings

internal fun UiCatalog.panelPages() {
    val framework = setOf(Hosts.System)
    page("NotificationCenter", R.string.su_feature_group_notification_center,
        R.string.su_feature_system_ui_notification_center_entry_summary) {
        group(R.string.su_shade_custom_notification_corners)
        toggle("shade_hide_notification_settings", R.string.su_shade_hide_notification_settings)
        toggle("shade_custom_notification_corners", R.string.su_shade_custom_notification_corners)
        whenVisible(checked("shade_custom_notification_corners")) {
            slider("shade_notification_radius_tenths_dp", R.string.su_shade_notification_radius,
                0, 640, 180, "dp", divisor = 10)
            toggle("shade_notification_radius_popup", R.string.su_shade_notification_popup, default = true)
            toggle("shade_notification_radius_center", R.string.su_shade_notification_center, default = true)
            toggle("shade_notification_radius_lock", R.string.su_keyguard_page_title, default = true)
        }

        group(R.string.su_custom_group_notification_display)
        toggle("systemui_international_notification_style", R.string.su_feature_international_notification_style_title,
            R.string.su_feature_international_notification_style_summary)
        toggle("systemui_retain_lockscreen_notifications", R.string.su_retain_lockscreen_notifications_title,
            R.string.su_retain_lockscreen_notifications_summary)

        group(R.string.su_custom_group_notification_clear)
        toggle("notification_clear_custom_size", R.string.su_custom_notification_clear_size,
            R.string.su_custom_notification_clear_size_summary)
        whenVisible(checked("notification_clear_custom_size")) {
            slider("notification_clear_size_percent", R.string.su_custom_clear_size, 50, 150, 100, "%")
        }
        toggle("systemui_round_notification_clear_button", R.string.su_feature_round_notification_clear_button_title,
            R.string.su_feature_round_notification_clear_button_summary)
        toggle("systemui_hide_notification_clear", R.string.su_hide_notification_clear_title,
            R.string.su_hide_notification_clear_summary)

        group(R.string.su_notification_removal_title)
        link("NotificationRemoval", R.string.su_notification_removal_title,
            R.string.su_notification_removal_entry_summary)
    }
    page("NotificationRemoval", R.string.su_notification_removal_title,
        R.string.su_notification_removal_entry_summary, parent = "NotificationCenter") {
        group()
        toggle("notify_remove_overlay", R.string.su_notification_removal_overlay, needs = framework)
        toggle("notify_remove_vpn", R.string.su_notification_removal_vpn, needs = framework)
        toggle("notify_remove_developer", R.string.su_notification_removal_developer)
        toggle("notify_remove_extreme_refresh_rate", R.string.su_notification_removal_extreme_refresh_rate,
            needs = framework)
        toggle("notify_remove_charging", R.string.su_notification_removal_charging)
        toggle("notify_remove_flashlight", R.string.su_notification_removal_flashlight)
        toggle("notify_remove_consumption", R.string.su_notification_removal_consumption, needs = framework)
        toggle("notify_remove_performance", R.string.su_notification_removal_performance, needs = framework)
        toggle("notify_remove_dnd", R.string.su_notification_removal_dnd)
        toggle("notify_remove_hotspot", R.string.su_notification_removal_hotspot, needs = framework)
        toggle("notify_remove_mute", R.string.su_notification_removal_mute)
        toggle("notify_remove_gt", R.string.su_notification_removal_gt)
    }

    page("ControlCenter", R.string.su_feature_group_control_center,
        R.string.su_feature_system_ui_control_center_entry_summary) {
        group(R.string.su_qs_tile_corner_group)
        toggle("systemui_qs_tile_corner_enabled", R.string.su_qs_tile_corner_title,
            R.string.su_qs_tile_corner_summary)
        whenVisible(checked("systemui_qs_tile_corner_enabled")) {
            link("CornerSettings", R.string.su_qs_tile_corner_settings_title)
        }
        toggle("systemui_qs_slider_percentage_enabled", R.string.su_qs_slider_percentage_title,
            R.string.su_qs_slider_percentage_summary)
        whenVisible(checked("systemui_qs_slider_percentage_enabled")) {
            link("PercentageSettings", R.string.su_qs_slider_percentage_properties)
        }

        group(R.string.su_control_center_group_visibility)
        toggle("systemui_hide_qs_edit", R.string.su_feature_hide_qs_edit_title,
            R.string.su_feature_hide_qs_edit_summary)
        toggle("systemui_hide_qs_settings", R.string.su_feature_hide_qs_settings_title,
            R.string.su_feature_hide_qs_settings_summary)
        toggle("systemui_hide_qs_top_carrier", R.string.su_feature_hide_qs_top_carrier_title,
            R.string.su_feature_hide_qs_top_carrier_summary)
        toggle("systemui_hide_qs_more", R.string.su_feature_hide_qs_more_title,
            R.string.su_feature_hide_qs_more_summary)
    }
    page("CornerSettings", R.string.su_qs_tile_corner_settings_title, parent = "ControlCenter") {
        group(R.string.su_qs_tile_corner_radius)
        for (size in listOf("1x1", "1x2", "2x1", "2x2", "4x1", "4x2")) {
            cornerRadius("systemui_qs_tile_corner_radius_percent_$size", R.string.su_qs_tile_corner_size_radius, size)
        }
        group(R.string.su_qs_corner_device_space)
        cornerRadius("systemui_qs_device_corner_percent_square_device", R.string.su_qs_corner_device_tile_radius, "1x1")
        cornerRadius("systemui_qs_device_corner_percent_rectangle_device", R.string.su_qs_corner_device_tile_radius, "2x1")
        cornerRadius("systemui_qs_device_corner_percent_square_entrance", R.string.su_qs_corner_entrance_tile_radius, "1x1")
        cornerRadius("systemui_qs_device_corner_percent_rectangle_entrance", R.string.su_qs_corner_entrance_tile_radius, "2x1")
        cornerRadius("systemui_qs_device_corner_percent_empty_entrance", R.string.su_qs_corner_empty_tile_radius, "4x1")
    }
    page("PercentageSettings", R.string.su_qs_slider_percentage_properties, parent = "ControlCenter") {
        group(R.string.su_qs_slider_percentage_title)
        percentageStyle("systemui_qs_slider_percentage_size_sp", "systemui_qs_slider_percentage_color",
            "systemui_qs_slider_percentage_offset_percent")
    }

    page("Volume", R.string.su_feature_group_volume, R.string.su_feature_system_ui_volume_entry_summary) {
        group(R.string.su_custom_volume_steps)
        toggle("audio_custom_volume_steps", R.string.su_custom_volume_steps,
            R.string.su_custom_volume_steps_summary, needs = framework)
        whenVisible(checked("audio_custom_volume_steps")) {
            volumeSteps("audio_media_steps", R.string.su_custom_volume_media, 200)
            volumeSteps("audio_ring_steps", R.string.su_custom_volume_ring)
            volumeSteps("audio_notification_steps", R.string.su_custom_volume_notification)
            volumeSteps("audio_alarm_steps", R.string.su_custom_volume_alarm)
            volumeSteps("audio_call_steps", R.string.su_custom_volume_call)
        }

        group(R.string.su_side_volume_group)
        toggle("systemui_side_volume_percentage_enabled", R.string.su_side_volume_percentage_title,
            R.string.su_side_volume_percentage_summary)
        whenVisible(checked("systemui_side_volume_percentage_enabled")) {
            link("SideVolumePercentageSettings", R.string.su_qs_slider_percentage_properties)
        }
        toggle("systemui_side_volume_keep_wide", R.string.su_side_volume_keep_wide_title)

        group(R.string.su_volume_group_alerts)
        toggle("systemui_block_hearing_safety_warning", R.string.su_volume_block_hearing_safety_warning_title,
            R.string.su_volume_block_hearing_safety_warning_summary)
    }
    page("SideVolumePercentageSettings", R.string.su_qs_slider_percentage_properties, parent = "Volume") {
        group(R.string.su_side_volume_percentage_title)
        percentageStyle("systemui_side_volume_percentage_size_sp", "systemui_side_volume_percentage_color",
            "systemui_side_volume_percentage_offset_percent")
    }

    page("DynamicColor", R.string.su_feature_group_dynamic_color,
        R.string.su_feature_system_ui_dynamic_color_entry_summary) {
        group()
        val off = MonetSettings.OFF to R.string.su_feature_monet_color_spec_off
        choice(MonetSettings.SPEC, R.string.su_feature_monet_color_spec_title,
            MonetSettings.Spec.entries.map { it.id to it.label } + off,
            summary = R.string.su_feature_monet_color_spec_summary)
        choice(MonetSettings.PALETTE, R.string.su_feature_monet_palette_title,
            MonetSettings.Palette.entries.map { it.id to it.label } + off,
            default = MonetSettings.legacyPalette(checked(MonetSettings.PALETTE)),
            summary = R.string.su_feature_monet_palette_summary)
        toggle(MonetSettings.CUSTOM_SEED, R.string.su_monet_custom_seed_title)
        whenVisible(checked(MonetSettings.CUSTOM_SEED)) {
            color(MonetSettings.SEED, R.string.su_monet_seed_color, MonetSettings.DEFAULT_SEED.toInt())
        }
    }

    page("Native", R.string.su_feature_group_native, R.string.su_feature_system_ui_native_entry_summary) {
        group()
        toggle("native_notify_icon_enabled", R.string.su_feature_native_notify_icon_title,
            R.string.su_feature_native_notify_icon_summary)
        toggle("systemui_native_power_menu", R.string.su_feature_native_power_menu_title,
            R.string.su_feature_native_power_menu_summary)
        toggle("systemui_aosp_volume", R.string.su_feature_aosp_volume_title, R.string.su_feature_aosp_volume_summary)
        whenVisible(checked("systemui_aosp_volume")) {
            slider("systemui_aosp_volume_scale", R.string.su_feature_aosp_volume_scale, 50, 150, 100, "%", step = 5)
            toggle("systemui_aosp_volume_hide_in_qs", R.string.su_feature_aosp_volume_hide_in_qs,
                R.string.su_feature_aosp_volume_hide_in_qs_summary)
        }
        toggle("systemui_native_live_update", R.string.su_native_live_update_title,
            R.string.su_native_live_update_summary)
        toggle("systemui_c16_stacked_signal", R.string.su_feature_c16_stacked_signal_title,
            R.string.su_feature_c16_stacked_signal_summary)
        toggle("systemui_force_native_clipboard_overlay", R.string.su_feature_force_native_clipboard_overlay_title,
            R.string.su_feature_force_native_clipboard_overlay_summary)

        group(R.string.su_aosp_ui_charging_group)
        toggle("systemui_aosp_charging_ripple", R.string.su_aosp_ui_charging_effect_title)
        toggle("systemui_aosp_charging_sound", R.string.su_aosp_ui_charging_sound_title)
    }
}

private fun UiRows.cornerRadius(key: String, title: Int, size: String) {
    slider(key, title, -1, 100, -1, "%", titleArg = size, defaultLabel = R.string.su_custom_system_default)
}

private fun UiRows.percentageStyle(sizeKey: String, colorKey: String, offsetKey: String) {
    slider(sizeKey, R.string.su_qs_slider_percentage_size, 5, 22, 11, "sp")
    color(colorKey, R.string.su_qs_slider_percentage_color, 0)
    slider(offsetKey, R.string.su_qs_slider_percentage_offset, 0, 100, 10, "%")
}

private fun UiRows.volumeSteps(key: String, title: Int, max: Int = 100) {
    slider(key, title, 0, max, 0, needs = setOf(Hosts.System), defaultLabel = R.string.su_custom_system_default)
}
