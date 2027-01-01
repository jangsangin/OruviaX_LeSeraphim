package com.mi.oruviax.scopes

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RefreshTouchStateTest {
    private val state = RefreshTouchState()

    @Test fun onlyTheIdle165VoteDropsUntilTheFirstTouch() {
        assertEquals(2_000L, RefreshTouchState.IDLE_DELAY_MS)
        assertEquals(7, state.pick(7, 7, 3))
        assertTrue(state.expire())
        assertFalse(state.expire())
        for (vote in -1..9) {
            assertEquals(if (vote == 7) 3 else vote, state.pick(vote, 7, 3))
        }
        assertTrue(state.touch())
        assertEquals(7, state.pick(7, 7, 3))
        assertFalse(state.touch())
    }

    @Test fun holdingTheScreenPreventsDownshiftEvenWhenATimerFires() {
        assertFalse(state.touch())
        assertTrue(state.touching)
        assertFalse(state.expire())
        assertFalse(state.idle)
        state.release()
        assertFalse(state.touching)
        assertTrue(state.expire())
        state.release()
        assertTrue(state.idle)
    }

    @Test fun resetClearsBothTouchAndIdleWithoutRedundantUpdates() {
        state.touch()
        assertFalse(state.reset())
        assertFalse(state.touching)
        assertTrue(state.expire())
        assertTrue(state.reset())
        assertFalse(state.idle)
        assertFalse(state.reset())
        assertEquals(7, state.pick(7, 7, 3))
    }

    @Test fun honorRuntimeMappingsAndIgnoreUnresolvedIds() {
        state.expire()
        assertEquals(4, state.pick(6, 6, 4))
        assertEquals(7, state.pick(7, 6, 4))
        assertEquals(6, state.pick(6, 6, 0))
        assertEquals(6, state.pick(6, 6, -1))
        assertEquals(0, state.pick(0, 0, 4))
        assertEquals(-1, state.pick(-1, -1, 4))
    }
}
