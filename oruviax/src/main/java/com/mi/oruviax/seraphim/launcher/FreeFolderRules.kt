package com.mi.oruviax.seraphim.launcher

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.roundToInt

/** The arithmetic of a free folder, without Android so that it can be tested. */
internal object FreeFolderRules {
    data class Span(val x: Int, val y: Int)

    /** Past the middle by this much before the size changes, so that a finger on the border does not flicker. */
    private const val STICK = 0.58f

    /** Cells that one side should have when the finger asks for [want] of them. */
    fun side(want: Float, current: Int, limit: Int): Int {
        val next = if (abs(want - current) <= STICK) current else want.roundToInt()
        return next.coerceIn(1, maxOf(1, limit))
    }

    /**
     * What to try on the way from [current] to [target], the closest to it first. Another widget may leave
     * room for only a part of the change, and then the folder still follows the finger as far as it can.
     */
    fun candidates(current: Span, target: Span): List<Span> {
        fun distance(span: Span) = abs(span.x - target.x) + abs(span.y - target.y)
        fun between(a: Int, b: Int) = minOf(a, b)..maxOf(a, b)
        return between(current.x, target.x).flatMap { x -> between(current.y, target.y).map { y -> Span(x, y) } }
            .filter { it != current }.sortedBy(::distance)
    }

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

    /** Preview slots of one side: 1.5 for each cell like the stock 2×1. Stock sizes keep the stock grid (null). */
    fun slots(span: Span, columns: Boolean): Int? {
        if (span.x <= 2 && span.y <= 2) return null
        val cells = if (columns) span.x else span.y
        return if (cells <= 1) 1 else cells * 3 / 2
    }

    /**
     * True if the icons of an opened folder's [page] are found in the preview as it is normally shown, which has
     * [slots] places. Later ones are only seen after swiping the preview.
     */
    fun returnsToPreview(page: Int, perPage: Int, slots: Int) = page >= 0 && perPage > 0 && page * perPage < slots

    /** Preview entries in the order of the closing animation: the open icons first, then the rest of the [shown] ones. */
    fun returnOrder(open: List<Int>, shown: Int): IntArray {
        val flying = open.toSet()
        return (open + (0 until shown).filter { it !in flying }).toIntArray()
    }
}
