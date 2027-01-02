package com.mi.oruviax.launcher.icons

/** A snapshot of one settled page. The launcher owns every origin and every
 * native cell. Only the area beyond a native rectangle can be borrowed. */
internal data class PageTile(
    val x: Int, val y: Int, val current: PageSpan,
    val home: PageSpan = current, val desired: PageSpan = current,
) {
    inline fun cells(size: PageSpan, visit: (Int, Int) -> Unit) {
        for (i in x until x + size.x) for (j in y until y + size.y) visit(i, j)
    }

    /** An incoming desktop item has priority over a borrowed cell. Never
     * release the native footprint or react to a rebind of the same item. */
    fun beforeBind(id: Int, screen: Int, incoming: List<PagePlacement>): PageSpan {
        if (current == home || id < 0) return current
        for (item in incoming) {
            if (item.screen != screen || item.id == id || item.x < 0 || item.y < 0 || !item.span.valid) continue
            val right = item.x.toLong() + item.span.x
            val bottom = item.y.toLong() + item.span.y
            if (right <= x || bottom <= y || item.x >= x + current.x || item.y >= y + current.y) continue
            if (right > x + home.x || bottom > y + home.y) return home
        }
        return current
    }
}

internal data class PagePlacement(val id: Int, val screen: Int, val x: Int, val y: Int, val span: PageSpan)

internal object PageGrid {
    fun resolve(limit: PageSpan, tiles: List<PageTile>, occupied: (Int, Int) -> Boolean): List<PageSpan>? {
        if (!limit.valid) return null
        val owners = IntArray(limit.x * limit.y) { -1 }
        val borrowed = BooleanArray(owners.size)
        val result = tiles.map { it.home }.toMutableList()
        for ((index, tile) in tiles.withIndex()) {
            val room = PageSpan(limit.x - tile.x, limit.y - tile.y)
            if (tile.x < 0 || tile.y < 0 || !tile.current.fits(room) || !tile.home.fits(tile.current)) return null
            tile.cells(tile.home) { x, y ->
                val k = y * limit.x + x
                if (owners[k] != -1) return null
                owners[k] = index
            }
            if (tile.current != tile.home) tile.cells(tile.current) { x, y ->
                borrowed[y * limit.x + x] = true
            }
        }
        // Preserve already displayed extensions before trying remembered sizes.
        for (existing in listOf(true, false)) for ((index, tile) in tiles.withIndex()) {
            if ((tile.current != tile.home) != existing || tile.desired == tile.home) continue
            val room = PageSpan(limit.x - tile.x, limit.y - tile.y)
            if (!tile.desired.canRestore(tile.home, room) { dx, dy ->
                    val x = tile.x + dx
                    val y = tile.y + dy
                    val k = y * limit.x + x
                    owners[k] == -1 && (borrowed[k] || !occupied(x, y))
                }) continue
            result[index] = tile.desired
            tile.cells(tile.desired) { x, y -> owners[y * limit.x + x] = index }
        }
        return result
    }

    /** Only touch cells belonging to an extension. Restore both maps exactly
     * on failure, including any differences the launcher had before the edit. */
    fun apply(tiles: List<PageTile>, result: List<PageSpan>, maps: List<Array<BooleanArray>>,
              released: List<PageTile> = emptyList(), bind: () -> Unit) {
        val before = maps.map { map -> Array(map.size) { map[it].clone() } }
        try {
            for (map in maps) {
                val affected = Array(map.size) { BooleanArray(map[it].size) }
                for (old in released) old.cells(old.current) { x, y ->
                    if (x >= old.x + old.home.x || y >= old.y + old.home.y) affected[x][y] = true
                }
                for ((i, tile) in tiles.withIndex()) {
                    if (tile.current != tile.home || result[i] != tile.home) {
                        tile.cells(tile.current) { x, y -> affected[x][y] = true }
                        tile.cells(result[i]) { x, y -> affected[x][y] = true }
                    }
                }
                for (x in affected.indices) for (y in affected[x].indices) {
                    if (affected[x][y]) map[x][y] = false
                }
                for ((i, tile) in tiles.withIndex()) tile.cells(result[i]) { x, y ->
                    if (affected[x][y]) map[x][y] = true
                }
            }
            bind()
        } catch (failure: Throwable) {
            maps.forEachIndexed { i, map ->
                map.forEachIndexed { x, column -> before[i][x].copyInto(column) }
            }
            throw failure
        }
    }
}

internal data class PageCommit(val key: String, val start: PageSpan, val span: PageSpan) {
    fun matches(actualKey: String, actual: PageSpan) = key == actualKey && span == actual
    companion object {
        fun released(key: String, start: PageSpan, end: PageSpan, cancelled: Boolean): PageCommit? =
            if (!cancelled && start != end && end.valid) PageCommit(key, start, end) else null
    }
}
