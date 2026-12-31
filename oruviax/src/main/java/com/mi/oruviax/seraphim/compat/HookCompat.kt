package com.mi.oruviax.seraphim.compat

import android.content.SharedPreferences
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

/** Keyed hooks, installed once. They step aside while OruviaX is paused. */
internal object ModernHookRegistry {
    private val handles = ConcurrentHashMap<String, XposedInterface.HookHandle>()

    @Synchronized
    fun installFast(key: String, executable: Executable, hooker: XposedInterface.Hooker): XposedInterface.HookHandle =
        handles[key] ?: ModernHotReloadSession.install(executable, "oruviax.seraphim:$key", { chain ->
            if (DiagnosticData.paused) chain.proceed() else hooker.intercept(chain)
        }).also { handles[key] = it }

    @Synchronized
    fun unhook(key: String): Boolean {
        val handle = handles.remove(key) ?: return false
        handle.unhook()
        return true
    }
}
