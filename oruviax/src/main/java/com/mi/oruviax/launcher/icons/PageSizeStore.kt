package com.mi.oruviax.launcher.icons

import android.content.ContentValues
import android.content.Context
import android.content.SharedPreferences
import android.graphics.drawable.Drawable
import android.util.Log
import android.view.View
import android.view.ViewGroup
import com.mi.oruviax.launcher.tryDeoptimize
import com.mi.oruviax.launcher.tryLauncherAction
import java.util.WeakHashMap

/** Keep a supported footprint in the launcher's own database. The desktop
 * remains usable after disabling the module or updating the launcher. */
internal class PageSizeStore(private val host: IconHost, private val items: PageItems) {
    private val writer = host.require(HOME + "util.ContentWriter")
    private val full = items.info.getMethod("writeToValues", writer)
    private val values = writer.slot("mValues")
    private val build = items.info.getMethod("buildContentValues", Context::class.java)
    private val update = host.require(HOME + "model.ModelWriter\$UpdateItemRunnable")
    private val updatedItem = update.slot("mItem")
    private val run = update.getMethod("run")
    private val output = writer.getMethod("getValues", Context::class.java, String::class.java)
    private val writing = ThreadLocal<Any>()
    private val add = items.cell.getMethod("addViewToCellLayout", View::class.java,
        spanInt, spanInt, items.lp, spanBool)
    private val children = items.cell.getMethod("getShortcutsAndWidgets")
    private val dirty = items.cell.getMethod("isItemPlacementDirty")
    private val grids = listOf(items.cell.slot("mOccupied"), items.cell.slot("mTmpOccupied"))
    private val cells = grids.first().type.slot("cells")
    private val temporary = items.lp.getMethod("isUseTmpCoords")
    private val layoutSpan = items.lp.getMethod("setSpanXY", spanInt, spanInt)
    private val left = items.lp.slot("cellX")
    private val top = items.lp.slot("cellY")
    private val width = items.lp.slot("cellHSpan")
    private val height = items.lp.slot("cellVSpan")
    private val oplus = host.require(HOME + "OplusCellLayout")
    private val activity = oplus.getMethod("getActivityContext")
    private val loading = host.require(HOME + "Launcher").getMethod("isWorkspaceLoading")
    private val bindItems = loading.declaringClass.getDeclaredMethod("bindItems", List::class.java, spanBool, spanBool)
    private val screen = items.info.slot("screenId")
    private val parent = items.info.slot("container")
    private val id = items.info.slot("id")
    private val pending = oplus.getMethod("isResizeCommitPending")
    private val reordering = oplus.field("mIsInTempReorderState")
    private val frames = WeakHashMap<View, Boolean>()
    private val queued = WeakHashMap<View, Boolean>()
    private val released = WeakHashMap<View, MutableMap<String, PageTile>>()
    private val expanded = WeakHashMap<View, List<PageTile>>()
    private val waiting = WeakHashMap<View, Boolean>()
    private val controller = loading.declaringClass.getMethod("getDragController")
    private val dragging = controller.returnType.method("isDragging")
    private val bindings = listOf(items.bubble, items.group, items.containerView)
        .associateWith { it.getMethod("applyItemInfoToIconParams") }
    private val icon = items.bubble.getMethod("getIcon")
    private val applyIcon = items.bubble.getMethod("applyCompoundDrawables", Drawable::class.java)
    private val reload = items.bubble.getMethod("updateMorphIcon")
    private val preview = items.group.getMethod("updatePreviewItems")
    private var file: SharedPreferences? = null

    private fun sizes(context: Context) = file ?: context.applicationContext
        .getSharedPreferences("oruviax_page_spans", Context.MODE_PRIVATE).also { file = it }

    fun opened(frame: View) { frames[frame] = true }

    fun closed(frame: View, page: View?, item: Any?, commit: PageCommit?) {
        frames.remove(frame)
        if (page == null) return
        if (commit != null && item != null && items.accepts(item) && commit.matches(items.key(item), items.span(item))) {
            val edit = sizes(page.context).edit()
            val legacy = items.key(item, useContainerId = true)
            if (commit.key != legacy) edit.remove(legacy)
            if (commit.span.extended) edit.putInt(commit.key, commit.span.encode())
            else edit.remove(commit.key)
            edit.apply()
            if (commit.start.extended) {
                released.getOrPut(page) { mutableMapOf() }[commit.key] =
                    PageTile(items.x(item), items.y(item), commit.start, commit.start.native)
            }
        }
        schedule(page)
    }

    private fun normalize(item: Any?, row: ContentValues?) {
        if (item == null || row == null || !items.accepts(item)) return
        val actual = PageSpan(row.getAsInteger("spanX") ?: return, row.getAsInteger("spanY") ?: return)
        if (!actual.extended) return
        row.put("spanX", actual.native.x)
        row.put("spanY", actual.native.y)
    }

    private data class Child(val view: View, val item: Any?, val model: PageSpan?, val tile: PageTile)

    private fun child(view: View, prefs: SharedPreferences): Child? {
        val params = view.layoutParams
        if (!items.lp.isInstance(params) || temporary.invoke(params) == true) return null
        val x = left.getInt(params)
        val y = top.getInt(params)
        val span = PageSpan(width.getInt(params), height.getInt(params))
        val item = view.tag?.takeIf(items.info::isInstance)
        val model = item?.let(items::span)
        val supported = item != null && items.accepts(item) && bindings.keys.any { it.isInstance(view) }
        if (item != null && (items.x(item) != x || items.y(item) != y)) return null
        if (!supported || model == null) {
            if (model != null && model != span) return null
            return Child(view, item, model, PageTile(x, y, span))
        }
        val key = items.key(item)
        val saved = PageSpan.decode(prefs.getInt(key, 0)) ?: if (items.shortcut.isInstance(item)) {
            PageSpan.decode(prefs.getInt(items.key(item, useContainerId = true), 0))
        } else null
        // A stale native frame can shrink the model while the view still
        // covers its old cells. Do not expand an unrelated replacement view.
        if (model != span && !(span.extended && model == span.native) &&
            !(model.extended && span == model.native)) return null
        val desired = when {
            model.extended -> model
            saved?.native == model -> saved
            else -> model
        }
        return Child(view, item, model, PageTile(x, y, span, model.native, desired))
    }

    /** The fork's free folder wrote its sizes into the launcher's own rows, which this store cuts to 2x2 on the next
     * write. A settled extension without a record of its own is one of those, so it gets its record here. */
    private fun remember(entries: List<Child>, result: List<PageSpan>, prefs: SharedPreferences) {
        val edit = prefs.edit()
        var found = 0
        for ((index, entry) in entries.withIndex()) {
            val item = entry.item?.takeIf(items::accepts) ?: continue
            if (entry.model?.extended != true || result[index] != entry.model) continue
            val key = items.key(item)
            if (prefs.contains(key) || prefs.contains(items.key(item, useContainerId = true))) continue
            edit.putInt(key, entry.model.encode())
            found++
        }
        if (found > 0) {
            edit.apply()
            Log.i("OruviaX-Icons", "Kept the size of $found extended desktop items")
        }
    }

    private fun refresh(view: View) {
        bindings.entries.first { it.key.isInstance(view) }.value.invoke(view)
        if (items.bubble.isInstance(view)) {
            icon.invoke(view)?.let { applyIcon.invoke(view, it) }
            reload.invoke(view)
        }
        if (items.group.isInstance(view)) {
            val restore = items.restoreFolder
            if (restore != null) restore(view) else preview.invoke(view)
        }
        view.requestLayout()
        view.invalidate()
    }

    private fun reconcile(page: View, incoming: List<PagePlacement> = emptyList()): Boolean {
        if (!page.isAttachedToWindow || !oplus.isInstance(page)) return true
        val launcher = activity.invoke(page) ?: return false
        if (frames.isNotEmpty() || (incoming.isEmpty() && loading.invoke(launcher) == true) || dirty.invoke(page) == true ||
            pending.invoke(page) == true || reordering?.getBoolean(page) == true ||
            dragging?.invoke(controller.invoke(launcher)) == true) return false
        val group = children.invoke(page) as? ViewGroup ?: return false
        val limit = items.limit(page, 0, 0)
        if (!limit.valid) return false
        val prefs = sizes(page.context)
        val entries = List(group.childCount) { child(group.getChildAt(it), prefs) ?: return false }
        val tiles = entries.map { it.tile }
        if (incoming.isNotEmpty() && tiles.any { it.x < 0 || it.y < 0 ||
                !it.current.fits(PageSpan(limit.x - it.x, limit.y - it.y)) }) return false
        val previous = released[page]
        val old = if (previous == null) emptyList() else entries.mapNotNull { entry ->
            val item = entry.item?.takeIf(items::accepts) ?: return@mapNotNull null
            previous[items.key(item)]?.takeIf {
                it.x == entry.tile.x && it.y == entry.tile.y &&
                    it.current.fits(PageSpan(limit.x - it.x, limit.y - it.y))
            }
        }
        if (old.isEmpty() && tiles.none { it.home != it.current || it.desired != it.home }) {
            released.remove(page)
            expanded.remove(page)
            waiting.remove(page)
            return true
        }
        @Suppress("UNCHECKED_CAST")
        val maps = grids.map { cells.get(it.get(page)) as Array<BooleanArray> }
        if (maps.any { it.size < limit.x || it.take(limit.x).any { col -> col.size < limit.y } }) return false
        val result = if (incoming.isEmpty()) {
            PageGrid.resolve(limit, tiles) { x, y -> maps.any { it[x][y] } } ?: return false
        } else {
            // Only shrink before the collision check. Trying to expand saved
            // tiles now could consume the cells about to be bound.
            entries.map { entry ->
                val item = entry.item
                if (item == null || entry.tile.home == entry.tile.current) entry.tile.current
                else entry.tile.beforeBind(id.getInt(item), screen.getInt(item), incoming)
            }.also { if (it.indices.all { i -> it[i] == tiles[i].current }) return true }
        }
        val changes = entries.indices.filter { i ->
            tiles[i].current != result[i] || (entries[i].model != null && entries[i].model != result[i])
        }
        fun assign(index: Int, model: PageSpan, layout: PageSpan) {
            val entry = entries[index]
            items.setSpan.invoke(entry.item, model.x, model.y)
            layoutSpan.invoke(entry.view.layoutParams, layout.x, layout.y)
        }
        try {
            PageGrid.apply(tiles, result, maps, old) {
                for (i in changes) assign(i, result[i], result[i])
                for (i in changes) refresh(entries[i].view)
            }
            remember(entries, result, prefs)
            released.remove(page)
            val active = tiles.mapIndexedNotNull { i, tile ->
                if (tile.home == result[i]) null else tile.copy(current = result[i])
            }
            if (active.isEmpty()) expanded.remove(page) else expanded[page] = active
            if (tiles.indices.any { tiles[it].desired != result[it] }) waiting[page] = true
            else waiting.remove(page)
        } catch (failure: Throwable) {
            for (i in changes) tryLauncherAction("roll back desktop tile") {
                assign(i, entries[i].model!!, tiles[i].current)
            }
            for (i in changes) tryLauncherAction("rebind desktop tile") { refresh(entries[i].view) }
            throw failure
        }
        return true
    }

    // One pass per settled page, always reading the latest model and preference.
    private fun schedule(page: View, attempts: Int = 60) {
        if (queued.containsKey(page)) return
        val task = Runnable {
            queued.remove(page)
            tryLauncherAction("reconcile desktop spans") {
                if (!reconcile(page) && attempts > 0) schedule(page, attempts - 1)
            }
        }
        queued[page] = true
        page.postDelayed(task, if (attempts == 60) 16L else 100L)
    }

    fun install() = with(host) {
        if (items.apps) bind("move extended icons into folders") { installFolderInsert(items) { file } }
        // ModelWriter creates the partial row on a worker from the live item.
        // Alter the outgoing values only, never shrink the live item to write it.
        after(full) { call, _ -> call.getArg(0)?.let { normalize(call.thisObject, values.get(it) as? ContentValues) } }
        after(build) { call, result -> normalize(call.thisObject, result as? ContentValues) }
        around(run) { call ->
            val previous = writing.get()
            writing.set(updatedItem.get(call.thisObject))
            try { call.proceed() } finally {
                if (previous == null) writing.remove() else writing.set(previous)
            }
        }
        after(output) { _, result -> normalize(writing.get(), result as? ContentValues) }
        check(installed(full, build, run, output))
        api.tryDeoptimize(run)
        api.tryDeoptimize(items.info.getMethod("onAddToDatabase", writer))
        // bindItems checks isOccupied before addViewToCellLayout. Waiting
        // for addView can cause a valid incoming shortcut to be discarded.
        around(bindItems) { call ->
            if (expanded.isNotEmpty()) tryLauncherAction("release occupied extension cells before binding") {
                val incoming = (call.getArg(0) as List<*>).mapNotNull { item ->
                    if (item == null || !items.info.isInstance(item) || parent.getInt(item) != -100) null
                    else PagePlacement(id.getInt(item), screen.getInt(item), items.x(item), items.y(item), items.span(item))
                }
                if (incoming.isNotEmpty()) for (page in expanded.keys.toList()) {
                    schedule(page)
                    reconcile(page, incoming)
                }
            }
            call.proceed()
        }
        api.tryDeoptimize(bindItems)
        after(add) { call, result ->
            val page = call.thisObject as? View ?: return@after
            if (result != true || call.getArg(4) != true || !oplus.isInstance(page)) return@after
            // A late widget or application can land on previously borrowed cells.
            schedule(page)
        }
        check(installed(add, bindItems))
        // Removing a shortcut or widget may free the last cell required by
        // a stored size. Wait until the launcher has finished removing it.
        after(items.cell.getMethod("markCellsAsUnoccupiedForView", View::class.java)) { call, _ ->
            val page = call.thisObject as? View ?: return@after
            if (waiting.containsKey(page)) schedule(page)
        }
        // The launcher clears the permanent grid on a full rebind but leaves its
        // temporary copy intact. Release only cells lent by this module.
        after(items.cell.getMethod("removeAllViewsInLayout")) { call, _ ->
            val page = call.thisObject as? View ?: return@after
            waiting.remove(page)
            val previous = expanded.remove(page) ?: return@after
            if ((children.invoke(page) as ViewGroup).childCount != 0) return@after
            @Suppress("UNCHECKED_CAST")
            val maps = grids.map { cells.get(it.get(page)) as Array<BooleanArray> }
            for (tile in previous) tile.cells(tile.current) { x, y ->
                if (maps[0].getOrNull(x)?.getOrNull(y) == false &&
                    (x >= tile.x + tile.home.x || y >= tile.y + tile.home.y)) maps[1][x][y] = false
            }
        }
        for (method in items.cell.methodsNamed("onDrop", "revertTempState", "commitTempPlacement")) {
            after(method) { call, _ ->
                val page = call.thisObject as? View ?: return@after
                if (oplus.isInstance(page)) schedule(page)
            }
        }
    }
}
