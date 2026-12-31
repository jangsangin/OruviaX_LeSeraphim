package com.mi.oruviax.seraphim

import android.content.SharedPreferences
import com.mi.oruviax.diagnostics.DiagnosticData
import com.mi.oruviax.diagnostics.FeatureProbe
import com.mi.oruviax.launcher.LAUNCHER_GROUP
import com.mi.oruviax.launcher.LAUNCHER_PACKAGE
import com.mi.oruviax.launcher.LIBRARY_KEY
import com.mi.oruviax.scopes.Hosts
import com.mi.oruviax.seraphim.addon.SettingsAddonHost
import com.mi.oruviax.seraphim.compat.HookConfigSnapshot
import com.mi.oruviax.seraphim.compat.ModernHookRuntime
import com.mi.oruviax.seraphim.controlcentre.ControlCentreModule
import com.mi.oruviax.seraphim.launcher.LandscapeWallpaperHooker
import com.mi.oruviax.seraphim.launcher.LauncherCategoryPageHooker
import com.mi.oruviax.seraphim.launcher.LauncherDexResolver
import com.mi.oruviax.seraphim.launcher.LauncherFreeFolder
import com.mi.oruviax.seraphim.launcher.LauncherHomeRotation
import com.mi.oruviax.seraphim.launcher.LauncherHyperMotionHooker
import com.mi.oruviax.seraphim.launcher.LauncherLandscapeAppMotion
import com.mi.oruviax.seraphim.launcher.LauncherLandscapeDrawerSearch
import com.mi.oruviax.seraphim.launcher.LauncherNumberBadgeHooker
import com.mi.oruviax.seraphim.launcher.LauncherSearchReturnAnimation
import com.mi.oruviax.seraphim.launcher.LauncherStatusBarHandoffHooker
import com.mi.oruviax.seraphim.oled.OledBlackHooker
import com.mi.oruviax.seraphim.refresh.RefreshRateIdleHooker
import com.mi.oruviax.seraphim.refresh.SettingsRefreshRateHooker
import dev.glass.soundbar.SoundbarModule
import io.github.libxposed.api.XposedInterface

/** True when this fork's app library replaces upstream's in this launcher process. */
internal fun ownsLibrary(api: XposedInterface): Boolean = runCatching {
    SeraphimKeys.Library.read(api.getRemotePreferences(SERAPHIM_GROUP).all)
}.getOrDefault(false)

/** Entry for the features of this fork. Upstream code only calls this one function per host. */
internal fun installSeraphim(api: XposedInterface, host: String, process: String?, loader: ClassLoader, apk: String? = null) {
    ModernHookRuntime.attach(api)
    if (host == Hosts.SafeCenter) attempt("Accessibility warning") { SafeCenterAccessibilityGuard.hook(loader) }
    val settings = ModernHookRuntime.remotePreferences(SERAPHIM_GROUP) ?: return
    HookConfigSnapshot.attach(settings)
    // The features below follow their own switches while the host runs.
    when (host) {
        Hosts.Ui -> {
            DiagnosticData.track(SERAPHIM_GROUP, settings)
            feature(SeraphimKeys.ControlCentre) { installControlCentre(loader, settings) }
            attempt("Glass") { SoundbarModule.install(host, loader) }
            attempt("Landscape wallpaper") { LandscapeWallpaperHooker.hook(loader) }
            attempt("Launcher status bar") { LauncherStatusBarHandoffHooker.hook(loader) }
        }
        Hosts.System -> {
            attempt("Glass") { SoundbarModule.installSystemServer(loader) }
            attempt("165 Hz idle") { RefreshRateIdleHooker.observe(loader) }
        }
        Hosts.Settings -> {
            attempt("Refresh rate menu") { SettingsRefreshRateHooker.hook(loader) }
            attempt("Settings add-on") {
                SystemUiHookActivation.installReversible("settings:addon", setOf(SeraphimKeys.SettingsAddon.key),
                    enabled = { HookConfigSnapshot.boolean(SeraphimKeys.SettingsAddon.key, false) == true }) { SettingsAddonHost.hook(loader) }
            }
        }
        LAUNCHER_PACKAGE -> {
            DiagnosticData.track(SERAPHIM_GROUP, settings)
            installLauncher(api, loader, checkNotNull(apk))
            attempt("Glass") { SoundbarModule.install(host, loader) }
        }
        Hosts.Game -> attempt("Glass") { SoundbarModule.install(host, loader) }
        Hosts.Notifications -> attempt("Number badges") {
            LauncherNumberBadgeHooker.hookNotificationManager(loader, checkNotNull(apk))
        }
    }
    if (process != null) attempt("OLED black") { OledBlackHooker.hook(host, process, loader) }
}

private fun installLauncher(api: XposedInterface, loader: ClassLoader, apk: String) {
    LauncherDexResolver.bind(apk)
    LauncherDexResolver.shared { installLauncherFeatures(api, loader) }
}

private fun installLauncherFeatures(api: XposedInterface, loader: ClassLoader) {
    attempt("Home rotation") { LauncherHomeRotation.install(loader) }
    attempt("Landscape app motion") { LauncherLandscapeAppMotion.hook(loader) }
    attempt("Landscape drawer search") { LauncherLandscapeDrawerSearch.hook(loader) }
    // With upstream's library in this process, a change of the switch waits for a launcher restart.
    val upstream = runCatching { api.getRemotePreferences(LAUNCHER_GROUP).getBoolean(LIBRARY_KEY, false) }.getOrDefault(false)
    if (ownsLibrary(api) || !upstream) attempt("App library") { LauncherCategoryPageHooker.hook(loader) }
    attempt("Free folder") { LauncherFreeFolder.hook(loader) }
    attempt("Number badges") { LauncherNumberBadgeHooker.hookLauncher(loader) }
    attempt("HyperOS motion") { LauncherHyperMotionHooker.hook(loader) }
    attempt("Search return animation") { LauncherSearchReturnAnimation.hook(loader) }
}

private fun attempt(name: String, install: () -> Unit) {
    try {
        install()
    } catch (failure: Throwable) {
        DiagnosticData.failure(name, failure)
        HookLog.w("Seraphim", "$name unavailable", failure)
    }
}

/** One feature's failure is logged and must not stop the next feature or the host. */
private fun feature(key: SeraphimFlag, install: () -> Unit) {
    val settings = ModernHookRuntime.remotePreferences(SERAPHIM_GROUP) ?: return
    if (!key.read(settings.all)) return
    try {
        FeatureProbe.record(key.key, install = install)
    } catch (failure: Throwable) {
        DiagnosticData.failure(key.key, failure)
        HookLog.w("Seraphim", "${key.key} unavailable", failure)
    }
}

/**
 * Control Centre grid: one grid for the top and lower tile areas, tiles moved and resized from the
 * pencil menu. Installed only when the switch is on at SystemUI start. Turning it off later returns
 * the panel to the stock layout right away.
 */
private fun installControlCentre(loader: ClassLoader, settings: SharedPreferences) {
    val error = ControlCentreModule(settings).install(loader)
    if (error != null) HookLog.w("ControlCentreGrid", "Control Centre grid unavailable: $error")
    else HookLog.i("ControlCentreGrid", "Control Centre grid installed")
    runCatching { DeviceSpaceIconSizeGuard.hook() }
        .onFailure { HookLog.w("DeviceIconSize", "Device icon size guard unavailable", it) }
}
