package com.mi.oruviax.seraphim

import android.content.Context
import com.mi.oruviax.access.activation
import com.mi.oruviax.scopes.Hosts
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible

/** Ends only SystemUI's main process; the system starts it again at once. */
internal suspend fun restartSystemUi(context: Context): Boolean {
    if (!context.activation.access.snapshot.value.ready) return false
    return runInterruptible(Dispatchers.IO) {
        try {
            val process = ProcessBuilder("su", "-c",
                "[ \"$(/system/bin/id -u)\" = 0 ] && p=$(/system/bin/pidof ${Hosts.Ui}) && kill \$p")
                .redirectErrorStream(true).start()
            try {
                process.outputStream.close()
                process.waitFor(20, TimeUnit.SECONDS) && process.exitValue() == 0
            } finally {
                if (process.isAlive) process.destroyForcibly()
                process.inputStream.close()
            }
        } catch (_: java.io.IOException) { false }
    }
}
