package com.mi.oruviax.seraphim

import android.util.Log
import com.mi.oruviax.seraphim.compat.ModernHookRuntime

/** Diagnostics of the ported features, written to the LSPosed module log. */
internal object HookLog {
    private const val LOG_TAG = "OruviaX-Seraphim"

    fun d(tag: String, message: String, throwable: Throwable? = null) = write(Log.DEBUG, tag, message, throwable)
    fun i(tag: String, message: String, throwable: Throwable? = null) = write(Log.INFO, tag, message, throwable)
    fun w(tag: String, message: String, throwable: Throwable? = null) = write(Log.WARN, tag, message, throwable)
    fun e(tag: String, message: String, throwable: Throwable? = null) = write(Log.ERROR, tag, message, throwable)

    private fun write(priority: Int, tag: String, message: String, throwable: Throwable?) =
        ModernHookRuntime.log(priority, LOG_TAG, "[$tag] $message", throwable)
}
