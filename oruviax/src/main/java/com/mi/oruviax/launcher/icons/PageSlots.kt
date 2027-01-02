package com.mi.oruviax.launcher.icons

/** The adapter binds a square child for each adapter entry, including empty cells. */
internal class PageSlots(val span: PageSpan) {
    val columns = if (span.y == 1) span.previewColumns else span.x
    val rows = if (span.x == 1) span.previewRows else span.y
    val count = columns * rows

    fun <T> needsLayout(contents: List<T>, rank: (T) -> Int) =
        span.extended || contents.size > count || contents.any { rank(it) >= count }

    data class Geometry(val icon: Int, val inset: Int, val left: Int, val top: Int)

    fun geometry(width: Int, height: Int): Geometry? {
        if (!span.valid) return null
        val step = minOf(width / columns, height / rows)
        if (step <= 0) return null
        val inset = step / 10
        return Geometry(step - inset * 2, inset, (width - step * columns) / 2, (height - step * rows) / 2)
    }

    /** Position zero opens the app. Reserve explicit ranks first so an invalid
     * or duplicate rank can never displace another shortcut. Keep the tail
     * for the writer, and expose only the visible prefix to RecyclerView. */
    fun <T : Any> arrange(app: T, contents: List<T>, rank: (T) -> Int): List<T?> {
        val slots = MutableList<T?>(maxOf(count, contents.count { it !== app } + 1)) { null }
        slots[0] = app
        val pending = ArrayList<T>()
        for (entry in contents) {
            if (entry === app) continue
            val index = rank(entry)
            if (index !in 1 until 32 * 32 || slots.getOrNull(index) != null) {
                pending.add(entry)
                continue
            }
            while (slots.size <= index) slots.add(null)
            slots[index] = entry
        }
        var next = 1
        for (entry in pending) {
            while (slots[next] != null) next++
            slots[next] = entry
        }
        return slots
    }
}
