package com.mi.oruviax.scopes

import com.mi.oruviax.launcher.LAUNCHER_PACKAGE
import com.mi.oruviax.ui.RestartTarget
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScopedOptimizationTest {
    @Test fun confirmationUsesApksAndNeverTheSharedPowerProcess() {
        assertEquals(RestartTarget.entries.flatMap { it.hostsFor("OnePlus") }.flatMap { it.names.toList() }.toSet(),
            scopedApkPackages)
        assertTrue(Hosts.Ui in scopedApkPackages)
        assertFalse(Hosts.Ui in scopedAppPackages)
        assertTrue(scopedAppPackages.containsAll(listOf(Hosts.Battery, Hosts.Sidebar, LAUNCHER_PACKAGE, Hosts.ThemeAlt)))
        for (name in listOf(Hosts.SharedPower, Hosts.System, Hosts.Telephony, Hosts.BatteryUi,
            "${Hosts.Sidebar}:edgepanel")) {
            assertFalse(name in scopedApkPackages)
        }
    }

    @Test fun onlyExactConfirmedPackagesReachArtOnceAndInOrder() = runBlocking {
        val requested = listOf(Hosts.Battery, Hosts.Battery, Hosts.BatteryUi, Hosts.Ui,
            Hosts.SharedPower, Hosts.System, Hosts.Telephony, "unknown", "${Hosts.Theme}; exit 0", "-a")
        val commands = mutableListOf<String>()
        val timeouts = mutableListOf<Long>()
        val count = runReoptimization(requested, allowed = { true }) { command ->
            commands.add(command)
            Reply { seconds -> timeouts.add(seconds); true }
        }
        val root = "[ \"$(/system/bin/id -u)\" = 0 ] && exec /system/bin/cmd package"
        assertEquals(2, count)
        assertEquals(listOf(
            "$root art clear-app-profiles ${Hosts.Battery}",
            "$root compile -r inactive -f ${Hosts.Battery}",
            "$root art clear-app-profiles ${Hosts.Ui}",
            "$root compile -r inactive -f ${Hosts.Ui}",
        ), commands)
        assertEquals(listOf(30L, 120L, 30L, 120L), timeouts)
    }

    @Test fun rechecksGrantsAndContinuesAfterIndividualFailures() = runBlocking {
        val requested = listOf(Hosts.Clones, Hosts.Weather, Hosts.Traffic, Hosts.Aod, Hosts.Shot, Hosts.ThemeAlt)
        val timeout = Reply { false }
        val commands = mutableListOf<String>()
        val count = runReoptimization(requested, allowed = { it != Hosts.Weather || commands.isEmpty() }) { command ->
            commands.add(command)
            when (command.substringAfterLast(' ')) {
                Hosts.Clones -> throw IOException("Unable to start")
                Hosts.Traffic -> timeout
                Hosts.Aod -> Reply(exit = 1)
                Hosts.Shot -> Reply(exit = if ("compile" in command) 1 else 0)
                Hosts.ThemeAlt -> Reply()
                else -> error("Target should have been skipped")
            }
        }
        assertTrue(timeout.destroyed)
        assertEquals(1, count)
        assertEquals(listOf(Hosts.Clones, Hosts.Traffic, Hosts.Aod, Hosts.Shot, Hosts.Shot, Hosts.ThemeAlt, Hosts.ThemeAlt),
            commands.map { it.substringAfterLast(' ') })
    }

    @Test fun cancellationStopsTheCurrentCommandAndReleasesTheBatchLock() = runBlocking {
        val started = CompletableDeferred<Unit>()
        val blocked = Reply {
            started.complete(Unit)
            CountDownLatch(1).await(5, TimeUnit.SECONDS)
        }
        val targets = listOf(Hosts.Weather)
        val job = launch { runReoptimization(targets, { true }) { blocked } }
        withTimeout(3_000) {
            started.await()
            assertEquals(0, runReoptimization(targets, { true }) { error("Concurrent batch") })
            job.cancelAndJoin()
        }
        assertTrue(blocked.destroyed)
        assertEquals(1, runReoptimization(targets, { true }) { Reply() })
    }

    private class Reply(private val exit: Int = 0, val finished: (Long) -> Boolean = { true }) : Process() {
        var destroyed = false
        private var done = false
        override fun getInputStream() = ByteArrayInputStream(byteArrayOf())
        override fun getErrorStream() = ByteArrayInputStream(byteArrayOf())
        override fun getOutputStream() = ByteArrayOutputStream()
        override fun waitFor(): Int = error("Unbounded wait")
        override fun waitFor(timeout: Long, unit: TimeUnit): Boolean {
            done = finished(unit.toSeconds(timeout))
            return done
        }
        override fun exitValue(): Int = if (done) exit else throw IllegalThreadStateException()
        override fun destroy() { destroyed = true }
    }
}
