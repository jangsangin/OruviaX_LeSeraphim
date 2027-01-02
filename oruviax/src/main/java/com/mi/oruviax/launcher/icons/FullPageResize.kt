package com.mi.oruviax.launcher.icons

import android.graphics.Matrix
import android.graphics.Rect
import android.util.Log
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import com.mi.oruviax.launcher.reportLauncherFailure
import com.mi.oruviax.launcher.tryDeoptimize
import com.mi.oruviax.launcher.tryLauncherAction
import com.mi.oruviax.seraphim.launcher.FolderStretch
import java.lang.reflect.Method
import java.lang.reflect.Modifier
import java.util.WeakHashMap
import kotlin.math.abs
import kotlin.math.roundToInt

private const val FRAME = "com.android.launcher.layout.ItemResizeFrame"
internal val spanInt = Int::class.javaPrimitiveType!!
internal val spanBool = Boolean::class.javaPrimitiveType!!

/** Freeze the two options until launcher restart. In particular, switching off
 * mid-drag must not leave an extended ItemInfo without a compatible writer. */
internal fun IconHost.installFullPageResize() {
    val items = PageItems(this, settings[IconOption.FullPageApps], settings[IconOption.FullPageFolders])
    val frames = ResizeFrames(this, items)
    val storage = PageSizeStore(this, items)
    storage.install()
    installPageSpacing(items)
    if (items.apps) bind("extended app artwork") { installPageArtwork(items) }
    if (items.appReady) bind("merge extended desktop apps") { installFolderCreation(items) }
    if (items.folders) bind("extended folder preview") { installPageFolders(items) }
    if (items.appReady || items.folderReady) {
        frames.install(storage)
        Log.i("OruviaX-Icons", "Full page resize ready, apps=${items.appReady}, folders=${items.folderReady}")
    }
}

internal class PageItems(host: IconHost, val apps: Boolean, val folders: Boolean) {
    val info = host.require(ITEM)
    val folder = host.require(HOME + "model.data.FolderInfo")
    val shortcut = host.require(HOME + "model.data.ShortcutContainerInfo")
    val app = host.require(HOME + "model.data.WorkspaceItemInfo")
    val cell = host.require(HOME + "CellLayout")
    val lp = host.require(HOME + "celllayout.CellLayoutLayoutParams")
    val bubble = host.require(BUBBLE)
    val group = host.require(FOLDER + "FlexibleFolderIcon")
    val containerView = host.require(HOME + "viewcontainer.ShortcutContainer")
    val setSpan = info.getMethod("setSpanXY", spanInt, spanInt)
    private val id = info.slot("id")
    private val parent = info.slot("container")
    private val type = info.slot("itemType")
    private val profile = info.slot("user")
    private val component = info.getMethod("getTargetComponent")
    private val application = shortcut.getMethod("getApplicationItem")
    private val origin = shortcut.getMethod("getOriginId")
    private val left = info.getMethod("getCellX")
    private val top = info.getMethod("getCellY")
    private val width = info.getMethod("getSpanX")
    private val height = info.getMethod("getSpanY")
    private val columns = cell.getMethod("getCountX")
    private val rows = cell.getMethod("getCountY")

    @Volatile var appReady = false
    @Volatile var folderReady = false
    var restoreFolder: ((View) -> Unit)? = null

    // A temporary shortcut container borrows the app's origin ID while its
    // own ID is -1. The launcher may swap views during a single resize.
    private fun identity(item: Any): Int {
        val own = id.getInt(item)
        return if (own < 0 && shortcut.isInstance(item)) origin.invoke(item) as? Int ?: -1 else own
    }

    fun accepts(item: Any): Boolean {
        if (!info.isInstance(item) || parent.getInt(item) != -100 || identity(item) < 0) return false
        return when {
            folder.isInstance(item) -> folderReady
            shortcut.isInstance(item) -> appReady
            else -> appReady && app.isInstance(item) && type.getInt(item) == 0
        }
    }

    fun key(item: Any, useContainerId: Boolean = false): String {
        val target = if (shortcut.isInstance(item)) application.invoke(item) else item
        val suffix = if (folder.isInstance(item)) "folder" else target?.let { component.invoke(it) }
        // Adding the first shortcut allocates an ID for its container. The app
        // keeps its own ID across that conversion and back to a plain icon.
        val appId = if (!useContainerId && target != null && target !== item) id.getInt(target) else -1
        val stable = if (appId >= 0) appId else identity(item)
        return "$stable/${profile.get(item)?.hashCode()}/$suffix"
    }

    fun x(item: Any) = left.invoke(item) as Int
    fun y(item: Any) = top.invoke(item) as Int
    fun span(item: Any) = PageSpan(width.invoke(item) as Int, height.invoke(item) as Int)
    fun limit(page: Any, x: Int, y: Int) = PageSpan((columns.invoke(page) as Int) - x, (rows.invoke(page) as Int) - y)
}

/** Select the page, limits and down coordinates together. The neighbouring
 * fields are also integers and looking them up separately can swap the axes. */
internal class ResizeFrameFields(private val frame: Class<*>, cell: Class<*>) {
    val page = frame.declaredFields.single { it.type == cell && !Modifier.isStatic(it.modifiers) }
        .apply { isAccessible = true }

    private val shifted = when (page.name) {
        "w" -> false
        "v" -> true
        else -> error("Unknown resize frame layout")
    }

    private fun axis(name: String) = frame.slot(name).also {
        check(it.type == spanInt && !Modifier.isStatic(it.modifiers))
    }

    val maxX = axis(if (shifted) "T" else "U")
    val maxY = axis(if (shifted) "U" else "V")
    val downX = axis(if (shifted) "l0" else "m0")
    val downY = axis(if (shifted) "m0" else "n0")
}

private class ResizeFrames(private val host: IconHost, private val items: PageItems) {
    private val frame = host.require(FRAME)
    private val target = frame.getMethod("getItemView")
    private val manager = frame.getMethod("getResizeFrameAnimManager")
    private val hostInfo = target.returnType.getMethod("getHostViewInfo")
    private val fields = ResizeFrameFields(frame, items.cell)
    private val rect = items.cell.getMethod("cellToRect", Rect::class.java, spanInt, spanInt, spanInt, spanInt)
    private val children = items.cell.getMethod("getShortcutsAndWidgets")
    private val movable = items.lp.slot("canReorder")
    private val start = frame.getMethod("setStartDragging", spanBool)
    private val delta = frame.getMethod("visualizeResizeForDelta", spanInt, spanInt)
    private val touch = frame.getMethod("onControllerTouchEvent", MotionEvent::class.java)
    private val attached = frame.getMethod("onAttachedToWindow")
    private val close = frame.getMethod("handleClose", spanBool)
    private val detached = frame.getMethod("onDetachedFromWindow")
    private val floatType = Float::class.javaPrimitiveType!!
    // Match the first snap by signature since the class name varies.
    // This preview entry point checks space,
    // reorders neighbours, updates the stable span and starts the OEM springs.
    private val preview: Method = manager.returnType.declaredMethods.single {
        it.returnType == Void.TYPE && it.parameterTypes.contentEquals(arrayOf(
            spanInt, floatType, floatType, spanInt, spanInt, spanInt, spanBool))
    }.apply { isAccessible = true }

    private class Drag(val pull: PagePull, val key: String, val x: Int, val y: Int, val cellX: Float, val cellY: Float) {
        var stretch: FolderStretch.Motion? = null
        var last: PageSpan? = null
        var cancelled = false
        var sampled = false
    }
    private val drags = WeakHashMap<Any, Drag>()
    private val stretch = FolderStretch.open(host.loader, manager.returnType)
    private val released = WeakHashMap<Any, PageCommit>()
    private var touchEvent: MotionEvent? = null

    private fun selected(owner: Any): Any? {
        val view = target.invoke(owner) as? View ?: return null
        if (!items.bubble.isInstance(view) && !items.group.isInstance(view) && !items.containerView.isInstance(view)) return null
        return hostInfo.invoke(view)?.takeIf(items::accepts)
    }

    private fun begin(owner: Any): Drag? {
        val item = selected(owner) ?: return null
        val view = owner as View
        val board = fields.page.get(owner) as? View ?: return null
        val x = items.x(item)
        val y = items.y(item)
        val limit = items.limit(board, x, y)
        val initial = items.span(item)
        if (x < 0 || y < 0 || !initial.fits(limit)) return null
        val first = Rect()
        val next = Rect()
        rect.invoke(board, first, 0, 0, 1, 1)
        rect.invoke(board, next, 1, 1, 1, 1)
        // Match the touch coordinates in DragLayer, including edit-mode scale.
        val transform = Matrix()
        board.transformMatrixToGlobal(transform)
        (view.parent as? View)?.transformMatrixToLocal(transform)
        val pitch = floatArrayOf((next.left - first.left).toFloat(), (next.top - first.top).toFloat())
        transform.mapVectors(pitch)
        val stepX = abs(pitch[0]).roundToInt()
        val stepY = abs(pitch[1]).roundToInt()
        if (stepX <= 0 || stepY <= 0) return null
        return Drag(PagePull(initial, limit, stepX, stepY, view.layoutDirection == View.LAYOUT_DIRECTION_RTL,
            fields.downX.getInt(owner), fields.downY.getInt(owner)),
            items.key(item), x, y, abs(next.left - first.left).toFloat(), abs(next.top - first.top).toFloat())
    }

    /** Between two sizes a folder gives way to the finger a little, which the launcher only does up to 2x2. */
    private fun follow(owner: Any, drag: Drag, animator: Any, item: Any, before: PageSpan, desired: PageSpan, event: MotionEvent) {
        val view = target.invoke(owner) as? View ?: return
        if (!items.group.isInstance(view)) return
        val motion = drag.stretch ?: stretch?.begin(owner as View, view, animator)?.also { drag.stretch = it } ?: return
        val size = items.span(item)
        if (drag.cancelled) motion.aim(0f, 0f) else {
            val (wantX, wantY) = drag.pull.wanted(event.x, event.y)
            motion.aim(FolderStretch.give(wantX, size.x, desired.x, drag.pull.limit.x, drag.cellX),
                FolderStretch.give(wantY, size.y, desired.y, drag.pull.limit.y, drag.cellY))
        }
        if (size != before) motion.resized()
    }

    private fun blocked(owner: Any, drag: Drag, size: PageSpan): Boolean {
        val board = fields.page.get(owner) ?: return true
        val group = children.invoke(board) as? ViewGroup ?: return true
        val active = target.invoke(owner)
        for (i in 0 until group.childCount) {
            val child = group.getChildAt(i)
            if (child === active) continue
            val params = child.layoutParams
            if (items.lp.isInstance(params) && movable.getBoolean(params) &&
                (items.bubble.isInstance(child) || items.group.isInstance(child) ||
                    items.containerView.isInstance(child))) continue
            val info = child.tag ?: continue
            if (!items.info.isInstance(info)) continue
            val span = items.span(info)
            val x = items.x(info)
            val y = items.y(info)
            if (drag.x < x + span.x && drag.y < y + span.y &&
                x < drag.x + size.x && y < drag.y + size.y) return true
        }
        return false
    }

    private fun resize(owner: Any): Boolean {
        val drag = drags[owner] ?: return false
        val event = touchEvent ?: return drag.pull.extended
        drag.sampled = true
        val item = selected(owner) ?: return drag.pull.extended
        if (items.key(item) != drag.key || items.x(item) != drag.x || items.y(item) != drag.y) {
            drag.cancelled = true
            return drag.pull.extended
        }
        val current = items.span(item)
        val end = event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL
        val desired = if (drag.cancelled) {
            if (!drag.pull.extended) return false
            drag.pull.start
        } else {
            drag.pull.at(event.x.toInt(), event.y.toInt(), current) ?: return false
        }
        val animator = manager.invoke(owner) ?: return true
        fields.maxX.setInt(owner, drag.pull.limit.x)
        fields.maxY.setInt(owner, drag.pull.limit.y)
        if (desired != current && (desired != drag.last || end) &&
            (drag.cancelled || !blocked(owner, drag, desired))) {
            preview.invoke(animator, drag.x, 0f, 0f, drag.y, desired.x, desired.y, false)
        }
        drag.last = desired
        if (!end) tryLauncherAction("stretch folder between sizes") { follow(owner, drag, animator, item, current, desired, event) }
        return true
    }

    fun install(store: PageSizeStore) = with(host) {
        fun protect(owner: Any) {
            val item = selected(owner) ?: return
            val span = items.span(item)
            if (!span.extended) return
            fields.maxX.setInt(owner, maxOf(fields.maxX.getInt(owner), span.x))
            fields.maxY.setInt(owner, maxOf(fields.maxY.getInt(owner), span.y))
        }
        after(attached) { call, _ ->
            val owner = call.thisObject as View
            store.opened(owner)
            protect(owner)
        }
        around(close) { call ->
            tryLauncherAction("preserve extended span on close") { protect(call.thisObject!!) }
            call.proceed()
        }
        around(touch) { call ->
            val event = call.getArg(0) as MotionEvent
            if (event.pointerCount > 1 || event.actionMasked == MotionEvent.ACTION_CANCEL) {
                drags[call.thisObject]?.cancelled = true
            }
            val owner = call.thisObject!!
            val old = touchEvent
            touchEvent = event
            drags[owner]?.sampled = false
            if (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL)
                tryLauncherAction("release folder stretch") { drags[owner]?.stretch?.release() }
            try {
                val result = call.proceed()
                // The first MOVE after a native spring finishes can be swallowed
                // by the frame's changeDownPoint guard, even if it is the last MOVE.
                val drag = drags[owner]
                if (result == true && event.actionMasked == MotionEvent.ACTION_MOVE && drag != null &&
                    drag.pull.extended && !drag.sampled && !drag.cancelled) {
                    tryLauncherAction("sample extended resize after spring") { resize(owner) }
                }
                result
            } finally { touchEvent = old }
        }
        after(start) { call, _ ->
            val owner = call.thisObject ?: return@after
            if (call.getArg(0) == true) {
                if (owner !in drags) begin(owner)?.let { drags[owner] = it }
            } else {
                val drag = drags.remove(owner) ?: return@after
                val item = selected(owner) ?: return@after
                if (touchEvent?.actionMasked == MotionEvent.ACTION_UP && items.key(item) == drag.key) {
                    PageCommit.released(drag.key, drag.pull.start, items.span(item), drag.cancelled)
                        ?.let { released[owner] = it }
                }
            }
        }
        around(delta) { call ->
            val handled = runCatching {
                resize(call.thisObject!!)
            }.getOrElse {
                reportLauncherFailure("preview extended launcher size", it)
                drags[call.thisObject]?.pull?.extended == true
            }
            if (handled) null else call.proceed()
        }
        around(detached) { call ->
            val owner = call.thisObject!!
            drags.remove(owner)
            // Also cover reopening an already oversized tile without moving.
            val item = runCatching { selected(owner) }.getOrNull()
            val board = fields.page.get(owner) as? View
            tryLauncherAction("keep full page limits on detach") { protect(owner) }
            try { call.proceed() } finally {
                tryLauncherAction("save launcher extension") {
                    store.closed(owner as View, board, item, released.remove(owner))
                }
            }
        }
        check(installed(start, delta, touch, attached, close, detached))
        api.tryDeoptimize(touch)
        api.tryDeoptimize(close)
    }
}
