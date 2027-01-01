package com.mi.oruviax.scopes

import java.lang.reflect.Field

internal const val VIDEO_SR_KEY = "customize_multimedia_video_super_resolution"
internal const val VIDEO_COLOR_KEY = "osie_video_display_switch"
internal const val VIDEO_SR_THERMAL_KEY = "customize_power_temperature_control_videosr"
internal const val VIDEO_COLOR_THERMAL_KEY = "customize_power_temperature_control_osie"

internal fun canBypassSuperResolution(
    supported: Boolean,
    screenOn: Boolean,
    lowPower: Boolean,
    split: Boolean,
    throttled: Boolean,
): Boolean = supported && screenOn && !lowPower && !split && !throttled

/** Map switch queries inside VideoAssistant while thermal control is active so each effect
 * follows its own toggle independently without weakening the other. */
internal fun videoAssistantSwitchValue(
    key: String?,
    actual: Int,
    bypassSr: Boolean,
    bypassColor: Boolean,
): Int = when (key) {
    VIDEO_SR_THERMAL_KEY -> if (bypassSr || bypassColor) 0 else actual
    VIDEO_SR_KEY -> if (bypassSr) actual else 0
    VIDEO_COLOR_KEY -> if (bypassColor) actual else 0
    else -> actual
}

/** Confines a thermal flag override to a single native decision while preserving and updating
 * the genuine OEM state across nested reads and exceptions. */
internal class VideoThermalOverride(private val field: Field) {
    private class Frame(val owner: Any, var genuine: Boolean)

    private val current = ThreadLocal<Frame>()

    init {
        require(field.type == BOOL)
        field.isAccessible = true
    }

    fun observed(owner: Any?, genuine: Boolean): Boolean {
        val frame = current.get()
        if (frame == null || frame.owner !== owner) return genuine
        frame.genuine = genuine
        return false
    }

    fun <T> decide(
        owner: Any,
        enabled: Boolean,
        genuineAfter: (() -> Boolean)? = null,
        action: () -> T,
    ): T = synchronized(owner) {
        if (!enabled || current.get()?.owner === owner) return@synchronized action()
        val previous = current.get()
        val frame = Frame(owner, field.getBoolean(owner))
        current.set(frame)
        try {
            field.setBoolean(owner, false)
            action()
        } finally {
            try {
                if (genuineAfter != null) {
                    current.remove()
                    try {
                        frame.genuine = genuineAfter()
                    } catch (_: Throwable) {
                    } finally {
                        current.set(frame)
                    }
                }
                field.setBoolean(owner, frame.genuine)
            } finally {
                if (previous == null) current.remove() else current.set(previous)
            }
        }
    }
}
