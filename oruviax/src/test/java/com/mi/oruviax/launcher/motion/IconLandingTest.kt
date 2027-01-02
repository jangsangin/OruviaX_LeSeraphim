package com.mi.oruviax.launcher.motion

import org.junit.Assert.*
import org.junit.Test

class IconLandingTest {
    @Test fun closingHoldsTheIconFromItsFirstVisibleFrame() {
        for (trip in listOf(Trip.Close, Trip.Swipe)) {
            val landing = IconLanding()
            assertFalse(landing.frame(trip, null, 0))
            assertFalse(landing.frame(trip, 0f, 8))
            assertFalse(landing.frame(trip, Float.NaN, 12))
            repeat(IconLanding.HOLD_FRAMES) { assertTrue(landing.frame(trip, 1f, 16L + it * 8)) }
            assertFalse(landing.frame(trip, 1f, 400))
            landing.held()
            assertEquals(
                "App closed ($trip): frames=24, icon layer=23, shown=21, first after 16ms, held=1",
                landing.report(trip)
            )
        }
    }

    @Test fun openingIsLeftAlone() {
        val landing = IconLanding()
        assertFalse(landing.frame(Trip.Launch, 1f, 0))
        assertNull(landing.report(Trip.Launch))
        assertNull(landing.report(Trip.Close))
    }

    @Test fun aMissingLayerIsReported() {
        val landing = IconLanding()
        landing.frame(Trip.Close, null, 0)
        assertTrue(landing.report(Trip.Close)!!.contains("icon layer=0, shown=0, first after never"))
    }
}
