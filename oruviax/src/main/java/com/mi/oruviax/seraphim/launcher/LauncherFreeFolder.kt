package com.mi.oruviax.seraphim.launcher

import com.mi.oruviax.seraphim.FeatureHost
import com.mi.oruviax.seraphim.SeraphimHost
import com.mi.oruviax.seraphim.SeraphimKeys
import com.mi.oruviax.seraphim.HookLog
import com.mi.oruviax.seraphim.argOrNull
import com.mi.oruviax.seraphim.launcher.FreeFolderRules.Span
import android.graphics.Point
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import java.lang.reflect.AccessibleObject
import java.lang.reflect.Method
import java.util.WeakHashMap

/**
 * Free folder: the handle of a desktop folder's resize frame gives it any size in whole cells, from 1×1 to the page.
 *
 * Stock ItemResizeFrame only toggles folders between 1×1 and 2×2. For folders we replace visualizeResizeForDelta:
 * the finger's own way since touch down → cells wanted → the stock commit steps of the resize manager (space check
 * → apply span → animate), whose springs also carry the preview icons to their new slots. Between two sizes the
 * folder gives way to the finger a little and the icons move along with it.
 * The preview rule is widened for the new sizes (stock uses 3 columns for any span ≥ 2).
 */
internal object LauncherFreeFolder {
    private const val TAG = "LauncherFreeFolder"
    private const val FOLDER = "com.android.launcher3.folder."

    /** More cells than a page has. The space check decides what really fits. */
    private const val NO_LIMIT = 12
    private val INT = Int::class.javaPrimitiveType!!
    private val FLOAT = Float::class.javaPrimitiveType!!
    private val BOOL = Boolean::class.javaPrimitiveType!!

    /**
     * One finger on a resize frame. Stock counts from the finger's place again whenever a resize animation ends,
     * so its deltas cannot tell how far the finger really went.
     */
    private class Drag(val downX: Float, val downY: Float) {
        var x = downX
        var y = downY
        var start: Span? = null
        var changed = false
        var ending = false
        var stretchX = 0f
        var stretchY = 0f
        /** The size that had no room, until the finger asks for another one. */
        var refused: Span? = null
    }

    private val drags = WeakHashMap<Any, Drag>()
    /** Span we applied last, per resize frame (the manager's CellAndSpan keeps the original). */
    private val applied = WeakHashMap<Any, Span>()
    /** Span chosen with the free folder, per FolderInfo (stock resets it to 1×1/2×2 when the frame closes). */
    private val desiredSpan = WeakHashMap<Any, Span>()

    private val main by lazy { Handler(Looper.getMainLooper()) }
    private val previews = mutableMapOf<View, Runnable>()

    /** A sizing gesture must finish on the hooks it started with, or the folder keeps a half-drawn preview. */
    fun follow(app: SeraphimHost) = app.group("Free folder", SeraphimKeys.FreeFolder, idle = ::idle) {
        own {
            drags.clear()
            applied.clear()
            previews.values.forEach(main::removeCallbacks)
            previews.clear()
            synchronized(desiredSpan) { desiredSpan.clear() }
        }
        resize()
        previewGrid()
    }

    private fun idle() = drags.keys.none { (it as? View)?.isAttachedToWindow == true } && previews.isEmpty()

    private fun <T : AccessibleObject> T.open(): T = apply { isAccessible = true }

    private fun FeatureHost.resize() {
        fun enabled() = enabled(SeraphimKeys.FreeFolder)
        val frame = loader.loadClass("com.android.launcher.layout.ItemResizeFrame")
        val folderIcon = loader.loadClass(FOLDER + "FolderIcon")
        // The resize manager is obfuscated; FolderIcon.getResizeAnimManager() names its type.
        val manager = folderIcon.getDeclaredMethod("getResizeAnimManager").returnType
        val cellAndSpan = loader.loadClass("com.android.launcher3.util.CellAndSpan")
        val cellLayout = loader.loadClass("com.android.launcher3.CellLayout")

        val check = manager.declaredMethods.single {
            it.parameterTypes.contentEquals(arrayOf(INT, INT, INT, INT)) && it.returnType == BOOL
        }.open()
        val apply = manager.declaredMethods.single {
            it.parameterTypes.contentEquals(arrayOf(INT, INT, INT, INT)) && it.returnType == Void.TYPE
        }.open()
        val animate = manager.declaredMethods.single {
            it.parameterTypes.contentEquals(arrayOf(INT, INT, FLOAT, FLOAT, BOOL)) && it.returnType == Void.TYPE
        }.open()
        val spanField = manager.declaredFields.single { it.type == cellAndSpan }.open()
        val layoutField = manager.declaredFields.single { it.type == cellLayout }.open()
        // FolderIcon.getResizeAnimManager() is null while the frame owns the manager.
        val managerField = frame.declaredFields.first { it.type == manager }.open()
        val itemView = frame.getMethod("getItemView")
        val cellX = cellAndSpan.getField("cellX")
        val cellY = cellAndSpan.getField("cellY")
        val spanX = cellAndSpan.getField("spanX")
        val spanY = cellAndSpan.getField("spanY")
        val cellWidth = cellLayout.getMethod("getCellWidth")
        val cellHeight = cellLayout.getMethod("getCellHeight")
        val countX = cellLayout.getMethod("getCountX")
        val countY = cellLayout.getMethod("getCountY")
        val border = runCatching { cellLayout.getDeclaredField("mBorderSpace").open() }.getOrNull()
        val elastic = runCatching { Elastic(loader, manager) }
            .onFailure { HookLog.w(TAG, "Folder does not stretch between sizes on this launcher", it) }.getOrNull()

        around(frame.getDeclaredMethod("onControllerTouchEvent", MotionEvent::class.java)) { chain ->
            val host = chain.thisObject ?: return@around chain.proceed()
            val event = chain.getArg(0) as? MotionEvent ?: return@around chain.proceed()
            val item = itemView.invoke(host)
            if (!folderIcon.isInstance(item) || (!enabled() && host !in drags)) return@around chain.proceed()
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> drags[host] = Drag(event.x, event.y).also { drag ->
                    // The rebuild of the last drag would pull the icons out of this one. It follows after this one.
                    previews.remove(item as View)?.let {
                        main.removeCallbacks(it)
                        drag.changed = true
                    }
                }
                MotionEvent.ACTION_MOVE -> drags.getOrPut(host) { Drag(event.x, event.y) }.let {
                    it.x = event.x
                    it.y = event.y
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    val drag = drags[host]?.also { it.ending = true }
                    try {
                        return@around chain.proceed()
                    } finally {
                        drags.remove(host)
                        // Stock only rebuilds the preview when the folder type changes (e.g. 1×1 → wide → big),
                        // so 2×1 → 3×1 → 4×1 kept the old 3-slot layout. Rebuild once the resize animation settles.
                        if (drag?.changed == true) {
                            commitSpan(host, item!!)
                            rebuildPreviewLater(item as View)
                            HookLog.d(TAG, "Folder resized from ${drag.start} to ${applied[host]}")
                        }
                    }
                }
            }
            chain.proceed()
        }

        val visualize = frame.getDeclaredMethod("visualizeResizeForDelta", INT, INT)
        around(visualize) { chain ->
            val host = chain.thisObject ?: return@around chain.proceed()
            val item = itemView.invoke(host)
            if (!folderIcon.isInstance(item) || (!enabled() && host !in drags)) return@around chain.proceed()
            // Stock calls this once more on release, and again when a resize animation ends.
            val drag = drags[host]?.takeUnless { it.ending } ?: return@around null
            val mgr = managerField.get(host) ?: return@around chain.proceed()
            val cs = spanField.get(mgr) ?: return@around chain.proceed()
            val layout = layoutField.get(mgr) as? View ?: return@around chain.proceed()

            val x = cellX.getInt(cs)
            val y = cellY.getInt(cs)
            val current = applied[host] ?: Span(spanX.getInt(cs), spanY.getInt(cs))
            val start = drag.start ?: current.also { drag.start = it }

            val gap = border?.get(layout) as? Point
            val pitchX = maxOf(1, (cellWidth.invoke(layout) as Int) + (gap?.x ?: 0)).toFloat()
            val pitchY = maxOf(1, (cellHeight.invoke(layout) as Int) + (gap?.y ?: 0)).toFloat()
            val rtl = layout.layoutDirection == View.LAYOUT_DIRECTION_RTL
            val wantX = start.x + (if (rtl) drag.downX - drag.x else drag.x - drag.downX) / pitchX
            val wantY = start.y + (drag.y - drag.downY) / pitchY
            val target = Span(
                FreeFolderRules.side(wantX, current.x, (countX.invoke(layout) as Int) - x),
                FreeFolderRules.side(wantY, current.y, (countY.invoke(layout) as Int) - y),
            )
            val next = if (target == current || target == drag.refused) null else {
                FreeFolderRules.candidates(current, target).firstOrNull { check.invoke(mgr, x, y, it.x, it.y) == true }
                    .also { drag.refused = target.takeIf { _ -> it != target } }
            }
            if (next == null) {
                elastic?.runCatching {
                    follow(host as View, item as View, mgr, drag, rtl, current,
                        FreeFolderRules.stretch((wantX - current.x) * pitchX, pitchX),
                        FreeFolderRules.stretch((wantY - current.y) * pitchY, pitchY))
                }?.onFailure { elastic.failed(it) }
                return@around null
            }
            runCatching {
                // Same flag the stock path raises before applying a new span.
                val params = item!!.javaClass.getMethod("getParams").invoke(item)
                params.javaClass.getDeclaredField("k").open().setBoolean(params, true)
            }
            rememberSpan(item!!, next)
            apply.invoke(mgr, x, y, next.x, next.y)
            animate.invoke(mgr, next.x, next.y, 0f, 0f, false)
            applied[host] = next
            drag.changed = true
            // The springs start from the stretched folder, so the next stretch begins at rest again.
            drag.stretchX = 0f
            drag.stretchY = 0f
            null
        }
        // Stock puts the folder back to its own 1×1/2×2 span when the resize ends; keep the free-folder span.
        val itemInfo = loader.loadClass("com.android.launcher3.model.data.ItemInfo")
        around(itemInfo.getDeclaredMethod("setSpanXY", INT, INT)) { chain ->
            val want = chain.thisObject?.let { synchronized(desiredSpan) { desiredSpan[it] } }
            if (!enabled() || want == null) return@around chain.proceed()
            if (chain.getArg(0) == want.x && chain.getArg(1) == want.y) return@around chain.proceed()
            chain.proceed(arrayOf(want.x, want.y))
        }
        // The long-press menu may still turn it into a small or a 2×2 folder.
        bind("free folder menu") {
            val menu = loader.loadClass(FOLDER + "big.FolderManager")
            for (name in listOf("toBigFolder", "toBigFolderForHotseat", "toSmallFolder", "convertBigFolder")) {
                before(menu, name) { call ->
                    val info = call.argOrNull(0)?.let { call(it, "getTag") } ?: return@before
                    synchronized(desiredSpan) { desiredSpan.remove(info) }
                }
            }
            deopt(menu.name, "a", "convertFolder", "setBigFolderType")
        }
        // Stock clamps a folder to 2×2 when its frame closes and cuts icon covers off there while it is open.
        bind("free folder limit") {
            val folderInfo = loader.loadClass("com.android.launcher3.model.data.FolderInfo")
            for (name in listOf("getMaxSpanX", "getMaxSpanY")) {
                around(folderInfo.getDeclaredMethod(name)) { chain ->
                    val result = chain.proceed()
                    if (enabled()) NO_LIMIT else result
                }
            }
            frame.declaredMethods.filter { it.returnType == frame && it.parameterTypes.lastOrNull() == cellLayout }.forEach(::deoptimize)
            deopt(FOLDER + "big.BigFolderPreviewItemManager", "draw", "drawForFolderIconSnapshot")
        }
        runCatching {
            around(frame.getDeclaredMethod("onAttachedToWindow")) { chain ->
                chain.thisObject?.let { drags.remove(it); applied.remove(it) }
                chain.proceed()
            }
        }
    }

    /** The folder and its icons between two sizes, moved the way the stock resize animation moves them. */
    private class Elastic(loader: ClassLoader, manager: Class<*>) {
        private val icon = loader.loadClass(FOLDER + "FlexibleFolderIcon")
        private val springs = loader.loadClass(FOLDER + "resizeanimaton.ResizeSpringAnimationSet")
        private val running = springs.getMethod("isRunning")
        private val animations = manager.declaredFields.filter { it.type == springs }.map { it.open() }
        private val update = icon.declaredMethods.single {
            it.name == "updateItemIconLayout" && it.parameterTypes.size == 2 && it.parameterTypes[1].isEnum
        }.open()
        private val restBounds = icon.getMethod("getItemIconBounds")
        private val previews = field(icon, "mPreviewItemManager")
        private val shown = field(loader.loadClass(FOLDER + "PreviewItemManager"), "mCurrentPageParams")
        private val rest = field(loader.loadClass(FOLDER + "PreviewItemManager"), "mSaveInitParams")
        private val params = loader.loadClass(FOLDER + "PreviewItemDrawingParams")
        private val index = params.getField("index")
        private val transX = params.getField("transX")
        private val transY = params.getField("transY")
        private val info = icon.getMethod("getFolderInfo")
        private val columns = info.returnType.getMethod("getPreviewColumn")
        private val rows = info.returnType.getMethod("getPreviewRow")
        private var reported = false

        init { check(animations.isNotEmpty()) { "resize springs" } }

        fun failed(failure: Throwable) {
            if (!reported) HookLog.w(TAG, "Folder stretch failed", failure)
            reported = true
        }

        fun follow(frame: View, folder: View, manager: Any, drag: Drag, rtl: Boolean, span: Span, goalX: Float, goalY: Float) {
            if (!icon.isInstance(folder)) return
            if (animations.any { it.get(manager)?.let(running::invoke) == true }) {
                drag.stretchX = 0f
                drag.stretchY = 0f
                return
            }
            val bounds = restBounds.invoke(folder) as? Rect ?: return
            if (bounds.isEmpty) return
            // Towards the goal in steps: after an animation the finger is already some way ahead.
            drag.stretchX += (goalX - drag.stretchX) * 0.3f
            drag.stretchY += (goalY - drag.stretchY) * 0.3f
            val kinds = update.parameterTypes[1].enumConstants ?: return
            fun set(kind: Int, value: Float) = update.invoke(folder, value, kinds[kind])
            if (rtl) set(LEFT, bounds.left - drag.stretchX)
            set(WIDTH, bounds.width() + drag.stretchX)
            set(HEIGHT, bounds.height() + drag.stretchY)
            moveIcons(folder, bounds, drag, rtl)
            folder.invalidate()
            frame.invalidate()
        }

        private fun moveIcons(folder: View, bounds: Rect, drag: Drag, rtl: Boolean) {
            val manager = previews.get(folder) ?: return
            val now = shown.get(manager) as? List<*> ?: return
            val still = rest.get(manager) as? List<*> ?: return
            if (now.size != still.size) return
            val model = info.invoke(folder) ?: return
            val column = 0.4f / maxOf(1, columns.invoke(model) as Int)
            val row = 0.4f / maxOf(1, rows.invoke(model) as Int)
            for (i in now.indices) {
                val item = now[i] ?: continue
                val from = still[i] ?: continue
                if (index.getInt(item) != index.getInt(from)) continue
                val x = transX.getFloat(from)
                val y = transY.getFloat(from)
                // Each icon keeps its share of the folder's width and height.
                val shareX = ((x - bounds.left) / bounds.width() + column).coerceIn(0f, 1f)
                val shareY = ((y - bounds.top) / bounds.height() + row).coerceIn(0f, 1f)
                transX.setFloat(item, x + drag.stretchX * if (rtl) shareX - 1f else shareX)
                transY.setFloat(item, y + drag.stretchY * shareY)
            }
        }

        private companion object {
            // ItemResizeFrameAnimUtils.LayoutParamType: translation, left, top, width, height, radius.
            const val LEFT = 1
            const val WIDTH = 3
            const val HEIGHT = 4
        }
    }

    private fun rememberSpan(folderIcon: Any, span: Span) {
        runCatching {
            val info = folderIcon.javaClass.getMethod("getTag").invoke(folderIcon) ?: return
            synchronized(desiredSpan) { desiredSpan[info] = span }
        }.onFailure { HookLog.w(TAG, "Folder span remember failed", it) }
    }

    /** Save the new span to the launcher database (stock only saves its own 1×1/2×2 spans). */
    private fun commitSpan(frame: Any, folderIcon: Any) {
        runCatching {
            val info = folderIcon.javaClass.getMethod("getTag").invoke(folderIcon) ?: return
            val want = synchronized(desiredSpan) { desiredSpan[info] } ?: return
            val launcher = frame.javaClass.getMethod("getLauncher").invoke(frame) ?: return
            val writer = call(launcher, "getModelWriter") ?: return
            val container = field(info.javaClass, "container").getInt(info)
            val screenId = field(info.javaClass, "screenId").getInt(info)
            val cellX = call(info, "getCellX") as Int
            val cellY = call(info, "getCellY") as Int
            val itemInfo = info.javaClass.classLoader!!.loadClass("com.android.launcher3.model.data.ItemInfo")
            writer.javaClass.getMethod("modifyItemInDatabase", itemInfo, INT, INT, INT, INT, INT, INT)
                .invoke(writer, info, container, screenId, cellX, cellY, want.x, want.y)
        }.onFailure { HookLog.w(TAG, "Folder span save failed", it) }
    }

    /** Run the stock size-change handler once the resize animation has settled (touching it mid-animation hides icons). */
    private fun rebuildPreviewLater(icon: View) {
        previews.remove(icon)?.let(main::removeCallbacks)
        val task = Runnable {
            previews.remove(icon)
            if (!icon.isAttachedToWindow) return@Runnable
            runCatching {
                call(icon, "onItemSizeChanged")
                icon.invalidate()
            }.onFailure { HookLog.w(TAG, "Folder preview rebuild failed", it) }
        }
        if (icon.isAttachedToWindow && main.postDelayed(task, 600)) previews[icon] = task
    }

    private fun previewColumns(sx: Int, sy: Int): Int = FreeFolderRules.slots(Span(sx, sy), columns = true) ?: -1

    private fun previewRows(sx: Int, sy: Int): Int = FreeFolderRules.slots(Span(sx, sy), columns = false) ?: -1

    private fun field(type: Class<*>, name: String): java.lang.reflect.Field {
        var c: Class<*>? = type
        while (c != null) {
            val k: Class<*> = c
            val f = k.declaredFields.firstOrNull { it.name == name }
            if (f != null) return f.open()
            c = k.superclass
        }
        throw NoSuchFieldException(name)
    }

    private fun call(target: Any, name: String): Any? {
        var c: Class<*>? = target.javaClass
        while (c != null) {
            val k: Class<*> = c
            val m = k.declaredMethods.firstOrNull { it.name == name && it.parameterTypes.isEmpty() }
            if (m != null) return m.open().invoke(target)
            c = k.superclass
        }
        throw NoSuchMethodException(name)
    }

    private fun relayoutPreview(rule: Any) {
        val type = rule.javaClass
        val info = field(type, "mInfo").get(rule) ?: return
        if (call(info, "hasExtendedGrids") != true) return
        val sx = call(info, "getSpanX") as Int
        val sy = call(info, "getSpanY") as Int
        if (previewColumns(sx, sy) <= 0) return
        // Our own counts: the hooked getPreviewColumn can be skipped on optimised call paths.
        val cols = previewColumns(sx, sy)
        val rows = previewRows(sx, sy)
        if (cols <= 0 || rows <= 0) return
        val cfg = field(type, "mSizeConfig").get(rule) ?: return
        val availX = field(type, "mAvailableSpaceX").getInt(rule).toFloat()
        val availY = field(type, "mAvailableSpaceY").getInt(rule).toFloat()
        if (availX <= 0f || availY <= 0f) return

        // Split each folder size evenly in both directions so the grid fills the folder; size icons per slot.
        val edge = 0.05f * minOf(availX, availY)
        val pitchX = (availX - 2f * edge) / cols
        val pitchY = (availY - 2f * edge) / rows
        if (pitchX <= 0f || pitchY <= 0f) return
        val size = minOf(pitchX, pitchY) * 0.8f
        val bubble = call(cfg, "getBubbleIconSize") as Int
        val stackPad = call(cfg, "getMStackedIconPadding") as Int
        val wsIcon = call(cfg, "getMWorkspaceIconSize") as Int
        val scale = if (bubble > 0) size / bubble else 1f
        fun set(name: String, v: Float) = field(type, name).setFloat(rule, v)
        set("mBaselineIconSize", size)
        set("mBaselineIconScale", scale)
        set("mPreviewPaddingX", edge)
        set("mPreviewPaddingY", edge)
        set("mPreviewSubIconGapX", (pitchX - size) / 2f)
        set("mPreviewSubIconGapY", (pitchY - size) / 2f)
        val sub = size / 2f - 2f * stackPad
        val real = sub / scale
        set("mStackedBaselineSubIconSize", sub)
        set("mStackedBaselineSubIconRealSize", real)
        if (wsIcon > 0) set("mStackedBaselineSubIconScale", real / wsIcon)
        set("mStackedPreviewSubIconGap", (bubble - real * 2f) / 4f)
    }

    /** Position of one preview icon on the new sizes (same formula as stock computePreviewItemDrawingParams). */
    private fun placePreviewItem(rule: Any, index: Int, params: Any?) {
        if (params == null || index < 0) return
        val type = rule.javaClass
        val info = field(type, "mInfo").get(rule) ?: return
        if (call(info, "hasExtendedGrids") != true) return
        if (runCatching { call(info, "isCurrentDisplayHighLightGrid") == true }.getOrDefault(false)) return
        val sx = call(info, "getSpanX") as Int
        val sy = call(info, "getSpanY") as Int
        val cols = previewColumns(sx, sy)
        val rows = previewRows(sx, sy)
        if (cols <= 0 || rows <= 0 || index >= cols * rows) return
        val row = index / cols
        var col = index % cols
        if (field(type, "mIsRtl").getBoolean(rule)) col = cols - 1 - col
        val size = field(type, "mBaselineIconSize").getFloat(rule)
        val gapX = field(type, "mPreviewSubIconGapX").getFloat(rule)
        val gapY = field(type, "mPreviewSubIconGapY").getFloat(rule)
        val x = col * (size + 2f * gapX) + field(type, "mPreviewPaddingX").getFloat(rule) + gapX +
            field(type, "mAnimOffsetX").getFloat(rule) + field(type, "mBasePreviewOffsetX").getInt(rule)
        val y = row * (size + 2f * gapY) + field(type, "mPreviewPaddingY").getFloat(rule) + gapY +
            field(type, "mAnimOffsetY").getFloat(rule) + field(type, "mBasePreviewOffsetY").getInt(rule)
        val scale = field(type, "mBaselineIconScale").getFloat(rule)
        params.javaClass.getMethod("update", FLOAT, FLOAT, FLOAT, INT).invoke(params, x, y, scale, index)
    }

    private fun FeatureHost.previewGrid() {
        fun enabled() = enabled(SeraphimKeys.FreeFolder)
        val folderInfo = loader.loadClass("com.android.launcher3.model.data.FolderInfo")
        val sizeConfig = loader.loadClass("com.android.launcher3.folder.big.SizeSpacingConfig")
        val getSpanX = folderInfo.getMethod("getSpanX")
        val getSpanY = folderInfo.getMethod("getSpanY")

        for ((name, column) in listOf("getPreviewColumn" to true, "getPreviewRow" to false)) {
            around(folderInfo.getDeclaredMethod(name)) { chain ->
                val result = chain.proceed()
                if (!enabled() || result !is Int || result == 2) return@around result // 2 = four-grid display mode
                val info = chain.thisObject ?: return@around result
                val sx = getSpanX.invoke(info) as Int
                val sy = getSpanY.invoke(info) as Int
                val value = if (column) previewColumns(sx, sy) else previewRows(sx, sy)
                if (value > 0) value else result
            }
        }
        for ((name, column) in listOf("getItemColumnBySpan" to true, "getItemRowBySpan" to false)) {
            around(sizeConfig.getDeclaredMethod(name, INT, INT, BOOL)) { chain ->
                val result = chain.proceed()
                if (!enabled() || chain.getArg(2) == true) return@around result
                val sx = chain.getArg(0) as Int
                val sy = chain.getArg(1) as Int
                val value = if (column) previewColumns(sx, sy) else previewRows(sx, sy)
                if (value > 0) value else result
            }
        }

        // Stock icon size / padding assume a wide folder has a single row, so the new sizes either
        // overlap (3×2) or end up with a non-positive icon size (icons vanish). After the stock
        // layout rule init, re-centre square slots for the widened columns × rows on new sizes only.
        val rule = loader.loadClass("com.android.launcher3.folder.OplusClippedFolderIconLayoutRule")
        val init = rule.declaredMethods.first { it.name == "init" && it.parameterTypes.size == 5 }
        // Place icons ourselves too: stock re-reads getPreviewColumn here, and on optimised paths
        // that read skips the hook and wraps the icons after the stock 3 columns.
        val place = rule.declaredMethods.first { it.name == "computePreviewItemDrawingParams" }
        around(place) { chain ->
            val result = chain.proceed()
            if (enabled()) {
                runCatching { placePreviewItem(chain.thisObject ?: return@runCatching, chain.getArg(0) as Int, result) }
                    .onFailure { HookLog.w(TAG, "Folder preview placement failed", it) }
            }
            result
        }
        around(init) { chain ->
            val result = chain.proceed()
            if (enabled()) {
                runCatching { relayoutPreview(chain.thisObject ?: return@runCatching) }
                    .onFailure { HookLog.w(TAG, "Folder preview relayout failed", it) }
            }
            result
        }

        // The getters are tiny and may be inlined into their callers. One caller that still counts with the stock
        // grid is enough to leave icons in the old slots while the folder changes its size.
        deopt(sizeConfig.name, "getContentPadding", "getContentPaddingFactor", "getContentPaddingFactorInGrid",
            "getFactor", "getItemIconSize", "getPreviewIconSize", "getBigContainerRemoveIconScale")
        deopt(folderInfo.name, "getAllTypeMaxPreviewIconWithStacked", "getMaxPreviewChildWithStacked",
            "getMaxPreviewIconWithStacked", "getMaxPreviewIconWithoutStacked", "getMaxClickableItemsInPreview")
        deopt(rule.name, "init", "computePreviewItemDrawingParams")
        deopt(FOLDER + "FolderGridOrganizer", "calculateGridSize", "setFolderInfo")
        deopt(FOLDER + "big.BigFolderGridOrganizer", "calculateGridSize", "previewItemsForPage", "setFolderInfo",
            "getCurrentPreviewAndStackedItems", "getStackedItems", "getPreviewPageForClose", "isItemInBigFolderPreview")
        deopt(FOLDER + "PreviewItemManager", "buildParamsForPage", "recreateCurrentPage", "hidePreviewItem", "hidePreviewItems")
        deopt(FOLDER + "big.BigFolderPreviewItemManager", "buildParamsForPage", "updatePreviewItemDrawingParams",
            "computePreviewDrawingParamsColor", "hidePreviewItem", "hidePreviewItems", "playSingleItemDotAnimIfNeed")
        deopt(FOLDER + "FolderIcon", "updatePreviewWithTouch", "getPreviewItemsOnPage")
        deopt(FOLDER + "FlexibleFolderIcon", "inFallenIconsRectArea", "getPreviewPageCount", "getIconPageNum",
            "getScrollDesPage", "snapDesPageForDrag", "snapToClosingPage", "playItemDotAnimation")
        deopt(FOLDER + "big.BigFolderTouchController", "calculateIconClickableSize")
        deopt(FOLDER + "big.FolderDropManager", "getLocalCenterAndIndexForBig", "onDropFolder", "onDrop")
        deopt(FOLDER + "big.FolderOpenAnimHelper", "getFolderAnimParma", "snapToTargetIfNeed")
        deopt("com.android.launcher3.touch.OplusItemClickHandler", "onClickBigFolderSmallIcon")
        deopt("com.android.launcher.Launcher", "getFirstMatchForAppClose")
    }
}
