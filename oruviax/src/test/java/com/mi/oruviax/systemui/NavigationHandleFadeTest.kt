package com.mi.oruviax.systemui

import org.junit.Assert.*
import org.junit.Test

class NavigationHandleFadeTest {
    @Test fun nativeDimmingIsReplacedByASmoothFadeToZeroInBothThemes() {
        for ((bright, dim) in listOf(230 to 168, 128 to 66)) {
            val fade = NavigationHandleFade()
            assertEquals(bright, fade.alpha(false, bright, 0, 1f))
            assertEquals(bright, fade.alpha(true, dim, 2000, 1f))
            assertTrue(fade.running)
            val frames = (0L..300L step 10).map { fade.alpha(true, dim, 2000 + it, 1f) }
            assertTrue(frames.zipWithNext().all { (a, b) -> a >= b })
            assertEquals(bright / 2, frames[15])
            assertEquals(0, frames.last())
            assertFalse(fade.running)
            assertEquals(0, fade.alpha(true, bright, 7000, 1f))
            assertFalse(fade.running)
        }
    }

    @Test fun touchRevealsTheHandleAndReturnsControlToTheHost() {
        val fade = NavigationHandleFade()
        fade.alpha(true, 230, 0, 1f)
        assertEquals(0, fade.alpha(true, 168, 300, 1f))
        assertEquals(0, fade.alpha(false, 168, 400, 1f))
        assertTrue(fade.alpha(false, 230, 480, 1f) in 116..229)
        assertEquals(230, fade.alpha(false, 230, 560, 1f))
        assertFalse(fade.running)
        assertEquals(128, fade.alpha(false, 128, 600, 1f))
    }

    @Test fun changingDirectionDoesNotJumpOrContinueDimmingOnTouch() {
        val fade = NavigationHandleFade()
        fade.alpha(true, 230, 0, 1f)
        val mid = fade.alpha(true, 168, 70, 1f)
        assertTrue(mid in 169..229)
        assertEquals(mid, fade.alpha(false, 168, 80, 1f))
        assertTrue(fade.alpha(false, 180, 100, 1f) >= mid)
        val rising = fade.alpha(false, 230, 140, 1f)
        assertTrue(rising in (mid + 1)..229)
        assertEquals(rising, fade.alpha(true, 230, 150, 1f))
        assertEquals(0, fade.alpha(true, 168, 450, 1f))
    }

    @Test fun durationScaleAndDisablingAnimationTakeEffectWithoutExtraFrames() {
        val fade = NavigationHandleFade()
        fade.alpha(true, 200, 0, 2f)
        assertEquals(100, fade.alpha(true, 168, 300, 2f))
        assertEquals(0, fade.alpha(true, 168, 310, 0f))
        assertFalse(fade.running)
        assertEquals(128, fade.alpha(false, 128, 400, 0f))
        assertFalse(fade.running)
    }

    @Test fun fallbackPreservesThemeColorsWithZeroAlphaOnlyForGestureNavigation() {
        fun color(name: String, gesture: Boolean = true, enabled: Boolean = true) =
            ImmersiveNavigationRules.fadedHandleColor("com.android.systemui", name, gesture, enabled)
        val dark = "navigation_bar_home_handle_dark_color_faded"
        val light = "navigation_bar_home_handle_light_color_faded"
        assertEquals(0x00000000, color(dark))
        assertEquals(0x00ffffff, color(light))
        assertNull(color(light, gesture = false))
        assertNull(color(dark, enabled = false))
        assertNull(color("navigation_bar_home_handle_light_color_bright"))
    }
}
