package com.mi.oruviax.seraphim

import android.content.Context
import androidx.annotation.MainThread
import com.highcapable.yukihookapi.YukiHook
import com.highcapable.yukihookapi.hook.factory.preferences
import com.mi.oruviax.access.MODULE_API
import com.mi.oruviax.access.OruviaApplication
import com.mi.oruviax.diagnostics.ConfigTools
import com.mi.oruviax.scopes.describe
import com.mi.oruviax.scopes.scopeProblem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal val Context.seraphimStore get() = (applicationContext as OruviaApplication).seraphimSettings

internal data class SeraphimState(
    val values: Map<String, Any?> = emptyMap(),
    val packages: Set<String> = emptySet(),
    val loaded: Boolean = false,
    val connected: Boolean = false,
    val saving: Boolean = false,
    val failures: Int = 0,
) {
    operator fun <T : Any> get(key: SeraphimKey<T>): T = key.read(values)
    fun editable(host: String) = connected && host in packages
    /** Null while the rows of [host] can be changed. */
    fun unavailable(context: Context, host: String) = scopeProblem(connected, packages, listOf(listOf(host)))?.describe(context)
}

/** Same rules as AppSettingsStore: one writer for all pages, and only the framework's copy counts. */
internal class SeraphimStore(private val context: Context) {
    private val worker = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val current = MutableStateFlow(SeraphimState())
    val state = current.asStateFlow()
    private var confirmed = SeraphimState()
    private val pending = linkedMapOf<String, Any?>()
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
        confirmed = SeraphimState(loaded = true, failures = confirmed.failures)
        current.value = confirmed
    }

    @MainThread fun <T : Any> change(key: SeraphimKey<T>, value: T) {
        if (!current.value.connected || key.accept(value) == null || current.value[key] == value) return
        put(mapOf(key.key to value))
    }

    /** Values of one change, written together. Null removes the value, which means its default. */
    @MainThread fun put(changes: Map<String, Any?>) {
        if (!current.value.connected || changes.isEmpty()) return
        if (changes.any { (key, value) -> value != null && SeraphimKeys.all[key]?.accept(value) == null }) return
        pending += changes
        publish()
        drain()
    }

    private fun publish() {
        current.value = confirmed.copy(values = (confirmed.values + pending).filterValues { it != null }, saving = pending.isNotEmpty())
    }

    private fun drain() {
        if (working) return
        working = true
        worker.launch {
            try {
                while (recheck || pending.isNotEmpty()) {
                    val epoch = generation
                    val edits = pending.toMap()
                    recheck = false
                    val next = try {
                        withContext(Dispatchers.IO) { ConfigTools.locked { readWrite(edits) } }
                    } catch (cancel: CancellationException) {
                        throw cancel
                    } catch (_: Exception) { null } catch (_: LinkageError) { null }
                    if (epoch != generation) continue
                    val failed = edits.isNotEmpty() && (next == null || edits.any { next.values[it.key] != it.value })
                    if (next == null) pending.clear()
                    else for ((key, value) in edits) if (key in pending && pending[key] == value) pending.remove(key)
                    val failures = confirmed.failures + if (failed) 1 else 0
                    confirmed = (next ?: confirmed.copy(connected = false, loaded = true, packages = emptySet()))
                        .copy(failures = failures)
                    publish()
                }
            } finally { working = false }
        }
    }

    private fun readWrite(edits: Map<String, Any?>): SeraphimState? {
        if (!YukiHook.Status.isModuleActive || YukiHook.Status.Executor.apiVersion < MODULE_API) return null
        val scope = YukiHook.Module.scope
        if (!scope.isAvailable) return null
        val file = context.preferences(SERAPHIM_GROUP)
        if (!file.isWritable) return null
        if (edits.isNotEmpty()) {
            val edit = file.edit()
            for ((key, value) in edits) when (value) {
                null -> edit.remove(key)
                is Boolean -> edit.putBoolean(key, value)
                is Int -> edit.putInt(key, value)
                is Float -> edit.putFloat(key, value)
                is String -> edit.putString(key, value)
                is Set<*> -> edit.putStringSet(key, value.filterIsInstance<String>().toSet())
                else -> error("Unsupported value for $key")
            }
            if (!edit.commit()) return null
        }
        val values = file.all()
        if (!file.isWritable) return null
        ConfigTools.confirmed(context, SERAPHIM_GROUP, values, force = edits.isNotEmpty())
        return SeraphimState(values, scope.packages.toSet(), loaded = true, connected = true)
    }
}
