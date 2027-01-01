package com.mi.oruviax.scopes

import android.content.ComponentName
import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.UserManager
import com.highcapable.yukihookapi.YukiHook
import com.mi.oruviax.access.activation
import com.mi.oruviax.launcher.LAUNCHER_PACKAGE
import com.mi.oruviax.launcher.restartLauncher
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext

// This allowlist is independent of the page layout. Framework, System UI, telephony and the
// persistent power process are never ordinary app targets, even if a page uses their hooks.
internal val scopedAppPackages = setOf(Target.Desktop, Target.Settings, Target.Permission, Target.SafeCenter, Target.Controller,
    Target.Phone, Target.Payment, Target.Theme, Target.Share,
    Target.Clones, Target.Battery, Target.Updater, Target.SystemFiles, Target.Traffic, Target.Weather,
    Target.Picker, Target.Shot, Target.Recorder, Target.Sidebar, Target.Aod, Target.Cloud,
    Target.Game, Target.Wallpapers, Target.ColorEngine, Target.Engineer, Target.Pictorial,
    Target.QuickApp, Target.AssistantScreen, Target.Translation, Target.FileManager, Target.Esim,
    Target.AppDetail, Target.Stdsp, Target.PackageInstaller, Target.AppMarket, Target.GoogleApp,
    Target.Browser, Target.Keyboard, Target.Wallet, Target.Gallery)
    .flatMap { it.names.toList() }.toSet()

internal val scopedApkPackages = scopedAppPackages + Hosts.Ui

internal fun systemUiOwner(pkg: String, process: String?, flags: Int, uid: Int, systemUser: Boolean): Boolean =
    systemUser && pkg == Hosts.Ui && process == Hosts.Ui &&
        flags and ApplicationInfo.FLAG_SYSTEM != 0 && flags and ApplicationInfo.FLAG_PERSISTENT != 0 &&
        uid in android.os.Process.FIRST_APPLICATION_UID..android.os.Process.LAST_APPLICATION_UID

internal fun restartProcess(pkg: String, declared: String?, healthActivity: String?, persistent: Boolean = false): String? = when {
    pkg !in scopedAppPackages -> null
    pkg == Hosts.Battery && declared == Hosts.SharedPower -> Hosts.BatteryUi.takeIf { it == healthActivity }
    !persistent && declared == pkg -> pkg
    else -> null
}

internal suspend fun <T : Any> scopedApps(
    context: Context,
    onlyPackage: String? = null,
    includeSystemUi: Boolean = false,
    select: (pkg: String, app: ApplicationInfo) -> T?,
): Set<T> = withContext(Dispatchers.IO) {
    try {
        val users = context.getSystemService(UserManager::class.java)
        val module = YukiHook.Module.scope
        if (!context.activation.completed || !context.activation.access.snapshot.value.ready || users == null ||
            users.isProfile || !users.isUserForeground || !module.isAvailable) return@withContext emptySet<T>()
        val granted = module.packages
        val packages = if (includeSystemUi) scopedApkPackages else scopedAppPackages
        packages.mapNotNullTo(mutableSetOf()) { pkg ->
            if ((onlyPackage != null && pkg != onlyPackage) || pkg !in granted) return@mapNotNullTo null
            runCatching {
                val app = context.packageManager.getApplicationInfo(pkg, 0)
                if (!app.enabled || app.packageName != pkg) return@runCatching null
                if (pkg == Hosts.Ui && !systemUiOwner(pkg, app.processName, app.flags, app.uid, users.isSystemUser)) {
                    return@runCatching null
                }
                select(pkg, app)
            }.getOrNull()
        }
    } catch (cancel: CancellationException) { throw cancel }
    catch (_: Exception) { emptySet() }
    catch (_: LinkageError) { emptySet() }
}

internal suspend fun restartableProcesses(context: Context, includeSystemUi: Boolean = false) =
    scopedApps(context, includeSystemUi = includeSystemUi) { pkg, app ->
        if (pkg == Hosts.Ui) return@scopedApps Hosts.Ui
        val process = app.processName
        val ui = if (pkg == Hosts.Battery && process == Hosts.SharedPower) {
            val activity = ComponentName(pkg, POWER_UI + "BatteryHealthActivity")
            context.packageManager.getActivityInfo(activity, 0).processName
        } else null
        restartProcess(pkg, process, ui, app.flags and ApplicationInfo.FLAG_PERSISTENT != 0)
    }

// Never force-stop a package in the persistent shared power process. A missing
// UI process already satisfies the request. Recheck its UID and full name.
private fun stopBatteryUi(): String {
    val ui = Hosts.BatteryUi
    return "(p=\$(/system/bin/pidof -s $ui) || exit 0; " +
        "set -- \$(/system/bin/ps -p \"\$p\" -o UID=,NAME=); " +
        "[ \"\$1\" = 1000 ] && [ \"\$2\" = $ui ] && kill -TERM \"\$p\")"
}

// SystemUI is persistent. A package force-stop would interfere with Android's normal
// restart. Only signal a single matching app process and wait for its replacement.
internal fun systemUiRestartCommand(uid: Int): String {
    require(uid in android.os.Process.FIRST_APPLICATION_UID..android.os.Process.LAST_APPLICATION_UID)
    val pkg = Hosts.Ui
    return "checked_pid() { " +
        "set -- \$(/system/bin/pidof $pkg); [ \"\$#\" = 1 ] && [ \"\$1\" -gt 1 ] || return 1; " +
        "candidate=\$1; set -- \$(/system/bin/ps -p \"\$candidate\" -o UID=,PID=,NAME=); " +
        "[ \"\$#\" = 3 ] && [ \"\$1\" = $uid ] && [ \"\$2\" = \"\$candidate\" ] && [ \"\$3\" = $pkg ] && echo \"\$2\"; " +
        "}; old=\$(checked_pid) || exit 1; /system/bin/kill -TERM \"\$old\" || exit 1; " +
        "for attempt in 1 2 3 4 5 6 7 8 9 10; do /system/bin/sleep 1; " +
        "new=\$(checked_pid) && [ \"\$new\" != \"\$old\" ] && exit 0; done; exit 1"
}

internal suspend fun restartSelected(
    context: Context, requested: List<String>, systemUiConfirmed: Boolean = false,
): Boolean {
    val restartUi = Hosts.Ui in requested
    if (requested.isEmpty() || (restartUi && !systemUiConfirmed)) return false
    if (requested.any { it != LAUNCHER_PACKAGE }) context.appSettingsStore.state.first { !it.saving }
    val allowed = restartableProcesses(context, includeSystemUi = restartUi)
    if (!allowed.containsAll(requested)) return false
    val apps = allowed.filter { it != LAUNCHER_PACKAGE && it != Hosts.Ui && it in requested }
    val commands = apps.joinToString(" && ") {
        if (it == Hosts.BatteryUi) stopBatteryUi() else "/system/bin/cmd activity force-stop --user current $it"
    }
    if (commands.isNotEmpty() && !runRestartCommand(commands)) return false
    if (LAUNCHER_PACKAGE in requested && !restartLauncher(context)) return false
    if (!restartUi) return true

    // Recheck the owner and the grant after other apps have finished restarting.
    val uid = scopedApps(context, Hosts.Ui, includeSystemUi = true) { _, app -> app.uid }
        .singleOrNull() ?: return false
    return runRestartCommand(systemUiRestartCommand(uid))
}

private suspend fun runRestartCommand(commands: String) = runInterruptible(Dispatchers.IO) {
    try {
        val process = ProcessBuilder("su", "-c", "[ \"$(/system/bin/id -u)\" = 0 ] || exit 1; $commands").start()
        try {
            process.outputStream.close()
            process.waitFor(45, TimeUnit.SECONDS) && process.exitValue() == 0
        } finally {
            if (process.isAlive) process.destroyForcibly()
            process.inputStream.close()
            process.errorStream.close()
        }
    } catch (_: java.io.IOException) {
        false
    } catch (_: SecurityException) {
        false
    }
}
