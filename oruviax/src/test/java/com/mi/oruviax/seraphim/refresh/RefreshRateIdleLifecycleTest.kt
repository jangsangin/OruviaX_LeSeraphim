package com.mi.oruviax.seraphim.refresh

import org.junit.Assert.*
import org.junit.Test

class RefreshRateIdleLifecycleTest {
    @Test fun movesShareOneTouchAndAnObsoleteTimeoutCannotLowerTheRefreshRate() {
        val queued = mutableListOf<Runnable>()
        var updates = 0
        var removals = 0
        val input = RefreshRateIdleInput(queued::add, { queued.remove(it); removals++ }, { updates++ })
        input.start()
        val oldTimeout = queued.single()
        repeat(240) { input.touch() }
        assertEquals(1, removals)
        input.release()
        val newTimeout = queued.single()
        oldTimeout.run() // Already removed or dequeued by the policy handler.
        assertEquals(7, input.pick(7))
        newTimeout.run()
        assertEquals(3, input.pick(7))
        assertEquals(1, updates)
        input.touch()
        assertEquals(7, input.pick(7))
        assertEquals(2, updates)
    }

    @Test fun disablingOrRetiringIgnoresSavedCallbacksAndARestoredOwnerStartsFresh() {
        val pending = mutableSetOf<Runnable>()
        var updates = 0
        fun owner() = RefreshRateIdleInput(pending::add, pending::remove, { updates++ })
        val old = owner()
        old.start()
        val stale = pending.single()
        old.stop()
        val fresh = owner()
        fresh.start()
        old.release()
        old.touch()
        stale.run()
        assertEquals(0, updates)
        assertEquals(7, old.pick(7))
        assertEquals(7, fresh.pick(7))
        pending.single().run()
        assertEquals(3, fresh.pick(7))
        fresh.stop()
        assertEquals(7, fresh.pick(7))
    }
}
