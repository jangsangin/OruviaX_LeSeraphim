package com.mi.oruviax.scopes

internal const val APP_GROUP = "oruvia_features"
internal const val LEGACY_SETTINGS_ENTRY = "settings_home_onextbox_entry"

internal object Hosts {
    const val Permission = "com.oplus.securitypermission"
    const val SafeCenter = "com.oplus.safecenter"
    const val Controller = "com.android.permissioncontroller"
    const val ControllerAlt = "com.google.android.permissioncontroller"
    const val Game = "com.oplus.games"
    const val Wallpapers = "com.oplus.wallpapers"
    const val ColorEngine = "com.heytap.colorfulengine"
    const val Engineer = "com.oplus.engineermode"
    const val Pictorial = "com.heytap.pictorial"
    const val QuickApp = "com.nearme.instant.platform"
    const val AssistantScreen = "com.coloros.assistantscreen"
    const val Translation = "com.coloros.translate"
    const val FileManager = "com.coloros.filemanager"
    const val Gallery = "com.coloros.gallery3d"
    const val Esim = "com.oplus.euicc"
    const val EsimAlt = "com.google.android.euicc"
    const val Settings = "com.android.settings"
    const val Telephony = "com.android.phone"
    const val Clones = "com.oplus.multiapp"
    const val Battery = "com.oplus.battery"
    const val BatteryUi = "com.oplus.battery:ui"
    const val SharedPower = "com.oplus.athena"
    const val AppDetail = "com.oplus.appdetail"
    const val Stdsp = "com.oplus.stdsp"
    const val PackageInstaller = "com.android.packageinstaller"
    const val PackageInstallerAlt = "com.google.android.packageinstaller"
    const val AppMarket = "com.heytap.market"
    const val GoogleApp = "com.google.android.googlequicksearchbox"
    const val Updater = "com.oplus.ota"
    const val Traffic = "com.oplus.trafficmonitor"
    const val Weather = "com.coloros.weather2"
    const val SystemFiles = "com.oplus.sau"
    const val Phone = "com.coloros.phonemanager"
    const val Payment = "com.coloros.securepay"
    const val Theme = "com.heytap.themestore"
    const val ThemeAlt = "com.oplus.themestore"
    const val Share = "com.coloros.oshare"
    const val Picker = "com.android.photopicker"
    const val PickerAlt = "com.google.android.photopicker"
    const val Shot = "com.oplus.screenshot"
    const val ShotAlt = "com.coloros.screenshot"
    const val Recorder = "com.oplus.screenrecorder"
    const val RecorderAlt = "com.coloros.screenrecorder"
    const val Sidebar = "com.coloros.smartsidebar"
    const val Aod = "com.oplus.aod"
    const val Notifications = "com.oplus.notificationmanager"
    const val Direct = "com.coloros.colordirectservice"
    const val Metis = "com.oplus.metis"
    const val Browser = "com.heytap.browser"
    const val Wallet = "com.finshell.wallet"
    const val Keyboard = "com.oplus.keyboard"
    const val Ui = "com.android.systemui"
    const val System = "system"
}

// On the .301 ROM Battery is a secondary package in the persistent power
// process. Use only the Battery callback and its own APK and class loader.
internal fun receivesAppHooks(pkg: String, process: String, primary: Boolean, declared: String?): Boolean =
    (primary && process.substringBefore(':') == pkg && when (pkg) {
        Hosts.Settings, Hosts.Wallet, Hosts.Browser -> process == pkg
        Hosts.Keyboard -> process != "$pkg:feedback"
        else -> true
    }) ||
        (pkg == Hosts.Battery && process == Hosts.SharedPower && declared == process)

/** Alternatives are region-specific package names. Separate requirements are cumulative. */
internal enum class Target(vararg val names: String) {
    Desktop(com.mi.oruviax.launcher.LAUNCHER_PACKAGE),
    Settings(Hosts.Settings),
    Clones(Hosts.Clones),
    Battery(Hosts.Battery),
    Updater(Hosts.Updater),
    Traffic(Hosts.Traffic),
    Weather(Hosts.Weather),
    SystemFiles(Hosts.SystemFiles),
    Phone(Hosts.Phone),
    Payment(Hosts.Payment),
    Theme(Hosts.Theme, Hosts.ThemeAlt),
    Share(Hosts.Share),
    Picker(Hosts.Picker, Hosts.PickerAlt),
    Shot(Hosts.Shot, Hosts.ShotAlt),
    Recorder(Hosts.Recorder, Hosts.RecorderAlt),
    Sidebar(Hosts.Sidebar),
    Aod(Hosts.Aod),
    Ui(Hosts.Ui),
    Cloud(Hosts.Direct, Hosts.Metis),
    Telephony(Hosts.Telephony),
    Permission(Hosts.Permission),
    SafeCenter(Hosts.SafeCenter),
    Controller(Hosts.Controller, Hosts.ControllerAlt),
    Game(Hosts.Game),
    Wallpapers(Hosts.Wallpapers),
    ColorEngine(Hosts.ColorEngine),
    Engineer(Hosts.Engineer),
    Pictorial(Hosts.Pictorial),
    QuickApp(Hosts.QuickApp),
    AssistantScreen(Hosts.AssistantScreen),
    Translation(Hosts.Translation),
    FileManager(Hosts.FileManager),
    Gallery(Hosts.Gallery),
    Esim(Hosts.Esim, Hosts.EsimAlt),
    Athena(Hosts.SharedPower),
    AppDetail(Hosts.AppDetail),
    Stdsp(Hosts.Stdsp),
    PackageInstaller(Hosts.PackageInstaller, Hosts.PackageInstallerAlt),
    AppMarket(Hosts.AppMarket),
    Browser(Hosts.Browser),
    Wallet(Hosts.Wallet),
    Keyboard(Hosts.Keyboard),
    GoogleApp(Hosts.GoogleApp),
    Framework(Hosts.System);

    fun available(packages: Set<String>) = names.any { it in packages }
}

internal enum class Option(val key: String, vararg val needs: Target) {
    SettingsPosition("settings_home_entry_position", Target.Settings),
    SettingsIcon("settings_home_entry_icon_style", Target.Settings),
    HideAccount("settings_home_hide_account", Target.Settings),
    HideSafetyGuide("settings_home_hide_account_safety_guide", Target.Settings),
    HideUpdateReminder("settings_home_hide_update_reminder", Target.Settings),
    ResizeAccount("settings_account_card_resize", Target.Settings),
    AccountPercent("settings_account_card_scale_percent", Target.Settings),
    CollapseTitle("settings_title_collapsed", Target.Settings),
    LockTitle("settings_title_collapse_locked", Target.Settings),
    SuperResolution("display_super_resolution_thermal_bypass", Target.Settings, Target.Framework),
    VideoColor("display_video_color_thermal_bypass", Target.Settings, Target.Framework),
    UnlockRefresh("settings_unlock_refresh_rate", Target.Settings, Target.Framework),
    FixedRefresh("settings_disable_adaptive_refresh_rate", Target.Settings, Target.Framework),
    AppInformation("settings_app_info_card", Target.Settings),
    AppOpen("settings_restore_app_open_button", Target.Settings),
    ShowMonitor("system_opt_enable"), // Search metadata only. RootSettings owns the system value.
    SkipSpecialRiskConfirm("settings_skip_special_permission_risk_confirm", Target.Settings),
    OtaArtwork("settings_ota_artwork", Target.Settings),
    HideOtaInfo("settings_ota_hide_info", Target.Settings),
    AboutLayout("settings_c15_about_layout", Target.Settings),
    ShowGoogle("settings_force_google_entry", Target.Settings),
    International("settings_international_enabled", Target.Settings),
    ShowAutoStart("settings_force_app_auto_start", Target.Settings),
    ShowWallet("settings_international_wallet", Target.Settings),
    DomesticAbout("settings_restore_domestic_about_device", Target.Settings),
    ShowSmartLock("settings_restore_smart_lock", Target.Settings),
    DomesticAuxiliary("settings_restore_domestic_auxiliary_functions", Target.Settings),
    ProcessManager("settings_show_process_manager", Target.Settings),
    AppVolume("settings_realme_app_volume", Target.Settings),
    DirectionalSound("settings_realme_directional_sound", Target.Settings),
    BrightnessRange("settings_realme_brightness_range", Target.Settings),
    MultipleFaces("settings_realme_multiple_faces", Target.Settings),
    Laboratory("settings_realme_laboratory", Target.Settings),
    DcDimming("settings_realme_dc_dimming", Target.Settings),
    DualMusic("settings_realme_dual_music", Target.Settings),
    SleepCapsule("settings_realme_sleep_capsule", Target.Settings),
    HeartRate("settings_realme_heart_rate", Target.Settings),
    CloneApps("multiapp_remove_restrictions", Target.Clones, Target.Framework),
    CloneSlots("multiapp_extend_per_app_limit", Target.Clones, Target.Framework),
    Cycles("show_battery_cycle_count", Target.Battery),
    Health("show_battery_health_status", Target.Battery),
    Full("show_battery_full_charge_capacity", Target.Battery),
    Rated("show_battery_rated_capacity", Target.Battery),
    Typical("show_battery_typical_capacity", Target.Battery),
    CapacityPercent("show_battery_calculated_health", Target.Battery),
    BatteryAgent("battery_ai_assistant", Target.Battery),
    LowPower("battery_block_low_level_auto_super", Target.Battery),
    RestrictPlugin("remove_battery_restrict_plugin", Target.Battery),
    DefaultIdle("restore_default_battery_optimization_whitelist", Target.Battery, Target.Framework),
    KeepIdle("block_battery_optimization_whitelist_restore", Target.Battery, Target.Framework),
    HideRoot("ota_hide_root", Target.Updater),
    HideBootloader("ota_hide_bootloader", Target.Updater),
    LocalUpdate("ota_show_local_install", Target.Updater),
    StopVersions("ota_block_system_update", Target.Updater),
    StopFiles("ota_block_system_files", Target.Updater, Target.SystemFiles),
    NoAutoDownload("ota_disable_auto_download", Target.Updater),
    NoOvernight("ota_disable_night_install", Target.Updater),
    NoAutoPrompt("ota_hide_recommendations", Target.Updater),
    NoUpdatePrompt("ota_hide_update_popup", Target.Updater),
    UpdateInfo("ota_package_details", Target.Updater),
    GoogleAccess("traffic_google_network_control", Target.Traffic),
    UpdateAccess("traffic_ota_network_control", Target.Traffic),
    Preinstalled("traffic_show_preinstalled_apps", Target.Traffic),
    NoCloudRules("traffic_block_cloud_network_rules", Target.Traffic),
    VisibleRules("traffic_show_hidden_controls", Target.Traffic),
    Roaming("traffic_roaming_background_mode", Target.Traffic),
    DataLimit("traffic_remove_default_limit", Target.Traffic),
    WeatherAds("weather_remove_ads", Target.Weather),
    WeatherBrowser("weather_block_browser", Target.Weather),
    WeatherVideo("weather_hide_forecast_card", Target.Weather),
    WeatherDays("weather_fifteen_days", Target.Weather),
    Countdown("phonemanager_skip_dialog_countdown", Target.Phone),
    PhoneCard("phonemanager_hide_risk_app_cloud", Target.Phone),
    PayCard("secure_pay_hide_risk_cloud", Target.Payment),
    Vip("theme_store_vip_enabled", Target.Theme),
    Ads("theme_store_hide_ads", Target.Theme),
    Night("theme_store_night_resources", Target.Theme),
    Visible("oshare_unlimited_visibility", Target.Share),
    Picker("photopicker_native", Target.Picker),
    HideWindows("screenshot_exclude_floating_apps", Target.Shot),
    DozeShot("keyguard_aod_screenshot", Target.Shot, Target.Framework),
    Recording("keyguard_screen_off_recording", Target.Recorder, Target.Ui),
    AddApps("smart_sidebar_allow_apps", Target.Sidebar),
    ShowBar("smart_sidebar_allow_in_apps", Target.Sidebar),
    Brightness("aod_enhance_enabled", Target.Ui),
    Dark("aod_init_dark_brightness", Target.Ui),
    Bright("aod_init_bright_brightness", Target.Ui),
    Gain("aod_running_brightness_multiplier", Target.Ui),
    AllDay("aod_panoramic_support", Target.Aod, Target.Ui),
    IgnoreTap("aod_single_click_block", Target.Ui),
    PermissionPages("permission_export_pages", Target.Controller, Target.Settings),
    PermissionToolbar("permission_export_toolbar_fix", Target.Controller),
    PermissionNative("permission_native_dialogs", Target.Controller),
    PermissionOld("permission_old_app_start_dialog", Target.Permission),
    PermissionAlways("permission_always_allow_app_start", Target.Permission),
    PermissionClear("permission_clear_start_records", Target.Framework),
    PermissionUnlockRestricted("permission_auto_unlock_restricted_settings", Target.Permission),
    PermissionNoMalicious("permission_disable_malicious_app_intercept", Target.Framework),
    AppLockDelay("app_lock_delay_enabled", Target.SafeCenter, Target.Framework),
    GamePromotions("game_assistant_hide_promotions", Target.Game),
    GameStartup("game_assistant_block_realme_startup_animation", Target.Game),
    GameSidebar("game_assistant_unlimited_sidebar", Target.Game),
    GameMusic("game_assistant_unlock_music_whitelist", Target.Game),
    GameBlockRoot("game_assistant_block_root", Target.Game),
    GameTemperature("game_assistant_restore_temperature", Target.Game),
    GameToolbarTemperature("game_assistant_toolbar_temperature", Target.Game),
    GameDeveloper("game_assistant_developer_mode", Target.Game),
    GameSkins("game_assistant_all_skins", Target.Game),
    GameSkin("game_assistant_skin", Target.Game),
    Wallpaper3D("wallpaper_force_3d_enabled", Target.Wallpapers),
    WallpaperMotion("wallpaper_motion_enabled", Target.Wallpapers, Target.ColorEngine),
    WallpaperPercent("wallpaper_motion_percent", Target.Wallpapers, Target.ColorEngine),
    WallpaperRed("wallpapers_red_one_entry", Target.Wallpapers, Target.Ui),
    OperatorIdentity("network_identity_enabled", Target.Telephony),
    MobileNumber("mobile_network_hide_phone_number", Target.Telephony),
    CarrierOptions("mobile_network_force_carrier_options", Target.Telephony),
    LinkBoost("mobile_network_hide_ai_link_boost", Target.Telephony),
    RoamingService("mobile_network_hide_roaming_service", Target.Telephony),
    DataSim("mobile_network_hide_high_data_sim_card", Target.Telephony),
    EngineerHidden("engineer_show_hidden", Target.Engineer),
    EngineerStatus("engineer_spoof_keys", Target.Engineer),
    PictorialWatermark("pictorial_remove_download_watermark", Target.Pictorial),
    PictorialSync("pictorial_sync_home", Target.Pictorial, Target.Ui),
    PictorialColor("pictorial_clock_color", Target.Ui),
    PictorialOff("pictorial_screen_off", Target.Ui),
    PictorialClock("pictorial_keep_clock", Target.Ui),
    Density("system_display_density_active", Target.Framework),
    DensityValue("system_display_density_value", Target.Framework),
    DensityKeep("system_display_density_keep", Target.Framework),
    GmsRegion("gms_region_restriction_bypass", Target.Framework),
    SystemBlockRoot("system_root_detection_blocked", Target.Framework),
    ScreenCapture("allow_secure_window_capture", Target.Framework),
    SideKey("side_key_enabled", Target.Framework, Target.Ui),
    Express("express_no_mini_program", Target.QuickApp),
    TranslationFloat("translation_allow_floating_screen", Target.Translation),
    TranslationBlacklist("translation_bypass_app_blacklist", Target.Translation),
    TranslationRestrictedPages("translation_allow_restricted_pages", Target.Translation),
    TranslationLandscape("translation_allow_landscape", Target.Translation),
    TranslationBrowser("translation_unlock_browser", Target.Translation),
    FileTip("file_manager_hide_secure_access_tip", Target.FileManager),
    MtManager("file_manager_default_package", Target.Framework),
    FilePicker("file_manager_native_picker", Target.Framework),
    EsimRegion("esim_region_restriction_bypass", Target.Esim),
    EsimCount("esim_profile_limit_bypass", Target.Esim),
    EsimConfirmation("esim_confirmation_code_prompt", Target.Esim),
    EsimOverride("esim_region_restriction_override", Target.Esim),
    StatusRpmbKey("engineer_key_rpmb", Target.Engineer),
    StatusSOTERKey("engineer_key_soter", Target.Engineer),
    StatusIFAAKey("engineer_key_ifaa", Target.Engineer),
    StatusCryptoKey("engineer_key_crypto", Target.Engineer),
    StatusWidevineL1Key("engineer_key_widevine", Target.Engineer),
    StatusHdcpKey("engineer_key_hdcp", Target.Engineer),
    StatusGoogleKey("engineer_key_google", Target.Engineer),
    StatusFidoKey("engineer_key_fido", Target.Engineer),
    StatusPKICert("engineer_key_pki", Target.Engineer),
    StatusPKIGroupCert("engineer_key_pki_group", Target.Engineer),
    StatusFido2Key("engineer_key_fido2", Target.Engineer),
    StatusRkpDefaultKey("engineer_key_rkp", Target.Engineer),
    StatusRkpWidevineKey("engineer_key_rkp_widevine", Target.Engineer),
    StatusStrongBoxKey("engineer_key_strongbox", Target.Engineer),
    StatusDPHDCPKey("engineer_key_dp_hdcp", Target.Engineer),
    StatusRkpAvfKey("engineer_key_rkp_avf", Target.Engineer),
    GalleryRetouch("gallery_ai_retouch_unlock", Target.Gallery),
    GalleryCountdown("gallery_skip_delete_countdown", Target.Gallery),
    GalleryCreationTab("gallery_unlock_creation_tab", Target.Gallery),
    GalleryGradientBlur("gallery_unlock_gradient_blur", Target.Gallery),
    GalleryGradientStroke("gallery_unlock_gradient_stroke", Target.Gallery),
    GalleryBeverageSticker("gallery_unlock_beverage_sticker", Target.Gallery),
    GalleryBlur("gallery_unlock_blur", Target.Gallery),
    GalleryCaption("gallery_unlock_caption", Target.Gallery),
    GalleryCollageLive("gallery_unlock_collage_live", Target.Gallery),
    GalleryCollageLiveSticker("gallery_unlock_collage_live_sticker", Target.Gallery),
    GalleryCollageMultilayer("gallery_unlock_collage_multilayer", Target.Gallery),
    GalleryCollagePopout("gallery_unlock_collage_popout", Target.Gallery),
    GalleryCollageDirection("gallery_unlock_collage_direction", Target.Gallery),
    GalleryCollageVideo("gallery_unlock_collage_video", Target.Gallery),
    GalleryLiveSticker("gallery_unlock_live_sticker", Target.Gallery),
    GalleryPalette("gallery_unlock_palette", Target.Gallery),
    GalleryProjectSave("gallery_unlock_project_save", Target.Gallery),
    GallerySidePane("gallery_unlock_side_pane", Target.Gallery),
    GalleryLightTheme("gallery_unlock_light_theme", Target.Gallery),
    GalleryThumbLine("gallery_unlock_thumb_line", Target.Gallery),
    GalleryMultiView("gallery_unlock_multi_view", Target.Gallery),
    GalleryVideoWallpaper("gallery_unlock_video_wallpaper", Target.Gallery),
    GalleryPlaybackSpeed("gallery_unlock_playback_speed", Target.Gallery),
    GalleryGif("gallery_unlock_gif", Target.Gallery),
    GalleryLiveCreation("gallery_unlock_live_creation", Target.Gallery),
    GalleryLiveEdit("gallery_unlock_live_edit", Target.Gallery),
    GalleryLiveSlow("gallery_unlock_live_slow", Target.Gallery),
    GalleryLive4k("gallery_unlock_live_4k", Target.Gallery),
    GalleryLiveCover("gallery_unlock_live_cover", Target.Gallery),
    GalleryLiveDuration("gallery_unlock_live_duration", Target.Gallery),
    GalleryVideoToLive("gallery_unlock_video_to_live", Target.Gallery),
    GalleryRawEdit("gallery_unlock_raw_edit", Target.Gallery),
    GalleryLiveHeif("gallery_unlock_live_heif", Target.Gallery),
    GalleryAiEliminate("gallery_unlock_ai_eliminate", Target.Gallery),
    GalleryAiEliminateLocal("gallery_unlock_ai_eliminate_local", Target.Gallery),
    GalleryAiMatting("gallery_unlock_ai_matting", Target.Gallery),
    GalleryAiDeblur("gallery_unlock_ai_deblur", Target.Gallery),
    GalleryAiDereflection("gallery_unlock_ai_dereflection", Target.Gallery),
    GalleryAiLighting("gallery_unlock_ai_lighting", Target.Gallery),
    GalleryAiLightingLocal("gallery_unlock_ai_lighting_local", Target.Gallery),
    GalleryAiBestTake("gallery_unlock_ai_best_take", Target.Gallery),
    GalleryAiComposition("gallery_unlock_ai_composition", Target.Gallery),
    GalleryAiQuality("gallery_unlock_ai_quality", Target.Gallery),
    GalleryAiIdPhoto("gallery_unlock_ai_id_photo", Target.Gallery),
    GalleryPortraitBlur("gallery_unlock_portrait_blur", Target.Gallery),
    GalleryAiRealmeEliminate("gallery_unlock_ai_realme_eliminate", Target.Gallery),
    GalleryAiRealmeDeblur("gallery_unlock_ai_realme_deblur", Target.Gallery),
    AthenaSwipeUp("athena_c17_swipe_up_protection", Target.Athena, Target.Framework),
    AppDetailSkipScan("appdetail_skip_detection", Target.AppDetail),
    AppDetailRemoveAds("appdetail_remove_ads", Target.AppDetail),
    AppDetailHideCollectionNotice("appdetail_hide_collection_notice", Target.AppDetail),
    AppDetailBlockNetwork("appdetail_block_network", Target.AppDetail),
    StdspAllowInstall("stdsp_allow_install", Target.Stdsp),
    InstallerNativeUi("installer_use_native_ui", Target.PackageInstaller),
    InstallerRedirect("installer_enabled", Target.Framework),
    CorePatchDowngrade("corepatch_downgrade", Target.Framework),
    CorePatchMinSdk("corepatch_bypass_min_sdk", Target.Framework),
    CorePatchVerification("corepatch_bypass_verification", Target.Framework),
    CorePatchResourceArsc("corepatch_bypass_resource_arsc_restrictions", Target.Framework),
    CorePatchDigest("corepatch_bypass_digest", Target.Framework),
    CorePatchExactSig("corepatch_bypass_exact_sig_match", Target.Framework),
    CorePatchPrevSig("corepatch_use_previous_signatures", Target.Framework),
    CorePatchHiddenApi("corepatch_allow_hidden_apis_for_system_apps", Target.Framework),
    CorePatchSharedUser("corepatch_bypass_shared_user", Target.Framework),
    CorePatchDisableVerify("corepatch_disable_verification_agent", Target.Framework),
    CorePatchBypassBlock("corepatch_bypass_block", Target.Framework),
    BrowserRemoveAds("browser_remove_ads", Target.Browser),
    BrowserWebAdblock("browser_web_adblock", Target.Browser),
    BrowserHidePushGuide("browser_hide_push_guide", Target.Browser),
    BrowserHideAdblockToast("browser_hide_adblock_toast", Target.Browser),
    BrowserHideVideoGuide("browser_hide_video_guide", Target.Browser),
    BrowserSimpleMode("browser_simple_mode", Target.Browser),
    BrowserHideHomeTab("browser_hide_home_tab", Target.Browser),
    BrowserHideVideoTab("browser_hide_video_tab", Target.Browser),
    BrowserHideNovelTab("browser_hide_novel_tab", Target.Browser),
    BrowserHideMyMessage("browser_hide_my_message", Target.Browser),
    BrowserHideMyScan("browser_hide_my_scan", Target.Browser),
    BrowserHideMyBadge("browser_hide_my_badge", Target.Browser),
    BrowserHideMyCash("browser_hide_my_cash", Target.Browser),
    BrowserHideMyFunctions("browser_hide_my_functions", Target.Browser),
    BrowserHideMyNight("browser_hide_my_night", Target.Browser),
    BrowserHideMyCard("browser_hide_my_card", Target.Browser),
    BrowserHideMyNovel("browser_hide_my_novel", Target.Browser),
    BrowserHideMyTools("browser_hide_my_tools", Target.Browser),
    BrowserHideDlClean("browser_hide_dl_clean", Target.Browser),
    BrowserHideAiCorner("browser_hide_ai_corner", Target.Browser),
    BrowserHideAiInput("browser_hide_ai_input", Target.Browser),
    BrowserHideAiLogo("browser_hide_ai_logo", Target.Browser),
    BrowserPureSearch("browser_pure_search", Target.Browser),
    BrowserReplaceTopChannel("browser_replace_top_channel", Target.Browser),
    WalletMarketing("wallet_marketing", Target.Wallet),
    WalletHome("wallet_home", Target.Wallet),
    WalletSurvey("wallet_survey", Target.Wallet),
    WalletSwipeAds("wallet_swipe_ads", Target.Wallet),
    WalletSwipeShortcuts("wallet_swipe_shortcuts", Target.Wallet),
    WalletToolbar("wallet_toolbar", Target.Wallet),
    WalletFeedback("wallet_feedback", Target.Wallet),
    WalletFeed("wallet_feed", Target.Wallet),
    WalletNfc("wallet_nfc", Target.Wallet),
    WalletSplash("wallet_splash", Target.Wallet),
    KeyboardMonet("keyboard_monet", Target.Keyboard),
    KeyboardMaterialUnlock("keyboard_material_unlock", Target.Keyboard),
    KeyboardBlurRadius("keyboard_blur_radius", Target.Keyboard),
    KeyboardBlurRadiusValue("keyboard_blur_radius_value", Target.Keyboard),
    KeyboardBlurOpacity("keyboard_blur_opacity", Target.Keyboard),
    KeyboardBlurOpacityValue("keyboard_blur_opacity_value", Target.Keyboard),
    KeyboardBlurCorner("keyboard_blur_corner", Target.Keyboard),
    KeyboardBlurCornerValue("keyboard_blur_corner_value", Target.Keyboard),
    KeyboardBottomLiftFix("keyboard_bottom_lift_fix", Target.Keyboard),
    KeyboardHideDismiss("keyboard_hide_dismiss", Target.Keyboard),
    KeyboardToolbarIconAlpha("keyboard_toolbar_icon_alpha", Target.Keyboard),
    KeyboardToolbarIconAlphaValue("keyboard_toolbar_icon_alpha_value", Target.Keyboard),
    KeyboardToolbarBgAlpha("keyboard_toolbar_bg_alpha", Target.Keyboard),
    KeyboardToolbarBgAlphaValue("keyboard_toolbar_bg_alpha_value", Target.Keyboard),
    KeyboardToolbarOutline("keyboard_toolbar_outline", Target.Keyboard),
    KeyboardToolbarNoShadow("keyboard_toolbar_no_shadow", Target.Keyboard),
    KeyboardKeyCorner("keyboard_key_corner", Target.Keyboard),
    KeyboardKeyCornerValue("keyboard_key_corner_value", Target.Keyboard),
    KeyboardKeyAlpha("keyboard_key_alpha", Target.Keyboard),
    KeyboardKeyAlphaValue("keyboard_key_alpha_value", Target.Keyboard),
    KeyboardKeyFontScale("keyboard_key_font_scale", Target.Keyboard),
    KeyboardKeyFontScaleValue("keyboard_key_font_scale_value", Target.Keyboard),
    KeyboardKeyNoOutline("keyboard_key_no_outline", Target.Keyboard),
    KeyboardKeyNoShadow("keyboard_key_no_shadow", Target.Keyboard),
    KeyboardHideT9Marks("keyboard_hide_t9_marks", Target.Keyboard),
    KeyboardHideQwertyMarks("keyboard_hide_qwerty_marks", Target.Keyboard),
    KeyboardCenterMarks("keyboard_center_marks", Target.Keyboard),
    KeyboardFlagEmoji("keyboard_flag_emoji", Target.Keyboard),
    AppMarketRegion("app_market_region_restriction_bypass", Target.AppMarket),
    AppMarketSplash("app_market_remove_splash_recommendations", Target.AppMarket),
    AppMarketUpdate("app_market_remove_update_recommendations", Target.AppMarket),
    AppMarketDownload("app_market_remove_download_recommendations", Target.AppMarket),
    AppMarketMine("app_market_remove_mine_recommendations", Target.AppMarket),
    AppMarketSearchHome("app_market_hide_search_home_recommendations", Target.AppMarket),
    AppMarketSearchResult("app_market_hide_search_result_recommendations", Target.AppMarket),
    AppMarketDetail("app_market_hide_detail_recommendations", Target.AppMarket),
    AssistantNativePower("assistant_native_power_enabled", Target.Framework, Target.Ui, Target.Settings),
    AssistantNativeCircle("assistant_native_circle_enabled", Target.Framework, Target.Ui, Target.Desktop, Target.Settings),
    AssistantPowerChord("assistant_international_power_chord_enabled", Target.Framework),
    AssistantOkGoogle("ok_google_hotword_compatibility_enabled", Target.Framework, Target.GoogleApp);

    val keyboardValue get() = needs.firstOrNull() == Target.Keyboard && key.endsWith("_value")
    val isLevel get() = this == Dark || this == Bright || this == Gain
    val isKeyLabel get() = key.startsWith("engineer_key_")
    val isInteger get() = keyboardValue || isLevel || isKeyLabel || this == SettingsPosition || this == SettingsIcon ||
        this == AccountPercent || this == WallpaperPercent || this == GameSkin || this == DensityValue
    val default get() = when {
        this == KeyboardBlurRadiusValue -> 150
        this == KeyboardBlurOpacityValue -> 14
        this == KeyboardBlurCornerValue -> 30
        this == KeyboardToolbarIconAlphaValue -> 100
        this == KeyboardToolbarBgAlphaValue -> 63
        this == KeyboardKeyCornerValue -> 100
        this == KeyboardKeyAlphaValue -> 100
        this == KeyboardKeyFontScaleValue -> 100
        isLevel -> -1
        this == WallpaperPercent || this == AccountPercent -> 100
        this == DcDimming || this == DualMusic -> 1
        else -> 0
    }
    val range get() = when (this) {
        KeyboardBlurRadiusValue -> 0..250
        KeyboardKeyFontScaleValue -> 50..150
        KeyboardBlurOpacityValue, KeyboardBlurCornerValue, KeyboardToolbarIconAlphaValue,
        KeyboardToolbarBgAlphaValue, KeyboardKeyCornerValue, KeyboardKeyAlphaValue -> 0..100
        GameSkin -> 0..7
        AccountPercent -> 60..150
        WallpaperPercent -> 50..200
        DensityValue -> 72..1600
        SettingsPosition -> 0..3
        Dark, Bright -> 0..255
        Gain -> 10..30
        else -> if (isKeyLabel) 0..3 else 0..1
    }
    fun normalize(n: Int) = when {
        n !in range -> default
        this == Gain && n == 10 -> default
        else -> n
    }

    fun read(values: Map<String, *>): Int {
        if (this == SettingsPosition && key !in values && values[LEGACY_SETTINGS_ENTRY] == true) return 1
        if (this == Laboratory && key !in values) return if (labChildren.any { values[it.key] == true }) 1 else 0
        if (this == OtaArtwork) return if (com.mi.oruviax.scopes.OtaArtwork.parse(values[key]) != null) 1 else 0
        if ((this == AppMarketUpdate || this == AppMarketDownload) && key !in values &&
            values[AppMarketCleanupRules.LEGACY_UPDATE_DOWNLOAD_KEY] == true) return 1
        if (this == AppDetailSkipScan && key !in values && values["installer_skip_detection"] == true) return 1
        if (this == AppDetailRemoveAds && key !in values && values["installer_remove_ads"] == true) return 1
        // This fork had one switch for every place of the market before upstream split it.
        if (key !in values && values[AppMarketCleanupRules.LEGACY_ALL_KEY] == true && this in marketCleanup) return 1
        val raw = values[key] ?: return default
        if (this == GameSkin && raw is String) return gameSkins.indexOf(raw).coerceAtLeast(0)
        if (this == MtManager && raw is String) return if (raw == "bin.mt.plus") 1 else 0
        return if (isInteger) normalize(raw as? Int ?: default) else if (raw == true) 1 else 0
    }
}

internal val marketCleanup = setOf(Option.AppMarketSplash, Option.AppMarketUpdate, Option.AppMarketDownload, Option.AppMarketMine,
    Option.AppMarketSearchHome, Option.AppMarketSearchResult, Option.AppMarketDetail)
internal val labChildren = setOf(Option.DcDimming, Option.DualMusic, Option.SleepCapsule, Option.HeartRate)
internal val internationalEntries = setOf(Option.ShowAutoStart, Option.ShowWallet, Option.DomesticAbout,
    Option.ShowSmartLock, Option.DomesticAuxiliary)

/** Sparse immutable snapshot. Gain is stored in tenths to keep resets and comparisons exact. */
internal class Options(
    private val values: Map<Option, Int> = emptyMap(),
    val operator: OperatorConfig = OperatorConfig(),
    val sideKey: SideKeyConfig = SideKeyConfig(),
    val installer: InstallerConfig = InstallerConfig(),
    val artwork: OtaArtwork? = null,
) {
    operator fun get(option: Option) = when (option) {
        Option.OtaArtwork -> if (artwork == null) 0 else 1
        Option.OperatorIdentity -> if (operator.enabled) 1 else 0
        Option.SideKey -> if (sideKey.enabled) 1 else 0
        Option.InstallerRedirect -> if (installer.enabled) 1 else 0
        else -> values[option] ?: option.default
    }
    fun withOperator(config: OperatorConfig) = Options(values, config, sideKey, installer, artwork)
    fun withSideKey(config: SideKeyConfig) = Options(values, operator, config, installer, artwork)
    fun withInstaller(config: InstallerConfig) = Options(values, operator, sideKey, config, artwork)
    fun withArtwork(value: OtaArtwork?) = Options(values, operator, sideKey, installer, value)
    fun on(option: Option) = when (option) {
        Option.SettingsPosition -> get(option) > 0
        // This fork's own refresh rate menu (seraphim/refresh) hooks the same places, so upstream's stays off.
        Option.UnlockRefresh -> false
        in labChildren -> get(Option.Laboratory) == 1 && get(option) == 1
        in internationalEntries -> get(Option.International) == 1 && get(option) == 1
        Option.LockTitle -> get(Option.CollapseTitle) == 1 && get(option) == 1
        Option.CorePatchSharedUser -> get(Option.CorePatchDigest) == 1 && get(option) == 1
        Option.CorePatchPrevSig -> get(Option.CorePatchDigest) == 1 && get(Option.CorePatchVerification) == 1 && get(option) == 1
        Option.AssistantPowerChord -> get(Option.AssistantNativePower) == 1 && get(option) == 1
        else -> get(option) == 1
    }
    fun change(option: Option, value: Int): Options {
        val next = option.normalize(value)
        if (option == Option.OperatorIdentity) return withOperator(operator.copy(enabled = next == 1))
        if (option == Option.SideKey) return withSideKey(sideKey.copy(enabled = next == 1))
        if (option == Option.InstallerRedirect) return withInstaller(installer.copy(enabled = next == 1))
        return Options(if (next == option.default) values - option else values + (option to next), operator, sideKey, installer, artwork)
    }

    companion object {
        fun read(raw: Map<String, *>) = Options(buildMap {
            for (option in Option.entries) {
                if (option == Option.OtaArtwork || option.needs.isEmpty()) continue
                val n = option.read(raw)
                if (option != Option.OperatorIdentity && option != Option.SideKey && option != Option.InstallerRedirect && n != option.default) put(option, n)
            }
        }, OperatorConfig.fromValues(raw), SideKeyConfig.fromValues(raw), InstallerConfig.fromValues(raw), OtaArtwork.parse(raw[Option.OtaArtwork.key]))
    }
}
