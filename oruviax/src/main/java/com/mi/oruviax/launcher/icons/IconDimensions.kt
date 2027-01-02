package com.mi.oruviax.launcher.icons

import com.mi.oruviax.diagnostics.FeatureProbe

import android.graphics.drawable.Drawable
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import java.util.WeakHashMap
import kotlin.math.roundToInt

/** The launcher can call its bind/measure methods several times for a recycled icon. */
private class NativeValues {
    private data class Edit(val original: Int, val result: Int)
    private val edits = WeakHashMap<View, Edit>()
    fun resolve(view: View, current: Int, calculate: (Int) -> Int): Int {
        val original = edits[view]?.takeIf { it.result == current }?.original ?: current
        val next = calculate(original)
        if (next == original) edits.remove(view) else edits[view] = Edit(original, next)
        return next
    }
}

internal fun IconHost.installLabelSpacing() {
    val bubble = require(BUBBLE)
    val display = bubble.field("mDisplay")
    val ext = bubble.field("mOPlusBtvExtV2")
    val getDisplay = ext?.type?.method("getIconDisplay")
    fun gap(view: View) = if (settings[IconOption.LabelGap])
        (settings[IconValue.Spacing] * view.resources.displayMetrics.density).roundToInt() else 0
    val paddings = listOfNotNull(bubble, type(OP_BUBBLE)).flatMap {
        it.methodsNamed("getRegularCompoundDrawablePadding")
    }.filter { it.parameterCount == 0 && it.returnType == Integer.TYPE }
    for (padding in paddings) {
        around(padding) { call ->
            val base = call.proceed() as Int
            val view = call.thisObject as? TextView ?: return@around base
            val surface = if (getDisplay != null) ext.get(view)?.let { getDisplay.invoke(it) } else null
            when (surface ?: display?.get(view)) {
                0, 1, 2, 11 -> (base + gap(view)).coerceAtLeast(0)
                else -> base
            }
        }
        deopt(padding.declaringClass.name, "updateIconBounds", "getRegularCompoundDrawablePadding", "applyCompoundDrawables")
    }
    if (paddings.isEmpty()) {
        val oldSpacing = NativeValues()
        bubble.methodsNamed("applyFromItemInfoWithIcon", "applyFromApplicationInfo", "applyFromWorkspaceItem").forEach { method ->
            after(method) { call, _ ->
                val view = call.thisObject as? TextView ?: return@after
                if (display?.get(view) !in listOf(0, 1, 2, 11)) return@after
                val next = oldSpacing.resolve(view, view.compoundDrawablePadding) { it + gap(view) }
                if (view.compoundDrawablePadding != next) view.compoundDrawablePadding = next
            }
        }
    }

    val tops = NativeValues()
    fun place(owner: String, getter: String, vararg hooks: String) {
        val type = type(owner) ?: return
        val title = type.method(getter) ?: return
        type.methodsNamed(*hooks).forEach { method ->
            after(method) { call, result ->
                if (result == false) return@after
                val label = title.invoke(call.thisObject) as? TextView ?: return@after
                val height = label.layoutParams?.height?.takeIf { it > 0 } ?: return@after
                val font = label.paint.fontMetricsInt
                val line = if (label.includeFontPadding) font.bottom - font.top else font.descent - font.ascent
                val top = tops.resolve(label, label.paddingTop) { original ->
                    (original + gap(label)).coerceAtMost(maxOf(original, height - line - label.paddingBottom))
                }
                if (top != label.paddingTop) label.setPadding(label.paddingLeft, top, label.paddingRight, label.paddingBottom)
            }
        }
        deopt(owner, *hooks)
    }
    bind("group label") { place(HOME + "stack.view.IMultipleSizeGroupView", "getTitle", "placeGroupName") }
    bind("card label") { place(HOME + "card.utils.CardNameHelper", "getCardName", "measureCardName", "measureGroupCardName") }
}

internal data class CellSize(val width: Int, val height: Int) {
    fun fit(requested: Int, text: TextView): Int {
        if (width <= 0 || height <= 0) return requested
        val font = text.paint.fontMetricsInt
        val horizontal = width - (4 * text.resources.displayMetrics.density).roundToInt()
        val vertical = height - (font.bottom - font.top) - text.compoundDrawablePadding.coerceAtLeast(0)
        return minOf(requested, horizontal, vertical).coerceAtLeast(1)
    }
}

internal fun IconHost.installDimensions() {
    val bubble = require(BUBBLE)
    val size = bubble.slot("mIconSize")
    val display = bubble.slot("mDisplay")
    val cell = type(HOME + "CellLayout")
    val width = cell?.field("mCellWidth")
    val height = cell?.field("mCellHeight")
    val pending = ThreadLocal<CellSize>()
    val lastCell = WeakHashMap<View, CellSize>()
    val originals = NativeValues()
    val getIcon = bubble.method("getIcon")
    val apply = bubble.method("applyCompoundDrawables", Drawable::class.java)
    // Grid geometry stays consistent for a complete bind/arrange pass, including nested page creation.
    val geometry = settings
    fun sizeOf(view: View): CellSize? {
        if (cell == null || width == null || height == null) return null
        var parent = view.parent
        while (parent is View) {
            if (cell.isInstance(parent)) return CellSize(width.getInt(parent), height.getInt(parent))
            parent = parent.parent
        }
        return null
    }
    fun resize(view: TextView): Boolean {
        val mode = display.getInt(view)
        val current = size.getInt(view)
        if (current <= 0) return false
        val next = originals.resolve(view, current) { native ->
            when {
                mode == 2 && (geometry[IconOption.Grid] || settings[IconOption.FolderSize]) -> {
                    val target = if (settings[IconOption.FolderSize]) (native * settings.folderFactor).roundToInt()
                        .coerceAtLeast(1) else native
                    val box = pending.get() ?: sizeOf(view) ?: lastCell[view]
                    if (box != null) lastCell[view] = box
                    box?.fit(target, view) ?: target
                }
                (mode == 0 || mode == 8 || mode == 9) && geometry[IconOption.Size] ->
                    (native * geometry.desktopFactor).roundToInt().coerceAtLeast(1)
                else -> native
            }
        }
        if (next == current) return false
        size.setInt(view, next)
        return true
    }
    fun refresh(view: View) {
        if (bubble.isInstance(view) && view is TextView && display.getInt(view) == 2) {
            val changed = resize(view)
            val icon = getIcon?.invoke(view) as? Drawable ?: return
            val edge = size.getInt(view)
            if (changed || icon.bounds.width() != edge || icon.bounds.height() != edge) {
                apply?.invoke(view, icon)
                view.requestLayout()
            }
        } else if (view is ViewGroup) {
            for (index in 0 until view.childCount) refresh(view.getChildAt(index))
        }
    }
    for (name in listOf(BUBBLE, OP_BUBBLE)) {
        type(name)?.methodsNamed("applyCompoundDrawables", "setIcon", "updateIconBounds")?.filter {
            it.parameterCount == 1 && Drawable::class.java.isAssignableFrom(it.parameterTypes[0])
        }?.forEach { method ->
            if (method.name == "updateIconBounds" && method.declaringClass == bubble) {
                bindIconBounds(method, before = { resize(it) })
            } else around(method) { call ->
                (call.thisObject as? TextView)?.let { resize(it) }
                call.proceed()
            }
        }
        deopt(name, "setIcon", "applyCompoundDrawables", "applyIconAndLabel", "applyFromWorkspaceItem",
            "applyFromApplicationInfo", "applyFromItemInfoWithIcon", "setIconVisible")
    }
    if (geometry[IconOption.Grid] || geometry[IconOption.FolderSize]) {
        if (geometry[IconOption.Grid]) bind("open folder grid") {
            FeatureProbe.record(IconOption.Grid.key) { installGrid(geometry, pending, ::refresh) }
        }
        else type(FOLDER + "FolderPagedView")?.methodsNamed("bindItems", "arrangeChildren")?.forEach { method ->
            after(method) { call, _ -> (call.thisObject as? ViewGroup)?.let(::refresh) }
        }
        bind("folder animation") { installFolderMotion() }
    }
}
