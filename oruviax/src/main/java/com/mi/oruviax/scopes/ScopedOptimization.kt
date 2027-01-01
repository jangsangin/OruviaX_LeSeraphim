package com.mi.oruviax.scopes

import android.content.Context
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.sync.Mutex

private val optimizationLock = Mutex()

// ART works on APKs. Battery shares a process with Athena and Sidebar runs in :edgepanel.
internal suspend fun optimizablePackages(context: Context, onlyPackage: String? = null): Set<String> =
    scopedApps(context, onlyPackage, includeSystemUi = true) { pkg, _ -> pkg }

/** Return the number of distinct, confirmed packages for which both ART operations succeeded. */
internal suspend fun reoptimizeSelected(context: Context, requested: List<String>): Int =
    runReoptimization(requested, allowed = { pkg -> pkg in optimizablePackages(context, pkg) }) {
        ProcessBuilder("su", "-c", it).redirectErrorStream(true).redirectOutput(File("/dev/null")).start()
    }

internal suspend fun runReoptimization(
    requested: List<String>,
    allowed: suspend (String) -> Boolean,
    start: (String) -> Process,
): Int {
    // Never queue a second confirmation from another page behind a long-running batch.
    if (requested.isEmpty() || !optimizationLock.tryLock()) return 0
    try {
        var succeeded = 0
        for (pkg in requested.distinct()) {
            // Only accept exact package names from the allowlist. Recheck the grant for each
            // app just before execution, as an earlier package may have taken several minutes.
            if (pkg !in scopedApkPackages || !allowed(pkg)) continue
            // LSPosed's Android 14+ path. OruviaX supports Android 15 and later.
            if (runArt("art clear-app-profiles $pkg", 30, start) &&
                runArt("compile -r inactive -f $pkg", 120, start)) succeeded++
        }
        return succeeded
    } finally {
        optimizationLock.unlock()
    }
}

private suspend fun runArt(command: String, seconds: Long, start: (String) -> Process): Boolean =
    runInterruptible(Dispatchers.IO) {
        try {
            val process = start("[ \"$(/system/bin/id -u)\" = 0 ] && exec /system/bin/cmd package $command")
            process.inputStream.use {
                process.errorStream.use {
                    try {
                        process.outputStream.close()
                        process.waitFor(seconds, TimeUnit.SECONDS) && process.exitValue() == 0
                    } finally {
                        if (process.isAlive) process.destroyForcibly()
                    }
                }
            }
        } catch (_: IOException) {
            false
        } catch (_: SecurityException) {
            false
        }
    }
