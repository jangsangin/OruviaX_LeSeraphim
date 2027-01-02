package com.mi.oruviax.launcher.icons

import android.content.Context
import com.mi.oruviax.launcher.tryDeoptimize

/** Keep the launcher's GridAdapter and its native popup, drag and click handlers. */
internal fun IconHost.installPageShortcuts(items: PageItems) {
    val view = items.containerView
    val state = require(view.name + "\$ContainerState")
    val show = items.shortcut.getMethod("getContainerShowList", state, spanBool, spanBool)
    val model = items.shortcut.slot("mItems")
    val app = items.shortcut.getMethod("getApplicationItem")
    val rank = items.info.slot("rank")
    val entry = require(HOME + "viewcontainer.ContainerAdapterInfo")
    val create = entry.getDeclaredConstructor().apply { isAccessible = true }
    val setState = entry.getMethod("setState", state)
    val setItem = entry.getMethod("setWorkspaceItemInfo", items.app)
    val getItem = entry.getMethod("getWorkspaceItemInfo")
    val type = entry.getMethod("getViewType").returnType
    val setType = entry.getMethod("setViewType", type)
    val occupied = type.getField("TYPE_ITEM")
    val empty = type.getField("TYPE_PLACE_HOLDER")
    val adapter = require(HOME + "viewcontainer.GridAdapter")
    val adapterInfo = adapter.slot("mInfo")
    val rows = adapter.getMethod("getShowItems")
    val save = view.getMethod("updateRankAndSaveToDb")
    val replace = view.getMethod("replaceToBubbleTextView", spanBool, spanBool)
    val viewInfo = view.slot("mInfo")
    val init = view.getMethod("initViews", Context::class.java, items.shortcut, spanBool)
    val shape = view.slot("mInitShapeArea")
    val getState = view.getMethod("getState")
    val saving = ThreadLocal<Any>()

    fun row(mode: Any, item: Any?) = create.newInstance().also {
        setState.invoke(it, mode)
        setItem.invoke(it, item)
        setType.invoke(it, (if (item == null) empty else occupied).get(null))
    }

    fun plan(info: Any): Pair<Int, List<Any?>>? {
        if (!items.appReady || !items.accepts(info)) return null
        val span = items.span(info)
        if (!span.valid || span.x == 1 && span.y == 1) return null
        val grid = PageSlots(span)
        val contents = (model.get(info) as List<*>).filterNotNull()
        // Normal layouts remain native unless the previous grid has overflow.
        if (!grid.needsLayout(contents, rank::getInt)) return null
        val application = app.invoke(info) ?: return null
        return grid.count to grid.arrange(application, contents, rank::getInt)
    }
    // With no initial shape, initViews compacts every rank before it asks
    // for the display list. Request the normal initial bind for sparse grids.
    around(init) { call ->
        val info = call.getArg(1)!!
        if (call.getArg(2) == false && shape.get(call.thisObject) == null &&
            (model.get(info) as List<*>).size > 1 && plan(info) != null) {
            call.proceed(arrayOf(call.getArg(0), info, true))
        } else call.proceed()
    }
    around(show) { call ->
        val (count, cells) = plan(call.thisObject!!) ?: return@around call.proceed()
        val mode = call.getArg(0)!!
        ArrayList<Any>(count).apply {
            for (index in 0 until count) add(row(mode, cells[index]))
        }
    }

    // The launcher deletes every model entry missing from getShowItems() on save.
    // Its bubble conversion also treats an entirely hidden tail as an empty
    // container. Supply both checks a private, complete list. Explicitly removed
    // shortcuts have already left mItems and cannot be resurrected here.
    for (method in listOf(save, replace)) {
        around(method) { call ->
            val previous = saving.get()
            saving.set(call.thisObject!!)
            try { call.proceed() } finally { if (previous == null) saving.remove() else saving.set(previous) }
        }
        api.tryDeoptimize(method)
    }
    around(rows) { call ->
        val visible = call.proceed() as? List<*> ?: return@around null
        val container = saving.get() ?: return@around visible
        val info = adapterInfo.get(call.thisObject) ?: return@around visible
        if (viewInfo.get(container) !== info) return@around visible
        val (_, cells) = plan(info) ?: return@around visible
        if (cells.size <= visible.size) return@around visible
        val mode = getState.invoke(container) ?: return@around visible
        val shown = visible.mapNotNull { getItem.invoke(it) }
        ArrayList<Any?>(cells.size).apply {
            addAll(visible)
            for (i in visible.size until cells.size) {
                val extra = cells[i]?.takeUnless { item -> shown.any { it === item } }
                add(row(mode, extra))
            }
        }
    }
    check(installed(init, show, save, replace, rows))
    deopt(view.name, "initViews", "onLayout", "updateLayoutParams\$1",
        "applyItemInfoToIconParams", "inRecyclerIconRectArea", "getLastItemRectInDragLayer")
    deopt(adapter.name, "updateData", "onBindViewHolder")
}
