package com.mi.oruviax.systemui

import android.graphics.Paint
import kotlin.math.roundToInt

/** One timeline per handle. SystemUI owns the idle timer, touch detection and paint color. */
internal class NavigationHandleFade {
    private var hiding = false
    private var startedAt = 0L
    private var duration = 0f
    private var from = 0
    private var last = -1

    val running get() = duration > 0f

    fun alpha(idle: Boolean, nativeAlpha: Int, now: Long, durationScale: Float): Int {
        if (idle != hiding) {
            hiding = idle
            // Reverse from the last drawn frame, even if the native spring is still settling.
            from = if (last < 0) nativeAlpha else last
            startedAt = now
            duration = (if (idle) HIDE_MS else SHOW_MS) * durationScale
        }
        val target = if (idle) 0 else nativeAlpha
        if (!running || durationScale <= 0f || now - startedAt >= duration) {
            duration = 0f
            last = target
            return target
        }

        val t = (now - startedAt).coerceAtLeast(0L) / duration
        // Ease both ends when hiding. On touch, reveal quickly and settle gently.
        val progress = if (idle) t * t * (3f - 2f * t) else 1f - (1f - t) * (1f - t) * (1f - t)
        // On an early reversal the native spring can still be darker than our last frame.
        val end = if (idle) 0 else maxOf(from, target)
        last = (from + (end - from) * progress).roundToInt()
        return last
    }

    private companion object {
        const val HIDE_MS = 300f
        const val SHOW_MS = 160f
    }
}

/** Preserve the host's paint for the next frame, including nested custom opacity draws. */
internal inline fun <T> Paint.drawHandle(adjust: (Int) -> Int, draw: () -> T): T {
    val original = alpha
    val adjusted = adjust(original)
    if (original == adjusted) return draw()
    alpha = adjusted
    return try {
        draw()
    } finally {
        alpha = original
    }
}
