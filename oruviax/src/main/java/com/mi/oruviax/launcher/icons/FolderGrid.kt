package com.mi.oruviax.launcher.icons

import android.view.View
import android.view.ViewGroup
import java.util.WeakHashMap
import kotlin.math.roundToInt

private data class Grid(val x: Int, val y: Int) {
    val capacity get() = x * y
    fun adapt(size: CellSize, target: Grid) = CellSize(
        (size.width * x.toFloat() / target.x).roundToInt().coerceAtLeast(1),
        (size.height * minOf(1f, y.toFloat() / target.y)).roundToInt().coerceAtLeast(1)
    )
}
private data class PageMeasure(val native: CellSize, val applied: CellSize)

/** Only the paged content owns the new capacity. The closed preview keeps its own organizer. */
internal fun IconHost.installGrid(config: IconSettings, pending: ThreadLocal<CellSize>, refresh: (View) -> Unit) {
    val paged = require(FOLDER + "FolderPagedView")
    val organizer = paged.slot("mOrganizer")
    val limits = organizer.type
    val x = limits.slot("mMaxCountX")
    val y = limits.slot("mMaxCountY")
    val count = limits.slot("mMaxItemsPerPage")
    val columns = paged.slot("mGridCountX")
    val rows = paged.slot("mGridCountY")
    val cell = require(HOME + "CellLayout")
    val width = cell.slot("mCellWidth")
    val height = cell.slot("mCellHeight")
    val cx = cell.slot("mCountX")
    val cy = cell.slot("mCountY")
    val resize = checkNotNull(cell.method("setCellDimensions", Integer.TYPE, Integer.TYPE))
    val setGrid = checkNotNull(cell.method("setGridSize", Integer.TYPE, Integer.TYPE))
    check(listOf(x, y, count, columns, rows, cx, cy, width, height).all { it.type == Integer.TYPE })
    val desired = paged.method("getDesiredFoldCellSize")
    val first = desired?.returnType?.field("first", "a")
    val second = desired?.returnType?.field("second", "b")
    val target = Grid(config[IconValue.Columns], config[IconValue.Rows])
    val original = WeakHashMap<View, Grid>()
    val sizes = WeakHashMap<View, PageMeasure>()

    fun prepare(view: View): Grid? {
        val model = organizer.get(view) ?: return null
        val native = Grid(x.getInt(model), y.getInt(model))
        if (native.x <= 0 || native.y <= 0 || count.getInt(model) <= 0) return null
        if (native != target || view !in original) original[view] = native
        x.setInt(model, target.x)
        y.setInt(model, target.y)
        count.setInt(model, target.capacity)
        columns.setInt(view, target.x)
        rows.setInt(view, target.y)
        return original[view]
    }
    fun sizePage(page: View, grid: Grid) {
        if (!cell.isInstance(page)) return
        val current = CellSize(width.getInt(page), height.getInt(page))
        if (current.width <= 0 || current.height <= 0) return
        val source = sizes[page]?.takeIf { it.applied == current }?.native ?: current
        val size = grid.adapt(source, target)
        if (size != current) resize.invoke(page, size.width, size.height)
        if (cx.getInt(page) != target.x || cy.getInt(page) != target.y) setGrid.invoke(page, target.x, target.y)
        sizes[page] = PageMeasure(source, size)
    }
    val adapters = listOfNotNull(paged, type(FOLDER + "OplusFolderPagedView"))
    val prepareMethods = adapters.flatMap { it.methodsNamed("setupContentDimensions", "bindItems") }
    val createMethods = adapters.flatMap { it.methodsNamed("createAndAddNewPage") }.filter {
        cell.isAssignableFrom(it.returnType)
    }
    check(prepareMethods.isNotEmpty() && createMethods.isNotEmpty())
    createMethods.forEach { method ->
        around(method) { call ->
            val view = call.thisObject as View
            prepare(view)
            val page = call.proceed()
            // Oplus can replace the organizer during inflation.
            if (page is View) prepare(view)?.let { sizePage(page, it) }
            page
        }
    }
    prepareMethods.forEach { method ->
        around(method) { call ->
            val view = call.thisObject as ViewGroup
            val grid = prepare(view) ?: return@around call.proceed()
            val previous = pending.get()
            val estimate = runCatching {
                val pair = desired?.invoke(view) ?: return@runCatching null
                val w = first?.get(pair) as? Number ?: return@runCatching null
                val h = second?.get(pair) as? Number ?: return@runCatching null
                grid.adapt(CellSize(w.toInt(), h.toInt()), target)
            }.getOrNull()
            if (estimate != null) pending.set(estimate)
            try {
                val result = call.proceed()
                for (i in 0 until view.childCount) {
                    val page = view.getChildAt(i)
                    sizePage(page, original[view] ?: grid)
                    refresh(page)
                }
                result
            } finally {
                if (previous == null) pending.remove() else pending.set(previous)
            }
        }
    }
    val ext = type(FOLDER + "FolderPagedViewExtImpV2")
    val host = ext?.field("mHostView")
    val delegates = if (host != null) ext.methodsNamed("arrangeChildren") else emptyList()
    delegates.forEach { method ->
        around(method) { call ->
            val view = host?.get(call.thisObject) as? ViewGroup ?: return@around call.proceed()
            val native = original[view] ?: return@around call.proceed()
            if (native == target) return@around call.proceed()
            // The launcher discards existing pages if their dimensions differ from the device profile.
            // Expose native counts just for that check. setupContentDimensions resets them before bind.
            val borrowed = ArrayList<View>()
            try {
                for (i in 0 until view.childCount) {
                    val page = view.getChildAt(i)
                    if (page !in sizes || cx.getInt(page) != target.x || cy.getInt(page) != target.y) continue
                    borrowed.add(page)
                    cx.setInt(page, native.x)
                    cy.setInt(page, native.y)
                }
                call.proceed()
            } finally {
                for (page in borrowed) if (cx.getInt(page) == native.x && cy.getInt(page) == native.y) {
                    cx.setInt(page, target.x)
                    cy.setInt(page, target.y)
                }
            }
        }
    }
    if (delegates.isEmpty()) paged.methodsNamed("arrangeChildren").forEach { method ->
        after(method) { call, _ ->
            val view = call.thisObject as ViewGroup
            val grid = original[view] ?: return@after
            for (i in 0 until view.childCount) sizePage(view.getChildAt(i), grid)
            refresh(view)
        }
    }
    (adapters + listOfNotNull(ext)).forEach {
        deopt(it.name, "arrangeChildren", "bindItems", "createAndAddNewPage",
            "setupContentDimensions", "createAndAddViewForRank")
    }
    deopt(FOLDER + "Folder", "rearrangeChildren", "onDropCompleted")
}
