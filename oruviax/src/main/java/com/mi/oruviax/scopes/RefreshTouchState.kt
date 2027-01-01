package com.mi.oruviax.scopes

/** One display registration. The policy can read the phase from a different thread. */
internal class RefreshTouchState {
    companion object {
        const val IDLE_DELAY_MS = 2_000L
    }

    private enum class Phase { Released, Touching, Idle }
    @Volatile private var phase = Phase.Released
    val idle get() = phase == Phase.Idle
    val touching get() = phase == Phase.Touching

    // Only transitions into or out of idle require a new policy decision.
    @Synchronized fun touch(): Boolean {
        val changed = idle
        phase = Phase.Touching
        return changed
    }

    @Synchronized fun release() {
        if (touching) phase = Phase.Released
    }

    @Synchronized fun expire(): Boolean {
        if (phase != Phase.Released) return false
        phase = Phase.Idle
        return true
    }

    @Synchronized fun reset(): Boolean {
        val changed = idle
        phase = Phase.Released
        return changed
    }

    /** Use the ROM's resolved IDs; preserve every vote other than 165 Hz. */
    fun pick(original: Int, id165: Int, id120: Int): Int =
        if (idle && id165 > 0 && id120 > 0 && original == id165) id120 else original
}
