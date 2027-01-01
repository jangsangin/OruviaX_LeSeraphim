package com.mi.oruviax.scopes

import android.content.SharedPreferences
import android.util.Log
import com.mi.oruviax.FeatureAvailability
import com.mi.oruviax.diagnostics.DiagnosticData
import com.mi.oruviax.diagnostics.FeatureProbe
import com.mi.oruviax.launcher.icons.LauncherHost
import com.mi.oruviax.launcher.layout.LayoutSymbols
import io.github.libxposed.api.XposedInterface
import java.lang.reflect.Method
import java.lang.reflect.Modifier

internal val UNIT = Void.TYPE
internal val BOOL = java.lang.Boolean.TYPE
internal val INT = Integer.TYPE
internal val FLOAT = java.lang.Float.TYPE
internal val TEXT = String::class.java

internal fun Class<*>.declares(name: String, result: Class<*>, vararg args: Class<*>): Method? =
    declaredMethods.singleOrNull { !it.isBridge && it.name == name && it.returnType == result &&
        it.parameterTypes.contentEquals(args) }?.apply { isAccessible = true }

internal fun Class<*>.onlyField(type: Class<*>) = declaredFields.single {
    it.type == type && !Modifier.isStatic(it.modifiers)
}.apply { isAccessible = true }

internal class AppHost(api: XposedInterface, loader: ClassLoader, val name: String,
                       private val file: SharedPreferences, private val apk: String?) :
    LauncherHost(api, loader), SharedPreferences.OnSharedPreferenceChangeListener {
    @Volatile var prefs = Options.read(file.all)
        private set
    private var index: LayoutSymbols? = null
    val symbols: LayoutSymbols get() = index ?: LayoutSymbols(loader, checkNotNull(apk)).also { index = it }
    fun enabled(key: Option) = prefs.on(key)
    /** A line in the module log of LSPosed, which is the only log the phone's owner can export. */
    fun note(message: String, failure: Throwable? = null) {
        runCatching { api.log(if (failure == null) Log.INFO else Log.WARN, "OruviaX-Scope", "$name · $message", failure) }
    }
    override fun unavailable(action: String, failure: Throwable) = note("not available: $action", failure)
    fun deoptimize(method: Method) = bind("caller ${method.name}") { api.deoptimize(method) }

    private val initialized = mutableSetOf<Option>()
    private val groups = mutableSetOf<String>()
    fun bindFeature(label: String, vararg switches: Option, install: () -> Unit) = bind(label) {
        FeatureProbe.record(*switches.map { it.key }.toTypedArray(), install = install)
    }

    // A single binding may serve more than one live switch. Install it the
    // first time any one is enabled and always consult the current snapshot.
    fun group(label: String, vararg switches: Option, install: () -> Unit) {
        if (!switches.any(::enabled) || label in groups) return
        bindFeature(label, *switches) {
            install()
            groups += label
            note(label)
        }
    }
    private val observers = mutableMapOf<Option, (Boolean) -> Unit>()
    private val configObservers = mutableListOf<(Options, Options) -> Unit>()
    fun onOptionChange(key: Option, callback: (Boolean) -> Unit) { observers[key] = callback }
    fun onConfigChange(callback: (Options, Options) -> Unit) { configObservers += callback }
    private var settingsHome: SettingsHome? = null

    @Synchronized fun attach() {
        bind("app options") { file.registerOnSharedPreferenceChangeListener(this) }
        prefs = Options.read(file.all)
        if (name == Hosts.Settings) {
            bindFeature("Settings home", Option.SettingsPosition) { settingsHome = SettingsHome(this).also { it.install() } }
        }
        installPending()
    }

    private fun installPending() {
        fun starting(option: Option) = enabled(option) && initialized.add(option)
        try {
            if (name == Hosts.System) {
                if (enabled(Option.DozeShot)) bindFeature("AOD key combination", Option.DozeShot) { installAodKeys() }
                cloneFramework()
                batteryFramework()
                fileManagerOptions()
                googleServiceFeatures()
                maliciousAppIntercept()
                appLockDelaySystem()
                systemRootDetection()
                screenCaptureUnrestricted()
                installerRouting()
                assistantSystem()
                if (FeatureAvailability.sideKey) sideKeySystem()
                return
            }
            if (name == Hosts.Telephony) operatorPresentation()
            if (starting(Option.Night)) bindFeature("theme resources", Option.Night) { installNightTheme() }
            installerCalls()
            when (name) {
                Hosts.Gallery -> galleryOptions()
                Hosts.Market -> marketOptions()
                Hosts.AppDetail -> appDetailOptions()
                Hosts.Verifier -> verifierOptions()
                Hosts.Google -> hotwordApp()
                Hosts.Settings -> {
                    permissionOptions()
                    assistantSettings()
                    settingsPages()
                }
                Hosts.Controller, Hosts.ControllerAlt, Hosts.Permission -> permissionOptions()
                Hosts.SafeCenter -> appLockDelayMenu()
                Hosts.Game -> gameOptions()
                Hosts.Engineer -> engineerOptions()
                Hosts.Wallpapers, Hosts.ColorEngine -> wallpaperOptions()
                Hosts.Pictorial -> pictorialOptions()
                Hosts.Translation -> translationOptions()
                Hosts.FileManager -> fileManagerOptions()
                Hosts.QuickApp, Hosts.AssistantScreen -> quickAppOptions()
                com.mi.oruviax.launcher.LAUNCHER_PACKAGE -> {
                    quickAppOptions()
                    wallpaperOptions()
                    assistantLauncher()
                }
                Hosts.Telephony -> {
                    mobileNetworkOptions()
                    if (apk != null && enabled(Option.EsimCount)) com.mi.oruviax.scopes.esim.installEsim(this, apk)
                }
                Hosts.Clones -> cloneApp()
                Hosts.Battery -> batteryApp()
                Hosts.Traffic -> networkOptions()
                Hosts.Weather -> weatherOptions()
                Hosts.Updater -> updateOptions()
                Hosts.SystemFiles -> systemFileOptions()
                Hosts.Phone -> if (starting(Option.Countdown) or starting(Option.PhoneCard)) phoneManager()
                Hosts.Payment -> if (starting(Option.PayCard)) FeatureProbe.record(Option.PayCard.key) { paymentNotifications() }
                Hosts.Theme, Hosts.ThemeAlt -> {
                    if (starting(Option.Vip)) {
                        bindFeature("theme client options", Option.Vip) { themeClient() }
                        bindFeature("current theme client options", Option.Vip) { themeClientCurrent() }
                    }
                    if (starting(Option.Ads)) FeatureProbe.record(Option.Ads.key) { themeAds() }
                }
                Hosts.Share -> if (starting(Option.Visible)) bindFeature("share visibility", Option.Visible) { shareVisibility() }
                Hosts.Picker, Hosts.PickerAlt -> if (starting(Option.Picker)) bindFeature("picker", Option.Picker) { photoPicker() }
                Hosts.Sidebar -> if (starting(Option.AddApps) or starting(Option.ShowBar)) sidebar()
                Hosts.Shot, Hosts.ShotAlt -> if (starting(Option.HideWindows) or starting(Option.DozeShot)) screenshot()
                Hosts.Recorder, Hosts.RecorderAlt -> if (starting(Option.Recording))
                    bindFeature("recorder screen-off events", Option.Recording) { recorderEvents() }
                Hosts.Aod -> if (starting(Option.AllDay)) bindFeature("panoramic setting", Option.AllDay) { aodSetting() }
                Hosts.Ui -> {
                    assistantUi()
                    cloudOptions()
                    pictorialOptions()
                    wallpaperOptions()
                    if (FeatureAvailability.sideKey) sideKeySystemUi()
                    if ((enabled(Option.Brightness) || enabled(Option.AllDay) || enabled(Option.IgnoreTap)) &&
                        initialized.add(Option.Brightness)) doze()
                    if (starting(Option.Recording)) bindFeature("recording tile", Option.Recording) { recordingTile() }
                }
            }
        } finally {
            index?.close()
            index = null
        }
    }

    @Synchronized override fun onSharedPreferenceChanged(sharedPreferences: SharedPreferences, key: String?) {
        val old = prefs
        prefs = runCatching { Options.read(file.all) }.getOrDefault(Options())
        for ((option, change) in observers) if (old[option] != prefs[option]) bind(option.key) { change(enabled(option)) }
        for (callback in configObservers) bind("config observer") { callback(old, prefs) }
        if (name == Hosts.System) return
        if (name == Hosts.Settings) {
            if (old[Option.SettingsPosition] != prefs[Option.SettingsPosition] ||
                old[Option.SettingsIcon] != prefs[Option.SettingsIcon]) settingsHome?.refresh()
        }
        bind("new options") { installPending() }
    }
}

// Framework preference listeners are weak references. Keep one session per loaded process.
private val sessions = mutableMapOf<String, AppHost>()

internal fun installAppFeatures(api: XposedInterface, pkg: String, loader: ClassLoader, apk: String?) {
    try {
        if (Target.entries.none { pkg in it.names }) return
        val file = api.getRemotePreferences(APP_GROUP)
        if (pkg == Hosts.System) {
            installDisplayDensity(api, loader, file)
            installLaunchReset(api, loader, file)
            val snapshot = file.all
            if (Option.entries.none { Target.Framework in it.needs && it.read(snapshot) == 1 }) return
        }
        val session = synchronized(sessions) {
            if (pkg in sessions) return
            AppHost(api, loader, pkg, file, apk).also { sessions[pkg] = it }
        }
        session.attach()
        if (apk != null && (pkg == Hosts.Esim || pkg == Hosts.EsimAlt))
            com.mi.oruviax.scopes.esim.installEsim(session, apk)
    } catch (failure: Throwable) {
        DiagnosticData.failure(pkg, failure)
        Log.w("OruviaX", "Skipping unavailable features for $pkg", failure)
    }
}
