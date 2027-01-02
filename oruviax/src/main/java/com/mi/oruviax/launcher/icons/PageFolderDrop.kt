package com.mi.oruviax.launcher.icons

import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import android.view.View
import com.mi.oruviax.launcher.tryDeoptimize
import com.mi.oruviax.launcher.tryLauncherAction

/** Only the destination app is being replaced. A rejected folder drop must
 * leave the original placement coordinates available to Workspace. */
internal data class FolderAnchor(val x: Int, val y: Int, val size: PageSpan) {
    fun covers(column: Int, row: Int) = size.extended && x >= 0 && y >= 0 &&
        column in x until x + size.x && row in y until y + size.y

    fun withTarget(cells: IntArray, drop: () -> Any?): Any? {
        val left = cells[0]
        val top = cells[1]
        cells[0] = x
        cells[1] = y
        var accepted = false
        try {
            val result = drop()
            accepted = result == true
            return result
        } finally {
            if (!accepted) {
                cells[0] = left
                cells[1] = top
            }
        }
    }
}

/** A delayed folder insertion is valid only for the same icon and the
 * same saved size. A failed drop or a newer edit must win. */
internal data class PendingFolderInsert(val key: String, val value: Int) {
    fun committed(folderId: Int, parent: Int, actualKey: String, current: Int, member: Boolean) =
        folderId >= 0 && parent == folderId && actualKey == key && current == value && member
}

internal fun IconHost.installFolderCreation(items: PageItems) {
    val workspace = require(HOME + "Workspace")
    val merge = workspace.methodsNamed("createUserFolderIfNecessary").single {
        it.parameterCount == 9 && it.parameterTypes[2] == items.cell &&
            it.parameterTypes[3] == IntArray::class.java && it.returnType == spanBool
    }
    val factory = require(LAUNCHER).declaredMethods.single {
        it.returnType == items.group && it.parameterTypes.contentEquals(
            arrayOf(items.cell, *Array(8) { spanInt }, String::class.java, spanBool))
    }
    val child = items.cell.getMethod("getChildAt", spanInt, spanInt)
    val hotseat = require(HOME + "Hotseat")
    val pending = ThreadLocal<Pair<Any, FolderAnchor>>()
    around(merge) { call ->
        val board = call.getArg(2) ?: return@around call.proceed()
        val cells = call.getArg(3) as? IntArray ?: return@around call.proceed()
        // Leave stacks, the dock, and non-desktop containers to the launcher.
        if (!items.appReady || call.getArg(1) != -100 || call.getArg(6) == true || call.getArg(7) == true ||
            hotseat.isInstance(board) || cells.size < 2 || cells[0] < 0 || cells[1] < 0) return@around call.proceed()
        val target = child.invoke(board, cells[0], cells[1]) as? View ?: return@around call.proceed()
        val tag = target.tag
        if (target === call.getArg(0) || !items.bubble.isInstance(target) || tag == null ||
            !items.app.isInstance(tag) || !items.accepts(tag)) return@around call.proceed()
        val anchor = FolderAnchor(items.x(tag), items.y(tag), items.span(tag))
        if (!anchor.covers(cells[0], cells[1]) || child.invoke(board, anchor.x, anchor.y) !== target)
            return@around call.proceed()
        val previous = pending.get()
        pending.set(board to anchor)
        try { anchor.withTarget(cells) { call.proceed() } } finally {
            if (previous == null) pending.remove() else pending.set(previous)
        }
    }
    around(factory) { call ->
        val (board, anchor) = pending.get() ?: return@around call.proceed()
        if (board !== call.getArg(0) || call.getArg(1) != -100 ||
            call.getArg(3) != anchor.x || call.getArg(4) != anchor.y ||
            call.getArg(5) != anchor.size.x || call.getArg(6) != anchor.size.y) return@around call.proceed()
        // The launcher copies the app's live dimensions into the new FolderInfo before
        // inserting it. The new folder has no saved extension of its own.
        val args = Array<Any?>(factory.parameterCount) { call.getArg(it) }
        args[5] = anchor.size.native.x
        args[6] = anchor.size.native.y
        call.proceed(args)
    }
    check(installed(merge, factory))
    api.tryDeoptimize(merge)
    deopt(workspace.name, "onDrop", "onDropExternal")
}

internal fun IconHost.installFolderInsert(items: PageItems, settings: () -> SharedPreferences?) {
    val insert = items.folder.getMethod("add", items.app, spanInt, spanBool, spanBool)
    val create = require(FOLDER + "FolderPagedView").getMethod("createNewView", items.info)
    val setLayout = items.lp.getMethod("setSpanXY", spanInt, spanInt)
    val minimum = items.info.getMethod("setMinSpanXY", spanInt, spanInt)
    val contents = items.folder.slot("contents")
    val id = items.info.slot("id")
    val parent = items.info.slot("container")
    val type = items.info.slot("itemType")
    fun saved(item: Any): PendingFolderInsert? {
        if (!items.appReady || !items.app.isInstance(item) || type.getInt(item) != 0 ||
            id.getInt(item) < 0 || Looper.myLooper() != Looper.getMainLooper()) return null
        val file = settings() ?: return null
        val key = items.key(item)
        val value = file.getInt(key, 0)
        return if (PageSpan.decode(value) != null) PendingFolderInsert(key, value) else null
    }
    after(create) { call, result ->
        val view = result as? View ?: return@after
        val tag = call.getArg(0) ?: return@after
        if (view.parent == null && items.lp.isInstance(view.layoutParams) && saved(tag) != null) {
            setLayout.invoke(view.layoutParams, 1, 1)
        }
    }
    after(insert) { call, _ ->
        val folder = call.thisObject ?: return@after
        val item = call.getArg(0) ?: return@after
        val saved = saved(item) ?: return@after
        // The launcher can call add before updating container or completing
        // the drag animation. Preserve the original span for its scale math.
        Handler(Looper.getMainLooper()).post {
            tryLauncherAction("settle extended icon in folder") {
                val file = settings() ?: return@tryLauncherAction
                if (!saved.committed(id.getInt(folder), parent.getInt(item), items.key(item),
                    file.getInt(saved.key, 0), (contents.get(folder) as List<*>).any { it === item }))
                    return@tryLauncherAction
                items.setSpan.invoke(item, 1, 1)
                minimum.invoke(item, 1, 1)
                file.edit().remove(saved.key).apply()
            }
        }
    }
    check(installed(insert, create))
    api.tryDeoptimize(insert)
    deopt(items.folder.name, "add")
    deopt(items.group.name, "onDropImpl", "performCreateAnimation", "performCreateAnimationBatch")
    deopt(FOLDER + "big.FolderDropManager", "onDrop", "onDropFolder")
    deopt(FOLDER + "FolderPagedView", "createAndAddViewForRank")
}
