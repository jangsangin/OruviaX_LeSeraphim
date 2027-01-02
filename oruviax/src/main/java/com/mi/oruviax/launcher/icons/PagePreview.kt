package com.mi.oruviax.launcher.icons

/** The last slot stacks up to four items, unless only one item is left. */
internal class PagePreview(span: PageSpan) {
    private val slots = span.previewColumns * span.previewRows
    private val stride = slots - 1

    init { require(span.extended && stride > 0) }

    fun pages(count: Int): Int = if (count <= slots) 1 else 1 + (count - 2) / stride

    // The stack occupies the last slot only when another full preview
    // exists. A single trailing item belongs to the preceding page.
    fun pageForRank(rank: Int, count: Int): Int? =
        if (rank in 0 until count) minOf(rank / stride, pages(count) - 1) else null

    fun closeFrom(open: Int, capacity: Int, count: Int): Int {
        if (open <= 0 || capacity <= 0) return 0
        return minOf(open.toLong() * capacity / stride, (pages(count) - 1).toLong()).toInt()
    }

    /** Match the open views by database ID. A single desktop page can show
     * several open pages, including part of the next one in its last stack.
     * Only real children belong in the native animator. */
    data class TransitionLayout(
        val page: Int, val previewIds: List<Int>, val moving: List<Int?>, val stationary: List<Int>,
    )

    fun transitionLayout(
        open: Int, capacity: Int, contents: List<Int>, children: List<Int>, sourcePage: Int? = null,
    ): TransitionLayout? {
        if (open < 0 || capacity <= 0 || contents.size <= minOf(capacity, slots) || children.isEmpty() ||
            children.size > capacity || open.toLong() * capacity >= contents.size) return null
        // Opening starts on the preview the user actually tapped. Several
        // preview pages can lead to the same open grid, so this isn't the
        // inverse of closeFrom.
        val page = sourcePage ?: closeFrom(open, capacity, contents.size)
        if (page !in 0 until pages(contents.size)) return null
        val start = open * capacity
        val expected = contents.subList(start, start + minOf(capacity, contents.size - start))
        val real = children.toSet()
        if (real.size != children.size || real.size != expected.size || expected.any { it !in real } ||
            contents.any { it < 0 } || contents.toSet().size != contents.size) return null
        val window = window(page, contents.size)
        val visible = contents.subList(window.start, window.end).toList()
        val positions = visible.withIndex().associate { it.value to it.index }
        // A null slot is a real child outside this closed preview. The helper can
        // shrink that child towards the end of the stack without swapping art.
        val moving = children.map { positions[it] }
        if (moving.all { it == null }) return null
        val stationary = visible.indices.filter { visible[it] !in real }
        return TransitionLayout(page, visible, moving, stationary)
    }

    data class Window(val start: Int, val stack: Int, val end: Int)

    fun window(page: Int, count: Int, openCapacity: Int? = null): Window {
        if (page < 0 || count <= 0 || (openCapacity == null && page >= pages(count))) return Window(0, 0, 0)
        val step = openCapacity ?: stride
        if (step <= 0) return Window(0, 0, 0)
        val start = minOf(count.toLong(), page.toLong() * step).toInt()
        val amount = minOf(count - start, openCapacity ?: (stride + 4))
        val direct = if (amount <= slots) amount else stride
        return Window(start, start + direct, start + minOf(amount, direct + 4))
    }
}
