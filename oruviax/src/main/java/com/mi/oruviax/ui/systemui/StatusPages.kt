package com.mi.oruviax.ui.systemui

import com.mi.oruviax.R
import com.mi.oruviax.scopes.Hosts

private const val STATUS = "StatusBar"
private const val LAYOUT = "StatusBarLayout"
private const val ORDER_ENABLED = "statusbar_custom_order_enabled"
private const val ICON_ORDER = "statusbar_custom_order"
private const val SIM_ORDER_ENABLED = "statusbar_custom_sim_order_enabled"
private const val SIM_ORDER = "statusbar_custom_sim_order"
private const val CARRIER_1 = "systemui_custom_carrier_name_sim1"
private const val CARRIER_2 = "systemui_custom_carrier_name_sim2"

internal fun UiCatalog.statusPages() {
    page(STATUS, R.string.su_feature_group_beautify, R.string.su_feature_system_ui_status_bar_entry_summary) {}
    statusLayout()
    page("StatusBarNetwork", R.string.su_status_bar_group_network, R.string.su_statusbar_category_network_summary, STATUS) {
        networkSettings()
    }
    page("StatusBarSpeed", R.string.su_network_speed_title, R.string.su_statusbar_category_speed_summary, STATUS) {
        speedSettings()
    }
    page("StatusBarPower", R.string.su_power_indicator_title, R.string.su_statusbar_category_power_summary, STATUS) {
        powerSettings()
    }
    page("StatusBarBattery", R.string.su_status_bar_group_battery, R.string.su_statusbar_category_battery_summary, STATUS) {
        group()
        toggle("systemui_fluid_cloud_battery", R.string.su_feature_fluid_cloud_battery_title,
            R.string.su_feature_fluid_cloud_battery_summary)
    }
    page("StatusBarInteraction", R.string.su_status_bar_group_interaction, R.string.su_statusbar_category_interaction_summary, STATUS) {
        group()
        toggle("systemui_double_tap_scroll_to_top", R.string.su_feature_status_bar_double_tap_to_top_title,
            R.string.su_feature_status_bar_double_tap_to_top_summary)
        toggle("systemui_scroll_to_top_whitelist_bypass", R.string.su_feature_status_bar_remove_to_top_whitelist_title,
            R.string.su_feature_status_bar_remove_to_top_whitelist_summary, needs = setOf(Hosts.System))
        toggle("systemui_status_bar_keep_in_recents", R.string.su_status_bar_keep_title, R.string.su_status_bar_keep_summary)
    }
    page("Clock", R.string.su_clock_page_title, R.string.su_clock_page_summary) {
        group()
        val secondsHosts = setOf(Hosts.Ui, Hosts.Settings)
        toggle("systemui_permanent_clock_seconds", R.string.su_feature_permanent_clock_seconds_title,
            R.string.su_feature_permanent_clock_seconds_summary, needs = secondsHosts)
        whenVisible(checked("systemui_permanent_clock_seconds")) {
            toggle("systemui_clock_lock_seconds", R.string.su_clock_lock_seconds, needs = secondsHosts)
        }
        toggle("systemui_clock_period_enabled", R.string.su_clock_period_title)
        whenVisible(checked("systemui_clock_period_enabled")) {
            choice("systemui_clock_period_format", R.string.su_clock_period_format, listOf(
                0 to R.string.su_clock_period_am_pm,
                1 to R.string.su_clock_period_detailed,
            ), default = 1)
            toggle("systemui_clock_period_small", R.string.su_clock_period_small)
            toggle("systemui_clock_period_shade", R.string.su_clock_period_shade)
        }
        toggle("systemui_clock_compact_spacing", R.string.su_clock_compact_spacing)
        toggle("systemui_clock_tabular_digits", R.string.su_clock_tabular_digits)
    }
    page("FluidCloud", R.string.su_feature_fluid_cloud_title, R.string.su_feature_fluid_cloud_entry_summary) {
        group(R.string.su_feature_fluid_cloud_card_group)
        toggle("systemui_fluid_cloud_unified_material", R.string.su_feature_fluid_cloud_material_title)
        group(R.string.su_fluid_media_group)
        toggle("systemui_fluid_cloud_media_blacklist_enabled", R.string.su_fluid_media_blacklist_title,
            R.string.su_fluid_media_blacklist_summary)
        whenVisible(checked("systemui_fluid_cloud_media_blacklist_enabled")) {
            apps("systemui_fluid_cloud_media_blacklist_packages", R.string.su_fluid_media_apps_title)
        }
        group(R.string.su_fluid_browser_group)
        toggle(CLOUD_BROWSER, R.string.su_fluid_browser_title,
            R.string.su_fluid_browser_summary, needs = setOf("com.coloros.colordirectservice", "com.oplus.metis"))
        group(R.string.su_fluid_recents_group)
        toggle("fluid_cloud_keep_in_recents", R.string.su_fluid_recents_title, R.string.su_fluid_recents_summary)
    }
}

private fun UiCatalog.statusLayout() {
    page(LAYOUT, R.string.su_statusbar_layout_group, R.string.su_statusbar_category_layout_summary, STATUS) {
        group(R.string.su_statusbar_arrangement_group)
        toggle(ORDER_ENABLED, R.string.su_statusbar_order_title)
        whenVisible(checked(ORDER_ENABLED)) {
            link("IconOrder", R.string.su_statusbar_order_settings_title)
        }
        toggle("statusbar_mirror_layout", R.string.su_sb_mirror_layout)
        group(R.string.su_statusbar_geometry_group)
        toggle("statusbar_adjust_sides", R.string.su_sb_adjust_sides)
        whenVisible(checked("statusbar_adjust_sides")) {
            slider("statusbar_icon_left_x", R.string.su_sb_left_x, -40, 40, 0, "dp")
            slider("statusbar_icon_left_y", R.string.su_sb_left_y, -28, 28, 0, "dp")
            slider("statusbar_icon_left_scale", R.string.su_sb_left_scale, 50, 150, 100, "%")
            slider("statusbar_icon_right_x", R.string.su_sb_right_x, -40, 40, 0, "dp")
            slider("statusbar_icon_right_y", R.string.su_sb_right_y, -28, 28, 0, "dp")
            slider("statusbar_icon_right_scale", R.string.su_sb_right_scale, 50, 150, 100, "%")
        }
    }
    page("IconOrder", R.string.su_statusbar_order_title, parent = LAYOUT) {
        group(R.string.su_statusbar_order_groups)
        reset(R.string.su_statusbar_order_reset, listOf(ICON_ORDER, SIM_ORDER_ENABLED, SIM_ORDER))
        order(ICON_ORDER, R.string.su_statusbar_order_settings_title, listOf(
            "logging" to R.string.su_statusbar_icon_logging,
            "hotspot" to R.string.su_statusbar_icon_hotspot,
            "data_saver" to R.string.su_statusbar_icon_data_saver,
            "cast" to R.string.su_statusbar_icon_cast,
            "vpn" to R.string.su_statusbar_icon_vpn,
            "nfc" to R.string.su_statusbar_icon_nfc,
            "headset" to R.string.su_statusbar_icon_headset,
            "alarm_clock" to R.string.su_statusbar_icon_alarm,
            "volume" to R.string.su_statusbar_icon_volume,
            "bluetooth" to R.string.su_statusbar_icon_bluetooth,
            "location" to R.string.su_statusbar_icon_location,
            "rotate" to R.string.su_statusbar_icon_rotate,
            "managed_profile" to R.string.su_statusbar_icon_work_profile,
            "mute" to R.string.su_statusbar_icon_mute,
            "network_speed" to R.string.su_statusbar_icon_network_speed,
            "zen" to R.string.su_statusbar_icon_zen,
            "mobile" to R.string.su_statusbar_icon_mobile,
            "nosim_all" to R.string.su_statusbar_icon_no_sim,
            "wifi" to R.string.su_statusbar_icon_wifi,
            "dynamic_info" to R.string.su_statusbar_icon_dynamic_info,
            "airplane" to R.string.su_statusbar_icon_airplane,
        ))
        toggle(SIM_ORDER_ENABLED, R.string.su_statusbar_sim_order_title)
        whenVisible(checked(ORDER_ENABLED) && checked(SIM_ORDER_ENABLED)) {
            order(SIM_ORDER, R.string.su_statusbar_icon_mobile, listOf(
                "0" to R.string.su_statusbar_sim1,
                "1" to R.string.su_statusbar_sim2,
            ))
        }
    }
}

private fun UiRows.networkSettings() {
    group(R.string.su_carrier_name_group)
    toggle("systemui_custom_carrier_name_enabled", R.string.su_carrier_name_title, R.string.su_carrier_name_summary)
    whenVisible(checked("systemui_custom_carrier_name_enabled")) {
        text(CARRIER_1, R.string.su_carrier_name_sim1, R.string.su_carrier_name_original)
        text(CARRIER_2, R.string.su_carrier_name_sim2, R.string.su_carrier_name_original)
        reset(R.string.su_carrier_name_reset, listOf(CARRIER_1, CARRIER_2))
    }

    group(R.string.su_feature_large_network_type_title)
    toggle("systemui_large_network_type", R.string.su_feature_large_network_type_title,
        R.string.su_feature_large_network_type_summary)
    whenVisible(checked("systemui_large_network_type")) {
        choice("systemui_large_network_type_position", R.string.su_feature_large_network_position_title, listOf(
            0 to R.string.su_feature_large_network_position_left,
            1 to R.string.su_feature_large_network_position_right,
        ), default = 1)
        toggle("systemui_large_network_type_artwork", R.string.su_feature_large_network_artwork_title,
            R.string.su_feature_large_network_artwork_summary)
        val artwork = checked("systemui_large_network_type_artwork")
        whenVisible(!artwork, otherwise = {
            toggle("systemui_large_network_type_artwork_lte", R.string.su_feature_large_network_lte_title,
                R.string.su_feature_large_network_lte_summary)
        }) {
            toggle("systemui_large_network_type_system_font", R.string.su_feature_large_network_font_title,
                R.string.su_feature_large_network_font_summary)
            whenVisible(checked("systemui_large_network_type_system_font")) {
                toggle("systemui_large_network_type_bold", R.string.su_feature_large_network_bold_title,
                    R.string.su_feature_large_network_bold_summary)
            }
        }
    }

    group(R.string.su_status_bar_group_network)
    toggle("systemui_only_data_sim_signal", R.string.su_feature_only_data_sim_signal_title,
        R.string.su_feature_only_data_sim_signal_summary)
    whenVisible(checked("systemui_only_data_sim_signal")) {
        toggle("systemui_only_data_sim_signal_independent_only", R.string.su_feature_only_data_sim_independent_title)
    }
    toggle("systemui_international_network_display", R.string.su_feature_international_network_display_title,
        R.string.su_feature_international_network_display_summary)
    toggle("systemui_hide_mobile_roaming_indicator", R.string.su_feature_hide_mobile_roaming_indicator_title,
        R.string.su_feature_hide_mobile_roaming_indicator_summary)
    toggle("systemui_hide_network_activity_indicator", R.string.su_feature_hide_network_activity_indicator_title,
        R.string.su_feature_hide_network_activity_indicator_summary)
    toggle("systemui_hide_disconnected_bluetooth", R.string.su_feature_hide_disconnected_bluetooth_title,
        R.string.su_feature_hide_disconnected_bluetooth_summary)
}

private fun UiRows.speedSettings() {
    group(R.string.su_network_speed_title)
    toggle("systemui_network_speed_refresh_second", R.string.su_network_speed_refresh_second)
    whenVisible(checked("systemui_network_speed_refresh_second")) {
        slider("systemui_network_speed_interval_ms", R.string.su_network_speed_interval, 500, 10000, 1000,
            "s", step = 500, divisor = 1000)
    }
    toggle("systemui_network_speed_hide_low_speed", R.string.su_network_speed_hide_low_speed)
    whenVisible(checked("systemui_network_speed_hide_low_speed")) {
        slider("systemui_network_speed_low_speed_threshold_kbps", R.string.su_network_speed_low_speed_threshold,
            1, 1024, 100, "KB/s")
    }
    toggle("systemui_network_speed_hide_per_second", R.string.su_network_speed_hide_per_second)
    toggle("systemui_network_speed_hide_units", R.string.su_network_speed_hide_units)
    toggle("systemui_network_speed_single_line", R.string.su_network_speed_single_line)
    toggle("systemui_network_speed_follow_font_weight", R.string.su_network_speed_follow_font_weight)
    toggle("systemui_network_speed_custom_font_size", R.string.su_network_speed_custom_font_size)
    whenVisible(checked("systemui_network_speed_custom_font_size")) {
        slider("systemui_network_speed_font_size_dp", R.string.su_network_speed_font_size, 2, 14, 9, "dp")
    }
}

private fun UiRows.powerSettings() {
    group(R.string.su_power_indicator_title)
    toggle("statusbar_power_enabled", R.string.su_power_indicator_title, R.string.su_power_indicator_summary)
    whenVisible(checked("statusbar_power_enabled")) {
        slider("statusbar_power_interval", R.string.su_power_indicator_interval, 500, 10000, 2000,
            "s", step = 500, divisor = 1000)
        choice("statusbar_power_decimals", R.string.su_power_indicator_precision, listOf(
            0 to R.string.su_power_precision_0,
            1 to R.string.su_power_precision_1,
            2 to R.string.su_power_precision_2,
        ), default = 1)
        choice("statusbar_power_scale", R.string.su_power_indicator_scale, listOf(
            0 to R.string.su_power_indicator_scale_original,
            1 to R.string.su_power_indicator_scale_double,
            2 to R.string.su_power_indicator_scale_half,
        ), summary = R.string.su_power_indicator_scale_notice)
        choice("statusbar_power_source", R.string.su_power_indicator_source, listOf(
            0 to R.string.su_power_indicator_source_api,
            3 to R.string.su_power_indicator_source_api_ma,
            1 to R.string.su_power_indicator_source_ma,
            2 to R.string.su_power_indicator_source_ua,
        ), summary = R.string.su_power_indicator_source_notice)
        toggle(HIDE_CHARGING, R.string.su_power_indicator_hide_charging,
            R.string.su_power_indicator_charging_notice, default = true)
        toggle(ONLY_CHARGING, R.string.su_power_indicator_only_charging)
        slider("statusbar_power_font", R.string.su_power_indicator_font, 8, 16, 10, "sp")
        toggle("statusbar_power_follow_font_weight", R.string.su_power_indicator_follow_font_weight, default = true)
        toggle("statusbar_power_hide_discharge_sign", R.string.su_power_indicator_hide_discharge_sign)
        toggle("statusbar_power_show_temperature", R.string.su_power_indicator_temperature,
            R.string.su_power_indicator_temperature_summary)
        whenVisible(checked("statusbar_power_show_temperature")) {
            choice("statusbar_power_temperature_unit", R.string.su_power_indicator_temperature_unit, listOf(
                0 to R.string.su_power_indicator_temperature_celsius,
                1 to R.string.su_power_indicator_temperature_fahrenheit,
            ))
        }
    }
}
