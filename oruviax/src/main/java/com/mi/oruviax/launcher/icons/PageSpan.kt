package com.mi.oruviax.launcher.icons

import kotlin.math.abs

/** The origin stays pinned, including when the launcher mirrors its grid in RTL. */
internal data class PageSpan(val x: Int, val y: Int) {
    val valid get() = x in 1..32 && y in 1..32
    val extended get() = valid && (x > 2 || y > 2)
    val native get() = PageSpan(minOf(2, x), minOf(2, y))
    val previewColumns get() = x * 3 / 2
    val previewRows get() = y * 3 / 2

    fun fits(limit: PageSpan) = valid && limit.valid && x <= limit.x && y <= limit.y

    // Only the newly occupied cells have to be empty. Never clear the original
    // rectangle to probe the grid, even temporarily during workspace binding.
    fun canRestore(home: PageSpan, limit: PageSpan, free: (Int, Int) -> Boolean): Boolean {
        if (!extended || !fits(limit) || native != home) return false
        for (dx in 0 until x) for (dy in 0 until y) {
            if ((dx >= home.x || dy >= home.y) && !free(dx, dy)) return false
        }
        return true
    }

    fun encode() = x * 64 + y

    companion object {
        fun decode(value: Int) = PageSpan(value / 64, value % 64).takeIf { it.extended }
    }
}

/** Measure the total distance from DOWN, including skipped
 * cells. The launcher owns the finger springs, drag slop and the final commit. */
internal class PagePull(
    val start: PageSpan,
    val limit: PageSpan,
    private val stepX: Int,
    private val stepY: Int,
    private val rtl: Boolean,
    private val downX: Int = 0,
    private val downY: Int = 0,
) {
    var extended = start.extended
        private set

    // The frame rebases m0/n0 at spring completion. Only the original DOWN is
    // relative to 'start'. Use that same origin on every MOVE and UP.
    fun at(x: Int, y: Int, current: PageSpan) = move(x - downX, y - downY, current)

    /** The size the finger points at, in parts of a cell and without the limits. */
    fun wanted(x: Float, y: Float) = Pair(
        start.x + (x - downX) / stepX * if (rtl) -1 else 1,
        start.y + (y - downY) / stepY,
    )

    fun move(dx: Int, dy: Int, current: PageSpan): PageSpan? {
        if (stepX <= 0 || stepY <= 0 || !start.fits(limit) || !current.fits(limit)) return null
        fun next(begin: Int, now: Int, end: Int, cells: Float): Int {
            val distance = (begin + cells).coerceIn(1f, end.toFloat()) - now
            val threshold = if ((now - begin) * distance < 0) .60f else .50f
            val count = (abs(distance) + 1f - threshold).toInt()
            return (now + if (distance < 0) -count else count).coerceIn(1, end)
        }
        val x = next(start.x, current.x, limit.x, dx.toFloat() / stepX * if (rtl) -1 else 1)
        val y = next(start.y, current.y, limit.y, dy.toFloat() / stepY)
        val target = PageSpan(x, y)
        if (current.extended || target.extended) extended = true
        // Until crossing a third row/column, keep the native diagonal, fling
        // and resistance rules. After crossing, its 1 <-> 2 toggle is invalid.
        return target.takeIf { extended }
    }
}
