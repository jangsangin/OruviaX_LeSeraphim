package com.mi.oruviax.seraphim.compat

import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.mi.oruviax.diagnostics.DiagnosticData
import com.mi.oruviax.diagnostics.FeatureProbe
import io.github.libxposed.api.XposedInterface
import java.lang.reflect.Executable
import java.util.concurrent.ConcurrentHashMap

/*
 * Features ported from the ONextBox fork call its hook layer by these names. This file is the
 * whole layer for OruviaX: the same calls on top of libxposed and OruviaX's diagnostics. OruviaX
 * has no hot reload, so the hand-over parts are inert.
 */

/** Process-local access to the framework, its preferences and its log. */
internal object ModernHookRuntime {
    private val remotePreferences = ConcurrentHashMap<String, SharedPreferences>()

    @Volatile private var api: XposedInterface? = null

    fun attach(api: XposedInterface) { this.api = api }

    fun requireModule(): XposedInterface = checkNotNull(api) { "Modern Xposed runtime is not attached" }

    fun remotePreferences(group: String): SharedPreferences? = remotePreferences[group] ?: runCatching {
        requireModule().getRemotePreferences(group)
    }.onFailure { log(Log.WARN, "Seraphim", "Preferences unavailable: $group", it) }.getOrNull()
        ?.also { remotePreferences[group] = it }

    /** Always through the framework: these lines are read in the LSPosed log, not in logcat. */
    fun log(priority: Int, tag: String, message: String, throwable: Throwable? = null) {
        val framework = api
        if (framework != null && runCatching { framework.log(priority, tag, message, throwable) }.isSuccess) return
        Log.println(priority, tag, if (throwable == null) message else message + "\n" + Log.getStackTraceString(throwable))
    }
}

/** Direct hooks. They stay active until the host restarts, also while OruviaX is paused. */
internal object ModernHotReloadSession {
    fun install(executable: Executable, hooker: XposedInterface.Hooker): XposedInterface.HookHandle =
        install(executable, null, hooker)

    fun install(
        executable: Executable, stableId: String?, hooker: XposedInterface.Hooker,
        priority: Int = XposedInterface.PRIORITY_DEFAULT,
    ): XposedInterface.HookHandle {
        executable.isAccessible = true
        val handle = ModernHookRuntime.requireModule().hook(executable).setId(stableId).setPriority(priority)
            .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept(hooker)
        FeatureProbe.installed()
        return handle
    }
}

/** The current values of [com.mi.oruviax.seraphim.SERAPHIM_GROUP], replaced as a whole when one changes. */
internal object HookConfigSnapshot {
    @Volatile private var values: Map<String, Any?>? = null
    private var store: SharedPreferences? = null
    // Preferences may hold listeners weakly.
    private val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> refresh() }

    val identity: Any? get() = values

    /** Null while the preferences are unavailable. */
    fun boolean(key: String, default: Boolean): Boolean? = values?.let { it[key] as? Boolean ?: default }
    fun int(key: String, default: Int): Int? = values?.let { it[key] as? Int ?: default }
    fun stringSet(key: String, default: Set<String>): Set<String>? =
        values?.let { (it[key] as? Set<*>)?.filterIsInstance<String>()?.toSet() ?: default }

    @Synchronized fun attach(preferences: SharedPreferences) {
        if (store === preferences) return
        store = preferences
        runCatching { preferences.registerOnSharedPreferenceChangeListener(listener) }
            .onFailure { ModernHookRuntime.log(Log.WARN, "Seraphim", "Setting changes need a restart", it) }
        refresh()
    }

    @Synchronized fun refresh() {
        val next = runCatching { store?.all }.getOrNull()?.toMap() ?: return
        if (next != values) values = next
    }
}

/** OruviaX replaces its code only when the host restarts, so there is nothing to hand over. */
internal object HotReloadLifecycle {
    val isRetiring get() = false

    /** Of a feature's resources only the clean-up matters here: it runs when the feature is switched off. */
    @Suppress("UNUSED_PARAMETER")
    fun register(
        key: String, capture: () -> Any? = { null }, detach: () -> Unit = {}, restore: (Any?) -> Unit = {},
        canReload: () -> Boolean = { true }, canPrepare: () -> Boolean = { true }, waitForGesture: Boolean = false,
        resumeAfterRejection: () -> Unit = {},
    ) { HookActivationScope.current?.own(detach) }

    fun afterCommit(action: () -> Unit) {
        val owner = HookActivationScope.current
        val run = { if (owner == null) action() else owner.run(action) }
        if (Looper.myLooper() == Looper.getMainLooper()) run() else Handler(Looper.getMainLooper()).post(run)
    }

    fun <T> withHook(fallback: () -> T, action: () -> T): T = if (DiagnosticData.paused) fallback() else action()
}

internal object SafeModeRuntime {
    val blocked get() = DiagnosticData.paused
}

internal object ModernHookBridge {
    fun hookMethodFast(executable: Executable, id: String, hooker: XposedInterface.Hooker) =
        ModernHookRegistry.installFast(id, executable, hooker)

    /** Stays until the host restarts, or until the feature that is being installed is switched off. */
    fun hookMethodFast(executable: Executable, hooker: XposedInterface.Hooker): XposedInterface.HookHandle {
        val owner = HookActivationScope.current
        val handle = ModernHotReloadSession.install(executable) { chain ->
            if (DiagnosticData.paused || owner?.active == false) chain.proceed() else hooker.intercept(chain)
        }
        owner?.own { handle.unhook() }
        return handle
    }

    fun hookAllMethods(type: Class<*>, name: String, callback: XposedInterface.Hooker) =
        installGroup(type.declaredMethods.filter { it.name == name }, callback)

    fun hookAllConstructors(type: Class<*>, callback: XposedInterface.Hooker) =
        installGroup(type.declaredConstructors.asList(), callback)

    /** A rejected overload must not leave part of a group in the host. */
    private fun installGroup(targets: List<Executable>, callback: XposedInterface.Hooker): Set<XposedInterface.HookHandle> {
        val handles = linkedSetOf<XposedInterface.HookHandle>()
        try {
            for (target in targets) handles += hookMethodFast(target, callback)
        } catch (failure: Throwable) {
            for (handle in handles.reversed()) runCatching { handle.unhook() }
            throw failure
        }
        return handles
    }
}

/** Keyed hooks, installed once. They step aside while OruviaX is paused. */
internal object ModernHookRegistry {
    private val handles = ConcurrentHashMap<String, XposedInterface.HookHandle>()

    @Synchronized
    fun installFast(key: String, executable: Executable, hooker: XposedInterface.Hooker): XposedInterface.HookHandle =
        handles[key] ?: run {
            val owner = HookActivationScope.current
            ModernHotReloadSession.install(executable, "oruviax.seraphim:$key", { chain ->
                if (DiagnosticData.paused || owner?.active == false) chain.proceed() else hooker.intercept(chain)
            }).also {
                handles[key] = it
                owner?.own { unhook(key) }
            }
        }

    fun unhookPrefix(prefix: String): Int = handles.keys.filter { it.startsWith(prefix) }.onEach(::unhook).size

    @Synchronized
    fun unhook(key: String): Boolean {
        val handle = handles.remove(key) ?: return false
        handle.unhook()
        return true
    }
}
