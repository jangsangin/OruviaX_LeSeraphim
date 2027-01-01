package com.mi.oruviax.access

import android.app.Application
import com.highcapable.yukihookapi.YukiHook
import com.highcapable.yukihookapi.annotation.xposed.YukiHookLibXposedEntry
import com.highcapable.yukihookapi.hook.xposed.YukiHookXposedModule
import com.highcapable.yukihookapi.hook.xposed.bridge.event.registerFrameworkEvents
import com.highcapable.yukihookapi.hook.xposed.bridge.event.v101.onPackageReady
import com.highcapable.yukihookapi.hook.xposed.bridge.event.v101.onSystemServerStarting
import com.mi.oruviax.FeatureAvailability
import com.mi.oruviax.scopes.Hosts
import com.mi.oruviax.scopes.APP_GROUP
import com.mi.oruviax.scopes.Target
import com.mi.oruviax.launcher.LAUNCHER_GROUP
import com.mi.oruviax.diagnostics.CONTROL_GROUP
import com.mi.oruviax.diagnostics.DiagnosticData
import com.mi.oruviax.diagnostics.Guard
import io.github.libxposed.api.XposedInterface
import com.mi.oruviax.scopes.installAppFeatures
import com.mi.oruviax.scopes.receivesAppHooks
import com.mi.oruviax.launcher.LAUNCHER_PACKAGE
import com.mi.oruviax.launcher.icons.installIconOptions
import com.mi.oruviax.launcher.layout.installLayoutOptions
import com.mi.oruviax.launcher.pages.installLibrary
import com.mi.oruviax.launcher.motion.installMotion
import com.mi.oruviax.launcher.installDissolveHook
import com.mi.oruviax.launcher.recents.installRecents
import com.mi.oruviax.seraphim.installSeraphim
import com.mi.oruviax.seraphim.ownsLibrary

internal const val MODULE_API = 102

private fun XposedInterface.prepareHost(process: String, group: String?, system: Boolean = false): Boolean {
    val controls = runCatching { getRemotePreferences(CONTROL_GROUP) }.getOrNull()
    if (controls != null) {
        runCatching { DiagnosticData.host(process, controls) }.onFailure { DiagnosticData.failure("controls", it) }
        val allowed = runCatching { Guard.allow(process, system, controls, this) }
            .onFailure { DiagnosticData.failure("protection", it) }.getOrDefault(!DiagnosticData.paused)
        if (!allowed || DiagnosticData.paused) return false
    }
    if (group != null) runCatching { DiagnosticData.track(group, getRemotePreferences(group)) }
        .onFailure { DiagnosticData.failure("configuration receipt", it) }
    return true
}

@YukiHookLibXposedEntry(minApiVersion = MODULE_API, targetApiVersion = MODULE_API,
    scope = [LAUNCHER_PACKAGE, Hosts.Settings, Hosts.Telephony, Hosts.Phone, Hosts.Payment, Hosts.Theme, Hosts.ThemeAlt,
        Hosts.Clones, Hosts.Battery, Hosts.Updater, Hosts.SystemFiles, Hosts.Traffic, Hosts.Weather,
        Hosts.Share, Hosts.Picker, Hosts.PickerAlt, Hosts.Shot, Hosts.ShotAlt,
        Hosts.Recorder, Hosts.RecorderAlt, Hosts.Sidebar, Hosts.Aod, Hosts.Ui, Hosts.Direct, Hosts.Metis, Hosts.System,
        Hosts.Permission, Hosts.SafeCenter, Hosts.Controller, Hosts.ControllerAlt, Hosts.Game,
        Hosts.Wallpapers, Hosts.ColorEngine, Hosts.Engineer, Hosts.Pictorial,
        Hosts.QuickApp, Hosts.AssistantScreen, Hosts.Translation, Hosts.FileManager,
        Hosts.Esim, Hosts.EsimAlt, Hosts.SharedPower, Hosts.AppDetail, Hosts.Stdsp,
        Hosts.Browser, Hosts.Wallet, Hosts.Keyboard,
        Hosts.PackageInstaller, Hosts.PackageInstallerAlt, Hosts.AppMarket, Hosts.GoogleApp,
        Hosts.Gallery, Hosts.Notifications], staticScope = false)
object ModuleEntry : YukiHookXposedModule {
    // YukiHook 1.5 registers raw framework listeners in the INIT phase only.
    override fun onInit() {
        YukiHook.configure { dataChannel = false }
        registerFrameworkEvents {
            onSystemServerStarting { server ->
                if (prepareHost(Hosts.System, APP_GROUP, system = true)) DiagnosticData.measure("system") {
                    installAppFeatures(this, Hosts.System, server.classLoader, null)
                    DiagnosticData.measure("Seraphim system") { installSeraphim(this, Hosts.System, process = null, server.classLoader) }
                }
            }
            onPackageReady { pkg ->
                val name = pkg.packageName
                val process = Application.getProcessName()
                if (!receivesAppHooks(name, process, pkg.isFirstPackage, pkg.applicationInfo.processName)) return@onPackageReady
                if (name == Hosts.Telephony && process != name) return@onPackageReady
                if (name == LAUNCHER_PACKAGE && process == name) {
                    if (!prepareHost(process, LAUNCHER_GROUP)) return@onPackageReady
                    Guard.host(pkg.applicationInfo)
                    DiagnosticData.measure("Folder") { installDissolveHook(this, pkg.classLoader) }
                    DiagnosticData.measure("Recents") { installRecents(this, pkg.classLoader) }
                    DiagnosticData.measure("Icons") { installIconOptions(this, pkg.classLoader) }
                    DiagnosticData.measure("Layout") { installLayoutOptions(this, pkg.classLoader, pkg.applicationInfo.sourceDir) }
                    // Both add the same page, so only one of them may run.
                    if (!ownsLibrary(this)) DiagnosticData.measure("Library") { installLibrary(this, pkg.classLoader, pkg.applicationInfo.sourceDir) }
                    DiagnosticData.measure("Launcher integrations") {
                        installAppFeatures(this, name, pkg.classLoader, pkg.applicationInfo.sourceDir)
                    }
                    if (FeatureAvailability.launcherMotion) {
                        DiagnosticData.measure("Motion") { installMotion(this, pkg.classLoader, pkg.applicationInfo.sourceDir) }
                    }
                    DiagnosticData.measure("Seraphim $name") { installSeraphim(this, name, process, pkg.classLoader, pkg.applicationInfo.sourceDir) }
                    return@onPackageReady
                }
                if (name != Hosts.System && name != LAUNCHER_PACKAGE && (name != Hosts.Ui || process == name) &&
                    Target.entries.any { name in it.names } && prepareHost(process, APP_GROUP)) {
                    Guard.host(pkg.applicationInfo)
                    DiagnosticData.measure(name) {
                        installAppFeatures(this, name, pkg.classLoader, pkg.applicationInfo.sourceDir)
                    }
                    DiagnosticData.measure("Seraphim $name") { installSeraphim(this, name, process, pkg.classLoader, pkg.applicationInfo.sourceDir) }
                } else if (name != Hosts.System && Target.entries.none { name in it.names } && prepareHost(process, null)) {
                    // An app that the user added to the scope for one of this fork's features.
                    DiagnosticData.measure("Seraphim $name") { installSeraphim(this, name, process, pkg.classLoader, pkg.applicationInfo.sourceDir) }
                }
            }
        }
    }

    override fun onHook() = Unit
}
