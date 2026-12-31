package com.mi.oruviax.seraphim

import android.os.Handler
import android.os.Looper
import java.util.concurrent.Executors

/** One root shell shared by the ported features, opened on first use. Commands run in order. */
internal object RootShell {
    private const val END = "__ORUVIAX_END__"
    private val worker = Executors.newSingleThreadExecutor { Thread(it, "seraphim-root").apply { isDaemon = true } }
    private val main = Handler(Looper.getMainLooper())
    private var process: Process? = null

    /** The shell, or null without root. Called on the worker only. */
    private fun shell(): Process? {
        process?.takeIf { it.isAlive }?.let { return it }
        process = null
        val started = runCatching { ProcessBuilder("su").redirectErrorStream(true).start() }.getOrNull() ?: return null
        val root = runCatching { exchange(started, "/system/bin/id -u") }.getOrNull()?.trim() == "0"
        if (root) process = started else started.destroy()
        return process
    }

    private fun exchange(shell: Process, command: String): String {
        shell.outputStream.write("$command\necho\necho $END\n".toByteArray())
        shell.outputStream.flush()
        val output = StringBuilder()
        // Unbuffered on purpose: a reader per command must not swallow the next command's output.
        val line = java.io.ByteArrayOutputStream()
        while (true) {
            val byte = shell.inputStream.read()
            if (byte < 0) throw java.io.IOException("Root shell closed")
            if (byte != '\n'.code) { line.write(byte); continue }
            val text = line.toString("UTF-8")
            line.reset()
            if (text == END) return output.toString()
            output.append(text).append('\n')
        }
    }

    /** Output of the command, or null when there is no root shell. Not for the main thread. */
    fun exec(command: String): String? = worker.submit<String?> {
        val shell = shell() ?: return@submit null
        runCatching { exchange(shell, command) }.onFailure { shell.destroy(); process = null }.getOrNull()
    }.get()

    fun available(): Boolean = worker.submit<Boolean> { shell() != null }.get()

    /** Sends a command and calls [done] on the main thread afterwards, also when it could not run. */
    fun run(command: String, done: () -> Unit = {}) {
        worker.execute {
            shell()?.let { shell ->
                runCatching { exchange(shell, command) }.onFailure { shell.destroy(); process = null }
            }
            main.post(done)
        }
    }

    /** Opens the shell early so that the first touch does not wait for su. */
    fun warmUp() = worker.execute { shell() }
}
