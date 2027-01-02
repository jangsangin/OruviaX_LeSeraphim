package com.mi.oruviax.launcher.icons

import android.graphics.RectF
import android.os.UserHandle
import android.util.SparseArray
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import com.mi.oruviax.launcher.tryDeoptimize
import com.mi.oruviax.launcher.tryLauncherAction
import java.lang.reflect.Modifier
import java.util.WeakHashMap

internal fun IconHost.installFolderGuards(items: PageItems) {
    val manager = require(FOLDER + "big.BigFolderPreviewItemManager")
    val icon = manager.getMethod("getFolderIcon")
    val verifier = items.group.getMethod("getPreviewVerifier")
    val organizer = require(FOLDER + "big.BigFolderGridOrganizer")
    val info = organizer.slot("mInfo")
    val closing = organizer.slot("doClosingAnim")
    val capacity = organizer.slot("mMaxItemsPerPage")
    val contents = items.folder.slot("contents")
    val folder = items.group.getMethod("getFolder")
    val content = folder.returnType.getMethod("getContent")
    val openGrid = content.returnType.slot("mOrganizer")
    val controller = items.group.getMethod("getTouchController")
    val running = controller.returnType.getMethod("isSnapPageAnimRunning")
    val touchIcon = controller.returnType.slot("mFlexibleFolderIcon")
    val current = manager.slot("mPreviewPage")
    val base = require(FOLDER + "PreviewItemManager")
    val recreate = base.getMethod("recreateCurrentPage")
    val original = items.group.getMethod("setOriginalPage", spanInt)
    val scroll = items.group.getMethod("setScrollDistance", Float::class.javaPrimitiveType!!)
    val clear = manager.getMethod("clearPreviewDrawables")
    val params = manager.getMethod("getCurrentPageParams")
    val layer = manager.slot("mLayerBounds")
    val close = manager.getMethod("onFolderClose", spanInt)
    val end = items.group.getMethod("onScrollPageEnd")
    val pageCount = items.group.getMethod("getIconPageNum")
    val indicatorCount = require(items.group.name + "\$Companion").getDeclaredMethod("getPreviewPageCount", items.folder)
    val pageForClose = organizer.getMethod("getPreviewPageForClose", spanInt, items.folder)
    val windows = organizer.methodsNamed("previewItemsForPage", "getStackedItems", "getCurrentPreviewAndStackedItems")
    // The snap animator can request either side again after onFolderClose
    // returns. Keep the source per organizer until its own scroll ends.
    val rewind = WeakHashMap<Any, Int>()

    fun preview(tag: Any?): PagePreview? {
        if (tag == null || !items.folder.isInstance(tag) || !items.accepts(tag)) return null
        return items.span(tag).takeIf { it.extended }?.let(::PagePreview)
    }
    fun count(tag: Any?) = (contents.get(tag) as List<*>).size
    fun openCapacity(view: View, grid: Any): Int {
        val paged = folder.invoke(view)?.let { content.invoke(it) }
        val actual = paged?.let { openGrid.get(it) }
        return capacity.getInt(actual ?: grid)
    }
    around(pageCount) { call ->
        val tag = (call.thisObject as View).tag
        preview(tag)?.pages(count(tag)) ?: call.proceed()
    }
    // A new indicator can read the model directly before the view updates.
    around(indicatorCount) { call ->
        val tag = call.getArg(0)
        preview(tag)?.pages(count(tag)) ?: call.proceed()
    }
    around(recreate) { call ->
        val owner = call.thisObject
        if (manager.isInstance(owner)) tryLauncherAction("validate folder preview page") {
            val view = icon.invoke(owner) as View
            val plan = preview(view.tag) ?: return@tryLauncherAction
            if (closing.getBoolean(verifier.invoke(view))) return@tryLauncherAction
            if (current.getInt(owner) !in 0 until plan.pages(count(view.tag))) {
                current.setInt(owner, 0)
                original.invoke(view, 0)
                scroll.invoke(view, 0f)
                clear.invoke(owner)
                (params.invoke(owner) as? MutableList<*>)?.clear()
            }
        }
        call.proceed()
    }

    // While the open page flies into place its indices use the open grid.
    // During the subsequent native rewind, both sides use the closed grid.
    for (method in windows) {
        around(method) { call ->
            val grid = call.thisObject ?: return@around call.proceed()
            val plan = preview(info.get(grid)) ?: return@around call.proceed()
            val source = call.getArg(1) as? List<*> ?: return@around call.proceed()
            val index = call.getArg(0) as Int
            val inClose = closing.getBoolean(grid)
            val returning = if (inClose) rewind[grid] else null
            val page = if (returning != null && index > 0) returning else index
            val size = if (returning == null && inClose) capacity.getInt(grid) else null
            val window = plan.window(page, source.size, size)
            val start = if (method.name == "getStackedItems") window.stack else window.start
            val stop = if (method.name == "previewItemsForPage") window.stack else window.end
            val result = ArrayList<Any>(stop - start)
            for (i in start until stop) result.add(source.getOrNull(i) ?: break)
            result
        }
        api.tryDeoptimize(method)
    }
    around(pageForClose) { call ->
        if (rewind.containsKey(call.thisObject)) 1 else call.proceed()
    }
    around(close) { call ->
        val view = icon.invoke(call.thisObject) as? View ?: return@around call.proceed()
        val plan = preview(view.tag) ?: return@around call.proceed()
        val grid = verifier.invoke(view) ?: return@around call.proceed()
        rewind.remove(grid)
        val touch = controller.invoke(view)
        val source = plan.closeFrom(call.getArg(0) as Int, openCapacity(view, grid), count(view.tag))
        if (source == 0 || touch == null || view.width <= 0) {
            closing.setBoolean(grid, false)
            return@around call.proceed(arrayOf(0))
        }
        rewind[grid] = source
        try {
            call.proceed(arrayOf(1))
        } finally {
            if (running.invoke(touch) != true) {
                rewind.remove(grid)
                closing.setBoolean(grid, false)
            }
        }
    }
    after(end) { call, _ ->
        val view = call.thisObject as View
        val grid = verifier.invoke(view) ?: return@after
        if (rewind.remove(grid) != null || preview(view.tag) != null) closing.setBoolean(grid, false)
    }
    check(windows.size == 3 && installed(pageCount, indicatorCount, recreate, pageForClose, close, end,
        *windows.toTypedArray()))
    api.tryDeoptimize(close)
    // These callers may have inlined the original fixed preview counts.
    deopt(FOLDER + "FolderGridOrganizer", "calculateGridSize", "setFolderInfo", "setContentSize")
    deopt(organizer.name, "setFolderInfo", "calculateGridSize")
    deopt(manager.name, "buildParamsForPage", "computePreviewDrawingParamsColor", "hidePreviewItem",
        "playSingleItemDotAnimIfNeed", "updatePreviewItemDrawingParams")
    deopt(items.group.name, "onFolderClose", "getPreviewItemsOnPage", "getScrollDesPage", "inIconsRectArea",
        "updateScrollDistance", "onItemSizeChanged", "needUpdateLeftOrRightPage")
    deopt(FOLDER + "big.FolderManager", "findCellAndAddBigFolder")
    deopt(FOLDER + "big.FolderDropManager", "getLocalCenterAndIndexForBig", "getLocalCenterForIndex",
        "getLocalCenterForIndexStacked")
    if (!items.appReady) deopt(FOLDER + "big.FolderDropManager", "onDrop", "onDropFolder")

    // Repair the actual selection/snapshot layer, never change getMaxSpanX/Y
    // outside drawing (the native resize frame also consults those methods).
    for (draw in manager.methodsNamed("drawParams", "drawParamsWithAlpha")) {
        around(draw) { call ->
            val bounds = layer.get(call.thisObject) as? RectF
            if (bounds != null) {
                val view = icon.invoke(call.thisObject) as? View
                if (view != null && preview(view.tag) != null) {
                    bounds.right = maxOf(bounds.right, view.width.toFloat())
                    bounds.bottom = maxOf(bounds.bottom, view.height.toFloat())
                }
            }
            call.proceed()
        }
    }
    deopt(manager.name, "draw", "drawForFolderIconSnapshot")

    val paging = ThreadLocal<Any>()
    val returning = ThreadLocal<Boolean>()
    fun paged(tag: Any?) = tag != null && (tag === paging.get() ||
        (returning.get() == true && preview(tag) != null))
    val square = items.info.getMethod("hasGrid2x2")
    around(square) { call ->
        if (paged(call.thisObject)) true else call.proceed()
    }
    // Do not inadvertently activate stock 2×2-only highlight and four-slot modes.
    for (mode in items.folder.methodsNamed("isCurrentDisplayHighLightGrid", "isCurrentDisplayFourGrid")) {
        around(mode) { call -> if (paged(call.thisObject)) false else call.proceed() }
    }
    val touchEvent = controller.returnType.getMethod("onTouchEvent", MotionEvent::class.java)
    // The compiled scrollEndActionRunnable calls this static method.
    val finish = items.group.method("o", items.group)?.takeIf {
        Modifier.isStatic(it.modifiers) && it.returnType == Void.TYPE
    }
    val callbacks = items.group.methodsNamed("updateIndicator", "onScrollPageStart", "snapDesPageForDrag",
        "inSwipeArea", "exposureForWorkspace") + touchEvent + listOfNotNull(finish)
    for (method in callbacks) {
        around(method) { call ->
            val view = when (method) {
                touchEvent -> touchIcon.get(call.thisObject)
                finish -> call.getArg(0)
                else -> call.thisObject
            } as? View
            val tag = view?.tag
            if (preview(tag) == null) return@around call.proceed()
            val previous = paging.get()
            paging.set(tag)
            try { call.proceed() } finally { if (previous == null) paging.remove() else paging.set(previous) }
        }
        api.tryDeoptimize(method)
    }
    check(installed(square, touchEvent))
    bind("return apps to extended folder pages") {
        val lookup = require(LAUNCHER).getDeclaredMethod("getFirstMatchForAppClose",
            spanInt, UserHandle::class.java, String::class.java)
        val simple = simpleModeCheck()
        val snap = items.group.getMethod("snapToClosingPage", spanInt)
        val update = items.group.getMethod("updateCurPage", spanInt)
        val renderer = items.group.getMethod("getPreviewItemManager")
        // Keep the launcher's component, profile, preferred-ID and open-folder
        // matching. Only grant the extended icon its native paged return path.
        around(lookup) { call ->
            if (!items.folderReady || returning.get() == true || simple()) return@around call.proceed()
            returning.set(true)
            try { call.proceed() } finally { returning.remove() }
        }
        after(snap) { call, _ ->
            if (returning.get() != true) return@after
            val view = call.thisObject as View
            val tag = view.tag
            val plan = preview(tag) ?: return@after
            val page = plan.pageForRank(call.getArg(0) as Int, count(tag)) ?: return@after
            val touch = controller.invoke(view) ?: return@after
            // A zero-distance snap can skip updateCurPage. Reconcile the
            // index before createItemIcon reads the local slot and bounds.
            if (view.width > 0 && running.invoke(touch) == false &&
                current.getInt(renderer.invoke(view)) != page) update.invoke(view, page)
        }
        check(installed(lookup, snap))
        api.tryDeoptimize(lookup)
        api.tryDeoptimize(snap)
    }
    installFolderTransitions(items, ::openCapacity)
    installFolderReflow(items)
}

private fun IconHost.simpleModeCheck(): () -> Boolean {
    val mode = checkNotNull(modeManager())
    val instance = mode.declaredMethods.single {
        it.parameterCount == 0 && it.returnType == mode && Modifier.isStatic(it.modifiers)
    }.apply { isAccessible = true }
    val simple = mode.method("isInSimpleMode") ?: mode.getMethod("m")
    return { simple.invoke(instance.invoke(null)) == true }
}

/** The native preview spring needs the old coordinates until it lands. Only
 * discard them when the launcher asks to rebuild the settled preview. */
private fun IconHost.installFolderReflow(items: PageItems) {
    val viewType = items.group
    val apply = viewType.getMethod("applyItemInfoToIconParams")
    val settle = viewType.getMethod("updateItemIconPreview")
    val getManager = viewType.getMethod("getPreviewItemManager")
    val manager = getManager.returnType
    val page = manager.slot("mPreviewPage")
    val rects = manager.slot("mItemRectArray")
    val cache = manager.slot("mResizeCacheDrawable")
    val clear = manager.getMethod("clearPreviewDrawables")
    val recompute = manager.getMethod("forceRecomputePreviewDrawingParams")
    val current = manager.getMethod("getCurrentPageParams")
    val contents = items.folder.slot("contents")
    val capacity = items.folder.getMethod("getMaxPreviewIconWithStacked")
    val lists = listOf("mSaveInitParams", "mLeftPageParam", "mRightPageParam",
        "mFirstPageParams", "mCurrentPageParams").map { manager.slot(it) }
    val original = viewType.getMethod("setOriginalPage", spanInt)
    val scroll = viewType.getMethod("setScrollDistance", Float::class.javaPrimitiveType!!)
    val resetLeft = viewType.getMethod("setLeftPage", spanInt)
    val resetRight = viewType.getMethod("setRightPage", spanInt)
    val scrolling = viewType.getMethod("isScrolling")
    val verifier = viewType.getMethod("getPreviewVerifier")
    val closing = require(FOLDER + "big.BigFolderGridOrganizer").slot("doClosingAnim")
    val width = items.lp.slot("cellHSpan")
    val height = items.lp.slot("cellVSpan")
    val active = viewType.slot("mIsResizeFrameShow")
    val pending = WeakHashMap<View, PageSpan>()
    fun reset(view: View, owner: Any) {
        page.setInt(owner, 0)
        original.invoke(view, 0)
        scroll.invoke(view, 0f)
        resetLeft.invoke(view, -1)
        resetRight.invoke(view, -1)
        clear.invoke(owner)
        (rects.get(owner) as? SparseArray<*>)?.clear()
        (cache.get(owner) as? MutableMap<*, *>)?.clear()
        for (field in lists) (field.get(owner) as? ArrayList<*>)?.clear()
    }
    around(apply) { call ->
        val view = call.thisObject as View
        val tag = view.tag
        val lp = view.layoutParams
        if (tag != null && items.folder.isInstance(tag) && items.accepts(tag) &&
            active.getBoolean(view) && items.lp.isInstance(lp)) {
            val span = items.span(tag)
            val old = PageSpan(width.getInt(lp), height.getInt(lp))
            if (span.extended || old.extended || view in pending) pending[view] = span
        }
        call.proceed()
    }
    around(settle) { call ->
        val view = call.thisObject as View
        val target = pending.remove(view)
        val tag = view.tag
        if (target == null || tag == null || !items.folder.isInstance(tag) || !items.accepts(tag) ||
            items.span(tag) != target || scrolling.invoke(view) == true) return@around call.proceed()
        val owner = getManager.invoke(view) ?: return@around call.proceed()
        val grid = verifier.invoke(view)
        if (closing.declaringClass.isInstance(grid) && closing.getBoolean(grid)) return@around call.proceed()
        tryLauncherAction("refresh resized folder grid") { reset(view, owner) }
        // updateItemIconPreview runs onItemSizeChanged and updateSaveInitParams,
        // rebuilding the page, indicator and reverse-animation target together.
        val result = call.proceed()
        tryLauncherAction("verify folder preview after resize") {
            if (!target.extended || view.tag !== tag || items.span(tag) != target ||
                page.getInt(owner) != 0 || scrolling.invoke(view) == true) return@tryLauncherAction
            val expected = minOf((contents.get(tag) as List<*>).size, capacity.invoke(tag) as Int)
            if ((current.invoke(owner) as List<*>).size != expected) {
                // Retry once on stale stacks. The pending entry was consumed
                // before calling the launcher, so this cannot schedule itself.
                reset(view, owner)
                recompute.invoke(owner)
                settle.invoke(view)
            }
        }
        result
    }
    check(installed(apply, settle))
    api.tryDeoptimize(settle)
    items.restoreFolder = { view ->
        pending[view] = items.span(view.tag)
        try { settle.invoke(view) } finally { pending.remove(view) }
    }
}

private fun IconHost.installFolderTransitions(items: PageItems, openCapacity: (View, Any) -> Int) {
    val helper = require(FOLDER + "big.FolderOpenAnimHelper")
    val add = helper.methodsNamed("addBubbleTextViewIfNeeded").single()
    val transition = PageTransition(this, items, helper)
    val owner = transition.owner
    val icon = owner.type.getMethod("getFolderIcon")
    val verifier = items.group.getMethod("getPreviewVerifier")
    val shrink = helper.getMethod("requireScaleChild", spanInt)
    around(shrink) { call ->
        if (transition.shrink(call.thisObject, call.getArg(0) as Int)) true else call.proceed()
    }
    around(add) { call ->
        val instance = call.thisObject ?: return@around call.proceed()
        val animator = owner.get(instance) ?: return@around call.proceed()
        val view = icon.invoke(animator) as? View ?: return@around call.proceed()
        val tag = view.tag ?: return@around call.proceed()
        if (!items.folder.isInstance(tag) || !items.accepts(tag) ||
            !items.span(tag).extended) return@around call.proceed()
        tryLauncherAction("prepare current folder page animation") {
            val pages = call.getArg(0) as ViewGroup
            val index = pages.indexOfChild(call.getArg(1) as View)
            val children = call.getArg(2) as ViewGroup
            val organizer = verifier.invoke(view) ?: return@tryLauncherAction
            transition.prepare(instance, animator, view, children, index, openCapacity(view, organizer))
        }
        // Never append placeholders for other pages, even during a rebind.
        // The launcher uses this count to remove temporary children after the animation.
        0
    }
    check(installed(add, shrink))
    api.tryDeoptimize(add)
    deopt(helper.name, "snapToTargetIfNeed", "getFolderAnimParma", "checkCurrentPreviewParams")
    deopt(owner.type.name, "getAnimator", "getFullFolderAnimatorSet", "getChildrenAnimatorSet")
}
