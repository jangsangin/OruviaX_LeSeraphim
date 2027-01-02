package com.mi.oruviax.seraphim

import android.content.SharedPreferences
import com.mi.oruviax.diagnostics.DiagnosticData
import com.mi.oruviax.launcher.LAUNCHER_GROUP
import com.mi.oruviax.launcher.LAUNCHER_PACKAGE
import com.mi.oruviax.launcher.LIBRARY_KEY
import com.mi.oruviax.scopes.Hosts
import com.mi.oruviax.seraphim.addon.SettingsAddonHost
import com.mi.oruviax.seraphim.controlcentre.ControlCentreModule
import com.mi.oruviax.seraphim.launcher.DockSearch
import com.mi.oruviax.seraphim.launcher.FolderEmptySlots
import com.mi.oruviax.seraphim.launcher.LandscapeWallpaperHooker
import com.mi.oruviax.seraphim.launcher.LauncherCategoryPageHooker
import com.mi.oruviax.seraphim.launcher.LauncherDexResolver
import com.mi.oruviax.seraphim.launcher.LauncherFolderAdd
import com.mi.oruviax.seraphim.launcher.LauncherFolderDelete
import com.mi.oruviax.seraphim.launcher.LauncherHomeRotation
import com.mi.oruviax.seraphim.launcher.LauncherHyperMotionHooker
import com.mi.oruviax.seraphim.launcher.LauncherLandscapeAppMotion
import com.mi.oruviax.seraphim.launcher.LauncherLandscapeDrawerSearch
import com.mi.oruviax.seraphim.launcher.LauncherNumberBadgeHooker
import com.mi.oruviax.seraphim.launcher.LauncherSearchReturnAnimation
import com.mi.oruviax.seraphim.launcher.LauncherStatusBarHandoffHooker
import com.mi.oruviax.seraphim.oled.OledBlackHooker
import com.mi.oruviax.seraphim.refresh.RefreshRateIdleHooker
import com.mi.oruviax.seraphim.refresh.refreshRateMenu
import dev.glass.soundbar.SoundbarModule
import io.github.libxposed.api.XposedInterface

/** True when this fork's app library replaces upstream's in this launcher process. */
internal fun ownsLibrary(api: XposedInterface): Boolean = runCatching {
    SeraphimKeys.Library.read(api.getRemotePreferences(SERAPHIM_GROUP).all)
}.getOrDefault(false)

/** Entry for the features of this fork. Upstream code only calls this one function per host. */
internal fun installSeraphim(api: XposedInterface, host: String, process: String?, loader: ClassLoader, apk: String? = null) {
    HookLog.attach(api)
    val settings = runCatching { api.getRemotePreferences(SERAPHIM_GROUP) }
        .onFailure { HookLog.w("Seraphim", "Preferences unavailable: $SERAPHIM_GROUP", it) }.getOrNull() ?: return
    if (host == Hosts.Ui || host == LAUNCHER_PACKAGE) DiagnosticData.track(SERAPHIM_GROUP, settings)
    val app = SeraphimHost(api, loader, host, settings, apk).also { it.attach() }
    when (host) {
        Hosts.Ui -> {
            app.controlCentre(settings)
            app.follow("Glass") { SoundbarModule.follow(app) }
            app.feature("Landscape wallpaper", SeraphimKeys.HomeRotation) { LandscapeWallpaperHooker.install(this) }
            app.follow("Launcher status bar") { LauncherStatusBarHandoffHooker.follow(app) }
        }
        Hosts.System -> {
            app.feature("Glass", SeraphimKeys.Glass) { SoundbarModule.installSystemServer(this) }
            app.follow("165 Hz idle") { RefreshRateIdleHooker.follow(app) }
        }
        Hosts.Settings -> {
            app.follow("Refresh rate menu") { app.refreshRateMenu() }
            app.group("Settings add-on", SeraphimKeys.SettingsAddon) { SettingsAddonHost.install(this) }
        }
        LAUNCHER_PACKAGE -> {
            app.follow("Launcher") {
                LauncherDexResolver.bind(app.sourceApk)
                LauncherDexResolver.shared { app.launcher() }
            }
            app.follow("Glass") { SoundbarModule.follow(app) }
        }
        Hosts.Game -> app.follow("Glass") { SoundbarModule.follow(app) }
        Hosts.Notifications -> app.follow("Number badges") { LauncherNumberBadgeHooker.followNotificationManager(app) }
        Hosts.SafeCenter -> app.feature("Accessibility warning") { SafeCenterAccessibilityGuard.install(this) }
    }
    if (process != null) app.follow("OLED black") { OledBlackHooker.follow(app, process) }
}

private fun SeraphimHost.launcher() {
    follow("Dock search state") { DockSearch.read(api) }
    feature("Home rotation", SeraphimKeys.HomeRotation) { LauncherHomeRotation.install(this) }
    follow("Landscape app motion") { LauncherLandscapeAppMotion.follow(this) }
    follow("Landscape drawer search") { LauncherLandscapeDrawerSearch.follow(this) }
    // With upstream's library in this process, a change of the switch waits for a launcher restart.
    val upstream = runCatching { api.getRemotePreferences(LAUNCHER_GROUP).getBoolean(LIBRARY_KEY, false) }.getOrDefault(false)
    if (ownsLibrary(api) || !upstream) follow("App library") { LauncherCategoryPageHooker.follow(this) }
    follow("Folder app picker") { LauncherFolderAdd.follow(this) }
    follow("Folder removal") { LauncherFolderDelete.follow(this) }
    feature("Empty folder slots") { FolderEmptySlots.install(this) }
    follow("Launcher number badges") { LauncherNumberBadgeHooker.followLauncher(this) }
    follow("Hyper motion") { LauncherHyperMotionHooker.follow(this) }
    feature("Search return animation") { LauncherSearchReturnAnimation.install(this) }
}

/** What prepares a live group may fail as well, and must not stop the next feature or the host. */
private fun SeraphimHost.follow(name: String, prepare: () -> Unit) {
    try {
        prepare()
    } catch (failure: Throwable) {
        DiagnosticData.failure(name, failure)
        HookLog.w("Seraphim", "$name unavailable", failure)
    }
}

/**
 * Control Centre grid: one grid for the top and lower tile areas, tiles moved and resized from the
 * pencil menu. Installed only when the switch is on at SystemUI start. Turning it off later returns
 * the panel to the stock layout right away.
 */
private fun SeraphimHost.controlCentre(settings: SharedPreferences) {
    if (!enabled(SeraphimKeys.ControlCentre)) return
    feature("Control Centre grid", SeraphimKeys.ControlCentre) {
        val error = ControlCentreModule(this, settings).install(loader)
        if (error != null) HookLog.w("ControlCentreGrid", "Control Centre grid unavailable: $error")
        else HookLog.i("ControlCentreGrid", "Control Centre grid installed")
    }
    feature("Device icon size") { DeviceSpaceIconSizeGuard.install(this) }
}
