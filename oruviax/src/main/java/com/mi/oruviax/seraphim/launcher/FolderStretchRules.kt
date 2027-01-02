package com.mi.oruviax.seraphim.launcher

import kotlin.math.abs
import kotlin.math.exp

/** The arithmetic of [FolderStretch], without Android so that it can be tested. */
internal object FolderStretchRules {
    /**
     * How far an edge gives way to a finger that is [distance] away from it: up to a fifth of a cell towards the
     * next size, and only a hint of it where there is none ([blocked]).
     */
    fun stretch(distance: Float, pitch: Float, blocked: Boolean): Float {
        if (pitch <= 0f || !distance.isFinite()) return 0f
        val pull = pitch * (if (blocked) 0.05f else 0.2f) * (1f - exp(-abs(distance) / pitch))
        return if (distance < 0f) -pull else pull
    }

    /** Share of the remaining way to cover in a frame of [millis], so that the speed is the same at any frame rate. */
    fun ease(millis: Long): Float = 1f - exp(-millis.coerceIn(1L, 32L) / 50f)
}
