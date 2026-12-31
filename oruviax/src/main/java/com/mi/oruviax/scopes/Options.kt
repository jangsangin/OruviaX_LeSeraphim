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
    StatusRkpAvfKey("engineer_key_rkp_avf", Target.Engineer);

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

/** Sparse immutable snapshot. Gain is stored in tenths to keep resets and comparisons exact. */
internal class Options(
    private val values: Map<Option, Int> = emptyMap(),
    val operator: OperatorConfig = OperatorConfig(),
    val sideKey: SideKeyConfig = SideKeyConfig(),
) {
    operator fun get(option: Option) = when (option) {
        Option.OperatorIdentity -> if (operator.enabled) 1 else 0
        Option.SideKey -> if (sideKey.enabled) 1 else 0
        else -> values[option] ?: option.default
    }
    fun withOperator(config: OperatorConfig) = Options(values, config, sideKey)
    fun withSideKey(config: SideKeyConfig) = Options(values, operator, config)
    fun on(option: Option) = if (option == Option.SettingsPosition) get(option) > 0 else get(option) == 1
    fun change(option: Option, value: Int): Options {
        val next = option.normalize(value)
        if (option == Option.OperatorIdentity) return withOperator(operator.copy(enabled = next == 1))
        if (option == Option.SideKey) return withSideKey(sideKey.copy(enabled = next == 1))
        return Options(if (next == option.default) values - option else values + (option to next), operator, sideKey)
    }

    companion object {
        fun read(raw: Map<String, *>) = Options(buildMap {
            for (option in Option.entries) {
                val n = option.read(raw)
                if (option != Option.OperatorIdentity && option != Option.SideKey && n != option.default) put(option, n)
            }
        }, OperatorConfig.fromValues(raw), SideKeyConfig.fromValues(raw))
    }
}
