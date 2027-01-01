package com.mi.oruviax.systemui

import com.mi.oruviax.systemui.compat.HookConfigSnapshot

/** Existing preference keys are part of the user's configuration format. */
internal object LspConfig {
    enum class KeyguardFeature(val key: String) {
        GestureHandle("keyguard_gesture_handle"),
        FaceAuthCapsule("keyguard_face_auth_capsule"),
        FaceTapUnlock("keyguard_face_tap_unlock"),
        FaceTapAnimation("keyguard_face_tap_animation"),
        BlockPasswordHighlight("keyguard_block_password_highlight"),
        SwipePinInput("keyguard_swipe_pin_input"),
        ShufflePinKeys("keyguard_shuffle_pin_keys"),
        HidePasswordEmergency("keyguard_hide_password_emergency"),
        AodScreenshot("keyguard_aod_screenshot"),
        ScreenOffRecording("keyguard_screen_off_recording"),
    }
    enum class SmallWindowFeature(val key: String) {
        WhiteBar("small_window_white_bar"),
        SafeEdgeInset("small_window_safe_edge_inset"),
        HideRecents("small_window_hide_recents"),
        KeepRunning("small_window_keep_running"),
        MuteStashed("small_window_mute_stashed"),
        LandscapeRatio("small_window_landscape_ratio"),
        LargerSize("small_window_larger_size"),
        CompactCaption("small_window_compact_caption"),
        UnlimitedCount("small_window_unlimited_count"),
        UnlimitedFrameRate("small_window_unlimited_frame_rate"),
    }
    enum class StatusBarInteractionFeature(val key: String) {
        DoubleTapToTop("systemui_double_tap_scroll_to_top"),
        RemoveToTopWhitelist("systemui_scroll_to_top_whitelist_bypass"),
    }
    enum class NetworkSpeedFeature(val key: String) {
        CustomRefreshInterval("systemui_network_speed_refresh_second"),
        HidePerSecond("systemui_network_speed_hide_per_second"),
        HideUnits("systemui_network_speed_hide_units"),
        SingleLine("systemui_network_speed_single_line"),
        FollowSystemFontWeight("systemui_network_speed_follow_font_weight"),
        CustomFontSize("systemui_network_speed_custom_font_size"),
        HideLowSpeed("systemui_network_speed_hide_low_speed"),
    }
    enum class NotificationRemovalFeature(val key: String) {
        Overlay("notify_remove_overlay"),
        Vpn("notify_remove_vpn"),
        DeveloperMode("notify_remove_developer"),
        ExtremeRefreshRate("notify_remove_extreme_refresh_rate"),
        ChargingCompleted("notify_remove_charging"),
        Flashlight("notify_remove_flashlight"),
        HighBatteryConsumption("notify_remove_consumption"),
        HighPerformance("notify_remove_performance"),
        DoNotDisturb("notify_remove_dnd"),
        HotspotPowerConsumption("notify_remove_hotspot"),
        MuteNotifications("notify_remove_mute"),
        GtMode("notify_remove_gt"),
    }
    const val KEY_AOSP_BACK_PANEL = "systemui_aosp_back_panel"
    const val KEY_FLUID_CLOUD_BATTERY = "systemui_fluid_cloud_battery"
    const val KEY_FLUID_CLOUD_MATERIAL = "systemui_fluid_cloud_unified_material"
    const val KEY_HIDE_DISCONNECTED_BLUETOOTH = "systemui_hide_disconnected_bluetooth"
    const val KEY_IMMERSIVE_NAVIGATION = "immersive_navigation"
    const val KEY_NATIVE_NOTIFY_ICON = "native_notify_icon_enabled"
    const val KEY_NAVIGATION_HANDLE_AUTO_HIDE = "navigation_handle_auto_hide"
    const val KEY_NAVIGATION_HANDLE_CUSTOM_LENGTH = "navigation_handle_custom_length"
    const val KEY_NAVIGATION_HANDLE_LENGTH_DP = "navigation_handle_length_dp"
    const val KEY_NAVIGATION_HANDLE_OPACITY = "navigation_handle_opacity"
    const val KEY_PERMANENT_CLOCK_SECONDS = "systemui_permanent_clock_seconds"
    const val KEY_ROUND_NOTIFICATION_CLEAR_BUTTON = "systemui_round_notification_clear_button"
    const val KEY_SYSTEMUI_FORCE_NATIVE_CLIPBOARD_OVERLAY = "systemui_force_native_clipboard_overlay"
    const val KEY_SYSTEMUI_FORCE_TONAL_SPOT = "systemui_force_tonal_spot"
    const val KEY_SYSTEMUI_HIDE_MOBILE_ROAMING_INDICATOR = "systemui_hide_mobile_roaming_indicator"
    const val KEY_SYSTEMUI_HIDE_NETWORK_ACTIVITY_INDICATOR = "systemui_hide_network_activity_indicator"
    const val KEY_SYSTEMUI_HIDE_QS_EDIT = "systemui_hide_qs_edit"
    const val KEY_SYSTEMUI_HIDE_QS_MORE = "systemui_hide_qs_more"
    const val KEY_SYSTEMUI_HIDE_QS_SETTINGS = "systemui_hide_qs_settings"
    const val KEY_SYSTEMUI_HIDE_QS_TOP_CARRIER = "systemui_hide_qs_top_carrier"
    const val KEY_SYSTEMUI_INTERNATIONAL_NETWORK_DISPLAY = "systemui_international_network_display"
    const val KEY_SYSTEMUI_INTERNATIONAL_NOTIFICATION_STYLE = "systemui_international_notification_style"
    const val KEY_SYSTEMUI_MONET_COLOR_SPEC_MODE = "systemui_monet_color_spec_mode"
    const val KEY_SYSTEMUI_NATIVE_POWER_MENU = "systemui_native_power_menu"
    const val SYSTEMUI_MONET_COLOR_SPEC_OFF = 0
    const val SYSTEMUI_MONET_COLOR_SPEC_2025 = 1
    const val SYSTEMUI_MONET_COLOR_SPEC_2021 = 2

    fun getNavigationHandleLengthDpXposed() = ImmersiveNavigationRules.normalizeLengthPreference(
        HookConfigSnapshot.int(KEY_NAVIGATION_HANDLE_LENGTH_DP, -1) ?: -1)
    fun getNavigationHandleOpacityXposed() = ImmersiveNavigationRules.normalizeOpacity(
        HookConfigSnapshot.int(KEY_NAVIGATION_HANDLE_OPACITY, -1) ?: -1)
    fun getSystemUiMonetColorSpecModeXposed() = HookConfigSnapshot.int(KEY_SYSTEMUI_MONET_COLOR_SPEC_MODE, 0)
        ?.takeIf { it in 0..2 } ?: SYSTEMUI_MONET_COLOR_SPEC_OFF
    fun isAospBackPanelEnabledXposed() = when (HookConfigSnapshot.int(BackGestureSettings.STYLE, -1)) {
        0 -> true
        1, 2 -> false
        else -> HookConfigSnapshot.boolean(KEY_AOSP_BACK_PANEL, false) == true
    }
    fun isFluidCloudBatteryEnabledXposed() = HookConfigSnapshot.boolean(KEY_FLUID_CLOUD_BATTERY, false) == true
    fun isFluidCloudMaterialEnabledXposed() = HookConfigSnapshot.boolean(KEY_FLUID_CLOUD_MATERIAL, false) == true
    fun isHideDisconnectedBluetoothEnabledXposed() = HookConfigSnapshot.boolean(KEY_HIDE_DISCONNECTED_BLUETOOTH, false) == true
    fun isImmersiveNavigationEnabledXposed() = HookConfigSnapshot.boolean(KEY_IMMERSIVE_NAVIGATION, false) == true
    fun isKeyguardFeatureEnabledXposed(feature: KeyguardFeature) = HookConfigSnapshot.boolean(feature.key, false) == true
    fun isNativeNotifyIconEnabledXposed() = HookConfigSnapshot.boolean(KEY_NATIVE_NOTIFY_ICON, false) == true
    fun isNavigationHandleAutoHideEnabledXposed() = HookConfigSnapshot.boolean(KEY_NAVIGATION_HANDLE_AUTO_HIDE, false) == true
    fun isNavigationHandleCustomLengthEnabledXposed() = HookConfigSnapshot.boolean(KEY_NAVIGATION_HANDLE_CUSTOM_LENGTH, false) == true
    fun isNetworkSpeedFeatureEnabledXposed(feature: NetworkSpeedFeature) = HookConfigSnapshot.boolean(feature.key, false) == true
    fun isNotificationRemovalEnabledXposed(feature: NotificationRemovalFeature) = HookConfigSnapshot.boolean(feature.key, false) == true
    fun isPermanentClockSecondsEnabledXposed() = HookConfigSnapshot.boolean(KEY_PERMANENT_CLOCK_SECONDS, false) == true
    fun isRoundNotificationClearButtonEnabledXposed() = HookConfigSnapshot.boolean(KEY_ROUND_NOTIFICATION_CLEAR_BUTTON, false) == true
    fun isSmallWindowFeatureEnabledXposed(feature: SmallWindowFeature) = HookConfigSnapshot.boolean(feature.key, false) == true
    fun isStatusBarInteractionFeatureEnabledXposed(feature: StatusBarInteractionFeature) = HookConfigSnapshot.boolean(feature.key, false) == true
    fun isSystemUiForceNativeClipboardOverlayEnabledXposed() = HookConfigSnapshot.boolean(KEY_SYSTEMUI_FORCE_NATIVE_CLIPBOARD_OVERLAY, false) == true
    fun isSystemUiForceTonalSpotEnabledXposed() = HookConfigSnapshot.boolean(KEY_SYSTEMUI_FORCE_TONAL_SPOT, false) == true
    fun isSystemUiHideMobileRoamingIndicatorEnabledXposed() = HookConfigSnapshot.boolean(KEY_SYSTEMUI_HIDE_MOBILE_ROAMING_INDICATOR, false) == true
    fun isSystemUiHideNetworkActivityIndicatorEnabledXposed() = HookConfigSnapshot.boolean(KEY_SYSTEMUI_HIDE_NETWORK_ACTIVITY_INDICATOR, false) == true
    fun isSystemUiHideQsEditEnabledXposed() = HookConfigSnapshot.boolean(KEY_SYSTEMUI_HIDE_QS_EDIT, false) == true
    fun isSystemUiHideQsMoreEnabledXposed() = HookConfigSnapshot.boolean(KEY_SYSTEMUI_HIDE_QS_MORE, false) == true
    fun isSystemUiHideQsSettingsEnabledXposed() = HookConfigSnapshot.boolean(KEY_SYSTEMUI_HIDE_QS_SETTINGS, false) == true
    fun isSystemUiHideQsTopCarrierEnabledXposed() = HookConfigSnapshot.boolean(KEY_SYSTEMUI_HIDE_QS_TOP_CARRIER, false) == true
    fun isSystemUiInternationalNetworkDisplayEnabledXposed() = HookConfigSnapshot.boolean(KEY_SYSTEMUI_INTERNATIONAL_NETWORK_DISPLAY, false) == true
    fun isSystemUiInternationalNotificationStyleEnabledXposed() = HookConfigSnapshot.boolean(KEY_SYSTEMUI_INTERNATIONAL_NOTIFICATION_STYLE, false) == true
    fun isSystemUiNativePowerMenuEnabledXposed() = HookConfigSnapshot.boolean(KEY_SYSTEMUI_NATIVE_POWER_MENU, false) == true
}
