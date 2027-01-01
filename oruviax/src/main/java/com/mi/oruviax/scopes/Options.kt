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
    const val Market = "com.heytap.market"
    const val AppDetail = "com.oplus.appdetail"
    const val Verifier = "com.oplus.stdsp"
    const val Google = "com.google.android.googlequicksearchbox"
    const val Esim = "com.oplus.euicc"
    const val EsimAlt = "com.google.android.euicc"
    const val Settings = "com.android.settings"
    const val Telephony = "com.android.phone"
    const val Clones = "com.oplus.multiapp"
    const val Battery = "com.oplus.battery"
    const val BatteryUi = "com.oplus.battery:ui"
    const val SharedPower = "com.oplus.athena"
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
    const val Ui = "com.android.systemui"
    const val System = "system"
}

// On the .301 ROM Battery is a secondary package in the persistent power
// process. Use only the Battery callback and its own APK and class loader.
internal fun receivesAppHooks(pkg: String, process: String, primary: Boolean, declared: String?): Boolean =
    (primary && process.substringBefore(':') == pkg && (pkg != Hosts.Settings || process == pkg)) ||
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
    Market(Hosts.Market),
    AppDetail(Hosts.AppDetail),
    Verifier(Hosts.Verifier),
    Google(Hosts.Google),
    Esim(Hosts.Esim, Hosts.EsimAlt),
    Framework(Hosts.System);

    fun available(packages: Set<String>) = names.any { it in packages }
}

internal enum class Option(val key: String, vararg val needs: Target) {
    SettingsPosition("settings_home_entry_position", Target.Settings),
    SettingsIcon("settings_home_entry_icon_style", Target.Settings),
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
    MarketClean("app_market_remove_recommendations", Target.Market),
    MarketRegion("app_market_region_restriction_bypass", Target.Market),
    DetailScan("appdetail_skip_detection", Target.AppDetail),
    DetailAds("appdetail_remove_ads", Target.AppDetail),
    DetailNotice("appdetail_hide_collection_notice", Target.AppDetail),
    DetailNetwork("appdetail_block_network", Target.AppDetail),
    VerifierAllow("stdsp_allow_install", Target.Verifier),
    Installer("installer_enabled", Target.Framework),
    InstallerUninstall("installer_intercept_uninstall", Target.Framework),
    InstallerSession("installer_intercept_session_install", Target.Framework),
    InstallerSystem("installer_intercept_system", Target.Framework),
    InstallerPolicy("installer_remove_default_app_policy", Target.Framework),
    AssistantPower("assistant_native_power_enabled", Target.Framework, Target.Ui, Target.Settings),
    AssistantChord("assistant_international_power_chord_enabled", Target.Framework),
    AssistantCircle("assistant_native_circle_enabled", Target.Framework, Target.Ui, Target.Desktop, Target.Settings),
    Hotword("ok_google_hotword_compatibility_enabled", Target.Framework, Target.Google),
    SettingsGoogle("settings_force_google_entry", Target.Settings),
    SettingsUpdateCard("settings_ota_hide_info", Target.Settings),
    CloudMaterial("systemui_fluid_cloud_unified_material", Target.Ui),
    CloudRecents("fluid_cloud_keep_in_recents", Target.Ui);

    val isLevel get() = this == Dark || this == Bright || this == Gain
    val isKeyLabel get() = key.startsWith("engineer_key_")
    val isInteger get() = isLevel || isKeyLabel || this == SettingsPosition || this == SettingsIcon ||
        this == WallpaperPercent || this == GameSkin || this == DensityValue
    val default get() = when {
        isLevel -> -1
        this == WallpaperPercent -> 100
        else -> 0
    }
    val range get() = when (this) {
        GameSkin -> 0..7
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
        val raw = values[key]
        if (this == GameSkin && raw is String) return gameSkins.indexOf(raw).coerceAtLeast(0)
        if (this == MtManager && raw is String) return if (raw == "bin.mt.plus") 1 else 0
        return if (isInteger) normalize(raw as? Int ?: default) else if (raw == true) 1 else 0
    }
}

/** A choice stored as text. It belongs to a switch and is editable when that one is. Empty means the system's own. */
internal enum class TextOption(val key: String, val owner: Option) {
    Installer("installer_selected_package", Option.Installer),
    UpdatePicture("settings_ota_artwork", Option.SettingsUpdateCard);

    fun accepts(value: Any?) = value is String && (value.isEmpty() || when (this) {
        Installer -> value.length <= 255 && packageName.matches(value)
        UpdatePicture -> CardPicture.parse(value) != null
    })

    companion object {
        private val packageName = Regex("[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)+")
        fun owning(key: String) = entries.firstOrNull { it.key == key }
    }
}

/** Sparse immutable snapshot. Gain is stored in tenths to keep resets and comparisons exact. */
internal class Options(
    private val values: Map<Option, Int> = emptyMap(),
    val operator: OperatorConfig = OperatorConfig(),
    val sideKey: SideKeyConfig = SideKeyConfig(),
    private val texts: Map<TextOption, String> = emptyMap(),
) {
    operator fun get(option: Option) = when (option) {
        Option.OperatorIdentity -> if (operator.enabled) 1 else 0
        Option.SideKey -> if (sideKey.enabled) 1 else 0
        else -> values[option] ?: option.default
    }
    fun withOperator(config: OperatorConfig) = Options(values, config, sideKey, texts)
    fun withSideKey(config: SideKeyConfig) = Options(values, operator, config, texts)
    operator fun get(text: TextOption) = texts[text].orEmpty()
    fun change(text: TextOption, value: String) =
        Options(values, operator, sideKey, if (value.isEmpty()) texts - text else texts + (text to value))
    fun on(option: Option) = if (option == Option.SettingsPosition) get(option) > 0 else get(option) == 1
    fun change(option: Option, value: Int): Options {
        val next = option.normalize(value)
        if (option == Option.OperatorIdentity) return withOperator(operator.copy(enabled = next == 1))
        if (option == Option.SideKey) return withSideKey(sideKey.copy(enabled = next == 1))
        return Options(if (next == option.default) values - option else values + (option to next), operator, sideKey, texts)
    }

    companion object {
        fun read(raw: Map<String, *>) = Options(buildMap {
            for (option in Option.entries) {
                val n = option.read(raw)
                if (option != Option.OperatorIdentity && option != Option.SideKey && n != option.default) put(option, n)
            }
        }, OperatorConfig.fromValues(raw), SideKeyConfig.fromValues(raw), TextOption.entries.mapNotNull { text ->
            (raw[text.key] as? String)?.takeIf { it.isNotEmpty() && text.accepts(it) }?.let { text to it }
        }.toMap())
    }
}
