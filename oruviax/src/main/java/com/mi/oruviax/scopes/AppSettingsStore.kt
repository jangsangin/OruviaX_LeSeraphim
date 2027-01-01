package com.mi.oruviax.scopes

import android.content.Context
import androidx.annotation.MainThread
import com.highcapable.yukihookapi.YukiHook
import com.highcapable.yukihookapi.hook.factory.preferences
import com.mi.oruviax.access.MODULE_API
import com.mi.oruviax.access.OruviaApplication
import com.mi.oruviax.diagnostics.ConfigTools
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal val Context.appSettingsStore get() = (applicationContext as OruviaApplication).scopedSettings

internal data class AppSettingsState(
    val options: Options = Options(),
    val packages: Set<String> = emptySet(),
    val loaded: Boolean = false,
    val connected: Boolean = false,
    val saving: Boolean = false,
    val failures: Int = 0,
) {
    fun editable(key: Option) = connected && key.needs.all { it.available(packages) }
}

private fun granted(): Set<String>? {
    if (!YukiHook.Status.isModuleActive || YukiHook.Status.Executor.apiVersion < MODULE_API) return null
    val scope = YukiHook.Module.scope
    if (!scope.isAvailable) return null
    val names = scope.packages.toSet()
    return if ("android" in names) names + Hosts.System else names
}

/** One writer for all pages, independent of Activity recreation. Never mirror defaults to
 * the system. Re-read the scope and the specific value before every remote commit. */
internal class AppSettingsStore(private val context: Context) {
    private val worker = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val current = MutableStateFlow(AppSettingsState())
    val state = current.asStateFlow()
    private var confirmed = AppSettingsState()
    private data class Change(
        val value: Int,
        val operator: OperatorConfig? = null,
        val sideKey: SideKeyConfig? = null,
        val texts: Map<TextOption, String> = emptyMap(),
    ) {
        fun matches(options: Options, key: Option) =
            options[key] == value &&
                (operator == null || operator == options.operator) &&
                (sideKey == null || sideKey == options.sideKey) &&
                texts.all { (text, chosen) -> options[text] == chosen }
    }
    private val pending = linkedMapOf<Option, Change>()
    private var recheck = false
    private var working = false
    private var generation = 0

    @MainThread fun refresh() {
        recheck = true
        drain()
    }

    @MainThread fun disconnected() {
        generation++
        recheck = false
        pending.clear()
        confirmed = AppSettingsState(loaded = true)
        current.value = confirmed
    }

    @MainThread fun change(key: Option, value: Int) {
        val previous = current.value
        if (!previous.editable(key) || previous.options[key] == key.normalize(value)) return
        if (key == Option.Density && value == 0) {
            pending.remove(Option.DensityValue)
            pending.remove(Option.DensityKeep)
        }
        pending[key] = Change(key.normalize(value), texts = pending[key]?.texts.orEmpty())
        publish()
        drain()
    }

    @MainThread fun changeOperator(update: (OperatorConfig) -> OperatorConfig) {
        // A callback may outlive its composition. Always merge it into the most recent queued edit.
        val state = current.value
        val next = update(state.options.operator)
        val key = Option.OperatorIdentity
        if (!state.editable(key) || next == state.options.operator || !next.sim1.valid || !next.sim2.valid) return
        pending[key] = Change(if (next.enabled) 1 else 0, operator = next)
        publish()
        drain()
    }

    @MainThread fun changeSideKey(next: SideKeyConfig) {
        val state = current.value
        val key = Option.SideKey
        val normalized = next.normalized()
        if (!state.editable(key) || normalized == state.options.sideKey) return
        pending[key] = Change(if (normalized.enabled) 1 else 0, sideKey = normalized)
        publish()
        drain()
    }

    /** The text is saved together with the switch it belongs to. */
    @MainThread fun changeText(text: TextOption, value: String) {
        val state = current.value
        val key = text.owner
        if (!state.editable(key) || !text.accepts(value) || state.options[text] == value) return
        pending[key] = Change(state.options[key], texts = pending[key]?.texts.orEmpty() + (text to value))
        publish()
        drain()
    }

    private fun publish() {
        var options = confirmed.options
        for ((key, change) in pending) options = when {
            change.operator != null -> options.withOperator(change.operator)
            change.sideKey != null -> options.withSideKey(change.sideKey)
            else -> change.texts.entries.fold(options.change(key, change.value)) { now, (text, value) -> now.change(text, value) }
        }
        current.value = confirmed.copy(options = options, saving = pending.isNotEmpty())
    }

    private fun drain() {
        if (working) return
        working = true
        worker.launch {
            try {
                while (recheck || pending.isNotEmpty()) {
                    val epoch = generation
                    val key = pending.keys.firstOrNull()
                    val desired = key?.let(pending::get)
                    val previous = confirmed
                    recheck = false
                    val next = try {
                        withContext(Dispatchers.IO) { ConfigTools.locked { readWrite(previous, key, desired) } }
                    } catch (cancel: CancellationException) {
                        throw cancel
                    } catch (_: Exception) { null } catch (_: LinkageError) { null }
                    if (epoch != generation) continue
                    val failed = key != null && desired != null && (next == null || !desired.matches(next.options, key))
                    if (next == null) pending.clear()
                    else if (key != null && pending[key] == desired) pending.remove(key)
                    confirmed = (next ?: previous.copy(connected = false, loaded = true, packages = emptySet()))
                        .copy(failures = previous.failures + if (failed) 1 else 0)
                    publish()
                }
            } finally { working = false }
        }
    }

    private fun readWrite(old: AppSettingsState, key: Option?, change: Change?): AppSettingsState? {
        val packages = granted() ?: return null
        val file = context.preferences(APP_GROUP)
        if (!file.isWritable) return null
        val values = file.all()
        if (!file.isWritable) return null
        ConfigTools.confirmed(context, APP_GROUP, values)
        val now = AppSettingsState(userOptions(context, values), packages, loaded = true, connected = true)
        if (key == null || change == null || !now.editable(key) || now.options[key] != old.options[key] ||
            change.matches(now.options, key)) return now
        val operator = change.operator
        val sideKey = change.sideKey
        if (operator != null && old.options.operator != now.options.operator) return now
        if (sideKey != null && old.options.sideKey != now.options.sideKey) return now
        if (change.texts.keys.any { old.options[it] != now.options[it] }) return now
        val desired = change.value
        val edit = file.edit()
        if (operator != null) {
            for ((field, value) in operator.values()) {
                when (value) {
                    is Boolean -> edit.putBoolean(field, value)
                    is String -> edit.putString(field, value)
                }
            }
            OperatorConfig.legacyKeys.forEach { edit.remove(it) }
        }
        if (sideKey != null) {
            for ((field, value) in sideKey.values()) {
                when (value) {
                    is Boolean -> edit.putBoolean(field, value)
                    is Int -> edit.putInt(field, value)
                    is String -> edit.putString(field, value)
                }
            }
        }
        for ((text, value) in change.texts) if (value.isEmpty()) edit.remove(text.key) else edit.putString(text.key, value)
        densityRequest(context, key)?.let { edit.putString(DENSITY_REQUEST, it) }
        if (key == Option.Density) {
            edit.remove(Option.DensityValue.key)
            edit.remove(Option.DensityKeep.key)
        }
        if (key == Option.EsimOverride) {
            if (desired == 1) edit.putBoolean(Option.EsimRegion.key, true) else edit.remove(Option.EsimRegion.key)
        }
        if (key == Option.SettingsPosition) edit.remove(LEGACY_SETTINGS_ENTRY)
        when {
            operator != null || sideKey != null -> Unit // Multi-field settings commit atomically.
            desired == key.default -> edit.remove(key.key)
            key.isInteger -> edit.putInt(key.key, desired)
            else -> edit.putBoolean(key.key, true)
        }
        val committed = edit.commit()
        if (!file.isWritable) return null
        val latest = file.all()
        val after = userOptions(context, latest)
        if (committed && change.matches(after, key) && file.isWritable)
            ConfigTools.confirmed(context, APP_GROUP, latest, force = true)
        if (!committed && change.matches(after, key)) return now
        return now.copy(options = after)
    }
}
