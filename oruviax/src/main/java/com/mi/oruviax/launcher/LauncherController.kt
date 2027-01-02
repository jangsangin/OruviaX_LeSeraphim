package com.mi.oruviax.launcher

import android.content.Context
import android.content.pm.PackageManager
import android.util.Log
import androidx.annotation.MainThread
import com.highcapable.yukihookapi.YukiHook
import com.highcapable.yukihookapi.hook.factory.preferences
import com.mi.oruviax.access.MODULE_API
import com.mi.oruviax.access.OruviaApplication
import com.mi.oruviax.diagnostics.ConfigTools
import com.mi.oruviax.launcher.icons.IconOption
import com.mi.oruviax.launcher.icons.IconSettings
import com.mi.oruviax.launcher.layout.LayoutSettings
import com.mi.oruviax.launcher.motion.MotionSettings
import com.mi.oruviax.launcher.recents.RecentSettings
import com.mi.oruviax.seraphim.SERAPHIM_GROUP
import com.mi.oruviax.seraphim.SeraphimKeys
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal const val LAUNCHER_PACKAGE = "com.android.launcher"
internal const val LAUNCHER_GROUP = "oruvia_launcher"
internal const val DISSOLVE_KEY = "folder_dissolve"
internal const val LIBRARY_KEY = "launcher_rightmost_categories"

internal enum class LauncherStatus { Checking, Unavailable, Unsupported, ScopeMissing, Ready, Saving, Failed }
internal data class LauncherState(
    val status: LauncherStatus = LauncherStatus.Checking,
    val enabled: Boolean = false,
    val recent: RecentSettings = RecentSettings(),
    val supportsDissolve: Boolean = true,
    val icons: IconSettings = IconSettings(),
    val layout: LayoutSettings = LayoutSettings(),
    val library: Boolean = false,
    val motion: MotionSettings = MotionSettings(),
    val supportsFullPage: Boolean = true,
) {
    val editable get() = status == LauncherStatus.Ready || status == LauncherStatus.Saving
}

internal sealed interface LauncherChange {
    data class Motion(val before: MotionSettings, val after: MotionSettings) : LauncherChange
    data class Folder(val enabled: Boolean) : LauncherChange
    data class Library(val before: Boolean, val enabled: Boolean) : LauncherChange
    data class Icons(val before: IconSettings, val after: IconSettings) : LauncherChange
    data class Layout(val before: LayoutSettings, val after: LayoutSettings) : LauncherChange
    data class Recents(val before: RecentSettings, val after: RecentSettings) : LauncherChange
}

internal val Context.launcherController get() = (applicationContext as OruviaApplication).launcherSettings

/** The activated UI may prefetch this group. Never initialize it from boot or mirror defaults. */
internal fun launcherSettings(context: Context): LauncherController {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    return LauncherController(scope) { requested ->
        withContext(Dispatchers.IO) { launcherPreferences(context, requested) }
    }
}

/** The fork's free folder gave way to upstream's full page folders. Whoever had it on keeps it on, once. */
private fun adoptFreeFolder(context: Context) {
    val old = context.preferences(SERAPHIM_GROUP)
    val key = SeraphimKeys.FreeFolder.key
    if (!old.isWritable || !old.getBoolean(key, false)) return
    val prefs = context.preferences(LAUNCHER_GROUP)
    val option = IconOption.FullPageFolders.key
    if (!prefs.getBoolean(option, false) && !prefs.edit().putBoolean(option, true).commit()) return
    if (!old.edit().remove(key).commit()) return
    ConfigTools.confirmed(context, LAUNCHER_GROUP, prefs.all(), force = true)
    ConfigTools.confirmed(context, SERAPHIM_GROUP, old.all(), force = true)
}

private fun launcherPreferences(context: Context, requested: LauncherChange?): LauncherState =
    ConfigTools.locked {
        val version = try {
            context.packageManager.getPackageInfo(LAUNCHER_PACKAGE, PackageManager.PackageInfoFlags.of(0)).versionName
        } catch (_: PackageManager.NameNotFoundException) { null }
        val major = version?.substringBefore('.')?.toIntOrNull()
        if (major == null || major !in 15..17) return@locked LauncherState(LauncherStatus.Unsupported)
        if (!YukiHook.Status.isModuleActive || YukiHook.Status.Executor.apiVersion < MODULE_API)
            return@locked LauncherState(LauncherStatus.Unavailable)
        val scope = YukiHook.Module.scope
        if (!scope.isAvailable) return@locked LauncherState(LauncherStatus.Unavailable)
        val packages = scope.packages
        if (LAUNCHER_PACKAGE !in packages)
            return@locked LauncherState(LauncherStatus.ScopeMissing)
        val prefs = context.preferences(LAUNCHER_GROUP)
        if (!prefs.isWritable) return@locked LauncherState(LauncherStatus.Unavailable)
        if (major == 17) adoptFreeFolder(context)
        val values = prefs.all()
        if (!prefs.isWritable) return@locked LauncherState(LauncherStatus.Unavailable)
        val recent = RecentSettings.read(values)
        val canDissolve = major == 17
        val icons = IconSettings.read(values)
        val layout = LayoutSettings.read(values)
        val current = LauncherState(LauncherStatus.Ready, values[DISSOLVE_KEY] == true, recent, canDissolve,
            icons, layout, values[LIBRARY_KEY] == true, MotionSettings.read(values), supportsFullPage = major == 17)
        if (requested == null) {
            ConfigTools.confirmed(context, LAUNCHER_GROUP, values)
            return@locked current
        }
        fun <T> commit(actual: T, before: T, after: T, read: () -> T,
                       write: (T, T, Boolean) -> Boolean, publish: (T) -> LauncherState): LauncherState {
            if (after == actual) return current
            if (before != actual || !prefs.isWritable) return current.copy(status = LauncherStatus.Failed)
            val saved = runCatching {
                write(after, actual, true) && prefs.isWritable && read() == after
            }.getOrDefault(false)
            if (saved) {
                ConfigTools.confirmed(context, LAUNCHER_GROUP, prefs.all(), force = true)
                return publish(after)
            }
            // Roll back a failed local cache update, never a newer remote edit.
            if (prefs.isWritable && read() == after && !write(actual, after, false)) {
                Log.w("OruviaX-Launcher", "Preference rollback failed; re-reading the current value")
            }
            return publish(read()).copy(status = LauncherStatus.Failed)
        }
        if (requested is LauncherChange.Motion) return@locked commit(current.motion, requested.before, requested.after,
            { MotionSettings.read(prefs.all()) }, { next, old, _ -> next.writeChanges(old, prefs.edit()) },
            { current.copy(motion = it) })
        if (requested is LauncherChange.Library) return@locked commit(current.library, requested.before, requested.enabled,
            { prefs.all()[LIBRARY_KEY] == true }, { next, _, _ ->
                val edit = prefs.edit()
                if (next) edit.putBoolean(LIBRARY_KEY, true) else edit.remove(LIBRARY_KEY)
                edit.commit()
            }, { current.copy(library = it) })
        if (requested is LauncherChange.Icons) return@locked commit(icons, requested.before, requested.after,
            { IconSettings.read(prefs.all()) }, { next, old, _ -> next.writeChanges(old, prefs.edit()) },
            { current.copy(icons = it) })
        if (requested is LauncherChange.Recents) return@locked commit(recent, requested.before, requested.after,
            { RecentSettings.read(prefs.all()) }, { next, old, _ -> next.writeChanges(old, prefs.edit()) },
            { current.copy(recent = it) })
        if (requested is LauncherChange.Layout) return@locked commit(layout, requested.before, requested.after,
            { LayoutSettings.read(prefs.all()) }, { next, old, request -> next.writeChanges(old, prefs.edit(), request) },
            { current.copy(layout = it) })
        val target = (requested as? LauncherChange.Folder)?.enabled?.takeIf { canDissolve }
        val result = accessLauncherSetting(target, read = {
            check(prefs.isWritable)
            prefs.getBoolean(DISSOLVE_KEY, false)
        }, write = { enabled ->
            if (!prefs.isWritable) false
            else {
                val edit = prefs.edit()
                if (enabled) edit.putBoolean(DISSOLVE_KEY, true) else edit.remove(DISSOLVE_KEY)
                edit.commit()
            }
        }).copy(recent = recent, supportsDissolve = canDissolve, icons = icons, layout = layout,
            library = current.library, motion = current.motion)
        if (target != null && target != current.enabled && result.status == LauncherStatus.Ready)
            ConfigTools.confirmed(context, LAUNCHER_GROUP, prefs.all(), force = true)
        result
    }

internal fun accessLauncherSetting(requested: Boolean?, read: () -> Boolean, write: (Boolean) -> Boolean): LauncherState {
    val previous = read()
    if (requested == null || requested == previous) return LauncherState(LauncherStatus.Ready, previous)
    // A failed RemotePreferences commit may already have changed its in-process cache.
    if (write(requested) && read() == requested) return LauncherState(LauncherStatus.Ready, requested)
    val restored = write(previous)
    return LauncherState(LauncherStatus.Failed, restored && previous)
}

/** Publish edits immediately. Serialize the private preference writes and publish only the
 * last acknowledgement, so an older commit cannot reset an in-flight switch or slider. */
internal class LauncherController(
    private val scope: CoroutineScope,
    private val access: suspend (LauncherChange?) -> LauncherState,
) {
    private val current = MutableStateFlow(LauncherState())
    val state = current.asStateFlow()
    private val pending = ArrayDeque<LauncherChange>()
    private var busy = false
    private var refreshPending = false
    private var connection = 0

    @MainThread fun frameworkUnavailable() {
        connection++
        pending.clear()
        refreshPending = false
        current.value = LauncherState(LauncherStatus.Unavailable)
    }

    /** A page or restart can share the foreground read, including while it is still in flight. */
    @MainThread fun ensureLoaded() {
        if (!busy && !current.value.editable) refresh()
    }

    @MainThread fun refresh() {
        refreshPending = true
        if (!current.value.editable) current.value = current.value.copy(status = LauncherStatus.Checking)
        drain()
    }

    @MainThread fun setEnabled(enabled: Boolean) {
        val state = current.value
        if (!state.editable || !state.supportsDissolve || enabled == state.enabled) return
        enqueue(LauncherChange.Folder(enabled), state.copy(enabled = enabled))
    }

    @MainThread fun updateMotion(edit: (MotionSettings) -> MotionSettings) {
        val state = current.value
        if (!state.editable) return
        val next = edit(state.motion)
        if (next != state.motion) enqueue(LauncherChange.Motion(state.motion, next), state.copy(motion = next))
    }

    @MainThread fun setLibrary(enabled: Boolean) {
        val state = current.value
        if (state.editable && state.library != enabled)
            enqueue(LauncherChange.Library(state.library, enabled), state.copy(library = enabled))
    }

    @MainThread fun updateRecent(edit: (RecentSettings) -> RecentSettings) {
        val state = current.value
        if (!state.editable) return
        val after = edit(state.recent)
        if (after == state.recent) return
        enqueue(LauncherChange.Recents(state.recent, after), state.copy(recent = after))
    }

    @MainThread fun updateIcons(edit: (IconSettings) -> IconSettings) {
        val state = current.value
        if (!state.editable) return
        val after = edit(state.icons)
        if (after == state.icons) return
        enqueue(LauncherChange.Icons(state.icons, after), state.copy(icons = after))
    }

    @MainThread fun updateLayout(edit: (LayoutSettings) -> LayoutSettings) {
        val state = current.value
        if (!state.editable) return
        val next = edit(state.layout)
        if (next != state.layout) enqueue(LauncherChange.Layout(state.layout, next), state.copy(layout = next))
    }

    private fun enqueue(change: LauncherChange, next: LauncherState) {
        val previous = current.value
        pending.addLast(change)
        current.value = next.copy(status = LauncherStatus.Saving)
        drain(previous)
    }

    private fun drain(previous: LauncherState = current.value) {
        if (busy) return
        busy = true
        val startedOn = connection
        scope.launch {
            var confirmed = previous
            try {
                while (pending.isNotEmpty() || refreshPending) {
                    val request = pending.removeFirstOrNull()
                    if (request == null) refreshPending = false
                    confirmed = access(request)
                    if (startedOn != connection || confirmed.status != LauncherStatus.Ready) break
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                confirmed = confirmed.copy(status = LauncherStatus.Failed)
            } catch (_: LinkageError) {
                confirmed = confirmed.copy(status = LauncherStatus.Unavailable)
            } finally {
                // Later requests depend on earlier snapshots, so a failure rolls back the queue.
                pending.clear()
                busy = false
                if (startedOn != connection) {
                    // Ignore late replies from a dead service. A reconnect may already be waiting.
                    if (refreshPending) drain()
                } else {
                    refreshPending = false
                    current.value = confirmed
                }
            }
        }
    }
}
