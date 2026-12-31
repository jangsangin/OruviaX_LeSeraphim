package com.mi.oruviax.seraphim

import android.content.SharedPreferences
import com.mi.oruviax.diagnostics.DiagnosticData
import com.mi.oruviax.diagnostics.FeatureProbe
import com.mi.oruviax.launcher.LAUNCHER_PACKAGE
import com.mi.oruviax.scopes.Hosts
import com.mi.oruviax.seraphim.compat.HookConfigSnapshot
import com.mi.oruviax.seraphim.compat.ModernHookRuntime
import com.mi.oruviax.seraphim.controlcentre.ControlCentreModule
import dev.glass.soundbar.SoundbarModule
import io.github.libxposed.api.XposedInterface

private val hosts = setOf(Hosts.Ui, Hosts.SafeCenter, Hosts.System, Hosts.Game, LAUNCHER_PACKAGE)

/** Entry for the features of this fork. Upstream code only calls this one function per host. */
internal fun installSeraphim(api: XposedInterface, host: String, loader: ClassLoader) {
    if (host !in hosts) return
    ModernHookRuntime.attach(api)
    if (host == Hosts.SafeCenter) {
        runCatching { SafeCenterAccessibilityGuard.hook(loader) }
            .onFailure { HookLog.w("A11yGuard", "SafeCenter accessibility warning hook unavailable", it) }
        return
    }
    val settings = ModernHookRuntime.remotePreferences(SERAPHIM_GROUP) ?: return
    DiagnosticData.track(SERAPHIM_GROUP, settings)
    if (host == Hosts.Ui) feature(SeraphimKeys.ControlCentre) { installControlCentre(loader, settings) }
    HookConfigSnapshot.attach(settings)
    // The glass engine reads its own switches, also later, so it is always offered its hosts.
    try {
        if (host == Hosts.System) SoundbarModule.installSystemServer(loader) else SoundbarModule.install(host, loader)
    } catch (failure: Throwable) {
        DiagnosticData.failure(SeraphimKeys.Glass.key, failure)
        HookLog.w("Seraphim", "Glass unavailable in $host", failure)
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
