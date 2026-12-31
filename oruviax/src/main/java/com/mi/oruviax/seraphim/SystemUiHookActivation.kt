package com.mi.oruviax.seraphim

import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import com.mi.oruviax.seraphim.compat.HookConfigSnapshot
import com.mi.oruviax.seraphim.compat.ModernHookRuntime
import java.util.concurrent.ConcurrentHashMap

/** Installs a feature's hooks now, or as soon as one of its switches is turned on in a running host. */
internal object SystemUiHookActivation {
    // Preferences may hold listeners weakly.
    private val waiting = ConcurrentHashMap<String, SharedPreferences.OnSharedPreferenceChangeListener>()

    fun install(stateKey: String, keys: Set<String>, enabled: () -> Boolean, installHooks: (late: Boolean) -> Unit) {
        if (enabled()) return installHooks(false)
        val store = ModernHookRuntime.remotePreferences(SERAPHIM_GROUP) ?: return
        val main = Handler(Looper.getMainLooper())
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
}
