package com.mi.oruviax.launcher

import android.content.Context
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** A missing or unreadable provider value needs confirmation from the system settings command. */
internal inline fun <T : Any> readSystemSetting(read: () -> T?, fallback: () -> T?): T? {
    val value = try {
        read()
    } catch (cancel: CancellationException) {
        throw cancel
    } catch (_: Exception) {
        null
    } catch (_: LinkageError) {
        null
    }
    return value ?: fallback()
}

/** Each setting serializes its own edits. Reads for unrelated settings can run concurrently. */
internal class RootSetting<T : Any>(
    private val read: (Context) -> T?,
    private val script: (T?) -> String,
    private val result: (String, T?) -> T?,
) {
    private val lock = Mutex()

    suspend fun access(context: Context, requested: T?): T? = lock.withLock {
        withContext(Dispatchers.IO) {
            if (!context.canUseRootSetting()) return@withContext null
            fun viaRoot(): T? {
                coroutineContext.ensureActive()
                val user = context.applicationInfo.uid / 100_000
                val output = runSettingsCommand(user, requested != null, script(requested)) ?: return null
                return result(output, requested)
            }
            if (requested == null) readSystemSetting({ read(context) }, ::viaRoot) else viaRoot()
        }
    }
}

// Only fixed keys, integer IDs and enum values are used in scripts. Pin secure reads to
// this app user and reject an edit if the foreground user changed while waiting for su.
private fun runSettingsCommand(user: Int, writing: Boolean, body: String): String? {
    val script = buildString {
        appendLine("[ \"\$(/system/bin/id -u)\" = 0 ] || exit 1")
        appendLine("user=$user")
        if (writing) appendLine("[ \"\$(/system/bin/am get-current-user)\" = \"\$user\" ] || exit 1")
        append(body)
    }
    val process = try {
        ProcessBuilder("su", "-c", script).start()
    } catch (_: IOException) {
        return null
    }
    try {
        process.outputStream.close()
        if (!process.waitFor(12, TimeUnit.SECONDS) || process.exitValue() != 0) return null
        return process.inputStream.bufferedReader().readText().trim()
    } finally {
        if (process.isAlive) {
            // Allow a pending two-key transaction to restore its original values on TERM.
            process.destroy()
            if (!process.waitFor(2, TimeUnit.SECONDS)) process.destroyForcibly()
        }
        process.inputStream.close()
        process.errorStream.close()
    }
}

/** Null from the API means unavailable. Only an explicit shell "null" confirms an unset key. */
internal fun decodeSettingFlag(raw: String?, fromShell: Boolean = false): Boolean? =
    if (fromShell && raw == "null") false else raw?.toIntOrNull()?.let { it == 1 }

/** A write must read back its exact representation, even for two different off states. */
internal fun confirmedSettingFlag(raw: String, requested: Boolean?, off: String): Boolean? =
    if (requested == null) decodeSettingFlag(raw, fromShell = true)
    else requested.takeIf { raw == if (it) "1" else off }
