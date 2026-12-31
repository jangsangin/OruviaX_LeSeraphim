package com.mi.oruviax.seraphim.launcher

import com.mi.oruviax.seraphim.compat.HookConfigSnapshot

/** HyperOS-style launcher motion: widget stack look, home depth and app window springs. */
internal object LauncherHyperMotionSettings {
    const val ENABLED = "launcher_hyper_motion"
    const val STACK = "launcher_hyper_motion_stack"
    const val STACK_BLUR = "launcher_hyper_motion_stack_blur"
    const val DEPTH = "launcher_hyper_motion_depth"
    const val WINDOW = "launcher_hyper_motion_window"

    val stackAmount = Number("launcher_hyper_stack_amount", 50, 200, 100)
    val depthScale = Number("launcher_hyper_depth_scale", 75, 100, 85)
    val speed = Number("launcher_hyper_speed", 50, 200, 100)

    val defaults = linkedMapOf(
        ENABLED to false,
        STACK to true,
        STACK_BLUR to true,
        DEPTH to true,
        WINDOW to true,
    )
    val numbers = listOf(stackAmount, depthScale, speed)

    data class Number(val key: String, val min: Int, val max: Int, val default: Int) {
        fun normalize(value: Int): Int = value.coerceIn(min, max)
    }

    /** Hook side. A feature runs only while the master switch is on too. */
    fun active(key: String = ENABLED): Boolean = read(ENABLED) && (key == ENABLED || read(key))

    fun value(number: Number): Int = number.normalize(HookConfigSnapshot.int(number.key, number.default) ?: number.default)

    private fun read(key: String) = HookConfigSnapshot.boolean(key, defaults.getValue(key)) == true
}
