package com.mi.oruviax.seraphim.launcher

import com.mi.oruviax.seraphim.FeatureHost
import com.mi.oruviax.seraphim.SeraphimHost
import com.mi.oruviax.seraphim.SeraphimKeys
import com.mi.oruviax.seraphim.HookLog
import android.graphics.Point
import android.os.Handler
import android.os.Looper
import android.view.View
import java.lang.reflect.AccessibleObject
import java.lang.reflect.Method
import java.util.WeakHashMap

/**
 * Free folder: drag the resize-frame handle of a desktop folder to switch between
 * 1×1 · 1×2 · 2×1 · 2×2 · 3×1 · 4×1 · 3×2.
 *
 * Stock ItemResizeFrame only toggles folders between 1×1 and 2×2. For folders we replace
 * visualizeResizeForDelta: finger delta → wanted span → nearest allowed span, then call the
 * stock commit steps of the resize manager (space check → apply span → animate).
 * The preview rule is widened for the new sizes (stock uses 3 columns for any span ≥ 2).
 */
internal object LauncherFreeFolder {
    private const val TAG = "LauncherFreeFolder"
    private val SPANS = arrayOf(
        intArrayOf(1, 1), intArrayOf(1, 2), intArrayOf(2, 1), intArrayOf(2, 2),
        intArrayOf(3, 1), intArrayOf(4, 1), intArrayOf(2, 3), intArrayOf(3, 2),
        intArrayOf(4, 2), intArrayOf(3, 3), intArrayOf(4, 3), intArrayOf(2, 4), intArrayOf(4, 4),
    )
    private val INT = Int::class.javaPrimitiveType!!
    private val FLOAT = Float::class.javaPrimitiveType!!
    private val BOOL = Boolean::class.javaPrimitiveType!!

    /** Span at the start of the current drag, per resize frame. */
    private val dragStart = WeakHashMap<Any, IntArray>()
    /** Span we applied last, per resize frame (the manager's CellAndSpan keeps the original). */
    private val applied = WeakHashMap<Any, IntArray>()
    /** Frames whose folder changed span during the current drag. */
    private val changed = WeakHashMap<Any, Boolean>()
    /** Span chosen with the free folder, per FolderInfo (stock resets it to 1×1/2×2 when the frame closes). */
    private val desiredSpan = WeakHashMap<Any, IntArray>()

    private val main by lazy { Handler(Looper.getMainLooper()) }
    private val previews = mutableMapOf<View, Runnable>()

    /** A sizing gesture must finish on the hooks it started with, or the folder keeps a half-drawn preview. */
    fun follow(app: SeraphimHost) = app.group("Free folder", SeraphimKeys.FreeFolder, idle = ::idle) {
        own {
            dragStart.clear()
            applied.clear()
            changed.clear()
            previews.values.forEach(main::removeCallbacks)
            previews.clear()
            synchronized(desiredSpan) { desiredSpan.clear() }
        }
        resize()
        previewGrid()
    }

    private fun idle() = dragStart.keys.none { (it as? View)?.isAttachedToWindow == true } && previews.isEmpty()

    private fun <T : AccessibleObject> T.open(): T = apply { isAccessible = true }

    private fun FeatureHost.resize() {
        fun enabled() = enabled(SeraphimKeys.FreeFolder)
        val frame = loader.loadClass("com.android.launcher.layout.ItemResizeFrame")
        val folderIcon = loader.loadClass("com.android.launcher3.folder.FolderIcon")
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

        val visualize = frame.getDeclaredMethod("visualizeResizeForDelta", INT, INT)
        around(visualize) { chain ->
            val host = chain.thisObject ?: return@around chain.proceed()
            if (!enabled() && host !in dragStart) return@around chain.proceed()
            val item = itemView.invoke(host)
            if (!folderIcon.isInstance(item)) return@around chain.proceed()
            val mgr = managerField.get(host) ?: return@around chain.proceed()
            val cs = spanField.get(mgr) ?: return@around chain.proceed()
            val layout = layoutField.get(mgr) as? View ?: return@around chain.proceed()

            var dx = chain.getArg(0) as Int
            val dy = chain.getArg(1) as Int
            if (dx == 0 && dy == 0) {
                // Called once more with (0,0) on release: keep the size, next drag starts from here.
                dragStart.remove(host)
                // Stock only rebuilds the preview when the folder type changes (e.g. 1×1 → wide → big),
                // so 2×1 → 3×1 → 4×1 kept the old 3-slot layout. Rebuild once the resize animation settles.
                if (changed.remove(host) != null) {
                    commitSpan(host, item!!)
                    rebuildPreviewLater(item as View)
                }
                return@around null
            }
            val x = cellX.getInt(cs)
            val y = cellY.getInt(cs)
            val current = applied[host] ?: intArrayOf(spanX.getInt(cs), spanY.getInt(cs))
            val start = dragStart.getOrPut(host) { current.copyOf() }

            val gap = border?.get(layout) as? Point
            val pitchX = (cellWidth.invoke(layout) as Int) + (gap?.x ?: 0)
            val pitchY = (cellHeight.invoke(layout) as Int) + (gap?.y ?: 0)
            if (layout.layoutDirection == View.LAYOUT_DIRECTION_RTL) dx = -dx
            val wantX = maxOf(1, Math.round(start[0] + dx / maxOf(1f, pitchX.toFloat())))
            val wantY = maxOf(1, Math.round(start[1] + dy / maxOf(1f, pitchY.toFloat())))
            val target = nearest(wantX, wantY, (countX.invoke(layout) as Int) - x, (countY.invoke(layout) as Int) - y)
                ?: return@around null
            if (target.contentEquals(current)) return@around null
            if (check.invoke(mgr, x, y, target[0], target[1]) != true) return@around null
            runCatching {
                // Same flag the stock path raises before applying a new span.
                val params = item!!.javaClass.getMethod("getParams").invoke(item)
                params.javaClass.getDeclaredField("k").open().setBoolean(params, true)
            }
            rememberSpan(item!!, target)
            apply.invoke(mgr, x, y, target[0], target[1])
            animate.invoke(mgr, target[0], target[1], 0f, 0f, false)
            applied[host] = target.copyOf()
            changed[host] = true
            null
        }
        // Stock puts the folder back to its own 1×1/2×2 span when the resize ends; keep the free-folder span.
        val itemInfo = loader.loadClass("com.android.launcher3.model.data.ItemInfo")
        around(itemInfo.getDeclaredMethod("setSpanXY", INT, INT)) { chain ->
            val want = chain.thisObject?.let { synchronized(desiredSpan) { desiredSpan[it] } }
            if (!enabled() || want == null) return@around chain.proceed()
            if (chain.getArg(0) == want[0] && chain.getArg(1) == want[1]) return@around chain.proceed()
            chain.proceed(arrayOf(want[0], want[1]))
        }
        runCatching {
            around(frame.getDeclaredMethod("onAttachedToWindow")) { chain ->
                chain.thisObject?.let { dragStart.remove(it); applied.remove(it); changed.remove(it) }
                chain.proceed()
            }
        }
    }

    private fun rememberSpan(folderIcon: Any, span: IntArray) {
        runCatching {
            val info = folderIcon.javaClass.getMethod("getTag").invoke(folderIcon) ?: return
            synchronized(desiredSpan) { desiredSpan[info] = span.copyOf() }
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
                .invoke(writer, info, container, screenId, cellX, cellY, want[0], want[1])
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

    private fun nearest(wantX: Int, wantY: Int, maxX: Int, maxY: Int): IntArray? =
        SPANS.filter { it[0] <= maxX && it[1] <= maxY }
            .minByOrNull { Math.abs(it[0] - wantX) * 10 + Math.abs(it[1] - wantY) * 11 }

    /** Preview slots for the new sizes only; stock sizes (≤ 2×2) are untouched. 1.5 slots per cell like stock 2×1. */
    private fun previewColumns(sx: Int, sy: Int): Int =
        if (sx <= 2 && sy <= 2) -1 else if (sx == 1) 1 else (sx * 1.5f).toInt()

    private fun previewRows(sx: Int, sy: Int): Int =
        if (sx <= 2 && sy <= 2) -1 else if (sy == 1) 1 else (sy * 1.5f).toInt()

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

        // The getters are tiny and may be inlined into their callers.
        deopt(sizeConfig.name, "getContentPadding", "getContentPaddingFactor", "getContentPaddingFactorInGrid",
            "getFactor", "getItemIconSize", "getPreviewIconSize", "getBigContainerRemoveIconScale")
        deopt(folderInfo.name, "getAllTypeMaxPreviewIconWithStacked", "getMaxPreviewChildWithStacked",
            "getMaxPreviewIconWithStacked", "getMaxPreviewIconWithoutStacked")
        deopt("com.android.launcher3.folder.OplusClippedFolderIconLayoutRule", "init", "computePreviewItemDrawingParams")
        deopt("com.android.launcher3.folder.FolderGridOrganizer", "calculateGridSize")
        deopt("com.android.launcher3.folder.FolderIcon", "updatePreviewWithTouch")
        deopt("com.android.launcher3.folder.FlexibleFolderIcon", "inFallenIconsRectArea")
    }
}
