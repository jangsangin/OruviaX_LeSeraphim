package com.mi.oruviax.ui

import android.content.res.Resources
import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mi.oruviax.R
import com.mi.oruviax.scopes.AppSettingsStore
import com.mi.oruviax.scopes.AppSettingsState
import com.mi.oruviax.scopes.Option
import com.mi.oruviax.scopes.appSettingsStore
import com.mi.oruviax.scopes.unavailable
import com.mi.oruviax.scopes.internationalEntries
import com.mi.oruviax.scopes.labChildren
import com.mi.oruviax.seraphim.SeraphimRefreshRows
import com.mi.oruviax.seraphim.SeraphimRefreshUnlock
import com.mi.oruviax.seraphim.changeFixedRefresh
import com.mi.oruviax.ui.navigation.Page
import com.mi.oruviax.ui.systemui.SystemUiSearch

internal data class Setting(val key: Option, val title: Int, val summary: Int? = null)
internal class Section(val heading: Int?, vararg val items: Setting)
private fun group(vararg items: Setting) = listOf(Section(null, *items))

private val sections = mapOf(
    ONextBoxFeature.Browser to browserSections,
    ONextBoxFeature.Keyboard to keyboardSections,
    ONextBoxFeature.Wallet to walletSections,
    ONextBoxFeature.Settings to settingsCategories.flatMap { it.groups },
    ONextBoxFeature.SecurityPermission to listOf(
        Section(R.string.feature_permission_ui_group,
            Setting(Option.PermissionPages, R.string.feature_permission_export_pages_title, R.string.feature_permission_export_pages_summary),
            Setting(Option.PermissionToolbar, R.string.feature_permission_export_toolbar_fix_title, R.string.feature_permission_export_toolbar_fix_summary),
            Setting(Option.PermissionNative, R.string.feature_permission_native_dialogs_title, R.string.feature_permission_native_dialogs_summary)),
        Section(R.string.app_lock_group,
            Setting(Option.AppLockDelay, R.string.app_lock_delay_title, R.string.app_lock_delay_summary)),
        Section(R.string.feature_permission_start_group,
            Setting(Option.PermissionOld, R.string.feature_permission_old_dialog_title, R.string.feature_permission_old_dialog_summary),
            Setting(Option.PermissionAlways, R.string.feature_permission_always_allow_title, R.string.feature_permission_always_allow_summary),
            Setting(Option.PermissionClear, R.string.feature_permission_clear_allow_title, R.string.feature_permission_clear_allow_summary),
            Setting(Option.PermissionUnlockRestricted, R.string.feature_permission_unlock_restricted_title, R.string.feature_permission_unlock_restricted_summary),
            Setting(Option.PermissionNoMalicious, R.string.feature_permission_disable_malicious_title, R.string.feature_permission_disable_malicious_summary))),
    ONextBoxFeature.GameAssistant to listOf(
        Section(null,
            Setting(Option.GamePromotions, R.string.game_assistant_promotions_title, R.string.game_assistant_promotions_summary),
            Setting(Option.GameStartup, R.string.game_assistant_realme_startup_title, R.string.game_assistant_realme_startup_summary),
            Setting(Option.GameSidebar, R.string.game_assistant_unlimited_title, R.string.game_assistant_unlimited_summary),
            Setting(Option.GameMusic, R.string.game_assistant_music_title, R.string.game_assistant_music_summary),
            Setting(Option.GameTemperature, R.string.game_assistant_temperature_title, R.string.game_assistant_temperature_summary),
            Setting(Option.GameToolbarTemperature, R.string.game_assistant_toolbar_temperature_title, R.string.game_assistant_toolbar_temperature_summary),
            Setting(Option.GameBlockRoot, R.string.game_assistant_root_title, R.string.game_assistant_root_summary),
            Setting(Option.GameDeveloper, R.string.game_assistant_developer_title, R.string.game_assistant_developer_summary),
            Setting(Option.GameSkins, R.string.game_assistant_skins_title),
            Setting(Option.GameSkin, R.string.game_assistant_skin_title))),
    ONextBoxFeature.Gallery to listOf(
        Section(R.string.gallery_tools_group,
            Setting(Option.GalleryRetouch, R.string.gallery_ai_retouch_title, R.string.gallery_ai_retouch_summary),
            Setting(Option.GalleryCountdown, R.string.gallery_skip_delete_countdown, R.string.gallery_skip_delete_countdown_summary)),
        Section(R.string.media_unlock_group_ai,
            Setting(Option.GalleryAiEliminate, R.string.gallery_unlock_ai_eliminate),
            Setting(Option.GalleryAiEliminateLocal, R.string.gallery_unlock_ai_eliminate_local),
            Setting(Option.GalleryAiMatting, R.string.gallery_unlock_ai_matting),
            Setting(Option.GalleryAiDeblur, R.string.gallery_unlock_ai_deblur),
            Setting(Option.GalleryAiDereflection, R.string.gallery_unlock_ai_dereflection),
            Setting(Option.GalleryAiLighting, R.string.gallery_unlock_ai_lighting),
            Setting(Option.GalleryAiLightingLocal, R.string.gallery_unlock_ai_lighting_local),
            Setting(Option.GalleryAiBestTake, R.string.gallery_unlock_ai_best_take),
            Setting(Option.GalleryAiComposition, R.string.gallery_unlock_ai_composition),
            Setting(Option.GalleryAiQuality, R.string.gallery_unlock_ai_quality),
            Setting(Option.GalleryAiIdPhoto, R.string.gallery_unlock_ai_id_photo),
            Setting(Option.GalleryPortraitBlur, R.string.gallery_unlock_portrait_blur),
            Setting(Option.GalleryAiRealmeEliminate, R.string.gallery_unlock_ai_realme_eliminate),
            Setting(Option.GalleryAiRealmeDeblur, R.string.gallery_unlock_ai_realme_deblur)),
        Section(R.string.media_unlock_group_editing,
            Setting(Option.GalleryCreationTab, R.string.gallery_unlock_creation_tab),
            Setting(Option.GalleryGradientBlur, R.string.gallery_unlock_gradient_blur),
            Setting(Option.GalleryGradientStroke, R.string.gallery_unlock_gradient_stroke),
            Setting(Option.GalleryBeverageSticker, R.string.gallery_unlock_beverage_sticker),
            Setting(Option.GalleryBlur, R.string.gallery_unlock_blur),
            Setting(Option.GalleryCaption, R.string.gallery_unlock_caption),
            Setting(Option.GalleryCollageLive, R.string.gallery_unlock_collage_live),
            Setting(Option.GalleryCollageLiveSticker, R.string.gallery_unlock_collage_live_sticker),
            Setting(Option.GalleryCollageMultilayer, R.string.gallery_unlock_collage_multilayer),
            Setting(Option.GalleryCollagePopout, R.string.gallery_unlock_collage_popout),
            Setting(Option.GalleryCollageDirection, R.string.gallery_unlock_collage_direction),
            Setting(Option.GalleryCollageVideo, R.string.gallery_unlock_collage_video),
            Setting(Option.GalleryLiveSticker, R.string.gallery_unlock_live_sticker),
            Setting(Option.GalleryPalette, R.string.gallery_unlock_palette),
            Setting(Option.GalleryProjectSave, R.string.gallery_unlock_project_save),
            Setting(Option.GallerySidePane, R.string.gallery_unlock_side_pane),
            Setting(Option.GalleryLightTheme, R.string.gallery_unlock_light_theme),
            Setting(Option.GalleryThumbLine, R.string.gallery_unlock_thumb_line),
            Setting(Option.GalleryMultiView, R.string.gallery_unlock_multi_view),
            Setting(Option.GalleryVideoWallpaper, R.string.gallery_unlock_video_wallpaper),
            Setting(Option.GalleryPlaybackSpeed, R.string.gallery_unlock_playback_speed),
            Setting(Option.GalleryGif, R.string.gallery_unlock_gif)),
        Section(R.string.media_unlock_group_live,
            Setting(Option.GalleryLiveCreation, R.string.gallery_unlock_live_creation),
            Setting(Option.GalleryLiveEdit, R.string.gallery_unlock_live_edit),
            Setting(Option.GalleryLiveSlow, R.string.gallery_unlock_live_slow),
            Setting(Option.GalleryLive4k, R.string.gallery_unlock_live_4k),
            Setting(Option.GalleryLiveCover, R.string.gallery_unlock_live_cover),
            Setting(Option.GalleryLiveDuration, R.string.gallery_unlock_live_duration),
            Setting(Option.GalleryVideoToLive, R.string.gallery_unlock_video_to_live),
            Setting(Option.GalleryRawEdit, R.string.gallery_unlock_raw_edit),
            Setting(Option.GalleryLiveHeif, R.string.gallery_unlock_live_heif))),
    ONextBoxFeature.Wallpapers to listOf(
        Section(R.string.wallpaper_motion_group,
            Setting(Option.Wallpaper3D, R.string.wallpaper_3d_force_title, R.string.wallpaper_3d_force_summary),
            Setting(Option.WallpaperMotion, R.string.wallpaper_motion_title),
            Setting(Option.WallpaperPercent, R.string.wallpaper_motion_amount)),
        Section(R.string.feature_wallpapers_clock_group,
            Setting(Option.WallpaperRed, R.string.feature_wallpapers_red_one_entry_title, R.string.feature_wallpapers_red_one_entry_summary))),
    ONextBoxFeature.MobileNetwork to listOf(
        Section(R.string.network_identity_group,
            Setting(Option.OperatorIdentity, R.string.network_identity_title, R.string.network_identity_summary)),
        Section(R.string.feature_group_mobile_network_privacy,
            Setting(Option.MobileNumber, R.string.feature_mobile_network_hide_phone_number_title, R.string.feature_mobile_network_hide_phone_number_summary)),
        Section(R.string.feature_group_mobile_network_carrier,
            Setting(Option.CarrierOptions, R.string.feature_mobile_network_force_carrier_options_title, R.string.feature_mobile_network_force_carrier_options_summary)),
        Section(R.string.feature_group_mobile_network_entries,
            Setting(Option.LinkBoost, R.string.feature_mobile_network_hide_ai_link_boost_title, R.string.feature_mobile_network_hide_ai_link_boost_summary),
            Setting(Option.RoamingService, R.string.feature_mobile_network_hide_roaming_service_title, R.string.feature_mobile_network_hide_roaming_service_summary),
            Setting(Option.DataSim, R.string.feature_mobile_network_hide_high_data_sim_card_title, R.string.feature_mobile_network_hide_high_data_sim_card_summary))),
    ONextBoxFeature.EngineerMode to listOf(
        Section(R.string.engineer_options_group,
            Setting(Option.EngineerHidden, R.string.engineer_show_hidden, R.string.engineer_show_hidden_summary)),
        Section(R.string.engineer_keys_group,
            Setting(Option.EngineerStatus, R.string.engineer_spoof_keys, R.string.engineer_spoof_keys_summary))),
    ONextBoxFeature.Pictorial to listOf(
        Section(R.string.pictorial_download_group,
            Setting(Option.PictorialWatermark, R.string.pictorial_remove_download_watermark_title, R.string.pictorial_remove_download_watermark_summary)),
        Section(R.string.pictorial_rotation_group,
            Setting(Option.PictorialSync, R.string.pictorial_sync_home_title, R.string.pictorial_sync_home_summary),
            Setting(Option.PictorialColor, R.string.pictorial_clock_color_title, R.string.pictorial_clock_color_summary),
            Setting(Option.PictorialOff, R.string.pictorial_screen_off_title, R.string.pictorial_screen_off_summary),
            Setting(Option.PictorialClock, R.string.pictorial_keep_clock_title, R.string.pictorial_keep_clock_summary))),
    ONextBoxFeature.AndroidSystem to listOfNotNull(
        Section(R.string.display_density_title,
            Setting(Option.Density, R.string.display_density_title),
            Setting(Option.DensityValue, R.string.display_density_value),
            Setting(Option.DensityKeep, R.string.display_density_keep)),
        Section(R.string.feature_group_google_services,
            Setting(Option.GmsRegion, R.string.feature_settings_gms_region_bypass_title, R.string.feature_settings_gms_region_bypass_summary)),
        Section(R.string.feature_group_system_root,
            Setting(Option.SystemBlockRoot, R.string.feature_system_root_detection_title, R.string.feature_system_root_detection_summary)),
        Section(R.string.feature_screen_capture_group,
            Setting(Option.ScreenCapture, R.string.feature_screen_capture_title, R.string.feature_screen_capture_summary)),
        if (Page.SideKey.available) Section(R.string.side_key_group,
            Setting(Option.SideKey, R.string.side_key_title, R.string.side_key_entry_summary)) else null),
    ONextBoxFeature.QuickAppServices to listOf(
        Section(R.string.feature_group_express_service,
            Setting(Option.Express, R.string.feature_express_no_mini_program_title, R.string.feature_express_no_mini_program_summary))),
    ONextBoxFeature.Translation to listOf(
        Section(R.string.translation_screen_group,
            Setting(Option.TranslationFloat, R.string.translation_allow_floating_title, R.string.translation_allow_floating_summary),
            Setting(Option.TranslationBlacklist, R.string.translation_bypass_app_blacklist_title, R.string.translation_bypass_app_blacklist_summary),
            Setting(Option.TranslationRestrictedPages, R.string.translation_allow_restricted_pages_title, R.string.translation_allow_restricted_pages_summary),
            Setting(Option.TranslationLandscape, R.string.translation_allow_landscape_title, R.string.translation_allow_landscape_summary),
            Setting(Option.TranslationBrowser, R.string.translation_unlock_browser_title, R.string.translation_unlock_browser_summary))),
    ONextBoxFeature.FileManager to listOf(
        Section(R.string.feature_file_manager_ui_group,
            Setting(Option.FileTip, R.string.feature_file_manager_hide_secure_access_tip_title, R.string.feature_file_manager_hide_secure_access_tip_summary)),
        Section(R.string.feature_file_manager_picker_group,
            Setting(Option.MtManager, R.string.file_manager_default_title, R.string.file_manager_default_summary),
            Setting(Option.FilePicker, R.string.feature_file_manager_native_picker_title, R.string.feature_file_manager_native_picker_summary))),
    ONextBoxFeature.Esim to listOf(
        Section(R.string.feature_group_esim_download,
            Setting(Option.EsimRegion, R.string.feature_esim_region_bypass_title, R.string.feature_esim_region_bypass_summary),
            Setting(Option.EsimCount, R.string.feature_esim_profile_limit_bypass_title, R.string.feature_esim_profile_limit_bypass_summary),
            Setting(Option.EsimConfirmation, R.string.feature_esim_confirmation_prompt_title, R.string.feature_esim_confirmation_prompt_summary))),
    ONextBoxFeature.MultiApp to listOf(
        Section(null,
            Setting(Option.CloneApps, R.string.multiapp_remove_restrictions, R.string.multiapp_remove_restrictions_summary),
            Setting(Option.CloneSlots, R.string.multiapp_extend_per_app_limit, R.string.multiapp_extend_per_app_limit_summary))),
    ONextBoxFeature.Battery to listOf(
        Section(R.string.battery_information_group,
            Setting(Option.Cycles, R.string.battery_show_cycle_count_title),
            Setting(Option.Health, R.string.battery_show_health_status_title),
            Setting(Option.Full, R.string.battery_show_full_charge_capacity_title),
            Setting(Option.Rated, R.string.battery_show_rated_capacity_title),
            Setting(Option.Typical, R.string.battery_show_typical_capacity_title),
            Setting(Option.CapacityPercent, R.string.battery_show_calculated_health_title)),
        Section(R.string.battery_optimization_group,
            Setting(Option.BatteryAgent, R.string.battery_ai_assistant, R.string.battery_ai_assistant_summary),
            Setting(Option.LowPower, R.string.block_low_power_auto_super),
            Setting(Option.RestrictPlugin, R.string.battery_remove_restrict_plugin_title, R.string.battery_remove_restrict_plugin_summary),
            Setting(Option.DefaultIdle, R.string.battery_restore_default_whitelist_title, R.string.battery_restore_default_whitelist_summary),
            Setting(Option.KeepIdle, R.string.battery_block_whitelist_restore_title, R.string.battery_block_whitelist_restore_summary))),
    ONextBoxFeature.SoftwareUpdate to listOf(
        Section(R.string.ota_checks_group,
            Setting(Option.HideRoot, R.string.ota_hide_root_title, R.string.ota_hide_root_summary),
            Setting(Option.HideBootloader, R.string.ota_hide_bootloader_title, R.string.ota_hide_bootloader_summary),
            Setting(Option.LocalUpdate, R.string.ota_local_install_title, R.string.ota_local_install_summary)),
        Section(R.string.ota_blocking_group,
            Setting(Option.StopVersions, R.string.ota_block_system_title, R.string.ota_block_system_summary),
            Setting(Option.StopFiles, R.string.ota_block_files_title, R.string.ota_block_files_summary)),
        Section(R.string.ota_automatic_group,
            Setting(Option.NoAutoDownload, R.string.ota_disable_download_title, R.string.ota_disable_download_summary),
            Setting(Option.NoOvernight, R.string.ota_disable_night_title, R.string.ota_disable_night_summary),
            Setting(Option.NoAutoPrompt, R.string.ota_hide_recommendations_title, R.string.ota_hide_recommendations_summary),
            Setting(Option.NoUpdatePrompt, R.string.ota_hide_update_popup_title, R.string.ota_hide_update_popup_summary)),
        Section(R.string.ota_information_group,
            Setting(Option.UpdateInfo, R.string.ota_package_details_title, R.string.ota_package_details_summary))),
    ONextBoxFeature.TrafficManagement to listOf(
        Section(R.string.traffic_network_group,
            Setting(Option.GoogleAccess, R.string.traffic_google_title, R.string.traffic_google_summary),
            Setting(Option.UpdateAccess, R.string.traffic_ota_title, R.string.traffic_ota_summary),
            Setting(Option.Preinstalled, R.string.traffic_preinstalled_title, R.string.traffic_preinstalled_summary)),
        Section(R.string.traffic_rules_group,
            Setting(Option.NoCloudRules, R.string.traffic_cloud_title, R.string.traffic_cloud_summary),
            Setting(Option.VisibleRules, R.string.traffic_hidden_title, R.string.traffic_hidden_summary)),
        Section(R.string.traffic_data_group,
            Setting(Option.Roaming, R.string.traffic_roaming_title, R.string.traffic_roaming_summary),
            Setting(Option.DataLimit, R.string.traffic_limit_title, R.string.traffic_limit_summary))),
    ONextBoxFeature.Weather to listOf(
        Section(R.string.weather_cleanup_group,
            Setting(Option.WeatherAds, R.string.weather_remove_ads, R.string.weather_remove_ads_summary),
            Setting(Option.WeatherBrowser, R.string.weather_block_browser, R.string.weather_block_browser_summary),
            Setting(Option.WeatherVideo, R.string.weather_hide_forecast, R.string.weather_hide_forecast_summary)),
        Section(R.string.weather_forecast_group,
            Setting(Option.WeatherDays, R.string.weather_fifteen_days, R.string.weather_fifteen_days_summary))),
    ONextBoxFeature.PhoneManager to group(
        Setting(Option.Countdown, R.string.phone_manager_skip_countdown_title, R.string.phone_manager_skip_countdown_summary),
        Setting(Option.PhoneCard, R.string.phone_manager_risk_cloud_title, R.string.phone_manager_risk_cloud_summary)),
    ONextBoxFeature.SecurePay to group(
        Setting(Option.PayCard, R.string.secure_pay_hide_risk_cloud_title, R.string.secure_pay_hide_risk_cloud_summary)),
    ONextBoxFeature.ThemeStore to group(
        Setting(Option.Vip, R.string.theme_store_vip_title, R.string.theme_store_vip_summary),
        Setting(Option.Ads, R.string.theme_store_ads_title, R.string.theme_store_ads_summary),
        Setting(Option.Night, R.string.theme_store_night_title, R.string.theme_store_night_summary)),
    ONextBoxFeature.OShare to group(
        Setting(Option.Visible, R.string.oshare_unlimited_title, R.string.oshare_unlimited_summary)),
    ONextBoxFeature.PhotoPicker to listOf(Section(R.string.photopicker_group,
        Setting(Option.Picker, R.string.photopicker_native, R.string.photopicker_native_summary))),
    ONextBoxFeature.Screenshot to listOf(Section(R.string.capture_group_screenshot_options,
        Setting(Option.HideWindows, R.string.hide_screenshot_floating_title, R.string.hide_screenshot_floating_summary),
        Setting(Option.DozeShot, R.string.keyguard_aod_screenshot_title, R.string.keyguard_aod_screenshot_summary))),
    ONextBoxFeature.ScreenRecording to group(
        Setting(Option.Recording, R.string.keyguard_screen_off_recording_title, R.string.keyguard_screen_off_recording_summary)),
    ONextBoxFeature.SmartSidebar to group(
        Setting(Option.AddApps, R.string.sidebar_allow_apps_title, R.string.sidebar_allow_apps_summary),
        Setting(Option.ShowBar, R.string.sidebar_allow_in_apps_title, R.string.sidebar_allow_in_apps_summary)),
    ONextBoxFeature.Aod to listOf(
        Section(R.string.feature_group_aod_brightness,
            Setting(Option.Brightness, R.string.feature_aod_enhance_toggle_title),
            Setting(Option.Dark, R.string.feature_aod_dark_brightness_label),
            Setting(Option.Bright, R.string.feature_aod_bright_brightness_label),
            Setting(Option.Gain, R.string.feature_aod_multiplier_label)),
        Section(R.string.feature_group_aod_features,
            Setting(Option.AllDay, R.string.feature_aod_all_day_unlock_title),
            Setting(Option.IgnoreTap, R.string.feature_aod_single_click_block_title))),
    ONextBoxFeature.Athena to listOf(
        Section(R.string.feature_group_athena,
            Setting(Option.AthenaSwipeUp, R.string.feature_athena_c17_swipe_up_protection_title, R.string.feature_athena_c17_swipe_up_protection_summary))),
    ONextBoxFeature.AppInstaller to listOf(
        Section(null,
            Setting(Option.AppDetailSkipScan, R.string.installer_skip_detection_title, R.string.installer_skip_detection_summary),
            Setting(Option.AppDetailRemoveAds, R.string.installer_remove_ads_title, R.string.installer_remove_ads_summary),
            Setting(Option.AppDetailHideCollectionNotice, R.string.installer_hide_collection_notice_title, R.string.installer_hide_collection_notice_summary),
            Setting(Option.AppDetailBlockNetwork, R.string.installer_block_network_title, R.string.installer_block_network_summary),
            Setting(Option.StdspAllowInstall, R.string.stdsp_allow_install_title, R.string.stdsp_allow_install_summary))),
    ONextBoxFeature.PackageInstaller to listOf(
        Section(null,
            Setting(Option.InstallerNativeUi, R.string.installer_native_ui_title, R.string.installer_native_ui_summary)),
        Section(R.string.installer_title,
            Setting(Option.InstallerRedirect, R.string.installer_enable, R.string.installer_enable_summary)),
        Section(R.string.corepatch_title, *corePatchSectionItems.toTypedArray())),
    ONextBoxFeature.AppMarket to listOf(
        Section(R.string.feature_group_app_market_region,
            Setting(Option.AppMarketRegion, R.string.feature_app_market_region_bypass_title, R.string.feature_app_market_region_bypass_summary)),
        Section(R.string.market_ads_group,
            Setting(Option.AppMarketSplash, R.string.market_remove_splash_title, R.string.market_remove_splash_summary)),
        Section(R.string.feature_group_app_market_recommendations,
            Setting(Option.AppMarketUpdate, R.string.market_remove_update_title, R.string.market_remove_update_summary),
            Setting(Option.AppMarketDownload, R.string.market_remove_download_title, R.string.market_remove_download_summary),
            Setting(Option.AppMarketMine, R.string.market_remove_mine_title, R.string.market_remove_mine_summary)),
        Section(R.string.market_search_detail_group,
            Setting(Option.AppMarketSearchHome, R.string.market_remove_search_home_title, R.string.market_remove_search_home_summary),
            Setting(Option.AppMarketSearchResult, R.string.market_remove_search_result_title, R.string.market_remove_search_result_summary),
            Setting(Option.AppMarketDetail, R.string.market_remove_detail_title, R.string.market_remove_detail_summary))),
    ONextBoxFeature.Assistant to group(
        Setting(Option.AssistantNativePower, R.string.assistant_power_title, R.string.assistant_power_summary),
        Setting(Option.AssistantPowerChord, R.string.feature_assistant_international_power_chord_title, R.string.feature_assistant_international_power_chord_summary),
        Setting(Option.AssistantNativeCircle, R.string.assistant_circle_title, R.string.assistant_circle_summary),
        Setting(Option.AssistantOkGoogle, R.string.feature_assistant_ok_google_compatibility_title, R.string.feature_assistant_ok_google_compatibility_summary)),
)

/** The same rows for the Settings add-on, which draws them with other parts. */
internal class OptionRow(val key: Option, val title: Int, val summary: Int?, val parent: Option?)
internal class OptionSection(val heading: Int?, val rows: List<OptionRow>)
internal fun ONextBoxFeature.optionSections() = optionSections(sections[this].orEmpty())
internal fun SettingsCategory.optionSections() = optionSections(groups)
private fun optionSections(groups: List<Section>): List<OptionSection> = groups.map { section ->
    OptionSection(section.heading, section.items.map { OptionRow(it.key, it.title, it.summary, it.parent) })
}

internal fun ONextBoxFeature.hasSettings() = this in sections

internal fun featureOptionTitles(): Map<Int, List<Pair<Option, Int>>> = sections.entries.associate { (feature, groups) ->
    feature.title to groups.flatMap { section -> section.items.map { it.key to it.title } }
}

internal fun scopedSearchTargets() = sections.flatMap { (feature, groups) ->
    val root = Page.entries.first { it.preview == feature }
    groups.flatMap { group ->
        val page = when {
            feature == ONextBoxFeature.Settings -> settingsCategories.first { group in it.groups }.page
            group.heading == R.string.installer_title -> Page.Installer
            group.heading == R.string.corepatch_title -> Page.CorePatch
            else -> root
        }
        group.items.map { item ->
            val parent = item.parent?.let { owner -> group.items.first { it.key == owner }.title }
            SmartTarget(feature, item.title, page, group.heading ?: settingsCategories.firstOrNull { it.page == page }?.title, item.summary,
                scopedSearchTerms.getValue(item.key), parent)
        }
    }
} + listOf(
    SmartTarget(
        ONextBoxFeature.Wallet, R.string.wallet_art, Page.PreviewWallet,
        summary = R.string.wallet_cards_hint, aliases = "卡面|钱包背景|自定义卡片|更换卡面|卡片皮肤|刷卡背景|wallet artwork|custom card cover|card image|wallet wallpaper",
        optionLabels = listOf(R.string.wallet_open_cards, R.string.wallet_select_card, R.string.wallet_choose, R.string.wallet_previous_art,
            R.string.ota_art_crop, R.string.ota_art_restore),
    ),
    SmartTarget(
        ONextBoxFeature.Esim, R.string.feature_group_esim_diagnostics, Page.EsimDiagnostics,
        summary = R.string.feature_esim_diagnostics_entry_summary,
        aliases = "eSIM诊断|eSIM状态|eSIM配置详情|eUICC信息|EID|esim diagnostics|esim status|euicc details",
    ),
    SmartTarget(
        ONextBoxFeature.PackageInstaller, R.string.installer_title, Page.Installer,
        summary = R.string.installer_redirect_entry_summary,
        aliases = "替换安装器|默认安装器|安装器重定向|replace installer|default installer|installer redirect",
    ),
    SmartTarget(
        ONextBoxFeature.PackageInstaller, R.string.corepatch_title, Page.CorePatch,
        summary = R.string.corepatch_entry_summary,
        aliases = "核心破解|降级安装|签名验证|corepatch|core patch|signature verification|downgrade",
    ),
    SmartTarget(
        ONextBoxFeature.Assistant, R.string.feature_assistant_default_settings_title, Page.PreviewAssistant,
        summary = R.string.feature_assistant_default_settings_summary,
        aliases = "默认数字助理|默认语音助手|default assistant|digital assistant settings",
    ),
) + SystemUiSearch.primary

internal fun ONextBoxFeature.scopedMatch(resources: Resources, query: String): Int? {
    fun matches(id: Int) = resources.getString(id).contains(query, ignoreCase = true)
    if ((this == ONextBoxFeature.Esim || this == ONextBoxFeature.Settings) && matches(title)) return null
    if (this == ONextBoxFeature.Wallet && listOf(R.string.wallet_art, R.string.wallet_open_cards,
            R.string.wallet_choose, R.string.wallet_select_card, R.string.wallet_previous_art).any(::matches))
        return R.string.wallet_art
    if (this == ONextBoxFeature.Settings) {
        settingsCategories.firstOrNull { matches(it.title) }?.let { return it.groups.first().items.first().title }
    }
    return sections[this]?.firstNotNullOfOrNull { group ->
        group.items.firstOrNull { matches(it.title) }?.title ?: group.heading?.takeIf(::matches)
    } ?: R.string.feature_group_esim_diagnostics.takeIf { this == ONextBoxFeature.Esim && matches(it) }
}

private val Setting.parent get() = when (key) {
    Option.Dark, Option.Bright, Option.Gain -> Option.Brightness
    Option.AccountPercent -> Option.ResizeAccount
    Option.LockTitle -> Option.CollapseTitle
    in internationalEntries -> Option.International
    in labChildren -> Option.Laboratory
    Option.PermissionToolbar -> Option.PermissionPages
    Option.PermissionClear -> Option.PermissionAlways
    Option.GameSkin -> Option.GameSkins
    Option.WallpaperPercent -> Option.WallpaperMotion
    Option.DensityKeep, Option.DensityValue -> Option.Density
    Option.AssistantPowerChord -> Option.AssistantNativePower
    Option.CorePatchSharedUser, Option.CorePatchPrevSig -> Option.CorePatchDigest
    else -> null
}

@Composable
internal fun ScopedAppPage(kit: UiKit, feature: ONextBoxFeature, back: () -> Unit, destination: Page? = null, open: (Page) -> Unit) {
    val context = LocalContext.current
    val store = context.appSettingsStore
    val state by store.state.collectAsStateWithLifecycle()
    val baseline = remember(store) { store.state.value.failures }
    LaunchedEffect(store) { if (!state.loaded) store.refresh() }
    LaunchedEffect(state.failures) {
        if (state.failures > baseline) Toast.makeText(context, R.string.launcher_sync_failed, Toast.LENGTH_SHORT).show()
    }
    ScopedAppContent(kit, feature, back, destination, open, state, store, change = { option, value ->
        val parent = keyboardSliderOwners[option]
        if (option == Option.FixedRefresh) context.applicationContext.changeFixedRefresh(value == 1)
        else if (parent == null || store.state.value.options.on(parent)) store.change(option, value)
    }) { WalletArtworkSection(kit, state, store) }
}

@Composable
internal fun ScopedAppContent(
    kit: UiKit, feature: ONextBoxFeature, back: () -> Unit, destination: Page?, open: (Page) -> Unit,
    state: AppSettingsState, store: AppSettingsStore, change: (Option, Int) -> Unit, walletArtwork: Slot,
) {
    val context = LocalContext.current
    val category = destination?.let { page -> settingsCategories.first { it.page == page } }
    val page = category?.groups ?: sections.getValue(feature)
    val target = RestartTarget.entries.firstOrNull { it.feature == feature }

    @Composable
    fun control(row: Setting) {
        val key = row.key
        if (key == Option.ShowMonitor) {
            MonitorEntry(kit)
            return
        }
        // This fork's own unlock works in its place, see SeraphimRefreshUnlock.
        if (key == Option.UnlockRefresh) {
            SeraphimRefreshUnlock(kit)
            return
        }
        val editable = state.editable(key)
        val old = key == Option.PermissionAlways && state.options.on(Option.PermissionOld)
        val message = when {
            state.loaded && !editable -> state.unavailable(context, key)
            old -> stringResource(R.string.feature_permission_always_allow_old_summary)
            else -> row.summary?.let { stringResource(it) }
        }
        when (key) {
            Option.Dark, Option.Bright, Option.Gain -> LauncherSlider(
                kit, row.title, state.options[key], key.range, key.default, enabled = editable, suffix = "",
                defaultPreview = when (key) { Option.Dark -> 80; Option.Bright -> 160; else -> 10 },
                format = { if (key == Option.Gain) "${it / 10}.${it % 10}×" else it.toString() },
            ) { change(key, it) }
            Option.SleepCapsule, Option.HeartRate -> RealmeAppEntry(kit, row, state, store, message)
            Option.WallpaperPercent, Option.AccountPercent -> LauncherSlider(
                kit, row.title, state.options[key] / 5, key.range.first / 5..key.range.last / 5, 20, enabled = editable,
                suffix = "%", format = { "${it * 5}%" },
            ) { change(key, it * 5) }
            Option.GameSkin -> kit.FeatureDropdown(row.title, gameSkinLabels.map { stringResource(it) },
                state.options[key], editable, message) { change(key, it) }
            Option.PermissionClear -> LaunchRecordClear(kit, editable, message)
            Option.EsimRegion -> EsimRegionRow(kit, state, store, message)
            Option.SideKey -> SearchAnchor(row.title) {
                kit.Item(
                    title = stringResource(row.title),
                    summary = row.summary?.let { stringResource(it) },
                    onClick = { open(Page.SideKey) },
                    trailing = { kit.Chevron() },
                )
            }
            else -> kit.FeatureSwitch(row.title, state.options.on(key) && !old, message, editable && !old) {
                change(key, if (it) 1 else 0)
            }
        }
    }

    @Composable
    fun section(section: Section) {
        if (section.items.first().key == Option.OperatorIdentity) {
            OperatorSettings(kit, state, store::changeOperator)
            return
        }
        if (section.items.first().key == Option.OtaArtwork) {
            ArtworkSection(kit, state, store) { control(section.items.last()) }
            return
        }
        if (section.items.first().key == Option.Density) {
            DensityControls(kit, state.editable(Option.Density), if (state.loaded) state.unavailable(context, Option.Density) else null)
            return
        }
        val title = section.heading?.let { stringResource(it) }
        val rows = section.items.filter { it.parent == null }.map<Setting, Slot> { item ->
            {
                val children = section.items.filter { it.parent == item.key }
                val slider = keyboardSliders[item.key]
                if (slider != null) {
                    val expanded = state.options.on(item.key)
                    kit.ExpandableRow(expanded, header = { control(item) }, body = {
                        LauncherSlider(kit, item.title, state.options[slider], slider.range, slider.default,
                            enabled = expanded && state.editable(slider),
                            suffix = if (slider == Option.KeyboardBlurRadiusValue) " px" else "%",
                            formattedTitle = "", searchAnchor = 0) { value ->
                            change(slider, value)
                        }
                    })
                } else if (item.key == Option.EngineerStatus) {
                    kit.ExpandableRow(state.options.on(item.key), header = { control(item) },
                        body = { EngineerKeyRows(kit, state, store) })
                } else if (children.isEmpty()) control(item)
                else {
                    val expanded = state.options.on(item.key) &&
                        (item.key != Option.PermissionAlways || !state.options.on(Option.PermissionOld))
                    kit.ExpandableRow(expanded, header = { control(item) }, body = {
                        kit.JoinedRows(children.map<Setting, Slot> { row -> { control(row) } })
                    })
                }
            }
        }
        kit.Group(title, rows)
    }

    kit.Frame(stringResource(category?.title ?: feature.title), back, action = {
        if (target != null) ScopeRestartAction(kit, target, target.available(state))
    }, bottom = {}) { padding ->
        kit.PageColumn(padding) {
            Column(Modifier.testTag("featurePreview-${feature.name}")) {
                if (feature == ONextBoxFeature.Wallet) walletArtwork()
                if (feature == ONextBoxFeature.Settings && category == null) {
                    kit.Group(null, settingsCategories.map<SettingsCategory, Slot> { entry -> {
                        kit.Item(stringResource(entry.title), Modifier.testTag("settings-${entry.page.name}"),
                            summary = stringResource(entry.summary), onClick = { open(entry.page) },
                            trailing = { kit.Chevron() })
                    } })
                    SeraphimRefreshRows(kit)
                } else if (feature == ONextBoxFeature.Esim) {
                    EsimContent(kit, open) { page.forEach { section(it) } }
                } else if (feature == ONextBoxFeature.PackageInstaller) {
                    PackageInstallerContent(kit, page.first().items.first(), open) { control(it) }
                } else if (feature == ONextBoxFeature.Assistant) {
                    AssistantContent(kit, state, store, page.first().items.toList()) { control(it) }
                } else page.forEach { section(it) }
            }
        }
    }
}

internal val gameSkinLabels = listOf(
    R.string.game_assistant_skin_default, R.string.game_assistant_skin_cyber,
    R.string.game_assistant_skin_snipe, R.string.game_assistant_skin_hutao,
    R.string.game_assistant_skin_xiangling, R.string.game_assistant_skin_keqing,
    R.string.game_assistant_skin_ayaka, R.string.game_assistant_skin_naruto,
)

internal val keyLabels = listOf(
    Option.StatusRpmbKey to "Rpmb key",
    Option.StatusSOTERKey to "SOTER key",
    Option.StatusIFAAKey to "IFAA key",
    Option.StatusCryptoKey to "Crypto key",
    Option.StatusWidevineL1Key to "WidevineL1 key",
    Option.StatusHdcpKey to "HDCP key",
    Option.StatusGoogleKey to "Attestation key",
    Option.StatusFidoKey to "FIDO key",
    Option.StatusPKICert to "PKI cert",
    Option.StatusPKIGroupCert to "PKI Group cert",
    Option.StatusFido2Key to "FIDO2 key",
    Option.StatusRkpDefaultKey to "RKP default",
    Option.StatusRkpWidevineKey to "RKP widevine",
    Option.StatusStrongBoxKey to "StrongBox key",
    Option.StatusDPHDCPKey to "DP HDCP V2 key",
    Option.StatusRkpAvfKey to "RKP AVF",
)

@Composable
private fun EngineerKeyRows(kit: UiKit, state: AppSettingsState, store: AppSettingsStore) {
    val choices = listOf(R.string.engineer_key_original, R.string.engineer_key_failure,
        R.string.engineer_key_success, R.string.engineer_key_unsupported).map { stringResource(it) }
    kit.JoinedRows(keyLabels.map<Pair<Option, String>, Slot> { (key, label) -> {
        kit.Dropdown(label, choices, state.options[key], enabled = state.editable(key)) { store.change(key, it) }
    } })
}
