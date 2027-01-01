package com.mi.oruviax.diagnostics

import android.content.Context
import android.util.Log
import com.highcapable.yukihookapi.YukiHook
import com.highcapable.yukihookapi.hook.factory.preferences
import com.mi.oruviax.access.MODULE_API
import com.mi.oruviax.launcher.LAUNCHER_GROUP
import com.mi.oruviax.launcher.LAUNCHER_PACKAGE
import com.mi.oruviax.launcher.layout.APPLY_KEY
import com.mi.oruviax.launcher.layout.DesktopGrid
import com.mi.oruviax.launcher.layout.GRID_KEY
import com.mi.oruviax.launcher.layout.GridRequest
import com.mi.oruviax.scopes.APP_GROUP
import com.mi.oruviax.scopes.Hosts
import com.mi.oruviax.scopes.InstallerConfig
import com.mi.oruviax.scopes.AppMarketCleanupRules
import com.mi.oruviax.scopes.LEGACY_SETTINGS_ENTRY
import com.mi.oruviax.scopes.Option
import com.mi.oruviax.scopes.OperatorConfig
import com.mi.oruviax.scopes.SideKeyConfig
import com.mi.oruviax.seraphim.SERAPHIM_GROUP
import com.mi.oruviax.seraphim.SeraphimKeys
import com.mi.oruviax.scopes.WalletArtwork
import com.mi.oruviax.ui.systemui.UiCatalog
import java.io.File
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject

internal data class ConfigReport(
    val remote: ConfigGroups?,
    val local: ConfigGroups?,
    val timestamps: Map<String, Long>,
    val snapshots: List<ConfigSnapshot>,
    val receipts: Map<String, Map<String, String>> = emptyMap(),
)

internal class ConfigScopeMissing : Exception()
internal class ConfigCopyFailed : Exception()

internal object ConfigTools {
    // The normal settings stores use this same lock around a remote read/modify/commit.
    fun <T> locked(action: () -> T): T = synchronized(this, action)

    fun receipt(group: String, values: Map<String, *>): String =
        runCatching { ConfigValuesPolicy.receipt(group, values) }.getOrDefault("invalid")

    private fun archive(context: Context) = ConfigArchive(File(context.noBackupFilesDir, "config-snapshots"))
    private fun copies(context: Context) = context.getSharedPreferences("config_confirmed", Context.MODE_PRIVATE)

    // A foreground read can establish a baseline once. Only a successful, verified
    // user change or explicit sync is allowed to replace an existing baseline.
    fun confirmed(context: Context, group: String, values: Map<String, *>, force: Boolean = false): Unit = locked {
        try {
            val prefs = copies(context)
            if (force || !prefs.contains(group)) {
                val filtered = ConfigValuesPolicy.capture(group, values)
                prefs.edit().putString(group, ConfigCodec.encode(filtered).toString())
                    .putLong("time.$group", System.currentTimeMillis()).apply()
            }
        } catch (error: Exception) {
            // Diagnostics must never fail a normal feature edit.
            Log.w("ConfigTools", "Could not record the confirmed configuration", error)
        }
    }

    private fun local(context: Context): ConfigGroups? = runCatching {
        val prefs = copies(context)
        configGroups.associateWith { group ->
            val text = prefs.getString(group, null) ?: return null
            ConfigCodec.decode(group, Json.parseToJsonElement(text).jsonObject)
        }
    }.getOrNull()

    private fun scopedValues(group: String, raw: Map<String, *>, includeCards: Boolean): ConfigValues {
        val captured = ConfigValuesPolicy.capture(group, raw)
        if (!includeCards || group != APP_GROUP) return captured
        return captured + WalletArtwork.read(raw).mapValues { it.value.encode() }
    }

    internal fun remote(context: Context, group: String, includeCards: Boolean = false): ConfigValues {
        require(group in configGroups)
        check(YukiHook.Status.isModuleActive && YukiHook.Status.Executor.apiVersion >= MODULE_API)
        check(YukiHook.Module.scope.isAvailable)
        val prefs = context.preferences(group)
        check(prefs.isWritable)
        val values = prefs.all()
        check(prefs.isWritable)
        return scopedValues(group, values, includeCards)
    }

    private fun readAll(context: Context) = configGroups.associateWith { remote(context, it) }

    fun live(context: Context): ConfigGroups? = locked { runCatching { readAll(context) }.getOrNull() }

    fun export(context: Context): String = locked {
        runCatching { ConfigCodec.document(readAll(context), backup = false, redact = true) }
            .getOrDefault("""{"available":false}""")
    }

    fun report(context: Context): ConfigReport = locked {
        val current = runCatching { readAll(context) }.getOrNull()
        current?.forEach { (group, values) -> confirmed(context, group, values) }
        val prefs = copies(context)
        ConfigReport(current, local(context), configGroups.associateWith { prefs.getLong("time.$it", 0) },
            archive(context).list())
    }

    fun save(context: Context) = locked { archive(context).save(readAll(context), backup = false) }
    fun delete(context: Context, id: Long) = locked { archive(context).delete(id) }

    internal fun grantedPackages(): Set<String> {
        val scope = YukiHook.Module.scope
        check(scope.isAvailable)
        return scope.packages.toSet().let { if ("android" in it) it + Hosts.System else it }
    }

    internal fun allowed(group: String, name: String, granted: Set<String>): Boolean {
        if (group == LAUNCHER_GROUP) return LAUNCHER_PACKAGE in granted
        if (group == SERAPHIM_GROUP) return SeraphimKeys.all[name]?.host in granted
        if (group != APP_GROUP) return false
        UiCatalog.fields[name]?.let { return it.granted(granted) }
        val key = when {
            name == LEGACY_SETTINGS_ENTRY -> Option.SettingsPosition
            name == AppMarketCleanupRules.LEGACY_ALL_KEY -> Option.AppMarketMine
            OperatorConfig.owns(name) -> Option.OperatorIdentity
            SideKeyConfig.owns(name) -> Option.SideKey
            InstallerConfig.owns(name) -> Option.InstallerRedirect
            else -> Option.entries.firstOrNull { it.key == name } ?: return false
        }
        return key.needs.all { it.available(granted) }
    }

    private fun verifyScope(current: ConfigGroups, target: ConfigGroups) {
        val granted = grantedPackages()
        for (change in configDifferences(current, target)) {
            if (!allowed(change.group, change.key, granted)) throw ConfigScopeMissing()
        }
    }

    internal fun write(context: Context, group: String, old: ConfigValues, next: ConfigValues, includeCards: Boolean = false) {
        require(group in configGroups)
        val prefs = context.preferences(group)
        check(prefs.isWritable)
        val raw = prefs.all()
        if (scopedValues(group, raw, includeCards) != old) throw ConfigChanged()
        if (group == LAUNCHER_GROUP && old[GRID_KEY] != next[GRID_KEY]) {
            // A pending command can become valid again if its old grid is restored.
            val command = GridRequest.read(raw[APPLY_KEY], DesktopGrid.decode(next[GRID_KEY]))
            if (command?.current(System.currentTimeMillis()) == true) throw ConfigChanged()
        }
        val edit = prefs.edit()
        (old.keys - next.keys).forEach { edit.remove(it) }
        for ((key, value) in next) {
            if (old != next && old[key] == value) continue
            when (value) {
                is Boolean -> edit.putBoolean(key, value)
                is Int -> edit.putInt(key, value)
                is Float -> edit.putFloat(key, value)
                is Long -> edit.putLong(key, value)
                is String -> edit.putString(key, value)
                is Set<*> -> edit.putStringSet(key, value.filterIsInstance<String>().toSet())
                else -> error("Unsupported configuration value")
            }
        }
        check(prefs.isWritable && edit.commit() && prefs.isWritable)
    }

    fun restore(context: Context, expected: ConfigReport, snapshot: ConfigSnapshot?) = locked {
        val current = readAll(context)
        if (expected.remote != current) throw ConfigChanged()
        val files = archive(context)
        val desired = if (snapshot != null) {
            if (snapshot !in files.list()) throw ConfigChanged()
            checkNotNull(snapshot.values)
        } else {
            if (local(context) != expected.local) throw ConfigChanged()
            checkNotNull(expected.local)
        }
        verifyScope(current, desired)
        if (current != desired) files.save(current, backup = true)
        commit(context, current, desired, republish = false)
    }

    /** Adds the settings of an ONextBox backup to the current ones, which stay available as a snapshot. */
    fun import(context: Context, text: String) = locked {
        val current = readAll(context)
        val found = ONextBoxBackup.read(text)
        archive(context).save(current, backup = true)
        commit(context, current, configGroups.associateWith { (current.getValue(it) + found.getValue(it)).toSortedMap() }, republish = false)
    }

    fun resync(context: Context, expected: ConfigReport) = locked {
        val current = readAll(context)
        if (current != expected.remote || local(context) != expected.local) throw ConfigChanged()
        // The device is authoritative. Preserve a divergent copy before accepting it.
        if (expected.local != null && expected.local != current) archive(context).save(expected.local, backup = true)
        commit(context, current, current, republish = true)
    }

    private fun commit(context: Context, current: ConfigGroups, desired: ConfigGroups, republish: Boolean) {
        applyConfig(current, desired, republish, { remote(context, it) }) { group, old, next ->
            write(context, group, old, next)
        }
        val edit = copies(context).edit()
        val now = System.currentTimeMillis()
        desired.forEach { (group, values) ->
            edit.putString(group, ConfigCodec.encode(values).toString()).putLong("time.$group", now)
        }
        if (!edit.commit() || local(context) != desired) throw ConfigCopyFailed()
    }
}
