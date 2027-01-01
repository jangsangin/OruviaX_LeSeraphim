package com.mi.oruviax.launcher

import com.mi.oruviax.access.AccessSnapshot
import com.mi.oruviax.access.FrameworkState
import com.mi.oruviax.access.RootState
import com.mi.oruviax.launcher.pages.LeftScreen
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Assert.*
import org.junit.Test

class LauncherSystemValueTest {
    private val scope = CoroutineScope(Dispatchers.Unconfined)

    @After fun stop() = scope.cancel()

    @Test fun foregroundPrefetchAndReentryShareConfirmedState() {
        val first = CompletableDeferred<LeftScreen>()
        val calls = mutableListOf<LeftScreen?>()
        val option = RootSettingValue<LeftScreen>(scope, { true }, { fail() }) {
            calls += it
            it ?: first.await()
        }
        option.refresh()
        option.ensureLoaded()
        option.set(LeftScreen.Default)
        assertFalse(option.state.value.editable)
        first.complete(LeftScreen.Disabled)
        option.ensureLoaded()
        assertEquals(listOf(null), calls)
        assertEquals(SystemValue(LeftScreen.Disabled), option.state.value)
        option.set(LeftScreen.Shelf)
        option.ensureLoaded()
        assertEquals(listOf(null, LeftScreen.Shelf), calls)
        assertEquals(SystemValue(LeftScreen.Shelf), option.state.value)
    }

    @Test fun revokedRootRejectsTapsAndLateReadsUntilAConfirmedRead() {
        var ready = true
        var reads = 0
        val late = CompletableDeferred<Boolean>()
        val option = RootSettingValue<Boolean>(scope, { ready }, { fail() }) {
            assertNull(it)
            if (++reads == 1) late.await() else false
        }
        option.refresh()
        ready = false
        option.refresh()
        late.complete(true)
        option.set(true)
        assertFalse(option.state.value.editable)
        ready = true
        option.refresh()
        assertEquals(SystemValue(false), option.state.value)
        assertEquals(2, reads)
    }

    @Test fun delayedWriteKeepsTheSwitchInteractiveAndPreservesTheLastTap() {
        val first = CompletableDeferred<Boolean>()
        val writes = mutableListOf<Boolean>()
        val option = RootSettingValue<Boolean>(scope, { true }, { fail() }) { requested ->
            when (requested) {
                null -> false
                true -> { writes += true; first.await() }
                false -> { writes += false; false }
            }
        }
        option.refresh()
        option.set(true)
        assertTrue(option.state.value.editable)
        option.set(false)
        assertEquals(SystemValue(false, saving = true), option.state.value)
        assertEquals(listOf(true), writes)
        first.complete(true)
        assertEquals(listOf(true, false), writes)
        assertEquals(SystemValue(false), option.state.value)
    }

    @Test fun staleForegroundReadCannotRollBackEditAndFailedWriteReadsActualValue() {
        val late = CompletableDeferred<Boolean>()
        val calls = mutableListOf<Boolean?>()
        var failures = 0
        val option = RootSettingValue<Boolean>(scope, { true }, { failures++ }) {
            calls += it
            when (calls.size) {
                1 -> false
                2 -> late.await()
                3 -> it
                4 -> null
                else -> true
            }
        }
        option.refresh()
        option.refresh()
        option.set(true)
        late.complete(false)
        assertEquals(SystemValue(true), option.state.value)
        option.set(false)
        assertEquals(1, failures)
        assertEquals(listOf(null, null, true, false, null), calls)
        assertEquals(SystemValue(true), option.state.value)
    }

    @Test fun prefetchStartsWithRootAloneAndAStalledReadDoesNotBlockOtherRows() {
        val access = MutableStateFlow(AccessSnapshot(RootState.Checking, FrameworkState.Unbound))
        val first = CompletableDeferred<LeftScreen>()
        val reads = mutableListOf<String>()
        val settings = RootSettings(scope, access, { fail() },
            { reads += "left"; first.await() },
            { reads += "layout"; false },
            { reads += "monitor"; true })
        assertTrue(reads.isEmpty())
        access.value = access.value.copy(root = RootState.Granted)
        assertEquals(3, reads.size)
        assertFalse(settings.left.state.value.editable)
        assertEquals(false, settings.layout.state.value.value)
        assertEquals(true, settings.monitor.state.value.value)
        access.value = access.value.copy(framework = FrameworkState.Unknown)
        settings.left.ensureLoaded()
        settings.monitor.ensureLoaded()
        assertEquals(3, reads.size)
        first.complete(LeftScreen.Default)
        assertEquals(LeftScreen.Default, settings.left.state.value.value)
    }

    @Test fun foregroundRecheckRetainsConfirmedRowsAndDenialDropsPendingEdits() {
        val access = MutableStateFlow(AccessSnapshot(RootState.Granted, FrameworkState.Unbound))
        val writes = mutableListOf<Boolean>()
        val settings = RootSettings(scope, access, { fail() }, { LeftScreen.Default }, { false },
            { requested -> requested?.also { writes += it } ?: false })
        access.value = access.value.copy(root = RootState.Checking)
        settings.refresh()
        assertTrue(settings.monitor.state.value.editable)
        settings.monitor.set(true)
        assertTrue(writes.isEmpty())
        access.value = access.value.copy(root = RootState.Denied)
        assertFalse(settings.monitor.state.value.editable)
        assertFalse(settings.left.state.value.editable)
        assertFalse(settings.layout.state.value.editable)
        access.value = access.value.copy(root = RootState.Granted)
        assertTrue(writes.isEmpty())
        assertEquals(false, settings.monitor.state.value.value)
        access.value = access.value.copy(root = RootState.Checking)
        settings.monitor.set(true)
        access.value = access.value.copy(root = RootState.Granted)
        assertEquals(listOf(true), writes)
        assertEquals(true, settings.monitor.state.value.value)
    }
}
