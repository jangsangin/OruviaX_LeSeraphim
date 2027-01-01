package com.mi.oruviax.systemui

import android.util.Log
import com.mi.oruviax.diagnostics.DiagnosticData
import com.mi.oruviax.systemui.compat.ModernHookRuntime

internal object HookLog {
    fun d(tag: String, message: String, throwable: Throwable? = null) = ModernHookRuntime.log(Log.DEBUG, tag, message, throwable)
    fun i(tag: String, message: String, throwable: Throwable? = null) = ModernHookRuntime.log(Log.INFO, tag, message, throwable)
    fun w(tag: String, message: String, throwable: Throwable? = null) = ModernHookRuntime.log(Log.WARN, tag, message, throwable)
    fun e(tag: String, message: String, throwable: Throwable? = null) = ModernHookRuntime.log(Log.ERROR, tag, message, throwable)
}

internal object HookEvidence {
    fun report(feature: String, stage: String) = DiagnosticData.event("systemui", feature, stage)
}
