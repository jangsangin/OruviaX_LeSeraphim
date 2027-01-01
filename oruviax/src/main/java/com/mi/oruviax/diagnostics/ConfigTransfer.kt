package com.mi.oruviax.diagnostics

import android.app.LocaleManager
import android.content.Context
import android.net.Uri
import android.util.AtomicFile
import com.mi.oruviax.launcher.LauncherStatus
import com.mi.oruviax.launcher.MonitorVisibility
import com.mi.oruviax.launcher.launcherController
import com.mi.oruviax.launcher.layout.LayoutUnlock
import com.mi.oruviax.launcher.pages.LeftScreen
import com.mi.oruviax.launcher.rootSettings
import com.mi.oruviax.scopes.appSettingsStore
import com.mi.oruviax.ui.selection
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

internal data class TransferResult(val skipped: Int, val applied: Int)

/** A reset is explicit. An old backup is merged and a native one replaces only its portable groups. */
internal fun transferTarget(
    current: ConfigGroups, plan: TransferPlan?, granted: Set<String>,
): Pair<ConfigGroups, TransferResult> {
    var skipped = 0
    var applied = 0
    val target = current.mapValues { (group, old) ->
        if (plan == null) return@mapValues emptyMap()
        val incoming = plan.groups[group] ?: return@mapValues old
        val result = old.toMutableMap()
        val candidates = if (plan.legacy) incoming.keys else old.keys + incoming.keys
        for (key in candidates) {
            if (!TransferCodec.portable(group, key)) continue
            val value = incoming[key]
            if (group in configGroups && !ConfigTools.allowed(group, key, granted)) {
                if (value != old[key]) skipped++
                continue
            }
            if (value == null) result.remove(key) else {
                result[key] = value
                applied++
            }
        }
        result
    }
    return target to TransferResult(skipped, applied)
}

/** Persist only the translated, validated preferences in private storage, never a picker URI. */
internal class StagedConfig(file: File) {
    private val storage = AtomicFile(file)
    fun count(): Int? = if (!storage.baseFile.isFile) null else runCatching {
        DataInputStream(storage.openRead()).use { it.readInt().also { n -> require(n >= 0) } }
    }.getOrNull()

    fun write(plan: TransferPlan) {
        val bytes = TransferCodec.encode(plan)
        val stream = storage.startWrite()
        try {
            DataOutputStream(stream).writeInt(plan.count)
            stream.write(bytes)
            storage.finishWrite(stream)
        } catch (error: Throwable) {
            storage.failWrite(stream)
            throw error
        }
    }

    fun read(): TransferPlan? {
        if (!storage.baseFile.isFile) return null
        return DataInputStream(storage.openRead()).use {
            val count = it.readInt()
            TransferCodec.read(it).also { next -> check(count == next.count) }
        }
    }

    fun clear() = storage.delete()
}

internal object ConfigTransfer {
    const val MIME = "application/json"
    val types get() = arrayOf(MIME, "text/*", "application/octet-stream")
    private val draftLock = Any()
    private fun draft(context: Context) = StagedConfig(File(context.noBackupFilesDir, "setup-config.pending"))

    fun staged(context: Context) = synchronized(draftLock) { draft(context).count() }
    fun discard(context: Context) = synchronized(draftLock) { draft(context).clear() }

    suspend fun load(context: Context, uri: Uri): TransferPlan = withContext(Dispatchers.IO) {
        require(uri.scheme == "content")
        checkNotNull(context.contentResolver.openInputStream(uri)).use(TransferCodec::read)
    }

    suspend fun stage(context: Context, uri: Uri): Int = withContext(Dispatchers.IO) {
        // Keep the language the user just selected in setup.
        val plan = load(context, uri).copy(language = null)
        if (plan.groups.isEmpty()) throw NoMatchingSettings()
        synchronized(draftLock) { draft(context).write(plan) }
        plan.count
    }

    suspend fun applyStaged(context: Context): Int = withContext(Dispatchers.IO) {
        val pending = draft(context)
        val plan = synchronized(draftLock) { pending.read() } ?: return@withContext 0
        val result = commit(context.applicationContext, plan)
        synchronized(draftLock) { if (pending.read() == plan) pending.clear() }
        result.skipped
    }

    private val groups get() = configGroups + LocalSettings.groups
    private fun read(context: Context, group: String): ConfigValues {
        if (group in configGroups) return ConfigTools.remote(context, group, includeCards = true)
        val raw = context.getSharedPreferences(group, Context.MODE_PRIVATE).all
        // Keep exact local values for rollback. Portable layouts strip folder labels only at export.
        return LocalSettings.capture(group, raw).mapValues { (key, _) -> checkNotNull(raw[key]) }
    }

    private fun snapshot(context: Context): ConfigGroups {
        val root = context.rootSettings
        if (context.appSettingsStore.state.value.saving ||
            context.launcherController.state.value.status == LauncherStatus.Saving ||
            root.layout.state.value.saving || root.left.state.value.saving || root.monitor.state.value.saving)
            throw ConfigChanged()
        return groups.associateWith { read(context, it) }
    }

    suspend fun export(context: Context, uri: Uri) = withContext(Dispatchers.IO) {
        require(uri.scheme == "content")
        val language = context.getSystemService(LocaleManager::class.java)?.selection()
        val plan = ConfigTools.locked {
            val values = snapshot(context.applicationContext).mapValues { (group, raw) ->
                if (group in configGroups) raw else LocalSettings.capture(group, raw)
            }
            TransferPlan(values, language = language)
        }
        val bytes = TransferCodec.encode(plan)
        checkNotNull(context.contentResolver.openOutputStream(uri, "wt")).use { it.write(bytes) }
    }

    private fun write(context: Context, group: String, old: ConfigValues, next: ConfigValues) {
        if (group in configGroups) return ConfigTools.write(context, group, old, next, includeCards = true)
        require(group in LocalSettings.groups)
        val prefs = context.getSharedPreferences(group, Context.MODE_PRIVATE)
        if (read(context, group) != old) throw ConfigChanged()
        val edit = prefs.edit()
        (old.keys - next.keys).forEach { edit.remove(it) }
        for ((key, value) in next) if (old[key] != value) when (value) {
            is Boolean -> edit.putBoolean(key, value)
            is Int -> edit.putInt(key, value)
            is Long -> edit.putLong(key, value)
            is Float -> edit.putFloat(key, value)
            is String -> edit.putString(key, value)
            is Set<*> -> edit.putStringSet(key, value.filterIsInstance<String>().toSet())
            else -> error("Unsupported local setting")
        }
        check(edit.commit())
    }

    private fun commit(context: Context, plan: TransferPlan?): TransferResult = ConfigTools.locked {
        val current = snapshot(context)
        val granted = ConfigTools.grantedPackages()
        val (target, result) = transferTarget(current, plan, granted)
        if (result.applied == 0 && result.skipped > 0 && plan?.language == null) throw ConfigScopeMissing()
        applyConfig(current, target, republish = false, read = { read(context, it) }) { group, before, next ->
            // Check grants on the forward write only. An earlier group may need to be restored
            // precisely because the granted set changed between two writes.
            if (plan != null && group in configGroups && next == target[group] && ConfigTools.grantedPackages() != granted)
                throw ConfigChanged()
            write(context, group, before, next)
        }
        for (group in configGroups) ConfigTools.confirmed(context, group, target.getValue(group), force = true)
        result
    }

    suspend fun restore(context: Context, plan: TransferPlan) = withContext(Dispatchers.IO) {
        commit(context.applicationContext, plan)
    }

    /** Only the confirmed Clear action resets device settings. No values from a file are used here. */
    suspend fun clear(context: Context): Boolean = withContext(Dispatchers.IO + NonCancellable) {
        val app = context.applicationContext
        commit(app, null)
        discard(app)
        val monitor = runCatching { MonitorVisibility.access(app, false) == false }.getOrDefault(false)
        val layout = runCatching { LayoutUnlock.access(app, false) == false }.getOrDefault(false)
        val left = runCatching { LeftScreen.access(app, LeftScreen.Default) == LeftScreen.Default }.getOrDefault(false)
        monitor && layout && left
    }
}
