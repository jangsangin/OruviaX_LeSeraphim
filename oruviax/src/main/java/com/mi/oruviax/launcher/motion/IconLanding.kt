package com.mi.oruviax.launcher.motion

/** Follows the icon layer that lies under a closing window and says when it has to be kept on the home screen. */
internal class IconLanding {
    private var frames = 0
    private var layers = 0
    private var shown = 0
    private var firstShown = -1L
    private var held = 0

    /** One drawn frame. [alpha] is the icon layer's own, null without a layer. True while the layer needs holding. */
    fun frame(trip: Trip, alpha: Float?, elapsedMs: Long): Boolean {
        if (trip == Trip.Launch) return false
        frames++
        if (alpha == null) return false
        layers++
        if (!(alpha > 0f)) return false
        if (shown++ == 0) firstShown = elapsedMs
        return shown <= HOLD_FRAMES
    }

    fun held() { held++ }

    /** One log line for each closed app, nothing for an opened one. */
    fun report(trip: Trip): String? = if (trip == Trip.Launch || frames == 0) null else
        "App closed ($trip): frames=$frames, icon layer=$layers, shown=$shown, " +
            "first after ${if (firstShown < 0) "never" else "${firstShown}ms"}, held=$held"

    companion object {
        /** Long enough for the home screen's first drawn frames, short enough to end well before the landing. */
        const val HOLD_FRAMES = 20
    }
}
