package com.mi.oruviax.scopes

import android.content.ComponentName
import android.content.Context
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

// Only these applications can be restarted or re-optimized. Never include System UI or system_server.
internal val scopedAppPackages = setOf(Target.Desktop, Target.Phone, Target.Payment, Target.Theme, Target.Share,
    Target.Clones, Target.Battery, Target.Updater, Target.Traffic, Target.Weather,
    Target.Picker, Target.Shot, Target.Recorder, Target.Sidebar, Target.Aod,
    Target.Game, Target.Wallpapers, Target.Engineer, Target.Pictorial, Target.QuickApp, Target.Translation, Target.FileManager,
    Target.Gallery, Target.Market, Target.AppDetail, Target.Google).flatMap { it.names.toList() }.toSet()

internal fun restartProcess(pkg: String, declared: String?, healthActivity: String?): String? = when {
    pkg !in scopedAppPackages -> null
    pkg == Hosts.Battery && declared == Hosts.SharedPower -> Hosts.BatteryUi.takeIf { it == healthActivity }
    declared == pkg -> pkg
    else -> null
}

internal suspend fun scopedApps(
    context: Context,
    onlyPackage: String? = null,
    select: (pkg: String, process: String?) -> String?,
): Set<String> = withContext(Dispatchers.IO) {
    try {
        val users = context.getSystemService(UserManager::class.java)
        val module = YukiHook.Module.scope
        if (!context.activation.completed || !context.activation.access.snapshot.value.ready || users == null ||
            users.isProfile || !users.isUserForeground || !module.isAvailable) return@withContext emptySet<String>()
        val granted = module.packages
        scopedAppPackages.mapNotNullTo(mutableSetOf()) { pkg ->
            if ((onlyPackage != null && pkg != onlyPackage) || pkg !in granted) return@mapNotNullTo null
            runCatching {
                val app = context.packageManager.getApplicationInfo(pkg, 0)
                if (!app.enabled || app.packageName != pkg) return@runCatching null
                select(pkg, app.processName)
            }.getOrNull()
        }
    } catch (cancel: CancellationException) { throw cancel }
    catch (_: Exception) { emptySet() }
    catch (_: LinkageError) { emptySet() }
}

internal suspend fun restartableProcesses(context: Context) = scopedApps(context) { pkg, process ->
    val ui = if (pkg == Hosts.Battery && process == Hosts.SharedPower) {
        val activity = ComponentName(pkg, POWER_UI + "BatteryHealthActivity")
        context.packageManager.getActivityInfo(activity, 0).processName
    } else null
    restartProcess(pkg, process, ui)
}

// Never force-stop a package in the persistent shared power process. A missing
// UI process already satisfies the request. Recheck its UID and full name.
private fun stopBatteryUi(): String {
    val ui = Hosts.BatteryUi
    return "(p=\$(/system/bin/pidof -s $ui) || exit 0; " +
        "set -- \$(/system/bin/ps -p \"\$p\" -o UID=,NAME=); " +
        "[ \"\$1\" = 1000 ] && [ \"\$2\" = $ui ] && kill -TERM \"\$p\")"
}

internal suspend fun restartSelected(context: Context, requested: List<String>): Boolean {
    if (requested.isEmpty()) return false
    if (requested.any { it != LAUNCHER_PACKAGE }) context.appSettingsStore.state.first { !it.saving }
    val allowed = restartableProcesses(context)
    if (!allowed.containsAll(requested)) return false
    val apps = allowed.filter { it != LAUNCHER_PACKAGE && it in requested }
    val success = apps.isEmpty() || runInterruptible(Dispatchers.IO) {
        // Interpolate only compile-time package names from the closed application list.
        val commands = apps.joinToString(" && ") {
            if (it == Hosts.BatteryUi) stopBatteryUi() else "/system/bin/cmd activity force-stop --user current $it"
        }
        try {
            val process = ProcessBuilder("su", "-c", "[ \"$(/system/bin/id -u)\" = 0 ] && $commands").start()
            try {
                process.outputStream.close()
                process.waitFor(45, TimeUnit.SECONDS) && process.exitValue() == 0
            } finally {
                if (process.isAlive) process.destroyForcibly()
                process.inputStream.close()
                process.errorStream.close()
            }
        } catch (_: java.io.IOException) { false }
    }
    return success && (LAUNCHER_PACKAGE !in requested || restartLauncher(context))
}
