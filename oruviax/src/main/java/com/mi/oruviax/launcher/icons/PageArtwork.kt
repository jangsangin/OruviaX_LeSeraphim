package com.mi.oruviax.launcher.icons

import android.content.Context
import android.graphics.Rect
import android.graphics.drawable.Drawable
import android.view.View
import android.view.ViewGroup
import com.mi.oruviax.launcher.tryDeoptimize

private fun Call.spanAt(index: Int) = PageSpan(getArg(index) as Int, getArg(index + 1) as Int)

internal fun IconHost.installPageArtwork(items: PageItems) {
    val utils = require("com.android.common.util.IconUtils")
    val spec = utils.getMethod("switchInfo2IconSpe", spanInt, spanInt)
    val geometry = checkNotNull(utils.method("getBoundsBySpan", *Array(7) { spanInt }))
    val iconRect = items.bubble.getMethod("getItemIconBounds")
    val drawable = items.bubble.getMethod("updateIconBounds", Drawable::class.java)
    val hit = items.bubble.getMethod("getIconBounds", spanInt, Rect::class.java)
    val size = require(HOME + "viewcontainer.IconSize")
    val choose = require(size.name + "\$Companion").getMethod("of", items.info)
    val types = listOf(PageSpan(1, 2), PageSpan(2, 1), PageSpan(2, 2)).associateWith {
        size.getField("SIZE_${it.x}X${it.y}")
    }

    val rendering = installPageImages(items, utils, spec)
    around(choose) { call ->
        val item = call.getArg(0)
        val span = if (item != null && items.accepts(item)) items.span(item) else null
        if (span?.extended == true) types[span.native]?.get(null) else call.proceed()
    }
    around(geometry) { call ->
        val span = call.spanAt(5)
        if (!span.extended) return@around call.proceed()
        val native = span.native
        // Both normal and grid-edit previews pass their own cell dimensions.
        val args = Array<Any?>(7) { call.getArg(it) }
        args[5] = native.x
        args[6] = native.y
        val base = call.proceed(args) as Rect
        Rect(base).apply {
            right += (span.x - native.x) * (args[2] as Int)
            bottom += (span.y - native.y) * (args[3] as Int)
            // Bound only offscreen rasterization. The workspace stays full size.
            rendering.get()?.let { load ->
                val raster = PageImage.raster(width(), height())
                load.icon = (args[4] as Int) * minOf(raster.first.toFloat() / width().coerceAtLeast(1),
                    raster.second.toFloat() / height().coerceAtLeast(1))
                right = left + raster.first
                bottom = top + raster.second
            }
        }
    }
    fun extended(view: View): Rect? {
        val item = view.tag ?: return null
        if (!items.accepts(item) || !items.span(item).extended) return null
        return (iconRect.invoke(view) as? Rect)?.takeUnless { it.isEmpty }
    }
    bindIconBounds(drawable, after = finish@{ view, art ->
        val rect = extended(view) ?: return@finish
        art.setBounds(0, 0, rect.width(), rect.height())
    })
    // This helper computes padding only. For two rows it already halves
    // the height. For taller icons lend it one row, then restore the real
    // dimensions before measureChild reads its EXACTLY specs.
    val container = require(HOME + "ShortcutAndWidgetContainer")
    val padding = container.methodsNamed("injectMeasureChild").single { it.parameterCount == 3 }
    val rowHeight = container.slot("mCellHeight")
    around(padding) { call ->
        val view = call.getArg(0) as? View ?: return@around call.proceed()
        val tag = view.tag
        if (!items.bubble.isInstance(view) || tag == null || !items.accepts(tag) || items.span(tag).y <= 2)
            return@around call.proceed()
        val params = call.getArg(1) as ViewGroup.LayoutParams
        val height = params.height
        val row = rowHeight.getInt(call.thisObject)
        if (row <= 0 || height <= row) return@around call.proceed()
        params.height = row
        try { call.proceed() } finally { params.height = height }
    }
    deopt(container.name, "measureChild")
    val measure = items.bubble.getDeclaredMethod("onMeasure", spanInt, spanInt)
    after(measure) { call, _ ->
        val view = call.thisObject as View
        val rect = extended(view) ?: return@after
        val top = PageImage.inset(rect.top, view.measuredHeight, rect.height())
        if (view.paddingTop != top) view.setPadding(view.paddingLeft, top, view.paddingRight, view.paddingBottom)
    }
    after(hit) { call, _ ->
        val view = call.thisObject as View
        val rect = extended(view) ?: return@after
        (call.getArg(1) as Rect).apply {
            set(rect)
            offsetTo((view.width - width()) / 2, PageImage.inset(rect.top, view.height, height()))
        }
    }
    check(installed(geometry, drawable, hit, spec, choose, measure, padding))
    api.tryDeoptimize(iconRect)
    deopt(items.bubble.name, "applyCompoundDrawables", "doPreviewPositionChangeAnim", "getIconBounds")
    deopt(HOME + "icons.touch.ValidTouchAreaController", "isEventInValidTouchArea", "handleOnTouchEvent")
    deopt(OP_BUBBLE, "applyFromWorkspaceItem", "applyCompoundDrawables")
    deopt(utils.name, "getIconBoundsWhenMorphed", "getIconBoundsWhenPreview")
    deopt(HOME + "model.data.ItemInfoWithIcon", "loadFromMorphIconCache", "loadFromFancyMorphIconCache")
    installPageShortcuts(items)
    items.appReady = true
}

// Both types use this configuration. The final flag distinguishes a folder
// from a shortcut grid even when the folder uses the four-icon style.
internal fun IconHost.installPageSpacing(items: PageItems) {
    val config = require(FOLDER + "big.SizeSpacingConfig")
    val size = config.getMethod("getPreviewIconSize", Context::class.java, spanInt, spanInt,
        spanInt, spanInt, spanBool, spanBool)
    val padding = config.getMethod("getContentPadding", Context::class.java, spanInt, spanInt,
        Float::class.javaPrimitiveType!!, spanInt, spanInt, spanBool, spanBool)
    val pair = padding.returnType.getConstructor(Any::class.java, Any::class.java)
    val horizontal = config.getMethod("getBgHorizontalBySpan", Context::class.java, spanInt, spanInt)
    val top = config.getMethod("getBgPaddingTopBySpan", Context::class.java, spanInt, spanInt)
    val bottom = config.getMethod("getBgPaddingBottomBySpan", Context::class.java, spanInt, spanInt)

    fun available(call: Call, span: PageSpan): Pair<Int, Int> {
        val context = call.getArg(0)
        val w = call.getArg(1) as Int
        val h = call.getArg(2) as Int
        val owner = call.thisObject
        val width = w * span.x - 2 * (horizontal.invoke(owner, context, w, span.x) as Int)
        val height = h * span.y - (top.invoke(owner, context, w, h) as Int) -
            (bottom.invoke(owner, context, w, h) as Int)
        return width to height
    }
    fun shortcut(call: Call, span: PageSpan, flag: Int): PageSlots.Geometry? {
        if (!items.appReady || !span.extended || call.getArg(flag) != true || call.getArg(flag + 1) != false)
            return null
        val (width, height) = available(call, span)
        return PageSlots(span).geometry(width, height)
    }
    around(size) { call ->
        val span = call.spanAt(3)
        if (items.folderReady && span.extended && call.getArg(6) == true) {
            val (width, height) = available(call, span)
            val pitch = minOf(width.toFloat() / span.previewColumns, height.toFloat() / span.previewRows)
            if (pitch > 0f) pitch * .80f else call.proceed()
        } else shortcut(call, span, 5)?.icon?.toFloat() ?: call.proceed()
    }
    around(padding) { call ->
        val span = call.spanAt(4)
        if (items.folderReady && span.extended && call.getArg(7) == true) {
            val edge = ((call.getArg(3) as Float) * .09f).toInt()
            pair.newInstance(edge, edge)
        } else shortcut(call, span, 6)?.let { pair.newInstance(it.left, it.top) } ?: call.proceed()
    }
    check(installed(size, padding))
    if (items.apps) bind("shortcut grid spacing") {
        val inset = config.getMethod("getPreviewIconPadding", *size.parameterTypes)
        val cols = config.getMethod("getItemColumnBySpan", spanInt, spanInt, spanBool)
        val rows = config.getDeclaredMethod("getItemRowBySpan", spanInt, spanInt, spanBool)
        around(inset) { call -> shortcut(call, call.spanAt(3), 5)?.inset ?: call.proceed() }
        for (method in listOf(cols, rows)) around(method) { call ->
            val span = call.spanAt(0)
            if (!items.appReady || !span.extended || call.getArg(2) != true) call.proceed()
            else if (method == cols) PageSlots(span).columns else PageSlots(span).rows
        }
        check(installed(cols, rows, inset))
    }
}

internal fun IconHost.installPageFolders(items: PageItems) {
    val column = items.folder.getMethod("getPreviewColumn")
    val row = items.folder.getMethod("getPreviewRow")
    // The grid organizer, stacked preview and hit tester share these counts.
    for (method in listOf(column, row)) around(method) { call ->
        val folder = call.thisObject!!
        val span = items.span(folder)
        if (!span.extended || !items.accepts(folder)) call.proceed()
        else if (method == column) span.previewColumns else span.previewRows
    }
    check(installed(column, row))
    installFolderGuards(items)
    deopt(items.folder.name, "getMaxPreviewChildWithStacked", "getMaxPreviewIconWithStacked",
        "getMaxPreviewIconWithoutStacked")
    deopt(FOLDER + "OplusClippedFolderIconLayoutRule", "init", "computePreviewItemDrawingParams")
    items.folderReady = true
}
