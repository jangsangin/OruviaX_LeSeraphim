package com.mi.oruviax.seraphim

import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import com.mi.oruviax.seraphim.compat.HookActivationScope
import com.mi.oruviax.seraphim.compat.HookConfigSnapshot
import com.mi.oruviax.seraphim.compat.ModernHookRuntime
import java.lang.reflect.Executable
import java.util.concurrent.ConcurrentHashMap

/** Installs a feature's hooks now, or as soon as one of its switches is turned on in a running host. */
internal object SystemUiHookActivation {
    private val main by lazy { Handler(Looper.getMainLooper()) }
    // Preferences may hold listeners weakly.
    private val waiting = ConcurrentHashMap<String, SharedPreferences.OnSharedPreferenceChangeListener>()

    fun install(stateKey: String, keys: Set<String>, enabled: () -> Boolean, installHooks: (late: Boolean) -> Unit) {
        if (enabled()) return installHooks(false)
        val store = ModernHookRuntime.remotePreferences(SERAPHIM_GROUP) ?: return
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == null || key in keys) main.post {
                HookConfigSnapshot.refresh()
                val own = waiting[stateKey]
                if (own != null && enabled() && waiting.remove(stateKey, own)) {
                    runCatching { store.unregisterOnSharedPreferenceChangeListener(own) }
                    runCatching { installHooks(true) }
                        .onSuccess { HookLog.i("Activation", "Attached feature hooks for $stateKey") }
                        .onFailure { HookLog.w("Activation", "Hooks unavailable for $stateKey", it) }
                }
            }
        }
        waiting[stateKey] = listener
        store.registerOnSharedPreferenceChangeListener(listener)
    }

    /** Follows the switches while the host runs: hooks and views go away when the feature is turned off. */
    @Suppress("UNUSED_PARAMETER")
    fun installReversible(
        stateKey: String, keys: Set<String>, enabled: () -> Boolean, legacyTarget: ((Executable) -> Boolean)? = null,
        canDeactivate: () -> Boolean = { true }, installHooks: (late: Boolean) -> Unit,
    ) {
        val activation = Activation(stateKey, enabled, canDeactivate, installHooks)
        activation.reconcile(late = false)
        val store = ModernHookRuntime.remotePreferences(SERAPHIM_GROUP) ?: return
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == null || key in keys) main.post {
                HookConfigSnapshot.refresh()
                activation.reconcile(late = true)
            }
        }
        waiting[stateKey] = listener
        store.registerOnSharedPreferenceChangeListener(listener)
    }

    private class Activation(
        private val stateKey: String, private val enabled: () -> Boolean,
        private val canDeactivate: () -> Boolean, private val installHooks: (Boolean) -> Unit,
    ) {
        private var scope: HookActivationScope? = null
        private val recheck = Runnable { reconcile(late = true) }

        @Synchronized fun reconcile(late: Boolean) {
            main.removeCallbacks(recheck)
            val current = scope
            when {
                enabled() -> if (current == null) {
                    val next = HookActivationScope()
                    scope = next
                    runCatching { next.run { installHooks(late) } }
                        .onSuccess { HookLog.i("Activation", "Attached feature hooks for $stateKey") }
                        .onFailure {
                            HookLog.w("Activation", "Hooks unavailable for $stateKey", it)
                            close(next)
                        }
                }
                current == null -> Unit
                // A gesture in progress ends with the callbacks it started with.
                !canDeactivate() -> main.postDelayed(recheck, 96)
                else -> {
                    close(current)
                    HookLog.i("Activation", "Detached feature hooks for $stateKey")
                }
            }
        }

        private fun close(owner: HookActivationScope) {
            scope = null
            runCatching { owner.close() }.onFailure { HookLog.w("Activation", "Hook cleanup failed for $stateKey", it) }
        }
    }
}
