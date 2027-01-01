package com.mi.oruviax.systemui.compat

import android.content.SharedPreferences
import com.mi.oruviax.diagnostics.DiagnosticData
import com.mi.oruviax.scopes.APP_GROUP
import com.mi.oruviax.systemui.SystemUiHookActivation
import io.github.libxposed.api.XposedInterface
import java.util.Collections

internal const val MODERN_PREFERENCES_READY_KEY = "__systemui_ready"
internal const val MODERN_PREFERENCES_REVISION_KEY = "__systemui_revision"

/** AppHost owns the subscription. Draw, touch and binder callbacks only read this immutable copy. */
internal object HookConfigSnapshot {
    @Volatile private var values: Map<String, *>? = null
    val identity: Any? get() = values
    val isAvailable get() = values != null

    // A remote edit can report several keys, in any order, against the same complete map.
    // Preserve identity for caches and never publish a mutable set owned by the provider.
    @Synchronized fun publish(source: Map<String, *>, cleared: Boolean = false) {
        val previous = values
        if (source[MODERN_PREFERENCES_READY_KEY] == false) {
            if (previous == null && !cleared) return
            values = null
        } else if (source != previous) {
            values = Collections.unmodifiableMap(source.mapValues { (_, value) ->
                if (value is Set<*>) Collections.unmodifiableSet(LinkedHashSet(value)) else value
            })
        } else if (!cleared) return
        SystemUiHookActivation.onPublished(values, cleared)
    }

    fun contains(key: String) = values?.containsKey(key) == true
    fun boolean(key: String, defaultValue: Boolean): Boolean? = values?.let { it[key] as? Boolean ?: defaultValue }
    fun int(key: String, defaultValue: Int): Int? = values?.let { (it[key] as? Number)?.toInt() ?: defaultValue }
    fun long(key: String, defaultValue: Long? = null): Long? = values?.let { (it[key] as? Number)?.toLong() ?: defaultValue }
    fun string(key: String, defaultValue: String?): String? = values?.let { it[key] as? String ?: defaultValue }
    @Suppress("UNCHECKED_CAST")
    fun stringSet(key: String, defaultValue: Set<String>): Set<String>? =
        values?.let { it[key] as? Set<String> ?: defaultValue }
}

internal object ModernHookRuntime {
    private lateinit var module: XposedInterface
    private lateinit var file: SharedPreferences
    var apk: String? = null
        private set

    @Synchronized fun attach(
        api: XposedInterface, preferences: SharedPreferences, path: String?, initial: Map<String, *>,
    ) {
        if (::module.isInitialized) return
        file = preferences
        apk = path
        HookConfigSnapshot.publish(initial)
        DiagnosticData.onPauseChanged(SystemUiHookActivation::onPauseChanged)
        ModernHotReloadSession.begin(staging = false)
        module = api
    }

    fun requireModule(): XposedInterface = module
    fun remotePreferences(group: String) = file.takeIf { group == APP_GROUP }
    fun log(priority: Int, tag: String, message: String, throwable: Throwable? = null) {
        // Xposed's log is the only one the phone's owner can export.
        if (priority >= android.util.Log.INFO && ::module.isInitialized) runCatching { module.log(priority, tag, message, throwable) }
        if (priority >= android.util.Log.WARN) {
            if (throwable != null) DiagnosticData.failure(tag, throwable)
            android.util.Log.println(priority, tag, message + (throwable?.let { " (${it.javaClass.simpleName})" } ?: ""))
        } else DiagnosticData.trace(tag, message)
    }
}
